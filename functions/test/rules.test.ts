/**
 * Firestore security-rules tests (Spark plan: no Cloud Storage). Run with:  npm run test:rules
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
import { doc, getDoc, setDoc, updateDoc, collection, query, where, getDocs, serverTimestamp, deleteDoc, Bytes } from "firebase/firestore";

let env: RulesTestEnvironment;
const root = resolve(__dirname, "..", "..");

const ALICE = "alice";
const BOB = "bob";
const verified = { email_verified: true, email: "a@example.com" };
const assessorToken = (assessorId: string) => ({ ...verified, role: "assessor", assessorId });

const jpeg = (size: number) => Bytes.fromUint8Array(new Uint8Array(size));
const BOOKING_ID = "booking-0000000000001";
const DOSSIER_ID = "dossier-0000000000001";

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-ssbprep",
    firestore: { rules: readFileSync(resolve(root, "firestore.rules"), "utf8"), host: "127.0.0.1", port: 8080 },
  });
});

after(async () => {
  await env?.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, `users/${ALICE}/private/entitlements`), { unlockedSets: [3], interviewCredits: 1 });
    await setDoc(doc(db, `bookings/${BOOKING_ID}`), { userId: ALICE, assessorId: "mayank", date: "2026-12-01", slot: "21:00", name: "Alice", status: "paid" });
    await setDoc(doc(db, `dossiers/${DOSSIER_ID}`), { userId: ALICE, assessorId: "mayank", status: "paid", name: "Alice" });
    await setDoc(doc(db, `practice/3`), { wat: ["a"], srt: ["b"] });
    await setDoc(doc(db, `practice/3/tat/01`), { mime: "image/jpeg", data: jpeg(10) });
    await setDoc(doc(db, `practice/4`), { wat: ["a"], srt: ["b"] });
    await setDoc(doc(db, `practice/4/tat/01`), { mime: "image/jpeg", data: jpeg(10) });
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
  it("owner can delete their own profile; others cannot", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), `users/${ALICE}`), { name: "Alice" });
    });
    await assertFails(deleteDoc(doc(env.authenticatedContext(BOB, verified).firestore(), `users/${ALICE}`)));
    await assertSucceeds(deleteDoc(doc(env.authenticatedContext(ALICE, verified).firestore(), `users/${ALICE}`)));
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
  it("owner can read own booking but cannot create or change status", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(getDoc(doc(db, `bookings/${BOOKING_ID}`)));
    await assertSucceeds(getDocs(query(collection(db, "bookings"), where("userId", "==", ALICE))));
    await assertFails(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { status: "completed" }));
    await assertFails(setDoc(doc(db, `bookings/new-booking-000000001`), { userId: ALICE, assessorId: "mayank" }));
    await assertFails(setDoc(doc(db, `dossiers/new-dossier-000000001`), { userId: ALICE, assessorId: "mayank", status: "paid" }));
    await assertFails(deleteDoc(doc(db, `bookings/${BOOKING_ID}`)));
  });
  it("owner can only blank their name (account deletion)", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertFails(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { name: "Someone else", deletedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { name: "Deleted user", status: "completed", deletedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(db, `bookings/${BOOKING_ID}`), { name: "Deleted user", deletedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(db, `dossiers/${DOSSIER_ID}`), { name: "Deleted user", deletedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(env.authenticatedContext(BOB, verified).firestore(), `bookings/${BOOKING_ID}`), { name: "Deleted user", deletedAt: serverTimestamp() }));
  });
  it("other users cannot read the booking", async () => {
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
  it("assigned assessor can close a paid request with a note, nothing else", async () => {
    const mayank = env.authenticatedContext("m", assessorToken("mayank")).firestore();
    await assertFails(updateDoc(doc(mayank, `bookings/${BOOKING_ID}`), { status: "refunded", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(mayank, `bookings/${BOOKING_ID}`), { status: "completed", userId: "x", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(env.authenticatedContext("o", assessorToken("other")).firestore(), `bookings/${BOOKING_ID}`), { status: "completed", updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(mayank, `bookings/${BOOKING_ID}`), { status: "completed", staffNote: "Good interview", updatedAt: serverTimestamp() }));
    // Once closed it can't be reopened.
    await assertFails(updateDoc(doc(mayank, `bookings/${BOOKING_ID}`), { status: "paid", updatedAt: serverTimestamp() }));
  });
  it("assessor cannot touch an unpaid request", async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), `dossiers/unpaid-0000000001`), { userId: ALICE, assessorId: "mayank", status: "awaiting_payment" });
    });
    const mayank = env.authenticatedContext("m", assessorToken("mayank")).firestore();
    await assertFails(updateDoc(doc(mayank, `dossiers/unpaid-0000000001`), { status: "completed", updatedAt: serverTimestamp() }));
  });
});

describe("Firestore: avatar & paid practice content", () => {
  it("owner can save a small avatar; size and fields are checked", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(setDoc(doc(db, `users/${ALICE}/media/avatar`), { data: jpeg(60_000), updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(doc(db, `users/${ALICE}/media/avatar`)));
    await assertFails(setDoc(doc(db, `users/${ALICE}/media/avatar`), { data: jpeg(70_000), updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/media/avatar`), { data: "not bytes", updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/media/avatar`), { data: jpeg(10), updatedAt: serverTimestamp(), extra: 1 }));
    await assertFails(setDoc(doc(db, `users/${ALICE}/media/other`), { data: jpeg(10), updatedAt: serverTimestamp() }));
    await assertSucceeds(deleteDoc(doc(db, `users/${ALICE}/media/avatar`)));
  });
  it("others cannot read or write someone's avatar", async () => {
    const bob = env.authenticatedContext(BOB, verified).firestore();
    await assertFails(getDoc(doc(bob, `users/${ALICE}/media/avatar`)));
    await assertFails(setDoc(doc(bob, `users/${ALICE}/media/avatar`), { data: jpeg(10), updatedAt: serverTimestamp() }));
  });
  it("paid practice sets are readable only once unlocked, never writable", async () => {
    const alice = env.authenticatedContext(ALICE, verified).firestore();
    await assertSucceeds(getDoc(doc(alice, `practice/3`)));
    await assertSucceeds(getDocs(collection(alice, `practice/3/tat`)));
    await assertFails(getDoc(doc(alice, `practice/4`)));
    await assertFails(getDocs(collection(alice, `practice/4/tat`)));
    await assertFails(getDoc(doc(alice, `practice/abc`)));
    await assertFails(setDoc(doc(alice, `practice/4`), { wat: [] }));
    const bob = env.authenticatedContext(BOB, verified).firestore();
    await assertFails(getDoc(doc(bob, `practice/3`)));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), `practice/3`)));
  });
  it("admin can read any practice set", async () => {
    const admin = env.authenticatedContext("admin", { ...verified, role: "admin" }).firestore();
    await assertSucceeds(getDoc(doc(admin, `practice/4`)));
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

describe("Firestore: default deny", () => {
  it("anything outside known paths is closed", async () => {
    const db = env.authenticatedContext(ALICE, verified).firestore();
    await assertFails(setDoc(doc(db, `random/file`), { x: 1 }));
    await assertFails(getDoc(doc(db, `random/file`)));
  });
});
