/**
 * ₹599 mock interview and ₹199 dossier analysis, paid through Razorpay.
 *
 * Flow: /createOrder holds the request (and, for interviews, the slot) as `awaiting_payment` and
 * returns a Razorpay order → the app opens Checkout → /confirmPayment (or the webhook, whichever is
 * first) verifies the payment with Razorpay and marks the request `paid`, writing the assessor's
 * Telegram handle into it. The handle is never readable before payment (assessors_private is
 * server-only). Unpaid holds expire after HOLD_MINUTES (cron).
 */
import { CHECKOUT_TIMEOUT_SECONDS, FREE_SETS, HOLD_MINUTES, MAX_SET, SET_PRICE, SERVICE_COLLECTION, SERVICE_LABELS, SERVICE_PRICES, SERVICES, slotDocId, slotProblem, type ServiceType } from "./config.ts";
import type { RazorpayApi } from "./clients.ts";
import type { Caller } from "./auth.ts";
import { hmacSha256Hex, randomId, timingSafeEqual } from "./crypto.ts";
import { ApiError, badRequest, forbidden, precondition } from "./env.ts";
import { ConflictError, withRetry, type Db, type Doc, type Write } from "./firestore.ts";

export interface ServiceDeps {
  db: Db;
  razorpay: RazorpayApi;
  now?: () => number;
  /** Test deployment: tag created docs so they can be told apart and cleaned up. */
  testMode?: boolean;
}

const ASSESSOR_ID = /^[A-Za-z0-9_-]{1,64}$/;

/** Trimmed person name: 2–60 printable characters, no control characters. */
function cleanName(v: unknown): string | null {
  if (typeof v !== "string") return null;
  const s = v.replace(/\s+/g, " ").trim();
  return s.length >= 2 && s.length <= 60 && !/[\p{Cc}<>]/u.test(s) ? s : null;
}

/** "@handle" for a Telegram username stored with or without "@"; null if missing/invalid. */
export function telegramHandle(v: unknown): string | null {
  if (typeof v !== "string") return null;
  const h = v.trim().replace(/^@/, "");
  return /^[A-Za-z0-9_]{5,32}$/.test(h) ? `@${h}` : null;
}

const isExpiredHold = (d: Doc, now: number) =>
  d.exists && d.data.state === "held" && d.data.holdExpiresAt instanceof Date && d.data.holdExpiresAt.getTime() < now;

// ---- /createOrder ---------------------------------------------------------------------------

export async function createOrder(deps: ServiceDeps, caller: Caller, body: Record<string, unknown>) {
  const now = deps.now?.() ?? Date.now();
  const service = body.service as ServiceType;
  if (!SERVICES.includes(service)) throw badRequest("Unknown service.");
  const assessorId = body.assessorId;
  if (typeof assessorId !== "string" || !ASSESSOR_ID.test(assessorId)) throw badRequest("Please choose an assessor.");
  const name = cleanName(body.name);
  if (!name) throw badRequest("Please enter your full name.");
  const isInterview = service === "MOCK_INTERVIEW";
  const date = String(body.date ?? "");
  const slot = String(body.slot ?? "");
  const entry = body.entry === undefined ? undefined : cleanName(body.entry);
  if (body.entry !== undefined && !entry) throw badRequest("Please choose your entry.");

  const assessor = await deps.db.get(`assessors/${assessorId}`);
  const a = assessor.data;
  if (!assessor.exists || a.active !== true || !Array.isArray(a.services) || !a.services.includes(service)) {
    throw precondition("This assessor isn't available for that service right now.");
  }
  if (isInterview) {
    const problem = slotProblem(a, date, slot, now);
    if (problem) throw badRequest(problem);
  }

  // A new checkout abandons this user's earlier unpaid request for the same service (and its slot).
  const collection = SERVICE_COLLECTION[service];
  const mine = await deps.db.query(collection, [["userId", "==", caller.uid], ["status", "==", "awaiting_payment"]], 20);
  for (const d of mine) await expireRequest(deps.db, d);

  const slotPath = isInterview ? `slots/${slotDocId(assessorId, date, slot)}` : null;
  const slotDoc = slotPath ? await deps.db.get(slotPath) : null;
  if (slotDoc?.exists && !isExpiredHold(slotDoc, now)) throw slotTaken();

  const requestId = randomId(20);
  const amount = SERVICE_PRICES[service];
  const order = await deps.razorpay.createOrder(amount, requestId, { uid: caller.uid, requestId, service, assessorId });
  if (order.amount !== amount || order.currency !== "INR") throw new Error("Razorpay order amount mismatch");

  const holdExpiresAt = new Date(now + HOLD_MINUTES * 60_000);
  const writes: Write[] = [
    {
      path: `orders/${order.id}`,
      set: { uid: caller.uid, service, assessorId, requestId, amount, currency: "INR", status: "created", ...(deps.testMode ? { test: true } : {}) },
      precondition: { exists: false },
      transforms: [{ field: "createdAt", kind: "serverTime" }],
    },
    {
      path: `${collection}/${requestId}`,
      set: {
        userId: caller.uid,
        service,
        assessorId,
        assessorName: typeof a.name === "string" ? a.name : "",
        name,
        amount,
        orderId: order.id,
        status: "awaiting_payment",
        holdExpiresAt,
        ...(deps.testMode ? { test: true } : {}),
        ...(isInterview ? { date, slot, startsAt: new Date(`${date}T${slot}:00+05:30`), entry: entry ?? null } : {}),
      },
      precondition: { exists: false },
      transforms: [{ field: "createdAt", kind: "serverTime" }],
    },
  ];
  if (slotPath && slotDoc) {
    writes.push({
      path: slotPath,
      // No personal data: any signed-in user can read slot docs to see availability.
      set: { assessorId, date, slot, state: "held", bookingId: requestId, holdExpiresAt },
      precondition: slotDoc.exists ? { updateTime: slotDoc.updateTime! } : { exists: false },
    });
  }
  try {
    await deps.db.commit(writes);
  } catch (e) {
    if (e instanceof ConflictError) throw slotTaken();
    throw e;
  }

  return {
    requestId,
    orderId: order.id,
    amount,
    currency: "INR",
    keyId: deps.razorpay.keyId,
    description: SERVICE_LABELS[service],
    prefillEmail: caller.email ?? "",
    timeoutSeconds: CHECKOUT_TIMEOUT_SECONDS,
  };
}

// ---- /createSetOrder: a practice set paid through Razorpay (copies not installed from Play) ----

export async function createSetOrder(deps: ServiceDeps, caller: Caller, body: Record<string, unknown>) {
  const set = body.set;
  if (typeof set !== "number" || !Number.isInteger(set) || set <= FREE_SETS.length || set > MAX_SET) throw badRequest("Unknown practice set.");
  const ent = await deps.db.get(`users/${caller.uid}/private/entitlements`);
  const owned = Array.isArray(ent.data.unlockedSets) && ent.data.unlockedSets.includes(set);
  if (owned) throw new ApiError(409, "already-unlocked", "You already own this set.");

  const receipt = randomId(20);
  const order = await deps.razorpay.createOrder(SET_PRICE, receipt, { uid: caller.uid, kind: "practice_set", set: String(set) });
  if (order.amount !== SET_PRICE || order.currency !== "INR") throw new Error("Razorpay order amount mismatch");
  await deps.db.commit([
    {
      path: `orders/${order.id}`,
      set: { uid: caller.uid, kind: "practice_set", set, amount: SET_PRICE, currency: "INR", status: "created", ...(deps.testMode ? { test: true } : {}) },
      precondition: { exists: false },
      transforms: [{ field: "createdAt", kind: "serverTime" }],
    },
  ]);
  return {
    requestId: receipt,
    orderId: order.id,
    amount: SET_PRICE,
    currency: "INR",
    keyId: deps.razorpay.keyId,
    description: `Practice Set ${set} (TAT + WAT + SRT)`,
    prefillEmail: caller.email ?? "",
    timeoutSeconds: CHECKOUT_TIMEOUT_SECONDS,
  };
}

const slotTaken = () => new ApiError(409, "slot-taken", "Sorry, that slot was just taken. Please pick another.");

/** Marks an unpaid request expired and frees its held slot. Loses quietly to a concurrent payment. */
export async function expireRequest(db: Db, d: Doc): Promise<boolean> {
  if (d.data.status !== "awaiting_payment") return false;
  const writes: Write[] = [
    {
      path: d.path,
      set: { status: "expired", holdExpiresAt: null },
      merge: true,
      precondition: { updateTime: d.updateTime! },
      transforms: [{ field: "updatedAt", kind: "serverTime" }],
    },
  ];
  if (d.data.service === "MOCK_INTERVIEW" && typeof d.data.assessorId === "string") {
    const slot = await db.get(`slots/${slotDocId(d.data.assessorId, String(d.data.date), String(d.data.slot))}`);
    const requestId = d.path.split("/")[1];
    if (slot.exists && slot.data.state === "held" && slot.data.bookingId === requestId) {
      writes.push({ path: slot.path, delete: true, precondition: { updateTime: slot.updateTime! } });
    }
  }
  try {
    await db.commit(writes);
    return true;
  } catch (e) {
    if (e instanceof ConflictError) return false;
    throw e;
  }
}

// ---- Payment → paid -------------------------------------------------------------------------

export interface PaidResult {
  result: "paid" | "duplicate";
  /** Set for service requests. */
  service?: ServiceType;
  requestId?: string;
  /** Set for practice-set purchases. */
  set?: number;
}

/**
 * Idempotently records a captured payment and marks its request paid (with the assessor's
 * Telegram handle). Called by /confirmPayment and the webhook; whichever arrives first wins.
 */
export async function markPaid(db: Db, orderId: string, paymentId: string, amountPaid: number, currency: string, now = Date.now()): Promise<PaidResult> {
  return withRetry(async () => {
    const [pay, order] = await Promise.all([db.get(`payments/${paymentId}`), db.get(`orders/${orderId}`)]);
    if (!order.exists) throw new ApiError(404, "not-found", "Unknown order.");
    if (order.data.kind === "practice_set") return markSetPaid(db, order, pay, paymentId, amountPaid, currency);
    const o = order.data as { uid: string; service: ServiceType; assessorId: string; requestId: string; amount: number; currency: string };
    if (pay.exists) return { result: "duplicate" as const, service: o.service, requestId: o.requestId };
    if (amountPaid !== o.amount || currency !== o.currency) {
      console.error("Amount mismatch", { orderId, paymentId, amountPaid, expected: o.amount, currency });
      throw precondition("Payment amount mismatch.");
    }

    const collection = SERVICE_COLLECTION[o.service];
    const [req, priv] = await Promise.all([db.get(`${collection}/${o.requestId}`), db.get(`assessors_private/${o.assessorId}`)]);
    if (!req.exists) throw new ApiError(404, "not-found", "Unknown request.");
    const telegram = telegramHandle(priv.data.telegram);
    if (!telegram) console.error("Assessor has no valid Telegram handle", { assessorId: o.assessorId });

    const reqUpdate: Record<string, unknown> = { paymentId, telegram, holdExpiresAt: null };
    // A late payment revives an expired hold; a closed request keeps its status (payment is still recorded).
    if (req.data.status === "awaiting_payment" || req.data.status === "expired") reqUpdate.status = "paid";

    const writes: Write[] = [
      {
        path: `payments/${paymentId}`,
        set: {
          uid: o.uid, orderId, service: o.service, assessorId: o.assessorId, requestId: o.requestId, amount: amountPaid, currency,
          ...(order.data.test === true ? { test: true } : {}),
        },
        precondition: { exists: false },
        transforms: [{ field: "createdAt", kind: "serverTime" }],
      },
      {
        path: order.path,
        set: { status: "paid", paymentId },
        merge: true,
        precondition: { updateTime: order.updateTime! },
        transforms: [{ field: "paidAt", kind: "serverTime" }],
      },
    ];

    if (o.service === "MOCK_INTERVIEW" && reqUpdate.status === "paid") {
      const slotPath = `slots/${slotDocId(o.assessorId, String(req.data.date), String(req.data.slot))}`;
      const slot = await db.get(slotPath);
      const ours = slot.exists && slot.data.bookingId === o.requestId;
      const booked = { assessorId: o.assessorId, date: req.data.date, slot: req.data.slot, state: "booked", bookingId: o.requestId, holdExpiresAt: null };
      if (!slot.exists) {
        writes.push({ path: slotPath, set: booked, precondition: { exists: false } });
      } else if (ours || isExpiredHold(slot, now)) {
        writes.push({ path: slotPath, set: booked, precondition: { updateTime: slot.updateTime! } });
      } else {
        // Paid after the hold lapsed and someone else took the slot: the assessor reschedules on Telegram.
        reqUpdate.slotConflict = true;
      }
    }

    writes.push({
      path: req.path,
      set: reqUpdate,
      merge: true,
      precondition: { updateTime: req.updateTime! },
      transforms: [{ field: "paidAt", kind: "serverTime" }],
    });

    await db.commit(writes); // ConflictError → withRetry re-reads (a concurrent call may have won)
    return { result: "paid" as const, service: o.service, requestId: o.requestId };
  });
}

/** Records a Razorpay payment for a practice set and unlocks it (idempotent). */
async function markSetPaid(db: Db, order: Doc, pay: Doc, paymentId: string, amountPaid: number, currency: string): Promise<PaidResult> {
  const o = order.data as { uid: string; set: number; amount: number; currency: string };
  if (pay.exists) return { result: "duplicate", set: o.set };
  if (amountPaid !== o.amount || currency !== o.currency) {
    console.error("Amount mismatch", { orderId: order.path, paymentId, amountPaid, expected: o.amount, currency });
    throw precondition("Payment amount mismatch.");
  }
  await db.commit([
    {
      path: `payments/${paymentId}`,
      set: { uid: o.uid, orderId: order.path.split("/")[1], kind: "practice_set", set: o.set, amount: amountPaid, currency, ...(order.data.test === true ? { test: true } : {}) },
      precondition: { exists: false },
      transforms: [{ field: "createdAt", kind: "serverTime" }],
    },
    { path: order.path, set: { status: "paid", paymentId }, merge: true, precondition: { updateTime: order.updateTime! }, transforms: [{ field: "paidAt", kind: "serverTime" }] },
    {
      path: `users/${o.uid}/private/entitlements`,
      merge: true,
      transforms: [
        { field: "unlockedSets", kind: "arrayUnion", values: [o.set] },
        { field: "updatedAt", kind: "serverTime" },
      ],
    },
  ]);
  return { result: "paid", set: o.set };
}

// ---- /confirmPayment ------------------------------------------------------------------------

/** Right after Checkout succeeds, so the user sees the result without waiting for the webhook. */
export async function confirmPayment(deps: ServiceDeps, caller: Caller, body: Record<string, unknown>, keySecret: string) {
  const { orderId, paymentId, signature } = body;
  if (typeof orderId !== "string" || !/^order_[A-Za-z0-9]{1,40}$/.test(orderId)) throw badRequest();
  if (typeof paymentId !== "string" || !/^pay_[A-Za-z0-9]{1,40}$/.test(paymentId)) throw badRequest();
  if (typeof signature !== "string" || !/^[a-f0-9]{64}$/.test(signature)) throw badRequest();

  const expected = await hmacSha256Hex(keySecret, `${orderId}|${paymentId}`);
  if (!timingSafeEqual(expected, signature)) throw forbidden("Invalid payment signature.");

  const order = await deps.db.get(`orders/${orderId}`);
  if (!order.exists || order.data.uid !== caller.uid) throw forbidden("This order doesn't belong to you.");

  // Double-check with Razorpay, and capture if the account is on manual capture.
  let payment = await deps.razorpay.getPayment(paymentId);
  if (payment.order_id !== orderId) throw forbidden("Payment and order don't match.");
  if (payment.status === "authorized") payment = await deps.razorpay.capture(paymentId, payment.amount, payment.currency);
  if (payment.status !== "captured") throw precondition("Payment isn't complete yet.");

  const r = await markPaid(deps.db, orderId, paymentId, payment.amount, payment.currency, deps.now?.() ?? Date.now());
  return { ok: true, ...r };
}

// ---- /razorpayWebhook -----------------------------------------------------------------------

/** Razorpay webhook (payment.captured, order.paid). HMAC is over the RAW body, never re-serialised JSON. */
export async function razorpayWebhook(db: Db, rawBody: string, signature: string, webhookSecret: string): Promise<Response> {
  if (!webhookSecret || !/^[a-f0-9]{64}$/.test(signature)) return new Response("Bad request", { status: 400 });
  const expected = await hmacSha256Hex(webhookSecret, rawBody);
  if (!timingSafeEqual(expected, signature)) {
    console.warn("Webhook signature mismatch");
    return new Response("Invalid signature", { status: 401 });
  }
  let event: { event?: string; payload?: { payment?: { entity?: { id: string; order_id?: string; amount: number; currency: string; status: string } } } };
  try {
    event = JSON.parse(rawBody);
  } catch {
    return new Response("Bad request", { status: 400 });
  }
  const p = event.payload?.payment?.entity;
  if ((event.event === "payment.captured" || event.event === "order.paid") && p?.order_id && p.status === "captured") {
    try {
      const r = await markPaid(db, p.order_id, p.id, p.amount, p.currency);
      console.log("Webhook processed", event.event, r.result);
    } catch (e) {
      if (e instanceof ApiError && (e.status === 404 || e.status === 412)) {
        // Not retryable: an order from elsewhere, or an amount mismatch (already logged for review).
        console.warn("Webhook not applied", e.message);
      } else {
        console.error("Webhook processing failed", (e as Error).message);
        return new Response("Retry", { status: 500 });
      }
    }
  }
  return new Response("OK");
}

// ---- Cron -----------------------------------------------------------------------------------

/** Expires unpaid requests whose hold lapsed, and deletes orphaned expired slot holds. */
export async function releaseExpiredHolds(db: Db, now = Date.now()): Promise<number> {
  let released = 0;
  for (const collection of ["bookings", "dossiers"]) {
    const pending = await db.query(collection, [["status", "==", "awaiting_payment"]], 300);
    for (const d of pending) {
      const until = d.data.holdExpiresAt;
      if (until instanceof Date && until.getTime() < now && (await expireRequest(db, d))) released++;
    }
  }
  const held = await db.query("slots", [["state", "==", "held"]], 300);
  for (const s of held) {
    if (!isExpiredHold(s, now)) continue;
    try {
      await db.commit([{ path: s.path, delete: true, precondition: { updateTime: s.updateTime! } }]);
      released++;
    } catch (e) {
      if (!(e instanceof ConflictError)) throw e;
    }
  }
  return released;
}
