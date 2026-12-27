-- Kavach shared scam reports.
-- Run this once: Supabase dashboard > SQL Editor > New query > paste everything > Run. Running it again changes nothing.
--
-- The app can do two things and nothing else: send one report, and read the list of confirmed scams.
-- Both go through the functions at the bottom. The tables sit in a schema the internet cannot reach.

create schema if not exists kavach_private;
revoke all on schema kavach_private from public, anon, authenticated;

create table if not exists kavach_private.settings (
  only_row boolean primary key default true check (only_row),
  -- How many different connections must report the same thing before anyone is warned.
  needed int not null default 3 check (needed >= 1),
  -- Mixed into every connection's code, so the codes cannot be turned back into internet addresses without it.
  salt text not null default gen_random_uuid()::text || gen_random_uuid()::text
);
insert into kavach_private.settings default values on conflict do nothing;

create table if not exists kavach_private.reports (
  hash text not null check (hash ~ '^[0-9a-f]{64}$'),
  kind text not null,
  reporter text not null,
  created_at timestamptz not null default now(),
  primary key (hash, reporter)
);
-- Version 2.9 also takes codes of files, and one of four words for what it was about. Older tables are brought up to date.
alter table kavach_private.reports add column if not exists category text;
alter table kavach_private.reports drop constraint if exists reports_kind_check;
alter table kavach_private.reports add constraint reports_kind_check check (kind in ('link', 'number', 'file'));
alter table kavach_private.reports drop constraint if exists reports_category_check;
alter table kavach_private.reports add constraint reports_category_check check (category in ('OTP', 'MONEY', 'LINK', 'JOB'));
create index if not exists reports_by_reporter on kavach_private.reports (reporter, created_at);
create index if not exists reports_by_time on kavach_private.reports (created_at);

-- Things the team looked at and found to be fine. Reports about them are ignored.
create table if not exists kavach_private.cleared (hash text primary key);

alter table kavach_private.settings enable row level security;
alter table kavach_private.reports enable row level security;
alter table kavach_private.cleared enable row level security;
revoke all on all tables in schema kavach_private from public, anon, authenticated;

-- Who is calling, as a scrambled code. Phones on one Wi-Fi share an address and count once.
-- IPv6 is cut to its first 48 bits, because one person can hold a huge number of addresses.
create or replace function kavach_private.reporter() returns text
language plpgsql stable security definer set search_path = '' as $$
declare
  headers json := nullif(current_setting('request.headers', true), '')::json;
  address inet;
begin
  address := trim(coalesce(headers->>'cf-connecting-ip', split_part(headers->>'x-forwarded-for', ',', 1)))::inet;
  if address is null then return null; end if;
  if family(address) = 6 then address := network(set_masklen(address, 48)); end if;
  return encode(sha256(convert_to((select salt from kavach_private.settings) || host(address), 'UTF8')), 'hex');
exception when invalid_text_representation then
  return null;
end $$;

-- For the team, in the SQL Editor: takes something off the list for good.
--   select kavach_private.clear('link', 'example.com');
--   select kavach_private.clear('number', '+9779841234567');
create or replace function kavach_private.clear(p_kind text, p_value text) returns void
language plpgsql security definer set search_path = '' as $$
declare
  code text := encode(sha256(convert_to('kavach:' || p_kind || ':' || p_value, 'UTF8')), 'hex');
begin
  insert into kavach_private.cleared values (code) on conflict do nothing;
  delete from kavach_private.reports where hash = code;
end $$;

-- One report. Answers 'ok', or 'limit' after 20 in a day from one connection.
drop function if exists public.kavach_report(text, text);
create or replace function public.kavach_report(p_hash text, p_kind text, p_category text default null) returns text
language plpgsql security definer set search_path = '' as $$
declare
  who text := kavach_private.reporter();
begin
  if p_hash is null or p_hash !~ '^[0-9a-f]{64}$' or p_kind is null or p_kind not in ('link', 'number', 'file')
    or p_category is not null and p_category not in ('OTP', 'MONEY', 'LINK', 'JOB') then
    raise exception 'not a report' using errcode = '22023';
  end if;
  if who is null then raise exception 'unknown sender' using errcode = '22023'; end if;

  perform pg_advisory_xact_lock(hashtext(who)); -- So that many requests at once cannot slip past the limit.
  delete from kavach_private.reports where created_at < now() - interval '90 days';
  if exists (select 1 from kavach_private.reports where hash = p_hash and reporter = who) then return 'ok'; end if;
  if (select count(*) from kavach_private.reports where reporter = who and created_at > now() - interval '1 day') >= 20 then
    return 'limit';
  end if;
  insert into kavach_private.reports (hash, kind, reporter, category) values (p_hash, p_kind, who, p_category);
  return 'ok';
end $$;

-- Every confirmed scam of the last 90 days, as {"code": how many reported it}. The newest 5000 at most.
create or replace function public.kavach_scams() returns json
language sql stable security definer set search_path = '' as $$
  select coalesce(json_object_agg(hash, people), '{}'::json) from (
    select r.hash, count(*) as people
    from kavach_private.reports r
    where r.created_at > now() - interval '90 days'
      and not exists (select 1 from kavach_private.cleared c where c.hash = r.hash)
    group by r.hash
    having count(*) >= (select needed from kavach_private.settings)
    order by max(r.created_at) desc
    limit 5000
  ) confirmed
$$;

revoke execute on all functions in schema kavach_private from public, anon, authenticated;
revoke execute on function public.kavach_report(text, text, text) from public, anon, authenticated;
revoke execute on function public.kavach_scams() from public, anon, authenticated;
grant execute on function public.kavach_report(text, text, text) to anon;
grant execute on function public.kavach_scams() to anon;

notify pgrst, 'reload schema';
