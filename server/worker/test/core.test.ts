import assert from "node:assert/strict";
import { createHmac, generateKeyPairSync } from "node:crypto";
import { describe, it } from "node:test";
import { verifyAppCheck, verifyIdToken } from "../src/auth.ts";
import { fileSafeName, isoWeekday, setNumberForProduct, slotProblem } from "../src/config.ts";
import { base64UrlDecode, base64UrlEncode, hmacSha256Hex, importPkcs8, JwksCache, signRs256, timingSafeEqual, verifyRs256 } from "../src/crypto.ts";
import { ApiError } from "../src/env.ts";
import { decodeFields, encodeFields, FirestoreRest } from "../src/firestore.ts";
import { GoogleAuth } from "../src/google.ts";

// ---- An RSA key pair standing in for Google's signing keys ----
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const pem = privateKey.export({ type: "pkcs8", format: "pem" }).toString();
const jwk = { ...publicKey.export({ format: "jwk" }), kid: "k1", alg: "RS256", use: "sig" };
const jwksFetch = (async () => new Response(JSON.stringify({ keys: [jwk] }))) as typeof fetch;
const keys = () => new JwksCache("https://example.test/jwks", jwksFetch);
const signer = importPkcs8(pem);
const now = () => Math.floor(Date.now() / 1000);

async function idToken(overrides: Record<string, unknown> = {}, kid = "k1") {
  return signRs256(
    {
      iss: "https://securetoken.google.com/proj",
      aud: "proj",
      sub: "user123",
      iat: now() - 10,
      exp: now() + 3600,
      auth_time: now() - 100,
      email: "a@b.c",
      email_verified: true,
      firebase: { sign_in_provider: "password" },
      ...overrides,
    },
    await signer,
    kid,
  );
}

describe("crypto", () => {
  it("base64url round-trips", () => {
    const bytes = new Uint8Array([0, 1, 250, 251, 252, 253, 254, 255]);
    assert.deepEqual(base64UrlDecode(base64UrlEncode(bytes)), bytes);
  });

  it("HMAC matches node:crypto (Razorpay signature format)", async () => {
    const expected = createHmac("sha256", "secret").update("order_1|pay_1").digest("hex");
    assert.equal(await hmacSha256Hex("secret", "order_1|pay_1"), expected);
  });

  it("timingSafeEqual", () => {
    assert.ok(timingSafeEqual("abc", "abc"));
    assert.ok(!timingSafeEqual("abc", "abd"));
    assert.ok(!timingSafeEqual("abc", "abcd"));
  });

  it("verifies RS256 and rejects tampering, expiry and unknown keys", async () => {
    const good = await idToken();
    assert.ok(await verifyRs256(good, keys()));
    const [h, p, s] = good.split(".");
    const forged = base64UrlEncode(new TextEncoder().encode(JSON.stringify({ ...JSON.parse(new TextDecoder().decode(base64UrlDecode(p!))), sub: "admin" })));
    assert.equal(await verifyRs256(`${h}.${forged}.${s}`, keys()), null);
    assert.equal(await verifyRs256(await idToken({ exp: now() - 120 }), keys()), null);
    assert.equal(await verifyRs256(await idToken({}, "other"), keys()), null);
    assert.equal(await verifyRs256("not.a.jwt", keys()), null);
    // alg=none must never pass
    const none = base64UrlEncode(new TextEncoder().encode(JSON.stringify({ alg: "none", kid: "k1" })));
    assert.equal(await verifyRs256(`${none}.${p}.`, keys()), null);
  });
});

describe("auth", () => {
  it("accepts a valid Firebase ID token", async () => {
    const c = await verifyIdToken(await idToken({ role: "assessor", assessorId: "x" }), "proj", keys());
    assert.deepEqual(c, { uid: "user123", email: "a@b.c", role: "assessor", assessorId: "x" });
  });

  it("rejects wrong project, anonymous users and unverified email", async () => {
    await assert.rejects(verifyIdToken(await idToken({ aud: "other" }), "proj", keys()), (e: ApiError) => e.status === 401);
    await assert.rejects(verifyIdToken(await idToken({ iss: "https://evil" }), "proj", keys()), (e: ApiError) => e.status === 401);
    await assert.rejects(verifyIdToken(await idToken({ sub: "" }), "proj", keys()), (e: ApiError) => e.status === 401);
    await assert.rejects(
      verifyIdToken(await idToken({ firebase: { sign_in_provider: "anonymous" } }), "proj", keys()),
      (e: ApiError) => e.status === 401,
    );
    await assert.rejects(verifyIdToken(await idToken({ email_verified: false }), "proj", keys()), (e: ApiError) => e.status === 403);
  });

  it("checks App Check issuer and audience", async () => {
    const tok = (claims: Record<string, unknown>) =>
      signer.then((k) => signRs256({ sub: "1:376:android:abc", iat: now(), exp: now() + 600, ...claims }, k, "k1"));
    const iss = "https://firebaseappcheck.googleapis.com/376";
    assert.ok(await verifyAppCheck(await tok({ iss, aud: ["projects/376", "projects/proj"] }), "376", "proj", keys()));
    assert.ok(!(await verifyAppCheck(await tok({ iss, aud: ["projects/999"] }), "376", "proj", keys())));
    assert.ok(!(await verifyAppCheck(await tok({ iss: "https://firebaseappcheck.googleapis.com/999", aud: ["projects/376"] }), "376", "proj", keys())));
  });
});

describe("config", () => {
  const monday10am = Date.parse("2026-12-14T10:00:00+05:30");

  it("maps Play products to paid sets only", () => {
    assert.equal(setNumberForProduct("practice_set_3"), 3);
    assert.equal(setNumberForProduct("practice_set_6"), 6);
    assert.equal(setNumberForProduct("practice_set_2"), null); // free
    assert.equal(setNumberForProduct("practice_set_7"), null); // doesn't exist
    assert.equal(setNumberForProduct("tat_set_3"), null);
  });

  it("validates interview slots", () => {
    assert.equal(isoWeekday("2026-12-14"), 1);
    assert.equal(slotProblem({}, "2026-12-14", "21:00", monday10am), null);
    assert.equal(slotProblem({}, "2026-12-14", "22:15", monday10am), null);
    assert.match(slotProblem({}, "2026-12-14", "20:00", monday10am)!, /time/);
    assert.match(slotProblem({}, "2026-12-19", "21:00", monday10am)!, /day/); // Saturday
    assert.match(slotProblem({}, "2026-12-14", "21:00", Date.parse("2026-12-14T19:00:00+05:30"))!, /later/);
    assert.match(slotProblem({}, "2027-02-01", "21:00", monday10am)!, /far/);
    assert.match(slotProblem({}, "2026-02-31", "21:00", monday10am)!, /valid date/);
    assert.equal(slotProblem({ days: [6], slots: ["18:00"] }, "2026-12-19", "18:00", monday10am), null);
  });

  it("makes file-safe names", () => {
    assert.equal(fileSafeName("Rahul K. Sharma"), "Rahul_K_Sharma");
    assert.equal(fileSafeName("  ../../"), "Candidate");
  });
});

describe("firestore REST", () => {
  it("encodes and decodes values", () => {
    const f = { s: "x", i: 3, d: 1.5, b: true, n: null, t: new Date("2026-01-01T00:00:00Z"), a: [1, "two"], m: { k: 2 } };
    assert.deepEqual(decodeFields(encodeFields(f) as never), f);
    assert.deepEqual(encodeFields({ i: 5 }).i, { integerValue: "5" });
  });

  it("builds commit requests with masks, transforms and preconditions; maps conflicts", async () => {
    const seen: { url: string; body: unknown }[] = [];
    const fetcher = (async (url: string, init?: RequestInit) => {
      seen.push({ url, body: init?.body ? JSON.parse(String(init.body)) : undefined });
      if (seen.length === 2) return new Response(JSON.stringify({ error: { status: "FAILED_PRECONDITION" } }), { status: 400 });
      return new Response("{}");
    }) as typeof fetch;
    const auth = { accessToken: async () => "tok" } as unknown as GoogleAuth;
    const db = new FirestoreRest("proj", auth, fetcher);
    await db.commit([
      { path: "a/1", set: { x: 1 }, merge: true, precondition: { updateTime: "T" }, transforms: [{ field: "s", kind: "arrayUnion", values: [3] }] },
      { path: "a/2", delete: true },
    ]);
    assert.match(seen[0]!.url, /projects\/proj\/databases\/\(default\)\/documents:commit$/);
    assert.deepEqual(seen[0]!.body, {
      writes: [
        {
          update: { name: "projects/proj/databases/(default)/documents/a/1", fields: { x: { integerValue: "1" } } },
          updateMask: { fieldPaths: ["x"] },
          updateTransforms: [{ fieldPath: "s", appendMissingElements: { values: [{ integerValue: "3" }] } }],
          currentDocument: { updateTime: "T" },
        },
        { delete: "projects/proj/databases/(default)/documents/a/2" },
      ],
    });
    await assert.rejects(db.commit([{ path: "a/1", set: {} }]), (e: Error) => e.constructor.name === "ConflictError");
  });
});

describe("google auth", () => {
  it("signs a JWT-bearer assertion and caches the token", async () => {
    let calls = 0;
    let assertion = "";
    const fetcher = (async (_url: string, init?: RequestInit) => {
      calls++;
      assertion = new URLSearchParams(String(init?.body)).get("assertion")!;
      return new Response(JSON.stringify({ access_token: "ya29.x", expires_in: 3600 }));
    }) as typeof fetch;
    const g = new GoogleAuth(JSON.stringify({ client_email: "sa@proj.iam.gserviceaccount.com", private_key: pem, private_key_id: "k1" }), fetcher);
    assert.equal(await g.accessToken(), "ya29.x");
    assert.equal(await g.accessToken(), "ya29.x");
    assert.equal(calls, 1);
    const claims = await verifyRs256(assertion, keys());
    assert.equal(claims?.iss, "sa@proj.iam.gserviceaccount.com");
    assert.equal(claims?.aud, "https://oauth2.googleapis.com/token");
  });
});
