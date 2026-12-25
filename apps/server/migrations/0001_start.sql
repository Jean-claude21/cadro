create table accounts (
  id uuid primary key default gen_random_uuid(),
  email text not null unique,
  password text not null,
  locale text not null,
  terms_version text not null,
  terms_at timestamptz not null default now(),
  proved_at timestamptz,
  suspended_at timestamptz,
  created_at timestamptz not null default now(),
  seen_at timestamptz not null default now()
);
create table sessions (
  hash text primary key,
  account_id uuid not null references accounts on delete cascade,
  expires_at timestamptz not null
);
-- Links sent by e-mail: a new password, or the proof of an address.
create table letters (
  hash text primary key,
  account_id uuid not null references accounts on delete cascade,
  kind text not null check (kind in ('reset', 'prove')),
  expires_at timestamptz not null,
  used_at timestamptz
);

create table clients (
  id text primary key,
  name text not null,
  redirects text[] not null,
  created_at timestamptz not null default now()
);
create table requests (
  id uuid primary key default gen_random_uuid(),
  client_id text not null references clients on delete cascade,
  redirect text not null,
  challenge text not null,
  state text,
  created_at timestamptz not null default now()
);
create table grants (
  id uuid primary key default gen_random_uuid(),
  client_id text not null references clients on delete cascade,
  account_id uuid not null references accounts on delete cascade,
  refresh_hash text unique,
  previous_hash text,
  rotated_at timestamptz,
  created_at timestamptz not null default now(),
  used_at timestamptz not null default now()
);
create table codes (
  hash text primary key,
  grant_id uuid not null references grants on delete cascade,
  redirect text not null,
  challenge text not null,
  expires_at timestamptz not null
);
create table tokens (
  hash text primary key,
  grant_id uuid not null references grants on delete cascade,
  expires_at timestamptz not null
);

-- The words of a video, as the phone last sent them.
create table videos (
  account_id uuid not null references accounts on delete cascade,
  id text not null,
  sheet jsonb not null,
  updated_at timestamptz not null default now(),
  primary key (account_id, id)
);
-- What an assistant asked for and the phone has not taken yet.
create table changes (
  id bigint generated always as identity primary key,
  account_id uuid not null references accounts on delete cascade,
  video_id text,
  author text not null,
  change jsonb not null,
  created_at timestamptz not null default now()
);
create index changes_of on changes (account_id, id);
create table links (
  id text primary key,
  account_id uuid not null references accounts on delete cascade,
  template jsonb not null,
  opened integer not null default 0,
  created_at timestamptz not null default now()
);
create index links_of on links (account_id);

-- People who want to try the app.
create table signups (
  email text primary key,
  phone text not null,
  films text not null,
  locale text not null,
  created_at timestamptz not null default now()
);

-- A person's own things are read and written under a role that sees nobody else's.
do $$ begin
  if not exists (select from pg_roles where rolname = 'cadro_person') then create role cadro_person nologin; end if;
end $$;
grant cadro_person to current_user;
do $$ begin execute format('grant usage on schema %I to cadro_person', current_schema()); end $$;
grant select, insert, update, delete on videos, changes, links to cadro_person;
alter table videos enable row level security;
alter table changes enable row level security;
alter table links enable row level security;
create policy own on videos to cadro_person using (account_id = current_setting('cadro.account')::uuid) with check (account_id = current_setting('cadro.account')::uuid);
create policy own on changes to cadro_person using (account_id = current_setting('cadro.account')::uuid) with check (account_id = current_setting('cadro.account')::uuid);
create policy own on links to cadro_person using (account_id = current_setting('cadro.account')::uuid) with check (account_id = current_setting('cadro.account')::uuid);

-- The phone's app signs in through the same door as assistants.
insert into clients (id, name, redirects) values
  ('cadro-app', 'Cadro', array['digital.kete.cadro://back', 'digital.kete.cadro.debug://back']);
