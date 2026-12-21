/* OpenPay service worker.
   Fresh when online, cached when not.
   Same origin GETs are network first: a visitor with connectivity always
   gets the current version and the response replaces the cached copy.
   Offline, the cache answers. Each deploy ships a new CACHE id and the old
   cache is deleted only after the new one is fully written. */

const CACHE = 'openpay-v47';

const SHELL = [
  './',
  './index.html',
  './app.html',
  './webapp.js',
  './styles.css',
  './app.js',
  './vendor/qrcode.js',
  './manifest.webmanifest',
  './fonts/Inter-Regular.ttf',
  './fonts/SpaceGrotesk-Medium.ttf',
  './fonts/SpaceGrotesk-Bold.ttf',
  './icons/icon-192.png',
  './icons/icon-512.png',
  './icons/apple-touch-icon.png'
];

self.addEventListener('install', (e) => {
  e.waitUntil(
    caches.open(CACHE)
      .then((c) => c.addAll(SHELL))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // Online: always go to the network and bypass the browser HTTP cache.
  // Offline: fall back to the versioned cache written on the last visit.
  const init = req.mode === 'navigate' ? { cache: 'reload' } : { cache: 'no-store' };
  e.respondWith(
    fetch(req, init)
      .then((res) => {
        if (res && res.status === 200) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(req, copy));
        }
        return res;
      })
      .catch(async () => {
        // Versioned ?v= requests must still find the bare precached files.
        const hit = await caches.match(req, { ignoreSearch: true });
        if (hit) return hit;
        if (req.mode === 'navigate') {
          const path = new URL(req.url).pathname;
          const shell = path.endsWith('/app.html') ? './app.html' : './index.html';
          return caches.match(shell);
        }
        return Response.error();
      })
  );
});
