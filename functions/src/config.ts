import { defineSecret, defineBoolean, defineString } from "firebase-functions/params";

/** All callables run in Mumbai, close to users. The Android client must use the same region. */
export const REGION = "asia-south1";
export const TIMEZONE = "Asia/Kolkata";
export const ANDROID_PACKAGE = "com.ssbprep";

// ---- Secrets (set with `firebase functions:secrets:set NAME`; never committed) ----
export const RAZORPAY_KEY_ID = defineSecret("RAZORPAY_KEY_ID");
export const RAZORPAY_KEY_SECRET = defineSecret("RAZORPAY_KEY_SECRET");
export const RAZORPAY_WEBHOOK_SECRET = defineSecret("RAZORPAY_WEBHOOK_SECRET");
export const MAIL_USER = defineSecret("MAIL_USER"); // Gmail/Workspace address used as sender
export const MAIL_PASS = defineSecret("MAIL_PASS"); // App password for that account

// ---- Params ----
/** Keep true in production. Only set false temporarily while wiring up App Check debug tokens. */
export const ENFORCE_APP_CHECK = defineBoolean("ENFORCE_APP_CHECK", { default: true });
/** Comma-separated RSS feeds for the defence news brief. */
export const NEWS_FEEDS = defineString("NEWS_FEEDS", {
  default:
    "https://news.google.com/rss/search?q=%22Indian+Army%22+OR+%22Indian+Navy%22+OR+%22Indian+Air+Force%22+OR+DRDO&hl=en-IN&gl=IN&ceid=IN:en",
});

// ---- Services sold via Razorpay (human services delivered outside the app) ----
export type ServiceType = "MOCK_INTERVIEW" | "DOSSIER_ANALYSIS";

/** Prices in paise. The server is the only source of truth — the client never sends an amount. */
export const SERVICE_PRICES: Record<ServiceType, number> = {
  MOCK_INTERVIEW: 599_00,
  DOSSIER_ANALYSIS: 199_00,
};

export const SERVICE_LABELS: Record<ServiceType, string> = {
  MOCK_INTERVIEW: "1-on-1 Mock Interview",
  DOSSIER_ANALYSIS: "Psych Dossier Analysis",
};

/** Credit counter each service grants on users/{uid}/private/entitlements. */
export const SERVICE_CREDIT_FIELD: Record<ServiceType, "interviewCredits" | "dossierCredits"> = {
  MOCK_INTERVIEW: "interviewCredits",
  DOSSIER_ANALYSIS: "dossierCredits",
};

// ---- Practice sets sold via Google Play Billing ----
export const FREE_SETS = [1, 2];
export const MAX_SET = 6;
/** Play product id → practice set number it unlocks (for TAT + WAT + SRT together). */
export function setNumberForProduct(productId: string): number | null {
  const m = /^practice_set_(\d+)$/.exec(productId);
  if (!m) return null;
  const n = Number(m[1]);
  return n > FREE_SETS.length && n <= MAX_SET ? n : null;
}

// ---- Interview slots (IST, 24h) ----
export const DEFAULT_SLOTS = ["21:00", "22:15"];
export const DEFAULT_DAYS = [1, 2, 3, 4, 5]; // ISO weekday: Mon=1 … Sun=7
export const BOOKING_WINDOW_DAYS = 30;
export const MIN_LEAD_HOURS = 3;

// ---- Uploads ----
export const MAX_PDF_BYTES = 10 * 1024 * 1024;
