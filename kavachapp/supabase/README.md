# Shared scam reports

One person reports a scam, and everyone who switched on "Shared warnings" is warned about it. It needs a free Supabase project. Without one the app works as before and does not mention sharing.

## Set it up (about 5 minutes)

1. Make a project at https://supabase.com/dashboard, or open one you have.
2. Open **SQL Editor**, start a new query, paste all of `shared-reports.sql` and press **Run**.
3. Press **Connect** at the top of the project. Copy the **project URL** and the **publishable key** (it starts with `sb_publishable_`).
4. Make a file called `.env` in the `kavachapp` folder, next to `gradlew`:

   ```
   SUPABASE_URL=https://yourproject.supabase.co
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
   ```

5. Build the app again: `./gradlew assembleDemo`

The publishable key is meant to be public. Never use a secret key (`sb_secret_...`) or an access token (`sbp_...`) here: anyone can read what is inside an APK. The build stops if you try.

## For the demo

Normally nobody is warned until 3 different internet connections report the same thing, and phones on one Wi-Fi count as one. To show it with two phones on the same Wi-Fi, run this in the SQL Editor:

```sql
update kavach_private.settings set needed = 1;
```

Then report a link on the first phone, switch "Shared warnings" off and on again on the second one to fetch the list right away, and check the same link there. Afterwards, set it back to 3.

Open the app the day before: Supabase pauses free projects that nobody has used for a while.

## Looking after it

```sql
-- What is being reported
select kind, hash, count(*) from kavach_private.reports group by 1, 2 order by 3 desc;

-- Something was reported wrongly: take it off the list for good
select kavach_private.clear('link', 'example.com');
select kavach_private.clear('number', '+9779841234567');
```

Give people a way to reach you if their number or site was reported wrongly.

## What stops abuse

- The app can only send a report and read the confirmed list. It cannot reach the tables.
- One connection counts once per scam and can send 20 reports a day.
- Banks, wallets, government sites, big sites and helplines cannot be reported, and the app ignores the list for them.
- Reports alone only ever say "be careful". They never block a call. Calling something a scam also takes the app's own rules.
- Reports are dropped after 90 days.

## What it cannot do

- Somebody with many internet connections can still get a small site or a phone number flagged. A larger launch needs people who review reports.
- Phone numbers are scrambled, but there are few enough of them that a technical person can try them all and work out which numbers are on the confirmed list.
- Supabase runs the server, so its own logs can show the internet addresses that connect.

## Tests

```
npm install --no-save @electric-sql/pglite
node test.mjs
```

This runs `shared-reports.sql` on a real Postgres inside Node. It does not need a Supabase account.
