// Makes the class's website: node build.mjs [--preview]
//   out/          the pages, ready to publish
//   --preview     also out/preview.html, the whole site in one file, with gaps marked instead of refused
// What the class is comes from class.json. How to reach the teacher is never kept in this public
// repository: it comes from SITE_PHONE, SITE_EMAIL and (optional) SITE_ADDRESS when the site is made.
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { PHOTOS, SPRITE, pages, ring } from './src/pages.mjs';

const here = (p) => new URL(p, import.meta.url);
const preview = process.argv.includes('--preview');
const c = JSON.parse(readFileSync(here('class.json'), 'utf8'));
c.phone = (process.env.SITE_PHONE ?? '').replace(/\D/g, '').slice(-10);
c.email = (process.env.SITE_EMAIL ?? '').trim();
c.address = (process.env.SITE_ADDRESS ?? '').trim();

// The class app itself, handed out from here so that families never have to visit GitHub.
const apk = here('../dist/Avartan.apk');
c.app = { version: JSON.parse(readFileSync(here('../dist/version.json'), 'utf8')).versionName, size: `${Math.round(statSync(apk).size / 1e6)} MB` };

const missing = [];
if (!/^[6-9]\d{9}$/.test(c.phone)) missing.push('SITE_PHONE, a ten-digit mobile number');
if (!/^\S+@\S+\.\S+$/.test(c.email)) missing.push('SITE_EMAIL');
if (!c.batches.length) missing.push('batches in class.json, such as "Praveshika"');
if (!c.places.length || !c.places.every((p) => p.name && p.where && p.map)) missing.push('places in class.json, each with a name, where it is, and what to look for on Google Maps');
const files = [...Object.keys(PHOTOS).map((id) => `${id}.webp`), 'dance.mp4', 'share.jpg'].filter((f) => !existsSync(here(`photos/${f}`)));
if (files.length) missing.push(`photos/: ${files.join(', ')}`);
if (!c.photosAgreed) missing.push('a yes from everyone in the photographs, and from a parent for each child, then "photosAgreed": true in class.json');
if (!c.refundsApproved) missing.push('the teacher\'s yes to the refund rules in src/pages.mjs, then "refundsApproved": true in class.json');
if (missing.length && !preview) { console.error(`Not made. Still needed:\n- ${missing.join('\n- ')}`); process.exit(1); }

const esc = (s) => s.replace(/[&<>"]/g, (x) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[x]);
const clean = (v) => (typeof v === 'string' ? esc(v) : Array.isArray(v) ? v.map(clean) : v && typeof v === 'object' ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, clean(x)])) : v);
Object.assign(c, clean(c));

const css = readFileSync(here('src/site.css'), 'utf8');
const js = readFileSync(here('src/moves.js'), 'utf8');
const all = pages(c);
const nav = [['index', 'Classes'], ['about', 'Teacher'], ['fees', 'Fees'], ['reviews', 'Reviews'], ['contact', 'Contact']];
const foot = [['app', 'Class app'], ['fees', 'Fees'], ['refunds', 'Cancellation and refunds'], ['terms', 'Terms'], ['privacy', 'Privacy'], ['delivery', 'Shipping and delivery'], ['contact', 'Contact us']];
all['404'] = { title: 'This page is not here', about: 'Page not found.', body: '<p class="lead">The address may have a typing mistake.</p><p><a href="/">Go to the first page</a></p>' };
const url = (id) => (id === 'index' ? '/' : `/${id}`);

const shell = (id, { title, body, aside }) => `<a class="skip" href="#main">Skip to the page</a>${SPRITE}
<header class="bar"><a class="logo" href="/"><img src="/photos/logo.webp" width="520" height="520" alt="${c.name}"></a><nav aria-label="Main">${nav.map(([i, t]) => `<a href="${url(i)}"${i === id ? ' aria-current="page"' : ''}>${t}</a>`).join('')}</nav></header>
<main id="main">${id === 'index' ? body : `<div class="title hem"><div class="behind">${ring('far')}</div><h1>${title}</h1></div>${aside ? `<div class="beside"><div class="plain">${body}</div>${aside}</div>` : `<div class="plain">${body}</div>`}`}</main>
<footer><img src="/photos/logo.webp" width="520" height="520" alt="" loading="lazy"><p>${c.name}, run by ${c.teacher}</p><nav aria-label="Policies">${foot.map(([i, t]) => `<a href="${url(i)}"${i === id ? ' aria-current="page"' : ''}>${t}</a>`).join('')}</nav></footer>`;
const head = (title, about, extra) => `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${title}</title><meta name="description" content="${about}"><meta name="theme-color" content="#6a0b86">
<meta property="og:title" content="${title}"><meta property="og:description" content="${about}"><meta property="og:image" content="${c.site}/photos/share.jpg"><meta property="og:image:width" content="1200"><meta property="og:image:height" content="630"><meta property="og:type" content="website"><meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="/photos/logo.webp">${extra}</head>`;

rmSync(here('out'), { recursive: true, force: true }); mkdirSync(here('out'));
cpSync(here('src/fonts'), here('out/fonts'), { recursive: true });
if (existsSync(here('photos'))) cpSync(here('photos'), here('out/photos'), { recursive: true });
writeFileSync(here('out/_headers'), "/*\n  Content-Security-Policy: default-src 'none'; style-src 'self'; script-src 'self'; font-src 'self'; img-src 'self'; media-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'\n  X-Content-Type-Options: nosniff\n  Referrer-Policy: no-referrer\n/fonts/*\n  Cache-Control: public, max-age=31536000, immutable\n/avartan.apk\n  Content-Type: application/vnd.android.package-archive\n  Content-Disposition: attachment; filename=Avartan.apk\n  Cache-Control: no-cache\n");
cpSync(apk, here('out/avartan.apk'));
writeFileSync(here('out/site.css'), css); cpSync(here('src/hem.svg'), here('out/hem.svg')); writeFileSync(here('out/moves.js'), js);
for (const [id, p] of Object.entries(all)) {
  const title = id === 'index' ? `${c.name}, ${c.subject} classes` : `${p.title}, ${c.name}`;
  writeFileSync(here(`out/${id}.html`), `${head(title, p.about, (p.hidden ? '<meta name="robots" content="noindex">' : '') + '<link rel="preload" href="/fonts/salsa.woff2" as="font" type="font/woff2" crossorigin><link rel="stylesheet" href="/site.css">')}<body>${shell(id, p)}${id === 'index' ? '<script src="/moves.js" defer></script>' : ''}</body></html>`);
}
if (preview) {
  const font = (f) => `data:font/woff2;base64,${readFileSync(here(`src/fonts/${f}`)).toString('base64')}`;
  const inline = css.replace(/url\(\/fonts\/([a-z.0-9-]+)\)/g, (_, f) => `url(${font(f)})`).replaceAll('/hem.svg', `data:image/svg+xml;base64,${readFileSync(here('src/hem.svg')).toString('base64')}`);
  const inside = (html) => html.replace(/\/photos\/([a-z-]+\.(webp|mp4))/g, (all, f, kind) => (existsSync(here(`photos/${f}`)) ? `data:${kind === 'mp4' ? 'video/mp4' : 'image/webp'};base64,${readFileSync(here(`photos/${f}`)).toString('base64')}` : all));
  const go = `const show=()=>{const id=location.hash.slice(1).replace(/^\\//,'')||'index';const t=document.getElementById('p-'+id);if(!t)return;document.body.replaceChildren(t.content.cloneNode(true));scrollTo(0,0);window.moves?.()};addEventListener('hashchange',show);addEventListener('click',e=>{const a=e.target.closest('a[href^="/"]');if(a){e.preventDefault();location.hash=a.getAttribute('href')}});show()`;
  writeFileSync(here('out/preview.html'), inside(`${head(c.name, all.index.about, `<style>${inline}</style>`)}${Object.entries(all).map(([id, p]) => `<template id="p-${id}">${shell(id, p)}</template>`).join('')}<body></body><script>${js}</script><script>${go}</script></html>`));
}
console.log(`${Object.keys(all).length - 1} pages${missing.length ? `. Before publishing: ${missing.join('; ')}` : ''}`);
