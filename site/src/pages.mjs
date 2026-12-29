// The words on every page. Plain ones: a parent reads this on a phone, and Razorpay's reviewer reads it too.
import { readFileSync } from 'node:fs';

/** The logo's lace: one of its twenty repeats, traced from the logo and turned round the circle. */
const LACE = readFileSync(new URL('lace.txt', import.meta.url), 'utf8').trim();
const twenty = (r) => Array.from({ length: 20 }, (_, i) => { const a = (i * Math.PI) / 10; return `${(r * Math.sin(a)).toFixed(1)},${(-r * Math.cos(a)).toFixed(1)}`; }).join(' ');
const RING = '<g class="lace"><use href="#ring"/></g>';
const SUN = `${RING}<polygon class="sun" points="${twenty(369)}"/><polygon class="line" points="${twenty(352)}"/>`;
/** The whole ring by itself, for behind things. */
export const ring = (name) => `<svg class="${name}" viewBox="-480 -480 960 960" aria-hidden="true">${RING}<polygon class="line" points="${twenty(352)}"/></svg>`;

/** Every photograph, what it shows, and whether there are children in it. */
export const PHOTOS = {
  teacher: { w: 869, h: 1076, alt: '' },
  logo: { w: 520, h: 520, alt: '' },
  dancers: { w: 1500, h: 748, children: true, alt: 'Ten dancers in gold, white and purple costumes, all reaching the same way with one arm raised' },
  hands: { w: 1180, h: 900, children: true, alt: 'A woman in purple and four girls in costume, each holding out an open hand' },
  laughing: { w: 1500, h: 725, children: true, alt: 'Women and children in white kurtas and red dupattas, laughing together in the hall' },
  'white-and-red': { w: 744, h: 490, alt: 'Nine women in white with red dupattas and ghungroo, holding out their skirts' },
  'after-class': { w: 1098, h: 680, children: true, alt: 'A large group of women and girls dressed up, some seated on the floor' },
  everyone: { w: 1500, h: 593, children: true, alt: 'Fourteen women standing in a row with seven girls kneeling in front' },
  three: { w: 720, h: 1160, alt: 'Three women in white and red with painted fingertips, sharing a scene with their hands' },
  dance: { w: 478, h: 398, alt: '' },
};

/** The first footwork anyone learns: the syllable, how it is said, and which foot. */
const TATKAR = [['ता', 'ta', 'R'], ['थेई', 'thei', 'L'], ['थेई', 'thei', 'R'], ['तत्', 'tat', 'L'], ['आ', 'aa', 'L'], ['थेई', 'thei', 'R'], ['थेई', 'thei', 'L'], ['तत्', 'tat', 'R']];
/** A left footprint. The right one is the same, turned over. */
const FOOT = '<path d="M20 95C10 95 6 85 8 73C10 61 4 51 5 36C6 24 13 19 21 20C31 21 37 28 36 41C35 54 30 63 32 75C34 87 30 95 20 95z"/><ellipse cx="30.5" cy="10.5" rx="5.6" ry="7.6"/><ellipse cx="20.5" cy="9" rx="3.7" ry="5"/><ellipse cx="13.2" cy="12" rx="3.3" ry="4.4"/><ellipse cx="7.6" cy="17" rx="2.9" ry="3.8"/><ellipse cx="3.6" cy="23.5" rx="2.5" ry="3.2"/>';
/** A string of ghungroo. Dancers tie on more bells as they go further, so each batch has a longer string than the one before. */
const strand = (i) => { const n = 4 + 2 * i; return `<svg class="strand" viewBox="0 0 572 40" aria-hidden="true"><path class="cord" d="M0 8H${n * 26}"/>${Array.from({ length: n }, (_, k) => `<use href="#bell" x="${k * 26}"/>`).join('')}</svg>`; };
const BELL = '<radialGradient id="brass" cx=".36" cy=".3" r=".78"><stop offset="0" stop-color="#fff59a"/><stop offset=".38" stop-color="#ffa04a"/><stop offset="1" stop-color="#b8480c"/></radialGradient><symbol id="bell" viewBox="0 0 26 40" width="26" height="40"><path class="cord" d="M13 6v7"/><circle fill="url(#brass)" cx="13" cy="24" r="11.4"/><path class="slit" d="M3 27.2C8 29.6 18 29.6 23 27.2M13 29v5.4"/><circle class="hole" cx="4.6" cy="26.8" r="1.6"/><circle class="hole" cx="21.4" cy="26.8" r="1.6"/><circle class="hole" cx="13" cy="33.6" r="1.6"/></symbol>';
/** Drawn once on each page, and used wherever the lace or a bell is wanted. */
export const SPRITE = `<svg class="sprite" aria-hidden="true"><defs><path id="lace" d="${LACE}"/><g id="ring">${Array.from({ length: 20 }, (_, i) => `<use href="#lace" transform="rotate(${i * 18})"/>`).join('')}</g>${BELL}</defs></svg>`;
/** A cusped arch, as in a jharokha, cut from arcs. */
const arch = (foot) => `M30 ${foot}V330C30 300 14 296 14 262A70 70 0 0 1 84 192A88 88 0 0 1 172 108A104 104 0 0 1 282 62C322 58 350 30 360-14C370 30 398 58 438 62A104 104 0 0 1 548 108A88 88 0 0 1 636 192A70 70 0 0 1 706 262C706 296 690 300 690 330V${foot}z`;
const rose = (x, y, size) => `<g transform="translate(${x} ${y}) scale(${size})">${RING}<polygon class="line" points="${twenty(352)}"/><circle class="sun" r="150"/></g>`;
/** A window in a purple wall, with someone in it. */
export const jharokha = (id, label, inside) => `<svg class="arch" viewBox="-44 -96 808 1300" role="img" aria-label="${label}"><clipPath id="arch-${id}"><path d="${arch(1160)}"/></clipPath><rect class="wall" x="-44" y="-96" width="808" height="1300"/><g clip-path="url(#arch-${id})">${inside}</g><path class="rim" d="${arch(1160)}"/>${rose(56, 10, 0.165)}${rose(664, 10, 0.165)}<rect class="edge" x="-30" y="-82" width="780" height="1272"/></svg>`;
/** The dancers on a terrace: five arches, under a row of kangura, the leaf-shaped battlements of old palaces. */
const STAGE = `<svg class="terrace" viewBox="0 0 1500 880" role="img" aria-label="${'%ALT%'}"><defs><linearGradient id="dusk" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2c0342"/><stop offset=".55" stop-color="#7d0d84"/><stop offset="1" stop-color="#c2410c"/></linearGradient><linearGradient id="stone" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#7d0d84"/><stop offset="1" stop-color="#560a92"/></linearGradient><path id="opening" d="${arch(2100)}"/></defs>
<path fill="url(#stone)" d="M0 880V40${Array.from({ length: 50 }, (_, i) => `V24C${i * 30} 15 ${i * 30 + 8} 16 ${i * 30 + 9} 10C${i * 30 + 10} 6 ${i * 30 + 13} 4 ${i * 30 + 15} 0C${i * 30 + 17} 4 ${i * 30 + 20} 6 ${i * 30 + 21} 10C${i * 30 + 22} 16 ${i * 30 + 30} 15 ${i * 30 + 30} 24V40`).join('')}V880z"/><path class="string" d="M0 50H1500M0 58H1500"/>
${Array.from({ length: 5 }, (_, i) => `<g transform="translate(${i * 300 + 6} 104) scale(.4)"><use href="#opening" fill="url(#dusk)"/><use href="#opening" class="rim"/></g>`).join('')}${Array.from({ length: 6 }, (_, i) => rose(i * 300, 112, 0.085)).join('')}
<image class="company" href="/photos/dancers.webp" y="132" width="1500" height="748"/></svg>`;

export function pages(c) {
  const pic = (id, extra = '') => `<img src="/photos/${id}.webp" width="${PHOTOS[id].w}" height="${PHOTOS[id].h}" alt="${PHOTOS[id].alt}" ${extra || 'loading="lazy"'}>`;
  const rows = [['film', 'hands', 'white-and-red'], ['laughing', 'after-class'], ['everyone']];
  const film = '<figure class="film"><video src="/photos/dance.mp4" poster="/photos/dance.webp" width="478" height="398" muted loop playsinline preload="none" aria-label="Five women in white and red turning together in a slow dance"></video><button type="button" class="play" aria-label="Play the video">Play</button></figure>';
  const gap = (what) => `<mark>${what}</mark>`;
  const phone = c.phone ? `<a href="tel:+91${c.phone}">+91 ${c.phone.slice(0, 5)} ${c.phone.slice(5)}</a>` : gap('Phone number to come');
  const email = c.email ? `<a href="mailto:${c.email}">${c.email}</a>` : gap('Email to come');
  const aim = c.aim.replace(/[^\s]+–[^\s]+/g, (pair) => `<span class="whole">${pair}</span>`);
  const dated = `<p class="dated">Last updated ${c.updated}</p>`;
  const reach = `Call ${phone} or write to ${email}.`;
  // Opens a WhatsApp chat with her, with the first words already written.
  const chat = (words, kind) => (c.phone ? `<a class="btn ${kind}" href="https://wa.me/91${c.phone}?text=${encodeURIComponent(words)}">Message on WhatsApp</a>` : '');
  const call = c.phone ? `<a class="btn" href="tel:+91${c.phone}">Call ${c.short}</a>` : gap('Phone number to come');
  const asking = `Hello, I have a question about ${c.subject} classes.`;
  const where = c.places.map((p) => `<li><h3>${p.name}</h3><p>${p.where}</p><a href="https://www.google.com/maps/search/?api=1&amp;query=${encodeURIComponent(p.map.replaceAll('&amp;', '&'))}">Find ${p.name} on Google Maps</a></li>`).join('');

  return {
    index: {
      title: c.name, about: `${c.subject} classes with ${c.teacher}.`,
      body: `<section class="hero hem"><div class="behind">${ring('far')}</div><div class="say"><h1><span>${c.name.split(' ')[0]}</span> ${c.name.split(' ').slice(1).join(' ')}</h1>${c.local ? `<p class="local" lang="mr">${c.local}</p>` : ''}<p class="lead">${c.subject} classes for children and adults, taught by ${c.teacher}.</p>
<p class="acts">${c.phone ? `<a class="btn" href="tel:+91${c.phone}">Call about joining</a>` : '<a class="btn" href="/contact">Ask about joining</a>'}<a class="btn quiet" href="#places">See where we dance</a></p></div>
<svg class="stage" viewBox="-480 -480 960 960" role="img" aria-label="${c.teacher} in white with a red printed dupatta, hands in a ${c.subject} gesture"><clipPath id="disc"><path d="M-600-700H600V60H358A363 363 0 0 1-358 60H-600z"/></clipPath>
<g class="scroll-turn"><g class="turn">${SUN}</g></g>
<g clip-path="url(#disc)"><image class="dancer" href="/photos/teacher.webp" x="-352" y="-446" width="664" height="822"/></g></svg></section>
<section class="teacher"><div><h2>${c.teacher}</h2><blockquote><p>“${aim}”</p></blockquote></div><div>${c.about.map((p) => `<p>${p}</p>`).join('')}<p>Her Kathak teacher is ${c.guru}.</p><p><a href="/about">Her teachers and performances</a></p></div></section>
${STAGE.replace('%ALT%', PHOTOS.dancers.alt)}
<section class="tatkar"><div class="intro"><h2>First, the feet</h2><p>Everyone begins with tatkar: eight steps, each with its own syllable. Say it aloud and try it.</p></div>
<ol class="beats">${TATKAR.map(([w, say, f]) => `<li><svg viewBox="0 0 40 97" aria-hidden="true"><g${f === 'R' ? ' transform="matrix(-1 0 0 1 40 0)"' : ''}>${FOOT}</g></svg><b lang="hi">${w}</b><span>${say}</span><i>${f === 'R' ? 'right' : 'left'}</i></li>`).join('')}</ol>
<div class="speeds" role="group" aria-label="Play the count"><button type="button" data-times="1">Barabar, one step a beat</button><button type="button" data-times="2">Dugun, twice as fast</button><button type="button" data-times="4">Chaugun, four times as fast</button></div></section>
<section class="row grove">${jharokha('three', PHOTOS.three.alt, '<rect y="-20" width="720" height="60" fill="#3a3230"/><image href="/photos/three.webp" y="-20" width="720" height="1180" preserveAspectRatio="xMidYMax slice"/>')}<div><h2>A grove for the arts</h2><p>Kala means art. A kunj is a grove, a shady place where people gather.</p><p>At Kalakunj, children and adults learn Kathak from the first step: footwork, hands, expression, and the stories they tell together.</p></div></section>
<section class="levels hem"><div class="intro"><h2>From ${c.batches[0]} to ${c.batches.at(-1)}</h2><p>Dancers tie more ghungroo to their ankles as they go further. There are ${c.batches.length} batches, each a step on from the last.</p></div>
<ol>${c.batches.map((b, i) => `<li><h3>${b}</h3>${strand(Math.round((i * 9) / Math.max(1, c.batches.length - 1)))}</li>`).join('')}</ol><p><a class="btn" href="/fees">Ask about fees</a></p></section>
<section class="places" id="places"><h2>Where we dance</h2><ul>${where}</ul></section>
<section class="album"><h2>${c.short} and her students</h2>${rows.map((r) => `<div class="photos">${r.map((id) => (id === 'film' ? film : `<figure class="${id}">${pic(id)}</figure>`)).join('')}</div>`).join('')}<p class="after">Do you dance with ${c.short}, or does your child? <a href="/reviews">Read reviews and write yours</a></p></section>
<section class="row parents"><h2>For parents</h2><div><p>Each family gets the class app, with the timetable, attendance, notices and what is due.</p><p>Pay there by UPI, card or netbanking, for a month or up to a year. The receipt comes to the app.</p><p class="acts"><a class="btn dark" href="/app">Get the class app</a></p></div></section>
<section class="ask"><svg viewBox="-480 -480 960 960" aria-hidden="true">${SUN}</svg><div><h2>Come and dance</h2>${c.phone ? `<p>Call ${c.short}</p><p class="number">${phone}</p><p class="chat">${chat(asking, 'second')}</p>` : `<p>${phone}</p>`}<p>or write to<br>${email}</p></div></section>`,
    },
    about: {
      title: c.teacher, about: `${c.teacher}, who teaches ${c.subject} at ${c.name}.`,
      aside: jharokha('teacher', `${c.teacher}, hands in a ${c.subject} gesture`, '<rect y="-20" width="720" height="1180" fill="#ffa04a"/><image href="/photos/teacher.webp" x="-60" y="216" width="763" height="945"/>'),
      body: `<blockquote><p>“${aim}”</p></blockquote>${c.about.map((p) => `<p>${p}</p>`).join('')}
<h2>Her teachers</h2><table class="facts"><tbody>${c.gurus.map((g) => `<tr><th scope="row">${g.name}</th><td>${g.of}</td></tr>`).join('')}</tbody></table>
<h2>On stage</h2><table class="facts"><tbody>${c.stage.map(([where, what]) => `<tr><th scope="row">${where}</th><td>${what}</td></tr>`).join('')}</tbody></table>`,
    },
    fees: {
      title: 'Fees', about: `How to ask about fees at ${c.name}, and how to pay.`,
      aside: jharokha('teacher', `${c.teacher}, hands in a ${c.subject} gesture`, '<rect y="-20" width="720" height="1180" fill="#ffa04a"/><image href="/photos/teacher.webp" x="-60" y="216" width="763" height="945"/>'),
      body: `<p class="lead">Each batch has its own monthly fee. Call or message on WhatsApp, and ${c.short} will tell you.</p><p class="acts">${call}${chat(`Hello, I would like to know the fee for ${c.subject} classes.`, 'second')}</p>
<p>It helps to say how old the student is and how much Kathak they have learned, so that she can suggest a batch.</p>
<h2>Paying for longer</h2><p>You can pay for one month, three months, six months or a year. Paying for longer costs the same for each month. If the fee goes up later, months you have already paid for stay paid. All fees are in Indian rupees.</p>
<h2>How to pay</h2><p>Open <a href="/app">the class app</a>, choose monthly, quarterly, 6 months or yearly, and pay by UPI, card, netbanking or wallet. Payments are handled by Razorpay. The payment is marked by itself and your receipt appears in the app.</p>
<p>See also <a href="/refunds">cancellation and refunds</a>.</p>`,
    },
    app: {
      title: 'Avartan, the class app', about: `Download Avartan, the app ${c.name} uses for fees, attendance and notices.`,
      body: `<p class="lead">Fees, receipts, attendance, class times and notices, on your phone.</p>
<p class="acts"><a class="btn" href="/avartan.apk" download="Avartan.apk">Download Avartan</a></p>
<p>Free, for Android phones with Android 8 or newer. Version ${c.app.version}, ${c.app.size}. There is no iPhone app.</p>
<h2>How to install it</h2><ol class="steps"><li>Tap <b>Download Avartan</b>. If your phone says the file might be harmful, choose <b>Download anyway</b>. It says this about every app that is not from the Play Store.</li><li>Open the downloaded file. If your phone asks, allow your browser to install apps, then go back and tap <b>Install</b>.</li><li>Open Avartan and choose <b>I learn</b>.</li><li>If ${c.short} is with you, scan the code on her phone. If she sent you a WhatsApp message, copy the whole message and tap <b>Paste the copied message</b>.</li></ol>
<p>After that, Avartan tells you when there is a new version.</p>
<h2>If you get stuck</h2><p>${reach}</p>`,
    },
    refunds: {
      title: 'Cancellation and refunds', about: `How to stop classes at ${c.name}, and what is paid back.`,
      body: `<p class="lead">You can stop at any time. Tell ${c.short} by phone or email.</p>
<h2>What is paid back</h2><table class="facts"><tbody>
<tr><th scope="row">The month you are in</th><td>Not refunded once it has started.</td></tr>
<tr><th scope="row">Months paid ahead that have not started</th><td>Refunded in full.</td></tr>
<tr><th scope="row">Paid twice, or the wrong amount</th><td>The extra is refunded in full.</td></tr>
<tr><th scope="row">The class itself closes a batch</th><td>All months not yet taught are refunded in full.</td></tr></tbody></table>
<h2>How long it takes</h2><p>Refunds are sent within 7 working days of your request, to the account or card you paid from. Your bank may take a few days more to show it.</p>
<h2>How to ask</h2><p>${reach} Give the student’s name and the receipt number.</p>${dated}`,
    },
    terms: {
      title: 'Terms and conditions', about: `The terms for learning at ${c.name}.`,
      body: `<p class="lead">These terms are between you and ${c.teacher}, who runs ${c.name}. By joining a class or paying a fee you agree to them.</p>
<h2>Classes</h2><p>Classes are taught in person. The days, time and place of each batch are given when a student joins and are shown in the class app. The places are listed under <a href="/contact">contact us</a>. If a class is cancelled or moved, a notice is sent in the app.</p>
<h2>Students under 18</h2><p>A parent or guardian enrols the student, agrees to these terms and pays the fees.</p>
<h2>Fees</h2><p>Fees are for a calendar month and are due on the date shown in the app. ${c.teacher} tells you the fee of your batch before you join, and the class app shows it. A new fee applies only to months that have not been paid for.</p>
<h2>Payments</h2><p>Online payments are handled by Razorpay under its own terms. We never see or keep your card, bank or UPI PIN details.</p>
<h2>Stopping</h2><p>You can stop at any time. What is paid back is explained under <a href="/refunds">cancellation and refunds</a>.</p>
<h2>Law</h2><p>The laws of India apply to these terms.</p>
<h2>Questions</h2><p>${reach}</p>${dated}`,
    },
    privacy: {
      title: 'Privacy', about: `What ${c.name} knows about students and families, and who else can see it.`,
      body: `<p class="lead">We keep what is needed to teach a class and record its fees. We do not sell it or use it for advertising.</p>
<h2>What we keep</h2><ul><li>The student’s name, and a parent’s name and phone number</li><li>The batch, the joining date and attendance</li><li>Fees paid, with receipts</li><li>Exam marks and remarks, and any notes the teacher makes</li></ul>
<h2>Where it is</h2><p>It is kept on the teacher’s phone and on the phones of the families it belongs to. When the app sends updates between them, the details are locked so that only those phones can open them.</p>
<h2>Who else is involved</h2><ul><li>Razorpay handles online payments. It receives the student’s name, the phone number in the app and the amount. We receive the amount, the time and a reference number, never your card or bank details.</li><li>Cloudflare hosts this website and passes on the app’s updates. It cannot read the locked details.</li><li>Google delivers the app’s notifications.</li><li>If you message us on WhatsApp, that chat is handled by WhatsApp.</li></ul>
<h2>Children</h2><p>Many students are under 18. We record a child’s details only when a parent or guardian enrols them.</p>
<h2>Your choices</h2><p>You can ask to see, correct or delete what we hold about you or your child. Records of payments may be kept for as long as tax law requires.</p>
<h2>Reviews</h2><p>If you write a review here, we keep your name, whether you are a student or a parent, your words and the date. ${c.teacher} reads it first and decides whether to show it. Once shown, anyone can read it. To have it taken off, tell us. Cloudflare stores the reviews for us.</p>
<h2>This website</h2><p>It has no tracking or advertising. It sets no cookies for visitors.</p>
<h2>Questions and complaints</h2><p>Contact ${c.teacher}. ${reach}</p>${dated}`,
    },
    delivery: {
      title: 'Shipping and delivery', about: `${c.name} teaches in person and ships nothing.`,
      body: `<p class="lead">We do not sell or ship any goods.</p><p>Fees pay for ${c.subject} classes, taught in person on the days of the student’s batch. After an online payment, the receipt appears in the class app, usually within a few minutes.</p><p>If a payment has left your account and no receipt has come by the next day, tell us. ${reach}</p>`,
    },
    contact: {
      title: 'Contact us', about: `How to reach ${c.name}.`,
      aside: jharokha('three', PHOTOS.three.alt, '<rect y="-20" width="720" height="60" fill="#3a3230"/><image href="/photos/three.webp" y="-20" width="720" height="1180" preserveAspectRatio="xMidYMax slice"/>'),
      body: `<p class="lead">For joining, fees, refunds or anything else, ask for ${c.teacher}.</p><table class="facts big"><tbody><tr><th scope="row">Phone</th><td>${phone}</td></tr><tr><th scope="row">Email</th><td>${email}</td></tr>${c.address ? `<tr><th scope="row">Address</th><td>${c.address}</td></tr>` : ''}</tbody></table>${c.phone ? `<p class="acts">${chat(asking, '')}</p>` : ''}
<h2 id="places">Where we dance</h2><p>Ask which place your batch meets at before you come.</p><ul class="places">${where}</ul>`,
    },
    reviews: {
      title: 'Reviews', about: `What students and parents say about learning at ${c.name}.`,
      aside: jharokha('three', PHOTOS.three.alt, '<rect y="-20" width="720" height="60" fill="#3a3230"/><image href="/photos/three.webp" y="-20" width="720" height="1180" preserveAspectRatio="xMidYMax slice"/>'),
      body: `<p class="lead">Students and parents on learning with ${c.short}.</p>
<div id="said"><p>There are no reviews here yet. Yours can be the first.</p></div>
<h2 id="write">Write a review</h2><p>${c.short} reads every review before it appears here.</p>
<form class="review" method="post" action="/reviews#write"><p class="wrong" id="wrong" role="alert" hidden></p>
<label for="name">Your name</label><input id="name" name="name" autocomplete="given-name" required minlength="2" maxlength="40" aria-describedby="name-help"><small id="name-help">A first name is enough. Everyone will see it.</small>
<fieldset><legend>You are a</legend>${['Student', 'Parent', 'Former student'].map((w) => `<label><input type="radio" name="who" value="${w}" required> ${w}</label>`).join('')}</fieldset>
<label for="text">Your review</label><textarea id="text" name="text" rows="7" required minlength="10" maxlength="1000" aria-describedby="text-help"></textarea><small id="text-help">In English, <span lang="mr">मराठी</span> or <span lang="hi">हिन्दी</span>. Please leave out phone numbers and addresses.</small>
<label class="trap" aria-hidden="true">Leave this empty<input name="website" tabindex="-1" autocomplete="off"></label>
<label class="tick"><input type="checkbox" name="agree" value="yes" required> <span>My name and review can be shown on this website. If I am under 18, a parent or guardian agrees.</span></label>
<button class="btn">Send the review</button></form>`,
    },
    'reviews-thanks': {
      title: 'Thank you', about: 'Your review has been sent.', hidden: true,
      body: `<p class="lead">Your review has been sent. It will appear on the reviews page once ${c.short} has read it.</p><p><a href="/reviews">Back to the reviews</a></p>`,
    },
    'reviews-manage': {
      title: 'Your reviews', about: 'For the teacher only.', hidden: true,
      body: `<form id="enter" class="review" method="post" action="/reviews/manage/enter"><p class="lead">This page is only for ${c.teacher}.</p><p class="wrong" id="wrong" role="alert" hidden>That is not the code.</p><label for="code">Private code</label><input id="code" name="code" type="password" autocomplete="current-password" required><button class="btn">Open</button></form>
<div id="sorting"><p class="lead">Choose which reviews people can see. <span lang="mr">कोणते अभिप्राय दिसावेत ते निवडा.</span></p>
<h2>New <span lang="mr">नवीन</span></h2><div id="new"></div><h2>On the website <span lang="mr">वेबसाइटवर</span></h2><div id="shown"></div><h2>Not shown <span lang="mr">न दाखवलेले</span></h2><div id="hidden"></div></div>`,
    },
  };
}
