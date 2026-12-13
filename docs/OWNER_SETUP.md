# SSB Prep: what you (the owner) need to do

Do these steps in order. Each one takes 5–15 minutes. When you finish a step, tell Claude **"Step N done"**. Claude does everything else: coding, deploying, testing and seeding data.

## Money: what is free and what isn't

| Item | Cost |
|---|---|
| Firebase (Spark plan) | **Free**, no card |
| Google Cloud service account | **Free**, no card, no billing needed |
| Cloudflare Worker (our mini-server) | **Free**, no card |
| Razorpay | **No fee to set up.** Razorpay keeps about 2% (+GST) of each payment a candidate makes. You never pay anything from your own pocket. |
| Google Play Console | **US$25, paid once in your lifetime.** Google charges this to publish any app on the Play Store. There is no free way around it. You only need it in Step 7, just before launch. If you already have a Play developer account, there's nothing to pay. |

Nothing here becomes paid later by surprise:
- The Spark plan has no billing account, so Firebase can't charge you. Over the free limit, it just stops working for the day.
- The Cloudflare free plan works the same way.

## Rules for secrets (important)
- **Never paste a password, key secret or JSON key file into chat with Claude**, into WhatsApp, or into any file in the project folder.
- When a step says *"type it into the hidden prompt"*, the terminal shows nothing while you type or paste. That's normal. Press Enter.
- Keep downloaded key files in **`D:\keys\`**. Create this folder. It's outside the project, so the files can never be uploaded to GitHub.

## How to open a terminal (needed in some steps)
1. Press **Windows key**, type **PowerShell**, press Enter.
2. To go to the project folder, type this and press Enter:
   ```
   cd "D:\SSB Prep"
   ```

---

## Step 0: Connect your Pixel for testing (every time Claude wants to test)
You don't need Android Studio for this.

1. Phone and laptop must be on the **same Wi-Fi**.
2. On the Pixel: **Settings → System → Developer options → Wireless debugging**. Turn it **ON**, then tap the words "Wireless debugging" to open its page.
3. Tap **"Pair device with pairing code"**. A box shows a **6-digit code** and an **IP address & port**, for example `192.168.1.105:37421`.
4. **Keep that box open.** Tell Claude the code and the IP:port. Pairing codes are not secret. Claude pairs and connects.

   Or run it yourself in PowerShell:
   ```
   & "D:\Android\Sdk\platform-tools\adb.exe" pair 192.168.1.105:37421 123456
   ```
   Use your own IP:port and code.
5. You only need to pair once. Later, just turn Wireless debugging on and tell Claude.

> In Android Studio, the same option is in the device drop-down at the top of the window: **"Pair Devices Using Wi-Fi"**. If you don't see a drop-down, use **View → Tool Windows → Device Manager**, then the Wi-Fi icon. The phone steps above are simpler.

## Step 1: Regenerate the Razorpay secret (free)
The old live secret was pasted into a chat, so it must be replaced.
1. Log in at **dashboard.razorpay.com** (Live mode, the toggle at the top).
2. **Account & Settings → API Keys → Regenerate Key**. Confirm.
3. You'll see a **Key ID** (`rzp_live_…`) and a **Key Secret**. Click **Download Key Details** and save the file in `D:\keys\`. The secret is shown only once.
4. While you're in Razorpay: **Account & Settings → Payment Capture → Automatic capture → ON**. Choose immediate capture if it asks.

Tell Claude: "Step 1 done". Don't send the keys.

## Step 2: Create the service account (free, no billing)
This is the robot account our mini-server uses to read and write the database and to check Play purchases.
1. Go to **console.cloud.google.com** and log in with the same Google account as Firebase.
2. At the top, click the project picker and choose **ssb-prep-app**.
3. Left menu (☰) → **IAM & Admin → Service Accounts → + Create service account**.
   - Name: `ssbprep-worker`. Click **Create and continue**.
   - Role: search **Cloud Datastore User**, select it, click **Continue**, then **Done**.
4. Click the new account (`ssbprep-worker@ssb-prep-app.iam.gserviceaccount.com`). Go to the **Keys** tab → **Add key → Create new key → JSON → Create**. A `.json` file downloads.
5. Move that file to **`D:\keys\ssbprep-worker.json`**. Rename it exactly to that.
6. If it says **"Key creation is disabled"** (an organisation policy), tell Claude. There's a workaround.

Tell Claude: "Step 2 done". Claude reads the file directly from the computer and never shows its contents.

## Step 3: Cloudflare account (free, no card)
1. Go to **dash.cloudflare.com/sign-up**. Sign up with your email and a password, then verify your email.
2. In the left menu open **Workers & Pages**. If it asks you to choose a **workers.dev subdomain**, pick any name, for example `ssbprep`. Skip any plan or upgrade screen; the **Free** plan is enough.
3. Open PowerShell (see above) and run:
   ```
   cd "D:\SSB Prep\server\worker"
   npx wrangler login
   ```
   A browser opens. Click **Allow**, then close the browser tab.
4. In the same PowerShell window, add the secrets. Run each line, then **paste the value into the hidden prompt** and press Enter. If it asks *"create a new Worker?"*, type `y`.
   ```
   npx wrangler secret put RAZORPAY_KEY_ID
   ```
   Paste the **Key ID** from Step 1 (`rzp_live_…`).
   ```
   npx wrangler secret put RAZORPAY_KEY_SECRET
   ```
   Paste the **new Key Secret** from Step 1.
   ```
   npx wrangler secret put RAZORPAY_WEBHOOK_SECRET
   ```
   Make up a long random password (30+ letters and digits), paste it, and **save it in `D:\keys\webhook-secret.txt`**. You need it again in Step 5.

Tell Claude: "Step 3 done". Claude then adds the service-account key, deploys the server and gives you its web address.

## Step 4: Firebase console checks (free)
Open **console.firebase.google.com** and choose **ssb-prep-app**.
1. **Build → Authentication → Sign-in method**: make sure **Email/Password** and **Google** are both **Enabled**.
2. **Build → Firestore Database**: it should show a database. If it asks to create one, choose **production mode** and location **asia-south1 (Mumbai)**.
3. **Build → App Check → Apps**: click the Android app → **Play Integrity → Register**. If it asks for a SHA-256 fingerprint, tell Claude and Claude will give it to you. Leave **"Enforce"** OFF for now. Claude tells you when to turn it on.

Tell Claude: "Step 4 done". Claude then deploys the database security rules and adds your assessor profile.

## Step 4b: Two small extras (5 minutes)
1. **Register the test-phone token** so the debug app may talk to the server:
   - Firebase console → **Build → App Check → Apps** tab.
   - On the Android app, click the **⋮ menu → Manage debug tokens → Add debug token**.
   - Name: `Pixel 9`. Value: the token Claude gives you, which looks like `6a3ea2e3-…`.
   - Click **Save**.
2. **Log in to Firebase again on this PC** so Claude can deploy the database rules. Open PowerShell and run:
   ```
   firebase login --reauth
   ```
   A browser opens. Choose your Google account and click **Allow**.

## Step 5: Razorpay webhook (free, after Claude gives you the server address)
1. Razorpay dashboard (Live mode) → **Account & Settings → Webhooks → + Add New Webhook**.
2. **Webhook URL**: `https://ssbprep-worker.mayankews-chanakya1.workers.dev/razorpayWebhook`
3. **Secret**: the password you saved in `D:\keys\webhook-secret.txt` in Step 3.
4. **Active events**: tick **payment.captured** and **order.paid**. Then **Create Webhook**.

Tell Claude: "Step 5 done".

## Step 5b: Razorpay TEST keys (free, no real money, 5 minutes)
This lets you try the whole payment flow in the test app with **fake** payments.
1. Razorpay dashboard → switch the top toggle from **Live** to **Test Mode**.
2. **Account & Settings → API Keys → Generate Test Key**. Copy the **Key ID** (`rzp_test_…`) and the **Key Secret**.
3. In PowerShell:
   ```
   cd "D:\SSB Prep\server\worker"
   npx wrangler secret put RAZORPAY_KEY_ID --env test
   ```
   Paste the `rzp_test_…` Key ID, then:
   ```
   npx wrangler secret put RAZORPAY_KEY_SECRET --env test
   ```
   Paste the test Key Secret.
4. Switch Razorpay back to **Live** mode when you're done.

How to pay in the test app: on the Razorpay screen choose **UPI** and enter `success@razorpay`, or use the test card `4111 1111 1111 1111` with any future expiry, any CVV and OTP `1234`. Nothing is charged. Test bookings are tagged "test", and Claude deletes them afterwards.

## Step 6: Admin role for you (free, 5 minutes)
This lets you see the assessor panel in the app.
1. Firebase console → ⚙ **Project settings → Service accounts → Generate new private key → Generate key**.
2. Save it as **`D:\keys\firebase-admin.json`** and tell Claude **which email you log into the app with**.
3. Claude gives you the admin role. Then **delete that key**:
   - console.cloud.google.com → IAM & Admin → Service Accounts → `firebase-adminsdk-…` → **Keys** → 🗑 delete the key you just made.
   - Then delete the file from `D:\keys\`.

## Step 7: Google Play Console (only before launch; US$25 once)
1. Go to **play.google.com/console** and create a developer account (US$25 once). If you already have one, skip this.
   > A **personal** account created after Nov 2023 must run a **closed test with at least 12 testers for 14 days** before going public. Start finding 12 friends with Android phones early.
2. **Create app**:
   - Name: SSB Prep
   - Default language: English (India)
   - App
   - Free
3. Claude builds the first release file (AAB) for you to upload. After that:
   - **Monetize → Products → In-app products → Create product**, four times:
     - Product IDs: `practice_set_3`, `practice_set_4`, `practice_set_5`, `practice_set_6`
     - Name: "Practice Set N (TAT + WAT + SRT)"
     - Price: ₹50
     - Activate each one.
   - **Users and permissions → Invite new users** → email `ssbprep-worker@ssb-prep-app.iam.gserviceaccount.com`:
     - **App permissions** → add SSB Prep → tick **View financial data** and **Manage orders and subscriptions** → **Invite user**.
     - Google can take up to 24 hours to activate this.

## Step 8: Upload key (at launch; Claude will guide you live)
This is the key that signs your app. Claude runs the command with you. You choose the passwords, and you keep the file and passwords **forever**, for example in Google Password Manager or a notebook. Losing them makes updating the app painful.

---

### Progress tracker
- [x] Step 0 Pixel paired
- [x] Step 1 Razorpay secret regenerated + auto-capture on
- [x] Step 2 Service account key in `D:\keys\ssbprep-worker.json`
- [x] Step 3 Cloudflare account + wrangler login + 3 secrets
- [x] Step 4 Firebase checks
- [x] Step 4b Debug token + firebase login --reauth
- [x] Step 5 Razorpay webhook
- [x] Step 5b Razorpay TEST keys for the test server
- [ ] Step 6 Admin role
- [ ] Step 7 Play Console (before launch)
- [ ] Step 8 Upload key (at launch)

---

## Reference for Claude / developers (owner can ignore)
- Test Worker: `npx wrangler deploy --env test` → ssbprep-worker-test (TEST_MODE, Razorpay test keys, no crons). Debug builds use `ssbprep.workerUrlTest`. Clean up test data with `npx tsx scripts/devSimulatePaid.ts --cleanup` (in functions/, with GOOGLE_APPLICATION_CREDENTIALS).
- Worker deploy: `cd server\worker; npm ci; npm test; Get-Content D:\keys\ssbprep-worker.json -Raw | npx wrangler secret put GCP_SERVICE_ACCOUNT_JSON; npx wrangler deploy`. Then put the URL in `gradle.properties` → `ssbprep.workerUrl`. Health check: `<url>/health`.
- Rules and indexes: `firebase deploy --only firestore`. The CLI is already logged in on this PC.
- Seed assessors (gitignored `functions/seed/assessors.local.json`, which includes the private `telegram` handle): `cd functions; $env:GOOGLE_APPLICATION_CREDENTIALS="D:\keys\ssbprep-worker.json"; npm run seed:assessors -- --project ssb-prep-app`.
- Roles: `$env:GOOGLE_APPLICATION_CREDENTIALS="D:\keys\firebase-admin.json"; npm run set-role -- --email <email> --role admin` (and `--role assessor --assessor mayank-sharma`).
- Paid content: the same service-account env, then `npm run upload:content -- --project ssb-prep-app`.
- Worker crons: release unpaid holds every 5 min, and revoke voided Play purchases hourly. Play RTDN isn't needed.
- Free-plan limits: Cloudflare allows 100k requests a day and 10 ms CPU per request. Firestore Spark allows 50k reads and 20k writes a day.
