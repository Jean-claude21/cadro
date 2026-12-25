import { z } from 'zod';
import type { Db } from './db.ts';
import { fingerprint, hashPassword, samePassword, secret } from './secrets.ts';

export type Locale = 'fr' | 'en';
export interface Account { id: string; email: string; locale: Locale; proved_at: Date | null; suspended_at: Date | null }

/** The date of the legal pages: an account says which ones it accepted. */
export const TERMS = '2026-12-25';
export const SESSION_DAYS = 30;
const PASSWORD_LEAST = 10;

export type Problem = 'email' | 'short' | 'differ' | 'terms' | 'taken' | 'wrong' | 'expired' | 'suspended' | 'often';
export class Refused extends Error {
  readonly problem: Problem;
  constructor(problem: Problem) { super(problem); this.problem = problem; }
}

const Email = z.string().trim().toLowerCase().max(254).pipe(z.email());
export function readEmail(value: unknown): string {
  const email = Email.safeParse(value);
  if (!email.success) throw new Refused('email');
  return email.data;
}

export function checkPassword(password: string, again: string) {
  if (password.length < PASSWORD_LEAST || password.length > 200) throw new Refused('short');
  if (password !== again) throw new Refused('differ');
}

const COLUMNS = 'id, email, locale, proved_at, suspended_at';

export async function signUp(db: Db, form: { email: string; password: string; again: string; terms: boolean; locale: Locale }): Promise<Account> {
  const email = readEmail(form.email);
  checkPassword(form.password, form.again);
  if (!form.terms) throw new Refused('terms');
  const password = await hashPassword(form.password);
  const made = await db.run(null, (query) =>
    query<Account>(`insert into accounts (email, password, locale, terms_version) values ($1, $2, $3, $4) on conflict (email) do nothing returning ${COLUMNS}`, [email, password, form.locale, TERMS]));
  if (!made[0]) throw new Refused('taken');
  return made[0];
}

export async function signIn(db: Db, email: string, password: string): Promise<Account> {
  const found = await db.run(null, (query) => query<Account & { password: string }>(`select ${COLUMNS}, password from accounts where email = $1`, [email.trim().toLowerCase()]));
  if (!(await samePassword(password, found[0]?.password))) throw new Refused('wrong');
  if (found[0]!.suspended_at) throw new Refused('suspended');
  return found[0]!;
}

export async function openSession(db: Db, account: string): Promise<string> {
  const key = secret();
  await db.run(null, async (query) => {
    await query('delete from sessions where expires_at < now()');
    await query(`insert into sessions values ($1, $2, now() + make_interval(days => $3))`, [fingerprint(key), account, SESSION_DAYS]);
  });
  return key;
}

export async function sessionOf(db: Db, key: string | undefined): Promise<Account | null> {
  if (!key) return null;
  return db.run(null, async (query) => {
    const [account] = await query<Account>(
      `select a.id, a.email, a.locale, a.proved_at, a.suspended_at from sessions s join accounts a on a.id = s.account_id where s.hash = $1 and s.expires_at > now() and a.suspended_at is null`, [fingerprint(key)]);
    if (account) await query(`update accounts set seen_at = now() where id = $1 and seen_at < now() - interval '1 hour'`, [account.id]);
    return account ?? null;
  });
}

export const closeSession = (db: Db, key: string) => db.run(null, (query) => query('delete from sessions where hash = $1', [fingerprint(key)]));

/** A link for the e-mail of an account; null when nobody has this address. */
export async function letter(db: Db, email: string, kind: 'reset' | 'prove'): Promise<{ key: string; account: Account } | null> {
  const key = secret();
  return db.run(null, async (query) => {
    const [account] = await query<Account>(`select ${COLUMNS} from accounts where email = $1 and suspended_at is null`, [email]);
    if (!account) return null;
    await query('delete from letters where account_id = $1 and kind = $2 or expires_at < now()', [account.id, kind]);
    await query(`insert into letters (hash, account_id, kind, expires_at) values ($1, $2, $3, now() + make_interval(hours => $4))`, [fingerprint(key), account.id, kind, kind === 'reset' ? 1 : 72]);
    return { key, account };
  });
}

/** Whoever reads the mailbox owns the account: everything opened before is closed. */
export async function resetPassword(db: Db, key: string, password: string, again: string): Promise<string> {
  checkPassword(password, again);
  const hashed = await hashPassword(password);
  return db.run(null, async (query) => {
    const [used] = await query(`update letters set used_at = now() where hash = $1 and kind = 'reset' and used_at is null and expires_at > now() returning account_id`, [fingerprint(key)]);
    if (!used) throw new Refused('expired');
    await query('update accounts set password = $2, proved_at = coalesce(proved_at, now()) where id = $1', [used.account_id, hashed]);
    await query('delete from sessions where account_id = $1', [used.account_id]);
    await query('delete from grants where account_id = $1', [used.account_id]);
    return used.account_id as string;
  });
}

export async function prove(db: Db, key: string) {
  const [used] = await db.run(null, (query) =>
    query(`with l as (update letters set used_at = now() where hash = $1 and kind = 'prove' and expires_at > now() returning account_id)
      update accounts set proved_at = coalesce(proved_at, now()) where id in (select account_id from l) returning id`, [fingerprint(key)]));
  if (!used) throw new Refused('expired');
}

export async function changePassword(db: Db, account: Account, current: string, password: string, again: string, keep: string) {
  await signIn(db, account.email, current);
  checkPassword(password, again);
  const hashed = await hashPassword(password);
  await db.run(null, async (query) => {
    await query('update accounts set password = $2 where id = $1', [account.id, hashed]);
    await query('delete from sessions where account_id = $1 and hash <> $2', [account.id, fingerprint(keep)]);
  });
}

export const setLocale = (db: Db, account: string, locale: Locale) => db.run(null, (query) => query('update accounts set locale = $2 where id = $1', [account, locale]));

/** Everything the server holds about a person goes with the account. */
export async function erase(db: Db, account: Account, password: string) {
  await signIn(db, account.email, password);
  await db.run(null, (query) => query('delete from accounts where id = $1', [account.id]));
}
