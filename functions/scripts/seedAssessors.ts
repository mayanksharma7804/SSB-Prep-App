/**
 * Upserts assessors from seed/assessors.local.json (gitignored).
 *   Public profile → assessors/{id}          (readable by signed-in users)
 *   Contact details → assessors_private/{id} (no client access). `telegram` is shown to a candidate
 *                  only after payment, by the Worker (server/worker).
 *
 * Auth: run `gcloud auth application-default login` once, or set GOOGLE_APPLICATION_CREDENTIALS.
 * Usage: npm run seed:assessors -- --project ssb-prep-app
 */
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

const projectId = process.argv[process.argv.indexOf("--project") + 1] || "ssb-prep-app";
initializeApp({ credential: applicationDefault(), projectId });
const db = getFirestore();

interface SeedAssessor {
  id: string;
  name: string;
  credential: string;
  bio: string;
  photoUrl: string | null;
  services: string[];
  slots: string[];
  days: number[];
  active: boolean;
  order: number;
  private: { email?: string; phone?: string; telegram?: string };
}

const file = resolve(__dirname, "..", "seed", "assessors.local.json");
const assessors = JSON.parse(readFileSync(file, "utf8")) as SeedAssessor[];

(async () => {
  for (const a of assessors) {
    if (!/^[A-Za-z0-9_-]{1,64}$/.test(a.id)) throw new Error(`Bad id: ${a.id}`);
    const { private: priv, id, ...pub } = a;
    await db.doc(`assessors/${id}`).set({ ...pub, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    await db.doc(`assessors_private/${id}`).set({ ...priv, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    console.log(`✓ ${id} (${a.name})`);
  }
  await db.doc("config/public").set(
    { prices: { MOCK_INTERVIEW: 599, DOSSIER_ANALYSIS: 199, SET_UNLOCK: 50 }, freeSets: [1, 2], maxSet: 6, updatedAt: FieldValue.serverTimestamp() },
    { merge: true },
  );
  console.log("✓ config/public");
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
