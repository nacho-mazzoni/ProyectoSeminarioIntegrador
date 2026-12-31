// Mide cada acción de la API y cada página contra un límite (500 ms). SOLO contra el entorno E2E: crea y modifica datos.
// Uso, desde la raíz (con el entorno E2E levantado):  node pruebas-carga/latencia.mjs
//   API_URL, WEB_URL, LIMITE_MS y REPETICIONES se pueden cambiar por variable de entorno.
const API = process.env.API_URL ?? "http://localhost:8180/api";
const WEB = process.env.WEB_URL ?? "http://localhost:3100";
const LIMITE = Number(process.env.LIMITE_MS ?? 500);
const N = Number(process.env.REPETICIONES ?? 8);
if (!/^http:\/\/localhost:/.test(API)) throw new Error("Solo contra un entorno de prueba en esta PC");

const resultados = [];
const TODOS_OK = (s) => s >= 200 && s < 300;

async function pedir(metodo, url, token, cuerpo) {
  const t = performance.now();
  const res = await fetch(url, {
    method: metodo,
    headers: { "Content-Type": "application/json", ...(token && { Authorization: `Bearer ${token}` }) },
    body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo),
  });
  const texto = await res.text();
  const ms = performance.now() - t;
  let json = null;
  try { json = texto ? JSON.parse(texto) : null; } catch { /* página HTML */ }
  return { ms, status: res.status, json, texto, bytes: texto.length };
}

/** `preparar` corre sin medirse y devuelve [ruta, cuerpo] de cada repetición. */
async function medir(nombre, metodo, ruta, token, cuerpo, { base = API, veces = N, despues } = {}) {
  const ms = [], malos = [];
  let ultimo;
  for (let i = 0; i < veces; i++) {
    const r = typeof ruta === "function" ? await ruta(i) : ruta;
    const c = typeof cuerpo === "function" ? cuerpo(i) : cuerpo;
    ultimo = await pedir(metodo, base + r, token, c);
    ms.push(ultimo.ms);
    if (!TODOS_OK(ultimo.status)) malos.push(`${ultimo.status} ${ultimo.texto.slice(0, 160)}`);
    if (despues) await despues(ultimo, i);
  }
  const orden = [...ms].sort((a, b) => a - b);
  resultados.push({ nombre, primera: ms[0], mediana: orden[Math.floor(orden.length / 2)], max: orden.at(-1), kb: ultimo.bytes / 1024, malos });
  return ultimo.json;
}

const entrar = async (email, password) => (await pedir("POST", `${API}/auth/login`, null, { email, password })).json.token;
const sufijo = Date.now().toString(36);
const admin = await entrar("admin@heladeria.com", "admin123");
const cliente = await entrar("cliente@test.com", "password123");

// --- Público ---
await medir("Iniciar sesión", "POST", "/auth/login", null, { email: "cliente@test.com", password: "password123" });
await medir("Registrarse", "POST", "/auth/register", null, (i) => ({ email: `lat${sufijo}${i}@example.com`, password: "Prueba123", telefono: "" }), { veces: 3 });
for (const r of ["/productos", "/categorias", "/sabores", "/sabores/mas-pedidos", "/adicionales", "/zonas-envio", "/promociones", "/promociones/PROMO10", "/avisos/config"])
  await medir(`GET ${r}`, "GET", r);
const productos = (await pedir("GET", `${API}/admin/productos`, admin)).json;
const pote = productos.find((p) => p.nombre === "Pote carga 1") ?? productos.find((p) => p.nombre === "Pote 1 Kg");
await medir("GET /productos/{id}", "GET", `/productos/${pote.idProducto}`);

// --- Cliente ---
const idsSabor = pote.sabores.slice(0, 3).map((s) => s.idSabor);
const detalles = [{ idProducto: pote.idProducto, cantidad: 1, idsSabor }];
const compra = { metodoEntrega: "retiro", metodoPago: "transferencia", detalles };
await medir("GET /auth/me", "GET", "/auth/me", cliente);
await medir("Mis pedidos", "GET", "/pedidos", cliente);
await medir("Datos de transferencia", "GET", "/pedidos/transferencia", cliente);
await medir("Agregar dirección", "POST", "/direcciones", cliente, { calle: "San Martín", numero: "100", ciudad: "Santa Fe", idZona: 1 }, { veces: 3 });
const direcciones = (await medir("Mis direcciones", "GET", "/direcciones", cliente))
  .sort((a, b) => b.idDireccion - a.idDireccion); // primero las recién creadas: las de demo están en uso
await medir("Borrar dirección", "DELETE", (i) => `/direcciones/${direcciones[i].idDireccion}`, cliente, undefined, { veces: 3 });
await medir("Guardar perfil", "PUT", "/clientes", cliente, { email: "cliente@test.com", telefono: "3424000000" });
await medir("Agregar al carrito", "POST", "/carrito/items", cliente, detalles[0], { veces: 3 });
await medir("Ver carrito", "GET", "/carrito", cliente);
// La tienda online solo toma pedidos con la caja abierta.
if ((await pedir("GET", `${API}/caja/turno-actual`, admin)).status !== 200)
  await pedir("POST", `${API}/caja/turnos`, admin, { fondoInicial: 0 });
await medir("Estado de la tienda", "GET", "/tienda/estado");
await medir("Comprar desde el carrito", "POST", "/carrito/checkout", cliente, { metodoEntrega: "retiro", metodoPago: "transferencia" }, { veces: 1 });
const casa = direcciones.at(-1).idDireccion; // de demo: no se borró
const ids = [];
await medir("Comprar (delivery en efectivo)", "POST", "/pedidos", cliente, { ...compra, metodoEntrega: "delivery", idDireccion: casa, metodoPago: "efectivo" }, { despues: (r) => ids.push(r.json.idPedido) });
const transferencias = [];
await medir("Comprar (transferencia)", "POST", "/pedidos", cliente, compra, { veces: 4, despues: (r) => transferencias.push(r.json.idPedido) });
await medir("GET /pedidos/{id}", "GET", `/pedidos/${ids[0]}`, cliente);
await medir("Comprobantes del cliente", "GET", `/pedidos/${ids[0]}/comprobantes`, cliente);
await medir("Cancelar pedido", "PATCH", (i) => `/pedidos/${ids.pop()}/cancelar`, cliente, undefined, { veces: 3 });
await medir("Avisar transferencia", "POST", (i) => `/pedidos/${transferencias[i]}/transferencia-avisada`, cliente, {}, { veces: transferencias.length });

// --- Caja y mostrador ---
if ((await pedir("GET", `${API}/caja/turno-actual`, admin)).status === 200)
  await pedir("POST", `${API}/caja/turno-actual/cierre`, admin, { efectivoContado: 0, notas: "latencia" });
await medir("Abrir caja", "POST", "/caja/turnos", admin, { fondoInicial: 1000 }, { veces: 1 });
const ventas = [];
await medir("Venta en mostrador", "POST", "/mostrador/ventas", admin,
  { metodoPago: "efectivo", montoRecibido: 90000, facturar: false, detalles: [{ idProducto: pote.idProducto, cantidad: 1 }] },
  { despues: (r) => ventas.push(r.json.detalles[0].idDetalle) });
await medir("Gustos pendientes", "GET", "/mostrador/gustos-pendientes", admin);
await medir("Cargar gustos", "POST", () => `/mostrador/detalles/${ventas.pop()}/gustos`, admin, { gustos: idsSabor.map((idSabor) => ({ idSabor, bochas: 1 })) }, { veces: 4 });
await medir("Omitir gustos", "POST", () => `/mostrador/detalles/${ventas.pop()}/omitir-gustos`, admin, { motivo: "latencia" }, { veces: 4 });
await medir("Ventas del día", "GET", "/mostrador/ventas/resumen", admin);
await medir("Turno actual", "GET", "/caja/turno-actual", admin);
await medir("Retiro de caja", "POST", "/caja/turno-actual/retiros", admin, { monto: 10, motivo: "latencia" });
await medir("Historial de turnos", "GET", "/caja/turnos", admin);

// --- Pedidos del panel ---
await medir("Pedidos del día", "GET", "/admin/pedidos", admin);
await medir("Pedidos online del día", "GET", "/admin/pedidos?canal=ONLINE", admin);
await medir("Avisos pendientes", "GET", "/notificaciones/pendientes", admin);
await medir("Confirmar transferencia", "PUT", (i) => `/admin/pedidos/${transferencias[i]}/estado`, admin, { estado: "PAGADO" }, { veces: transferencias.length });
await medir("Tomar pedido", "POST", (i) => `/admin/pedidos/${ids[i]}/tomar`, admin, {}, { veces: ids.length });
await medir("Pedido en camino", "PUT", (i) => `/admin/pedidos/${ids[i]}/estado`, admin, { estado: "EN_CAMINO" }, { veces: ids.length });
await medir("Pedido entregado y cobrado", "PUT", (i) => `/admin/pedidos/${ids[i]}/estado`, admin, { estado: "ENTREGADO" }, { veces: ids.length });
await medir("Detalle de pedido", "GET", `/admin/pedidos/${ids[0]}`, admin);
await medir("Avisos al cliente", "GET", `/admin/pedidos/${ids[0]}/avisos`, admin);
await medir("Decidir sin factura", "POST", (i) => `/admin/pedidos/${ids[i]}/facturacion`, admin, { facturar: false }, { veces: ids.length });
await medir("Pedir factura", "POST", (i) => `/admin/pedidos/${transferencias[i]}/facturacion`, admin, { facturar: true }, { veces: transferencias.length });
await medir("Facturas", "GET", "/admin/facturas", admin);
await medir("Estado de facturación", "GET", "/admin/facturas/estado", admin);

// --- Administración ---
for (const r of ["/admin/dashboard/stats", "/admin/dashboard/ingresos-mensuales?meses=12", "/admin/reportes/dashboard", "/admin/reportes/pedidos?periodo=mes&size=20",
  "/admin/reportes/ingresos?periodo=mes", "/admin/productos", "/admin/promociones", "/admin/sabores", "/admin/adicionales", "/admin/categorias", "/admin/zonas-envio",
  "/admin/usuarios", "/admin/roles", "/admin/jornadas", "/jornadas/mias", `/admin/sabores/${idsSabor[0]}/movimientos`])
  await medir(`GET ${r.split("?")[0].replace(/\d+/, "{id}")}`, "GET", r, admin);
await medir("Editar producto", "PUT", `/admin/productos/${pote.idProducto}`, admin,
  { nombre: pote.nombre, precioBase: pote.precioBase, maxSabores: pote.maxSabores, gramosPorUnidad: pote.gramosPorUnidad, idCategoria: pote.categoria.idCategoria, idsSabor: pote.sabores.map((s) => s.idSabor) });
await medir("Prender/apagar producto", "PATCH", `/admin/productos/${pote.idProducto}/disponibilidad?activo=true`, admin);
await medir("Cargar producción", "POST", `/admin/sabores/${idsSabor[0]}/produccion`, admin, { baldes: 1 });
await medir("Ajustar stock", "POST", `/admin/sabores/${idsSabor[0]}/ajustes`, admin, { tipo: "MERMA", gramos: 10, motivo: "latencia" });
await medir("Crear promoción", "POST", "/admin/promociones", admin, (i) => ({ codigo: `L${sufijo}${i}`.toUpperCase(), porcDesc: 5 }), { veces: 3 });
const rolCajero = (await pedir("GET", `${API}/admin/roles`, admin)).json.find((r) => r.nombreRol === "Cajero").idRol;
await medir("Crear usuario", "POST", "/admin/usuarios", admin, (i) => ({ email: `caj${sufijo}${i}@example.com`, password: "Prueba123", idRol: rolCajero }), { veces: 3 });
await medir("Fichar entrada", "POST", "/jornadas/entrada", admin, {}, { veces: 1 });
await medir("Fichar salida", "POST", "/jornadas/salida", admin, {}, { veces: 1 });
const caja = (await pedir("GET", `${API}/caja/turno-actual`, admin)).json;
await medir("Cerrar caja", "POST", "/caja/turno-actual/cierre", admin, { efectivoContado: caja.efectivoEsperado }, { veces: 1 });

// --- Páginas (HTML del servidor; los datos los piden las acciones de arriba) ---
for (const p of ["/", "/catalog", "/sabores", `/products/${pote.idProducto}`, "/cart", "/checkout", "/orders", "/login", "/register", "/account", "/addresses", "/admin", "/admin/mostrador", "/admin/pedidos", "/admin/caja", "/admin/facturas", "/admin/productos", "/admin/personal"])
  await medir(`Página ${p.replace(/\d+/, "{id}")}`, "GET", p, null, undefined, { base: WEB });

const lentas = resultados.filter((r) => r.max > LIMITE), fallas = resultados.filter((r) => r.malos.length);
const f = (n) => String(Math.round(n)).padStart(7);
console.log(`${"Acción".padEnd(44)} 1.ª ms  med ms  máx ms      KB`);
for (const r of resultados.sort((a, b) => b.max - a.max))
  console.log(`${r.nombre.padEnd(44)}${f(r.primera)} ${f(r.mediana)} ${f(r.max)} ${f(r.kb)}${r.max > LIMITE ? "  LENTA" : ""}${r.malos.length ? `  ERROR ${r.malos[0]}` : ""}`);
console.log(`\n${resultados.length} acciones · ${lentas.length} por encima de ${LIMITE} ms · ${fallas.length} con error`);
process.exitCode = lentas.length || fallas.length ? 1 : 0;
