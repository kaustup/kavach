// Tests auth-family.sql on a real Postgres that runs inside Node. It never touches Supabase.
//   npm install --no-save @electric-sql/pglite && node auth-test.mjs
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { PGlite } from '@electric-sql/pglite'

const sql = readFileSync(new URL('./auth-family.sql', import.meta.url), 'utf8')
const db = new PGlite()
await db.exec(`create role anon nologin; create role authenticated nologin; create schema auth;
  create table auth.users (id uuid primary key, email text, raw_user_meta_data jsonb);
  create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
  grant usage on schema auth, public to anon, authenticated; grant execute on function auth.uid() to anon, authenticated;`)
const [a, b, early] = ['1', '2', '3'].map((n) => `${n.repeat(8)}-0000-4000-8000-000000000000`)
await db.query('insert into auth.users (id) values ($1)', [early])
await db.exec(sql)
await db.exec(sql)
const as = (user, query, args) => db.transaction(async (tx) => {
  await tx.query("select set_config('request.jwt.claim.sub', $1, true)", [user ?? ''])
  await tx.exec(`set local role ${user ? 'authenticated' : 'anon'}`)
  return (await tx.query(query, args)).rows
})
const refused = (user, query, args) => assert.rejects(as(user, query, args))

await db.query('insert into auth.users (id, raw_user_meta_data) values ($1, $2), ($3, null)', [a, { name: 'x'.repeat(100) }, b])
assert.equal((await db.query('select * from public.profiles')).rows.length, 3, 'everybody has a profile, also who was there before')
assert.equal((await as(a, 'select * from public.profiles')).length, 1)

const add = 'insert into public.family_members (slot, name, number_hint) values ($1, $2, $3)'
await as(a, add, [1, 'Sita', '********67'])
await refused(a, add, [2, 'Full number', '9841234567'])
await refused(a, add, [6, 'Sixth', '********67'])
await refused(a, add, [1, 'Same place', '********68'])
assert.equal((await as(a, 'select * from public.family_members')).length, 1)
assert.equal((await as(b, 'select * from public.family_members')).length, 0)
await refused(b, 'insert into public.family_members (user_id, slot, name, number_hint) values ($1, 2, $2, $3)', [a, 'Planted', '********67'])
await as(b, "update public.family_members set name = 'Changed'")
await as(b, 'delete from public.family_members')
assert.equal((await as(a, 'select name from public.family_members'))[0].name, 'Sita')

await as(a, "insert into public.devices (id) values (gen_random_uuid())")
await refused(a, "insert into public.user_reports (hash, kind) values ('https://evil.top', 'link')")
await as(a, "insert into public.user_reports (hash, kind) values (repeat('a', 64), 'link')")
for (const table of ['profiles', 'family_members', 'devices', 'user_reports']) await refused(null, `select * from public.${table}`)
await refused(a, 'select kavach_private.new_profile()')
await db.query('delete from auth.users where id = $1', [a])
assert.equal((await db.query('select * from public.family_members')).rows.length, 0, 'an account that is deleted takes its rows along')
console.log('auth-family.sql: all checks passed')
