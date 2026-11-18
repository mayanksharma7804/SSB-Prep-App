import { FieldValue } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { getAuth } from "firebase-admin/auth";
import { logger } from "firebase-functions";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { z } from "zod";
import { ENFORCE_APP_CHECK, MAIL_PASS, MAIL_USER, MAX_PDF_BYTES, REGION } from "./config.js";
import { ClientId } from "./bookings.js";
import { sendMail } from "./mail.js";
import { notifyUser } from "./notify.js";
import { assertCanActOn, db, entitlementsRef, escapeHtml, fileSafeName, parse, requireStaff, requireUser } from "./util.js";

const SubmitInput = z.object({
  requestId: ClientId,
  assessorId: z.string().regex(/^[A-Za-z0-9_-]{1,64}$/),
  candidateName: z.string().trim().min(2).max(60),
  notes: z.string().trim().max(1000).optional(),
});

/**
 * Submits an uploaded dossier PDF for review, consuming one dossier credit, and emails it to the
 * chosen assessor as "<Name>_Psych_Dossier.pdf".
 */
export const submitDossier = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [MAIL_USER, MAIL_PASS], memory: "512MiB" },
  async (req) => {
    const caller = requireUser(req);
    const input = parse(SubmitInput, req.data);

    const assessorSnap = await db().doc(`assessors/${input.assessorId}`).get();
    const assessor = assessorSnap.data();
    if (!assessorSnap.exists || assessor?.active !== true || !assessor.services?.includes("DOSSIER_ANALYSIS")) {
      throw new HttpsError("failed-precondition", "This assessor isn't reviewing dossiers right now.");
    }

    const path = `dossiers/${caller.uid}/${input.requestId}.pdf`;
    const file = getStorage().bucket().file(path);
    const [exists] = await file.exists();
    if (!exists) throw new HttpsError("failed-precondition", "Upload not found. Please upload your PDF again.");
    const [meta] = await file.getMetadata();
    if (meta.contentType !== "application/pdf" || Number(meta.size) > MAX_PDF_BYTES) {
      throw new HttpsError("invalid-argument", "Please upload a PDF under 10 MB.");
    }

    const fileName = `${fileSafeName(input.candidateName)}_Psych_Dossier.pdf`;
    const ref = db().doc(`dossiers/${input.requestId}`);
    await db().runTransaction(async (tx) => {
      const [ent, existing] = await Promise.all([tx.get(entitlementsRef(caller.uid)), tx.get(ref)]);
      if (existing.exists) throw new HttpsError("already-exists", "Already submitted.");
      if ((ent.data()?.dossierCredits ?? 0) < 1) throw new HttpsError("failed-precondition", "Please complete payment first.");
      tx.set(ref, {
        userId: caller.uid,
        assessorId: input.assessorId,
        assessorName: assessor.name ?? "",
        candidateName: input.candidateName,
        email: caller.email ?? "",
        notes: input.notes ?? "",
        storagePath: path,
        fileName,
        status: "submitted",
        feedbackPath: null,
        feedbackNote: null,
        createdAt: FieldValue.serverTimestamp(),
      });
      tx.update(entitlementsRef(caller.uid), { dossierCredits: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() });
    });

    const priv = (await db().doc(`assessors_private/${input.assessorId}`).get()).data();
    if (priv?.email) {
      const [buf] = await file.download();
      const sent = await sendMail(
        priv.email,
        `Psych dossier for review: ${input.candidateName}`,
        `<p>A new psych dossier has been submitted for your review.</p>
         <table cellpadding="4">
           <tr><td><b>Candidate</b></td><td>${escapeHtml(input.candidateName)}</td></tr>
           <tr><td><b>Email</b></td><td>${escapeHtml(caller.email ?? "")}</td></tr>
           <tr><td><b>Request ID</b></td><td>${escapeHtml(input.requestId)}</td></tr>
           ${input.notes ? `<tr><td><b>Notes</b></td><td>${escapeHtml(input.notes)}</td></tr>` : ""}
         </table>
         <p>The dossier is attached as <b>${escapeHtml(fileName)}</b>. When your review is ready, upload the feedback PDF
         from the SSB Prep app → Profile → Assessor panel.</p>`,
        [{ filename: fileName, content: buf, contentType: "application/pdf" }],
      );
      if (!sent) logger.error("Dossier email failed — assessor can still download it from the panel", { requestId: input.requestId });
    } else {
      logger.error("Assessor has no private email configured", { assessorId: input.assessorId });
    }
    await notifyUser(caller.uid, "Dossier submitted", `${assessor.name ?? "Your assessor"} will review it and send feedback here.`, {
      type: "dossier",
      id: input.requestId,
    });
    return { ok: true, requestId: input.requestId };
  },
);

const CompleteInput = z.object({
  requestId: ClientId,
  note: z.string().trim().max(5000).optional(),
  hasFeedbackFile: z.boolean(),
});

/** Assessor marks a dossier reviewed, with a feedback PDF (uploaded to feedback/{id}.pdf) and/or a note. */
export const completeDossier = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [MAIL_USER, MAIL_PASS] },
  async (req) => {
    const caller = requireUser(req);
    requireStaff(caller);
    const input = parse(CompleteInput, req.data);
    if (!input.hasFeedbackFile && !input.note) throw new HttpsError("invalid-argument", "Add a feedback PDF or a note.");

    const ref = db().doc(`dossiers/${input.requestId}`);
    const snap = await ref.get();
    if (!snap.exists) throw new HttpsError("not-found", "Request not found.");
    const d = snap.data()!;
    assertCanActOn(caller, d.assessorId);

    let feedbackPath: string | null = null;
    if (input.hasFeedbackFile) {
      feedbackPath = `feedback/${input.requestId}.pdf`;
      const [exists] = await getStorage().bucket().file(feedbackPath).exists();
      if (!exists) throw new HttpsError("failed-precondition", "Feedback upload not found.");
    }
    await ref.update({
      status: "completed",
      feedbackPath,
      feedbackNote: input.note ?? null,
      completedAt: FieldValue.serverTimestamp(),
    });

    await notifyUser(d.userId, "Dossier feedback ready", "Your assessor's feedback is waiting in My Services.", { type: "dossier", id: input.requestId });
    try {
      const user = await getAuth().getUser(d.userId);
      if (user.email) {
        await sendMail(user.email, "SSB Prep · Your dossier feedback is ready", "<p>Open the SSB Prep app → My Services to read your assessor's feedback.</p>");
      }
    } catch (e) {
      logger.warn("Could not email user", { error: (e as Error).message });
    }
    return { ok: true };
  },
);
