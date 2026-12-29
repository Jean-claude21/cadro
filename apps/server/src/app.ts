import { serveStatic } from '@hono/node-server/serve-static';
import { Hono, type Context } from 'hono';
import { deleteCookie, getCookie, setCookie } from 'hono/cookie';
import { bodyLimit } from 'hono/body-limit';
import * as people from './accounts.ts';
import { Refused, type Account, type Locale } from './accounts.ts';
import * as administration from './administration.ts';
import { listed, speak } from './assistant.ts';
import type { Db } from './db.ts';
import * as door from './door.ts';
import { APP, Closed } from './door.ts';
import { LEGAL_PAGES, type LegalName } from './legal.ts';
import { Limits } from './limits.ts';
import * as links from './links.ts';
import { write, type Post } from './mail.ts';
import * as pages from './pages.ts';
import { Exchange, sheets, trade, forget } from './videos.ts';
import { WORDS } from './words.ts';
import { zipped } from './zip.ts';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const skill = zipped('cadro/SKILL.md', readFileSync(join(import.meta.dirname, '../public/skill/cadro/SKILL.md')));

export interface Options { db: Db; url: string; post: Post; admins: string[]; version: string; scheme: string; log?: (line: string, error?: unknown) => void }
type Env = { Variables: { sight: pages.Sight; key: string } };
const SESSION = 'cadro_session';

export function build({ db, url, post, admins, version, scheme, log = console.error }: Options) {
  const app = new Hono<Env>();
  const limits = new Limits();
  const secure = url.startsWith('https:');
  const cookie = { httpOnly: true, secure, sameSite: 'Lax', path: '/' } as const;
  // The last address is the one our own proxy saw; the others are only claims.
  const from = (c: Context) => c.req.header('x-forwarded-for')?.split(',').at(-1)?.trim() ?? 'here';

  // Never the base: whoever asks if the program is alive must not wake it.
  app.get('/health', (c) => c.json({ ok: true, version }));
  app.get('/health/db', async (c) => { limits.check('health', 30, 1); await db.run(null, (query) => query('select 1')); return c.json({ ok: true }); });
  app.use('*', bodyLimit({ maxSize: 4 * 1024 * 1024 }));
  app.get('/public/cadro-skill.zip', (c) => c.body(new Uint8Array(skill), 200, { 'content-type': 'application/zip', 'content-disposition': 'attachment; filename="cadro-skill.zip"', 'cache-control': 'public, max-age=3600' }));
  app.use('/public/*', serveStatic({ root: './', rewriteRequestPath: (path) => path, onFound: (_, c) => c.header('cache-control', 'public, max-age=86400') }));

  app.use('*', async (c, next) => {
    await next();
    c.header('x-content-type-options', 'nosniff');
    // Never 'no-referrer': a browser then hides where a form comes from, and every form is refused.
    c.header('referrer-policy', 'same-origin');
    if (secure) c.header('strict-transport-security', 'max-age=31536000');
    // Going back to an app or an assistant is the only way out of a form.
    const out = c.req.path === '/connect' ? ` https: http://localhost:* http://127.0.0.1:* ${scheme}:` : '';
    c.header('content-security-policy', `default-src 'none'; style-src 'self'; script-src 'self'; img-src 'self'; font-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'${out}`);
  });

  // Phones and assistants: a key in the request, never a cookie.
  const anywhere = async (c: Context, next: () => Promise<void>) => {
    c.header('access-control-allow-origin', '*');
    c.header('access-control-allow-headers', 'authorization, content-type, accept, mcp-protocol-version, mcp-session-id');
    c.header('access-control-allow-methods', 'GET, POST, OPTIONS');
    c.header('access-control-expose-headers', 'www-authenticate');
    if (c.req.method === 'OPTIONS') return c.body(null, 204);
    await next();
  };
  for (const path of ['/.well-known/*', '/oauth/register', '/oauth/token', '/mcp']) app.use(path, anywhere);
  const resource = (c: Context) => c.json({ resource: `${url}/mcp`, authorization_servers: [url], bearer_methods_supported: ['header'] });
  app.get('/.well-known/oauth-protected-resource', resource);
  app.get('/.well-known/oauth-protected-resource/mcp', resource);
  app.get('/.well-known/oauth-authorization-server', (c) => c.json({
    issuer: url, authorization_endpoint: `${url}/oauth/authorize`, token_endpoint: `${url}/oauth/token`, registration_endpoint: `${url}/oauth/register`,
    response_types_supported: ['code'], grant_types_supported: ['authorization_code', 'refresh_token'], code_challenge_methods_supported: ['S256'], token_endpoint_auth_methods_supported: ['none'],
  }));
  app.post('/oauth/register', async (c) => { limits.check(`register ${from(c)}`, 30, 60); return c.json(await door.register(db, await c.req.json().catch(() => null)), 201); });
  app.get('/oauth/authorize', async (c) => { limits.check(`authorize ${from(c)}`, 60, 60); return c.redirect(`/connect?r=${await door.ask(db, c.req.query())}`); });
  app.post('/oauth/token', async (c) => {
    c.header('cache-control', 'no-store');
    const json = c.req.header('content-type')?.includes('json');
    return c.json(await door.exchange(db, json ? await c.req.json().catch(() => ({})) : Object.fromEntries(new URLSearchParams(await c.req.text()))));
  });

  app.get('/mcp', (c) => c.body(null, 405));
  app.post('/mcp', async (c) => {
    const who = await door.bearer(db, c.req.header('authorization'));
    if (!who || who.client === APP) {
      c.header('www-authenticate', `Bearer resource_metadata="${url}/.well-known/oauth-protected-resource"`);
      return c.json({ error: 'invalid_token' }, 401);
    }
    limits.check(`mcp ${who.grant}`, 120, 1);
    const said = await c.req.json().catch(() => null);
    const answer = await speak(db, who, said);
    return answer ? c.json(answer) : c.body(null, 202);
  });

  app.use('/api/*', async (c, next) => { c.header('cache-control', 'no-store'); await next(); });
  // Whoever has the link reads the template: no key.
  app.get('/api/links/:id', async (c) => {
    limits.check(`link ${from(c)}`, 60, 10);
    const file = await links.shared(db, c.req.param('id'), true);
    return file ? c.json(file) : c.json({ error: 'not_found' }, 404);
  });
  const phone = async (c: Context) => { const who = await door.bearer(db, c.req.header('authorization')); return who?.client === APP ? who : null; };
  app.post('/api/exchange', async (c) => {
    const who = await phone(c);
    if (!who) return c.json({ error: 'invalid_token' }, 401);
    limits.check(`exchange ${who.grant}`, 60, 10);
    const input = Exchange.safeParse(await c.req.json().catch(() => null));
    if (!input.success) return c.json({ error: 'invalid', at: input.error.issues[0]?.path.join('.') }, 400);
    return c.json({ email: who.email, ...(await trade(db, who.account, input.data)) });
  });
  app.post('/api/links', async (c) => {
    const who = await phone(c);
    if (!who) return c.json({ error: 'invalid_token' }, 401);
    limits.check(`share ${who.account}`, 30, 60);
    const file = links.TemplateFile.safeParse(await c.req.json().catch(() => null));
    if (!file.success) return c.json({ error: 'invalid' }, 400);
    const id = await links.share(db, who.account, file.data);
    return id ? c.json({ url: `${url}/t/${id}` }, 201) : c.json({ error: 'too_many' }, 409);
  });
  app.post('/api/leave', async (c) => { const who = await phone(c); if (who) await door.disconnect(db, who.account, who.grant); return c.json({ ok: true }); });

  // Pages. A form only counts when it was sent from here.
  app.use('*', async (c, next) => {
    if (c.req.method === 'POST' && c.req.header('origin') !== url) return c.text('forbidden', 403);
    const key = getCookie(c, SESSION) ?? '';
    const account = await people.sessionOf(db, key);
    const asked = getCookie(c, 'cadro_lang') ?? account?.locale ?? (/^\s*fr/i.test(c.req.header('accept-language') ?? '') ? 'fr' : 'en');
    const { pathname, search } = new URL(c.req.url);
    c.set('key', key);
    c.set('sight', { locale: asked === 'fr' ? 'fr' : 'en', path: c.req.method === 'GET' ? pathname + search : pathname, account, admin: account !== null && administration.isAdmin(account, admins) });
    c.header('cache-control', 'no-store');
    await next();
  });
  const form = async (c: Context) => Object.fromEntries(Object.entries(await c.req.parseBody()).map(([key, value]) => [key, typeof value === 'string' ? value : ''])) as Record<string, string>;
  const here = (to: string | undefined, instead = '/account') => (to && /^\/(?![/\\])/.test(to) ? to : instead);
  /** Runs what a form asks; a refusal comes back on the same page, in words. */
  const attempt = async (c: Context, work: () => Promise<Response>, again: (problem: people.Problem) => pages.Html) => {
    try { return await work(); } catch (error) { if (error instanceof Refused) return c.html(again(error.problem), error.problem === 'often' ? 429 : 400); throw error; }
  };
  const enter = async (c: Context, account: Account, to: string | undefined) => {
    setCookie(c, SESSION, await people.openSession(db, account.id), { ...cookie, maxAge: people.SESSION_DAYS * 86_400 });
    setCookie(c, 'cadro_lang', c.get('sight').locale, { ...cookie, maxAge: 31_536_000 });
    return c.redirect(here(to), 303);
  };
  const mail = async (kind: 'reset' | 'prove', email: string, locale: Locale) => {
    const made = await people.letter(db, email, kind);
    // An e-mail that does not leave must not stop the person: they can ask again.
    if (made) await post(write(kind, locale, email, `${url}/${kind}?k=${made.key}`)).catch((error) => log('mail not sent', error));
  };

  app.get('/lang/:one', (c) => {
    const one = c.req.param('one') === 'fr' ? 'fr' : 'en';
    setCookie(c, 'cadro_lang', one, { ...cookie, maxAge: 31_536_000 });
    return c.redirect(here(c.req.query('to'), '/'));
  });
  app.get('/', (c) => (c.get('sight').account && !c.req.query('home') ? c.redirect('/account') : c.html(pages.home(c.get('sight'), c.req.query('joined') === '1'))));
  app.post('/join', (c) => attempt(c, async () => {
    limits.check(`join ${from(c)}`, 10, 60);
    await administration.enrol(db, await form(c), c.get('sight').locale);
    return c.redirect('/?home=1&joined=1#join', 303);
  }, (problem) => pages.home({ ...c.get('sight'), path: '/' }, false, problem)));
  app.get('/legal/:name', (c, next) => (LEGAL_PAGES.includes(c.req.param('name') as LegalName) ? c.html(pages.legal(c.get('sight'), c.req.param('name') as LegalName)) : next()));
  app.get('/t/:id', async (c) => {
    limits.check(`link ${from(c)}`, 60, 10);
    const file = await links.shared(db, c.req.param('id'));
    const t = WORDS[c.get('sight').locale];
    return file ? c.html(pages.template(c.get('sight'), file, `${scheme}://template/${c.req.param('id')}`)) : c.html(pages.message(c.get('sight'), t.templateGone, t.templateGoneText), 404);
  });

  app.get('/sign-in', (c) => (c.get('sight').account ? c.redirect(here(c.req.query('next'))) : c.html(pages.signIn(c.get('sight'), here(c.req.query('next'), '')))));
  app.post('/sign-in', async (c) => {
    const { email = '', password = '', next } = await form(c);
    return attempt(c, async () => {
      limits.check(`sign-in ${from(c)}`, 30, 15);
      limits.check(`sign-in ${email.trim().toLowerCase()}`, 10, 15);
      return enter(c, await people.signIn(db, email, password), next);
    }, (problem) => pages.signIn(c.get('sight'), here(next, ''), problem, email));
  });
  app.get('/sign-up', (c) => (c.get('sight').account ? c.redirect(here(c.req.query('next'))) : c.html(pages.signUp(c.get('sight'), here(c.req.query('next'), '')))));
  app.post('/sign-up', async (c) => {
    const { email = '', password = '', again = '', terms, next } = await form(c);
    return attempt(c, async () => {
      limits.check(`sign-up ${from(c)}`, 10, 60);
      const { locale } = c.get('sight');
      const account = await people.signUp(db, { email, password, again, terms: terms === 'on', locale });
      await mail('prove', account.email, locale);
      return enter(c, account, next);
    }, (problem) => pages.signUp(c.get('sight'), here(next, ''), problem, email));
  });
  app.post('/sign-out', async (c) => { await people.closeSession(db, c.get('key')); deleteCookie(c, SESSION, cookie); return c.redirect('/', 303); });
  app.get('/forgot', (c) => c.html(pages.forgot(c.get('sight'))));
  app.post('/forgot', (c) => attempt(c, async () => {
    const email = people.readEmail((await form(c)).email);
    limits.check(`forgot ${from(c)}`, 10, 60);
    limits.check(`forgot ${email}`, 4, 60);
    // The answer is the same, and as quick, whether the account exists or not.
    void mail('reset', email, c.get('sight').locale).catch((error) => log('reset not prepared', error));
    return c.html(pages.forgot(c.get('sight'), true));
  }, (problem) => pages.forgot(c.get('sight'), false, problem)));
  app.get('/reset', (c) => c.html(pages.reset({ ...c.get('sight'), path: '/forgot' }, c.req.query('k') ?? '')));
  app.post('/reset', async (c) => {
    const { key = '', password = '', again = '' } = await form(c);
    return attempt(c, async () => {
      limits.check(`reset ${from(c)}`, 20, 60);
      const id = await people.resetPassword(db, key, password, again);
      return enter(c, { id } as Account, undefined);
    }, (problem) => pages.reset({ ...c.get('sight'), path: '/forgot' }, key, problem));
  });
  app.get('/prove', (c) => attempt(c, async () => { await people.prove(db, c.req.query('k') ?? ''); return c.html(pages.message({ ...c.get('sight'), path: '/' }, WORDS[c.get('sight').locale].saved, WORDS[c.get('sight').locale].proved, '/account', WORDS[c.get('sight').locale].adminOut)); },
    (problem) => pages.message({ ...c.get('sight'), path: '/' }, WORDS[c.get('sight').locale].proof, WORDS[c.get('sight').locale].problems[problem], '/account/settings', WORDS[c.get('sight').locale].settings)));

  // From here, somebody is signed in.
  const signed = async (c: Context<Env>, next: () => Promise<void>) => {
    const { account, path } = c.get('sight');
    if (!account) return c.redirect(`/sign-in${c.req.method === 'GET' ? `?next=${encodeURIComponent(path)}` : ''}`, 303);
    await next();
  };
  for (const path of ['/connect', '/account', '/account/*', '/admin', '/admin/*']) app.use(path, signed);

  app.get('/connect', async (c) => {
    const id = c.req.query('r') ?? '';
    const asked = await door.question(db, id);
    const t = WORDS[c.get('sight').locale];
    return asked ? c.html(pages.consent(c.get('sight'), id, { ...asked, app: asked.client === APP })) : c.html(pages.message({ ...c.get('sight'), path: '/' }, t.allow, t.expiredAsk), 410);
  });
  app.post('/connect', async (c) => {
    const { r = '', answer } = await form(c);
    const app = (await door.question(db, r))?.client === APP;
    const back = await door.answer(db, c.get('sight').account!.id, r, answer === 'yes');
    // A browser does not always follow a move to an app by itself: the page has the button.
    const t = WORDS[c.get('sight').locale];
    if (!app) return c.redirect(back, 303);
    c.header('refresh', `0;url=${back}`);
    return c.html(pages.message({ ...c.get('sight'), path: '/' }, answer === 'yes' ? t.opened : t.refuse, t.openedText, back, t.openApp));
  });

  const mine = (c: Context<Env>) => c.get('sight').account!;
  app.get('/account', async (c) => c.html(pages.videos(c.get('sight'), await sheets(db, mine(c).id))));
  app.post('/account/videos', async (c) => { await forget(db, mine(c).id, (await form(c)).id ?? ''); return c.redirect('/account', 303); });
  app.get('/account/assistant', async (c) => c.html(pages.assistant(c.get('sight'), `${url}/mcp`, await door.connected(db, mine(c).id))));
  app.post('/account/disconnect', async (c) => { await door.disconnect(db, mine(c).id, (await form(c)).id ?? ''); return c.redirect('/account/assistant', 303); });
  app.get('/account/links', async (c) => c.html(pages.links(c.get('sight'), await links.mine(db, mine(c).id))));
  app.post('/account/links', async (c) => { await links.withdraw(db, mine(c).id, (await form(c)).id ?? ''); return c.redirect('/account/links', 303); });
  app.get('/account/settings', (c) => c.html(pages.settings({ ...c.get('sight'), path: '/account/settings' }, { saved: c.req.query('saved') === '1' })));
  const inSettings = (c: Context<Env>) => ({ ...c.get('sight'), path: '/account/settings' });
  app.post('/account/proof', async (c) => { limits.check(`proof ${mine(c).id}`, 4, 60); await mail('prove', mine(c).email, c.get('sight').locale); return c.redirect('/account/settings', 303); });
  app.post('/account/password', async (c) => {
    const { current = '', password = '', again = '' } = await form(c);
    return attempt(c, async () => { limits.check(`sign-in ${mine(c).email}`, 10, 15); await people.changePassword(db, mine(c), current, password, again, c.get('key')); return c.redirect('/account/settings?saved=1', 303); },
      (wrong) => pages.settings(inSettings(c), { wrong, at: 'password' }));
  });
  app.post('/account/erase', async (c) => {
    const password = (await form(c)).mine ?? '';
    return attempt(c, async () => { limits.check(`sign-in ${mine(c).email}`, 10, 15); await people.erase(db, mine(c), password); deleteCookie(c, SESSION, cookie); return c.redirect('/', 303); },
      (wrong) => pages.settings(inSettings(c), { wrong, at: 'erase' }));
  });

  // The administration is its own space; for anybody else it does not exist.
  for (const path of ['/admin', '/admin/*']) app.use(path, async (c, next) => (c.get('sight').admin ? next() : c.notFound()));
  app.get('/admin', async (c) => c.html(pages.overview(c.get('sight'), await administration.overview(db))));
  app.get('/admin/accounts', async (c) => { const q = c.req.query('q') ?? ''; return c.html(pages.accounts({ ...c.get('sight'), path: '/admin/accounts' }, await administration.accounts(db, q), q)); });
  app.post('/admin/accounts', async (c) => { const { id = '', on } = await form(c); await administration.suspend(db, mine(c), id, on === '1'); return c.redirect('/admin/accounts', 303); });
  app.get('/admin/links', async (c) => c.html(pages.allLinks(c.get('sight'), await administration.links(db))));
  app.post('/admin/links', async (c) => { await administration.removeLink(db, (await form(c)).id ?? ''); return c.redirect('/admin/links', 303); });
  app.get('/admin/signups', async (c) => c.html(pages.signups(c.get('sight'), await administration.signups(db))));
  app.post('/admin/signups', async (c) => { await administration.removeSignup(db, (await form(c)).email ?? ''); return c.redirect('/admin/signups', 303); });

  const talks = (c: Context) => /^\/(api|mcp|oauth|\.well-known|health)/.test(c.req.path);
  const unseen = (c: Context<Env>): pages.Sight => c.get('sight') ?? { locale: 'en', path: '/', account: null, admin: false };
  app.notFound((c) => (talks(c) ? c.json({ error: 'not_found' }, 404) : c.html(pages.message(unseen(c), WORDS[unseen(c).locale].notFound, ''), 404)));
  app.onError((error, c) => {
    if (error instanceof Closed) return c.json({ error: error.code }, 400);
    if (error instanceof Refused) return talks(c) ? c.json({ error: error.problem }, error.problem === 'often' ? 429 : 400) : c.html(pages.message(unseen(c), WORDS[unseen(c).locale].broken, WORDS[unseen(c).locale].problems[error.problem]), error.problem === 'often' ? 429 : 400);
    log(`${c.req.method} ${c.req.path}`, error);
    return talks(c) ? c.json({ error: 'unavailable' }, 500) : c.html(pages.message(unseen(c), WORDS[unseen(c).locale].broken, WORDS[unseen(c).locale].brokenText), 500);
  });
  return app;
}
export { listed };
