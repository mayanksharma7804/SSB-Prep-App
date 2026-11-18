import { FieldValue } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { getAuth } from "firebase-admin/auth";
import { logger } from "firebase-functions";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { z } from "zod";
import {
  BOOKING_WINDOW_DAYS,
  DEFAULT_DAYS,
  DEFAULT_SLOTS,
  ENFORCE_APP_CHECK,
  MAIL_PASS,
  MAIL_USER,
  MAX_PDF_BYTES,
  MIN_LEAD_HOURS,
  REGION,
} from "./config.js";
import { sendMail } from "./mail.js";
import { notifyUser } from "./notify.js";
import { assertCanActOn, db, entitlementsRef, escapeHtml, fileSafeName, isoWeekday, istToUtc, parse, requireStaff, requireUser } from "./util.js";

export const ClientId = z.string().regex(/^[A-Za-z0-9-]{16,40}$/);

const BookInput = z.object({
  bookingId: ClientId,
  assessorId: z.string().regex(/^[A-Za-z0-9_-]{1,64}$/),
  date: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  slot: z.string().regex(/^\d{2}:\d{2}$/),
  name: z.string().trim().min(2).max(60),
  phone: z.string().regex(/^[6-9]\d{9}$/, "10-digit Indian mobile number"),
  entry: z.string().trim().min(2).max(40),
  hasPiq: z.boolean(),
});

export const slotId = (assessorId: string, date: string, slot: string) => `${assessorId}_${date}_${slot.replace(":", "")}`;

/** Books an interview slot, consuming one interview credit. Atomic: no double booking, no free bookings. */
export const bookSlot = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [MAIL_USER, MAIL_PASS] },
  async (req) => {
    const caller = requireUser(req);
    const input = parse(BookInput, req.data);

    const assessorSnap = await db().doc(`assessors/${input.assessorId}`).get();
    const assessor = assessorSnap.data();
    if (!assessorSnap.exists || assessor?.active !== true || !assessor.services?.includes("MOCK_INTERVIEW")) {
      throw new HttpsError("failed-precondition", "This assessor isn't taking interviews right now.");
    }
    const slots: string[] = Array.isArray(assessor.slots) && assessor.slots.length ? assessor.slots : DEFAULT_SLOTS;
    const days: number[] = Array.isArray(assessor.days) && assessor.days.length ? assessor.days : DEFAULT_DAYS;
    if (!slots.includes(input.slot)) throw new HttpsError("invalid-argument", "That time isn't offered.");
    if (!days.includes(isoWeekday(input.date))) throw new HttpsError("invalid-argument", "That day isn't offered.");

    const start = istToUtc(input.date, input.slot);
    const now = Date.now();
    if (start.getTime() < now + MIN_LEAD_HOURS * 3600_000) throw new HttpsError("invalid-argument", "Please pick a later slot.");
    if (start.getTime() > now + BOOKING_WINDOW_DAYS * 86400_000) throw new HttpsError("invalid-argument", "That date is too far ahead.");

    let piqPath: string | null = null;
    if (input.hasPiq) {
      piqPath = `piq/${caller.uid}/${input.bookingId}.pdf`;
      const piqFile = getStorage().bucket().file(piqPath);
      const [exists] = await piqFile.exists();
      if (!exists) throw new HttpsError("failed-precondition", "PIQ upload not found. Please upload it again.");
      const [meta] = await piqFile.getMetadata();
      if (meta.contentType !== "application/pdf" || Number(meta.size) > MAX_PDF_BYTES) {
        throw new HttpsError("invalid-argument", "PIQ must be a PDF under 10 MB.");
      }
    }

    const bookingRef = db().doc(`bookings/${input.bookingId}`);
    const slotRef = db().doc(`slots/${slotId(input.assessorId, input.date, input.slot)}`);
    await db().runTransaction(async (tx) => {
      const [ent, slotSnap, existing] = await Promise.all([tx.get(entitlementsRef(caller.uid)), tx.get(slotRef), tx.get(bookingRef)]);
      if (existing.exists) throw new HttpsError("already-exists", "This booking was already submitted.");
      if ((ent.data()?.interviewCredits ?? 0) < 1) throw new HttpsError("failed-precondition", "Please complete payment first.");
      if (slotSnap.exists && slotSnap.data()?.taken === true) throw new HttpsError("aborted", "Sorry, that slot was just taken. Please pick another.");

      tx.set(slotRef, { assessorId: input.assessorId, date: input.date, slot: input.slot, taken: true, startsAt: start });
      tx.set(bookingRef, {
        userId: caller.uid,
        assessorId: input.assessorId,
        assessorName: assessor.name ?? "",
        name: input.name,
        phone: input.phone,
        email: caller.email ?? "",
        entry: input.entry,
        date: input.date,
        slot: input.slot,
        startsAt: start,
        piqPath,
        status: "pending",
        meetLink: null,
        createdAt: FieldValue.serverTimestamp(),
      });
      tx.update(entitlementsRef(caller.uid), { interviewCredits: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() });
    });

    // Side effects after commit — failures here never undo the booking.
    const priv = (await db().doc(`assessors_private/${input.assessorId}`).get()).data();
    if (priv?.email) {
      const attachments = [];
      if (piqPath) {
        const [buf] = await getStorage().bucket().file(piqPath).download();
        attachments.push({ filename: `${fileSafeName(input.name)}_PIQ.pdf`, content: buf, contentType: "application/pdf" });
      }
      await sendMail(
        priv.email,
        `New mock interview: ${input.name} · ${input.date} ${input.slot} IST`,
        `<p>A new mock interview has been booked with you.</p>
         <table cellpadding="4">
           <tr><td><b>Candidate</b></td><td>${escapeHtml(input.name)}</td></tr>
           <tr><td><b>Entry</b></td><td>${escapeHtml(input.entry)}</td></tr>
           <tr><td><b>Phone</b></td><td>${escapeHtml(input.phone)}</td></tr>
           <tr><td><b>Email</b></td><td>${escapeHtml(caller.email ?? "")}</td></tr>
           <tr><td><b>When</b></td><td>${escapeHtml(input.date)} at ${escapeHtml(input.slot)} IST</td></tr>
           <tr><td><b>Booking ID</b></td><td>${escapeHtml(input.bookingId)}</td></tr>
         </table>
         <p>Open the SSB Prep app → Profile → Assessor panel to confirm and add the meeting link.</p>`,
        attachments,
      );
    }
    await notifyUser(caller.uid, "Interview booked", `${input.date} at ${input.slot} IST. You'll get the meeting link once your assessor confirms.`, {
      type: "booking",
      id: input.bookingId,
    });
    return { ok: true, bookingId: input.bookingId };
  },
);

// ------------------------------------------------------------------------------------------

const UpdateInput = z.object({
  bookingId: ClientId,
  status: z.enum(["confirmed", "completed", "cancelled", "no_show"]),
  meetLink: z
    .string()
    .url()
    .max(300)
    .refine((u) => /^https:\/\/(meet\.google\.com|([a-z0-9-]+\.)?zoom\.us|teams\.microsoft\.com)\//.test(u), "Use a Google Meet, Zoom or Teams link")
    .optional(),
  note: z.string().max(2000).optional(),
});

/** Assessor/admin updates a booking. Cancelling releases the slot and returns the user's credit. */
export const assessorUpdateBooking = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [MAIL_USER, MAIL_PASS] },
  async (req) => {
    const caller = requireUser(req);
    requireStaff(caller);
    const input = parse(UpdateInput, req.data);
    if (input.status === "confirmed" && !input.meetLink) throw new HttpsError("invalid-argument", "Add the meeting link to confirm.");

    const ref = db().doc(`bookings/${input.bookingId}`);
    const booking = await db().runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) throw new HttpsError("not-found", "Booking not found.");
      const b = snap.data()!;
      assertCanActOn(caller, b.assessorId);
      if (b.status === "cancelled" || b.status === "completed") throw new HttpsError("failed-precondition", "This booking is closed.");

      const update: Record<string, unknown> = { status: input.status, updatedAt: FieldValue.serverTimestamp() };
      if (input.meetLink) update.meetLink = input.meetLink;
      if (input.note !== undefined) update.assessorNote = input.note;
      tx.update(ref, update);

      if (input.status === "cancelled") {
        tx.delete(db().doc(`slots/${slotId(b.assessorId, b.date, b.slot)}`));
        tx.set(entitlementsRef(b.userId), { interviewCredits: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      }
      return b;
    });

    const messages: Record<string, [string, string]> = {
      confirmed: ["Interview confirmed", `${booking.date} at ${booking.slot} IST. Your meeting link is in My Services.`],
      completed: ["Interview completed", "Your assessor has marked the interview complete. Check My Services for notes."],
      cancelled: ["Interview cancelled", "Your assessor had to cancel. Your credit is back — please book another slot."],
      no_show: ["Interview missed", "You were marked absent. Contact support if this is a mistake."],
    };
    const [title, body] = messages[input.status];
    await notifyUser(booking.userId, title, body, { type: "booking", id: input.bookingId });
    try {
      const user = await getAuth().getUser(booking.userId);
      if (user.email) {
        const link = input.meetLink ? `<p><b>Meeting link:</b> <a href="${escapeHtml(input.meetLink)}">${escapeHtml(input.meetLink)}</a></p>` : "";
        await sendMail(user.email, `SSB Prep · ${title}`, `<p>${escapeHtml(body)}</p>${link}`);
      }
    } catch (e) {
      logger.warn("Could not email user", { error: (e as Error).message });
    }
    return { ok: true };
  },
);
