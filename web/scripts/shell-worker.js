const allowed = new Set(paths);
self.addEventListener('install',event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll(paths)));
});
self.addEventListener('activate',event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key =>
    key.startsWith('pekmen-shell-') && key !== cacheName).map(key => caches.delete(key)))));
});
self.addEventListener('fetch',event => {
  const url = new URL(event.request.url);
  if(event.request.method !== 'GET' || url.origin !== self.location.origin ||
      url.search || !allowed.has(url.pathname) || event.request.headers.has('authorization')) return;
  event.respondWith(caches.open(cacheName).then(async cache =>
    (await cache.match(url.pathname)) || fetch(event.request)));
});
