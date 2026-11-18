/**
 * Grants or removes a staff role via custom claims.
 *   npm run set-role -- --email you@example.com --role admin
 *   npm run set-role -- --email assessor@example.com --role assessor --assessor mayank-sharma
 *   npm run set-role -- --email someone@example.com --role none
 * The user must sign out and back in (or wait ~1h) for the new claims to apply.
 */
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

function arg(name: string): string | undefined {
  const i = process.argv.indexOf(`--${name}`);
  return i > -1 ? process.argv[i + 1] : undefined;
}

const projectId = arg("project") ?? "ssb-prep-app";
const email = arg("email");
const role = arg("role");
const assessorId = arg("assessor");

if (!email || !role || !["admin", "assessor", "none"].includes(role)) {
  console.error("Usage: --email <email> --role admin|assessor|none [--assessor <assessorId>] [--project <id>]");
  process.exit(1);
}
if (role === "assessor" && !assessorId) {
  console.error("--assessor <assessorId> is required for the assessor role");
  process.exit(1);
}

initializeApp({ credential: applicationDefault(), projectId });

(async () => {
  const user = await getAuth().getUserByEmail(email);
  const claims =
    role === "none" ? {} : role === "admin" ? { role: "admin", ...(assessorId ? { assessorId } : {}) } : { role: "assessor", assessorId };
  await getAuth().setCustomUserClaims(user.uid, claims);
  console.log(`✓ ${email}: ${JSON.stringify(claims)}`);
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
