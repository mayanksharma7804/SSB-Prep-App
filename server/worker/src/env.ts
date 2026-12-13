/** Bindings from wrangler.toml [vars] and `wrangler secret put`. */
export interface Env {
  FIREBASE_PROJECT_ID: string;
  FIREBASE_PROJECT_NUMBER: string;
  ANDROID_PACKAGE: string;
  ENFORCE_APP_CHECK: string;
  /** "true" on the test deployment (Razorpay test keys): every order/request it creates is tagged test: true. */
  TEST_MODE?: string;

  RAZORPAY_KEY_ID: string;
  RAZORPAY_KEY_SECRET: string;
  RAZORPAY_WEBHOOK_SECRET: string;
  /** The whole JSON key file of the Google Cloud service account (Firestore + Play Developer API). */
  GCP_SERVICE_ACCOUNT_JSON: string;
}

/** An error with an HTTP status and a machine-readable code, returned to the app as JSON. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message);
  }
}

export const badRequest = (message = "Invalid request.") => new ApiError(400, "invalid-argument", message);
export const forbidden = (message = "Not allowed.") => new ApiError(403, "permission-denied", message);
export const precondition = (message: string) => new ApiError(412, "failed-precondition", message);
export const unavailable = (message = "Service is busy. Please try again.") => new ApiError(503, "unavailable", message);

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export function errorResponse(e: unknown): Response {
  if (e instanceof ApiError) return json({ error: e.code, message: e.message }, e.status);
  console.error("Unhandled error", (e as Error)?.stack ?? String(e));
  return json({ error: "internal", message: "Something went wrong. Please try again." }, 500);
}
