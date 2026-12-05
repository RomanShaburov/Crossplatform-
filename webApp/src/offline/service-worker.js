const scope = self.registration.scope;
const cachePrefix = `wikidata-shell:${scope}:`;
const cacheName = cachePrefix + "__BUILD_VERSION__";
const assets = /* __BUILD_ASSETS__ */ [];

self.addEventListener("install", event => {
    event.waitUntil(caches.open(cacheName).then(cache => cache.addAll(assets)));
});

self.addEventListener("activate", event => {
    event.waitUntil((async () => {
        const obsolete = (await caches.keys()).filter(key => key.startsWith(cachePrefix) && key !== cacheName);
        await Promise.all(obsolete.map(key => caches.delete(key)));
        await self.clients.claim();
    })());
});

self.addEventListener("fetch", event => {
    const request = event.request;
    if (request.method !== "GET" || !request.url.startsWith(scope)) return;
    event.respondWith((async () => {
        const cache = await caches.open(cacheName);
        const key = request.mode === "navigate" ? new URL("index.html", scope).href : request;
        return (await cache.match(key)) || fetch(request);
    })());
});
