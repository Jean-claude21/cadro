let view = 'board', at = 'open', timers = [];
const $ = s => document.querySelector(s), byId = id => SCREENS.find(s => s.id === id);
const params = new URLSearchParams(location.search), only = params.get('stage');
const phone = s => `<div class="phone">${s.r()}</div>`;
const load = s => { scene(s.s); if (s.pre) s.pre(); };
const top_ = () => { $('#top').innerHTML = `<strong>${logo(26)}Cadro<span>première version Android, ${SCREENS.length} écrans</span></strong>
  <div class="seg"><button data-view="board" aria-pressed="${view === 'board'}">Tous les écrans</button><button data-view="play" aria-pressed="${view === 'play'}">Parcourir</button></div>
  <div class="seg"><button data-theme="light" aria-pressed="${theme === 'light'}">Clair</button><button data-theme="dark" aria-pressed="${theme === 'dark'}">Sombre</button></div>
  <div class="seg"><button data-lang="fr" aria-pressed="${lang === 'fr'}">FR</button><button data-lang="en" aria-pressed="${lang === 'en'}">EN</button></div>`; };
function draw() {
  timers.forEach(clearTimeout); timers = [];
  document.documentElement.lang = lang; document.body.className = theme; top_();
  if (view === 'board') {
    $('#main').innerHTML = STAGES.filter(g => !only || g.id === only).map(g => `<section class="stage" id="${g.id}"><h2>${g.t}</h2><p>${fix(g.d)}</p><div class="grid">${g.screens.map(s => { load(s); return `<figure id="f-${s.id}">${phone(s)}<figcaption><b>${s.t}</b>${fix(s.n)}<br><button data-open="${s.id}">Parcourir d’ici</button></figcaption></figure>`; }).join('')}</div></section>`).join('');
    return;
  }
  const s = byId(at), body = $('.play .body'), y = body && draw.last === at ? body.scrollTop : 0, say_ = s.voice ? s.voice() : [];
  $('#main').innerHTML = `<div class="play">${phone(s)}<aside class="side"><h2>${s.t}</h2><p>${fix(s.n)}</p>${say_.length ? `<b>Simuler la voix</b><div class="voice">${say_.map(([w, go]) => `<button class="btn pri" data-go="${go}">${I('mic', 18)}${w}</button>`).join('')}</div>` : ''}<label><b>Aller à un écran</b><select class="jump">${STAGES.map(g => `<optgroup label="${g.t}">${g.screens.map(x => `<option value="${x.id}" ${x.id === at ? 'selected' : ''}>${x.t}</option>`).join('')}</optgroup>`).join('')}</select></label></aside></div>`;
  if (y) $('.play .body').scrollTop = y;
  draw.last = at;
  if (at === 'open') timers.push(setTimeout(() => go('welcome'), 1200));
  if (at === 'count') tick('[data-count]', 3, () => go('rec'));
  if (at === 'rec') tick('[data-rec]', cur().d, () => go('kept'));
  if (at === 'over') grow();
  if (at === 'narrate' && !ui.hold) timers.push(setTimeout(() => { ui.at = (ui.at ?? 5) + 1; if (ui.at >= total(1)) go('voicekept'); else draw(); }, 1000));
  if (at === 'exporting') timers.push(setTimeout(() => go('done'), 3000));
}
function tick(q_, n, end) { $(q_).textContent = n; timers.push(setTimeout(() => (n > 1 ? tick(q_, n - 1, end) : end()), 1000)); }
function grow() { timers.push(setTimeout(() => { cur().over++; $('[data-over]').textContent = '+' + cur().over; grow(); }, 1000)); }

// Moves between screens. A few names are actions that change the video first.
function go(id) {
  const film = d => { if (v.i < 0 || cur().filmed) addSec(d || ui.pick); else if (d) cur().d = d; return 'count'; };
  const toNext = () => { v.i = nextSec(); return v.i < 0 && v.tpl ? 'video' : 'ready'; };
  if (id === 'blank') { v = blank(); id = 'access'; }
  if (id === 'use') { v = fromTemplate(ui.tk, ui.full); id = 'video'; }
  if (id === 'addfrom') { ui.into = null; ui.gal = []; id = 'gallery'; }
  if (id === 'fillnow') { ui.sel = v.i; id = 'fill'; }
  if (id === 'fill') { ui.into = ui.sel; ui.gal = []; id = 'gallery'; }
  if (id === 'addmedia') {
    const list = ui.gal.map(n => GALLERY[n]), put = (s, x) => { Object.assign(s, { img: x[0], kind: x[1] ? 'import' : 'photo', filmed: true, over: 0, max: x[1] || 0, size: 100, pan: '' }); };
    if (ui.into !== null) { const s = v.secs[ui.into], x = list[0]; if (!x[1]) s.d = ui.gt; else s.d = Math.min(s.d, x[1]); put(s, x); v.i = -1; ui.sel = ui.into; id = x[1] ? 'clip' : 'video'; }
    else { list.forEach(x => { const n = v.secs.length + 1; const s = S(x[1] ? [`Vidéo ${n}`, `Video ${n}`] : [`Image ${n}`, `Picture ${n}`], x[1] || ui.gt, ['', ''], ['', ''], x[0]); put(s, x); v.secs.push(s); }); v.i = -1; id = 'video'; }
  }
  if (id === 'narrate') { ui.at = 0; ui.hold = false; }
  if (id === 'keepvoice') { v.voice = total(1); id = 'sound'; }
  if (id === 'delvoice') { v.voice = 0; id = 'sound'; }
  if (id === 'keepmusic') { v.music ||= { vol: 40, duck: true, fade: true, from: 4 }; id = 'sound'; }
  if (id === 'delmusic') { v.music = null; id = 'sound'; }
  if (id === 'mine') { scene('free'); addSec(5); v.secs.forEach(s => { s.filmed = false; }); v.tpl = 'mine'; id = 'video'; }
  if (id === 'say5') id = film(5); if (id === 'say8') id = film(8); if (id === 'say10') id = film(10);
  if (id === 'film') id = film();
  if (id === 'cancel') id = 'ready';
  if (id === 'over') { cur().filmed = true; cur().over = 1; }
  if (id === 'again') { cur().over = 0; id = 'count'; }
  if (id === 'retake') { v.i = ui.sel; cur().over = 0; id = 'count'; }
  if (id === 'keepcut') { if (ui.cut) sel().over = 0; ui.cut = false; id = 'video'; }
  if (id === 'filmthis') { v.i = ui.sel; id = 'ready'; if (cur().filmed) id = 'count'; }
  if (id === 'next') { cur().filmed = true; id = toNext(); }
  if (id === 'skip') { const rest = v.secs.map((s, n) => n).filter(n => !v.secs[n].filmed); v.i = rest.find(n => n > v.i) ?? rest[0]; id = 'ready'; }
  if (id === 'more' || id === 'free') { v.i = -1; id = 'free'; }
  if (id === 'touch') { ui.touch = true; id = 'ready'; }
  if (id === 'sleep') { cur().filmed = true; v.i = nextSec(); }
  if (id === 'kept') { cur().filmed = true; cur().kind = 'cam'; cur().max = 0; }
  if (id === 'ready') { if (v.i < 0 || cur().filmed) v.i = nextSec(); id = ui.touch ? 'noise' : v.i < 0 ? 'free' : 'ready'; }
  if (id === 'free' && ui.touch) id = 'noise';
  if (id === 'text' || id === 'preview') { if (!v.secs[ui.sel]?.filmed && id === 'preview') ui.sel = v.secs.findIndex(s => s.filmed); }
  if (id === 'preview' && ui.sel < 0) id = 'video';
  if (id === 'video' && !v.secs.length) id = 'home0';
  if (id === 'home' && !v.secs.length || id === 'home0') id = 'empty';
  if (id === 'access' && ui.granted) id = 'ready';
  if (id === 'voice') ui.granted = true;
  view = 'play'; at = id; draw();
}
function jump(id) { const s = byId(id); load(s); at = id; view = 'play'; draw(); }

const ACT = {
  add: () => { const i = v.i; addSec(5); ui.sel = v.secs.length - 1; v.i = i; go('section'); },
  del: () => { ui.undo = { s: sel(), n: ui.sel }; v.secs.splice(ui.sel, 1); v.i = -1; at = 'gone'; draw(); },
  dup: () => { v.secs.splice(ui.sel + 1, 0, { ...sel(), filmed: false, over: 0 }); v.i = -1; go('video'); },
  move: b => { const to = ui.sel + +b.dataset.v, [x] = v.secs.splice(ui.sel, 1); v.secs.splice(to, 0, x); ui.sel = to; v.i = nextSec(); draw(); },
  undo: () => { if (ui.undo) v.secs.splice(ui.undo.n, 0, ui.undo.s); go('video'); },
  step: b => { const s = v.secs[b.dataset.n ?? ui.sel], up = +b.dataset.v; if (s.filmed && s.kind !== 'photo') s.max ||= len(s); if (up < 0 && s.over) s.over--; else s.d = Math.min(most(s), Math.max(1, s.d + up)); draw(); },
  gpick: b => { const n = +b.dataset.v, k = ui.gal.indexOf(n); if (ui.into !== null) ui.gal = [n]; else if (k < 0) ui.gal.push(n); else ui.gal.splice(k, 1); draw(); },
  gtime: b => { ui.gt = +b.dataset.v; draw(); },
  mute: b => { const s = v.secs[b.dataset.n ?? ui.sel]; s.mute = !s.mute; draw(); },
  zoom: () => { sel().zoom = !sel().zoom; draw(); }, hold: () => { ui.hold = !ui.hold; draw(); },
  duck: () => { v.music ||= { vol: 40, duck: true, fade: true, from: 4 }; v.music.duck = !v.music.duck; draw(); }, fade: () => { v.music ||= { vol: 40, duck: true, fade: true, from: 4 }; v.music.fade = !v.music.fade; draw(); },
  last: () => { sel().last = !sel().last; draw(); },
  show: () => { v.show = !v.show; draw(); },
  pos: b => { const s = v.secs[b.dataset.n]; s.pos = s.pos === 'top' ? 'bottom' : 'top'; draw(); },
  posv: b => { sel().pos = b.dataset.v; draw(); },
  style: b => { if (ui.one) sel().style = b.dataset.v; else { v.style = b.dataset.v; v.secs.forEach(s => { s.style = null; }); } draw(); },
  scope: b => { ui.one = b.dataset.v === 'one'; draw(); },
  full: b => { ui.full = b.dataset.v === 'full'; draw(); },
  pick: b => { ui.pick = +b.dataset.v; draw(); }, take: b => { ui.take = b.dataset.v; draw(); }, cut: () => { ui.cut = !ui.cut; draw(); },
  cd: b => { ui.cd = b.dataset.v; draw(); }, def: b => { ui.def = b.dataset.v; ui.pick = +b.dataset.v; draw(); },
  withtext: b => { ui.withText = b.dataset.v === 'y'; draw(); }, film: () => go('film')
};
document.addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return;
  const d = b.dataset, y = scrollY;
  if (d.lang) { lang = d.lang; draw(); return scrollTo(0, y); }
  if (d.theme) { theme = d.theme; draw(); return scrollTo(0, y); }
  if (d.view) { view = d.view; if (view === 'play') load(byId(at)); draw(); return scrollTo(0, 0); }
  if (d.open) { jump(d.open); return scrollTo(0, 0); }
  const fig = b.closest('figure');                       // from the board, any control opens that screen first
  if (fig && (d.go || d.act)) { const id = fig.id.slice(2); load(byId(id)); at = id; view = 'play'; scrollTo(0, 0); }
  if (d.sel !== undefined) ui.sel = +d.sel;
  if (d.tk) ui.tk = d.tk;
  if (d.act) return ACT[d.act](b);
  if (b.getAttribute('role') === 'switch') return b.setAttribute('aria-checked', b.getAttribute('aria-checked') !== 'true');
  if (d.go) go(d.go);
});
document.addEventListener('change', e => { if (e.target.matches('.jump')) jump(e.target.value); });
document.addEventListener('input', e => {
  const t = e.target, f = t.dataset.f;
  if (t.matches('.rng')) {
    if ('size' in t.dataset) { sel().size = +t.value; t.style.setProperty('--v', (t.value - 100) / 1.5); t.closest('.scr').querySelector('.crop').style.backgroundSize = `${t.value}% auto`; return; }
    t.style.setProperty('--v', t.value); t.nextElementSibling.textContent = `${t.value} %`; if (t.dataset.vol === 'music' && v.music) v.music.vol = +t.value; return;
  }
  if (t.type === 'range') return t.closest('.film').querySelector('.win').style.setProperty('--p', t.value);
  if (!f || view !== 'play') return;
  if (f === 'title') { v.title = [t.value, t.value]; return; }
  const s = v.secs[t.dataset.n]; s[f] = [t.value, t.value];
  if (f === 'text') { document.querySelectorAll(`[data-flag="${t.dataset.n}"]`).forEach(x => { x.innerHTML = flag(s); }); const c = $('.play .body .vid .cap span'); if (c) c.textContent = todo(s) ? '' : t.value; }
});
// Dragging a picture inside its frame.
document.addEventListener('pointermove', e => { const c = e.target.closest?.('.crop'); if (!c || !e.buttons) return; const [x, y] = (c.dataset.p || '50,50').split(',').map(Number), p = [x - e.movementX / 2, y - e.movementY / 2].map(n => Math.min(100, Math.max(0, n))); c.dataset.p = p; c.style.backgroundPosition = `${p[0]}% ${p[1]}%`; });
// The welcome film drives its section bar and its on-screen text.
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
(function follow() {
  const box = $('[data-film]');
  if (calm) document.querySelectorAll('video').forEach(x => x.pause());
  if (box) { const t = box.parentNode.querySelector('video').currentTime, c = box.parentNode.querySelector('.fcap'); let a = 0; FILM.forEach((x, n) => { box.children[n].style.setProperty('--p', Math.min(1, Math.max(0, (t - a) / x[2]))); if (t >= a && t < a + x[2] && c.textContent !== T(x[0], x[1])) c.textContent = T(x[0], x[1]); a += x[2]; }); }
  requestAnimationFrame(follow);
})();
if (params.get('lang')) lang = params.get('lang');
if (params.get('theme')) theme = params.get('theme');
if (params.get('screen')) jump(params.get('screen')); else draw();
