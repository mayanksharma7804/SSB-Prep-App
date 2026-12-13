# Owner setup checklist (Firebase Spark + Cloudflare Worker)

These are things only the account owner can do. Run commands from the repo root in PowerShell unless a step says otherwise.
**Never paste secrets into code, chat or commits.** Use the hidden prompts shown below.

The architecture is in `docs/REBUILD_PLAN.md` §2d. In short:
- **Firebase on the free Spark plan:** Auth, Firestore and App Check. No Cloud Functions and no Storage.
- **A free Cloudflare Worker (`server/worker`):**
  - Verifies Play purchases.
  - Runs Razorpay orders and the webhook.
  - Holds interview slots.
  - After a candidate pays, shows them the assessor's Telegram handle.

---

## 1. Rotate leaked keys (do this first)
- **Razorpay:** the live key secret was pasted into a chat, so treat it as compromised.
  - Go to Dashboard → Account & Settings → API Keys → **Regenerate**.
  - Enter the new secret only in step 4 (`wrangler secret put`).
- **NewsAPI:** the app no longer uses it. Delete the key or the account.

## 2. Firebase project `ssb-prep-app` (Spark / free)
1. Build → Authentication → Sign-in method: enable **Email/Password** and **Google**.
2. Build → Firestore: create the database in **asia-south1 (Mumbai)** in production mode, if it doesn't exist yet.
3. App Check:
   - Register the Android app with **Play Integrity**.
   - For debug builds, add the debug token from Logcat (`DebugAppCheckProvider`) under *Manage debug tokens*.
4. Project settings → Your apps → Android:
   - Add the **SHA-1 and SHA-256** fingerprints for your debug key (`gradlew signingReport`), your upload key, and the Play App Signing key (from Play Console).
   - Download the new `google-services.json` into `app/`.
5. Deploy the security rules and indexes:
   ```
   npm i -g firebase-tools   # once
   firebase login
   firebase deploy --only firestore
   ```

## 3. Service account for the Worker
This account lets the Worker write to Firestore and call the Play Developer API.

1. Open console.cloud.google.com and select project **ssb-prep-app**. Go to IAM & Admin → **Service accounts** → *Create*.
   - Name: `ssbprep-worker`.
   - Role: **Cloud Datastore User**. Nothing else.
2. Open the account → **Keys** → Add key → JSON. Save the file **outside the repo**, for example `D:\keys\ssbprep-worker.json`.
3. Note the account's email, `ssbprep-worker@ssb-prep-app.iam.gserviceaccount.com`. You need it for Play Console in step 7.

## 4. Cloudflare Worker (free plan, no card)
1. Create a free account at dash.cloudflare.com. Pick a `workers.dev` subdomain when it asks.
2. Install, test and log in:
   ```
   cd server\worker
   npm ci
   npm test
   npx wrangler login
   ```
3. Enter the secrets. Each command opens a hidden prompt, so paste the value there:
   ```
   npx wrangler secret put RAZORPAY_KEY_ID          # rzp_live_… (the key id, not the secret)
   npx wrangler secret put RAZORPAY_KEY_SECRET      # the NEW secret from step 1
   npx wrangler secret put RAZORPAY_WEBHOOK_SECRET  # any long random string; reuse it in step 6
   Get-Content D:\keys\ssbprep-worker.json -Raw | npx wrangler secret put GCP_SERVICE_ACCOUNT_JSON
   ```
4. Deploy:
   ```
   npx wrangler deploy
   ```
   It prints the URL, for example `https://ssbprep-worker.<subdomain>.workers.dev`.
   Opening `<url>/health` should show `{"ok":true}`.
5. Paste that URL into `gradle.properties` as `ssbprep.workerUrl=https://…`.
6. After that, `npx wrangler tail` shows live logs.
   - The logs never contain secrets or card data.
   - Cron jobs run on their own: unpaid slot holds are released every 5 minutes, and refunded set purchases are revoked every hour.

> Free-plan limits: 100,000 requests a day and 10 ms of CPU per request. That is far more than launch needs.

## 5. Seed assessors and give yourself admin
The seed file `functions/seed/assessors.local.json` is gitignored. It holds each assessor's public profile, plus `private.email` and `private.telegram`. The Telegram handle is only ever shown to a candidate **after they pay**.

```
cd functions
npm ci
$env:GOOGLE_APPLICATION_CREDENTIALS = "D:\keys\ssbprep-worker.json"
npm run seed:assessors -- --project ssb-prep-app
```

To set your admin role:
1. Firebase console → Project settings → Service accounts → **Generate new private key**. This gives you an Admin SDK key, which is the only kind that can set roles.
2. Run:
   ```
   $env:GOOGLE_APPLICATION_CREDENTIALS = "D:\keys\firebase-admin.json"
   npm run set-role -- --email <your login email> --role admin
   npm run set-role -- --email <assessor login email> --role assessor --assessor mayank-sharma
   ```
3. **Delete that admin key afterwards**: Cloud console → Service accounts → firebase-adminsdk → Keys.

Sign out and back in on the app to see the assessor panel.

## 6. Razorpay
1. Account & Settings → **Payment capture**: turn on **automatic capture**.
2. Webhooks → Add:
   - URL: `https://<your worker>/razorpayWebhook`
   - Events: **payment.captured** and **order.paid**
   - Secret: the same value as `RAZORPAY_WEBHOOK_SECRET`
3. Test it in Razorpay **test mode** first, with test keys in the Worker. Then switch both to live.

## 7. Google Play Console (before release)
1. Create the app (`com.ssbprep`) and enroll in **Play App Signing**.
2. Monetize → Products → In-app products: create **practice_set_3** to **practice_set_6**.
   - One-time purchase, ₹50 each.
   - Title: "Practice Set N (TAT + WAT + SRT)".
3. Users & permissions → **Invite** `ssbprep-worker@ssb-prep-app.iam.gserviceaccount.com`.
   - App permissions: *View financial data* and *Manage orders and subscriptions*.
   - This lets the Worker verify and acknowledge purchases, and see refunds.
   - It can take up to 24 h to take effect.
4. Real-time developer notifications are **not needed**, because the Worker polls for refunds every hour.
5. If your developer account is a **personal account created after Nov 2023**, Play requires a **closed test with ≥12 testers for 14 consecutive days** before you can apply for production. Recruit testers early.

## 8. Upload key (keep it safe forever)
```
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```
Create `keystore.properties` next to `settings.gradle.kts`. It is gitignored.
```
storeFile=upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
Back up `upload.jks` and its passwords in a password manager.

## 9. Paid practice content
1. Put sets 3–6 in `content-private/`. The TAT images are already there.
2. Run:
   ```
   cd functions
   $env:GOOGLE_APPLICATION_CREDENTIALS = "D:\keys\ssbprep-worker.json"
   npm run upload:content -- --project ssb-prep-app
   ```
