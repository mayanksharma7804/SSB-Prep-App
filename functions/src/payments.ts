import { createHmac, timingSafeEqual } from "node:crypto";
import { FieldValue } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { z } from "zod";
import {
  ENFORCE_APP_CHECK,
  RAZORPAY_KEY_ID,
  RAZORPAY_KEY_SECRET,
  RAZORPAY_WEBHOOK_SECRET,
  REGION,
  SERVICE_CREDIT_FIELD,
  SERVICE_LABELS,
  SERVICE_PRICES,
  type ServiceType,
} from "./config.js";
import { db, entitlementsRef, parse, requireUser } from "./util.js";

const RZP_API = "https://api.razorpay.com/v1";

function basicAuth(): string {
  return "Basic " + Buffer.from(`${RAZORPAY_KEY_ID.value()}:${RAZORPAY_KEY_SECRET.value()}`).toString("base64");
}

async function rzp<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(`${RZP_API}${path}`, {
    ...init,
    headers: { Authorization: basicAuth(), "Content-Type": "application/json", ...(init.headers ?? {}) },
  });
  if (!res.ok) {
    const text = await res.text();
    logger.error("Razorpay API error", { path, status: res.status, body: text.slice(0, 500) });
    throw new HttpsError("unavailable", "Payment service is unavailable. Please try again.");
  }
  return (await res.json()) as T;
}

/** Constant-time comparison of two hex strings. */
export function safeEqualHex(a: string, b: string): boolean {
  const ba = Buffer.from(a, "utf8");
  const bb = Buffer.from(b, "utf8");
  return ba.length === bb.length && timingSafeEqual(ba, bb);
}

export function hmacHex(secret: string, payload: string | Buffer): string {
  return createHmac("sha256", secret).update(payload).digest("hex");
}

interface OrderDoc {
  uid: string;
  service: ServiceType;
  assessorId: string;
  amount: number;
  currency: "INR";
  status: "created" | "paid";
}

// ------------------------------------------------------------------------------------------

const CreateOrderInput = z.object({
  service: z.enum(["MOCK_INTERVIEW", "DOSSIER_ANALYSIS"]),
  assessorId: z.string().min(1).max(64).regex(/^[A-Za-z0-9_-]+$/),
});

/** Creates a Razorpay order. Amount comes from server config, never from the client. */
export const createOrder = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET] },
  async (req) => {
    const caller = requireUser(req);
    const { service, assessorId } = parse(CreateOrderInput, req.data);

    const assessor = await db().doc(`assessors/${assessorId}`).get();
    const a = assessor.data();
    if (!assessor.exists || a?.active !== true || !Array.isArray(a.services) || !a.services.includes(service)) {
      throw new HttpsError("failed-precondition", "This assessor isn't available for that service.");
    }

    const amount = SERVICE_PRICES[service];
    const order = await rzp<{ id: string; amount: number; currency: string }>("/orders", {
      method: "POST",
      body: JSON.stringify({
        amount,
        currency: "INR",
        receipt: `${service.slice(0, 4)}_${Date.now()}`,
        notes: { uid: caller.uid, service, assessorId },
      }),
    });

    const doc: OrderDoc = { uid: caller.uid, service, assessorId, amount, currency: "INR", status: "created" };
    await db().doc(`orders/${order.id}`).set({ ...doc, createdAt: FieldValue.serverTimestamp() });

    return {
      orderId: order.id,
      amount,
      currency: "INR",
      keyId: RAZORPAY_KEY_ID.value(), // publishable key id — safe for the client
      description: SERVICE_LABELS[service],
      prefillEmail: caller.email ?? "",
    };
  },
);

// ------------------------------------------------------------------------------------------

/**
 * Idempotently records a captured payment and grants exactly one credit.
 * Called from both the client confirmation and the webhook; whichever arrives first wins.
 */
export async function grantCredit(orderId: string, paymentId: string, amountPaid: number, currency: string): Promise<"granted" | "duplicate"> {
  return db().runTransaction(async (tx) => {
    const payRef = db().doc(`payments/${paymentId}`);
    const orderRef = db().doc(`orders/${orderId}`);
    const [paySnap, orderSnap] = await Promise.all([tx.get(payRef), tx.get(orderRef)]);
    if (paySnap.exists) return "duplicate";
    if (!orderSnap.exists) throw new HttpsError("not-found", "Unknown order.");
    const order = orderSnap.data() as OrderDoc;
    if (amountPaid !== order.amount || currency !== order.currency) {
      logger.error("Amount mismatch", { orderId, paymentId, amountPaid, expected: order.amount, currency });
      throw new HttpsError("failed-precondition", "Payment amount mismatch.");
    }
    tx.set(payRef, {
      uid: order.uid,
      orderId,
      service: order.service,
      assessorId: order.assessorId,
      amount: amountPaid,
      currency,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.update(orderRef, { status: "paid", paymentId, paidAt: FieldValue.serverTimestamp() });
    tx.set(
      entitlementsRef(order.uid),
      { [SERVICE_CREDIT_FIELD[order.service]]: FieldValue.increment(1), updatedAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
    return "granted";
  });
}

const ConfirmInput = z.object({
  orderId: z.string().regex(/^order_[A-Za-z0-9]+$/),
  paymentId: z.string().regex(/^pay_[A-Za-z0-9]+$/),
  signature: z.string().regex(/^[a-f0-9]{64}$/),
});

/** Client-side confirmation right after Checkout succeeds, so the user doesn't wait for the webhook. */
export const confirmPayment = onCall(
  { region: REGION, enforceAppCheck: ENFORCE_APP_CHECK, secrets: [RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET] },
  async (req) => {
    const caller = requireUser(req);
    const { orderId, paymentId, signature } = parse(ConfirmInput, req.data);

    const expected = hmacHex(RAZORPAY_KEY_SECRET.value(), `${orderId}|${paymentId}`);
    if (!safeEqualHex(expected, signature)) throw new HttpsError("permission-denied", "Invalid payment signature.");

    const orderSnap = await db().doc(`orders/${orderId}`).get();
    if (!orderSnap.exists || (orderSnap.data() as OrderDoc).uid !== caller.uid) {
      throw new HttpsError("permission-denied", "This order doesn't belong to you.");
    }

    // Double-check with Razorpay and capture if the account is on manual capture.
    let payment = await rzp<{ id: string; order_id: string; status: string; amount: number; currency: string }>(`/payments/${paymentId}`);
    if (payment.order_id !== orderId) throw new HttpsError("permission-denied", "Payment/order mismatch.");
    if (payment.status === "authorized") {
      payment = await rzp(`/payments/${paymentId}/capture`, {
        method: "POST",
        body: JSON.stringify({ amount: payment.amount, currency: payment.currency }),
      });
    }
    if (payment.status !== "captured") throw new HttpsError("failed-precondition", "Payment not completed yet.");

    const result = await grantCredit(orderId, paymentId, payment.amount, payment.currency);
    return { ok: true, result };
  },
);

// ------------------------------------------------------------------------------------------

/**
 * Razorpay webhook (events: payment.captured, order.paid).
 * Signature is HMAC-SHA256 over the RAW body — never a re-serialised JSON object.
 */
export const razorpayWebhook = onRequest(
  { region: REGION, secrets: [RAZORPAY_WEBHOOK_SECRET], cors: false, maxInstances: 5 },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method not allowed");
      return;
    }
    const signature = req.get("x-razorpay-signature") ?? "";
    const raw = req.rawBody;
    if (!raw || !/^[a-f0-9]{64}$/.test(signature)) {
      res.status(400).send("Bad request");
      return;
    }
    const expected = hmacHex(RAZORPAY_WEBHOOK_SECRET.value(), raw);
    if (!safeEqualHex(expected, signature)) {
      logger.warn("Webhook signature mismatch");
      res.status(401).send("Invalid signature");
      return;
    }

    const event = req.body?.event as string | undefined;
    const entity = req.body?.payload?.payment?.entity as
      | { id: string; order_id?: string; amount: number; currency: string; status: string }
      | undefined;

    if ((event === "payment.captured" || event === "order.paid") && entity?.order_id && entity.status === "captured") {
      try {
        const result = await grantCredit(entity.order_id, entity.id, entity.amount, entity.currency);
        logger.info("Webhook processed", { event, orderId: entity.order_id, result });
      } catch (e) {
        if (e instanceof HttpsError && (e.code === "not-found" || e.code === "failed-precondition")) {
          // Not retryable: unknown order, or amount mismatch (already logged for manual review).
          logger.warn("Webhook not applied", { orderId: entity.order_id, reason: e.message });
        } else {
          logger.error("Webhook processing failed", { error: (e as Error).message });
          res.status(500).send("Retry");
          return;
        }
      }
    }
    res.status(200).send("OK");
  },
);
