// Tests shared-reports.sql on a real Postgres that runs inside Node. It never touches Supabase.
//   npm install --no-save @electric-sql/pglite && node test.mjs
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { PGlite } from '@electric-sql/pglite'

const sql = readFileSync(new URL('./shared-reports.sql', import.meta.url), 'utf8')
const db = new PGlite()
const code = (kind, value) => createHash('sha256').update(`kavach:${kind}:${value}`).digest('hex')
const admin = async (query, args) => (await db.query(query, args)).rows

// Runs a query the way the internet would: as the role `anon`, with the caller's address in a
// header.
const as = (headers, query, args) => db.transaction(async (tx) => {
  await tx.query("select set_config('request.headers', $1, true)", [headers === null ? '' : JSON.stringify(headers)])
  await tx.exec('set local role anon')
  return (await tx.query(query, args)).rows
})
const from = (ip) => ({ 'cf-connecting-ip': ip, 'x-forwarded-for': '6.6.6.6' })
const report = async (ip, hash, kind = 'link') => (await as(from(ip), 'select public.kavach_report($1, $2) as r', [hash, kind]))[0].r
const scams = async () => (await as(from('9.9.9.9'), 'select public.kavach_scams() as r'))[0].r

const tests = {
  'it can be run twice': async () => {
    await db.exec('create role anon nologin; create role authenticated nologin;')
    await db.exec(sql)
    const [{ salt }] = await admin('select salt from kavach_private.settings')
    await db.exec(sql)
    assert.equal((await admin('select salt from kavach_private.settings'))[0].salt, salt)
    assert.deepEqual(await scams(), {})
  },
  'nobody is warned until three connections agree': async () => {
    const bad = code('link', 'esewa-kyc.top')
    assert.equal(await report('1.1.1.1', bad), 'ok')
    assert.equal(await report('1.1.1.1', bad), 'ok')
    assert.equal(await report('1.1.1.2', bad), 'ok')
    assert.deepEqual(await scams(), {})
    assert.equal(await report('1.1.1.3', bad), 'ok')
    assert.deepEqual(await scams(), { [bad]: 3 })
  },
  'one person with many IPv6 addresses counts once': async () => {
    const hash = code('link', 'six.example')
    for (let i = 1; i <= 5; i++) await report(`2400:1a00:b1:${i}::${i}`, hash)
    assert.equal((await admin('select count(*)::int as n from kavach_private.reports where hash = $1', [hash]))[0].n, 1)
  },
  'a forged x-forwarded-for does not make a new person': async () => {
    const hash = code('link', 'forged.example')
    for (let i = 1; i <= 5; i++) {
      await as({ 'cf-connecting-ip': '3.3.3.3', 'x-forwarded-for': `7.7.7.${i}` }, 'select public.kavach_report($1, $2)', [hash, 'link'])
    }
    assert.equal((await admin('select count(*)::int as n from kavach_private.reports where hash = $1', [hash]))[0].n, 1)
  },
  'one connection can send 20 a day': async () => {
    for (let i = 0; i < 20; i++) assert.equal(await report('4.4.4.4', code('link', `s${i}.example`)), 'ok')
    assert.equal(await report('4.4.4.4', code('link', 'one-more.example')), 'limit')
    assert.equal(await report('4.4.4.4', code('link', 's1.example')), 'ok')
    await admin("update kavach_private.reports set created_at = now() - interval '2 days' where created_at > now() - interval '1 day' and hash <> $1", [code('link', 'esewa-kyc.top')])
    assert.equal(await report('4.4.4.4', code('link', 'one-more.example')), 'ok')
  },
  'rubbish is refused': async () => {
    for (const [hash, kind] of [['hello', 'link'], [code('link', 'x').toUpperCase(), 'link'], [code('link', 'x'), 'email'], [null, 'link'], [code('link', 'x'), null]]) {
      await assert.rejects(report('5.5.5.5', hash, kind), /not a report/)
    }
    for (const headers of [null, {}, { 'cf-connecting-ip': 'nonsense' }]) {
      await assert.rejects(as(headers, 'select public.kavach_report($1, $2)', [code('link', 'x'), 'link']), /unknown sender/)
    }
  },
  'files and the four words are taken, other words are not': async () => {
    const hash = code('file', 'a'.repeat(64))
    const send = (word) => as(from('5.5.5.6'), 'select public.kavach_report($1, $2, $3) as r', [hash, 'file', word])
    await assert.rejects(send('my bank said'), /not a report/)
    assert.equal((await send('OTP'))[0].r, 'ok')
    assert.deepEqual(await admin('select kind, category from kavach_private.reports where hash = $1', [hash]), [{ kind: 'file', category: 'OTP' }])
  },
  'a database of version 2.8 is brought up to date and keeps its reports': async () => {
    const old = new PGlite()
    await old.exec(`create role anon nologin; create role authenticated nologin; create schema kavach_private;
      create table kavach_private.reports (hash text not null check (hash ~ '^[0-9a-f]{64}$'), kind text not null check (kind in ('link', 'number')), reporter text not null, created_at timestamptz not null default now(), primary key (hash, reporter));
      insert into kavach_private.reports (hash, kind, reporter) values ('${code('link', 'old.example')}', 'link', 'x');
      create function public.kavach_report(p_hash text, p_kind text) returns text language sql as 'select ''old''';`)
    await old.exec(sql)
    await old.query("insert into kavach_private.reports (hash, kind, reporter) values ($1, 'file', 'y')", [code('file', 'b')])
    assert.equal((await old.query('select count(*)::int as n from kavach_private.reports')).rows[0].n, 2)
    assert.equal((await old.query("select count(*)::int as n from pg_proc where proname = 'kavach_report'")).rows[0].n, 1)
  },
  'the internet cannot reach the tables or helpers': async () => {
    for (const query of [
      'select * from kavach_private.reports', 'select * from kavach_private.settings', 'delete from kavach_private.reports',
      "insert into kavach_private.cleared values ('x')", 'select kavach_private.reporter()', "select kavach_private.clear('link', 'x')",
      'update kavach_private.settings set needed = 1',
    ]) await assert.rejects(as(from('8.8.8.8'), query), /permission denied/, query)
  },
  'no internet address is stored': async () => {
    const rows = JSON.stringify(await admin('select * from kavach_private.reports'))
    assert.doesNotMatch(rows, /1\.1\.1\.|4\.4\.4\.4|2400:/)
  },
  'the team can clear something for good': async () => {
    await admin("select kavach_private.clear('link', 'esewa-kyc.top')")
    assert.deepEqual(await scams(), {})
    for (const ip of ['1.1.1.1', '1.1.1.2', '1.1.1.3']) await report(ip, code('link', 'esewa-kyc.top'))
    assert.deepEqual(await scams(), {})
  },
  'old reports are forgotten': async () => {
    const hash = code('number', '+9779841234567')
    // The same value is checked in SharedTest.kt, so the app and the database always agree on it.
    assert.equal(hash, '84c1495fb6dfece1dd607e4955dd3c702e1c49bde57e69284897c9f87a28d21e')
    for (const ip of ['1.1.2.1', '1.1.2.2', '1.1.2.3']) await report(ip, hash, 'number')
    assert.deepEqual(await scams(), { [hash]: 3 })
    await admin("update kavach_private.reports set created_at = now() - interval '91 days' where hash = $1", [hash])
    assert.deepEqual(await scams(), {})
    await report('1.1.2.9', code('link', 'new.example'))
    assert.equal((await admin('select count(*)::int as n from kavach_private.reports where hash = $1', [hash]))[0].n, 0)
  },
  'one line lowers the limit for a demo': async () => {
    await admin('update kavach_private.settings set needed = 1')
    assert.ok(Object.keys(await scams()).length > 5)
  },
}

let failed = 0
for (const [name, run] of Object.entries(tests)) {
  try {
    await run()
    console.log('ok   ', name)
  } catch (error) {
    failed++
    console.log('FAIL ', name, '\n', error.message)
  }
}
console.log(failed ? `${failed} failed` : `all ${Object.keys(tests).length} passed`)
process.exit(failed ? 1 : 0)
