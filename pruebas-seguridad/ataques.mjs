// Intenta romper el sistema como lo haría un cliente malicioso o un atacante. SOLO contra el entorno E2E (base descartable).
// Uso, desde la raíz (con el entorno E2E levantado):  node pruebas-seguridad/ataques.mjs
import crypto from "node:crypto";

const API = process.env.API_URL ?? "http://localhost:8180/api";
const WEB = process.env.WEB_URL ?? "http://localhost:3100";
const JWT_E2E = "e2e-solo-pruebas-0123456789abcdef0123456789abcdef"; // el de docker-compose.e2e.yml
if (!/^http:\/\/localhost:/.test(API)) throw new Error("Solo contra un entorno de prueba en esta PC");

let ok = 0;
const fallas = [];
function esperar(nombre, condicion, detalle = "") {
  if (condicion) ok++; else fallas.push(`${nombre}${detalle ? ` → ${detalle}` : ""}`);
  console.log(`${condicion ? "  resiste" : "  FALLA  "}  ${nombre}${condicion ? "" : `  ${detalle}`}`);
}
async function pedir(metodo, ruta, { token, cuerpo, crudo, headers } = {}) {
  const res = await fetch(ruta.startsWith("http") ? ruta : API + ruta, {
    method: metodo, redirect: "manual",
    headers: { "Content-Type": "application/json", ...(token && { Authorization: `Bearer ${token}` }), ...headers },
    body: crudo ?? (cuerpo === undefined ? undefined : JSON.stringify(cuerpo)),
  });
  const texto = await res.text();
  let json = null;
  try { json = JSON.parse(texto); } catch { /* no es JSON */ }
  return { status: res.status, json, texto, headers: res.headers };
}
const rechaza = (nombre, r, ...estados) => esperar(nombre, estados.includes(r.status), `HTTP ${r.status} ${r.texto.slice(0, 140)}`);
/** Rechazado con un 4xx y sin mostrar detalles internos. */
const limpio = (nombre, r) => esperar(nombre, r.status >= 400 && r.status < 500 && !/Exception|org\.|SQL|jdbc|at com\./.test(r.texto), `HTTP ${r.status} ${r.texto.slice(0, 160)}`);

const s = Date.now().toString(36);
const entrar = async (email, password) => (await pedir("POST", "/auth/login", { cuerpo: { email, password } })).json?.token;
const registrar = async (email) => (await pedir("POST", "/auth/register", { cuerpo: { email, password: "Prueba123" } })).json;
const admin = await entrar("admin@heladeria.com", "admin123");
const victima = await entrar("cliente@test.com", "password123");
const atacante = await registrar(`atacante${s}@example.com`);
const tk = atacante.token;
const rolCajero = (await pedir("GET", "/admin/roles", { token: admin })).json.find((r) => r.nombreRol === "Cajero").idRol;
await pedir("POST", "/admin/usuarios", { token: admin, cuerpo: { email: `cajero${s}@example.com`, password: "Prueba123", idRol: rolCajero } });
const cajero = await entrar(`cajero${s}@example.com`, "Prueba123");
// Con la caja cerrada la tienda rechaza todo pedido: los ataques "resistirían" sin probar nada.
await pedir("POST", "/caja/turnos", { token: admin, cuerpo: { fondoInicial: 0 } });
if (!(await pedir("GET", "/tienda/estado")).json.abierta) throw new Error("La tienda online está cerrada");
const productos = (await pedir("GET", "/admin/productos", { token: admin })).json;
const palito = productos.find((p) => p.nombre === "Palito de Crema");
const sabor = palito.sabores?.find((x) => x.disponible)?.idSabor ?? (await pedir("GET", "/sabores")).json[0].idSabor;
const linea = (cantidad) => ({ idProducto: palito.idProducto, cantidad, idsSabor: [sabor] });
const compra = (detalles, extra) => ({ metodoEntrega: "retiro", metodoPago: "transferencia", detalles, ...extra });
const stock = async () => (await pedir("GET", "/admin/productos", { token: admin })).json.find((p) => p.idProducto === palito.idProducto).stockEnvases;

console.log("\n1. Entrar sin permiso");
for (const [m, r] of [["GET", "/admin/usuarios"], ["GET", "/admin/pedidos"], ["GET", "/pedidos"], ["POST", "/mostrador/ventas"], ["PUT", "/tienda/estado"], ["GET", "/caja/turnos"], ["GET", "/notificaciones/stream"], ["GET", "/auth/me"], ["GET", "/actuator/env"], ["GET", "/v3/api-docs"]])
  rechaza(`sin sesión: ${m} ${r}`, await pedir(m, r), 401);
for (const [m, r] of [["GET", "/admin/usuarios"], ["GET", "/admin/pedidos"], ["GET", "/admin/reportes/dashboard"], ["POST", "/mostrador/ventas"], ["POST", "/caja/turnos"], ["PUT", "/tienda/estado"], ["GET", "/notificaciones/pendientes"], ["GET", "/jornadas/mias"], ["GET", "/admin/facturas"]])
  rechaza(`cliente en el panel: ${m} ${r}`, await pedir(m, r, { token: tk, cuerpo: m === "POST" ? {} : undefined }), 403);
for (const [m, r] of [["GET", "/admin/usuarios"], ["GET", "/admin/dashboard/stats"], ["GET", "/caja/turnos"], ["GET", "/admin/jornadas"], ["GET", "/admin/facturas"], ["POST", "/admin/sabores"], ["GET", "/pedidos"]])
  rechaza(`cajero en lo del administrador: ${m} ${r}`, await pedir(m, r, { token: cajero, cuerpo: m === "POST" ? {} : undefined }), 403);
for (const r of ["/admin/usuarios/", "//admin/usuarios", "/Admin/usuarios", "/productos/../admin/usuarios", "/productos/..;/admin/usuarios", "/admin/pedidos/..%2fusuarios", "/admin/usuarios.json"]) {
  const x = await pedir("GET", r, { token: tk });
  esperar(`truco en la dirección: ${r}`, x.status >= 400 && x.status < 500, `HTTP ${x.status}`);
}

console.log("\n2. Falsificar la sesión");
const b64 = (o) => Buffer.from(typeof o === "string" ? o : JSON.stringify(o)).toString("base64url");
const datos = { sub: "admin@heladeria.com", email: "admin@heladeria.com", rol: "Administrador", iat: Math.floor(Date.now() / 1000), exp: Math.floor(Date.now() / 1000) + 3600 };
const firmar = (d, clave, alg = "HS256") => { const c = `${b64({ alg, typ: "JWT" })}.${b64(d)}`; return `${c}.${crypto.createHmac("sha256", clave).update(c).digest("base64url")}`; };
rechaza("token sin firma (alg none)", await pedir("GET", "/admin/usuarios", { token: `${b64({ alg: "none" })}.${b64(datos)}.` }), 401);
rechaza("token firmado con otra clave", await pedir("GET", "/admin/usuarios", { token: firmar(datos, "otra-clave-0123456789abcdef0123456789abcdef") }), 401);
rechaza("token vencido", await pedir("GET", "/admin/usuarios", { token: firmar({ ...datos, exp: datos.iat - 3600 }, JWT_E2E) }), 401);
const [h, , f] = tk.split(".");
rechaza("token propio con los datos del administrador", await pedir("GET", "/admin/usuarios", { token: `${h}.${b64(datos)}.${f}` }), 401);
rechaza("rol inventado en un token válido (manda la base)", await pedir("GET", "/admin/usuarios", { token: firmar({ ...datos, sub: atacante.usuario.email, email: atacante.usuario.email }, JWT_E2E) }), 403);
rechaza("token de un usuario que no existe", await pedir("GET", "/admin/usuarios", { token: firmar({ ...datos, email: "nadie@example.com" }, JWT_E2E) }), 401);
rechaza("token basura", await pedir("GET", "/pedidos", { token: "a.b.c" }), 401);

console.log("\n3. Ver o tocar lo de otro cliente");
const deVictima = (await pedir("POST", "/pedidos", { token: victima, cuerpo: compra([linea(1)]) })).json;
esperar("(preparación) la víctima tiene un pedido", !!deVictima?.idPedido, JSON.stringify(deVictima));
rechaza("ver el pedido de otro", await pedir("GET", `/pedidos/${deVictima.idPedido}`, { token: tk }), 403, 404);
rechaza("cancelar el pedido de otro", await pedir("PATCH", `/pedidos/${deVictima.idPedido}/cancelar`, { token: tk }), 403, 404);
rechaza("bajar la factura de otro", await pedir("GET", `/pedidos/${deVictima.idPedido}/comprobantes`, { token: tk }), 403, 404);
const dir = (await pedir("POST", "/direcciones", { token: victima, cuerpo: { calle: "Privada", numero: "1", ciudad: "Santa Fe", idZona: 1 } })).json;
rechaza("borrar la dirección de otro", await pedir("DELETE", `/direcciones/${dir.idDireccion}`, { token: tk }), 400, 403, 404);
rechaza("mandar un pedido a la dirección de otro", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)], { metodoEntrega: "delivery", idDireccion: dir.idDireccion }) }), 400);
await pedir("POST", "/carrito/items", { token: victima, cuerpo: linea(1) });
const item = (await pedir("GET", "/carrito", { token: victima })).json.items[0];
rechaza("borrar del carrito de otro", await pedir("DELETE", `/carrito/items/${item.idItem ?? item.id}`, { token: tk }), 400, 403, 404);

console.log("\n4. Pagar menos o llevarse stock");
const p1 = (await pedir("POST", "/pedidos", { token: tk, cuerpo: { ...compra([{ ...linea(1), precioUnitHist: 0.01, precio: 0.01 }]), total: 0.01 } })).json;
esperar("precio y total inventados en el pedido", p1?.total >= palito.precioBase, `total ${p1?.total}`);
const antes = await stock();
for (const c of [0, -5, 1.5, "muchos", null]) limpio(`cantidad ${c}`, await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(c)]) }));
limpio("cantidad gigante", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(2147483647)]) }));
limpio("dos líneas que desbordan el número (stock negativo)", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(2147483647), linea(2147483647)]) }));
limpio("carrito con cantidad negativa", await pedir("POST", "/carrito/items", { token: tk, cuerpo: linea(-1) }));
limpio("5.000 líneas en un pedido", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra(Array.from({ length: 5000 }, () => linea(1))) }));
esperar("el stock no cambió con esos intentos", (await stock()) === antes, `${antes} → ${await stock()}`);
rechaza("promoción vencida", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)], { codigoPromocion: "EXPIRADA" }) }), 400);
rechaza("retiro en efectivo (no se ofrece)", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)], { metodoPago: "efectivo" }) }), 400);
rechaza("Mercado Pago apagado", await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)], { metodoPago: "mercado_pago" }) }), 400);
rechaza("marcar pagado el propio pedido", await pedir("PUT", `/admin/pedidos/${p1.idPedido}/estado`, { token: tk, cuerpo: { estado: "PAGADO" } }), 403);
const aviso = (id) => pedir("POST", "/pagos/notificacion", { cuerpo: { type: "payment", data: { id } } });
limpio("aviso de pago con id que no es número", await aviso("1 OR 1=1"));
await pedir("PATCH", `/pedidos/${p1.idPedido}/cancelar`, { token: tk });
const s1 = await stock();
await pedir("PATCH", `/pedidos/${p1.idPedido}/cancelar`, { token: tk });
esperar("cancelar dos veces no devuelve stock dos veces", (await stock()) === s1);
const p2 = (await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)]) })).json;
const s2 = await stock();
await Promise.all(Array.from({ length: 10 }, () => pedir("PATCH", `/pedidos/${p2.idPedido}/cancelar`, { token: tk })));
esperar("10 cancelaciones a la vez devuelven el stock una sola vez", (await stock()) === s2 + 1, `${s2} → ${await stock()}`);
const transfer = await pedir("POST", "/pedidos", { token: tk, cuerpo: compra([linea(1)]) });
await aviso(String(transfer.json.idPedido));
esperar("aviso de Mercado Pago no paga un pedido por transferencia", (await pedir("GET", `/pedidos/${transfer.json.idPedido}`, { token: tk })).json.estadoPago === "pendiente");

console.log("\n5. Subirse los permisos");
const reg = await pedir("POST", "/auth/register", { cuerpo: { email: `rol${s}@example.com`, password: "Prueba123", idRol: 1, rol: "Administrador", activo: true } });
esperar("registrarse como administrador", /cliente/i.test(JSON.stringify(reg.json?.usuario)) && !/administrador/i.test(JSON.stringify(reg.json?.usuario)), reg.texto.slice(0, 200));
rechaza("cajero que se sube a administrador", await pedir("PUT", `/admin/usuarios/${atacante.usuario.idUsuario}/rol`, { token: cajero, cuerpo: { idRol: 1 } }), 403);
const yo = (await pedir("GET", "/auth/me", { token: admin })).json;
rechaza("administrador que se saca su propio rol editándose", await pedir("PUT", `/admin/usuarios/${yo.idUsuario}`, { token: admin, cuerpo: { email: yo.email, password: "admin1234", idRol: rolCajero } }), 400);

console.log("\n6. Datos envenenados");
for (const q of ["' OR 1=1--", "%", "'; DROP TABLE pedido;--"]) {
  const r = await pedir("GET", `/productos?nombre=${encodeURIComponent(q)}`);
  esperar(`inyección SQL en el buscador: ${q}`, r.status === 200 && Array.isArray(r.json) && (q === "%" || r.json.length === 0), `HTTP ${r.status}`);
}
limpio("inyección SQL en el login", await pedir("POST", "/auth/login", { cuerpo: { email: "admin@heladeria.com' OR '1'='1", password: "x" } }));
limpio("inyección en el código de promoción", await pedir("GET", `/promociones/${encodeURIComponent("' OR '1'='1")}`));
limpio("JSON roto", await pedir("POST", "/auth/login", { crudo: "{\"email\":" }));
limpio("texto donde va un número", await pedir("GET", "/productos/abc"));
limpio("método no permitido", await pedir("DELETE", "/auth/login"));
limpio("tipo de contenido inesperado", await pedir("POST", "/auth/login", { crudo: "<x/>", headers: { "Content-Type": "application/xml" } }));
limpio("dirección que no existe", await pedir("GET", "/productos/1/nada"));
limpio("estado de pedido inventado", await pedir("PUT", `/admin/pedidos/${p1.idPedido}/estado`, { token: admin, cuerpo: { estado: "REGALADO" } }));
limpio("fecha inválida", await pedir("GET", "/caja/turnos?desde=ayer", { token: admin }));
const negativa = await pedir("GET", "/admin/reportes/pedidos?page=-1", { token: admin });
esperar("página negativa en el reporte (da la primera)", negativa.status === 200 && negativa.json.pedidos.length <= 200, `HTTP ${negativa.status}`);
const larga = "A".repeat(5000);
limpio("dirección larguísima", await pedir("POST", "/direcciones", { token: tk, cuerpo: { calle: larga, numero: "1", ciudad: "x", idZona: 1 } }));
limpio("contraseña de 5.000 letras", await pedir("POST", "/auth/register", { cuerpo: { email: `largo${s}@example.com`, password: `${larga}1` } }));
limpio("carácter nulo en un texto", await pedir("POST", "/direcciones", { token: tk, cuerpo: { calle: "a\u0000b", numero: "1", ciudad: "x", idZona: 1 } }));
limpio("borrar una categoría en uso", await pedir("DELETE", `/admin/categorias/${palito.categoria.idCategoria}`, { token: admin }));
limpio("zona de envío con costo negativo", await pedir("POST", "/admin/zonas-envio", { token: admin, cuerpo: { nombreZona: "Trampa", costoEnvio: -5000 } }));
limpio("agregado con precio negativo", await pedir("POST", "/admin/adicionales", { token: admin, cuerpo: { nombre: "Trampa", precioExtra: -5000, disponible: true } }));
limpio("push hacia la red interna (SSRF)", await pedir("POST", "/clientes/push-suscripciones", { token: tk, cuerpo: { endpoint: "http://postgres:5432/", keys: { p256dh: "x", auth: "y" } } }));
const grande = await pedir("GET", "/admin/reportes/pedidos?size=100000&periodo=mes", { token: admin });
esperar("página de reporte sin límite", grande.status === 400 || (grande.json?.pedidos ?? grande.json?.content ?? []).length <= 200, `HTTP ${grande.status}, ${grande.texto.length} bytes`);

console.log("\n7. Sesiones, claves y fuerza bruta");
const rob = await registrar(`robado${s}@example.com`);
await pedir("PUT", "/clientes/password", { token: rob.token, cuerpo: { passwordActual: "Prueba123", passwordNueva: "Nueva1234" } });
rechaza("sesión robada después de cambiar la contraseña", await pedir("GET", "/pedidos", { token: rob.token }), 401);
const nuevo = await entrar(`robado${s}@example.com`, "Nueva1234");
rechaza("(control) la sesión nueva funciona", await pedir("GET", "/pedidos", { token: nuevo }), 200);
await pedir("DELETE", "/clientes/cuenta", { token: nuevo });
rechaza("sesión de una cuenta eliminada", await pedir("GET", "/pedidos", { token: nuevo }), 401);
limpio("contraseña nueva demasiado débil", await pedir("PUT", "/clientes/password", { token: tk, cuerpo: { passwordActual: "Prueba123", passwordNueva: "123456" } }));
const cronometro = async (email) => {
  const t = [];
  for (let i = 0; i < 4; i++) { const a = performance.now(); await pedir("POST", "/auth/login", { cuerpo: { email, password: "Incorrecta1" } }); t.push(performance.now() - a); }
  return t.sort((a, b) => a - b)[1];
};
const existe = await cronometro(`cajero${s}@example.com`), noExiste = await cronometro(`fantasma${s}@example.com`);
esperar("el login no delata qué correos existen (por el tiempo)", noExiste > existe * 0.5, `existe ${existe.toFixed(0)} ms, no existe ${noExiste.toFixed(0)} ms`);
let r429 = 0;
for (let i = 0; i < 8; i++) if ((await pedir("POST", "/auth/login", { cuerpo: { email: `atacante${s}@example.com`, password: `mala${i}` } })).status === 429) r429++;
esperar("fuerza bruta a una cuenta", r429 > 0);
rechaza("esquivar el límite con otra IP inventada", await pedir("POST", "/auth/login", { cuerpo: { email: `atacante${s}@example.com`, password: "malaX" }, headers: { "X-Forwarded-For": "1.2.3.4" } }), 429);

console.log("\n8. Navegador");
const cors = await pedir("GET", "/productos", { headers: { Origin: "https://sitio-malo.example" } });
esperar("otro sitio no puede usar la API (CORS)", !cors.headers.get("access-control-allow-origin"), cors.headers.get("access-control-allow-origin") ?? "");
const web = await pedir("GET", `${WEB}/`);
esperar("la tienda limita a dónde se conecta la página (CSP)", /connect-src/.test(web.headers.get("content-security-policy") ?? ""));
esperar("la tienda no se puede incrustar en otro sitio", /frame-ancestors 'none'/.test(web.headers.get("content-security-policy") ?? "") || web.headers.get("x-frame-options") === "DENY");
for (const a of ["/.env", "/.git/config", "/package.json"]) esperar(`archivo interno no publicado: ${a}`, (await pedir("GET", WEB + a)).status === 404);

// Va al final: deja bloqueada esta IP por un minuto.
let rociado = 0;
for (const lote of [0, 1, 2, 3]) rociado += (await Promise.all(Array.from({ length: 10 }, (_, i) => pedir("POST", "/auth/login", { cuerpo: { email: `rociado${lote}${i}@example.com`, password: "Verano2026" } })))).filter((r) => r.status === 429).length;
esperar("una misma clave contra muchas cuentas", rociado > 0);

console.log(`\n${ok} intentos resistidos, ${fallas.length} fallas`);
fallas.forEach((x) => console.log(` - ${x}`));
process.exitCode = fallas.length ? 1 : 0;
