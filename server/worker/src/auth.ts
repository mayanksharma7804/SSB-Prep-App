import { JwksCache, verifyRs256 } from "./crypto.ts";
import { ApiError, type Env } from "./env.ts";

export interface Caller {
  uid: string;
  email?: string;
  role?: "admin" | "assessor";
  assessorId?: string;
}

// Module-level caches survive between requests in the same isolate.
const idTokenKeys = new JwksCache("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
const appCheckKeys = new JwksCache("https://firebaseappcheck.googleapis.com/v1/jwks");

const unauthenticated = () => new ApiError(401, "unauthenticated", "Please sign in again.");

/** Verifies a Firebase Auth ID token (per Firebase's "verify ID tokens using a third-party library" rules). */
export async function verifyIdToken(token: string, projectId: string, keys: JwksCache = idTokenKeys): Promise<Caller> {
  const p = await verifyRs256(token, keys);
  if (!p) throw unauthenticated();
  const nowSec = Math.floor(Date.now() / 1000);
  if (p.iss !== `https://securetoken.google.com/${projectId}` || p.aud !== projectId) throw unauthenticated();
  if (typeof p.sub !== "string" || p.sub.length === 0 || p.sub.length > 128) throw unauthenticated();
  if (typeof p.auth_time !== "number" || p.auth_time > nowSec + 60) throw unauthenticated();
  const firebase = p.firebase as { sign_in_provider?: string } | undefined;
  if (firebase?.sign_in_provider === "anonymous") throw unauthenticated();
  if (p.email_verified !== true) throw new ApiError(403, "failed-precondition", "Please verify your email first.");
  return {
    uid: p.sub,
    email: typeof p.email === "string" ? p.email : undefined,
    role: p.role === "admin" || p.role === "assessor" ? p.role : undefined,
    assessorId: typeof p.assessorId === "string" ? p.assessorId : undefined,
  };
}

/** Verifies a Firebase App Check token (proves the request comes from the genuine app on a real device). */
export async function verifyAppCheck(token: string, projectNumber: string, projectId: string, keys: JwksCache = appCheckKeys): Promise<boolean> {
  const p = await verifyRs256(token, keys);
  if (!p) return false;
  if (p.iss !== `https://firebaseappcheck.googleapis.com/${projectNumber}`) return false;
  const aud = Array.isArray(p.aud) ? p.aud : [p.aud];
  if (!aud.includes(`projects/${projectNumber}`) && !aud.includes(`projects/${projectId}`)) return false;
  return typeof p.sub === "string" && p.sub.length > 0;
}

/** Authenticates an app request: Firebase ID token (required) + App Check token (required unless disabled). */
export async function requireCaller(req: Request, env: Env): Promise<Caller> {
  const authz = req.headers.get("authorization") ?? "";
  const m = /^Bearer\s+(\S{20,4096})$/.exec(authz);
  if (!m) throw unauthenticated();
  const caller = await verifyIdToken(m[1]!, env.FIREBASE_PROJECT_ID);

  if (env.ENFORCE_APP_CHECK !== "false") {
    const appCheck = req.headers.get("x-firebase-appcheck") ?? "";
    if (appCheck.length < 20 || appCheck.length > 4096 || !(await verifyAppCheck(appCheck, env.FIREBASE_PROJECT_NUMBER, env.FIREBASE_PROJECT_ID))) {
      throw new ApiError(401, "app-check", "Please update the app from Google Play and try again.");
    }
  }
  return caller;
}
