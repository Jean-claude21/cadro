import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';
import { build } from '../src/app.ts';
import { open, type Db } from '../src/db.ts';
import type { Mail } from '../src/mail.ts';
import { challengeOf } from '../src/secrets.ts';
import { TRANSITIONS } from '../src/videos.ts';
import { readFileSync } from 'node:fs';

const URL_ = 'http://cadro.test';
let db: Db;
let asked = 0;
const mails: Mail[] = [];
let app: ReturnType<typeof build>;

before(async () => {
  const base = await open(process.env.DATABASE_URL ?? 'memory');
  db = { ...base, run: (account, work) => { asked++; return base.run(account, work); } };
  app = build({ db, url: URL_, post: async (mail) => { mails.push(mail); }, admins: ['boss@example.com'], version: 't', scheme: 'digital.kete.cadro.debug' });
});
after(() => db.close());

let one = 0;
/** A browser that keeps its cookies. */
function browser(locale = 'en') {
  const jar = new Map<string, string>();
  const address = `10.0.0.${++one}`;
  const go = async (path: string, form?: Record<string, string>, headers: Record<string, string> = {}) => {
    const answer = await app.request(URL_ + path, {
      method: form ? 'POST' : 'GET', body: form && new URLSearchParams(form),
      headers: { origin: URL_, 'accept-language': locale, 'x-forwarded-for': address, cookie: [...jar].map(([k, v]) => `${k}=${v}`).join('; '), ...headers },
    });
    for (const line of answer.headers.getSetCookie()) { const [name, value] = line.split(';')[0]!.split('=') as [string, string]; if (value) jar.set(name, value); else jar.delete(name); }
    return { status: answer.status, to: answer.headers.get('location'), text: await answer.text(), headers: answer.headers };
  };
  return { go, jar };
}
const PASSWORD = 'a good password';
async function person(email: string) {
  const b = browser();
  const made = await b.go('/sign-up', { email, password: PASSWORD, again: PASSWORD, terms: 'on' });
  assert.equal(made.status, 303);
  return b;
}
const post = (path: string, body: unknown, token?: string) => app.request(URL_ + path, { method: 'POST', headers: { 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}) }, body: JSON.stringify(body) });
/** Walks through the whole consent, as the app or an assistant does. */
async function connect(b: ReturnType<typeof browser>, client = 'cadro-app', redirect = 'digital.kete.cadro.debug://back') {
  const verifier = 'v'.repeat(50);
  const ask = await b.go(`/oauth/authorize?${new URLSearchParams({ response_type: 'code', client_id: client, redirect_uri: redirect, code_challenge: challengeOf(verifier), code_challenge_method: 'S256', state: 'xyz' })}`);
  const page = await b.go(ask.to!);
  assert.equal(page.status, 200);
  const said = await b.go('/connect', { r: new URL(ask.to!, URL_).searchParams.get('r')!, answer: 'yes' });
  const back = said.to ?? said.headers.get('refresh')!.slice(6);
  const params = new URLSearchParams(back.split('?')[1]);
  assert.equal(params.get('state'), 'xyz');
  const form = { grant_type: 'authorization_code', code: params.get('code')!, client_id: client, redirect_uri: redirect, code_verifier: verifier };
  const tokens = await (await post('/oauth/token', form)).json() as any;
  assert.ok(tokens.access_token);
  // A code opens once.
  assert.equal((await post('/oauth/token', form)).status, 400);
  return { ...tokens, page: page.text };
}
async function assistant(b: ReturnType<typeof browser>, name = 'Helper') {
  const client = await (await post('/oauth/register', { client_name: name, redirect_uris: ['https://helper.example/back'] })).json() as any;
  const tokens = await connect(b, client.client_id, 'https://helper.example/back');
  const use = async (tool: string, input: unknown = {}) => {
    const answer = await (await post('/mcp', { jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name: tool, arguments: input } }, tokens.access_token)).json() as any;
    return { text: answer.result.content[0].text as string, wrong: answer.result.isError as boolean };
  };
  return { ...tokens, use };
}
const sheet = (id: string, title = 'My video') => ({ id, title, sections: [{ id: 's1', name: 'Open', seconds: 4, filmed: true }, { id: 's2', name: 'Close', seconds: 5 }] });

test('being alive never wakes the base', async () => {
  const before = asked;
  assert.equal((await app.request(`${URL_}/health`)).status, 200);
  assert.equal(asked, before);
  assert.equal((await app.request(`${URL_}/health/db`)).status, 200);
  assert.equal(asked, before + 1);
});

test('an account asks for the terms, the password twice, and says why it refuses', async () => {
  const b = browser('fr');
  const page = await b.go('/sign-up');
  for (const part of ['name="terms"', 'name="again"', 'Afficher', '/legal/terms', '/legal/privacy', 'lang="fr"']) assert.ok(page.text.includes(part), part);
  const form = { email: 'Ada@Example.com', password: PASSWORD, again: PASSWORD, terms: 'on' };
  assert.match((await b.go('/sign-up', { ...form, email: 'ada' })).text, /pas valide/);
  assert.match((await b.go('/sign-up', { ...form, password: 'short', again: 'short' })).text, /10 caractères/);
  assert.match((await b.go('/sign-up', { ...form, again: 'another one!' })).text, /pas les mêmes/);
  const { terms, ...without } = form;
  assert.match((await b.go('/sign-up', without)).text, /Coche la case/);
  assert.equal((await b.go('/sign-up', form)).status, 303);
  assert.match((await b.go('/account')).text, /<h1>Vidéos/);
  const [kept] = await db.run(null, (query) => query('select * from accounts where email = $1', ['ada@example.com']));
  assert.ok(kept!.terms_at && kept!.terms_version && !kept!.password.includes(PASSWORD));
  assert.match((await browser('fr').go('/sign-up', form)).text, /existe déjà/);
});

test('a form sent from elsewhere does nothing', async () => {
  // With no-referrer a real browser sends "Origin: null" from our own pages too.
  assert.equal((await browser().go('/sign-up')).headers.get('referrer-policy'), 'same-origin');
  const b = await person('csrf@example.com');
  assert.equal((await b.go('/account/erase', { mine: PASSWORD }, { origin: 'https://evil.example' })).status, 403);
  assert.equal((await b.go('/sign-in?next=//evil.example')).to, '/account');
});

test('a forgotten password: one hour, once, and everything opened before is closed', async () => {
  const old = await person('lost@example.com');
  const phone = await connect(old);
  const b = browser();
  const known = await b.go('/forgot', { email: 'lost@example.com' });
  const unknown = await b.go('/forgot', { email: 'nobody@example.com' });
  assert.equal(known.text, unknown.text);
  await new Promise((done) => setTimeout(done, 100));
  const letter = mails.filter((mail) => mail.to === 'lost@example.com').at(-1)!;
  assert.ok(!mails.some((mail) => mail.to === 'nobody@example.com'));
  const key = /reset\?k=(\S+)/.exec(letter.text)![1]!;
  assert.equal((await b.go('/reset', { key, password: 'a new password', again: 'a new password' })).status, 303);
  assert.equal((await b.go('/reset', { key, password: 'a third password', again: 'a third password' })).status, 400);
  assert.equal((await old.go('/account')).to?.startsWith('/sign-in'), true);
  assert.equal((await post('/api/exchange', {}, phone.access_token)).status, 401);
  assert.equal((await browser().go('/sign-in', { email: 'lost@example.com', password: PASSWORD })).status, 400);
  assert.equal((await browser().go('/sign-in', { email: 'lost@example.com', password: 'a new password' })).status, 303);
});

test('too many tries are slowed down', async () => {
  const b = browser();
  let last = 0;
  for (let i = 0; i < 11; i++) last = (await b.go('/sign-in', { email: 'guess@example.com', password: `guess number ${i}` })).status;
  assert.equal(last, 429);
});

test('from the phone to the assistant and back', async () => {
  const b = await person('film@example.com');
  const phone = await connect(b);
  const helper = await assistant(b);
  assert.match(helper.page, /Connect Helper to Cadro/);
  const exchange = async (body: unknown) => (await (await post('/api/exchange', body, phone.access_token)).json()) as any;

  // Whatever else is sent, only words are kept.
  const sneaky = { ...sheet('v1'), file: '/data/secret.mp4', sections: [{ id: 's1', name: 'Open', seconds: 4, filmed: true, takes: [{ file: '/x.mp4' }] }, { id: 's2', name: 'Close', seconds: 5 }] };
  await exchange({ videos: [sneaky] });
  const [row] = await db.run(null, (query) => query("select sheet::text as t from videos where id = 'v1'"));
  assert.ok(!/mp4|takes|file/.test(row!.t));

  assert.deepEqual(JSON.parse((await helper.use('list_videos')).text).map((one: any) => [one.title, one.filmed, one.seconds]), [['My video', 1, 9]]);
  const made = await helper.use('create_video', { title: 'Workshop', sections: [{ name: 'Door', seconds: 3, script: 'Welcome' }, { name: 'Bench', tip: 'Come close' }] });
  assert.equal(made.wrong, false);
  const id = /id (\S+)\. /.exec(made.text)![1]!;
  await helper.use('change_video', { id: 'v1', sections: [{ id: 's1', name: 'Opening', seconds: 20 }], add: [{ after: 's1', name: 'Middle' }] });
  await helper.use('write_post', { id: 'v1', title: 'Look', description: 'A line\nanother' });
  await helper.use('add_idea', { text: 'The garden' });
  // The assistant sees its own changes at once; a filmed section keeps its real length.
  const seen = JSON.parse((await helper.use('read_video', { id: 'v1' })).text);
  assert.deepEqual(seen.sections.map((one: any) => [one.name, one.seconds]), [['Opening', 4], ['Middle', 5], ['Close', 5]]);
  assert.equal(seen.post.title, 'Look');
  assert.equal(JSON.parse((await helper.use('read_video', { id })).text).sections[0].script, 'Welcome');

  const { changes, email } = await exchange({});
  assert.equal(email, 'film@example.com');
  assert.deepEqual(changes.map((one: any) => [one.kind, one.author]), [['create', 'Helper'], ['change', 'Helper'], ['post', 'Helper'], ['idea', 'Helper']]);
  assert.equal(changes[0].sheet.id, id);
  // Lost on the way: the same ones come again until the phone says it took them.
  assert.equal((await exchange({})).changes.length, 4);
  const taken = changes.map((one: any) => one.id);
  assert.equal((await exchange({ videos: [changes[0].sheet, { ...sheet('v1'), title: 'Taken' }], taken })).changes.length, 0);
  assert.equal(JSON.parse((await helper.use('read_video', { id: 'v1' })).text).title, 'Taken');
  await exchange({ gone: ['v1'] });
  assert.equal((await helper.use('read_video', { id: 'v1' })).wrong, true);

  assert.match((await helper.use('change_video', { id, sections: [{ id: 'lost', name: 'x' }] })).text, /No section lost/);
  assert.match((await helper.use('create_video', { title: 'x', sections: [] })).text, /not understood/);
  assert.equal((await helper.use('delete_video', { id })).wrong, true);

  // Each key opens its own door only.
  assert.equal((await post('/mcp', { jsonrpc: '2.0', id: 1, method: 'tools/list' }, phone.access_token)).status, 401);
  assert.equal((await post('/api/exchange', {}, helper.access_token)).status, 401);
  const list = await b.go('/account/assistant');
  const grant = new RegExp('<b>Helper</b>.*?name="id" value="([^"]+)"', 's').exec(list.text)![1]!;
  await b.go('/account/disconnect', { id: grant });
  assert.equal((await post('/mcp', { jsonrpc: '2.0', id: 1, method: 'tools/list' }, helper.access_token)).status, 401);
  assert.equal((await post('/oauth/token', { grant_type: 'refresh_token', refresh_token: helper.refresh_token, client_id: 'x' })).status, 400);
});

test('an assistant dresses videos and prepares a series', async () => {
  const b = await person('series@example.com');
  const phone = await connect(b);
  const helper = await assistant(b);
  const exchange = async (body: unknown) => (await (await post('/api/exchange', body, phone.access_token)).json()) as any;
  await exchange({ videos: [sheet('look')] });
  // A phone that does not know looks never receives one.
  assert.match((await helper.use('dress_videos', { ids: ['look'], transition: 'FADE' })).text, /^No phone .* updated/);
  assert.equal(JSON.parse((await helper.use('list_looks')).text).brands, null);
  await exchange({ videos: [{ ...sheet('look'), transition: 'CUT', logo: '/x.png' }], brands: ['Atelier Nord'] });
  assert.deepEqual(JSON.parse((await helper.use('list_looks')).text).brands, ['Atelier Nord']);
  assert.match((await helper.use('dress_videos', { ids: ['look'], transition: 'star' })).text, /No transition "star".*CUT, FADE/);
  assert.match((await helper.use('dress_videos', { ids: ['look'], brand: 'Else' })).text, /No brand "Else".*Atelier Nord/);
  assert.match((await helper.use('dress_videos', { ids: ['nope'], transition: 'FADE' })).text, /No video/);
  assert.match((await helper.use('dress_videos', { ids: ['look'], passages: [{ section: 'zz', transition: 'FADE' }] })).text, /No section zz/);
  assert.equal((await exchange({})).changes.length, 0);
  assert.equal((await helper.use('dress_videos', { ids: ['look'], transition: 'crossfade', format: 'HORIZONTAL', brand: 'atelier nord', passages: [{ section: 's2', transition: 'WHIP' }] })).wrong, false);
  const seen = JSON.parse((await helper.use('read_video', { id: 'look' })).text);
  assert.deepEqual([seen.transition, seen.format, seen.brand, seen.sections.map((one: any) => one.transition)], ['CROSSFADE', 'HORIZONTAL', 'Atelier Nord', [undefined, 'WHIP']]);

  const made = await helper.use('create_series', { name: 'Team', names: ['Ada', 'Lin', 'ada'], sections: [{ name: '[name] at work', script: 'I am [ Name ]' }, { name: 'Tools' }] });
  assert.match(made.text, /2 videos/);
  const { changes } = await exchange({});
  assert.deepEqual(changes.map((one: any) => one.kind), ['look', 'create', 'create']);
  const [, one, two] = changes;
  // The same name twice, whatever its capitals, makes one video.
  assert.deepEqual([one.sheet.title, two.sheet.title, two.sheet.sections[0].script], ['Ada', 'Lin', 'I am Lin']);
  assert.equal(one.sheet.series.id, two.sheet.series.id);
  assert.notEqual(one.sheet.sections[0].id, two.sheet.sections[0].id);
  assert.match((await helper.use('create_series', { name: 'Again', names: ['Kim'], like: 'look' })).text, /1 videos/);
  assert.match((await helper.use('create_series', { name: 'Both', names: ['x'] })).text, /either sections or like/);

  const other = await assistant(await person('elsewhere@example.com'));
  assert.equal(JSON.parse((await other.use('list_looks')).text).brands, null);
});

test('the assistant and the phone know the same transitions', () => {
  const phone = readFileSync(new URL('../../../packages/domain/src/main/kotlin/digital/kete/cadro/domain/Motion.kt', import.meta.url), 'utf8');
  assert.deepEqual([...phone.matchAll(/^    ([A-Z]+)\(Family\./gm)].map((one) => one[1]), [...TRANSITIONS]);
});

test('the method can be downloaded', async () => {
  const answer = await app.request(`${URL_}/public/cadro-skill.zip`);
  const file = Buffer.from(await answer.arrayBuffer());
  assert.equal(answer.headers.get('content-type'), 'application/zip');
  assert.equal(file.subarray(0, 4).toString('latin1'), 'PK\x03\x04');
  assert.ok(file.includes('cadro/SKILL.md') && file.includes('name: cadro'));
});

test('an assistant finds its way in, and a strange one goes nowhere', async () => {
  const closed = await post('/mcp', {});
  assert.equal(closed.status, 401);
  assert.match(closed.headers.get('www-authenticate')!, /oauth-protected-resource/);
  const found = await (await app.request(`${URL_}/.well-known/oauth-authorization-server`)).json() as any;
  assert.deepEqual(found.code_challenge_methods_supported, ['S256']);
  assert.equal((await post('/oauth/register', { redirect_uris: ['javascript:alert(1)'] })).status, 400);
  assert.equal((await post('/oauth/register', { redirect_uris: ['http://evil.example/'] })).status, 400);
  const b = browser();
  const bad = await b.go(`/oauth/authorize?${new URLSearchParams({ response_type: 'code', client_id: 'cadro-app', redirect_uri: 'https://evil.example', code_challenge: 'c'.repeat(43), code_challenge_method: 'S256' })}`);
  assert.equal(bad.status, 400); assert.equal(bad.to, null);
});

test('a phone that lost an answer keeps its access', async () => {
  const phone = await connect(await person('renew@example.com'));
  const renew = (refresh_token: string) => post('/oauth/token', { grant_type: 'refresh_token', refresh_token, client_id: 'cadro-app' });
  assert.equal((await renew(phone.refresh_token)).status, 200);
  assert.equal((await renew(phone.refresh_token)).status, 200);
  assert.equal((await renew(phone.refresh_token)).status, 400);
});

test('nobody reads or changes what belongs to somebody else', async () => {
  const [a, b] = [await person('a@example.com'), await person('b@example.com')];
  const [phoneA, helperB, phoneB] = [await connect(a), await assistant(b), await connect(b)];
  await post('/api/exchange', { videos: [sheet('same', 'Of A')] }, phoneA.access_token);
  const template = { cadro: 1, template: { id: 't', name: { fr: 'Mien', en: 'Mine' }, steps: [{ name: { en: 'One' }, seconds: 3 }] } };
  const link = ((await (await post('/api/links', template, phoneA.access_token)).json()) as any).url.split('/t/')[1];
  assert.deepEqual(JSON.parse((await helperB.use('list_videos')).text), []);
  assert.equal((await helperB.use('read_video', { id: 'same' })).wrong, true);
  assert.equal((await helperB.use('change_video', { id: 'same', title: 'Taken' })).wrong, true);
  await post('/api/exchange', { videos: [sheet('same', 'Of B')], gone: ['same'] }, phoneB.access_token);
  await post('/api/exchange', { gone: ['same'] }, phoneB.access_token);
  await b.go('/account/links', { id: link });
  await b.go('/account/videos', { id: 'same' });
  assert.match((await a.go('/account')).text, /Of A/);
  assert.equal((await app.request(`${URL_}/api/links/${link}`)).status, 200);
  // The base itself refuses, even if a query forgot to ask.
  const ids = await db.run(null, (query) => query<{ id: string }>("select id from accounts where email in ('a@example.com', 'b@example.com') order by email"));
  assert.equal((await db.run(ids[1]!.id, (query) => query('select * from videos'))).length, 0);
  await assert.rejects(db.run(ids[1]!.id, (query) => query("insert into videos (account_id, id, sheet) values ($1, 'x', '{}')", [ids[0]!.id])));
  await assert.rejects(db.run(ids[1]!.id, (query) => query('select * from accounts')));
  // Its owner forgets a video from the account: the assistant no longer sees it.
  await a.go('/account/videos', { id: 'same' });
  assert.doesNotMatch((await a.go('/account')).text, /Of A/);
});

test('a template goes by a link, without an account, until it is withdrawn', async () => {
  const b = await person('share@example.com');
  const phone = await connect(b);
  const template = { cadro: 1, template: { id: 't', name: { fr: 'Atelier <b>', en: '' }, steps: [{ name: { fr: 'Porte', en: '' }, seconds: 3 }], look: { transition: 'ZOOM', format: 'HORIZONTAL', tint: 255, brandId: 'secret-brand', music: { file: '/secret.mp3' } }, file: '/secret.mp4' } };
  const { url } = await (await post('/api/links', template, phone.access_token)).json() as any;
  const path = new URL(url).pathname;
  const page = await browser().go(path);
  assert.ok(page.text.includes('Atelier &lt;b&gt;') && page.text.includes('digital.kete.cadro.debug://template/') && !page.text.includes('share@example.com'));
  const file = await app.request(`${URL_}/api/links/${path.slice(3)}`);
  const shared = await file.text();
  assert.ok(!shared.includes('secret'));
  assert.deepEqual(JSON.parse(shared).template.look, { transition: 'ZOOM', format: 'HORIZONTAL', tint: 255 });
  assert.match((await b.go('/account/links')).text, /Opened once/);
  await b.go('/account/links', { id: path.slice(3) });
  assert.equal((await browser().go(path)).status, 404);
  assert.equal((await post('/api/links', { cadro: 1, template: {} }, phone.access_token)).status, 400);
  assert.equal((await post('/api/links', template)).status, 401);
});

test('deleting the account erases everything', async () => {
  const b = await person('gone@example.com');
  const phone = await connect(b);
  await post('/api/exchange', { videos: [sheet('g1')] }, phone.access_token);
  const [me] = await db.run(null, (query) => query("select id from accounts where email = 'gone@example.com'"));
  assert.match((await b.go('/account/erase', { mine: 'wrong password' })).text, /Wrong e-mail or password/);
  assert.equal((await b.go('/account/erase', { mine: PASSWORD })).status, 303);
  for (const table of ['videos', 'changes', 'links', 'sessions', 'grants', 'letters']) assert.equal((await db.run(null, (query) => query(`select 1 from ${table} where account_id = $1`, [me!.id]))).length, 0, table);
  assert.equal((await post('/api/exchange', {}, phone.access_token)).status, 401);
});

test('the administration exists only for its owner, once the address is proved', async () => {
  const stranger = await person('curious@example.com');
  assert.equal((await stranger.go('/admin')).status, 404);
  assert.ok(!(await stranger.go('/account')).text.includes('href="/admin"'));
  const boss = await person('boss@example.com');
  assert.equal((await boss.go('/admin')).status, 404);
  const key = /prove\?k=(\S+)/.exec(mails.filter((mail) => mail.to === 'boss@example.com').at(-1)!.text)![1]!;
  await boss.go(`/prove?k=${key}`);
  assert.ok((await boss.go('/account')).text.includes('href="/admin"'));
  const phone = await connect(stranger);
  await post('/api/exchange', { videos: [sheet('hidden', 'Private words')] }, phone.access_token);
  await browser().go('/join', { email: 'try@example.com', phone: 'iphone', films: 'shop' });
  assert.match((await boss.go('/admin/signups')).text, /try@example\.com/);
  const list = (await boss.go('/admin/accounts?q=curious')).text;
  assert.ok(list.includes('curious@example.com') && !list.includes('film@example.com'));
  for (const path of ['/admin', '/admin/accounts', '/admin/links', '/admin/signups']) assert.ok(!(await boss.go(path)).text.includes('Private words'));
  const id = /name="id" value="([^"]+)"/.exec(list)![1]!;
  assert.equal((await stranger.go('/admin/accounts', { id, on: '1' })).status, 404);
  await boss.go('/admin/accounts', { id, on: '1' });
  assert.equal((await post('/api/exchange', {}, phone.access_token)).status, 401);
  assert.match((await browser().go('/sign-in', { email: 'curious@example.com', password: PASSWORD })).text, /suspended/);
  await boss.go('/admin/accounts', { id, on: '' });
  assert.equal((await browser().go('/sign-in', { email: 'curious@example.com', password: PASSWORD })).status, 303);
});

test('every public page speaks both languages and leads to the legal pages', async () => {
  for (const path of ['/', '/sign-in', '/sign-up', '/forgot', '/reset?k=x', '/legal/notice', '/legal/terms', '/legal/privacy', '/legal/cookies', '/nowhere', '/t/unknown1']) {
    const b = browser();
    const english = (await b.go(path)).text;
    assert.ok(english.includes('lang="en"') && english.includes('/legal/privacy') && english.includes('/lang/fr'), path);
    await b.go('/lang/fr?to=/');
    const french = (await b.go(path)).text;
    assert.ok(french.includes('<html lang="fr">') && french.includes('Mentions légales'), path);
    for (const missing of ['undefined', '[object']) assert.ok(!french.includes(missing) && !english.includes(missing), `${path} ${missing}`);
  }
});
