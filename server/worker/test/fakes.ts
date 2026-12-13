/** Test doubles: an in-memory Firestore with real precondition semantics, and fake Razorpay / Play. */
import type { PlayApi, ProductPurchase, RazorpayApi, RzpOrder, RzpPayment, VoidedPurchase } from "../src/clients.ts";
import { ConflictError, type Db, type Doc, type Fields, type Filter, type Write } from "../src/firestore.ts";

export class MemoryDb implements Db {
  docs = new Map<string, { data: Fields; updateTime: string }>();
  private clock = 0;
  commits = 0;
  /** Runs once before the next commit is applied — lets a test inject a concurrent write. */
  beforeNextCommit?: () => void;

  constructor(private readonly now: () => number = Date.now) {}

  seed(path: string, data: Fields) {
    this.docs.set(path, { data: structuredClone(data), updateTime: `t${++this.clock}` });
  }

  data(path: string): Fields | undefined {
    return this.docs.get(path)?.data;
  }

  async get(path: string): Promise<Doc> {
    const d = this.docs.get(path);
    return d ? { path, exists: true, data: structuredClone(d.data), updateTime: d.updateTime } : { path, exists: false, data: {} };
  }

  async commit(writes: Write[]): Promise<void> {
    const hook = this.beforeNextCommit;
    this.beforeNextCommit = undefined;
    hook?.();
    for (const w of writes) {
      const cur = this.docs.get(w.path);
      const p = w.precondition;
      if (!p) continue;
      if ("exists" in p && p.exists !== !!cur) throw new ConflictError(`precondition exists=${p.exists} failed for ${w.path}`);
      if ("updateTime" in p && cur?.updateTime !== p.updateTime) throw new ConflictError(`stale updateTime for ${w.path}`);
    }
    this.commits++;
    const stamp = `t${++this.clock}`;
    for (const w of writes) {
      if (w.delete) {
        this.docs.delete(w.path);
        continue;
      }
      const base = w.merge ? structuredClone(this.docs.get(w.path)?.data ?? {}) : {};
      const data: Fields = { ...base, ...structuredClone(w.set ?? {}) };
      for (const t of w.transforms ?? []) {
        const prev = data[t.field];
        if (t.kind === "serverTime") data[t.field] = new Date(this.now());
        else if (t.kind === "increment") data[t.field] = (typeof prev === "number" ? prev : 0) + t.by;
        else {
          const arr = Array.isArray(prev) ? [...prev] : [];
          data[t.field] =
            t.kind === "arrayUnion" ? [...arr, ...t.values.filter((v) => !arr.includes(v))] : arr.filter((v) => !t.values.includes(v));
        }
      }
      this.docs.set(w.path, { data, updateTime: stamp });
    }
  }

  async query(collection: string, filters: Filter[], limit = 200): Promise<Doc[]> {
    const out: Doc[] = [];
    for (const [path, d] of this.docs) {
      const parts = path.split("/");
      if (parts.length !== 2 || parts[0] !== collection) continue;
      const ok = filters.every(([f, op, v]) => {
        const x = d.data[f] as never;
        return op === "==" ? x === v : op === "<" ? x < (v as never) : x <= (v as never);
      });
      if (ok) out.push(await this.get(path));
    }
    return out.slice(0, limit);
  }
}

export class FakeRazorpay implements RazorpayApi {
  readonly keyId = "rzp_test_key";
  orders: RzpOrder[] = [];
  payments = new Map<string, RzpPayment>();
  captured: string[] = [];

  async createOrder(amount: number): Promise<RzpOrder> {
    const o = { id: `order_${this.orders.length + 1}ABC`, amount, currency: "INR" };
    this.orders.push(o);
    return o;
  }

  async getPayment(id: string): Promise<RzpPayment> {
    const p = this.payments.get(id);
    if (!p) throw new Error("no such payment");
    return { ...p };
  }

  async capture(id: string): Promise<RzpPayment> {
    const p = this.payments.get(id)!;
    p.status = "captured";
    this.captured.push(id);
    return { ...p };
  }
}

export class FakePlay implements PlayApi {
  purchases = new Map<string, ProductPurchase>();
  acknowledged: string[] = [];
  voided: VoidedPurchase[] = [];
  voidedQueriedFrom?: number;

  async getProductPurchase(_productId: string, token: string) {
    return this.purchases.get(token) ?? null;
  }
  async acknowledge(_productId: string, token: string) {
    this.acknowledged.push(token);
  }
  async voidedPurchases(startTimeMs: number) {
    this.voidedQueriedFrom = startTimeMs;
    return this.voided;
  }
}
