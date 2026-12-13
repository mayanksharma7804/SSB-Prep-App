# SSB Prep

An Android app for candidates preparing for the **Services Selection Board (SSB)**. It covers psychology tests with real SSB timing, a full learning guide, and 1-on-1 mock interviews and dossier reviews with recommended candidates.

> Coming soon on Google Play.

## Screenshots

| Home | Practice | Unlock a set | Your responses |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/home.png" width="200"> | <img src="docs/screenshots/practice.png" width="200"> | <img src="docs/screenshots/unlock-set.png" width="200"> | <img src="docs/screenshots/your-responses.png" width="200"> |

| Learn | Mock interview | Full dossier | Countdown widget |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/learn.png" width="200"> | <img src="docs/screenshots/mock-interview.png" width="200"> | <img src="docs/screenshots/dossier-complete.png" width="200"> | <img src="docs/screenshots/widget.png" width="200"> |

## Features

**Practice (psych tests)**
- **TAT, WAT, SRT and SDT** with real SSB timings: TAT gives 30 s per picture and 4 min to write, WAT 15 s per word, SRT 30 min for 60 situations.
- **Timed** mode and **Normal** (self-paced) mode, with pause and exit.
- **Full dossier simulation**: TAT → WAT → SRT → SDT back to back with briefings (1 h 54 min), like Day 2 at the SSB.
- **Answers typed in the app are autosaved** while you write, so closing the app midway loses nothing.
- **Practice history and review**: see every answer under a heading like "WAT Test 3", and download it as **PDF or text**.
- **Sets 1–2 are free**; sets 3–6 cost **₹50 each**, a one-time purchase that unlocks that set's TAT, WAT and SRT.

**Learn**
- 34 topics: the 5-day SSB procedure, screening (OIR, PPDT), psychology, GTO tasks, the personal interview, the 15 OLQs, and forces knowledge (ranks, missiles, awards).
- Offline search and an **OLQ self-assessment**.

**Services with recommended candidates**
- **1-on-1 Mock Interview (₹599)**: pick a date and a slot (9:00 or 10:15 PM IST) and pay. You then get your assessor's Telegram contact.
- **Psych Dossier Analysis (₹199)**: pay, then send your dossier PDF and get detailed feedback.
- An assessor panel lets assessors manage their bookings.

**Also**
- A home-screen **SSB countdown widget**, plus physicals and education details with a BMI hint.
- Light and dark themes, Google or email sign-in, and an in-app privacy policy and terms.
- Paid test content can't be screenshotted.

## How it's built

| Part | Tech |
|---|---|
| Android app | Kotlin, Jetpack Compose (Material 3), Hilt, Navigation (type-safe routes), Room, DataStore, Glance widget, Coil, R8 |
| Accounts and data | Firebase Authentication, Cloud Firestore with security rules, App Check (Play Integrity), Crashlytics. Runs on the **free Spark plan** |
| Server | **Cloudflare Worker** (TypeScript, free plan). It verifies Firebase ID and App Check tokens, creates Razorpay orders and verifies payments (signature check plus webhook), verifies Google Play purchases, and runs scheduled jobs that release unpaid slot holds and revoke refunded purchases |
| Payments | Google Play Billing for practice sets (Play Store installs), and Razorpay for services and for sets in non-Play installs |

**Security rules the design follows:**
- The app never decides that something is paid. Only the server writes payment, booking and unlock state, after the payment provider confirms it.
- Prices live on the server.
- The assessor's contact is revealed only after a verified payment.
- Practice answers stay on the phone.

## Project structure

```
app/                     Android app (Compose)
  src/main/java/com/ssbprep/
    core/                design system, data (Firestore, Room, DataStore), billing, payments, export, navigation
    feature/             home, practice, session (test engine), learn, services, profile, auth
    widget/              countdown widget (Glance)
  src/test/              JVM unit tests
server/worker/           Cloudflare Worker (payments, bookings, purchase verification) and its tests
functions/scripts/       admin scripts: seed assessors, upload paid content, set roles
firestore.rules          database security rules (+ firestore.indexes.json)
docs/                    owner setup guide, tester guide, rebuild plan, screenshots
```

## Building

Requirements: Android Studio (JDK 17+), Android SDK 36, Node.js 20+.

1. Add your Firebase config as `app/google-services.json`. It's gitignored.
2. In `gradle.properties`, set `ssbprep.workerUrl` (the live Worker) and optionally `ssbprep.workerUrlTest` (the test Worker, which uses Razorpay test mode).
3. Build and test:
   ```
   ./gradlew testDebugUnitTest assembleDebug   # debug build (test Worker)
   ./gradlew assembleBeta                       # release-like tester APK (test Worker, test payments)
   ./gradlew assembleRelease                    # release (needs keystore.properties)
   ```

**Worker** (`server/worker`):
```
npm install
npm test                          # 39 tests
npx wrangler deploy               # live
npx wrangler deploy --env test    # test (Razorpay test mode)
```
Secrets go in with `npx wrangler secret put <NAME>`. They are never stored in the repo.

**Database rules:** `firebase deploy --only firestore`.

For first-time setup (Firebase, Cloudflare, Razorpay, Play Console), see [docs/OWNER_SETUP.md](docs/OWNER_SETUP.md). To hand out a test build, see [docs/TESTER_GUIDE.md](docs/TESTER_GUIDE.md).

## Disclaimer

SSB Prep is an independent preparation tool. It is not affiliated with, or endorsed by, the Indian Armed Forces, the Ministry of Defence or any Services Selection Board.
