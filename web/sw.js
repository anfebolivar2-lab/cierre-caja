const VERSION = "cierre-caja-v2";

self.addEventListener("install", (e) => {
  e.waitUntil((async () => {
    const cache = await caches.open(VERSION);
    await Promise.allSettled(["./", "index.html", "manifest.json", "icon-192.png"].map((url) => cache.add(url)));
    await self.skipWaiting();
  })());
});

self.addEventListener("activate", (e) => {
  e.waitUntil((async () => {
    const nombres = await caches.keys();
    await Promise.all(nombres
      .filter((nombre) => nombre.startsWith("cierre-caja") && nombre !== VERSION)
      .map((nombre) => caches.delete(nombre)));
    await self.clients.claim();
  })());
});

self.addEventListener("fetch", (e) => {
  if (e.request.method !== "GET" || new URL(e.request.url).origin !== self.location.origin) return;

  e.respondWith((async () => {
    let temporizador;
    try {
      const respuesta = await Promise.race([
        fetch(e.request, { cache: "no-store" }),
        new Promise((_, rechazar) => {
          temporizador = setTimeout(() => rechazar(new Error("Tiempo de espera agotado")), 3000);
        })
      ]);
      clearTimeout(temporizador);
      if (respuesta.ok) {
        const copia = respuesta.clone();
        e.waitUntil(caches.open(VERSION).then((cache) => cache.put(e.request, copia)).catch(() => {}));
      }
      return respuesta;
    } catch (_) {
      clearTimeout(temporizador);
      return (await caches.match(e.request)) || (await caches.match("./")) || Response.error();
    }
  })());
});
