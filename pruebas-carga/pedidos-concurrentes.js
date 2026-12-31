// CP-CARGA-02 · Burst: 60 orders at once over the last 20 units of a product.
// Exactly 20 must go through, the rest must be rejected cleanly (4xx, never 5xx) and the stock must end at 0.
import { check } from "k6";
import { Counter } from "k6/metrics";
import { ADMIN, CLIENTE, abrirCajaSiEstaCerrada, cerrarCaja, confirmarTransferencia, fijarStock, login, pedidoOnline, producto, stockActual } from "./lib/comun.js";

const STOCK = 20;
const INTENTOS = 60;
const PRODUCTO = "Palito de Agua";

const aceptados = new Counter("pedidos_aceptados");
const rechazadosSinStock = new Counter("pedidos_rechazados_sin_stock");
const errores5xx = new Counter("respuestas_5xx");

export const options = {
  scenarios: {
    rafaga: { executor: "shared-iterations", vus: INTENTOS, iterations: INTENTOS, maxDuration: "1m" },
  },
  thresholds: {
    pedidos_aceptados: [`count==${STOCK}`],
    pedidos_rechazados_sin_stock: [`count==${INTENTOS - STOCK}`],
    respuestas_5xx: ["count==0"],
    checks: ["rate==1"],
    // The orders queue on the same row on purpose (that is what prevents overselling): the tail grows with the burst.
    "http_req_duration{name:crear pedido}": ["p(95)<3000"],
  },
};

export function setup() {
  const admin = login(ADMIN);
  const p = producto(admin, PRODUCTO);
  const stockOriginal = fijarStock(admin, p, STOCK);
  const abrioCaja = abrirCajaSiEstaCerrada(admin); // the online store opens with the till
  return { admin, cliente: login(CLIENTE), p, stockOriginal, abrioCaja };
}

export default function (d) {
  const res = pedidoOnline(d.cliente, d.p);
  if (res.status === 200 || res.status === 201) {
    aceptados.add(1);
    // Paid, so the expiration job does not cancel it later and give the stock back.
    confirmarTransferencia(d.admin, res.json("idPedido") || res.json("pedido.idPedido"));
  }
  else if (res.status >= 500) errores5xx.add(1);
  else rechazadosSinStock.add(1);
  check(res, { "nunca un error del servidor": (r) => r.status < 500 });
}

export function teardown(d) {
  if (d.abrioCaja) cerrarCaja(d.admin);
  check(stockActual(d.admin, d.p.idProducto), { "el stock terminó en 0 (ni negativo ni sobrante)": (s) => s === 0 });
  // Leave the product as it was for the next runs.
  fijarStock(d.admin, Object.assign({}, d.p, { stockEnvases: 0 }), d.stockOriginal);
}
