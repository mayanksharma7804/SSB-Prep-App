/** Server-side source of truth for prices, products and slot rules. The client never sends an amount. */

export type ServiceType = "MOCK_INTERVIEW" | "DOSSIER_ANALYSIS";
export const SERVICES: readonly ServiceType[] = ["MOCK_INTERVIEW", "DOSSIER_ANALYSIS"];

/** Prices in paise. */
export const SERVICE_PRICES: Record<ServiceType, number> = {
  MOCK_INTERVIEW: 599_00,
  DOSSIER_ANALYSIS: 199_00,
};

export const SERVICE_LABELS: Record<ServiceType, string> = {
  MOCK_INTERVIEW: "1-on-1 Mock Interview",
  DOSSIER_ANALYSIS: "Psych Dossier Analysis",
};

/** Firestore collection holding each service's requests. */
export const SERVICE_COLLECTION: Record<ServiceType, "bookings" | "dossiers"> = {
  MOCK_INTERVIEW: "bookings",
  DOSSIER_ANALYSIS: "dossiers",
};

/** Unpaid requests (and their interview slot) are held this long; Checkout is given a shorter timeout. */
export const HOLD_MINUTES = 20;
export const CHECKOUT_TIMEOUT_SECONDS = 15 * 60;

// ---- Practice sets: Google Play Billing when installed from Play, otherwise Razorpay ----
export const FREE_SETS = [1, 2];
export const MAX_SET = 6;
/** Razorpay price of one practice set, in paise. */
export const SET_PRICE = 50_00;

/** Play product id → the practice set it unlocks (TAT + WAT + SRT together), or null. */
export function setNumberForProduct(productId: string): number | null {
  const m = /^practice_set_(\d{1,3})$/.exec(productId);
  if (!m) return null;
  const n = Number(m[1]);
  return n > FREE_SETS.length && n <= MAX_SET ? n : null;
}

// ---- Interview slots (IST, 24h) ----
export const DEFAULT_SLOTS = ["21:00", "22:15"];
export const DEFAULT_DAYS = [1, 2, 3, 4, 5]; // ISO weekday: Mon=1 … Sun=7
export const BOOKING_WINDOW_DAYS = 30;
export const MIN_LEAD_HOURS = 3;

/** Converts an IST calendar date + "HH:mm" into a UTC Date. IST has no DST (fixed +05:30). */
export function istToUtc(date: string, time: string): Date {
  return new Date(`${date}T${time}:00+05:30`);
}

/** ISO weekday (Mon=1…Sun=7) of an IST calendar date. */
export function isoWeekday(date: string): number {
  const w = new Date(`${date}T12:00:00+05:30`).getUTCDay();
  return w === 0 ? 7 : w;
}

export const slotDocId = (assessorId: string, date: string, slot: string) => `${assessorId}_${date}_${slot.replace(":", "")}`;

export interface SlotConfig {
  slots?: unknown;
  days?: unknown;
}

/** Returns an error message if [date]/[slot] can't be booked with this assessor, else null. */
export function slotProblem(assessor: SlotConfig, date: string, slot: string, now = Date.now()): string | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !/^\d{2}:\d{2}$/.test(slot)) return "Please pick a date and time.";
  // Rejects impossible dates such as 2026-02-31 (which Date would silently roll over).
  const day = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(day.getTime()) || day.toISOString().slice(0, 10) !== date) return "Please pick a valid date.";
  const start = istToUtc(date, slot);
  if (Number.isNaN(start.getTime())) return "Please pick a valid time.";
  const slots = Array.isArray(assessor.slots) && assessor.slots.length ? (assessor.slots as string[]) : DEFAULT_SLOTS;
  const days = Array.isArray(assessor.days) && assessor.days.length ? (assessor.days as number[]) : DEFAULT_DAYS;
  if (!slots.includes(slot)) return "That time isn't offered.";
  if (!days.includes(isoWeekday(date))) return "That day isn't offered.";
  if (start.getTime() < now + MIN_LEAD_HOURS * 3600_000) return "Please pick a later slot.";
  if (start.getTime() > now + BOOKING_WINDOW_DAYS * 86400_000) return "That date is too far ahead.";
  return null;
}

/** Display name → "Rahul_K_Sharma" for "<Name>_Psych_Dossier.pdf". */
export function fileSafeName(name: string): string {
  const cleaned = name
    .normalize("NFKD")
    .replace(/[^\p{L}\p{N}\s-]/gu, "")
    .trim()
    .replace(/\s+/g, "_")
    .slice(0, 60);
  return cleaned.length > 0 ? cleaned : "Candidate";
}
