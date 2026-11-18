/**
 * Security-rules tests. Run with:  npm run test:rules   (starts Firestore + Storage emulators)
 */
import { after, before, beforeEach, describe, it } from "node:test";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  type RulesTestEnvironment,
} from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc, updateDoc, collection, query, where, getDocs, serverTimestamp, deleteDoc } from "firebase/firestore";
import { ref, uploadBytes, getBytes } from "firebase/storage";

let env: RulesTestEnvironment;
const root = resolve(__dirname, "..", "..");

const ALICE = "alice";
const BOB = "bob";
const verified = { email_verified: true, email: "a@example.com" };
const assessorToken = (assessorId: string) => ({ ...verified, role: "assessor", assessorId });

const pdf = (bytes = 1024) => new Uint8Array(bytes);
const BOOKING_ID = "booking-0000000000001";
const DOSSIER_ID = "dossier-0000000000001";

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-ssbprep",
    firestore: { rules: readFileSync(resolve(root, "firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
    storage: { rules: readFileSync(resolve(root, "storage.rules"), "utf8"), host: "127.0.0.1", port: 9199 },
  });
});

after(async () => {
  await env?.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
  await env.clearStorage();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, `users/${ALICE}/private/entitlements`), { unlockedSets: [3], interviewCredits: 1 });
    await setDoc(doc(db, `bookings/${BOOKING_ID}`), { userId: ALICE, assessorId: "mayank", date: "2026-12-01", slot: "21:00", name: "Alice", phone: "9999999999" });
    await setDoc(doc(db, `dossiers/${DOSSIER_ID}`), { userId: ALICE, assessorId: "mayank", status: "submitted" });
    await setDoc(doc(db, `assessors/mayank`), { name: "Mayank Sharma", active: true });
    await setDoc(doc(db, `assessors_private/mayank`), { email: "secret@example.com" });
    await setDoc(doc(db, `slots/mayank_2026-12-01_2100`), { assessorId: "mayank", date: "2026-12-01", slot: "21:00", taken: true });
    await setDoc(doc(db, `orders/order_abc`), { uid: ALICE, amount: 59900 });
  });
});

describe("Firestore: user profile", () => {
  it("owner can write allowed profile fields", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(setDoc(doc(db, `users/${ALICE}`), { name: "Alice", heightCm: 175, onboarded: true, updatedAt: serverTimestamp() }));
  });
  it("owner cannot grant themselves payment flags", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertFails(setDoc(doc(db, `users/${ALICE}`), { name: "Alice", isPaid: true }));
    await assertFails(setDoc(doc(db, `users/${ALICE}`), { unlockedSets: [3, 4, 5, 6] }));
  });
  it("rejects out-of-range values", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertFails(setDoc(doc(db, `users/${ALICE}`), { heightCm: 999 }));
    await assertFails(setDoc(doc(db, `users/${ALICE}`), { name: "x".repeat(61) }));
  });
  it("cannot read or write someone else's profile", async () => {
    const db = env.authenticatedContext(BOB, verified).firestore();
    await assertFails(getDoc(doc(db, `users/${ALICE}`)));
    await assertFails(setDoc(doc(db, `users/${ALICE}`), { name: "Hacked" }));
  });
  it("unauthenticated users get nothing", async () => {
    const db = env.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(db, `users/${ALICE}`)));
    await assertFails(getDoc(doc(db, `assessors/mayank`)));
  });
});

describe("Firestore: entitlements", () => {
  it("owner can read but never write entitlements", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(getDoc(doc(db, `users/${ALICE}/private/entitlements`)));
    await assertFails(updateDoc(doc(db, `users/${ALICE}/private/entitlements`), { interviewCredits: 99 }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/private/entitlements`), { unlockedSets: [3, 4, 5, 6] }));
  });
  it("others cannot read entitlements", async () => {
    const db = env.authenticatedContext(BOB, verified).firestore();
    await assertFails(getDoc(doc(db, `users/${ALICE}/private/entitlements`)));
  });
});

describe("Firestore: bookings & dossiers", () => {
  it("owner can read own booking; nobody can write", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(getDoc(doc(db, `bookings/${BOOKING_ID}`)));
    await assertFails(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { status: "confirmed" }));
    await assertFails(setDoc(doc(db, `bookings/new-booking-000000001`), { userId: ALICE, assessorId: "mayank" }));
  });
  it("other users cannot read the booking (phone numbers are private)", async () => {
    const db = env.authenticatedContext(BOB, verified).firestore();
    await assertFails(getDoc(doc(db, `bookings/${BOOKING_ID}`)));
    await assertFails(getDocs(query(collection(db, "bookings"), where("date", "==", "2026-12-01"))));
  });
  it("assigned assessor can read; a different assessor cannot", async () => {
    await assertSucceeds(getDoc(doc(env.authenticatedContext("m", assessorToken("mayank")).firestore(), `bookings/${BOOKING_ID}`)));
    await assertFails(getDoc(doc(env.authenticatedContext("o", assessorToken("other")).firestore(), `bookings/${BOOKING_ID}`)));
    await assertSucceeds(getDoc(doc(env.authenticatedContext("m", assessorToken("mayank")).firestore(), `dossiers/${DOSSIER_ID}`)));
    await assertFails(getDoc(doc(env.authenticatedContext("o", assessorToken("other")).firestore(), `dossiers/${DOSSIER_ID}`)));
  });
  it("assessor cannot write bookings directly (must use the function)", async () => {
    const db = env.authenticatedContext("m", assessorToken("mayank")).firestore();
    await assertFails(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { status: "confirmed" }));
  });
});

describe("Firestore: assessors, slots, orders, ledgers", () => {
  it("assessor contact details are never readable", async () => {
    await assertFails(getDoc(doc(env.authenticatedContext(ALICE, verified).firestore(), `assessors_private/mayank`)));
    await assertFails(getDoc(doc(env.authenticatedContext("m", assessorToken("mayank")).firestore(), `assessors_private/mayank`)));
  });
  it("slots are readable but not writable", async () => {
    const db = env.authenticatedContext(BOB, verified).firestore();
    await assertSucceeds(getDoc(doc(db, `slots/mayank_2026-12-01_2100`)));
    await assertFails(deleteDoc(doc(db, `slots/mayank_2026-12-01_2100`)));
    await assertFails(setDoc(doc(db, `slots/mayank_2026-12-02_2100`), { taken: true }));
  });
  it("orders readable only by owner; payments never", async () => {
    await assertSucceeds(getDoc(doc(env.authenticatedContext(ALICE, verified).firestore(), `orders/order_abc`)));
    await assertFails(getDoc(doc(env.authenticatedContext(BOB, verified).firestore(), `orders/order_abc`)));
    await assertFails(getDoc(doc(env.authenticatedContext(ALICE, verified).firestore(), `payments/pay_x`)));
  });
  it("device tokens: owner can register, nobody can read", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(setDoc(doc(db, `users/${ALICE}/tokens/tok123`), { createdAt: serverTimestamp(), platform: "android" }));
    await assertFails(getDoc(doc(db, `users/${ALICE}/tokens/tok123`)));
    await assertFails(setDoc(doc(env.authenticatedContext(BOB, verified).firestore(), `users/${ALICE}/tokens/evil`), { createdAt: serverTimestamp() }));
  });
});

describe("Storage", () => {
  const meta = { contentType: "application/pdf" };

  it("owner can upload a dossier PDF once", async () => {
    const st = env.authenticatedContext(ALICE, verified).storage();
    await assertSucceeds(uploadBytes(ref(st, `dossiers/${ALICE}/${DOSSIER_ID}.pdf`), pdf(), meta));
    await assertFails(uploadBytes(ref(st, `dossiers/${ALICE}/${DOSSIER_ID}.pdf`), pdf(), meta));
  });
  it("rejects wrong owner, non-PDF, oversized and badly named uploads", async () => {
    const st = env.authenticatedContext(BOB, verified).storage();
    await assertFails(uploadBytes(ref(st, `dossiers/${ALICE}/${DOSSIER_ID}.pdf`), pdf(), meta));
    const own = env.authenticatedContext(ALICE, verified).storage();
    await assertFails(uploadBytes(ref(own, `dossiers/${ALICE}/abcdefghijklmnop01.pdf`), pdf(), { contentType: "image/png" }));
    await assertFails(uploadBytes(ref(own, `dossiers/${ALICE}/abcdefghijklmnop02.pdf`), pdf(10 * 1024 * 1024 + 1), meta));
    await assertFails(uploadBytes(ref(own, `dossiers/${ALICE}/../evil.pdf`), pdf(), meta));
  });
  it("assigned assessor can read the dossier; others cannot", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await uploadBytes(ref(ctx.storage(), `dossiers/${ALICE}/${DOSSIER_ID}.pdf`), pdf(), meta);
    });
    await assertSucceeds(getBytes(ref(env.authenticatedContext("m", assessorToken("mayank")).storage(), `dossiers/${ALICE}/${DOSSIER_ID}.pdf`)));
    await assertFails(getBytes(ref(env.authenticatedContext("o", assessorToken("other")).storage(), `dossiers/${ALICE}/${DOSSIER_ID}.pdf`)));
    await assertFails(getBytes(ref(env.authenticatedContext(BOB, verified).storage(), `dossiers/${ALICE}/${DOSSIER_ID}.pdf`)));
  });
  it("only the assigned assessor can upload feedback; the candidate can read it", async () => {
    await assertFails(uploadBytes(ref(env.authenticatedContext("o", assessorToken("other")).storage(), `feedback/${DOSSIER_ID}.pdf`), pdf(), meta));
    await assertFails(uploadBytes(ref(env.authenticatedContext(ALICE, verified).storage(), `feedback/${DOSSIER_ID}.pdf`), pdf(), meta));
    await assertSucceeds(uploadBytes(ref(env.authenticatedContext("m", assessorToken("mayank")).storage(), `feedback/${DOSSIER_ID}.pdf`), pdf(), meta));
    await assertSucceeds(getBytes(ref(env.authenticatedContext(ALICE, verified).storage(), `feedback/${DOSSIER_ID}.pdf`)));
    await assertFails(getBytes(ref(env.authenticatedContext(BOB, verified).storage(), `feedback/${DOSSIER_ID}.pdf`)));
  });
  it("paid practice content is readable only once unlocked", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await uploadBytes(ref(ctx.storage(), `practice/3/wat.json`), new TextEncoder().encode("[]"), { contentType: "application/json" });
      await uploadBytes(ref(ctx.storage(), `practice/4/wat.json`), new TextEncoder().encode("[]"), { contentType: "application/json" });
    });
    const alice = env.authenticatedContext(ALICE, verified).storage();
    await assertSucceeds(getBytes(ref(alice, `practice/3/wat.json`)));
    await assertFails(getBytes(ref(alice, `practice/4/wat.json`)));
    await assertFails(getBytes(ref(env.authenticatedContext(BOB, verified).storage(), `practice/3/wat.json`)));
    await assertFails(uploadBytes(ref(alice, `practice/4/wat.json`), new TextEncoder().encode("[]")));
  });
  it("anything outside known paths is closed", async () => {
    const st = env.authenticatedContext(ALICE, verified).storage();
    await assertFails(uploadBytes(ref(st, `random/file.txt`), new TextEncoder().encode("x")));
  });
});
