import { z } from 'zod';
import type { Db } from './db.ts';
import { challengeOf, fingerprint, secret } from './secrets.ts';

/** OAuth 2.1 with PKCE: the same door for the phone's app and for assistants. */
export const APP = 'cadro-app';
const TOKEN_SECONDS = 3600;
const QUIET_DAYS = 180;

export class Closed extends Error {
  readonly code: string;
  constructor(code: string) { super(code); this.code = code; }
}

const Redirect = z.string().max(500).refine((value) => {
  if (!URL.canParse(value)) return false;
  const url = new URL(value);
  return url.protocol === 'https:' || (url.protocol === 'http:' && ['localhost', '127.0.0.1'].includes(url.hostname));
});
const Registration = z.object({ client_name: z.string().trim().min(1).max(80).default('Assistant'), redirect_uris: z.array(Redirect).min(1).max(10) });

export async function register(db: Db, input: unknown) {
  const read = Registration.safeParse(input);
  if (!read.success) throw new Closed('invalid_client_metadata');
  const id = `c-${secret(18)}`;
  await db.run(null, (query) => query('insert into clients (id, name, redirects) values ($1, $2, $3)', [id, read.data.client_name, read.data.redirect_uris]));
  return { client_id: id, client_name: read.data.client_name, redirect_uris: read.data.redirect_uris, token_endpoint_auth_method: 'none', grant_types: ['authorization_code', 'refresh_token'], response_types: ['code'] };
}

const Ask = z.object({
  response_type: z.literal('code'), client_id: z.string().max(100), redirect_uri: z.string().max(500),
  code_challenge: z.string().min(43).max(128), code_challenge_method: z.literal('S256'), state: z.string().max(1000).optional(),
});

/** Keeps the question until the person answers. A return address that was not registered goes nowhere. */
export async function ask(db: Db, input: unknown): Promise<string> {
  const read = Ask.safeParse(input);
  if (!read.success) throw new Closed('invalid_request');
  const q = read.data;
  return db.run(null, async (query) => {
    const [client] = await query('select redirects from clients where id = $1', [q.client_id]);
    if (!client?.redirects.includes(q.redirect_uri)) throw new Closed('invalid_client');
    await query(`delete from requests where created_at < now() - interval '1 day'`);
    const [made] = await query('insert into requests (client_id, redirect, challenge, state) values ($1, $2, $3, $4) returning id', [q.client_id, q.redirect_uri, q.code_challenge, q.state ?? null]);
    return made!.id;
  });
}

const PENDING = `select r.*, c.name from requests r join clients c on c.id = r.client_id where r.id = $1 and r.created_at > now() - interval '1 hour'`;
const isId = (value: string) => /^[0-9a-f-]{36}$/.test(value);

export async function question(db: Db, id: string) {
  if (!isId(id)) return null;
  const [row] = await db.run(null, (query) => query(PENDING, [id]));
  return row ? { client: row.client_id as string, name: row.name as string, to: new URL(row.redirect).host } : null;
}

/** Returns where the browser goes back, with a code used once, or with a refusal. */
export async function answer(db: Db, account: string, id: string, yes: boolean): Promise<string> {
  if (!isId(id)) throw new Closed('expired');
  return db.run(null, async (query) => {
    const [row] = await query(PENDING, [id]);
    if (!row) throw new Closed('expired');
    await query('delete from requests where id = $1', [id]);
    const back = new URLSearchParams(row.state ? { state: row.state } : {});
    if (yes) {
      const code = secret();
      const [grant] = await query('insert into grants (client_id, account_id) values ($1, $2) returning id', [row.client_id, account]);
      await query(`insert into codes values ($1, $2, $3, $4, now() + interval '10 minutes')`, [fingerprint(code), grant!.id, row.redirect, row.challenge]);
      back.set('code', code);
    } else back.set('error', 'access_denied');
    return `${row.redirect}${row.redirect.includes('?') ? '&' : '?'}${back}`;
  });
}

async function issue(query: Parameters<Parameters<Db['run']>[1]>[0], grant: string) {
  const access = secret();
  const refresh = secret();
  await query('delete from tokens where expires_at < now()');
  await query('insert into tokens values ($1, $2, now() + make_interval(secs => $3))', [fingerprint(access), grant, TOKEN_SECONDS]);
  await query('update grants set previous_hash = refresh_hash, refresh_hash = $2, rotated_at = now(), used_at = now() where id = $1', [grant, fingerprint(refresh)]);
  return { access_token: access, token_type: 'Bearer', expires_in: TOKEN_SECONDS, refresh_token: refresh };
}

export async function exchange(db: Db, form: Record<string, string>) {
  if (form.grant_type === 'authorization_code') return db.run(null, async (query) => {
    const [code] = await query('delete from codes c using grants g where c.hash = $1 and g.id = c.grant_id returning c.*, g.client_id, c.expires_at > now() as fresh', [fingerprint(form.code ?? '')]);
    const good = code?.fresh && code.client_id === form.client_id && code.redirect === form.redirect_uri && challengeOf(form.code_verifier ?? '') === code.challenge;
    return good ? issue(query, code.grant_id) : null;
  }).then((tokens) => tokens ?? Promise.reject(new Closed('invalid_grant')));
  if (form.grant_type === 'refresh_token') return db.run(null, async (query) => {
    // The key before the last still opens for a few minutes: a phone can lose the answer on its way.
    const [grant] = await query(`select g.id, g.client_id from grants g join accounts a on a.id = g.account_id
      where (g.refresh_hash = $1 or (g.previous_hash = $1 and g.rotated_at > now() - interval '5 minutes')) and g.used_at > now() - make_interval(days => $2) and a.suspended_at is null`, [fingerprint(form.refresh_token ?? ''), QUIET_DAYS]);
    if (grant?.client_id !== form.client_id) throw new Closed('invalid_grant');
    return issue(query, grant!.id);
  });
  throw new Closed('unsupported_grant_type');
}

export interface Bearer { account: string; email: string; client: string; name: string; grant: string }

export async function bearer(db: Db, header: string | undefined): Promise<Bearer | null> {
  const token = /^Bearer (\S+)$/i.exec(header ?? '')?.[1];
  if (!token) return null;
  return db.run(null, async (query) => {
    const [found] = await query<Bearer>(`select a.id as account, a.email, c.id as client, c.name, g.id as grant from tokens t
      join grants g on g.id = t.grant_id join clients c on c.id = g.client_id join accounts a on a.id = g.account_id
      where t.hash = $1 and t.expires_at > now() and a.suspended_at is null`, [fingerprint(token)]);
    return found ?? null;
  });
}

/** What is connected to an account: phones and assistants. */
export const connected = (db: Db, account: string) =>
  db.run(null, (query) => query<{ id: string; name: string; app: boolean; used_at: Date }>(
    'select g.id, c.name, c.id = $2 as app, g.used_at from grants g join clients c on c.id = g.client_id where g.account_id = $1 and g.refresh_hash is not null order by g.used_at desc', [account, APP]));

/** Its keys stop opening at once. */
export const disconnect = (db: Db, account: string, grant: string) =>
  isId(grant) ? db.run(null, (query) => query('delete from grants where id = $1 and account_id = $2', [grant, account])) : Promise.resolve([]);
