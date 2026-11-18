/**
 * Uploads paid practice sets from ../content-private to Cloud Storage at practice/{set}/...
 * Storage rules only let users who unlocked that set read it.
 *
 * Expected local layout (gitignored):
 *   content-private/tat/set3/01.jpg … 11.jpg
 *   content-private/wat/set3.json   (array of 60 strings)
 *   content-private/srt/set3.json   (array of 60 strings)
 *
 * Usage: npm run upload:content -- --project ssb-prep-app
 */
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { extname, resolve } from "node:path";
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getStorage } from "firebase-admin/storage";

const projectId = process.argv[process.argv.indexOf("--project") + 1] || "ssb-prep-app";
initializeApp({ credential: applicationDefault(), projectId, storageBucket: `${projectId}.firebasestorage.app` });
const bucket = getStorage().bucket();
const root = resolve(__dirname, "..", "..", "content-private");

const MIME: Record<string, string> = { ".jpg": "image/jpeg", ".jpeg": "image/jpeg", ".png": "image/png", ".webp": "image/webp", ".json": "application/json" };

async function put(local: string, remote: string) {
  const contentType = MIME[extname(local).toLowerCase()];
  if (!contentType) throw new Error(`Unsupported file: ${local}`);
  await bucket.upload(local, { destination: remote, metadata: { contentType, cacheControl: "private, max-age=86400" } });
  console.log(`✓ ${remote}`);
}

(async () => {
  for (let set = 3; set <= 6; set++) {
    const tatDir = resolve(root, "tat", `set${set}`);
    if (existsSync(tatDir)) {
      for (const f of readdirSync(tatDir).sort()) await put(resolve(tatDir, f), `practice/${set}/tat/${f}`);
    }
    for (const kind of ["wat", "srt"]) {
      const f = resolve(root, kind, `set${set}.json`);
      if (existsSync(f)) {
        const items = JSON.parse(readFileSync(f, "utf8"));
        if (!Array.isArray(items) || items.length !== 60) throw new Error(`${f} must be an array of 60 items`);
        await put(f, `practice/${set}/${kind}.json`);
      }
    }
  }
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
