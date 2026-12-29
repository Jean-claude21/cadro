-- The names of the brands kept on the phone, so that an assistant can choose one. No logo, no colour.
create table brands (
  account_id uuid primary key references accounts on delete cascade,
  names text[] not null
);
grant select, insert, update, delete on brands to cadro_person;
alter table brands enable row level security;
create policy own on brands to cadro_person using (account_id = current_setting('cadro.account')::uuid) with check (account_id = current_setting('cadro.account')::uuid);
