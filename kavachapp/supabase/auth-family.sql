-- Kavach sign-in tables. Optional: the app and the website work without them.
-- Run this once: Supabase dashboard > SQL Editor > New query > paste everything > Run. Running it again changes nothing.
--
-- Everybody sees and changes only their own rows. Nothing here can hold a message, a code, a contact list or a full
-- phone number: a family number is taken only with all but its last two digits blanked out.
-- shared-reports.sql is separate and is not touched.

create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  name text not null default '' check (char_length(name) <= 60),
  lang text not null default 'en' check (lang in ('en', 'ne')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.family_members (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  slot int not null check (slot between 1 and 5), -- Five people at most.
  name text not null check (char_length(name) between 1 and 60),
  number_hint text not null check (number_hint ~ '^\*{2,12}[0-9]{2}$'), -- ********67, never the number
  is_primary boolean not null default false,
  updated_at timestamptz not null default now(),
  unique (user_id, slot)
);

create table if not exists public.devices (
  id uuid primary key, -- Made up by the app. It is not the phone's own number.
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  label text not null default 'Android' check (char_length(label) <= 40),
  app_version text not null default '' check (char_length(app_version) <= 20),
  last_seen timestamptz not null default now(),
  created_at timestamptz not null default now()
);

create table if not exists public.user_reports (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  hash text not null check (hash ~ '^[0-9a-f]{64}$'), -- The scrambled code, never the link or number
  kind text not null check (kind in ('link', 'number', 'file')),
  created_at timestamptz not null default now(),
  unique (user_id, hash)
);

create index if not exists devices_user on public.devices (user_id);
create index if not exists user_reports_user on public.user_reports (user_id, created_at desc);
-- family_members needs none: unique (user_id, slot) already is one.

alter table public.profiles enable row level security;
alter table public.family_members enable row level security;
alter table public.devices enable row level security;
alter table public.user_reports enable row level security;

revoke all on public.profiles, public.family_members, public.devices, public.user_reports from public, anon, authenticated;
grant select, insert, update, delete on public.profiles, public.family_members, public.devices to authenticated;
grant select, insert, delete on public.user_reports to authenticated;

drop policy if exists "own row" on public.profiles;
create policy "own row" on public.profiles for all to authenticated using (id = (select auth.uid())) with check (id = (select auth.uid()));
drop policy if exists "own rows" on public.family_members;
create policy "own rows" on public.family_members for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists "own rows" on public.devices;
create policy "own rows" on public.devices for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists "own rows" on public.user_reports;
create policy "own rows" on public.user_reports for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));

-- A profile for everybody who signs up. It must never stop a sign-up, so it cannot fail on a name that is too long.
create schema if not exists kavach_private;
create or replace function kavach_private.new_profile() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id, name) values (new.id, left(coalesce(new.raw_user_meta_data ->> 'name', ''), 60)) on conflict (id) do nothing;
  return new;
end $$;
revoke all on function kavach_private.new_profile() from public, anon, authenticated;
drop trigger if exists kavach_new_profile on auth.users;
create trigger kavach_new_profile after insert on auth.users for each row execute function kavach_private.new_profile();

-- People who signed up before this was run.
insert into public.profiles (id) select id from auth.users on conflict (id) do nothing;
