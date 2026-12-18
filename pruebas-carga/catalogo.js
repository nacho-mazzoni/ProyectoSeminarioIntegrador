// CP-CARGA-01 · Load: many customers looking at the menu at the same time (store home + catalogue API).
import http from "k6/http";
import { check, sleep } from "k6";
import { WEB, mirarCatalogo } from "./lib/comun.js";

export const options = {
  scenarios: {
    clientes: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "30s", target: 50 }, // a Saturday afternoon
        { duration: "1m", target: 50 },
        { duration: "15s", target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    "http_req_duration{name:GET /productos}": ["p(95)<500"],
    "http_req_duration{name:GET /productos/{id}}": ["p(95)<300"],
    "http_req_duration{name:pagina tienda}": ["p(95)<1000"],
    checks: ["rate>0.99"],
  },
};

export default function () {
  const home = http.get(`${WEB}/`, { tags: { name: "pagina tienda" } });
  check(home, { "home 200": (r) => r.status === 200 });
  http.get(`${WEB}/catalog`, { tags: { name: "pagina tienda" } });
  mirarCatalogo();
  sleep(1 + Math.random() * 2); // reading the menu
}
