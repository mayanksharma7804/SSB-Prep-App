/**
 * Minimal Firestore client over the REST API (Spark plan: no Admin SDK runtime here).
 * The service account bypasses security rules, so every write in this Worker must be deliberate.
 * Concurrency: atomic multi-document commits guarded by preconditions (exists / updateTime),
 * retried by callers on [ConflictError] — optimistic concurrency instead of transactions.
 */
import type { GoogleAuth } from "./google.ts";

export type Fields = Record<string, unknown>;

export interface Doc {
  path: string;
  exists: boolean;
  data: Fields;
  /** Opaque version stamp; pass back as a precondition to detect concurrent writes. */
  updateTime?: string;
}

export type Precondition = { exists: boolean } | { updateTime: string };

export type Transform =
  | { field: string; kind: "serverTime" }
  | { field: string; kind: "arrayUnion" | "arrayRemove"; values: unknown[] }
  | { field: string; kind: "increment"; by: number };

export interface Write {
  path: string;
  /** Fields to write. Without [merge] the document is replaced by exactly these fields. */
  set?: Fields;
  /** Only the fields in [set] (and [transforms]) change; others are kept. */
  merge?: boolean;
  delete?: boolean;
  precondition?: Precondition;
  transforms?: Transform[];
}

export type Filter = [field: string, op: "==" | "<" | "<=", value: unknown];

export interface Db {
  get(path: string): Promise<Doc>;
  /** Atomic: all writes apply, or none (throws [ConflictError] if a precondition fails). */
  commit(writes: Write[]): Promise<void>;
  query(collection: string, filters: Filter[], limit?: number): Promise<Doc[]>;
}

/** A commit precondition failed (document changed, already exists, or is missing). Retry or give up. */
export class ConflictError extends Error {}

/** Runs [fn] again (up to [tries] times) when a commit loses a race. */
export async function withRetry<T>(fn: () => Promise<T>, tries = 4): Promise<T> {
  for (let i = 1; ; i++) {
    try {
      return await fn();
    } catch (e) {
      if (!(e instanceof ConflictError) || i >= tries) throw e;
      await new Promise((r) => setTimeout(r, 40 * i + Math.random() * 40));
    }
  }
}

// ---- Value encoding -------------------------------------------------------------------------

type Value = Record<string, unknown>;

export function encodeValue(v: unknown): Value {
  if (v === null || v === undefined) return { nullValue: null };
  if (typeof v === "boolean") return { booleanValue: v };
  if (typeof v === "number") return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v };
  if (typeof v === "string") return { stringValue: v };
  if (v instanceof Date) return { timestampValue: v.toISOString() };
  if (Array.isArray(v)) return { arrayValue: { values: v.map(encodeValue) } };
  if (typeof v === "object") return { mapValue: { fields: encodeFields(v as Fields) } };
  throw new Error(`Unsupported Firestore value: ${typeof v}`);
}

export function encodeFields(f: Fields): Record<string, Value> {
  const out: Record<string, Value> = {};
  for (const [k, v] of Object.entries(f)) if (v !== undefined) out[k] = encodeValue(v);
  return out;
}

export function decodeValue(v: Value): unknown {
  if ("nullValue" in v) return null;
  if ("booleanValue" in v) return v.booleanValue;
  if ("integerValue" in v) return Number(v.integerValue);
  if ("doubleValue" in v) return Number(v.doubleValue);
  if ("stringValue" in v) return v.stringValue;
  if ("timestampValue" in v) return new Date(v.timestampValue as string);
  if ("arrayValue" in v) return (((v.arrayValue as { values?: Value[] }).values) ?? []).map(decodeValue);
  if ("mapValue" in v) return decodeFields(((v.mapValue as { fields?: Record<string, Value> }).fields) ?? {});
  if ("referenceValue" in v) return v.referenceValue;
  if ("bytesValue" in v) return v.bytesValue;
  if ("geoPointValue" in v) return v.geoPointValue;
  return undefined;
}

export function decodeFields(f: Record<string, Value>): Fields {
  const out: Fields = {};
  for (const [k, v] of Object.entries(f)) out[k] = decodeValue(v);
  return out;
}

/** Field paths are plain identifiers here; quote anything else with backticks. */
function fieldPath(name: string): string {
  return /^[A-Za-z_][A-Za-z0-9_]*$/.test(name) ? name : "`" + name.replace(/[`\\]/g, "\\$&") + "`";
}

function encodeTransform(t: Transform): Value {
  const fp = fieldPath(t.field);
  switch (t.kind) {
    case "serverTime":
      return { fieldPath: fp, setToServerValue: "REQUEST_TIME" };
    case "arrayUnion":
      return { fieldPath: fp, appendMissingElements: { values: t.values.map(encodeValue) } };
    case "arrayRemove":
      return { fieldPath: fp, removeAllFromArray: { values: t.values.map(encodeValue) } };
    case "increment":
      return { fieldPath: fp, increment: encodeValue(t.by) };
  }
}

// ---- REST client ----------------------------------------------------------------------------

export class FirestoreRest implements Db {
  private readonly base: string;
  private readonly root: string;

  constructor(
    projectId: string,
    private readonly auth: GoogleAuth,
    private readonly fetcher: typeof fetch = (...a) => fetch(...a),
  ) {
    this.root = `projects/${projectId}/databases/(default)/documents`;
    this.base = `https://firestore.googleapis.com/v1/${this.root}`;
  }

  private async call(url: string, init: RequestInit = {}): Promise<Response> {
    const token = await this.auth.accessToken();
    return this.fetcher(url, {
      ...init,
      headers: { authorization: `Bearer ${token}`, "content-type": "application/json", ...(init.headers ?? {}) },
    });
  }

  private static async fail(res: Response, what: string): Promise<never> {
    const text = await res.text();
    let status = "";
    try {
      status = (JSON.parse(text) as { error?: { status?: string } }).error?.status ?? "";
    } catch {
      /* not JSON */
    }
    if (["FAILED_PRECONDITION", "ALREADY_EXISTS", "NOT_FOUND", "ABORTED"].includes(status)) {
      throw new ConflictError(`${what}: ${status}`);
    }
    throw new Error(`Firestore ${what} failed: ${res.status} ${text.slice(0, 300)}`);
  }

  async get(path: string): Promise<Doc> {
    const res = await this.call(`${this.base}/${path}`);
    if (res.status === 404) return { path, exists: false, data: {} };
    if (!res.ok) return FirestoreRest.fail(res, `get ${path}`);
    const body = (await res.json()) as { fields?: Record<string, Value>; updateTime: string };
    return { path, exists: true, data: decodeFields(body.fields ?? {}), updateTime: body.updateTime };
  }

  async commit(writes: Write[]): Promise<void> {
    if (writes.length === 0) return;
    const body = {
      writes: writes.map((w) => {
        const out: Record<string, unknown> = {};
        if (w.delete) out.delete = `${this.root}/${w.path}`;
        else {
          const fields = w.set ?? {};
          out.update = { name: `${this.root}/${w.path}`, fields: encodeFields(fields) };
          if (w.merge) out.updateMask = { fieldPaths: Object.keys(fields).filter((k) => fields[k] !== undefined).map(fieldPath) };
          if (w.transforms?.length) out.updateTransforms = w.transforms.map(encodeTransform);
        }
        if (w.precondition) out.currentDocument = w.precondition;
        return out;
      }),
    };
    const res = await this.call(`${this.base}:commit`, { method: "POST", body: JSON.stringify(body) });
    if (!res.ok) await FirestoreRest.fail(res, "commit");
  }

  async query(collection: string, filters: Filter[], limit = 200): Promise<Doc[]> {
    const ops = { "==": "EQUAL", "<": "LESS_THAN", "<=": "LESS_THAN_OR_EQUAL" } as const;
    const fieldFilters = filters.map(([field, op, value]) => ({
      fieldFilter: { field: { fieldPath: fieldPath(field) }, op: ops[op], value: encodeValue(value) },
    }));
    const where =
      fieldFilters.length === 0 ? undefined : fieldFilters.length === 1 ? fieldFilters[0] : { compositeFilter: { op: "AND", filters: fieldFilters } };
    const res = await this.call(`${this.base}:runQuery`, {
      method: "POST",
      body: JSON.stringify({ structuredQuery: { from: [{ collectionId: collection }], where, limit } }),
    });
    if (!res.ok) return FirestoreRest.fail(res, `query ${collection}`);
    const rows = (await res.json()) as { document?: { name: string; fields?: Record<string, Value>; updateTime: string } }[];
    return rows
      .filter((r) => r.document)
      .map((r) => ({
        path: r.document!.name.slice(this.root.length + 1),
        exists: true,
        data: decodeFields(r.document!.fields ?? {}),
        updateTime: r.document!.updateTime,
      }));
  }
}
