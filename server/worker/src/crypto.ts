/** WebCrypto helpers: hashing, HMAC, and RS256 JWT verify/sign (no dependencies). */

const enc = new TextEncoder();

export function base64UrlEncode(bytes: Uint8Array | ArrayBuffer): string {
  const b = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let s = "";
  for (const x of b) s += String.fromCharCode(x);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function base64UrlDecode(s: string): Uint8Array {
  if (!/^[A-Za-z0-9_-]*$/.test(s)) throw new Error("bad base64url");
  const b64 = s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4);
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function hex(buf: ArrayBuffer): string {
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export async function sha256Hex(text: string): Promise<string> {
  return hex(await crypto.subtle.digest("SHA-256", enc.encode(text)));
}

export async function hmacSha256Hex(secret: string, payload: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return hex(await crypto.subtle.sign("HMAC", key, enc.encode(payload)));
}

/** Constant-time string comparison (length is not secret for hex signatures). */
export function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

export function randomId(length = 20): string {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
  const bytes = crypto.getRandomValues(new Uint8Array(length));
  let s = "";
  for (const b of bytes) s += alphabet[b % alphabet.length];
  return s;
}

// ---- JWT ----------------------------------------------------------------------------------

export interface Jwk extends JsonWebKey {
  kid?: string;
}

export interface JwtPayload {
  iss?: string;
  aud?: string | string[];
  sub?: string;
  exp?: number;
  iat?: number;
  [claim: string]: unknown;
}

/** Fetches and caches a JWKS for an hour per isolate. */
export class JwksCache {
  private keys = new Map<string, CryptoKey>();
  private fetchedAt = 0;

  constructor(
    private readonly url: string,
    private readonly fetcher: typeof fetch = (...a) => fetch(...a),
  ) {}

  async key(kid: string): Promise<CryptoKey | undefined> {
    const stale = Date.now() - this.fetchedAt > 3600_000;
    if (stale || !this.keys.has(kid)) {
      // Refetch at most once a minute when a kid is unknown (key rotation), to limit abuse.
      if (stale || Date.now() - this.fetchedAt > 60_000) await this.refresh();
    }
    return this.keys.get(kid);
  }

  private async refresh(): Promise<void> {
    const res = await this.fetcher(this.url);
    if (!res.ok) throw new Error(`JWKS fetch failed: ${res.status}`);
    const { keys } = (await res.json()) as { keys: Jwk[] };
    const next = new Map<string, CryptoKey>();
    for (const jwk of keys) {
      if (!jwk.kid || jwk.kty !== "RSA") continue;
      next.set(jwk.kid, await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]));
    }
    this.keys = next;
    this.fetchedAt = Date.now();
  }
}

/**
 * Verifies an RS256 JWT's signature and time claims. Returns the payload, or null if invalid.
 * Callers must still check iss / aud / sub.
 */
export async function verifyRs256(token: string, jwks: JwksCache, nowSec = Math.floor(Date.now() / 1000)): Promise<JwtPayload | null> {
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [h, p, s] = parts as [string, string, string];
  try {
    const header = JSON.parse(new TextDecoder().decode(base64UrlDecode(h))) as { alg?: string; kid?: string };
    if (header.alg !== "RS256" || !header.kid) return null;
    const key = await jwks.key(header.kid);
    if (!key) return null;
    const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, base64UrlDecode(s), enc.encode(`${h}.${p}`));
    if (!ok) return null;
    const payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(p))) as JwtPayload;
    if (typeof payload.exp !== "number" || payload.exp <= nowSec - 30) return null;
    if (typeof payload.iat === "number" && payload.iat > nowSec + 60) return null;
    return payload;
  } catch {
    return null;
  }
}

/** Imports a PEM "-----BEGIN PRIVATE KEY-----" (PKCS#8) RSA key for RS256 signing. */
export async function importPkcs8(pem: string): Promise<CryptoKey> {
  const body = pem.replace(/-----(BEGIN|END) PRIVATE KEY-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
  return crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
}

export async function signRs256(payload: JwtPayload, key: CryptoKey, kid?: string): Promise<string> {
  const header = base64UrlEncode(enc.encode(JSON.stringify({ alg: "RS256", typ: "JWT", ...(kid ? { kid } : {}) })));
  const body = base64UrlEncode(enc.encode(JSON.stringify(payload)));
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, enc.encode(`${header}.${body}`));
  return `${header}.${body}.${base64UrlEncode(sig)}`;
}
