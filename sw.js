// Léana parle — fonctionne hors ligne une fois les pictogrammes vus une fois
const APP = "leana-app-v30", PICTOS = "leana-pictos";
const SHELL = ["./", "index.html", "manifest.webmanifest", "icon-192.png", "icon-512.png",
  "pictos/aide.jpg","pictos/attendre.jpg","pictos/bebe.jpg","pictos/cartable.jpg","pictos/chaud.jpg","pictos/chausson.jpg","pictos/chaussure.jpg","pictos/colere.jpg","pictos/content.jpg","pictos/encore.jpg","pictos/fatigue.jpg","pictos/fini.jpg","pictos/froid.jpg","pictos/gommette.jpg","pictos/gourde.jpg","pictos/je.jpg","pictos/jouer.jpg","pictos/jus.jpg","pictos/kiki.jpg","pictos/mal.jpg","pictos/marcher.jpg","pictos/pasfatigue.jpg","pictos/peur.jpg","pictos/plusplus.jpg","pictos/triste.jpg","pictos/tu.jpg","pictos/ventre.jpg","photos/elsa.jpg","photos/gabin.jpg","photos/milan.jpg","photos/leana.jpg","photos/maman.jpg","photos/mamie.jpg","photos/mamie-jojo.jpg","photos/papa.jpg","photos/papi.jpg","photos/sushi.jpg","photos/tata-elise.jpg","photos/tata-elise-papa.jpg","photos/tata-lucie.jpg","photos/tonton-xavier.jpg","photos/tata-marine.jpg","photos/tonton-mickael.jpg","photos/tonton-guillaume.jpg"];
self.addEventListener("install", e => { e.waitUntil(caches.open(APP).then(c => c.addAll(SHELL))); self.skipWaiting(); });
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(k => Promise.all(k.filter(n => n !== APP && n !== PICTOS).map(n => caches.delete(n)))));
  self.clients.claim();
});
self.addEventListener("fetch", e => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET") return;
  if (u.hostname.endsWith("arasaac.org")) {          // pictogrammes et recherches : cache d'abord
    e.respondWith(caches.open(PICTOS).then(async c => {
      const hit = await c.match(e.request); if (hit) return hit;
      const r = await fetch(e.request); if (r.ok || r.type === "opaque") c.put(e.request, r.clone()); return r;
    }));
    return;
  }
  if (u.origin === location.origin) {                 // l'appli : réseau d'abord, cache si hors ligne
    e.respondWith(fetch(e.request,{cache:"no-cache"}).then(r => { const cp = r.clone(); caches.open(APP).then(c => c.put(e.request, cp)); return r; })
      .catch(() => caches.match(e.request).then(r => r || caches.match("index.html"))));
  }
});
