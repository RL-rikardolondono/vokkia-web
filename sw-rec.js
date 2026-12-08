/* Vokkia · service worker solo para recordatorios/cobros (avisos push con la app cerrada).
   Separado de sw.js (que maneja los mensajes por FCM), con su propia suscripción. */
self.addEventListener('install', e => self.skipWaiting());
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('push', e => {
  let d = {};
  try { d = e.data ? e.data.json() : {}; } catch (x) { d = { texto: e.data ? e.data.text() : '' }; }
  e.waitUntil(self.registration.showNotification(d.titulo || 'Vokkia', {
    body: d.texto || 'Tiene un recordatorio.',
    icon: 'icon-192.png',
    badge: 'icon-192.png',
    tag: d.tag || 'vokkia-rec',
    renotify: true,
    data: { url: d.url || 'https://vokkia.com' }
  }));
});
self.addEventListener('notificationclick', e => {
  e.notification.close();
  const url = (e.notification.data || {}).url || 'https://vokkia.com';
  e.waitUntil(clients.matchAll({ type: 'window', includeUncontrolled: true }).then(cs => {
    for (const c of cs) { if ('focus' in c) return c.focus(); }
    return clients.openWindow(url);
  }));
});
