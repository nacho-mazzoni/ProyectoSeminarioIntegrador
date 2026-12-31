// Durabilidad del stock (la "D" de ACID): vende sin parar, mata PostgreSQL de golpe (SIGKILL, como un corte de luz
// del proceso), lo vuelve a prender y revisa que:
//   1. toda venta confirmada siga estando;
//   2. la venta que estaba a medias no haya dejado nada;
//   3. el stock sea igual al inicial menos las ventas registradas.
//
// Uso: node pruebas-acid/durabilidad.mjs   (solo necesita Docker)
// Crea su propio contenedor descartable, con el esquema de las migraciones, y lo borra al terminar: no toca otra base.
import { execFileSync, spawn } from "node:child_process";
import { readFileSync, readdirSync } from "node:fs";
import { setTimeout as esperar } from "node:timers/promises";

const NOMBRE = `rumba-acid-${process.pid}`;
const MIGRACIONES = new URL("../heladeria-api/src/main/resources/db/migration/", import.meta.url);
const VENDEDORES = 6;
const STOCK = 1_000_000;
const GRAMOS = 500;

const docker = (args, input) => execFileSync("docker", args, { input, encoding: "utf8", stdio: ["pipe", "pipe", "pipe"] });
const PSQL = ["exec", "-i", NOMBRE, "psql", "-X", "-q", "-A", "-t", "-v", "ON_ERROR_STOP=1", "-U", "postgres"];
const sql = (texto) => docker(PSQL, texto).trim();
const numero = (texto) => Number(sql(texto));

async function esperarBase() {
  for (let i = 0; i < 60; i++) {
    try {
      // Por TCP: durante la inicialización la imagen solo escucha en el socket local.
      docker(["exec", NOMBRE, "psql", "-h", "127.0.0.1", "-U", "postgres", "-c", "SELECT 1"]);
      return;
    } catch {
      await esperar(500);
    }
  }
  throw new Error("PostgreSQL no arrancó");
}

/** La misma venta que hace StockService: envase, sabor y sus dos movimientos en una transacción. */
const venta = (id) => `BEGIN;
UPDATE producto SET stock_envases = stock_envases - 1 WHERE id_producto = 1 AND stock_envases >= 1;
UPDATE sabor SET stock_gramos = stock_gramos - ${GRAMOS} WHERE id_sabor = 1 AND stock_gramos >= ${GRAMOS};
INSERT INTO movimiento_stock (tipo, id_producto, cantidad, motivo) VALUES ('VENTA', 1, -1, '${id}');
INSERT INTO movimiento_stock (tipo, id_sabor, cantidad, motivo) VALUES ('VENTA', 1, -${GRAMOS}, '${id}');
COMMIT;
\\echo ${id}
`;

/** Vende hasta que se cae la base. Un id solo se imprime después de que PostgreSQL confirmó su COMMIT. */
function vendedor(n, confirmadas) {
  const p = spawn("docker", PSQL, { stdio: ["pipe", "pipe", "ignore"] });
  let resto = "";
  let i = 0;
  const vender = () => p.stdin.write(venta(`v${n}-${++i}`));
  p.stdin.on("error", () => {});
  p.stdout.on("data", (datos) => {
    const lineas = (resto + datos).split("\n");
    resto = lineas.pop();
    for (const id of lineas.filter((l) => l.startsWith("v"))) {
      confirmadas.add(id.trim());
      vender();
    }
  });
  vender();
  return new Promise((listo) => p.on("close", listo));
}

const fallas = [];
const comprobar = (descripcion, ok, detalle = "") => {
  console.log(`${ok ? "OK   " : "FALLA"} ${descripcion}${detalle ? ` (${detalle})` : ""}`);
  if (!ok) fallas.push(descripcion);
};

try {
  docker(["run", "-d", "--name", NOMBRE, "-e", "POSTGRES_HOST_AUTH_METHOD=trust", "postgres:18"]);
  await esperarBase();
  const version = (f) => Number(f.match(/^V(\d+)__/)[1]);
  for (const f of readdirSync(MIGRACIONES).filter((a) => a.endsWith(".sql")).sort((a, b) => version(a) - version(b))) {
    sql(readFileSync(new URL(f, MIGRACIONES), "utf8"));
  }
  sql(`INSERT INTO public.categoria (id_categoria, nombre, requiere_sabores) VALUES (1, 'Pote', true);
       INSERT INTO public.sabor (id_sabor, nombre, stock_gramos) VALUES (1, 'Chocolate', ${STOCK * GRAMOS});
       INSERT INTO public.producto (id_producto, nombre, stock_envases, precio_base, max_sabores, gramos_por_unidad, id_categoria)
       VALUES (1, 'Pote 1/2 Kg', ${STOCK}, 2500, 2, ${GRAMOS}, 1);`);

  const confirmadas = new Set();
  const vendedores = Array.from({ length: VENDEDORES }, (_, n) => vendedor(n + 1, confirmadas));
  // Una venta con todo escrito y sin COMMIT en el momento del corte. Usa otro producto para no frenar a las demás.
  sql(`INSERT INTO public.producto (id_producto, nombre, stock_envases, precio_base, max_sabores, id_categoria)
       VALUES (2, 'Palito', 10, 800, 0, 1);`);
  const aMedias = spawn("docker", PSQL, { stdio: ["pipe", "pipe", "ignore"] });
  aMedias.stdin.on("error", () => {});
  const escrita = new Promise((listo) => aMedias.stdout.on("data", (d) => String(d).includes("escrita") && listo()));
  aMedias.stdin.write(`BEGIN;
UPDATE producto SET stock_envases = stock_envases - 1 WHERE id_producto = 2;
INSERT INTO movimiento_stock (tipo, id_producto, cantidad, motivo) VALUES ('VENTA', 2, -1, 'a-medias');
\\echo escrita
`);
  await escrita;
  await esperar(4000);

  docker(["kill", "--signal", "KILL", NOMBRE]);
  await Promise.all(vendedores);
  console.log(`PostgreSQL muerto con ${confirmadas.size} ventas confirmadas. Reiniciando…`);
  docker(["start", NOMBRE]);
  await esperarBase();

  const guardadas = new Set(sql("SELECT motivo FROM movimiento_stock WHERE id_producto = 1").split("\n").filter(Boolean));
  const perdidas = [...confirmadas].filter((id) => !guardadas.has(id));

  comprobar("hubo ventas antes del corte", confirmadas.size > 0, `${confirmadas.size}`);
  comprobar("ninguna venta confirmada se perdió", perdidas.length === 0, `${perdidas.length} perdidas`);
  // Un COMMIT puede quedar en disco sin que el aviso llegue a salir: a lo sumo uno por vendedor.
  comprobar("no aparecieron ventas de más", guardadas.size - confirmadas.size <= VENDEDORES, `${guardadas.size - confirmadas.size} sin aviso`);
  comprobar("la venta a medias se deshizo", numero("SELECT stock_envases FROM producto WHERE id_producto = 2") === 10
    && numero("SELECT count(*) FROM movimiento_stock WHERE motivo = 'a-medias'") === 0);
  comprobar("envases = inicial − ventas", numero("SELECT stock_envases FROM producto WHERE id_producto = 1") === STOCK - guardadas.size);
  comprobar("gramos = inicial − ventas", numero("SELECT stock_gramos FROM sabor WHERE id_sabor = 1") === (STOCK - guardadas.size) * GRAMOS);
  comprobar("cada venta tiene sus dos movimientos", numero(
    "SELECT count(*) FROM (SELECT motivo FROM movimiento_stock GROUP BY motivo HAVING count(*) <> 2) x") === 0);
} finally {
  try { docker(["rm", "-f", "-v", NOMBRE]); } catch { /* no llegó a crearse */ }
}

console.log(fallas.length ? `\n${fallas.length} comprobaciones fallaron` : "\nDurabilidad verificada");
process.exit(fallas.length ? 1 : 0);
