/* global self, caches, fetch */
const SERA_CACHE="sera-pwa-public-v1";
const SERA_OFFLINE="/pwa/offline.html";
self.addEventListener("install",event=>{event.waitUntil(caches.open(SERA_CACHE).then(cache=>cache.add(SERA_OFFLINE)));});
self.addEventListener("activate",event=>{event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(key=>key.startsWith("sera-pwa-public-")&&key!==SERA_CACHE).map(key=>caches.delete(key)))));});
// Never cache authenticated HTML, API, messages, user media, signed URLs or POSTs.
self.addEventListener("fetch",event=>{
 const request=event.request;
 if(request.method!=="GET"||request.mode!=="navigate"||new URL(request.url).origin!==self.location.origin)return;
 event.respondWith(fetch(request).catch(async()=> (await caches.match(SERA_OFFLINE))||new Response("Sera is offline. Reconnect and try again.",{status:503,headers:{"Content-Type":"text/plain"}})));
});
