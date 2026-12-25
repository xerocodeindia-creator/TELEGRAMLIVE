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
-- 18 Dec 2026: link change history. Every change to a campaign's destination link / slug / name, and every
-- short-link create, rename or delete, is saved here with the time (DB triggers, so no change path is missed).
create table if not exists change_log(
 id bigserial primary key,
 form_id uuid,
 entity text not null,
 field text not null,
 old_value text,
 new_value text,
 changed_at timestamptz not null default now()
);
create index if not exists change_log_form on change_log(form_id,changed_at desc);
create or replace function tt_log_form_change() returns trigger language plpgsql as $$
begin
 if new.target_url is distinct from old.target_url then insert into change_log(form_id,entity,field,old_value,new_value) values(new.id,'form','target_url',old.target_url,new.target_url); end if;
 if new.slug is distinct from old.slug then insert into change_log(form_id,entity,field,old_value,new_value) values(new.id,'form','slug',old.slug,new.slug); end if;
 if new.name is distinct from old.name then insert into change_log(form_id,entity,field,old_value,new_value) values(new.id,'form','name',old.name,new.name); end if;
 if new.vendor_name is distinct from old.vendor_name then insert into change_log(form_id,entity,field,old_value,new_value) values(new.id,'form','vendor_name',old.vendor_name,new.vendor_name); end if;
 return new;
end $$;
drop trigger if exists tt_forms_change on forms;
create trigger tt_forms_change after update on forms for each row execute function tt_log_form_change();
create or replace function tt_log_link_change() returns trigger language plpgsql as $$
begin
 if tg_op='INSERT' then insert into change_log(form_id,entity,field,old_value,new_value) values(new.form_id,'short_link','created',null,new.token);
 elsif tg_op='DELETE' then insert into change_log(form_id,entity,field,old_value,new_value) values(old.form_id,'short_link','deleted',old.token,null); return old;
 elsif new.token is distinct from old.token then insert into change_log(form_id,entity,field,old_value,new_value) values(new.form_id,'short_link','renamed',old.token,new.token);
 end if;
 return new;
end $$;
drop trigger if exists tt_links_change on tracking_links;
create trigger tt_links_change after insert or update or delete on tracking_links for each row execute function tt_log_link_change();
-- Starting point: the links as they were on 18 Dec 2026 (added once per campaign).
insert into change_log(form_id,entity,field,old_value,new_value,changed_at) select f.id,'form','baseline',null,f.target_url,now() from forms f where f.created_at<'2026-12-19' and not exists(select 1 from change_log c where c.form_id=f.id and c.field='baseline');
-- 26 Dec 2026: Claude connector (go.thetask.tech/mcp). Only hashes of codes and tokens are kept.
create table if not exists mcp_codes(code_hash text primary key, client_id text not null, redirect_uri text not null, challenge text not null, used boolean not null default false, expires_at timestamptz not null);
create table if not exists mcp_sessions(
 id uuid primary key default gen_random_uuid(),
 access_hash text unique not null,
 access_expires timestamptz not null,
 refresh_hash text unique not null,
 old_refresh_hash text,
 refreshed_at timestamptz not null default now(),
 created_at timestamptz not null default now(),
 last_used_at timestamptz not null default now()
);
create index if not exists mcp_sessions_old on mcp_sessions(old_refresh_hash);
create index if not exists leads_phone on leads(phone);
