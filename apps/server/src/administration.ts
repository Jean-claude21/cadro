import { z } from 'zod';
import { readEmail, type Account, type Locale } from './accounts.ts';
import type { Db } from './db.ts';

/** A listed address, and its owner has shown that they read its mail. */
export const isAdmin = (account: Account, admins: string[]) => account.proved_at !== null && admins.includes(account.email);

/** Counts only: what people write in their videos is never shown here. */
export const overview = (db: Db) => db.run(null, async (query) => (await query<Record<'accounts' | 'active' | 'assistants' | 'videos' | 'links' | 'signups', number>>(`select
  (select count(*) from accounts)::int as accounts,
  (select count(*) from accounts where seen_at > now() - interval '30 days')::int as active,
  (select count(distinct account_id) from grants where client_id <> 'cadro-app' and refresh_hash is not null)::int as assistants,
  (select count(*) from videos)::int as videos, (select count(*) from links)::int as links, (select count(*) from signups)::int as signups`))[0]!);

export const accounts = (db: Db, search: string) => db.run(null, (query) => query<{ id: string; email: string; created_at: Date; seen_at: Date; suspended_at: Date | null; videos: number; links: number }>(
  `select a.id, a.email, a.created_at, a.seen_at, a.suspended_at, (select count(*) from videos v where v.account_id = a.id)::int as videos, (select count(*) from links l where l.account_id = a.id)::int as links
   from accounts a where $1 = '' or position($1 in a.email) > 0 order by a.created_at desc limit 200`, [search.trim().toLowerCase()]));

export const suspend = (db: Db, by: Account, id: string, on: boolean) => db.run(null, async (query) => {
  // Nobody closes the door on themselves.
  if (id === by.id) return;
  await query('update accounts set suspended_at = case when $2 then now() end where id::text = $1', [id, on]);
  if (on) await query('delete from sessions where account_id::text = $1', [id]);
});

export const links = (db: Db) => db.run(null, (query) => query('select l.id, l.template, l.opened, l.created_at, a.email from links l join accounts a on a.id = l.account_id order by l.created_at desc limit 200'));
export const removeLink = (db: Db, id: string) => db.run(null, (query) => query('delete from links where id = $1', [id]));
export const signups = (db: Db) => db.run(null, (query) => query<{ email: string; phone: string; films: string; created_at: Date }>('select email, phone, films, created_at from signups order by created_at desc limit 500'));
export const removeSignup = (db: Db, email: string) => db.run(null, (query) => query('delete from signups where email = $1', [email]));

export const PHONES = ['android', 'iphone', 'both'] as const;
export const FILMS = ['brands', 'shop', 'lessons', 'other'] as const;
export async function enrol(db: Db, form: Record<string, unknown>, locale: Locale) {
  const email = readEmail(form.email);
  const phone = z.enum(PHONES).catch('android').parse(form.phone);
  const films = z.enum(FILMS).catch('other').parse(form.films);
  await db.run(null, (query) => query('insert into signups (email, phone, films, locale) values ($1, $2, $3, $4) on conflict (email) do update set phone = $2, films = $3, locale = $4', [email, phone, films, locale]));
}
