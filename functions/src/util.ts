import { HttpsError, type CallableRequest } from "firebase-functions/v2/https";
import { getFirestore } from "firebase-admin/firestore";
import { z } from "zod";
import { TIMEZONE } from "./config.js";

export const db = () => getFirestore();

export type Role = "admin" | "assessor" | undefined;

export interface Caller {
  uid: string;
  email?: string;
  emailVerified: boolean;
  role: Role;
  assessorId?: string;
}

/** Requires a signed-in user with a verified email (Google accounts are always verified). */
export function requireUser(req: CallableRequest<unknown>, opts: { verified?: boolean } = { verified: true }): Caller {
  const auth = req.auth;
  if (!auth) throw new HttpsError("unauthenticated", "Please sign in.");
  const token = auth.token;
  const caller: Caller = {
    uid: auth.uid,
    email: token.email,
    emailVerified: token.email_verified === true,
    role: token.role === "admin" || token.role === "assessor" ? token.role : undefined,
    assessorId: typeof token.assessorId === "string" ? token.assessorId : undefined,
  };
  if (opts.verified !== false && !caller.emailVerified) {
    throw new HttpsError("failed-precondition", "Please verify your email first.");
  }
  return caller;
}

export function requireStaff(caller: Caller): void {
  if (caller.role !== "admin" && caller.role !== "assessor") {
    throw new HttpsError("permission-denied", "Not allowed.");
  }
}

/** An assessor may only act on items assigned to them; admins may act on anything. */
export function assertCanActOn(caller: Caller, assessorId: string): void {
  if (caller.role === "admin") return;
  if (caller.role === "assessor" && caller.assessorId === assessorId) return;
  throw new HttpsError("permission-denied", "Not allowed.");
}

export function parse<T extends z.ZodType>(schema: T, data: unknown): z.infer<T> {
  const r = schema.safeParse(data);
  if (!r.success) {
    throw new HttpsError("invalid-argument", "Invalid request.", r.error.issues.map((i) => i.path.join(".") + ": " + i.message));
  }
  return r.data;
}

/** "yyyy-MM-dd" for a Date in IST. */
export function istDate(d: Date): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: TIMEZONE, year: "numeric", month: "2-digit", day: "2-digit" }).format(d);
}

/** Converts an IST calendar date + "HH:mm" into a UTC Date. IST has no DST (fixed +05:30). */
export function istToUtc(date: string, time: string): Date {
  return new Date(`${date}T${time}:00+05:30`);
}

/** ISO weekday (Mon=1…Sun=7) of an IST calendar date. */
export function isoWeekday(date: string): number {
  const d = new Date(`${date}T12:00:00+05:30`);
  const w = d.getUTCDay();
  return w === 0 ? 7 : w;
}

/** Safe file-name fragment from a person's name: "Rahul K. Sharma" → "Rahul_K_Sharma". */
export function fileSafeName(name: string): string {
  const cleaned = name
    .normalize("NFKD")
    .replace(/[^\p{L}\p{N}\s-]/gu, "")
    .trim()
    .replace(/\s+/g, "_")
    .slice(0, 60);
  return cleaned.length > 0 ? cleaned : "Candidate";
}

export function escapeHtml(s: string): string {
  return s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);
}

export const entitlementsRef = (uid: string) => db().doc(`users/${uid}/private/entitlements`);
