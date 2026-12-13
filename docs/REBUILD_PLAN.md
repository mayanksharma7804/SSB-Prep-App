# SSB Prep — Rebuild Plan (v2.0, Play Store launch)

Written 2026-11-18. Trigger: when the owner says **"start working"**, execute this plan from
Milestone 0, in order, committing after each milestone and pausing at each ⏸ checkpoint for review.

---

## 1. Decisions already made (by the owner)

| Topic | Decision |
|---|---|
| UI | **Full Jetpack Compose rewrite**, 100% Kotlin, single-activity, MVVM |
| Visual style | **Clean modern minimal** — light surfaces, one bold accent, generous whitespace; dark theme too |
| Language | **English only** (remove LocaleHelper / language toggle; all text still in `strings.xml`) |
| Mock interview | **₹599**, 1-on-1 with a recommended candidate |
| Practice sets | TAT, WAT, SRT: **Sets 1–2 free** (timed + normal mode). **₹50 unlocks Set N of all three tests together** (e.g. ₹50 → TAT Set 3 + WAT Set 3 + SRT Set 3) |
| Psych Dossier Analysis | **₹199** — candidate picks an assessor, uploads PDF; it is emailed to **that assessor** as `Name_Psych_Dossier.pdf` |
| Assessors | Multiple-assessor model. Launch assessor: **Mayank Sharma — "2x Recommended from AFSB"**. Email kept in a gitignored seed file / server-only doc, never in the repo or readable by clients |
| Mock interview slots | **9:00 PM and 10:15 PM** (default Mon–Fri; configurable per assessor) |
| App name | **Keep "SSB Prep"** (alternatives suggested, owner may switch later) |
| App logo | **Redesign** — new minimal adaptive icon (see §6) |
| TAT images | Owner confirms **not copyrighted** — keep and reuse |
| Restructure | Owner allows full restructure, tool installs, content rewrites |

### Payment-rail rule (Google Play policy)
- **₹50 set unlocks = digital content consumed in-app → MUST use Google Play Billing** (one-time
  non-consumable in-app products). Play keeps 15%. Razorpay here would get the app rejected.
- **₹599 mock interview & ₹199 dossier analysis = human services delivered outside the app →
  Razorpay** (server-side orders). Re-verify current Play Payments policy wording before shipping.

---

## 2. Answered 2026-11-18 (resolved)
1. ₹50 = Set N of TAT + WAT + SRT together → Play products `practice_set_3`, `practice_set_4`, …
   (one non-consumable per set number). Keep set counts aligned across the three tests
   (target ≥ 6 sets each at launch; WAT has 10, TAT has 6, SRT to be written). If a test has
   fewer sets than N, the store sheet shows exactly what the pack contains.
2. Dossiers / interview bookings go to **the assessor the candidate chose**. Launch assessor:
   Mayank Sharma (2x Recommended, AFSB). His email is stored in my private memory and will go into
   `functions/seed/assessors.local.json` (gitignored) → seeded into `assessors_private/{id}`.
3. Slots: **9:00 PM and 10:15 PM** IST, Mon–Fri by default, configurable per assessor.
4. Name stays **SSB Prep**; logo gets redesigned. Short alternatives to offer anytime:
   *Recommendo*, *OLQ*, *SSB Ace*, *Cadet*, *Rcmd*, *Chest No.* (check availability first).
5. TAT images: not copyrighted → keep.

## 2a. Owner feedback at M1 checkpoint (2026-11-18)
1. **Logo**: none of A/B/C. New logo must be SSB-related, have a **"+" in the centre**, and be an
   amalgam of the three services — **IAF eagle, Navy anchor, Army crossed swords**.
2. **UI**: liked the new UI, but it's monotonous (everything blue). Add colour variety — per-section
   accent colours, livelier hero cards — while staying clean and user-friendly.
3. Repo is now **private**.
4. **Login screen on launch** (as before): sign-in / new registration with **Google** or
   **email + password**.
5. **Avatar**: top-left/top-right initial → use Google profile photo; fall back to the initial;
   allow changing the photo from Profile (upload to `avatars/{uid}.jpg`).
6. **Unlock card shows the next set**: after Set 3 is bought, it reads "Unlock Set 4", etc.
7. **Full Dossier mode**: "Attempt full dossier" → choose **Male / Female** (content is male-only for
   now; female falls back with a note until female sets exist) → choose set → TAT briefing → TAT
   (12 pictures, real timing) → WAT briefing → WAT (60 words) → SRT briefing → SRT (60 situations,
   30 min) → SDT briefing (5 headings) → SDT (15 min timer) → **celebration** (confetti + 🎉) → done.
   Idea to offer: turn the completed dossier into a PDF and send it for the ₹199 analysis in one tap.

## 2d. BACKEND PIVOT — Firebase Spark (free) only (decided 2026-11-18, overrides §5 where they conflict)

Owner will **not** use Blaze. On Spark: no Cloud Functions, no Secret Manager, **no Cloud Storage**
(Blaze-only since 3 Feb 2026). Available: Auth, Firestore + rules, App Check, Hosting.

**New architecture:**
- **Mini-server = Cloudflare Worker (free plan, no card)** in `server/worker/` (TypeScript, Wrangler).
  Talks to Firestore via REST using a Google service account (JWT signed with WebCrypto).
  Secrets via `wrangler secret put` (hidden prompt): `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`,
  `RAZORPAY_WEBHOOK_SECRET`, `GCP_SERVICE_ACCOUNT_JSON`. Verifies Firebase ID token + App Check token
  on every request. Port logic from `functions/src` (payments, billing, bookings) — keep functions/
  dormant for a future Blaze upgrade.
- **₹50 set unlocks**: Play Billing → app sends token to Worker `/verifyPlayPurchase` → Worker checks
  Play Developer API (service account invited in Play Console) → writes `unlockedSets` to
  `users/{uid}/private/entitlements`. RTDN refunds: optional later (Pub/Sub push needs Blaze — use a
  periodic "voided purchases" check from the Worker's cron trigger instead).
- **₹599 / ₹199 services**: Worker `/createOrder` (server price) → Razorpay Checkout in app → Worker
  `/confirmPayment` (HMAC verify + fetch payment) + `/razorpayWebhook` (raw-body HMAC) → marks the
  booking/dossier request **paid** in Firestore. Fully automatic (owner chose automation).
- **No file uploads / no email.** After payment is verified, the Worker writes the assessor's
  **Telegram handle** into the paid booking/dossier doc; the app shows it with instructions:
  - Mock interview: "Send your PIQ and confirm your slot on Telegram: @handle (Booking ID …)".
  - Dossier analysis: "Send your psych dossier PDF named `Name_Psych_Dossier.pdf` to @handle (Ref …)".
  Telegram handle lives only in `assessors_private/{id}` (Worker-readable) and the gitignored seed
  file — **never in the APK or public docs**, and never shown before payment. Launch assessor's handle
  is in private memory.
- **Slots**: client-side Firestore transaction + rules (slot doc create-only-if-absent, one active
  request per user, booking status `awaiting_payment` → Worker sets `paid`); unpaid holds auto-expire
  after 15 min (Worker cron releases them).
- **Avatar**: Google photo, or custom photo stored as a small (≤64 KB) JPEG in Firestore
  `users/{uid}/private/avatar`. **Paid TAT images (sets 3–6)**: base64 docs in Firestore
  `practice/{set}/...`, readable only if `{set}` is in the user's entitlements (rules). WAT/SRT paid
  sets likewise as Firestore docs.
- **News**: app fetches Google News RSS directly. **Account deletion**: client-side (recent login).
- **Notifications**: in-app status only at launch (FCM sending would need the Worker; later).
- Razorpay key **secret was pasted in chat** → owner should regenerate it, then enter the new one only
  via `wrangler secret put`.

**Owner tasks for this pivot:** free Cloudflare account · create a Google Cloud service account for
project ssb-prep-app (Firestore access) + invite it in Play Console · regenerate Razorpay secret ·
Razorpay webhook → Worker URL.

## 2c. STATUS (end of session 2026-11-18) — resume from here on "start"

**Done (branch `rebuild`, pushed):** M0 · M1 · M2 backend (functions, rules + 21 tests) · login/
register (Google + email, verify, reset) · avatar + photo upload · colour palette · tri-service
crest logo · Practice engine (TAT/WAT/SRT/SDT, timed/normal, paper/typed, pause/exit) · full dossier
flow with briefings, total time (1 h 54 min) and celebration · Play Billing unlock-next-set + server
verification · history & review · 6 SRT sets · Learn (M3) with search + OLQ self-assessment.

**Remaining, in order (Spark pivot — see §2d):**
1. ✅ Verified on Pixel 2026-12-13: Learn + search, full dossier TAT→WAT→SRT→SDT→🎉 at 100×,
   countdown widget (pin dialog, live refresh), Physicals (range-check bug fixed). Booking screen
   shows "Not available" until assessors are seeded (owner Step 4).
2. **Rework for Spark**: remove Storage usage from the app (avatar → Firestore thumbnail; paid
   content → Firestore docs), client-side account deletion, direct RSS news; rewrite
   firestore.rules for client-side slots/booking requests + practice content gating; re-run rules tests.
3. ✅ **Cloudflare Worker** (`server/worker/`, done 2026-12-13, 36 tests): auth + App Check,
   Firestore REST, `/verifyPlayPurchase`, `/createOrder` (holds request + slot 20 min, Checkout
   timeout 15 min), `/confirmPayment`, `/razorpayWebhook`, crons. Not deployed yet — needs owner
   steps 1–3 in OWNER_SETUP.md. Request docs: `bookings|dossiers/{id}` {userId, service, assessorId,
   assessorName, name, amount, orderId, status awaiting_payment→paid|expired→completed|cancelled,
   holdExpiresAt, telegram (only after paid), slotConflict?, date/slot/startsAt/entry for
   interviews}; slot docs {state held|booked, bookingId, holdExpiresAt}.
4. ✅ **M5 services UI** (2026-12-13, compiles; needs the deployed Worker to test end-to-end):
   `feature/services/` — BookServiceScreen (assessor picker, date strip + 9:00/10:15 PM chips from
   live `slots`, name/entry, Razorpay Checkout via `core/payments/RazorpayCheckout` +
   MainActivity `PaymentResultWithDataListener`, then /confirmPayment), ServiceRequestScreen
   (status; after payment: Telegram handle, copy/open t.me, ready-made message, file-name rules),
   MyServicesScreen (Profile → My services), AssessorPanelScreen (staff: active/closed, mark
   completed/cancel + note). Repository: `core/data/services/ServicesRepository`.
5. ✅ **Assessor panel** — included in item 4.
4. ✅ **Physicals & education** screen (`feature/profile/PhysicalsScreen.kt`, BMI hint) — 2026-12-13.
5. **FCM** push (PushService, token registration, notification channels, POST_NOTIFICATIONS ask) +
   optional daily practice reminder (WorkManager + Hilt worker init).
6. ✅ **Glance countdown widget** (`widget/CountdownWidget.kt`, 3 h refresh + refresh on edit) + "Add to
   home screen" pin on the Home countdown — 2026-12-13, not yet tried on device.
7. ✅ Pages written in `hosting/` (index, privacy, terms, delete-account) — **not deployed**; deploy with
   `firebase deploy --only hosting` after owner OK. Owner must review the refund rules in terms.html.
8. M7: ✅ release build with R8 passes (5.3 MB) · ✅ 7 JVM unit tests (`app/src/test`) · unit tests for timers/entitlements, GitHub Actions CI, Crashlytics
   check, accessibility pass, store listing assets, signed AAB, closed testing.

**Waiting on owner (2026-12-13):** steps 0–6 in `docs/OWNER_SETUP.md` (rewritten as a
beginner click-by-click guide; owner will report "Step N done"). Owner can't spend money — all of
it is free except the one-time US$25 Play Console fee (Step 7, flagged). Old note: logo colourway (1 tri-service / 2 blue / 3 navy+gold) · public support
email (`SUPPORT_EMAIL` in ProfileScreen.kt is blank) · Spark-pivot owner tasks in §2d (Cloudflare
account, service account, regenerated Razorpay secret, Play products). OWNER_SETUP.md must be
rewritten for the Spark + Worker setup (Blaze steps no longer apply).

## 2b. Still open (ask when relevant, defaults apply otherwise)
- Dossier turnaround time + feedback delivery (default: assessor uploads a feedback PDF in the
  assessor panel → candidate notified, views it in "My Services").
- Mock interview duration & meeting link (default: 30–40 min, Google Meet link added by the
  assessor in-app → push notification + email to candidate).
- News feed (default: keep, replace NewsAPI with server-side RSS fetch cached in Firestore).
- Discounted "unlock all sets" bundle? (default: not at launch).

## 3. Things only the owner can do (I'll prompt at the right milestone)
- Firebase: upgrade project to **Blaze** (needed for Cloud Functions + Secret Manager); enable
  **App Check (Play Integrity)**; add release/upload-key SHA-1 & SHA-256.
- **Rotate** the NewsAPI key and Razorpay keys (both are in the public GitHub history).
- Razorpay: KYC/live mode, create webhook → URL from deployed function, give me the secret via
  `firebase functions:secrets:set` (never pasted into code).
- Play Console: developer account; create in-app products (`tat_set_3`… etc.); link a service
  account for the Play Developer API (purchase verification); Play App Signing.
- If the Play account is a **personal account created after Nov 2023: closed test with 12+ testers
  for 14 days** is required before production — recruit testers early.
- Review content accuracy (ranks, awards, missiles, SRT situations) and Hindi-free copy.

---

## 4. Target architecture

**Stack:** Kotlin 2.x · latest stable AGP/Gradle · version catalog (`gradle/libs.versions.toml`) ·
Compose BOM + Material 3 · Navigation Compose (type-safe routes) · Hilt · Coroutines/Flow ·
DataStore (replaces SharedPreferences) · Room (local attempts/progress) · Coil (replaces Glide) ·
kotlinx.serialization · Credential Manager (replaces deprecated GoogleSignIn) · Play Billing ·
Razorpay Checkout · Firebase Auth / Firestore / Storage / Functions (callable) / App Check /
Crashlytics / Analytics / Remote Config (prices, feature flags) / FCM · Glance (widget) ·
WorkManager (reminders).

**Directory layout (package-by-feature):**
```
app/src/main/
  java/com/ssbprep/
    SSBPrepApp.kt, MainActivity.kt
    core/
      designsystem/   theme (color, type, shape), components (cards, buttons, timers, empty states)
      navigation/     routes, NavHost, bottom bar
      data/           repositories, firebase sources, Room db, DataStore, content loader
      model/          domain models
      billing/        Play Billing wrapper + entitlement repo
      payments/       Razorpay wrapper (services only)
      util/
    feature/
      onboarding/ auth/ home/ learn/ (procedure, gto, interview guide, knowledge, olq)
      practice/ (tat, wat, srt, sdt, ppdt, oir-later) progress/ countdown/ news/
      services/ (mock interview booking, dossier upload, my services)
      profile/ settings/ admin/
    widget/           Glance countdown widget
  assets/content/     *.json — all knowledge, procedure, GTO, OLQ, WAT/SRT sets, lecturette topics
  res/                strings, fonts, icons, TAT images (renamed tat_s{set}_{n})
functions/            TypeScript, Node 22/24 runtime, v2 APIs, Secret Manager
firestore.rules  storage.rules  firestore.indexes.json  firebase.json
docs/             this plan, privacy policy, terms, data-safety answers, release checklist
.github/workflows/ci.yml
```
Legacy code: tag current commit `v0-legacy`, work on branch `rebuild`, delete old Java/XML once
each feature is ported.

---

## 5. Security design (zero-trust client)

**Principle:** the app can never grant itself anything. Entitlements, payment state and bookings
are written **only by Cloud Functions**.

- **Firestore rules**
  - `users/{uid}`: owner read; owner write only an allowlist of profile fields (name, height,
    weight, education, attempts, entry, ssbDate) with type/size validation.
  - `users/{uid}/entitlements/*`, `payments/*`, `orders/*`: client **read-own only**, no writes.
  - `slots/{date_time}`: public read of `{taken: bool}` only — no names/phones (fixes PII leak).
  - `bookings/*`, `dossiers/*`: owner read; created only by functions; admin (custom claim) read/write.
  - Default deny everything else. Rules unit-tested with the emulator.
- **Storage rules**: `dossiers/{uid}/…` and `piq/{uid}/…` — owner create only, `application/pdf`,
  ≤10 MB, no overwrite after submit; read = admin only. Avatars: owner write, image/*, ≤2 MB.
- **Cloud Functions**
  - `createRazorpayOrder({product})` — price from server config, never from client; stores order.
  - `razorpayWebhook` — HMAC over **`req.rawBody`**, `crypto.timingSafeEqual`, secret from
    Secret Manager, checks order id/amount/currency, idempotent on payment id, grants credit.
  - `verifyPlayPurchase({token, productId})` — validates with Play Developer API, acknowledges,
    writes entitlement; RTDN handler revokes on refund.
  - `bookSlot({date, time, …})` — Firestore **transaction**: requires unused interview credit,
    slot free → creates booking + marks slot taken (fixes double-booking race).
  - `submitDossier` / Storage trigger — after ₹199 credit + upload: copies to
    `Name_Psych_Dossier.pdf`, emails assessor (Trigger Email extension or nodemailer with secret)
    with a short-lived signed URL; marks status.
  - `deleteAccount` — wipes Auth, Firestore docs, Storage files (Play requirement).
  - Scheduled `refreshNews` (RSS → Firestore cache) if news kept.
  - All callables: require auth + **App Check**; input validated (zod).
- **App hardening**: only `MainActivity` exported; email verification enforced before app access;
  no secrets in source/BuildConfig (Razorpay key id comes from the order response); remove test
  payment bypass; `allowBackup=false` (or backup rules excluding tokens); no cleartext traffic;
  R8 rules for Razorpay/Gson-free serialization; no PII in logs/analytics; fix `.gitignore`.
- **Roles** (custom claims set by a one-off script, enforced by rules, not UI):
  - `admin` (owner): everything — manage assessors, prices, all bookings/dossiers.
  - `assessor` (claim carries `assessorId`): sees **only** bookings/dossiers assigned to them,
    adds Meet links, uploads feedback, marks complete.
- **Assessors data model**: `assessors/{id}` = public profile (name, credential line e.g.
  "2x Recommended · AFSB", photo, bio, services offered, slot config, active) — readable by all
  signed-in users. `assessors_private/{id}` = email/phone — **no client access**; only Functions
  read it to route emails. Booking/dossier docs store `assessorId`.
- **Routing**: `bookSlot` and `submitDossier` validate the chosen assessor is active and offers
  that service; slot doc ids are `{assessorId}_{date}_{time}` so each assessor has own slots.

---

## 6. Design system — "Clean modern minimal"
- **Color (light):** background `#F7F8FA`, surface `#FFFFFF`, outline `#E5E7EB`, text `#111827` /
  secondary `#6B7280`, **accent "Command Blue" `#2563EB`**, success `#16A34A`, warning `#D97706`,
  error `#DC2626`. Dark: background `#0B0F17`, surface `#141A24`, accent `#60A5FA`. Follow
  system theme with manual override in Settings. No dynamic color (brand consistency).
- **Type:** Inter (bundled), scale 32/24/20/16/14/12; numbers tabular for timers.
- **Shape/spacing:** 8-pt grid, 16 dp gutters, 16 dp card radius, 1 dp borders instead of heavy
  shadows, Material Symbols Rounded icons.
- **Motion:** short (150–250 ms) fades/slides; animated circular timers in simulators.
- **Accessibility:** 48 dp targets, WCAG AA contrast, content descriptions, font-scale tested to
  200%, edge-to-edge with proper insets.
- Build a component gallery (`@Preview`s) first so every screen stays consistent.
- **New app logo**: minimal vector mark in Command Blue (ideas: a chevron/rank-stripe forming an
  "S", a stylised wings + star, or a monogram "SP" in a shield). Deliver **3 concepts** as
  previews at the M1 checkpoint → owner picks → produce adaptive icon (foreground/background),
  **monochrome themed icon** (Android 13+), 512×512 Play icon, splash-screen icon, widget preview.
  Replace the unused 8.8 MB `wings_logo.png`.

## 7. Information architecture & UX
**Bottom nav (4 tabs):**
1. **Home** — greeting, SSB countdown, "Continue practice", today's suggested task, streak,
   services cards (Mock Interview ₹599, Dossier Analysis ₹199), defence news brief.
2. **Practice** — TAT, WAT, SRT (sets list with free/locked/completed states), SDT builder,
   PPDT (if images licensed), OIR (later). Timed mode vs normal mode.
3. **Learn** — SSB procedure (day-by-day), Screening, GTO tasks, Interview guide + CIQs, Forces
   knowledge (Army/Navy/IAF/Missiles/Awards/General/Medical), OLQs + self-assessment,
   Lecturette topics. Search across all content.
4. **Profile** — account, physicals & education, my purchases, my services (bookings, dossier
   status/feedback), settings (theme, notifications, reminders), help, privacy, terms,
   delete account, admin (owner only).

**Key flows:**
- Onboarding (3 short screens) → sign up/in (email or Google) → verify email → quick
  personalization (entry type, SSB date) → Home.
- Simulators: pre-test brief → timed run with circular timer, beep, keep-screen-on → **pause &
  exit with confirmation** (fixes current trap) → optional in-app typing → review screen
  (images/words/situations alongside your responses) → saved to history.
- Locked set → bottom sheet with price → Play Billing → instant unlock (server-verified).
- Mock interview (₹599): **choose assessor** (profile card with credentials) → details → pay
  (Razorpay) → pick slot (9:00 PM / 10:15 PM, transactional) → upload PIQ → status timeline
  (Pending → Confirmed + Meet link → Completed) with push notifications; chosen assessor gets email.
- Dossier (₹199): **choose assessor** → pay → upload PDF → emailed to that assessor as
  `Name_Psych_Dossier.pdf` → status → feedback delivered in-app.
- Locked practice set: one sheet "Unlock Set N — TAT + WAT + SRT · ₹50" via Play Billing.
- Every screen gets loading, empty, error and offline states.

## 8. Content plan
- Move all hard-coded text (≈45 KB in ServiceDetailActivity + procedure/GTO/psych/OLQ/lecturette)
  into `assets/content/*.json`; proofread (e.g. "cyber spaying", "Swatch bharat", "FATA").
- Fill the empty **Missiles** and **Awards** sections.
- Write **SRT sets** (60 situations each; at least 6 sets) — owner reviews.
- WAT: 10 sets exist (dedupe repeated words within sets). TAT: 6 sets × 11 images + blank.
- Keep content updatable later via Firestore/Remote Config without app releases (phase 2).

---

## 9. Milestones (execute in order; commit after each)

**M0 — Environment & safety net**
- Install Git (`winget install Git.Git`), Node 24 LTS (match functions), confirm JBR 21 as
  JAVA_HOME, create an emulator (API 35/36). Tag `v0-legacy`, branch `rebuild`.
- Fix `.gitignore` (add `*.local.json`, `keystore.properties`, `*.jks`); remove committed
  `.idea/` noise and unused `wings_logo.png` from repo.

**M1 — Foundation**
- New Gradle setup: version catalog, Kotlin 2.x, Compose, Hilt, latest compile/target SDK
  (Play's current requirement), R8 rules, release signing via `keystore.properties` (gitignored).
- Single `MainActivity`, NavHost, bottom bar, design system + component gallery.
- ⏸ Checkpoint: show screenshots of theme + components.

**M2 — Backend & security**
- Functions in TypeScript; Firestore/Storage rules + indexes; emulator suite; rules tests.
- Auth (email + Credential Manager Google), verification gate, account deletion.
- App Check wiring. ⏸ Owner: Blaze plan, App Check, secrets, key rotation.

**M3 — Learn tab + content migration** (JSON content, search, Missiles/Awards, OLQ assessment).

**M4 — Practice tab** — TAT/WAT/SRT simulators (timed + normal), pause/exit, typing, review,
history in Room, streaks/progress, SDT builder.

**M5 — Monetization & services**
- Play Billing set unlocks + server verification. ⏸ Owner: Play Console products.
- Razorpay orders + webhook for ₹599 interview and ₹199 dossier. ⏸ Owner: Razorpay webhook.
- Assessors (public + private docs, seed script for Mayank Sharma), assessor picker UI.
- Booking (per-assessor transactional slots 9:00/10:15 PM, PIQ upload), dossier upload + email
  to chosen assessor, My Services, assessor panel + admin panel, FCM notifications.

**M6 — Home, countdown widget (Glance), reminders, news (RSS function), polish**

**M7 — Quality & release**
- Unit tests (ViewModels, timers, entitlement logic), Compose UI tests for core flows, rules +
  functions tests, GitHub Actions CI (build, lint, test).
- Crashlytics, Analytics events (no PII), performance pass, accessibility pass.
- Privacy policy + terms + account-deletion web page on Firebase Hosting; Data safety answers;
  store listing (icon, feature graphic, screenshots, description); signed AAB; internal →
  closed testing. ⏸ Final review with owner before production.

---

## 10. Legacy bugs this plan fixes (from the 2026-11-18 review)
Client-writable `isPaid` + test bypass button · all activities exported · broken webhook
(placeholder secret, re-serialized body, no amount check) · keys in public repo · client-side
price · corrupted `.gitignore` · reminder reads `time` instead of `timeSlot` + missing index ·
slot double-booking + PII exposure · email verification bypass · password trimming · local URI
as profile photo · widget never refreshed · TAT/WAT back-trap · blank Missiles/Awards · dead
"Subscription"/"Delete Account" menu items · non-functional Hindi · release build failing (R8/Razorpay
rules, heap) · outdated SDKs/deps · dead code · no tests.
