# Kavach

Scam protection made for Nepal: check links and messages, look up phone numbers, write a complaint for the
Cyber Bureau, and keep your accounts safe.

## Run it

Needs Node 24 or newer.

```
npm install
npm run dev
```

Open http://localhost:5180. For the finished version, use `npm run build` and then `npm start`.
Run the tests with `npm test`.

To share it from your own computer, run `npm run build` and `npm run share`, then in a second terminal
`cloudflared tunnel --url http://127.0.0.1:5180`. It prints a public link that works while both keep running.

## Where things are

- `shared/` The rules. `scan.js` rates messages, `phone.js` rates numbers, `nepal.js` holds official web
  addresses and helplines, `content.js` holds the safety list and the complaint text.
- `server/` Accounts and saved data. Everything is kept in `data/kavach.json`.
- `shared/reports.js` The Supabase project, and what exactly is sent when somebody reports a scam. The Android app
  must make the same codes, see `data/Shared.kt` there.
- `src/home/` The homepage. `src/dashboard/` The pages behind the login.

## Shared scam reports

The website and the Android app use one Supabase project. It has to be set up once: run `supabase/shared-reports.sql`
from the app's folder in the Supabase SQL Editor. Until then the site works and does not mention sharing. After that
the report buttons appear by themselves within a minute.

Reports go straight from the visitor's browser to Supabase, because each connection counts once. The site keeps a copy
of the confirmed list, so it keeps working when Supabase does not. Only the publishable key is used. Never add a secret one.

## Before you put it online

- Serve it over HTTPS and set `SECURE_COOKIES=1`. Set `HOST=0.0.0.0` if your host needs it, and `PORT` to choose a port.
- `data/` must be on a disk that survives a restart. The file store is fine for a demo, not for thousands of users.
- Phone reports come from users and nobody verifies them. Add moderation before a public launch.

## What it does not do

- The scam check uses written rules, not AI, so it can miss a new trick. It never says a message is safe.
- A website cannot block calls or read SMS. The block list is there to copy into your phone's settings.
- It does not send complaints to the police. It writes the text, and you send it.
- It is not connected to Nepal Police, eSewa or any bank.
- NMB Bank and IME Pay are not on the official list yet, because their addresses could not be confirmed.
