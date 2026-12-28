// The reviews: anyone may write one, and only the teacher decides which are shown.
//   /reviews          what has been shown so far, and the form
//   /reviews/manage   the teacher's private page, opened once with ?code=… and remembered on that phone
// Everything else on the website is a plain file and never comes through here.

const WHO = ['Student', 'Parent', 'Former student'];
const WAITING = 200;
const esc = (s) => s.replace(/[&<>"]/g, (x) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[x]);
const month = (at) => new Date(at).toLocaleDateString('en-IN', { month: 'long', year: 'numeric', timeZone: 'Asia/Kolkata' });
const sha = async (s) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(s)))].map((x) => x.toString(16).padStart(2, '0')).join('');

const HEADERS = {
  'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff', 'referrer-policy': 'same-origin',
  'content-security-policy': "default-src 'none'; style-src 'self'; font-src 'self'; img-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
};
const go = (to, extra = {}) => new Response(null, { status: 303, headers: { location: to, 'cache-control': 'no-store', 'referrer-policy': 'no-referrer', ...extra } });

/** One of the built pages, with [fill] put into it. */
async function page(env, req, path, status, fill = {}) {
  let r = new HTMLRewriter();
  for (const [where, what] of Object.entries(fill)) r = r.on(where, { element: what });
  const file = await env.PAGES.fetch(new URL(path, req.url));
  return new Response(r.transform(file).body, { status, headers: HEADERS });
}
const put = (html) => (e) => e.setInnerContent(html, { html: true });

const quote = (r) => `<figure class="said"><blockquote>${esc(r.text).split(/\n+/).map((p) => `<p>${p}</p>`).join('')}</blockquote><figcaption><b>${esc(r.name)}</b>, ${r.who.toLowerCase()}, ${month(r.at)}</figcaption></figure>`;
const list = async (env, state) => (await env.DB.prepare('SELECT * FROM reviews WHERE state = ?1 ORDER BY at DESC LIMIT 200').bind(state).all()).results;

/** What was typed, and what is wrong with it, if anything. */
export function look(form) {
  const text = (k) => String(form.get(k) ?? '');
  const r = {
    name: text('name').replace(/\s+/g, ' ').trim(), who: text('who'),
    text: text('text').replace(/\r\n?/g, '\n').replace(/[^\S\n]+/g, ' ').replace(/\n{3,}/g, '\n\n').trim(),
  };
  const wrong = r.name.length < 2 || r.name.length > 40 ? 'Write your name, up to 40 letters.'
    : !WHO.includes(r.who) ? 'Choose whether you are a student, a parent or a former student.'
      : r.text.length < 10 ? 'Write a little more in your review.'
        : r.text.length > 1000 ? 'Your review is too long. Keep it under 1,000 letters.'
          : /https?:|www\./i.test(r.text + r.name) ? 'Leave out links to other websites.'
            : text('agree') !== 'yes' ? 'Tick the box to agree that your review can be shown.' : null;
  return { ...r, wrong };
}

async function write(env, req) {
  if (Number(req.headers.get('content-length') ?? 0) > 20_000) return new Response('Too long', { status: 413 });
  const form = await req.formData();
  const r = look(form);
  // A box no person can see. Whoever fills it is a machine, and is told nothing.
  if (form.get('website')) return go('/reviews/thanks');
  const again = (status, why) => page(env, req, '/reviews', status, {
    '#wrong': (e) => { e.removeAttribute('hidden'); e.setInnerContent(why); }, '#said': (e) => e.remove(),
    'input[name=name]': (e) => { e.setAttribute('value', r.name.slice(0, 40)); }, textarea: (e) => { e.setInnerContent(r.text.slice(0, 1000)); },
    'input[name=who]': (e) => { if (e.getAttribute('value') === r.who) e.setAttribute('checked', ''); },
  });
  if (r.wrong) return again(400, r.wrong);
  if (!(await env.LIMIT.limit({ key: req.headers.get('cf-connecting-ip') ?? '' })).success) return again(429, 'Too many reviews at once. Wait a minute and send it again.');
  const done = await env.DB.prepare(`INSERT INTO reviews (id, name, who, text, at) SELECT ?1, ?2, ?3, ?4, ?5
    WHERE (SELECT count(*) FROM reviews WHERE state = 'new') < ${WAITING}`).bind(crypto.randomUUID(), r.name, r.who, r.text, Date.now()).run();
  if (!done.meta.changes) return again(503, 'Many reviews are waiting to be read. Please try again in a few days.');
  return go('/reviews/thanks');
}

// ---- The teacher's page

const isHer = async (env, code) => !!code && (await sha(code)) === env.CODE;
const button = (id, to, en, mr, kind = '') => `<form method="post" action="/reviews/manage"><input type="hidden" name="id" value="${id}"><button class="btn ${kind}" name="to" value="${to}">${en}<span lang="mr">${mr}</span></button></form>`;
const SHOW = ['shown', 'Show on the website', 'वेबसाइटवर दाखवा'], HIDE = ['hidden', 'Do not show', 'दाखवू नका'], OFF = ['hidden', 'Take off the website', 'वेबसाइटवरून काढा', 'quiet'], GONE = ['deleted', 'Delete for good', 'कायमचा काढून टाका', 'quiet'];

async function manage(env, req, url) {
  const cookie = /(?:^|;\s*)her=([a-z0-9]+)/.exec(req.headers.get('cookie') ?? '')?.[1];
  const offered = url.searchParams.get('code')?.trim() || (req.method === 'POST' && url.pathname.endsWith('/enter') ? String((await req.formData()).get('code') ?? '').trim() : null);
  if (offered && await isHer(env, offered)) return go('/reviews/manage', { 'set-cookie': `her=${offered}; Path=/reviews; Max-Age=34560000; HttpOnly; Secure; SameSite=Lax` });
  if (offered || !(await isHer(env, cookie))) return page(env, req, '/reviews-manage', offered ? 403 : 401, { '#sorting': (e) => e.remove(), ...(offered && { '#wrong': (e) => e.removeAttribute('hidden') }) });

  if (req.method === 'POST') {
    const f = await req.formData(), id = String(f.get('id')), to = f.get('to');
    if (to === 'deleted') await env.DB.prepare("DELETE FROM reviews WHERE id = ?1 AND state = 'hidden'").bind(id).run();
    else if (to === 'shown' || to === 'hidden') await env.DB.prepare('UPDATE reviews SET state = ?2 WHERE id = ?1').bind(id, to).run();
    return go('/reviews/manage');
  }
  const [fresh, shown, hidden] = await Promise.all(['new', 'shown', 'hidden'].map((s) => list(env, s)));
  const group = (rows, none, ...buttons) => (rows.length ? rows.map((r) => `<div class="sort">${quote(r)}<div class="acts">${buttons.map((b) => button(r.id, ...b)).join('')}</div></div>`).join('') : `<p>${none}</p>`);
  return page(env, req, '/reviews-manage', 200, {
    '#enter': (e) => e.remove(),
    '#new': put(group(fresh, 'Nothing new to read.', SHOW, HIDE)), '#shown': put(group(shown, 'None yet.', OFF)), '#hidden': put(group(hidden, 'None.', SHOW, GONE)),
  });
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url), path = url.pathname.replace(/(.)\/$/, '$1');
    try {
      const away = req.headers.get('sec-fetch-site');
      if (req.method === 'POST' && away && away !== 'same-origin') return new Response('No', { status: 403 });
      if (path === '/reviews' && req.method === 'POST') return await write(env, req);
      if (path === '/reviews' && req.method === 'GET') { const rows = await list(env, 'shown'); return await page(env, req, '/reviews', 200, rows.length ? { '#said': put(rows.map(quote).join('')) } : {}); }
      if (path === '/reviews/thanks') return await page(env, req, '/reviews-thanks', 200);
      if (path === '/reviews/manage' || (path === '/reviews/manage/enter' && req.method === 'POST')) return await manage(env, req, url);
      return await page(env, req, '/404', 404);
    } catch (e) {
      console.error(e?.stack ?? String(e));
      return new Response('The reviews are not working just now. Please try again in a few minutes.', { status: 503, headers: { 'content-type': 'text/plain; charset=utf-8' } });
    }
  },
};
