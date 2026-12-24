// Visita las pantallas principales después de reiniciar, así el primer cliente no espera el arranque en frío.
// Lo corre deploy/actualizar.sh dentro del contenedor "frontend". Solo lee: no crea ni cambia nada.
const WEB = "http://127.0.0.1:3000";
const API = "http://backend:8080/api";
const visitar = (url) => fetch(url, { signal: AbortSignal.timeout(15000) }).then(async (r) => { await r.arrayBuffer(); return r; });

(async () => {
  const productos = await fetch(`${API}/productos`).then((r) => r.json()).catch(() => []);
  const paginas = ["/", "/catalog", "/sabores", `/products/${productos[0]?.idProducto ?? 1}`, "/cart", "/checkout", "/orders",
    "/login", "/register", "/admin", "/admin/mostrador", "/admin/caja", "/admin/pedidos"];
  const consultas = ["/productos", "/categorias", "/sabores", "/sabores/mas-pedidos", "/adicionales", "/zonas-envio"];
  let fallas = 0;
  for (let vuelta = 0; vuelta < 3; vuelta++) {
    for (const url of [...paginas.map((p) => WEB + p), ...consultas.map((c) => API + c)]) {
      await visitar(url).then((r) => { if (r.status >= 500) throw new Error(r.status); }).catch((e) => { fallas++; console.log(`  ${url}: ${e.message}`); });
    }
  }
  console.log(fallas ? `Algunas pantallas no respondieron (${fallas}).` : "Pantallas listas.");
})();
