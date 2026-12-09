/**
 * Uploads paid practice sets from ../content-private to Firestore (Spark plan: no Cloud Storage).
 *   practice/{set}           { wat: string[60], srt: string[60], tatCount, updatedAt }
 *   practice/{set}/tat/{nn}  { mime, data: bytes }   (one picture per doc, well under 1 MiB)
 * The security rules only let users who unlocked that set read it.
 *
 * Expected local layout (gitignored):
 *   content-private/tat/set3/01.jpg … 11.jpg   (jpg, png or webp)
 *   content-private/wat/set3.json              (array of 60 strings)
 *   content-private/srt/set3.json              (array of 60 strings)
 *
 * Needs a service-account key with Firestore access:
 *   set GOOGLE_APPLICATION_CREDENTIALS=D:\keys\ssb-prep-sa.json
 * Usage: npm run upload:content -- --project ssb-prep-app
 */
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { basename, extname, resolve } from "node:path";
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";

const projectId = process.argv[process.argv.indexOf("--project") + 1] || "ssb-prep-app";
initializeApp({ credential: applicationDefault(), projectId });
const db = getFirestore();
const root = resolve(__dirname, "..", "..", "content-private");

const MIME: Record<string, string> = { ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".webp": "image/webp" };
const MAX_PICTURE_BYTES = 900 * 1024; // Firestore documents are limited to 1 MiB.

function readList(kind: string, set: number): string[] | undefined {
  const f = resolve(root, kind, `set${set}.json`);
  if (!existsSync(f)) return undefined;
  const items = JSON.parse(readFileSync(f, "utf8"));
  if (!Array.isArray(items) || items.length !== 60 || !items.every((i) => typeof i === "string")) {
    throw new Error(`${f} must be an array of 60 strings`);
  }
  return items;
}

(async () => {
  for (let set = 3; set <= 6; set++) {
    const wat = readList("wat", set);
    const srt = readList("srt", set);
    const tatDir = resolve(root, "tat", `set${set}`);
    const pictures = existsSync(tatDir) ? readdirSync(tatDir).filter((f) => MIME[extname(f).toLowerCase()]).sort() : [];
    if (!wat && !srt && pictures.length === 0) continue;

    for (const f of pictures) {
      const bytes = readFileSync(resolve(tatDir, f));
      if (bytes.length > MAX_PICTURE_BYTES) throw new Error(`${f} is ${bytes.length} bytes; shrink it below ${MAX_PICTURE_BYTES}`);
      const id = basename(f, extname(f)).padStart(2, "0");
      await db.doc(`practice/${set}/tat/${id}`).set({ mime: MIME[extname(f).toLowerCase()], data: bytes });
      console.log(`✓ practice/${set}/tat/${id}`);
    }
    await db.doc(`practice/${set}`).set(
      { ...(wat && { wat }), ...(srt && { srt }), tatCount: pictures.length, updatedAt: FieldValue.serverTimestamp() },
      { merge: true },
    );
    console.log(`✓ practice/${set}  (wat ${wat?.length ?? 0}, srt ${srt?.length ?? 0}, tat ${pictures.length})`);
  }
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
