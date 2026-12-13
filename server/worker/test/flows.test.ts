import assert from "node:assert/strict";
import { createHmac } from "node:crypto";
import { beforeEach, describe, it } from "node:test";
import { accountIdFor, revokeVoidedPurchases, verifyPlayPurchase } from "../src/billing.ts";
import { ApiError } from "../src/env.ts";
import { confirmPayment, createOrder, createSetOrder, markPaid, razorpayWebhook, releaseExpiredHolds, telegramHandle } from "../src/services.ts";
import { FakePlay, FakeRazorpay, MemoryDb } from "./fakes.ts";

const T0 = Date.parse("2026-12-14T10:00:00+05:30"); // Monday morning IST
let clock = T0;
const now = () => clock;
const alice = { uid: "alice", email: "alice@example.com" };
const bob = { uid: "bob" };
const SECRET = "rzp_secret";
const WEBHOOK_SECRET = "whsec";
const slotPath = "slots/mayank_2026-12-14_2100";

let db: MemoryDb;
let rzp: FakeRazorpay;
let play: FakePlay;
const deps = () => ({ db, razorpay: rzp, play, now });

const interview = (over: Record<string, unknown> = {}) => ({
  service: "MOCK_INTERVIEW",
  assessorId: "mayank",
  name: "Alice Kumar",
  date: "2026-12-14",
  slot: "21:00",
  ...over,
});
const sign = (orderId: string, paymentId: string) => createHmac("sha256", SECRET).update(`${orderId}|${paymentId}`).digest("hex");
const errCode = (code: string) => (e: unknown) => e instanceof ApiError && e.code === code;

beforeEach(() => {
  clock = T0;
  db = new MemoryDb(now);
  rzp = new FakeRazorpay();
  play = new FakePlay();
  db.seed("assessors/mayank", { name: "Mayank Sharma", active: true, services: ["MOCK_INTERVIEW", "DOSSIER_ANALYSIS"], slots: ["21:00", "22:15"], days: [1, 2, 3, 4, 5] });
  db.seed("assessors_private/mayank", { telegram: "@test_handle" });
  db.seed("assessors/off", { name: "Off Duty", active: false, services: ["MOCK_INTERVIEW"] });
});

/** Creates an order and a captured payment for it in the fake Razorpay. */
async function pay(caller = alice, body = interview(), paymentId = "pay_1") {
  const o = await createOrder(deps(), caller, body);
  rzp.payments.set(paymentId, { id: paymentId, order_id: o.orderId, status: "captured", amount: o.amount, currency: "INR" });
  return o;
}

describe("createOrder", () => {
  it("holds the interview slot and request with a server-side price", async () => {
    const o = await createOrder(deps(), alice, { ...interview(), amount: 1 });
    assert.equal(o.amount, 59900); // client-sent amount ignored
    assert.equal(o.keyId, "rzp_test_key");
    const booking = db.data(`bookings/${o.requestId}`)!;
    assert.equal(booking.status, "awaiting_payment");
    assert.equal(booking.userId, "alice");
    assert.equal(booking.name, "Alice Kumar");
    assert.equal(booking.telegram, undefined, "handle never written before payment");
    assert.deepEqual(db.data(`orders/${o.orderId}`)!.requestId, o.requestId);
    const slot = db.data(slotPath)!;
    assert.equal(slot.state, "held");
    assert.equal(slot.bookingId, o.requestId);
    assert.equal(Object.values(slot).includes("alice"), false, "no personal data on slot docs");
  });

  it("prices the dossier analysis at ₹199 and needs no slot", async () => {
    const o = await createOrder(deps(), alice, { service: "DOSSIER_ANALYSIS", assessorId: "mayank", name: "Alice Kumar" });
    assert.equal(o.amount, 19900);
    assert.equal(db.data(`dossiers/${o.requestId}`)!.status, "awaiting_payment");
    assert.equal([...db.docs.keys()].some((k) => k.startsWith("slots/")), false);
  });

  it("validates input and assessor availability", async () => {
    await assert.rejects(createOrder(deps(), alice, interview({ service: "FREE_STUFF" })), errCode("invalid-argument"));
    await assert.rejects(createOrder(deps(), alice, interview({ name: "x" })), errCode("invalid-argument"));
    await assert.rejects(createOrder(deps(), alice, interview({ assessorId: "../x" })), errCode("invalid-argument"));
    await assert.rejects(createOrder(deps(), alice, interview({ slot: "20:00" })), errCode("invalid-argument"));
    await assert.rejects(createOrder(deps(), alice, interview({ assessorId: "off" })), errCode("failed-precondition"));
    await assert.rejects(createOrder(deps(), alice, interview({ assessorId: "nobody" })), errCode("failed-precondition"));
  });

  it("refuses a slot someone else is holding, without creating a Razorpay order", async () => {
    await createOrder(deps(), alice, interview());
    await assert.rejects(createOrder(deps(), bob, interview()), errCode("slot-taken"));
    assert.equal(rzp.orders.length, 1);
  });

  it("loses the race cleanly when the slot is taken between read and commit", async () => {
    db.beforeNextCommit = () => db.seed(slotPath, { state: "booked", bookingId: "other" });
    await assert.rejects(createOrder(deps(), bob, interview()), errCode("slot-taken"));
    assert.equal([...db.docs.keys()].filter((k) => k.startsWith("bookings/")).length, 0);
  });

  it("reclaims a lapsed hold", async () => {
    await createOrder(deps(), alice, interview());
    clock += 21 * 60_000;
    const o = await createOrder(deps(), bob, interview({ name: "Bob Singh" }));
    assert.equal(db.data(slotPath)!.bookingId, o.requestId);
  });

  it("a new checkout releases the user's earlier unpaid hold", async () => {
    const first = await createOrder(deps(), alice, interview());
    await createOrder(deps(), alice, interview({ slot: "22:15" }));
    assert.equal(db.data(`bookings/${first.requestId}`)!.status, "expired");
    assert.equal(db.data(slotPath), undefined);
  });
});

describe("payment", () => {
  it("confirmPayment verifies, marks paid, reveals the Telegram handle and books the slot", async () => {
    const o = await pay();
    const r = await confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_1", signature: sign(o.orderId, "pay_1") }, SECRET);
    assert.equal(r.result, "paid");
    const b = db.data(`bookings/${o.requestId}`)!;
    assert.equal(b.status, "paid");
    assert.equal(b.telegram, "@test_handle");
    assert.equal(b.holdExpiresAt, null);
    assert.equal(db.data(slotPath)!.state, "booked");
    assert.equal(db.data(`orders/${o.orderId}`)!.status, "paid");
    assert.equal(db.data("payments/pay_1")!.uid, "alice");
  });

  it("captures authorized payments (manual-capture accounts)", async () => {
    const o = await pay();
    rzp.payments.get("pay_1")!.status = "authorized";
    await confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_1", signature: sign(o.orderId, "pay_1") }, SECRET);
    assert.deepEqual(rzp.captured, ["pay_1"]);
  });

  it("rejects forged signatures, other users' orders and mismatched payments", async () => {
    const o = await pay();
    await assert.rejects(
      confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_1", signature: "0".repeat(64) }, SECRET),
      errCode("permission-denied"),
    );
    await assert.rejects(
      confirmPayment(deps(), bob, { orderId: o.orderId, paymentId: "pay_1", signature: sign(o.orderId, "pay_1") }, SECRET),
      errCode("permission-denied"),
    );
    rzp.payments.set("pay_2", { id: "pay_2", order_id: "order_999", status: "captured", amount: 59900, currency: "INR" });
    await assert.rejects(
      confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_2", signature: sign(o.orderId, "pay_2") }, SECRET),
      errCode("permission-denied"),
    );
    rzp.payments.set("pay_3", { id: "pay_3", order_id: o.orderId, status: "failed", amount: 59900, currency: "INR" });
    await assert.rejects(
      confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_3", signature: sign(o.orderId, "pay_3") }, SECRET),
      errCode("failed-precondition"),
    );
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "awaiting_payment");
  });

  it("is idempotent across confirm + webhook", async () => {
    const o = await pay();
    assert.equal((await markPaid(db, o.orderId, "pay_1", 59900, "INR", clock)).result, "paid");
    assert.equal((await markPaid(db, o.orderId, "pay_1", 59900, "INR", clock)).result, "duplicate");
  });

  it("refuses an amount mismatch", async () => {
    const o = await pay();
    await assert.rejects(markPaid(db, o.orderId, "pay_1", 100, "INR", clock), errCode("failed-precondition"));
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "awaiting_payment");
  });

  it("retries when a concurrent write changes the booking mid-commit", async () => {
    const o = await pay();
    let injected = false;
    db.beforeNextCommit = () => {
      injected = true;
      const path = `bookings/${o.requestId}`;
      db.seed(path, { ...db.data(path)!, touched: true });
    };
    assert.equal((await markPaid(db, o.orderId, "pay_1", 59900, "INR", clock)).result, "paid");
    assert.ok(injected);
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "paid");
  });

  it("a late payment revives an expired hold, flagging a slot conflict if the slot was re-sold", async () => {
    const o = await pay();
    clock += 25 * 60_000;
    await releaseExpiredHolds(db, clock);
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "expired");
    const other = await createOrder(deps(), bob, interview({ name: "Bob Singh" }));
    await markPaid(db, o.orderId, "pay_1", 59900, "INR", clock);
    const b = db.data(`bookings/${o.requestId}`)!;
    assert.equal(b.status, "paid");
    assert.equal(b.slotConflict, true);
    assert.equal(b.telegram, "@test_handle");
    assert.equal(db.data(slotPath)!.bookingId, other.requestId);
  });

  it("dossier payment reveals the handle", async () => {
    const o = await pay(alice, { service: "DOSSIER_ANALYSIS", assessorId: "mayank", name: "Alice Kumar" } as never);
    await markPaid(db, o.orderId, "pay_1", 19900, "INR", clock);
    const d = db.data(`dossiers/${o.requestId}`)!;
    assert.equal(d.status, "paid");
    assert.equal(d.telegram, "@test_handle");
  });

  it("normalises Telegram handles", () => {
    assert.equal(telegramHandle("someone_1"), "@someone_1");
    assert.equal(telegramHandle(" @someone_1 "), "@someone_1");
    assert.equal(telegramHandle("bad handle"), null);
    assert.equal(telegramHandle(undefined), null);
  });
});

describe("razorpay webhook", () => {
  const body = (orderId: string, paymentId = "pay_1", amount = 59900) =>
    JSON.stringify({ event: "payment.captured", payload: { payment: { entity: { id: paymentId, order_id: orderId, amount, currency: "INR", status: "captured" } } } });
  const sig = (raw: string) => createHmac("sha256", WEBHOOK_SECRET).update(raw).digest("hex");

  it("marks paid with a valid signature over the raw body", async () => {
    const o = await pay();
    const raw = body(o.orderId);
    const res = await razorpayWebhook(db, raw, sig(raw), WEBHOOK_SECRET);
    assert.equal(res.status, 200);
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "paid");
  });

  it("rejects bad signatures and acknowledges unknown orders", async () => {
    const o = await pay();
    const raw = body(o.orderId);
    assert.equal((await razorpayWebhook(db, raw, sig(raw + " "), WEBHOOK_SECRET)).status, 401);
    assert.equal((await razorpayWebhook(db, raw, "nothex", WEBHOOK_SECRET)).status, 400);
    assert.equal((await razorpayWebhook(db, raw, sig(raw), "")).status, 400);
    const unknown = body("order_unknown");
    assert.equal((await razorpayWebhook(db, unknown, sig(unknown), WEBHOOK_SECRET)).status, 200);
    assert.equal(db.data(`bookings/${o.requestId}`)!.status, "awaiting_payment");
  });
});

describe("cron: releaseExpiredHolds", () => {
  it("expires lapsed unpaid requests and frees their slots, leaving fresh and paid ones alone", async () => {
    const stale = await createOrder(deps(), alice, interview());
    clock += 21 * 60_000;
    const fresh = await createOrder(deps(), bob, interview({ slot: "22:15", name: "Bob Singh" }));
    db.seed("slots/orphan", { state: "held", holdExpiresAt: new Date(clock - 1000) });
    const released = await releaseExpiredHolds(db, clock);
    assert.equal(released, 2);
    assert.equal(db.data(`bookings/${stale.requestId}`)!.status, "expired");
    assert.equal(db.data(slotPath), undefined);
    assert.equal(db.data("slots/orphan"), undefined);
    assert.equal(db.data(`bookings/${fresh.requestId}`)!.status, "awaiting_payment");
    assert.equal(db.data("slots/mayank_2026-12-14_2215")!.state, "held");
  });
});

describe("play billing", () => {
  it("verifies, unlocks and acknowledges; idempotent on restore", async () => {
    play.purchases.set("tok-123456789", { purchaseState: 0, acknowledgementState: 0, obfuscatedExternalAccountId: await accountIdFor("alice"), orderId: "GPA.1" });
    const r = await verifyPlayPurchase(deps(), alice, { productId: "practice_set_3", purchaseToken: "tok-123456789" });
    assert.equal(r.setNumber, 3);
    assert.deepEqual(db.data("users/alice/private/entitlements")!.unlockedSets, [3]);
    assert.deepEqual(play.acknowledged, ["tok-123456789"]);
    await verifyPlayPurchase(deps(), alice, { productId: "practice_set_3", purchaseToken: "tok-123456789" });
    assert.deepEqual(db.data("users/alice/private/entitlements")!.unlockedSets, [3]);
  });

  it("refuses other accounts' purchases, pending purchases, unknown tokens and free sets", async () => {
    play.purchases.set("tok-alice-0001", { purchaseState: 0, obfuscatedExternalAccountId: await accountIdFor("alice") });
    play.purchases.set("tok-pending-01", { purchaseState: 2, obfuscatedExternalAccountId: await accountIdFor("bob") });
    await assert.rejects(verifyPlayPurchase(deps(), bob, { productId: "practice_set_3", purchaseToken: "tok-alice-0001" }), errCode("permission-denied"));
    await assert.rejects(verifyPlayPurchase(deps(), bob, { productId: "practice_set_3", purchaseToken: "tok-pending-01" }), errCode("failed-precondition"));
    await assert.rejects(verifyPlayPurchase(deps(), bob, { productId: "practice_set_3", purchaseToken: "tok-unknown-01" }), errCode("invalid-argument"));
    await assert.rejects(verifyPlayPurchase(deps(), bob, { productId: "practice_set_1", purchaseToken: "tok-alice-0001" }), errCode("invalid-argument"));
    assert.equal(db.data("users/bob/private/entitlements"), undefined);
  });

  it("matches the app's obfuscated account id (SHA-256 hex of the uid)", async () => {
    assert.equal(await accountIdFor("abc"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  });

  it("revokes refunded purchases and blocks re-verification", async () => {
    play.purchases.set("tok-123456789", { purchaseState: 0, acknowledgementState: 1, obfuscatedExternalAccountId: await accountIdFor("alice") });
    play.purchases.set("tok-987654321", { purchaseState: 0, acknowledgementState: 1, obfuscatedExternalAccountId: await accountIdFor("alice") });
    await verifyPlayPurchase(deps(), alice, { productId: "practice_set_3", purchaseToken: "tok-123456789" });
    await verifyPlayPurchase(deps(), alice, { productId: "practice_set_4", purchaseToken: "tok-987654321" });
    play.voided = [{ purchaseToken: "tok-123456789" }, { purchaseToken: "tok-not-ours" }];
    assert.equal(await revokeVoidedPurchases(deps()), 1);
    assert.deepEqual(db.data("users/alice/private/entitlements")!.unlockedSets, [4]);
    assert.equal(await revokeVoidedPurchases(deps()), 0, "already revoked");
    assert.equal(db.data("worker_state/voided")!.lastCheckMs, clock);
    assert.equal(play.voidedQueriedFrom, clock - 86400_000);
    await assert.rejects(verifyPlayPurchase(deps(), alice, { productId: "practice_set_3", purchaseToken: "tok-123456789" }), errCode("failed-precondition"));
  });
});

describe("practice sets via Razorpay", () => {
  it("unlocks the set after a verified payment, once", async () => {
    const o = await createSetOrder(deps(), alice, { set: 4, amount: 1 });
    assert.equal(o.amount, 5000); // server price, client amount ignored
    rzp.payments.set("pay_s", { id: "pay_s", order_id: o.orderId, status: "captured", amount: 5000, currency: "INR" });
    const r = await confirmPayment(deps(), alice, { orderId: o.orderId, paymentId: "pay_s", signature: sign(o.orderId, "pay_s") }, SECRET);
    assert.equal(r.result, "paid");
    assert.equal(r.set, 4);
    assert.deepEqual(db.data("users/alice/private/entitlements")!.unlockedSets, [4]);
    const again = await markPaid(db, o.orderId, "pay_s", 5000, "INR");
    assert.equal(again.result, "duplicate");
    await assert.rejects(createSetOrder(deps(), alice, { set: 4 }), errCode("already-unlocked"));
  });

  it("rejects free, unknown and foreign set orders", async () => {
    await assert.rejects(createSetOrder(deps(), alice, { set: 2 }), errCode("invalid-argument"));
    await assert.rejects(createSetOrder(deps(), alice, { set: 7 }), errCode("invalid-argument"));
    await assert.rejects(createSetOrder(deps(), alice, { set: "3" }), errCode("invalid-argument"));
    const o = await createSetOrder(deps(), alice, { set: 3 });
    rzp.payments.set("pay_b", { id: "pay_b", order_id: o.orderId, status: "captured", amount: 5000, currency: "INR" });
    await assert.rejects(
      confirmPayment(deps(), bob, { orderId: o.orderId, paymentId: "pay_b", signature: sign(o.orderId, "pay_b") }, SECRET),
      errCode("permission-denied"),
    );
    assert.equal(db.data("users/bob/private/entitlements"), undefined);
  });

  it("does not unlock on an amount mismatch", async () => {
    const o = await createSetOrder(deps(), alice, { set: 5 });
    await assert.rejects(markPaid(db, o.orderId, "pay_x", 100, "INR"), errCode("failed-precondition"));
    assert.equal(db.data("users/alice/private/entitlements"), undefined);
  });
});
