import { getAuth } from "firebase-admin/auth";
import { FieldValue } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { logger } from "firebase-functions";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { ENFORCE_APP_CHECK, REGION } from "./config.js";
import { slotId } from "./bookings.js";
import { db, requireUser } from "./util.js";

const RECENT_LOGIN_SECONDS = 10 * 60;

/**
 * Permanently deletes the caller's account and personal data (Play policy requirement).
 * Payment/purchase ledgers are kept for accounting but hold no personal details.
 */
export const deleteAccount = onCall({ region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, timeoutSeconds: 300 }, async (req) => {
  const caller = requireUser(req, { verified: false });
  const authTime = Number(req.auth?.token.auth_time ?? 0);
  if (Date.now() / 1000 - authTime > RECENT_LOGIN_SECONDS) {
    throw new HttpsError("failed-precondition", "requires-recent-login");
  }
  const uid = caller.uid;
  const bucket = getStorage().bucket();

  // Cancel upcoming bookings (frees the slots) and strip personal details from history.
  const bookings = await db().collection("bookings").where("userId", "==", uid).get();
  for (const doc of bookings.docs) {
    const b = doc.data();
    const upcoming = (b.status === "pending" || b.status === "confirmed") && b.startsAt?.toMillis?.() > Date.now();
    const batch = db().batch();
    if (upcoming) batch.delete(db().doc(`slots/${slotId(b.assessorId, b.date, b.slot)}`));
    batch.update(doc.ref, {
      userId: "deleted",
      name: "Deleted user",
      phone: "",
      email: "",
      piqPath: null,
      status: upcoming ? "cancelled" : b.status,
      deletedAt: FieldValue.serverTimestamp(),
    });
    await batch.commit();
  }

  const dossiers = await db().collection("dossiers").where("userId", "==", uid).get();
  for (const doc of dossiers.docs) {
    const d = doc.data();
    await doc.ref.update({ userId: "deleted", candidateName: "Deleted user", email: "", notes: "", storagePath: null, deletedAt: FieldValue.serverTimestamp() });
    if (d.feedbackPath) await bucket.file(d.feedbackPath).delete({ ignoreNotFound: true });
  }

  await Promise.all([
    bucket.deleteFiles({ prefix: `piq/${uid}/` }),
    bucket.deleteFiles({ prefix: `dossiers/${uid}/` }),
    bucket.deleteFiles({ prefix: `avatars/${uid}` }),
  ]);
  await db().recursiveDelete(db().doc(`users/${uid}`));
  await getAuth().deleteUser(uid);
  logger.info("Account deleted");
  return { ok: true };
});
