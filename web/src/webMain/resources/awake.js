// Keeps the screen on while the deck is open. Browsers allow a wake lock only on secure pages, and a page
// from a PC at home is not one. There a silent, invisible video that loops does the same job.
(() => {
  const canLock = window.isSecureContext && 'wakeLock' in navigator;
  let video;

  async function stayAwake() {
    if (document.visibilityState !== 'visible') return;
    if (canLock) {
      await navigator.wakeLock.request('screen').catch(() => {});
      return;
    }
    if (!video) {
      video = document.createElement('video');
      video.src = 'awake.mp4';
      video.muted = true;
      video.loop = true;
      video.playsInline = true;
      video.setAttribute('playsinline', '');
      video.setAttribute('aria-hidden', 'true');
      video.style.cssText = 'position:fixed;width:1px;height:1px;opacity:.01;pointer-events:none';
      document.body.appendChild(video);
    }
    video.play().catch(() => {});
  }

  // A video may only start after a touch, and it stops when the page goes to the background.
  document.addEventListener('pointerup', () => { if (canLock || !video || video.paused) stayAwake(); }, true);
  document.addEventListener('visibilitychange', stayAwake);
  if (canLock) stayAwake();
  document.addEventListener('contextmenu', event => event.preventDefault());
})();
