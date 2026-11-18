import { createHash } from "node:crypto";
import { androidpublisher, auth as gauth } from "@googleapis/androidpublisher";
import { FieldValue } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { z } from "zod";
import { ANDROID_PACKAGE, ENFORCE_APP_CHECK, REGION, setNumberForProduct } from "./config.js";
import { db, entitlementsRef, parse, requireUser } from "./util.js";

/** The app passes this as obfuscatedAccountId so a purchase is bound to one Firebase user. */
export function accountIdFor(uid: string): string {
  return createHash("sha256").update(uid).digest("hex").slice(0, 64);
}

function publisher() {
  // Uses the Functions runtime service account. It must be invited in Play Console
  // (Users & permissions → "View financial data" + "Manage orders").
  const authClient = new gauth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });
  return androidpublisher({ version: "v3", auth: authClient });
}

const VerifyInput = z.object({
  productId: z.string().regex(/^practice_set_\d+$/),
  purchaseToken: z.string().min(10).max(4096),
});

/**
 * Verifies a Play purchase server-side, binds it to the caller, acknowledges it and unlocks the set.
 * Safe to call repeatedly (restore purchases).
 */
export const verifyPlayPurchase = onCall({ region: REGION, enforceAppCheck: ENFORCE_APP_CHECK }, async (req) => {
  const caller = requireUser(req);
  const { productId, purchaseToken } = parse(VerifyInput, req.data);
  const setNumber = setNumberForProduct(productId);
  if (setNumber === null) throw new HttpsError("invalid-argument", "Unknown product.");

  const api = publisher();
  const { data: p } = await api.purchases.products.get({ packageName: ANDROID_PACKAGE, productId, token: purchaseToken });

  // purchaseState: 0 = purchased, 1 = canceled, 2 = pending
  if (p.purchaseState !== 0) throw new HttpsError("failed-precondition", "Purchase isn't complete.");
  if (p.obfuscatedExternalAccountId !== accountIdFor(caller.uid)) {
    throw new HttpsError("permission-denied", "This purchase belongs to another account.");
  }

  const tokenId = createHash("sha256").update(purchaseToken).digest("hex");
  const purchaseRef = db().doc(`purchases/${tokenId}`);
  await db().runTransaction(async (tx) => {
    const existing = await tx.get(purchaseRef);
    if (existing.exists && existing.data()?.uid !== caller.uid) {
      throw new HttpsError("permission-denied", "This purchase belongs to another account.");
    }
    if (!existing.exists) {
      tx.set(purchaseRef, {
        uid: caller.uid,
        productId,
        setNumber,
        orderId: p.orderId ?? null,
        purchaseToken, // needed to match voided-purchase notifications
        createdAt: FieldValue.serverTimestamp(),
      });
    }
    tx.set(
      entitlementsRef(caller.uid),
      { unlockedSets: FieldValue.arrayUnion(setNumber), updatedAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
  });

  if (p.acknowledgementState !== 1) {
    await api.purchases.products.acknowledge({ packageName: ANDROID_PACKAGE, productId, token: purchaseToken });
  }
  return { ok: true, setNumber };
});

/**
 * Real-time developer notifications (Play → Pub/Sub topic "play-rtdn").
 * Revokes a set when a one-time purchase is refunded/voided.
 */
export const playRtdn = onMessagePublished({ topic: "play-rtdn", region: REGION }, async (event) => {
  const msg = event.data.message.json as {
    packageName?: string;
    oneTimeProductNotification?: { notificationType: number; purchaseToken: string; sku: string };
    voidedPurchaseNotification?: { purchaseToken: string; productType: number };
  };
  if (msg.packageName !== ANDROID_PACKAGE) return;

  // ONE_TIME_PRODUCT_CANCELED = 2; voided purchases always revoke.
  const token =
    msg.voidedPurchaseNotification?.purchaseToken ??
    (msg.oneTimeProductNotification?.notificationType === 2 ? msg.oneTimeProductNotification.purchaseToken : undefined);
  if (!token) return;

  const tokenId = createHash("sha256").update(token).digest("hex");
  const ref = db().doc(`purchases/${tokenId}`);
  const snap = await ref.get();
  if (!snap.exists) return;
  const { uid, setNumber } = snap.data() as { uid: string; setNumber: number };
  await ref.update({ revokedAt: FieldValue.serverTimestamp() });
  await entitlementsRef(uid).set({ unlockedSets: FieldValue.arrayRemove(setNumber), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
  logger.info("Revoked set after refund/void", { setNumber });
});
