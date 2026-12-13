/**
 * TESTING ONLY — shows the after-payment flow without a real payment.
 *   --list                      recent bookings/dossiers (id, status, user, created)
 *   --mark <collection>/<id>    marks that request paid exactly like the Worker would (status, telegram,
 *                               slot → booked) and tags it { test: true }
 *   --cleanup                   deletes every request tagged test: true and its slot, plus test orders/payments
 * Needs GOOGLE_APPLICATION_CREDENTIALS pointing at a service-account key with Firestore access.
 */
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getFirestore, FieldValue, Timestamp } from "firebase-admin/firestore";

initializeApp({ credential: applicationDefault(), projectId: "ssb-prep-app" });
const db = getFirestore();
const arg = (n: string) => {
  const i = process.argv.indexOf(`--${n}`);
  return i > -1 ? (process.argv[i + 1] ?? "") : undefined;
};
const slotId = (a: string, d: string, s: string) => `${a}_${d}_${s.replace(":", "")}`;

(async () => {
  if (arg("list") !== undefined) {
    for (const c of ["bookings", "dossiers"]) {
      const snap = await db.collection(c).orderBy("createdAt", "desc").limit(10).get();
      for (const d of snap.docs) {
        const x = d.data();
        const at = (x.createdAt as Timestamp | undefined)?.toDate().toISOString() ?? "?";
        console.log(`${c}/${d.id}  ${x.status}  ${x.date ?? ""} ${x.slot ?? ""}  ${at}${x.test ? "  [test]" : ""}`);
      }
    }
    return;
  }
  const mark = arg("mark");
  if (mark) {
    const [collection, id] = mark.split("/");
    if (!collection || !id || !["bookings", "dossiers"].includes(collection)) throw new Error("Use --mark bookings/<id> or dossiers/<id>");
    const ref = db.doc(`${collection}/${id}`);
    const r = (await ref.get()).data();
    if (!r) throw new Error("Not found");
    const priv = (await db.doc(`assessors_private/${r.assessorId}`).get()).data() ?? {};
    const handle = typeof priv.telegram === "string" ? "@" + priv.telegram.replace(/^@/, "") : null;
    const batch = db.batch();
    batch.update(ref, { status: "paid", telegram: handle, holdExpiresAt: null, paymentId: "pay_TEST", paidAt: FieldValue.serverTimestamp(), test: true });
    if (collection === "bookings") {
      batch.set(db.doc(`slots/${slotId(r.assessorId, r.date, r.slot)}`), {
        assessorId: r.assessorId, date: r.date, slot: r.slot, state: "booked", bookingId: id, holdExpiresAt: null,
      });
    }
    await batch.commit();
    console.log(`✓ ${mark} marked paid (test)`);
    return;
  }
  if (arg("cleanup") !== undefined) {
    for (const c of ["bookings", "dossiers"]) {
      const snap = await db.collection(c).where("test", "==", true).get();
      for (const d of snap.docs) {
        const x = d.data();
        if (c === "bookings") {
          const s = db.doc(`slots/${slotId(x.assessorId, x.date, x.slot)}`);
          if ((await s.get()).data()?.bookingId === d.id) await s.delete();
        }
        await d.ref.delete();
        console.log(`✓ deleted ${c}/${d.id}`);
      }
    }
    // Ledger docs created by the TEST Worker (Razorpay test mode) are tagged too.
    // Sets unlocked by TEST payments are locked again.
    const setPays = await db.collection("payments").where("test", "==", true).get();
    for (const d of setPays.docs) {
      const x = d.data();
      if (x.kind === "practice_set" && typeof x.uid === "string" && typeof x.set === "number") {
        await db.doc(`users/${x.uid}/private/entitlements`).set({ unlockedSets: FieldValue.arrayRemove(x.set) }, { merge: true });
        console.log(`✓ re-locked set ${x.set} (test purchase)`);
      }
    }
    for (const c of ["orders", "payments"]) {
      const snap = await db.collection(c).where("test", "==", true).get();
      for (const d of snap.docs) await d.ref.delete();
      if (snap.size) console.log(`✓ deleted ${snap.size} test ${c}`);
    }
    return;
  }
  console.log("Use --list, --mark <collection>/<id> or --cleanup");
})().catch((e) => {
  console.error(e.message ?? e);
  process.exit(1);
});
