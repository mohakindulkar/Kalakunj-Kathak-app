// The short dance video: plays while it is on screen, unless the visitor stopped it or asked for less motion.
window.film = () => {
  const v = document.querySelector('.film video'), b = document.querySelector('.play');
  if (!v) return;
  let wanted = !matchMedia('(prefers-reduced-motion: reduce)').matches;
  const say = () => { b.textContent = v.paused ? 'Play' : 'Pause'; b.setAttribute('aria-label', `${b.textContent} the video`); };
  v.addEventListener('play', say); v.addEventListener('pause', say);
  b.addEventListener('click', () => { wanted = v.paused; if (wanted) v.play(); else v.pause(); });
  new IntersectionObserver(([e]) => { if (e.isIntersecting && wanted) v.play().catch(() => {}); else v.pause(); }, { threshold: 0.4 }).observe(v);
};
window.film();
