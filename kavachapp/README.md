# Kavach (कवच)

An Android app that helps families in Nepal stop scams before the money leaves. नेपाली and English, no account.

> Shanka lagyo? Check gara.

## Why Kavach

Most scam apps look at one thing: the caller, or the message. The money goes in the minute when both come together: a stranger is talking, a code arrives, and there is no time to think. Kavach is built for that minute.

- It covers the screen and speaks when a code arrives during a stranger's call.
- It is made so that a parent can use it: three big buttons, an answer read aloud, and family one tap away.
- It knows Nepal: eSewa, Khalti, Fonepay QR codes, KYC threats, Nepali text and the Cyber Bureau's complaint form.
- Messages are checked on the phone, without internet, and never sent to a server.

## Try it

Copy the app file (https://kavach.zectra.app/download/Kavach-2.5.apk) to an Android phone (Android 8 or newer) and open it. Allow installing from that source when asked.

To turn on message warnings on Android 13 or newer, the phone may say "Restricted setting" because the app is not from the Play Store. Open App info, tap the three dots, choose "Allow restricted settings", then try again.

## What it does

- **Check** a message, link, phone number, screenshot or QR code, and see why it looks like a scam.
- **Message warnings**: reads new message notifications on the phone and warns about scams.
- **Call blocking**: stops numbers you block, and hidden ones if you want. Foreign calls can be silenced (Android 10 or newer).
- **Scam call stop**: covers the screen when a secret code arrives while a stranger is on the phone. A stranger's call counts 25, a code 35, an open wallet 30; it warns at 55 and stops at 60. A code and a wallet without a call never count, because that is a normal login. Needs message warnings and call blocking. On a locked phone it shows a notification as well, because Android draws the lock screen on top.
- **Ask family first**: shares the result with someone you trust and waits for "stop" or "go".
- **Payment QR**: shows who gets the money and how much, and whether the code was changed.
- **Floating guard**: a small paper tab at the edge of the screen in any app. It tucks itself in after 3 seconds. Green with a tick, amber with a !, red with a cross when a scam arrives. A tap slides it out, the next tap shows three big buttons: "Is this a scam?", "Call family" and "I was scammed". The first checks your newest message, or what you copied if that is newer, and can read the answer aloud. Hold it to hide it for an hour, drag it down to remove it. It remembers where you put it, stays out of the lower part of the screen, and on Android 12 or newer steps aside during calls.
- **Calm, Balanced, Strict**: how much Kavach blocks and warns about, set on the Protect page.
- Also a quick settings button, "Share to Kavach", and the text selection menu.
- **Shared warnings** (optional): warns about links and numbers other people reported. Needs a Supabase project, see `supabase/README.md`.
- **Phone check-up**: screen lock, updates, apps that can read your SMS or control your phone.
- **Password leaks**: checks a password against Have I Been Pwned without sending the password.
- **Help**: what to do in the first 10 minutes, who to call, and a complaint written for the Cyber Bureau. You send it yourself.
- **Scam or real?**: a quiz to play with your family.

## How the checker works

The rules run in Kotlin on the phone. The Rust core in `kavach-main` is a separate module and is not in this app.

Two sets of plain written rules, and the more worried one wins: the team's engine from `kavach-main`, moved onto the phone in `data/Engine.kt`, and `data/Scanner.kt`, which adds Nepali text and more brands. The risk goes from 0 to 100: 35 is suspicious, 70 is a scam. The rules use no AI and no internet, so a check works offline and can explain every result. It can be wrong in both directions, which is why a clean result says "No warning signs found" and never "safe".

## Privacy

Messages, pictures, numbers and complaints stay on the phone. These things use the internet:

- The password check sends the first 5 characters of a scrambled (SHA-1) code.
- Google's ML Kit reads pictures and QR codes on the phone, but may send Google usage statistics. The live QR scanner is part of Google Play services.
- Reporting a scam sends a scrambled (SHA-256) code of its address or number, and only after the person says yes.
- A report made without internet waits on the phone and is sent later.
- "Shared warnings", off by default, downloads the whole list of confirmed scams, so the server never learns what is being checked.

If the person allows it, "Notice wallet apps too" sees which app is open, only during a stranger's call and five minutes after. Nothing about it is stored or sent. Kavach never hears a call.

The newest message is remembered in memory for up to an hour, so that "Is this a scam?" works without copying. It is not saved unless you check it.

## Build

Needs JDK 21 and the Android SDK, or just open the folder in Android Studio.

```
./gradlew assembleDemo        # app/build/outputs/apk/demo/app-demo.apk
./gradlew testDebugUnitTest   # tests, and a picture of every screen in app/build/screens
```

If `debug.keystore` is missing (it is not in git), make one in this folder:

```
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -validity 10000
```

## Where things are

| Folder | What is in it |
| --- | --- |
| `data/` | The scam rules, the team's engine, official addresses, helplines, quiz, database and settings |
| `guard/` | Message warnings, call blocking, floating guard and its panel, phone check-up, password check, picture reading |
| `ui/` | Colours, the guard mascot, the ribbon, and every screen |

All under `app/src/main/java/com/example/`. The database for shared reports is in `supabase/`. Before adding an address to `data/Nepal.kt`, open the site yourself: Kavach treats everything on that list as real.

Kavach is not part of Nepal Police or any bank.

Started in AI Studio: https://ai.studio/apps/da16498b-53d4-4c9f-ba6e-f745a4aa7a3d

## Changing the engine

`EngineTest` compares `data/Engine.kt` with recorded answers of the original. After changing the original, record them again from `app/src/test/resources`:

```
node engine-answers.cjs <path to kavach-main/backend/src/engine.js>
```

The app differs from the original in two places on purpose: "never share your OTP" is not treated as a request for it, and `mail.yahoo.com` is not treated as a copy of Nabil.
