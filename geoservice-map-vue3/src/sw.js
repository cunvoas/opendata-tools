import { precacheAndRoute } from 'workbox-precaching';
import { registerRoute } from 'workbox-routing';
import { NetworkFirst, CacheFirst } from 'workbox-strategies';
import { ExpirationPlugin } from 'workbox-expiration';
import { CacheableResponsePlugin } from 'workbox-cacheable-response';

precacheAndRoute(self.__WB_MANIFEST);

const MATOMO_BASE = 'https://asso.autmel.ovh/audience';
const ALLOWED_API_HOSTS = new Set(['api-adresse.data.gouv.fr', 'geo.api.gouv.fr']);
const ALLOWED_TILE_HOST_RE = /^[a-c]\.tile\.openstreetmap\.org$/i;

// ——— matomo proxy ———
// Intercepts same-origin /matomo.js and /matomo.php,
// forwards to remote server without leaking same-origin headers/credentials.
self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (url.origin !== self.location.origin) return;

  let remoteUrl = null;
  if (url.pathname === '/matomo.js' && event.request.method === 'GET') {
    remoteUrl = MATOMO_BASE + '/matomo.js';
  } else if (url.pathname === '/matomo.php' && (event.request.method === 'GET' || event.request.method === 'POST')) {
    remoteUrl = MATOMO_BASE + '/matomo.php' + url.search;
  }
  if (!remoteUrl) return;

  const forwardHeaders = new Headers();
  const ct = event.request.headers.get('Content-Type');
  if (ct) forwardHeaders.set('Content-Type', ct);

  event.respondWith(
    (async () => {
      try {
        const body = event.request.method === 'POST' ? await event.request.arrayBuffer() : undefined;
        return await fetch(remoteUrl, {
          method: event.request.method,
          headers: forwardHeaders,
          body,
          credentials: 'omit'
        });
      } catch (err) {
        console.error(`[SW/MATOMO] FAILED ${url.pathname}`, err);
        return new Response('', { status: 502 });
      }
    })()
  );
});

// ——— runtime caching ———
registerRoute(
  ({ url }) => /^https:\/\/asso\.autmel\.ovh\/audience\/matomo\.js$/i.test(url.href),
  new NetworkFirst({
    cacheName: 'matomo-tracker-remote',
    networkTimeoutSeconds: 5,
    plugins: [
      new CacheableResponsePlugin({ statuses: [200] }),
      new ExpirationPlugin({ maxEntries: 1, maxAgeSeconds: 86400 })
    ]
  })
);

registerRoute(
  ({ url }) => url.protocol === 'https:' && ALLOWED_API_HOSTS.has(url.hostname),
  new NetworkFirst({
    cacheName: 'api-cache',
    plugins: [
      new CacheableResponsePlugin({ statuses: [200] }),
      new ExpirationPlugin({ maxEntries: 100, maxAgeSeconds: 60 * 60 * 24 * 7 })
    ]
  })
);

registerRoute(
  ({ url }) => url.protocol === 'https:' && ALLOWED_TILE_HOST_RE.test(url.hostname),
  new CacheFirst({
    cacheName: 'tiles-cache',
    plugins: [
      new CacheableResponsePlugin({ statuses: [0, 200] }),
      new ExpirationPlugin({ maxEntries: 500, maxAgeSeconds: 60 * 60 * 24 * 30 })
    ]
  })
);
