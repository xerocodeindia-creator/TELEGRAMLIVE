-- TheTask tracker schema (same shape as the old formtraceker, plus a few columns). Safe to run again.
create extension if not exists pgcrypto;
create table if not exists forms(
 id uuid primary key default gen_random_uuid(),
 slug text unique not null,
 name text not null,
 vendor_name text,
 headline text not null default 'Get started today',
 target_url text not null,
 logo_url text,
 fields jsonb not null default '[]'::jsonb,
 active boolean not null default true,
 created_at timestamptz not null default now()
);
create table if not exists tracking_links(
 id uuid primary key default gen_random_uuid(),
 token text unique not null,
 form_id uuid not null references forms(id) on delete cascade,
 aff_id text not null default '',
 sub_aff_id text not null default '',
 created_at timestamptz not null default now()
);
create table if not exists clicks(
 id uuid primary key default gen_random_uuid(),
 form_id uuid not null references forms(id) on delete cascade,
 link_id uuid references tracking_links(id) on delete set null,
 click_id text unique not null,
 attribution jsonb not null default '{}'::jsonb,
 user_agent text,
 referer text,
 created_at timestamptz not null default now()
);
create table if not exists leads(
 id uuid primary key default gen_random_uuid(),
 form_id uuid not null references forms(id) on delete cascade,
 name text not null,
 phone text not null,
 fields jsonb not null default '{}'::jsonb,
 attribution jsonb not null default '{}'::jsonb,
 status text not null default 'pending' check(status in ('pending','converted','rejected')),
 conversion_ref text,
 imported boolean not null default false,
 created_at timestamptz not null default now()
);
-- Old formtraceker only gave click totals, not each click: kept here per campaign.
create table if not exists legacy_click_counts(form_id uuid primary key references forms(id) on delete cascade, clicks bigint not null default 0);
create index if not exists clicks_form_created on clicks(form_id,created_at);
create index if not exists clicks_click_id on clicks(click_id);
create index if not exists leads_created on leads(created_at desc);
create index if not exists leads_form on leads(form_id);
create index if not exists leads_click on leads((attribution->>'click_id'));
create table if not exists logos(id text primary key, mime text not null, data bytea not null, created_at timestamptz not null default now());
