import { html, raw } from 'hono/html';
import { LEGAL, LEGAL_PAGES, type LegalName } from './legal.ts';
import { TERMS, type Account, type Locale, type Problem } from './accounts.ts';
import { FILMS, PHONES } from './administration.ts';
import type { Sheet } from './videos.ts';
import type { TemplateFile } from './links.ts';
import { WORDS } from './words.ts';

export type Html = ReturnType<typeof html>;
export interface Sight { locale: Locale; path: string; account: Account | null; admin: boolean }

const day = (at: Date | string, locale: Locale) => new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeZone: 'UTC' }).format(new Date(at));
const words = (sight: Sight) => WORDS[sight.locale];
const colon = (sight: Sight) => (sight.locale === 'fr' ? '\u00a0: ' : ': ');
const other = (locale: Locale): Locale => (locale === 'fr' ? 'en' : 'fr');

const languages = ({ locale, path }: Sight) => html`<nav class="langs" aria-label="${WORDS[locale].language}">${(['fr', 'en'] as const).map((one) =>
  html`<a href="/lang/${one}?to=${encodeURIComponent(path)}" lang="${one}" hreflang="${one}" ${one === locale ? raw('aria-current="true"') : ''}>${one.toUpperCase()}</a>`)}</nav>`;
const logo = (sight: Sight) => html`<a class="logo" href="${sight.account ? '/account' : '/'}"><img src="/public/cadro-icon.svg" alt="" width="28" height="28">Cadro</a>`;
const footer = ({ locale }: Sight) => html`<footer><p>Kete</p><a href="mailto:contact@kete.digital">contact@kete.digital</a>${LEGAL_PAGES.map((name) => html`<a href="/legal/${name}">${LEGAL[locale][name].title}</a>`)}</footer>`;

function document(sight: Sight, title: string, body: unknown, name = '') {
  return html`<!doctype html><html lang="${sight.locale}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="light dark"><title>${title} · Cadro</title><link rel="icon" href="/public/cadro-icon.svg"><link rel="stylesheet" href="/public/style.css"><script src="/public/page.js" defer></script></head><body class="${name}"><a class="skip" href="#main">${words(sight).skip}</a>${body}</body></html>`;
}

/** A page anybody can open. */
export const open = (sight: Sight, title: string, body: unknown, narrow = true) => document(sight, title,
  html`<header class="top">${logo(sight)}${languages(sight)}${sight.account ? html`<a class="btn" href="/account">${words(sight).adminOut}</a>` : html`<a class="btn" href="/sign-in">${words(sight).signIn}</a>`}</header><main id="main" class="${narrow ? 'narrow' : 'wide'}">${body}</main>${footer(sight)}`);

function framed(sight: Sight, title: string, places: [string, string][], foot: unknown, body: unknown) {
  return document(sight, title, html`<aside>${logo(sight)}<nav class="places">${places.map(([href, name]) => html`<a href="${href}" ${href === sight.path ? raw('aria-current="page"') : ''}>${name}</a>`)}</nav><div class="low">${foot}</div></aside><div class="room"><header class="bar">${languages(sight)}</header><main id="main"><h1>${title}</h1>${body}</main>${footer(sight)}</div>`, 'framed');
}
/** The account of a person; the administration has its own space, its door is at the bottom. */
export const own = (sight: Sight, title: string, body: unknown) => {
  const t = words(sight);
  return framed(sight, title, [['/account', t.videos], ['/account/assistant', t.assistants], ['/account/links', t.links], ['/account/settings', t.settings]],
    html`${sight.admin ? html`<a href="/admin">${t.admin}</a>` : ''}<form method="post" action="/sign-out"><button class="plain">${t.signOut}</button></form>`, body);
};
export const run = (sight: Sight, title: string, body: unknown) => {
  const t = words(sight);
  return framed(sight, title, [['/admin', t.overview], ['/admin/accounts', t.accounts], ['/admin/links', t.links], ['/admin/signups', t.signups]], html`<a href="/account">${t.adminOut}</a>`, body);
};

const field = (id: string, label: string, attributes: string, hint = '') => html`<div class="field"><label for="${id}">${label}</label><input id="${id}" name="${id}" ${raw(attributes)} ${hint ? raw(`aria-describedby="${id}-hint"`) : ''}>${hint ? html`<p class="hint" id="${id}-hint">${hint}</p>` : ''}</div>`;
const secretField = (sight: Sight, id: string, label: string, use: string, hint = '') => {
  const t = words(sight);
  return html`<div class="field"><label for="${id}">${label}</label><div class="secret"><input id="${id}" name="${id}" type="password" autocomplete="${use}" required maxlength="200" ${hint ? raw(`aria-describedby="${id}-hint"`) : ''}><button type="button" data-show="${t.show}" data-hide="${t.hide}" aria-controls="${id}">${t.show}</button></div>${hint ? html`<p class="hint" id="${id}-hint">${hint}</p>` : ''}</div>`;
};
const problem = (sight: Sight, one?: Problem) => (one ? html`<p class="problem" role="alert">${words(sight).problems[one]}</p>` : '');
const email = (sight: Sight, value = '') => html`<div class="field"><label for="email">${words(sight).email}</label><input id="email" name="email" type="email" autocomplete="email" required maxlength="254" value="${value}"></div>`;
const next = (to: string) => (to ? html`<input type="hidden" name="next" value="${to}">` : '');
const query = (to: string) => (to ? `?next=${encodeURIComponent(to)}` : '');

export const home = (sight: Sight, joined = false, wrong?: Problem) => {
  const t = words(sight);
  const pick = (name: string, title: string, keys: readonly string[], names: Record<string, string>) => html`<fieldset><legend>${title}</legend><div class="picks">${keys.map((key, i) => html`<label><input type="radio" name="${name}" value="${key}" ${i === 0 ? raw('checked') : ''}><span>${names[key]}</span></label>`)}</div></fieldset>`;
  return open(sight, t.tagline, html`<div class="pitch"><h1>${t.tagline}</h1><p class="lede">${t.lede}</p><ul class="facts">${t.facts.map(([name, text]) => html`<li><b>${name}</b><span>${text}</span></li>`)}</ul></div>
    <section class="card" id="join"><h2>${t.tryTitle}</h2>${joined ? html`<p role="status">${t.joined}</p>` : html`<p>${t.tryText}</p>${problem(sight, wrong)}<form method="post" action="/join">${email(sight)}${pick('phone', t.phone, PHONES, t.phones)}${pick('films', t.films, FILMS, t.filmsList)}<button class="btn main">${t.join}</button><p class="hint">${t.tryUse} <a href="/legal/privacy">${LEGAL[sight.locale].privacy.title}</a></p></form>`}</section>`, false);
};

export const signIn = (sight: Sight, to: string, wrong?: Problem, value = '') => {
  const t = words(sight);
  return open(sight, t.signIn, html`<h1>${t.signIn}</h1>${problem(sight, wrong)}<form method="post" action="/sign-in">${next(to)}${email(sight, value)}${secretField(sight, 'password', t.password, 'current-password')}<button class="btn main">${t.signIn}</button></form><p><a href="/forgot">${t.forgot}</a></p><p>${t.noAccount} <a href="/sign-up${query(to)}">${t.signUp}</a></p>`);
};
export const signUp = (sight: Sight, to: string, wrong?: Problem, value = '') => {
  const t = words(sight);
  const accept = t.terms('', '');
  return open(sight, t.signUp, html`<h1>${t.signUp}</h1><p>${t.signUpWhy}</p>${problem(sight, wrong)}<form method="post" action="/sign-up">${next(to)}${email(sight, value)}${secretField(sight, 'password', t.password, 'new-password', t.least)}${secretField(sight, 'again', t.again, 'new-password')}
    <label class="tick"><input type="checkbox" name="terms" required><span>${accept[0]}<a href="/legal/terms" target="_blank">${t.termsName}</a>${accept[2]}<a href="/legal/privacy" target="_blank">${t.privacyName}</a>${accept[4]}</span></label><button class="btn main">${t.signUp}</button></form><p>${t.haveAccount} <a href="/sign-in${query(to)}">${t.signIn}</a></p>`);
};
export const forgot = (sight: Sight, sent = false, wrong?: Problem) => {
  const t = words(sight);
  return open(sight, t.forgotTitle, html`<h1>${t.forgotTitle}</h1>${sent ? html`<p role="status">${t.sent}</p>` : html`<p>${t.forgotText}</p>${problem(sight, wrong)}<form method="post" action="/forgot">${email(sight)}<button class="btn main">${t.send}</button></form>`}<p><a href="/sign-in">${t.back}</a></p>`);
};
export const reset = (sight: Sight, key: string, wrong?: Problem) => {
  const t = words(sight);
  return open(sight, t.resetTitle, html`<h1>${t.resetTitle}</h1>${problem(sight, wrong)}${wrong === 'expired' ? html`<p><a href="/forgot">${t.send}</a></p>` : html`<form method="post" action="/reset"><input type="hidden" name="key" value="${key}">${secretField(sight, 'password', t.password, 'new-password', t.least)}${secretField(sight, 'again', t.again, 'new-password')}<button class="btn main">${t.save}</button></form>`}`);
};
/** One sentence, and where to go. */
export const message = (sight: Sight, title: string, text: string, to = '/', button = words(sight).home) => open(sight, title, html`<h1>${title}</h1>${text ? html`<p>${text}</p>` : ''}<p><a class="btn main" href="${to}">${button}</a></p>`);

export const consent = (sight: Sight, id: string, asked: { name: string; to: string; app: boolean }) => {
  const t = words(sight);
  return open(sight, t.allow, html`<h1>${asked.app ? t.linkApp : t.linkName(asked.name)}</h1>${asked.app ? html`<p>${t.linkAppText(sight.account!.email)}</p>` : html`<p>${sight.account!.email}</p><h2>${t.can}</h2><ul>${t.canList.map((one) => html`<li>${one}</li>`)}</ul><h2>${t.cannot}</h2><ul>${t.cannotList.map((one) => html`<li>${one}</li>`)}</ul><p class="hint">${t.linkTo(asked.to)}</p>`}
    <form method="post" action="/connect" class="two"><input type="hidden" name="r" value="${id}"><button class="btn" name="answer" value="no">${t.refuse}</button><button class="btn main" name="answer" value="yes">${t.allow}</button></form>`);
};

const total = (sheet: Sheet) => Math.round(sheet.sections.reduce((sum, one) => sum + one.seconds, 0));
export const videos = (sight: Sight, sheets: (Sheet & { waiting: boolean })[]) => {
  const t = words(sight);
  return own(sight, t.videos, html`<p>${t.videosText}</p>${sheets.length ? html`<ul class="list">${sheets.map((sheet) => html`<li><details><summary><b>${sheet.title}</b><span>${t.filmed(sheet.sections.filter((one) => one.filmed).length, sheet.sections.length)}, ${t.seconds(total(sheet))}</span>${sheet.waiting ? html`<em>${t.waiting}</em>` : ''}</summary>
    ${sheet.post ? html`<div class="post"><h3>${t.postTitle}</h3><p id="t-${sheet.id}">${sheet.post.title}</p><button type="button" class="btn small" data-copy="t-${sheet.id}" data-done="${t.copied}">${t.copy}</button><h3>${t.postText}</h3><p id="d-${sheet.id}">${sheet.post.description}</p><button type="button" class="btn small" data-copy="d-${sheet.id}" data-done="${t.copied}">${t.copy}</button></div>` : ''}
    <ol class="shots">${sheet.sections.map((one) => html`<li><b>${one.name}</b> <span class="mono">${t.seconds(Math.round(one.seconds))}</span>${one.script ? html`<p>${t.say}${colon(sight)}${one.script}</p>` : ''}${one.tip ? html`<p>${t.tip}${colon(sight)}${one.tip}</p>` : ''}${one.text ? html`<p>${t.onScreen}${colon(sight)}${one.text}</p>` : ''}</li>`)}</ol><form method="post" action="/account/videos"><input type="hidden" name="id" value="${sheet.id}"><button class="btn small">${t.withdraw}</button> <span class="hint">${t.forgetText}</span></form></details></li>`)}</ul>` : html`<p class="empty">${t.videosNone}</p>`}`);
};
export const assistant = (sight: Sight, url: string, all: { id: string; name: string; app: boolean; used_at: Date }[]) => {
  const t = words(sight);
  return own(sight, t.assistants, html`<p>${t.assistantsText}</p><ul class="logos" aria-label="${t.works}">${[['claude', 'Claude'], ['openai', 'ChatGPT'], ['mistralai', 'Mistral']].map(([file, name]) => html`<li><img src="/public/logos/${file}.svg" alt="" width="22" height="22">${name}</li>`)}<li><img src="/public/logos/modelcontextprotocol.svg" alt="" width="22" height="22">${t.works}</li></ul>
    <h2>${t.address}</h2><div class="copy"><code id="address">${url}</code><button type="button" class="btn main" data-copy="address" data-done="${t.copied}">${t.copy}</button></div><h2>${t.how}</h2><ol>${t.steps.map((one) => html`<li>${one}</li>`)}</ol><p class="hint">${t.paid}</p>
    <h2>${t.skill}</h2><p>${t.skillText}</p><p><a class="btn" href="/public/cadro-skill.zip" download>${t.skillGet}</a></p><p class="hint">${t.skillHow}</p>
    <h2>${t.connected}</h2>${all.length ? html`<ul class="rows">${all.map((one) => html`<li><div><b>${one.app ? t.thisPhone : one.name}</b><span>${t.used(day(one.used_at, sight.locale))}</span></div><form method="post" action="/account/disconnect"><input type="hidden" name="id" value="${one.id}"><button class="btn">${t.disconnect}</button></form></li>`)}</ul>` : html`<p class="empty">${t.connectedNone}</p>`}`);
};
const nameOf = (file: TemplateFile, locale: Locale) => file.template.name[locale] || file.template.name[other(locale)];
export const links = (sight: Sight, all: { id: string; template: TemplateFile; opened: number; created_at: Date }[]) => {
  const t = words(sight);
  return own(sight, t.links, html`<p>${t.linksText}</p>${all.length ? html`<ul class="rows">${all.map((one) => html`<li><div><b><a href="/t/${one.id}">${nameOf(one.template, sight.locale)}</a></b><span>${t.since} ${day(one.created_at, sight.locale)}. ${t.openedTimes(one.opened)}</span></div><form method="post" action="/account/links"><input type="hidden" name="id" value="${one.id}"><button class="btn">${t.withdraw}</button></form></li>`)}</ul>` : html`<p class="empty">${t.linksNone}</p>`}`);
};
export const settings = (sight: Sight, said?: { wrong?: Problem; saved?: boolean; at?: 'password' | 'erase' }) => {
  const t = words(sight);
  const wrong = (at: string) => (said?.at === at ? problem(sight, said.wrong) : '');
  return own(sight, t.settings, html`${said?.saved ? html`<p class="done" role="status">${t.saved}</p>` : ''}<p>${sight.account!.email}</p>${sight.account!.proved_at ? html`<p class="hint">${t.proved}</p>` : html`<section><h2>${t.proof}</h2><p>${t.proofText}</p><form method="post" action="/account/proof"><button class="btn">${t.proofAgain}</button></form></section>`}
    <section id="password-part"><h2>${t.changePassword}</h2>${wrong('password')}<form method="post" action="/account/password">${secretField(sight, 'current', t.current, 'current-password')}${secretField(sight, 'password', t.password, 'new-password', t.least)}${secretField(sight, 'again', t.again, 'new-password')}<button class="btn main">${t.save}</button></form></section>
    <section id="erase-part"><h2>${t.erase}</h2><p>${t.eraseText}</p>${wrong('erase')}<form method="post" action="/account/erase">${secretField(sight, 'mine', t.current, 'current-password')}<button class="btn bad">${t.eraseDo}</button></form></section>`);
};

export const template = (sight: Sight, file: TemplateFile, to: string) => {
  const t = words(sight);
  const say = (one?: { fr: string; en: string }) => (one ? one[sight.locale] || one[other(sight.locale)] : '');
  const { steps } = file.template;
  return open(sight, nameOf(file, sight.locale), html`<p class="hint">${t.template}</p><h1>${nameOf(file, sight.locale)}</h1><p>${t.templateSteps(steps.length, steps.reduce((sum, one) => sum + one.seconds, 0))}</p><p><a class="btn main" href="${to}">${t.templateOpen}</a></p><p class="hint">${t.templateText}</p>
    <ol class="shots">${steps.map((one) => html`<li><b>${say(one.name)}</b> <span class="mono">${t.seconds(one.seconds)}</span>${say(one.tip) ? html`<p>${say(one.tip)}</p>` : ''}${say(one.script) ? html`<p>${t.say}${colon(sight)}${say(one.script)}</p>` : ''}</li>`)}</ol>`);
};
export const legal = (sight: Sight, name: LegalName) => {
  const page = LEGAL[sight.locale][name];
  return open(sight, page.title, html`<h1>${page.title}</h1><p class="hint">${day(TERMS, sight.locale)}</p>${page.parts.map(([title, text]) => html`<h2>${title}</h2>${text.split('\n').map((line) => html`<p>${line}</p>`)}`)}`);
};

export const overview = (sight: Sight, counts: Record<string, number>) => {
  const t = words(sight);
  return run(sight, t.overview, html`<dl class="counts">${Object.entries(t.counts).map(([key, name]) => html`<div><dt>${name}</dt><dd>${counts[key]}</dd></div>`)}</dl><p class="hint">${t.adminNote}</p>`);
};
const act = (action: string, name: string, value: string, label: string, extra: unknown = '') => html`<form method="post" action="${action}"><input type="hidden" name="${name}" value="${value}">${extra}<button class="btn">${label}</button></form>`;
export const accounts = (sight: Sight, all: { id: string; email: string; created_at: Date; seen_at: Date; suspended_at: Date | null; videos: number; links: number }[], search: string) => {
  const t = words(sight);
  return run(sight, t.accounts, html`<form method="get" class="search"><label for="q">${t.search}</label><input id="q" name="q" type="search" value="${search}"></form>${all.length ? html`<ul class="rows">${all.map((one) => html`<li><div><b>${one.email}</b><span>${t.since} ${day(one.created_at, sight.locale)}. ${t.seen} ${day(one.seen_at, sight.locale)}. ${t.videos}${colon(sight)}${one.videos}. ${t.links}${colon(sight)}${one.links}.</span>${one.suspended_at ? html`<em>${t.suspended}</em>` : ''}</div>${one.id === sight.account!.id ? '' : act('/admin/accounts', 'id', one.id, one.suspended_at ? t.resume : t.suspend, html`<input type="hidden" name="on" value="${one.suspended_at ? '' : '1'}">`)}</li>`)}</ul>` : html`<p class="empty">${t.none}</p>`}`);
};
export const allLinks = (sight: Sight, all: any[]) => {
  const t = words(sight);
  return run(sight, t.links, all.length ? html`<ul class="rows">${all.map((one) => html`<li><div><b><a href="/t/${one.id}">${nameOf(one.template, sight.locale)}</a></b><span>${one.email}. ${day(one.created_at, sight.locale)}. ${t.openedTimes(one.opened)}</span></div>${act('/admin/links', 'id', one.id, t.remove)}</li>`)}</ul>` : html`<p class="empty">${t.none}</p>`);
};
export const signups = (sight: Sight, all: { email: string; phone: string; films: string; created_at: Date }[]) => {
  const t = words(sight);
  return run(sight, t.signups, all.length ? html`<ul class="rows">${all.map((one) => html`<li><div><b>${one.email}</b><span>${t.phones[one.phone as 'both']}. ${t.filmsList[one.films as 'other']}. ${day(one.created_at, sight.locale)}</span></div>${act('/admin/signups', 'email', one.email, t.remove)}</li>`)}</ul>` : html`<p class="empty">${t.none}</p>`);
};
