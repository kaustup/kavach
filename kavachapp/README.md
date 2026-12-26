# Kavach (कवच)

An Android app that spots scams made for Nepal before you tap. English and Nepali, no account.

> Shanka lagyo? Check gara.

## Try it

Copy `Kavach.apk` to an Android phone (Android 8 or newer) and open it. Allow installing from that source when asked.

To turn on message warnings on Android 13 or newer, the phone may say "Restricted setting" because the app is not from the Play Store. Open App info, tap the three dots, choose "Allow restricted settings", then try again.

## What it does

- **Check** a message, link, phone number, screenshot or QR code, and see why it looks like a scam.
- **Message warnings**: reads new message notifications on the phone and warns about scams.
- **Call blocking**: stops numbers you block, and hidden or foreign ones if you want (Android 10 or newer).
- **Scam call stop**: covers the screen when a secret code arrives while a stranger is on the phone. A stranger's call counts 25, a code 35, an open wallet 30; it warns at 55 and stops at 60. A code and a wallet without a call never count, because that is a normal login. Needs message warnings and call blocking.
- **Ask family first**: shares the result with someone you trust and waits for "stop" or "go".
- **Payment QR**: shows who gets the money and how much, and whether the code was changed.
- **Floating guard**: tap it in any app and a panel slides out with two dials, a check of what you copied, three modes and the switches. Drag it down to remove it.
- Also a quick settings button, "Share to Kavach", and the text selection menu.
- **Shared warnings** (optional): warns about links and numbers other people reported. Needs a Supabase project, see `supabase/README.md`.
- **Phone check-up**: screen lock, updates, apps that can read your SMS or control your phone.
- **Password leaks**: checks a password against Have I Been Pwned without sending the password.
- **Help**: what to do first, who to call, and a complaint written for the Cyber Bureau. You send it yourself.
- **Scam or real?**: a quiz to play with your family.

## How the checker works

Two sets of plain written rules, and the more worried one wins: the team's engine from `kavach-main`, moved onto the phone in `data/Engine.kt`, and `data/Scanner.kt`, which adds Nepali text and more brands. The risk goes from 0 to 100: 35 is suspicious, 70 is a scam. No AI and no internet, so it works offline and can explain every result. It can be wrong in both directions, which is why a clean result says "No warning signs found" and never "safe".

## Privacy

Messages, pictures, numbers and complaints stay on the phone. These things use the internet:

- The password check sends the first 5 characters of a scrambled (SHA-1) code.
- Google's ML Kit reads pictures and QR codes on the phone, but may send Google usage statistics. The live QR scanner is part of Google Play services.
- Reporting a scam sends a scrambled (SHA-256) code of its address or number, and only after the person says yes.
- A report made without internet waits on the phone and is sent later.
- "Shared warnings", off by default, downloads the whole list of confirmed scams, so the server never learns what is being checked.

If the person allows it, "Notice wallet apps too" sees which app is open, only during a stranger's call and five minutes after. Nothing about it is stored or sent. Kavach never hears a call.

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
