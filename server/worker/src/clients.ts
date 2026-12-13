/** Outbound API clients (Razorpay, Google Play Developer API), behind interfaces so tests can fake them. */
import { unavailable } from "./env.ts";
import type { GoogleAuth } from "./google.ts";

// ---- Razorpay -------------------------------------------------------------------------------

export interface RzpOrder {
  id: string;
  amount: number;
  currency: string;
}

export interface RzpPayment {
  id: string;
  order_id?: string;
  status: string; // created | authorized | captured | refunded | failed
  amount: number;
  currency: string;
}

export interface RazorpayApi {
  /** Publishable key id, returned to the app to open Checkout. */
  readonly keyId: string;
  createOrder(amount: number, receipt: string, notes: Record<string, string>): Promise<RzpOrder>;
  getPayment(paymentId: string): Promise<RzpPayment>;
  capture(paymentId: string, amount: number, currency: string): Promise<RzpPayment>;
}

export class RazorpayRest implements RazorpayApi {
  constructor(
    readonly keyId: string,
    private readonly keySecret: string,
    private readonly fetcher: typeof fetch = (...a) => fetch(...a),
  ) {}

  private async call<T>(path: string, init: RequestInit = {}): Promise<T> {
    if (!this.keyId || !this.keySecret) throw unavailable("Payments aren't set up yet. Please try again later.");
    const res = await this.fetcher(`https://api.razorpay.com/v1${path}`, {
      ...init,
      headers: { authorization: "Basic " + btoa(`${this.keyId}:${this.keySecret}`), "content-type": "application/json" },
    });
    if (!res.ok) {
      console.error("Razorpay API error", path.replace(/pay_\w+/, "pay_…"), res.status, (await res.text()).slice(0, 300));
      throw unavailable("Payment service is unavailable. Please try again.");
    }
    return (await res.json()) as T;
  }

  createOrder(amount: number, receipt: string, notes: Record<string, string>): Promise<RzpOrder> {
    return this.call("/orders", { method: "POST", body: JSON.stringify({ amount, currency: "INR", receipt, notes }) });
  }

  getPayment(paymentId: string): Promise<RzpPayment> {
    return this.call(`/payments/${encodeURIComponent(paymentId)}`);
  }

  capture(paymentId: string, amount: number, currency: string): Promise<RzpPayment> {
    return this.call(`/payments/${encodeURIComponent(paymentId)}/capture`, { method: "POST", body: JSON.stringify({ amount, currency }) });
  }
}

// ---- Google Play Developer API --------------------------------------------------------------

export interface ProductPurchase {
  /** 0 = purchased, 1 = cancelled, 2 = pending */
  purchaseState?: number;
  /** 0 = yet to be acknowledged, 1 = acknowledged */
  acknowledgementState?: number;
  obfuscatedExternalAccountId?: string;
  orderId?: string;
}

export interface VoidedPurchase {
  purchaseToken: string;
  orderId?: string;
  voidedTimeMillis?: string;
}

export interface PlayApi {
  /** Null if Google says the token is unknown/invalid for this product. */
  getProductPurchase(productId: string, token: string): Promise<ProductPurchase | null>;
  acknowledge(productId: string, token: string): Promise<void>;
  voidedPurchases(startTimeMs: number): Promise<VoidedPurchase[]>;
}

export class PlayRest implements PlayApi {
  private readonly base: string;

  constructor(
    packageName: string,
    private readonly auth: GoogleAuth,
    private readonly fetcher: typeof fetch = (...a) => fetch(...a),
  ) {
    this.base = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}`;
  }

  private async call(url: string, init: RequestInit = {}): Promise<Response> {
    const token = await this.auth.accessToken();
    return this.fetcher(url, { ...init, headers: { authorization: `Bearer ${token}`, "content-type": "application/json" } });
  }

  async getProductPurchase(productId: string, token: string): Promise<ProductPurchase | null> {
    const res = await this.call(`${this.base}/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}`);
    if (res.status === 400 || res.status === 404 || res.status === 410) return null;
    if (!res.ok) {
      console.error("Play API error", res.status, (await res.text()).slice(0, 300));
      throw unavailable("Google Play couldn't be reached. Please try again.");
    }
    return (await res.json()) as ProductPurchase;
  }

  async acknowledge(productId: string, token: string): Promise<void> {
    const res = await this.call(`${this.base}/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`, {
      method: "POST",
      body: "{}",
    });
    if (!res.ok) console.error("Play acknowledge failed", res.status, (await res.text()).slice(0, 300));
  }

  async voidedPurchases(startTimeMs: number): Promise<VoidedPurchase[]> {
    const out: VoidedPurchase[] = [];
    let pageToken: string | undefined;
    for (let page = 0; page < 20; page++) {
      const q = new URLSearchParams({ startTime: String(startTimeMs), maxResults: "1000" });
      if (pageToken) q.set("token", pageToken);
      const res = await this.call(`${this.base}/purchases/voidedpurchases?${q}`);
      if (!res.ok) throw new Error(`voidedpurchases failed: ${res.status} ${(await res.text()).slice(0, 300)}`);
      const body = (await res.json()) as { voidedPurchases?: VoidedPurchase[]; tokenPagination?: { nextPageToken?: string } };
      out.push(...(body.voidedPurchases ?? []));
      pageToken = body.tokenPagination?.nextPageToken;
      if (!pageToken) break;
    }
    return out;
  }
}
