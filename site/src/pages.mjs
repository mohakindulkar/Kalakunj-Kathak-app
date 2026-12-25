// The words on every page. Plain ones: a parent reads this on a phone, and Razorpay's reviewer reads it too.
const rupees = (n) => `₹${n.toLocaleString('en-IN')}`;

/** Teentaal: sixteen beats in four parts. Clapped on 1, 5 and 13, waved on 9. */
const THEKA = [['धा', 'dha'], ['धिं', 'dhin'], ['धिं', 'dhin'], ['धा', 'dha'], ['धा', 'dha'], ['धिं', 'dhin'], ['धिं', 'dhin'], ['धा', 'dha'],
  ['धा', 'dha'], ['तिं', 'tin'], ['तिं', 'tin'], ['ता', 'ta'], ['ता', 'ta'], ['धिं', 'dhin'], ['धिं', 'dhin'], ['धा', 'dha']];

function ring() {
  const at = (i, r) => { const a = (i / 16) * 2 * Math.PI - Math.PI / 2; return [300 + r * Math.cos(a), 300 + r * Math.sin(a)].map((x) => x.toFixed(1)); };
  const beats = THEKA.map(([bol], i) => {
    const [x, y] = at(i, 208), [tx, ty] = at(i, 262), r = i === 0 ? 25 : i % 4 === 0 ? 15 : 9;
    return `<g class="beat${i === 0 ? ' sam' : ''}${i === 8 ? ' khali' : ''}"><circle cx="${x}" cy="${y}" r="${r}"/><text x="${tx}" y="${ty}">${bol}</text></g>`;
  }).join('');
  return `<div class="taal" id="taal" data-bols="${THEKA.map((b) => b.join(' ')).join('|')}">
<svg viewBox="0 0 600 600" aria-hidden="true"><circle class="track" cx="300" cy="300" r="208"/><circle class="sweep" cx="300" cy="300" r="208" pathLength="1" transform="rotate(-90 300 300)"/>${beats}</svg>
<p class="now" aria-hidden="true"><b lang="hi">धा</b><span>dha</span></p></div>
<div class="tempo" role="group" aria-label="Speed of the cycle"><button type="button" data-rate="1" aria-pressed="false">Slow</button><button type="button" data-rate="2" aria-pressed="true">Medium</button><button type="button" data-rate="4" aria-pressed="false">Fast</button><button type="button" class="stop" id="stop">Pause</button></div>`;
}

export function pages(c) {
  const gap = (what) => `<mark>${what}</mark>`;
  const phone = c.phone ? `<a href="tel:+91${c.phone}">+91 ${c.phone.slice(0, 5)} ${c.phone.slice(5)}</a>` : gap('Phone number to come');
  const email = c.email ? `<a href="mailto:${c.email}">${c.email}</a>` : gap('Email to come');
  const dated = `<p class="dated">Last updated ${c.updated}</p>`;
  const reach = `Call ${phone} or write to ${email}.`;
  const table = c.fees.length
    ? `<div class="scroll"><table><thead><tr><th scope="col">Batch</th>${['Monthly', 'Quarterly', '6 months', 'Yearly'].map((t) => `<th scope="col">${t}</th>`).join('')}</tr></thead><tbody>${c.fees.map((f) => `<tr><th scope="row">${f.batch}</th>${[1, 3, 6, 12].map((n) => `<td>${rupees(f.month * n)}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`
    : `<p>${gap('Each batch’s fee to come')}</p>`;

  return {
    index: {
      title: c.name, about: `${c.subject} classes with ${c.teacher}.`,
      body: `<section class="hero"><div class="say"><h1>${c.name}</h1><p class="lead">Learn ${c.subject} with ${c.teacher}, in small batches through the week.</p>
<p class="acts">${c.phone ? `<a class="btn" href="tel:+91${c.phone}">Call about joining</a>` : '<a class="btn" href="/contact">Ask about joining</a>'}<a class="btn quiet" href="/fees">See the fees</a></p></div>
<div class="play">${ring()}</div></section>
<section class="row"><h2>Sixteen beats, and always back to the first</h2><div><p>The circle above is teentaal, the rhythm most Kathak is danced to. The big dot is sam, the first beat. A dancer can go anywhere in between, as long as she lands there.</p><p>Beginners start by counting it. Try the three speeds: the same steps are practised slow, then twice as fast, then twice as fast again.</p></div></section>
<section class="row teacher"><h2>${c.teacher}</h2><div>${c.about.map((p) => `<p>${p}</p>`).join('')}</div></section>
<section class="row"><h2>For parents</h2><div><p>Each family gets the class app. It shows the timetable, attendance, notices and what is due.</p><p>Fees can be paid there by UPI, card or netbanking through Razorpay. The receipt arrives in the app.</p><p><a href="/fees">Fees for each batch</a></p></div></section>
<section class="ask"><h2>Ask about a batch</h2><p>${reach}</p></section>`,
    },
    fees: {
      title: 'Fees', about: `What classes at ${c.name} cost.`,
      body: `<p class="lead">You can pay for one month at a time, or for several together.</p>${table}
<p>All fees are in Indian rupees. Paying for longer costs the same for each month. If the fee goes up later, months you have already paid for stay paid.</p>
<h2>How to pay</h2><p>Open the class app, choose monthly, quarterly, 6 months or yearly, and pay by UPI, card, netbanking or wallet. Payments are handled by Razorpay. The payment is marked by itself and your receipt appears in the app.</p>
<p>See also <a href="/refunds">cancellation and refunds</a>.</p>`,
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
<h2>Classes</h2><p>Classes are taught in person. The days, time and place of each batch are given when a student joins and are shown in the class app. If a class is cancelled or moved, a notice is sent in the app.</p>
<h2>Students under 18</h2><p>A parent or guardian enrols the student, agrees to these terms and pays the fees.</p>
<h2>Fees</h2><p>Fees are for a calendar month and are due on the date shown in the app. They are listed on the <a href="/fees">fees page</a>. A new fee applies only to months that have not been paid for.</p>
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
<h2>Who else is involved</h2><ul><li>Razorpay handles online payments. It receives the student’s name, the phone number in the app and the amount. We receive the amount, the time and a reference number, never your card or bank details.</li><li>Cloudflare hosts this website and passes on the app’s updates. It cannot read the locked details.</li><li>Google delivers the app’s notifications.</li></ul>
<h2>Children</h2><p>Many students are under 18. We record a child’s details only when a parent or guardian enrols them.</p>
<h2>Your choices</h2><p>You can ask to see, correct or delete what we hold about you or your child. Records of payments may be kept for as long as tax law requires.</p>
<h2>This website</h2><p>It uses no cookies, forms or tracking.</p>
<h2>Questions and complaints</h2><p>Contact ${c.teacher}. ${reach}</p>${dated}`,
    },
    delivery: {
      title: 'Shipping and delivery', about: `${c.name} teaches in person and ships nothing.`,
      body: `<p class="lead">We do not sell or ship any goods.</p><p>Fees pay for ${c.subject} classes, taught in person on the days of the student’s batch. After an online payment, the receipt appears in the class app, usually within a few minutes.</p><p>If a payment has left your account and no receipt has come by the next day, tell us. ${reach}</p>`,
    },
    contact: {
      title: 'Contact us', about: `How to reach ${c.name}.`,
      body: `<p class="lead">For joining, fees, refunds or anything else, ask for ${c.teacher}.</p><table class="facts big"><tbody><tr><th scope="row">Phone</th><td>${phone}</td></tr><tr><th scope="row">Email</th><td>${email}</td></tr>${c.address ? `<tr><th scope="row">Address</th><td>${c.address}</td></tr>` : ''}</tbody></table>`,
    },
  };
}
