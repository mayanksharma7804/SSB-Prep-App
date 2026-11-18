# Owner setup checklist

Things only the account owner can do. Each step says when it's needed. Commands run from the repo root
unless noted. Never paste secrets into code, chat or commits — use the commands shown.

## Now (before M2 testing on real backend)

### 1. Rotate leaked keys (they are in public GitHub history)
- **NewsAPI**: newsapi.org → account → regenerate key. The new app no longer uses NewsAPI, so you can
  also just delete the account.
- **Razorpay**: Dashboard → Account & Settings → API Keys → *Regenerate* (test and live).
- Strongly recommended: make the GitHub repo **private** (Settings → General → Danger zone →
  Change visibility). Then paid content in `content-private/` can safely be committed as a backup.

### 2. Firebase project `ssb-prep-app`
1. Console → ⚙ Usage and billing → upgrade to **Blaze** (pay-as-you-go; this app stays well inside
   the free tier at launch, but Functions + Secret Manager require Blaze). Set a **budget alert** (₹500).
2. Build → Authentication → Sign-in method: enable **Email/Password** and **Google**.
3. Build → Firestore → create database in **asia-south1 (Mumbai)**, production mode.
4. Build → Storage → get started, same region.
5. App Check → register the Android app with **Play Integrity**. For debug builds, add the debug
   token printed in Logcat (`DebugAppCheckProvider`) under *Manage debug tokens*.
6. Project settings → Your apps → Android → add **SHA-1 and SHA-256** for: your debug key
   (`gradlew signingReport`), your upload key, and the Play App Signing key (from Play Console).
   Then download the new `google-services.json` into `app/`.

### 3. Secrets for Cloud Functions
```
firebase login
firebase functions:secrets:set RAZORPAY_KEY_ID
firebase functions:secrets:set RAZORPAY_KEY_SECRET
firebase functions:secrets:set RAZORPAY_WEBHOOK_SECRET
firebase functions:secrets:set MAIL_USER        # Gmail address that sends booking/dossier mails
firebase functions:secrets:set MAIL_PASS        # Google Account → Security → App passwords (needs 2-Step)
```

### 4. Deploy backend
```
cd functions && npm ci && npm run test:unit && npm run test:rules && cd ..
firebase deploy --only firestore,storage,functions
```
Grant the cross-service rules permission if the CLI asks (Storage rules read Firestore).

### 5. Seed assessors + give yourself admin
```
gcloud auth application-default login
cd functions
npm run seed:assessors -- --project ssb-prep-app
npm run set-role -- --email <your login email> --role admin --assessor mayank-sharma
```
Sign out and back in on the app to pick up the admin/assessor panel.

### 6. Razorpay webhook
Dashboard → Webhooks → Add: URL = `https://asia-south1-ssb-prep-app.cloudfunctions.net/razorpayWebhook`,
events **payment.captured** and **order.paid**, secret = the same value you set as
`RAZORPAY_WEBHOOK_SECRET`. Turn on **auto-capture** (Payment Capture settings).

## Before release (M5–M7)

### 7. Google Play Console
1. Create the app (`com.ssbprep`), enroll in **Play App Signing**.
2. Monetize → Products → In-app products: create **practice_set_3, practice_set_4, practice_set_5,
   practice_set_6**, one-time, ₹50 each, title "Practice Set N (TAT + WAT + SRT)".
3. Setup → API access: link the Google Cloud project, then in Users & permissions invite the
   Functions service account (`ssb-prep-app@appspot.gserviceaccount.com` or the compute default SA)
   with *View financial data* and *Manage orders and subscriptions*.
4. Monetize → Monetization setup → Real-time developer notifications: topic
   `projects/ssb-prep-app/topics/play-rtdn` (create it in Pub/Sub first; grant
   `google-play-developer-notifications@system.gserviceaccount.com` the Publisher role).
5. If your developer account is a **personal account created after Nov 2023**: run a **closed test
   with ≥12 testers for 14 consecutive days** before you can apply for production. Recruit testers early.

### 8. Upload key (keep it safe forever — losing it is painful)
```
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```
Create `keystore.properties` (gitignored) next to `settings.gradle.kts`:
```
storeFile=upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
Back up `upload.jks` + passwords in a password manager.

### 9. Paid content
Put sets 3–6 in `content-private/` (TAT images are already there) and run
`cd functions && npm run upload:content -- --project ssb-prep-app`.
