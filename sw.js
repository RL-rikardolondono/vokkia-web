// Vokkia: service worker (siempre usa la versión más nueva de la red) + avisos con la app cerrada
importScripts('https://www.gstatic.com/firebasejs/10.12.2/firebase-app-compat.js');
importScripts('https://www.gstatic.com/firebasejs/10.12.2/firebase-messaging-compat.js');
firebase.initializeApp({apiKey:"AIzaSyDRvwjt2kEpizMur5UApCYsRKx53eQIbRs",authDomain:"vokkia.firebaseapp.com",projectId:"vokkia",storageBucket:"vokkia.firebasestorage.app",messagingSenderId:"780118996931",appId:"1:780118996931:web:ef6b9112367ec7d5ea6f76"});
const mensajeria = firebase.messaging();

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', () => {});

mensajeria.onBackgroundMessage(async (p) => {
  const d = (p && p.data) || {};
  if (d.what && d.what !== 'msg') return;
  // Si Vokkia está abierta y visible, ella misma avisa
  const vent = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
  if (vent.some(c => c.visibilityState === 'visible')) return;
  let cuerpo = (d.content || '').trim();
  const llamada = d.webrtc === 'started';
  if (llamada) cuerpo = '📞 Llamada entrante. Toque para contestar';
  else if (!cuerpo) cuerpo = /image/.test(d.mime || '') ? '📷 Foto' : (/audio/.test(d.mime || '') ? '🎤 Nota de voz' : '📎 Nuevo mensaje');
  return self.registration.showNotification(llamada ? 'Vokkia · Llamada' : 'Vokkia', {
    body: cuerpo.slice(0, 140),
    icon: 'icon-192.png',
    badge: 'icon-192.png',
    tag: d.topic || 'vokkia',
    renotify: true,
    requireInteraction: llamada,
    vibrate: llamada ? [400, 200, 400, 200, 400] : [200],
    data: { topic: d.topic || '' }
  });
});

self.addEventListener('notificationclick', (e) => {
  e.notification.close();
  e.waitUntil((async () => {
    const vent = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const c of vent) { if (c.url.startsWith(self.location.origin)) return c.focus(); }
    return self.clients.openWindow('/');
  })());
});
