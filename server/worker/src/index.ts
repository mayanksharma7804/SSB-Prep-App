/**
 * SSB Prep mini-server — Cloudflare Worker (free plan) standing in for Cloud Functions on Firebase Spark.
 *
 *   POST /verifyPlayPurchase   app → unlock a ₹50 practice set after Google confirms the purchase
 *   POST /createOrder          app → hold a service request (+ interview slot), create a Razorpay order
 *   POST /createSetOrder       app → Razorpay order for a ₹50 practice set (copies not installed from Play)
 *   POST /confirmPayment       app → verify the Checkout result, mark the request paid
 *   POST /razorpayWebhook      Razorpay → same as above, server-to-server (signature-checked)
 *   GET  /health
 *   cron                       release unpaid holds (5 min) · revoke refunded set purchases (hourly)
 *
 * App endpoints require a Firebase ID token (verified email) and an App Check token.
 */
import { requireCaller } from "./auth.ts";
import { revokeVoidedPurchases, verifyPlayPurchase } from "./billing.ts";
import { PlayRest, RazorpayRest } from "./clients.ts";
import { badRequest, errorResponse, json, type Env } from "./env.ts";
import { FirestoreRest } from "./firestore.ts";
import { GoogleAuth } from "./google.ts";
import { confirmPayment, createOrder, createSetOrder, razorpayWebhook, releaseExpiredHolds } from "./services.ts";

// Reused across requests in the same isolate so access tokens stay cached.
let cached: { key: string; google: GoogleAuth } | undefined;

function deps(env: Env) {
  if (cached?.key !== env.GCP_SERVICE_ACCOUNT_JSON) cached = { key: env.GCP_SERVICE_ACCOUNT_JSON, google: new GoogleAuth(env.GCP_SERVICE_ACCOUNT_JSON) };
  const google = cached.google;
  return {
    db: new FirestoreRest(env.FIREBASE_PROJECT_ID, google),
    play: new PlayRest(env.ANDROID_PACKAGE, google),
    razorpay: new RazorpayRest(env.RAZORPAY_KEY_ID, env.RAZORPAY_KEY_SECRET),
    testMode: env.TEST_MODE === "true",
  };
}

const MAX_BODY = 16 * 1024;

async function readBody(req: Request): Promise<string> {
  const declared = Number(req.headers.get("content-length") ?? "0");
  if (declared > MAX_BODY) throw badRequest("Request too large.");
  const text = await req.text();
  if (text.length > MAX_BODY) throw badRequest("Request too large.");
  return text;
}

async function readJson(req: Request): Promise<Record<string, unknown>> {
  try {
    const v = JSON.parse(await readBody(req)) as unknown;
    if (v && typeof v === "object" && !Array.isArray(v)) return v as Record<string, unknown>;
  } catch {
    /* fall through */
  }
  throw badRequest();
}

export default {
  async fetch(req: Request, env: Env): Promise<Response> {
    const { pathname } = new URL(req.url);
    try {
      if (req.method === "GET" && pathname === "/health") return json({ ok: true });
      if (req.method !== "POST") return json({ error: "not-found", message: "Not found." }, 404);

      if (pathname === "/razorpayWebhook") {
        const raw = await readBody(req);
        return await razorpayWebhook(deps(env).db, raw, req.headers.get("x-razorpay-signature") ?? "", env.RAZORPAY_WEBHOOK_SECRET);
      }

      const handlers: Record<string, (caller: Awaited<ReturnType<typeof requireCaller>>, body: Record<string, unknown>) => Promise<unknown>> = {
        "/verifyPlayPurchase": (c, b) => verifyPlayPurchase(deps(env), c, b),
        "/createOrder": (c, b) => createOrder(deps(env), c, b),
        "/createSetOrder": (c, b) => createSetOrder(deps(env), c, b),
        "/confirmPayment": (c, b) => confirmPayment(deps(env), c, b, env.RAZORPAY_KEY_SECRET),
      };
      const handler = handlers[pathname];
      if (!handler) return json({ error: "not-found", message: "Not found." }, 404);
      const caller = await requireCaller(req, env);
      return json(await handler(caller, await readJson(req)));
    } catch (e) {
      return errorResponse(e);
    }
  },

  async scheduled(event: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    if (env.TEST_MODE === "true") return; // the live Worker's crons cover the shared database
    const d = deps(env);
    if (event.cron === "*/5 * * * *") {
      ctx.waitUntil(releaseExpiredHolds(d.db).then((n) => n && console.log(`Released ${n} expired hold(s)`)));
    } else {
      ctx.waitUntil(revokeVoidedPurchases(d).then((n) => n && console.log(`Revoked ${n} purchase(s)`)));
    }
  },
} satisfies ExportedHandler<Env>;
