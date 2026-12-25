// Makes the class's website: node build.mjs [--preview]
//   out/          the pages, ready to publish
//   --preview     also out/preview.html, the whole site in one file, with gaps marked instead of refused
// What the class is comes from class.json. How to reach the teacher is never kept in this public
// repository: it comes from SITE_PHONE, SITE_EMAIL and (optional) SITE_ADDRESS when the site is made.
import { cpSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { pages } from './src/pages.mjs';

const here = (p) => new URL(p, import.meta.url);
const preview = process.argv.includes('--preview');
const c = JSON.parse(readFileSync(here('class.json'), 'utf8'));
c.phone = (process.env.SITE_PHONE ?? '').replace(/\D/g, '').slice(-10);
c.email = (process.env.SITE_EMAIL ?? '').trim();
c.address = (process.env.SITE_ADDRESS ?? '').trim();

const missing = [];
if (!/^[6-9]\d{9}$/.test(c.phone)) missing.push('SITE_PHONE, a ten-digit mobile number');
if (!/^\S+@\S+\.\S+$/.test(c.email)) missing.push('SITE_EMAIL');
if (!c.fees.length || !c.fees.every((f) => f.batch && Number.isInteger(f.month) && f.month > 0)) missing.push('fees in class.json, such as {"batch": "Praveshika", "month": 1500}');
if (!c.refundsApproved) missing.push('the teacher\'s yes to the refund rules in src/pages.mjs, then "refundsApproved": true in class.json');
if (missing.length && !preview) { console.error(`Not made. Still needed:\n- ${missing.join('\n- ')}`); process.exit(1); }

const esc = (s) => s.replace(/[&<>"]/g, (x) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[x]);
for (const k of ['name', 'teacher', 'short', 'subject', 'email', 'address']) c[k] = esc(c[k]);
c.about = c.about.map(esc); c.fees = c.fees.map((f) => ({ ...f, batch: esc(f.batch) }));

const css = readFileSync(here('src/site.css'), 'utf8');
const js = readFileSync(here('src/cycle.js'), 'utf8');
const all = pages(c);
const nav = [['index', 'Classes'], ['fees', 'Fees'], ['contact', 'Contact']];
const foot = [['fees', 'Fees'], ['refunds', 'Cancellation and refunds'], ['terms', 'Terms'], ['privacy', 'Privacy'], ['delivery', 'Shipping and delivery'], ['contact', 'Contact us']];
all['404'] = { title: 'This page is not here', about: 'Page not found.', body: '<p class="lead">The address may have a typing mistake.</p><p><a href="/">Go to the first page</a></p>' };
const url = (id) => (id === 'index' ? '/' : `/${id}`);

const shell = (id, { title, body }) => `<a class="skip" href="#main">Skip to the page</a>
<header class="bar${id === 'index' ? ' on-hero' : ''}"><a class="name" href="/">${c.name}</a><nav aria-label="Main">${nav.map(([i, t]) => `<a href="${url(i)}"${i === id ? ' aria-current="page"' : ''}>${t}</a>`).join('')}</nav></header>
<main id="main"${id === 'index' ? '' : ' class="plain"'}>${id === 'index' ? '' : `<h1>${title}</h1>`}${body}</main>
<footer><p class="name">${c.name}</p><p>Run by ${c.teacher}</p><nav aria-label="Policies">${foot.map(([i, t]) => `<a href="${url(i)}"${i === id ? ' aria-current="page"' : ''}>${t}</a>`).join('')}</nav></footer>`;
const head = (title, about, extra) => `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${title}</title><meta name="description" content="${about}"><meta name="theme-color" content="#7a0047">
<link rel="icon" href="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'%3E%3Crect width='32' height='32' rx='9' fill='%237a0047'/%3E%3Ccircle cx='16' cy='16' r='9' fill='none' stroke='%23ffb869' stroke-width='3.5' stroke-dasharray='1 4.65' stroke-linecap='round'/%3E%3C/svg%3E">${extra}</head>`;

rmSync(here('out'), { recursive: true, force: true }); mkdirSync(here('out'));
cpSync(here('src/fonts'), here('out/fonts'), { recursive: true });
writeFileSync(here('out/_headers'), "/*\n  Content-Security-Policy: default-src 'none'; style-src 'self'; script-src 'self'; font-src 'self'; img-src data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'\n  X-Content-Type-Options: nosniff\n  Referrer-Policy: no-referrer\n/fonts/*\n  Cache-Control: public, max-age=31536000, immutable\n");
writeFileSync(here('out/site.css'), css); writeFileSync(here('out/cycle.js'), js);
for (const [id, p] of Object.entries(all)) {
  const title = id === 'index' ? `${c.name}, ${c.subject} classes` : `${p.title}, ${c.name}`;
  writeFileSync(here(`out/${id}.html`), `${head(title, p.about, '<link rel="preload" href="/fonts/wide.woff2" as="font" type="font/woff2" crossorigin><link rel="stylesheet" href="/site.css">')}<body>${shell(id, p)}${id === 'index' ? '<script src="/cycle.js" defer></script>' : ''}</body></html>`);
}
if (preview) {
  const font = (f) => `data:font/woff2;base64,${readFileSync(here(`src/fonts/${f}`)).toString('base64')}`;
  const inline = css.replace(/url\(\/fonts\/([a-z.0-9]+)\)/g, (_, f) => `url(${font(f)})`);
  const go = `const show=()=>{const id=location.hash.slice(1).replace(/^\\//,'')||'index';const t=document.getElementById('p-'+id);if(!t)return;document.body.replaceChildren(t.content.cloneNode(true));scrollTo(0,0);window.cycle?.()};addEventListener('hashchange',show);addEventListener('click',e=>{const a=e.target.closest('a[href^="/"]');if(a){e.preventDefault();location.hash=a.getAttribute('href')}});show()`;
  writeFileSync(here('out/preview.html'), `${head(c.name, all.index.about, `<style>${inline}</style>`)}${Object.entries(all).map(([id, p]) => `<template id="p-${id}">${shell(id, p)}</template>`).join('')}<body></body><script>${js}</script><script>${go}</script></html>`);
}
console.log(`${Object.keys(all).length - 1} pages${missing.length ? `. Before publishing: ${missing.join('; ')}` : ''}`);
