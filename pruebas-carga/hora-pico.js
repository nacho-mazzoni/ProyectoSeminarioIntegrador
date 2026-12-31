// CP-CARGA-03 · Rush hour: customers browsing, online orders being paid and the counter charging, all at once.
import { check, sleep } from "k6";
import {
  ADMIN, CLIENTE, abrirCajaSiEstaCerrada, cerrarCaja, confirmarTransferencia, fijarStock, login, mirarCatalogo,
  pedidoOnline, producto, ventaMostrador,
} from "./lib/comun.js";

const DURACION = "3m";

export const options = {
  scenarios: {
    navegacion: { executor: "constant-vus", vus: 30, duration: DURACION, exec: "navegar", tags: { escenario: "navegacion" } },
    pedidos_online: {
      executor: "constant-arrival-rate", rate: 2, timeUnit: "1s", duration: DURACION,
      preAllocatedVUs: 10, maxVUs: 40, exec: "comprar", tags: { escenario: "pedidos" },
    },
    mostrador: {
      executor: "constant-arrival-rate", rate: 1, timeUnit: "1s", duration: DURACION,
      preAllocatedVUs: 5, maxVUs: 20, exec: "cobrar", tags: { escenario: "mostrador" },
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    "http_req_duration{escenario:navegacion}": ["p(95)<500"],
    "http_req_duration{name:crear pedido}": ["p(95)<1000"],
    "http_req_duration{name:confirmar transferencia}": ["p(95)<1000"],
    "http_req_duration{name:venta mostrador}": ["p(95)<800"],
    checks: ["rate>0.99"],
    // Every arrival got a free VU: if not, the shop is not keeping up with the requested rate.
    dropped_iterations: ["count==0"],
  },
};

const ONLINE = "Palito de Crema"; // no grams per unit: only the box stock limits it
const MOSTRADOR = "Cucurucho";

export function setup() {
  const admin = login(ADMIN);
  const online = producto(admin, ONLINE);
  const mostrador = producto(admin, MOSTRADOR);
  const stock = { online: fijarStock(admin, online, 100000), mostrador: fijarStock(admin, mostrador, 100000) };
  const abrioCaja = abrirCajaSiEstaCerrada(admin);
  return { admin, cliente: login(CLIENTE), online, mostrador, stock, abrioCaja };
}

export function navegar() {
  mirarCatalogo();
  sleep(1 + Math.random() * 2);
}

export function comprar(d) {
  const res = pedidoOnline(d.cliente, d.online);
  if (!check(res, { "pedido creado": (r) => r.status === 200 || r.status === 201 })) return;
  const idPedido = res.json("idPedido") || res.json("pedido.idPedido");
  check(confirmarTransferencia(d.admin, idPedido), { "pago aprobado": (r) => r.status === 200 });
}

export function cobrar(d) {
  check(ventaMostrador(d.admin, d.mostrador), { "venta registrada": (r) => r.status === 200 || r.status === 201 });
}

export function teardown(d) {
  if (d.abrioCaja) cerrarCaja(d.admin);
  fijarStock(d.admin, d.online, d.stock.online);
  fijarStock(d.admin, d.mostrador, d.stock.mostrador);
}
