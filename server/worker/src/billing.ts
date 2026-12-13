/** ₹50 practice-set unlocks through Google Play Billing: server-side verification and refund revocation. */
import type { Caller } from "./auth.ts";
import type { PlayApi } from "./clients.ts";
import { setNumberForProduct } from "./config.ts";
import { sha256Hex } from "./crypto.ts";
import { badRequest, forbidden, precondition } from "./env.ts";
import { ConflictError, withRetry, type Db } from "./firestore.ts";

export interface BillingDeps {
  db: Db;
  play: PlayApi;
  now?: () => number;
}

/** The app passes this as obfuscatedAccountId so a purchase is bound to one Firebase user. Must match the app. */
export async function accountIdFor(uid: string): Promise<string> {
  return (await sha256Hex(uid)).slice(0, 64);
}

const entitlementsPath = (uid: string) => `users/${uid}/private/entitlements`;

/**
 * Verifies a Play purchase with Google, binds it to the caller, writes the entitlement and
 * acknowledges it (Play refunds unacknowledged purchases after 3 days). Idempotent — the app
 * calls it again on "Restore purchases".
 */
export async function verifyPlayPurchase(deps: BillingDeps, caller: Caller, body: Record<string, unknown>) {
  const { productId, purchaseToken } = body;
  if (typeof productId !== "string" || typeof purchaseToken !== "string" || purchaseToken.length < 10 || purchaseToken.length > 4096) {
    throw badRequest();
  }
  const setNumber = setNumberForProduct(productId);
  if (setNumber === null) throw badRequest("Unknown product.");

  const p = await deps.play.getProductPurchase(productId, purchaseToken);
  if (!p) throw badRequest("Google Play doesn't recognise this purchase.");
  if (p.purchaseState !== 0) throw precondition("This purchase isn't complete yet.");
  if (p.obfuscatedExternalAccountId !== (await accountIdFor(caller.uid))) throw forbidden("This purchase belongs to another account.");

  const purchasePath = `purchases/${await sha256Hex(purchaseToken)}`;
  await withRetry(async () => {
    const existing = await deps.db.get(purchasePath);
    if (existing.exists && existing.data.uid !== caller.uid) throw forbidden("This purchase belongs to another account.");
    if (existing.exists && existing.data.revokedAt) throw precondition("This purchase was refunded.");
    await deps.db.commit([
      ...(existing.exists
        ? []
        : [
            {
              path: purchasePath,
              // The token is kept so refunds (voided purchases) can be matched back to the user.
              set: { uid: caller.uid, productId, setNumber, orderId: p.orderId ?? null, purchaseToken },
              precondition: { exists: false } as const,
              transforms: [{ field: "createdAt", kind: "serverTime" } as const],
            },
          ]),
      {
        path: entitlementsPath(caller.uid),
        merge: true,
        transforms: [
          { field: "unlockedSets", kind: "arrayUnion", values: [setNumber] },
          { field: "updatedAt", kind: "serverTime" },
        ],
      },
    ]);
  });

  if (p.acknowledgementState !== 1) await deps.play.acknowledge(productId, purchaseToken);
  return { ok: true, setNumber };
}

/**
 * Hourly: revokes sets whose purchase was refunded, charged back or cancelled. (Play's real-time
 * notifications need Pub/Sub push to a paid backend, so we poll the Voided Purchases API instead.)
 */
export async function revokeVoidedPurchases(deps: BillingDeps): Promise<number> {
  const now = deps.now?.() ?? Date.now();
  const statePath = "worker_state/voided";
  const state = await deps.db.get(statePath);
  const last = typeof state.data.lastCheckMs === "number" ? state.data.lastCheckMs : 0;
  // Overlap by a day (voids can be reported late); the API only goes back 30 days.
  const start = Math.max(last - 86400_000, now - 29 * 86400_000);
  const voided = await deps.play.voidedPurchases(start);

  let revoked = 0;
  for (const v of voided) {
    const path = `purchases/${await sha256Hex(v.purchaseToken)}`;
    const doc = await deps.db.get(path);
    if (!doc.exists || doc.data.revokedAt) continue;
    const { uid, setNumber } = doc.data as { uid: string; setNumber: number };
    try {
      await deps.db.commit([
        { path, set: {}, merge: true, precondition: { updateTime: doc.updateTime! }, transforms: [{ field: "revokedAt", kind: "serverTime" }] },
        {
          path: entitlementsPath(uid),
          merge: true,
          transforms: [
            { field: "unlockedSets", kind: "arrayRemove", values: [setNumber] },
            { field: "updatedAt", kind: "serverTime" },
          ],
        },
      ]);
      revoked++;
      console.log("Revoked a refunded/voided set purchase", setNumber);
    } catch (e) {
      if (!(e instanceof ConflictError)) throw e;
    }
  }
  await deps.db.commit([{ path: statePath, set: { lastCheckMs: now }, merge: true }]);
  return revoked;
}
