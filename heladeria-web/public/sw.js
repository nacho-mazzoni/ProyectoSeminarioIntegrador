/*
 * Service worker de Rumba Habana: solo para las notificaciones push de los pedidos
 * (plan_avisos_cliente.md, fase 4). No cachea nada: la tienda funciona igual sin él.
 */
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("push", (event) => {
  let datos = {};
  try {
    datos = event.data ? event.data.json() : {};
  } catch {
    datos = { cuerpo: event.data ? event.data.text() : "" };
  }
  const titulo = datos.titulo || "Rumba Habana";
  event.waitUntil(
    Promise.all([
      self.registration.showNotification(titulo, {
        body: datos.cuerpo || "",
        icon: "/icon.png",
        tag: datos.tag || "rumba-habana",
        renotify: true,
        data: { url: datos.url || "/orders" },
      }),
      // Las pestañas abiertas de /orders recargan sus pedidos.
      self.clients.matchAll({ type: "window", includeUncontrolled: true })
        .then((clientes) => clientes.forEach((c) => c.postMessage({ tipo: "rumba-push", datos }))),
    ]),
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const destino = new URL((event.notification.data && event.notification.data.url) || "/orders", self.location.origin).href;
  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clientes) => {
      for (const c of clientes) {
        if (c.url.startsWith(self.location.origin) && "focus" in c) {
          return (c.navigate ? c.navigate(destino) : Promise.resolve(c)).then((v) => (v || c).focus());
        }
      }
      return self.clients.openWindow(destino);
    }),
  );
});
