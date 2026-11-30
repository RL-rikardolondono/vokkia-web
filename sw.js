// Vokkia: service worker mínimo (siempre usa la versión más nueva de la red)
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', () => {});
