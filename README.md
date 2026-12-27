<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="kavachapp/app/src/main/res/drawable-nodpi/logo_light.png">
    <img src="kavachapp/app/src/main/res/drawable-nodpi/logo.png" alt="Kavach paper shield logo" width="148">
  </picture>
</p>

<h1 align="center">Kavach <span style="color:#8b98a8">(कवच)</span></h1>

<p align="center">
  <strong>Check it before you tap.</strong><br>
  Scam protection made for Nepal — a pocket guardian for links, messages, calls and payment QRs, in Nepali and English.
</p>

<p align="center">
  <a href="https://kavach.zectra.app"><img src="https://img.shields.io/website?url=https%3A%2F%2Fkavach.zectra.app&label=live%20site&logo=vercel&color=1B6AC9" alt="Live site status"></a>
  <a href="https://kavach.zectra.app"><img src="https://img.shields.io/badge/Web-kavach.zectra.app-1B6AC9" alt="Website"></a>
  <a href="https://kavach.zectra.app/download/Kavach-2.5.apk"><img src="https://img.shields.io/badge/Android%20APK-Download-D9482B?logo=android&logoColor=white" alt="Download Android APK"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Node-24%2B-339933?logo=node.js&logoColor=white" alt="Node 24 or newer">
  <img src="https://img.shields.io/badge/Kotlin-2.x-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.x">
  <img src="https://img.shields.io/badge/tests-44%20passing-brightgreen" alt="44 tests passing">
</p>

<p align="center">
  <a href="https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=19&pause=900&color=1B6AC9&center=true&vCenter=true&width=760&lines=Shanka+lagyo%3F+Check+gara.;Paste+a+link.+See+why+it+looks+like+a+scam.;A+stranger+is+talking%2C+a+code+arrives+%E2%80%94+Kavach+covers+the+screen.;Think+before+you+pay.">
    <img src="https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=19&pause=900&color=1B6AC9&center=true&vCenter=true&width=760&lines=Shanka+lagyo%3F+Check+gara.;Paste+a+link.+See+why+it+looks+like+a+scam.;A+stranger+is+talking%2C+a+code+arrives+%E2%80%94+Kavach+covers+the+screen.;Think+before+you+pay." alt="Typing animation: Shanka lagyo? Check gara.">
  </a>
</p>

<p align="center">
  <img src=".github/assets/wave.svg" alt="Animated Kavach wave divider" width="100%">
</p>

<p align="center">
  <a href="#-try-it">Try it</a> ·
  <a href="#-what-it-does">What it does</a> ·
  <a href="#-how-the-checker-works">How the checker works</a> ·
  <a href="#-privacy">Privacy</a> ·
  <a href="#-run-it-locally">Run it locally</a> ·
  <a href="#-project-map">Project map</a>
</p>

---

## 🌐 Try it

| | |
| --- | --- |
| **Website** | [kavach.zectra.app](https://kavach.zectra.app) |
| **Android app** | [Download Kavach-2.5.apk](https://kavach.zectra.app/download/Kavach-2.5.apk) — copy to an Android phone (Android 8 or newer) and open it |
| **Local (dev)** | `npm run dev` in `kavach-web/` → http://localhost:5180 |

> On Android 13+, the phone may say *"Restricted setting"* for message warnings because the app isn't from the Play Store. Open **App info → ⋮ → Allow restricted settings**, then try again.

## 🛡️ What it does

Most scam apps look at one thing — the caller, *or* the message. The money leaves in the minute when both come together: a stranger is talking, a code arrives, and there's no time to think. Kavach is built for that minute.

- **Check anything** — paste a message, link, phone number, screenshot or QR code and see *why* it looks like a scam, in English or Nepali.
- **Message warnings** — new SMS/chat notifications are scanned on the phone and flagged before you tap.
- **Call blocking** — numbers you block (and hidden ones, if you want) never ring. Foreign calls can be silenced.
- **Scam call stop** — a code arriving during a stranger's call covers the screen and warns you. Stranger call 25 + code 35 + open wallet 30 → warns at 55, stops at 60. A code and a wallet without a call never count — that's a normal login.
- **Floating guard** — a small paper tab at the screen edge in *any* app. Green tick for clear, amber `!` for doubtful, red cross for scam. Tap it for "Is this a scam?", "Call family", "I was scammed".
- **Ask family first** — share the verdict with someone you trust and wait for *stop* or *go*.
- **Payment QR** — shows who actually gets the money, how much, and whether the code was changed.
- **Phone check-up & password leaks** — screen lock, updates, risky apps; passwords checked against Have I Been Pwned without sending the password.
- **Help** — what to do in the first 10 minutes, who to call, and a complaint pre-written for the Cyber Bureau.
- **Shared warnings** (optional) — crowd-reported scam links/numbers via Supabase, off by default.

## 🔍 How the checker works

Written rules, no AI, no network — so every verdict can be explained, and a check works offline.

Two rule sets run side by side and the more worried one wins:

| Layer | Where | What it knows |
| --- | --- | --- |
| Team's engine | `kavachapp/.../data/Engine.kt` · `kavach-web/shared/scan.js` | the original scoring engine |
| Kavach rules | `kavachapp/.../data/Scanner.kt` | Nepali text, local brands (eSewa, Khalti, Fonepay…), more patterns |

Risk runs 0–100: **35 = suspicious, 70 = scam**. A clean result says *"No warning signs found"* — never *"safe"*. The rules can be wrong both ways, and the copy always says so.

## 🔒 Privacy

Messages, pictures, numbers and complaints stay on the phone. The checker runs on-device; nothing you paste is uploaded. Only these things ever use the internet:

- the password check sends the first 5 characters of a scrambled (SHA-1) code,
- reporting a scam sends a scrambled (SHA-256) code of its address/number — only after you say yes,
- **Shared warnings** (off by default) downloads the confirmed list, so the server never learns what you checked.

Kavach has no account on Android, never hears a call, and is not part of Nepal Police or any bank.

## 🚀 Run it locally

<details>
<summary><strong>Website</strong> — Node 24+</summary>

```bash
cd kavach-web
npm install
npm run dev        # http://localhost:5180
npm test           # 44 tests
npm run build      # production build
npm start          # serve the build
```

Share it from your own computer: `npm run build && npm run share`, then in a second terminal `cloudflared tunnel --url http://127.0.0.1:5180`.

</details>

<details>
<summary><strong>Android app</strong> — JDK 21 + Android SDK (or Android Studio)</summary>

```bash
cd kavachapp
./gradlew assembleDemo        # app/build/outputs/apk/demo/app-demo.apk
./gradlew testDebugUnitTest   # unit tests + screen pictures in app/build/screens
```

If `debug.keystore` is missing (it's not in git):

```bash
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -validity 10000
```

</details>

<details>
<summary><strong>Shared warnings (Supabase, optional)</strong></summary>

The website and the Android app share one Supabase project for crowd reports. Run `supabase/shared-reports.sql` (in `kavachapp/`) in the SQL Editor once, put the project URL + **publishable** key in `kavachapp/supabase.properties` (gitignored — never commit a secret key), rebuild. Until then everything works without sharing. The site keeps a cached copy of the confirmed list, so it keeps working when Supabase doesn't.

</details>

## 🗺️ Project map

| Folder | What it is |
| --- | --- |
| [`kavach-web/`](kavach-web/) | Website + Node server. `shared/` rules, `server/` accounts & JSON store, `src/home/` homepage, `src/dashboard/` accountholder pages |
| [`kavachapp/`](kavachapp/) | Android app (Kotlin + Jetpack Compose). `data/` rules & engine, `guard/` message/call guards, `ui/` screens |
| [`kavachapp/supabase/`](kavachapp/supabase/) | Shared-reports schema (`shared-reports.sql`) and tests |
| `.github/assets/` | README art (animated wave SVG) |

Deeper docs: [`kavachapp/README.md`](kavachapp/README.md) · [`kavach-web/README.md`](kavach-web/README.md)

## 🧰 Tech stack

| | |
| --- | --- |
| Android | Kotlin · Jetpack Compose · Room · ML Kit (OCR/QR) · min SDK 26 |
| Web | React · Vite · Node (`node:http`, no framework) |
| Backend | Supabase (Postgres + publishable key) for shared reports · JSON file store for web accounts |
| Tests | Web 44 (`node --test`) · Android unit tests incl. screen captures · engine parity vs. recorded originals |

## ⚠️ Honest limits

- Written rules, not AI — a new trick can slip through. It never says a message is *safe*.
- Phone reports come from users and aren't verified. Moderation is needed before a big public launch.
- The website can't block calls or read SMS — the block list is there to copy into your phone settings.
- It's not connected to Nepal Police, eSewa or any bank, and never sends your complaint for you.

---

<p align="center">
  <img src="kavachapp/app/src/main/res/drawable-nodpi/paper_grain.webp" alt="Kavach paper texture" width="100%">
</p>

<p align="center">
  <strong>Shanka lagyo? Check gara.</strong> — before you tap, before you pay.<br>
  <a href="https://kavach.zectra.app">kavach.zectra.app</a>
</p>
