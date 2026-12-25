// The teentaal ring: one animation is the clock, and the beats follow it.
window.cycle = () => {
  const taal = document.getElementById('taal');
  if (!taal) return;
  const bols = taal.dataset.bols.split('|').map((b) => b.split(' '));
  const beats = [...taal.querySelectorAll('.beat')], [big, small] = taal.querySelector('.now').children;
  const speeds = [...document.querySelectorAll('.tempo [data-rate]')], stop = document.getElementById('stop');
  const ROUND = 19200; // One slow round: 1.2 seconds a beat.
  const sweep = taal.querySelector('.sweep').animate([{ strokeDashoffset: 1 }, { strokeDashoffset: 0 }], { duration: ROUND, iterations: Infinity });
  sweep.playbackRate = 2;
  let last = -1, frame = 0;
  const draw = () => {
    const b = Math.floor((((sweep.currentTime ?? 0) % ROUND) / ROUND) * 16) % 16;
    if (b !== last) {
      beats.forEach((g, i) => { g.classList.toggle('on', i === b); g.classList.toggle('done', i < b); });
      [big.textContent, small.textContent] = bols[b];
      last = b;
    }
    frame = sweep.playState === 'running' && taal.isConnected ? requestAnimationFrame(draw) : 0;
  };
  const say = () => { stop.textContent = sweep.playState === 'running' ? 'Pause' : 'Play'; };
  const run = (yes) => { if (yes) { sweep.play(); if (!frame) frame = requestAnimationFrame(draw); } else sweep.pause(); say(); };
  speeds.forEach((s) => s.addEventListener('click', () => {
    speeds.forEach((x) => x.setAttribute('aria-pressed', x === s));
    sweep.playbackRate = Number(s.dataset.rate); run(true);
  }));
  stop.addEventListener('click', () => run(sweep.playState !== 'running'));
  draw();
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) run(false);
};
window.cycle();
