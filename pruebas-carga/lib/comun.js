// Helpers shared by the load scenarios (plan_pruebas.md, section "Pruebas de carga y estrés").
// They run inside the docker network of docker-compose.e2e.yml: never against production.
import http from "k6/http";
import { check, fail } from "k6";

export const API = __ENV.API_URL || "http://backend:8080/api";
export const WEB = __ENV.WEB_URL || "http://frontend:3000";

/** Demo users of db/seed (the E2E stack loads them). */
export const ADMIN = { email: "admin@heladeria.com", password: "admin123" };
export const CLIENTE = { email: "cliente@test.com", password: "password123" };

export function json(token, tags) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  return { headers, tags: tags || {} };
}

export function login(usuario) {
  const res = http.post(`${API}/auth/login`, JSON.stringify(usuario), json(null, { name: "login" }));
  if (res.status !== 200) fail(`login de ${usuario.email}: HTTP ${res.status}. ¿Está levantado el entorno E2E?`);
  return res.json("token");
}

/** A product by name, from the back office list (it also shows products without stock). */
export function producto(tokenAdmin, nombre) {
  const res = http.get(`${API}/admin/productos`, json(tokenAdmin, { name: "setup" }));
  if (res.status !== 200) fail(`no se pudieron leer los productos: HTTP ${res.status}`);
  const body = res.json();
  const lista = Array.isArray(body) ? body : body.content;
  const p = lista.find((x) => x.nombre === nombre);
  if (!p) fail(`no está el producto "${nombre}" de los datos de demo`);
  return p;
}

/** Sets a product's stock (PUT with the whole product, as the back office does). Returns the previous stock. */
export function fijarStock(tokenAdmin, p, stock) {
  const body = {
    nombre: p.nombre,
    stockEnvases: stock,
    stockEnvasesAnterior: stockActual(tokenAdmin, p.idProducto),
    precioBase: p.precioBase,
    maxSabores: p.maxSabores,
    maxBochas: p.maxBochas,
    precioPorBocha: p.precioPorBocha,
    gramosPorUnidad: p.gramosPorUnidad,
    gramosPorBocha: p.gramosPorBocha,
    idCategoria: p.categoria.idCategoria,
    idsSabor: (p.sabores || []).map((s) => s.idSabor),
  };
  const res = http.put(`${API}/admin/productos/${p.idProducto}`, JSON.stringify(body), json(tokenAdmin, { name: "setup" }));
  if (res.status !== 200) fail(`no se pudo fijar el stock de ${p.nombre}: HTTP ${res.status} ${res.body}`);
  return p.stockEnvases;
}

/** Current stock, read as the back office does (the public API hides a product without stock). */
export function stockActual(tokenAdmin, idProducto) {
  const res = http.get(`${API}/admin/productos`, json(tokenAdmin, { name: "setup" }));
  if (res.status !== 200) fail(`no se pudo leer el stock: HTTP ${res.status}`);
  const body = res.json();
  const lista = Array.isArray(body) ? body : body.content;
  return lista.find((x) => x.idProducto === idProducto).stockEnvases;
}

/** An online order of one product, paid with (simulated) Mercado Pago. */
export function pedidoOnline(tokenCliente, p, tags) {
  const detalle = { idProducto: p.idProducto, cantidad: 1 };
  const sabor = (p.sabores || []).find((s) => s.disponible !== false);
  if (p.maxSabores > 0 && sabor) detalle.idsSabor = [sabor.idSabor];
  return http.post(
    `${API}/pedidos`,
    JSON.stringify({ metodoEntrega: "retiro", metodoPago: "mercado_pago", detalles: [detalle] }),
    json(tokenCliente, Object.assign({ name: "crear pedido" }, tags)),
  );
}

/** What Mercado Pago does when the payment ends (the e2e profile reads id N as "order N approved"). */
export function aprobarPago(idPedido, tags) {
  return http.post(
    `${API}/pagos/notificacion`,
    JSON.stringify({ type: "payment", data: { id: String(idPedido) } }),
    json(null, Object.assign({ name: "webhook MP" }, tags)),
  );
}

/** Opens the till if it is closed. Returns true when this run opened it (so teardown closes it). */
export function abrirCajaSiEstaCerrada(tokenAdmin) {
  const actual = http.get(`${API}/caja/turno-actual`, json(tokenAdmin, { name: "setup" }));
  if (actual.status === 200) return false;
  const res = http.post(`${API}/caja/turnos`, JSON.stringify({ fondoInicial: 0 }), json(tokenAdmin, { name: "setup" }));
  if (res.status !== 200 && res.status !== 201) fail(`no se pudo abrir la caja: HTTP ${res.status} ${res.body}`);
  return true;
}

export function cerrarCaja(tokenAdmin) {
  const actual = http.get(`${API}/caja/turno-actual`, json(tokenAdmin, { name: "setup" }));
  if (actual.status !== 200) return;
  const res = http.post(
    `${API}/caja/turno-actual/cierre`,
    JSON.stringify({ efectivoContado: actual.json("efectivoEsperado"), notas: "Cierre de la prueba de carga" }),
    json(tokenAdmin, { name: "setup" }),
  );
  check(res, { "la caja de la prueba se cerró": (r) => r.status === 200 });
}

/** A counter sale paid in cash, without invoice (the flavours are loaded later, as in the shop). */
export function ventaMostrador(tokenAdmin, p, tags) {
  const detalle = { idProducto: p.idProducto, cantidad: 1 };
  if (p.maxBochas) detalle.cantidadBochas = 1;
  return http.post(
    `${API}/mostrador/ventas`,
    JSON.stringify({ metodoPago: "efectivo", montoRecibido: 100000, facturar: false, detalles: [detalle] }),
    json(tokenAdmin, Object.assign({ name: "venta mostrador" }, tags)),
  );
}

/** A customer looking at the menu: catalogue, categories, flavours and one product. */
export function mirarCatalogo(tags) {
  const t = (name) => ({ tags: Object.assign({ name }, tags) });
  const productos = http.get(`${API}/productos`, t("GET /productos"));
  check(productos, { "catálogo 200": (r) => r.status === 200 });
  http.get(`${API}/categorias`, t("GET /categorias"));
  http.get(`${API}/sabores`, t("GET /sabores"));
  const body = productos.status === 200 ? productos.json() : [];
  const lista = Array.isArray(body) ? body : body.content || [];
  if (lista.length > 0) {
    const p = lista[Math.floor(Math.random() * lista.length)];
    check(http.get(`${API}/productos/${p.idProducto}`, t("GET /productos/{id}")), { "detalle 200": (r) => r.status === 200 });
  }
}
