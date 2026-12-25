// What moves because somebody asked it to: the short dance video, and the footwork count.
const film = () => {
  const v = document.querySelector('.film video'), b = document.querySelector('.play');
  if (!v) return;
  let wanted = !matchMedia('(prefers-reduced-motion: reduce)').matches;
  const say = () => { b.textContent = v.paused ? 'Play' : 'Pause'; b.setAttribute('aria-label', `${b.textContent} the video`); };
  v.addEventListener('play', say); v.addEventListener('pause', say);
  b.addEventListener('click', () => { wanted = v.paused; if (wanted) v.play(); else v.pause(); });
  new IntersectionObserver(([e]) => { if (e.isIntersecting && wanted) v.play().catch(() => {}); else v.pause(); }, { threshold: 0.4 }).observe(v);
};
const tatkar = () => {
  const box = document.querySelector('.tatkar'); if (!box) return;
  const beats = [...box.querySelectorAll('.beats li')], buttons = [...box.querySelectorAll('button')];
  let timer, at = -1;
  const stop = () => { clearInterval(timer); timer = undefined; at = -1; for (const x of [...beats, ...buttons]) { x.classList.remove('on'); x.removeAttribute('aria-pressed'); } box.classList.remove('going'); };
  const step = () => { if (!box.isConnected) return stop(); beats[at]?.classList.remove('on'); at = (at + 1) % beats.length; beats[at].classList.add('on'); };
  for (const b of buttons) b.addEventListener('click', () => {
    const same = b.getAttribute('aria-pressed'); stop(); if (same) return;
    b.setAttribute('aria-pressed', 'true'); box.classList.add('going'); step(); timer = setInterval(step, 880 / b.dataset.times);
  });
  new IntersectionObserver(([e]) => { if (!e.isIntersecting) stop(); }).observe(box);
};
window.moves = () => { film(); tatkar(); };
window.moves();
