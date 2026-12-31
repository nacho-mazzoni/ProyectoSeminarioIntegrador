// CP-CARGA-04 · Stress: raises the traffic step by step (80 % browsing, 20 % orders) until the system degrades.
// It stops by itself when p95 goes over 3 s or more than 5 % of the requests fail: the summary shows where.
import { check } from "k6";
import { ADMIN, CLIENTE, abrirCajaSiEstaCerrada, cerrarCaja, confirmarTransferencia, fijarStock, login, mirarCatalogo, pedidoOnline, producto } from "./lib/comun.js";

export const options = {
  scenarios: {
    escalada: {
      executor: "ramping-arrival-rate",
      startRate: 10,
      timeUnit: "1s",
      preAllocatedVUs: 50,
      maxVUs: 600,
      stages: [
        { duration: "1m", target: 25 },
        { duration: "1m", target: 50 },
        { duration: "1m", target: 100 },
        { duration: "1m", target: 200 },
        { duration: "1m", target: 400 },
        { duration: "30s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_duration: [{ threshold: "p(95)<3000", abortOnFail: true, delayAbortEval: "20s" }],
    http_req_failed: [{ threshold: "rate<0.05", abortOnFail: true, delayAbortEval: "20s" }],
  },
};

const PRODUCTO = "Palito de Crema";

export function setup() {
  const admin = login(ADMIN);
  const p = producto(admin, PRODUCTO);
  const abrioCaja = abrirCajaSiEstaCerrada(admin); // the online store opens with the till
  return { admin, cliente: login(CLIENTE), p, abrioCaja, stockOriginal: fijarStock(admin, p, 1000000) };
}

export default function (d) {
  if (Math.random() < 0.8) {
    mirarCatalogo();
  } else {
    const res = pedidoOnline(d.cliente, d.p);
    if (check(res, { "pedido creado": (r) => r.status === 200 || r.status === 201 })) {
      confirmarTransferencia(d.admin, res.json("idPedido") || res.json("pedido.idPedido"));
    }
  }
}

export function teardown(d) {
  if (d.abrioCaja) cerrarCaja(d.admin);
  fijarStock(d.admin, d.p, d.stockOriginal);
}
