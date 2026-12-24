// Maneja el entorno de pruebas de aceptación. Desde la raíz del repo:  node uat/uat.mjs <comando>
import { spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { cargarCatalogo } from "./cargar-catalogo.mjs";

const RAIZ = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const COPIAS = path.join(RAIZ, "backups/uat");
const API = "http://localhost:8280/api";
const TIENDA = "http://localhost:3200";
// Solo existen en esta base, que se publica únicamente en esta PC.
const ADMIN = { email: "admin@heladeria.com", password: "admin123" };
const CAJERO = { email: "cajero@heladeria.com", password: "cajero123" };
const CLIENTE = { email: "cliente@test.com", password: "password123" };

const AYUDA = `Uso: node uat/uat.mjs <comando>
  levantar            construye y levanta el entorno, y crea los usuarios de prueba
  cargar [carpeta]    carga las planillas del catálogo (por defecto uat/datos)
  guardar [nombre]    guarda una copia de la base (por defecto "inicial")
  volver [nombre]     vuelve la base a esa copia; antes guarda la actual como "antes-de-volver"
  bajar               apaga el entorno; los datos quedan`;

function compose(args, opciones = {}) {
  const r = spawnSync("docker", ["compose", "-f", "docker-compose.uat.yml", ...args], { cwd: RAIZ, stdio: "inherit", ...opciones });
  if (r.error) throw r.error;
  if (r.status !== 0) throw new Error(`Falló "docker compose ${args[0]}"`);
}

async function esperar(url, segundos = 120) {
  for (let i = 0; i < segundos; i++) {
    try { if ((await fetch(url, { signal: AbortSignal.timeout(3000) })).ok) return; } catch { /* todavía no responde */ }
    await new Promise((ok) => setTimeout(ok, 1000));
  }
  throw new Error(`${url} no respondió en ${segundos} s. Mirá: docker compose -f docker-compose.uat.yml logs backend`);
}

let token;
async function api(metodo, ruta, cuerpo) {
  const res = await fetch(API + ruta, {
    method: metodo,
    headers: { "Content-Type": "application/json", ...(token && { Authorization: `Bearer ${token}` }) },
    body: cuerpo && JSON.stringify(cuerpo),
  });
  const texto = await res.text();
  if (!res.ok) throw Object.assign(new Error(`${metodo} ${ruta} respondió ${res.status}: ${texto.slice(0, 300)}`), { status: res.status });
  return texto ? JSON.parse(texto) : null;
}

async function entrar() {
  try {
    token = (await api("POST", "/auth/login", ADMIN)).token;
    return true;
  } catch (e) {
    if (e.status === 401 || e.message.includes("Credenciales inválidas")) return false;
    throw e;
  }
}

async function crearUsuarios() {
  if (!(await entrar())) {
    // El panel no puede crear administradores: mismo modo de una sola vez que deploy/crear-admin.sh.
    compose(["run", "--rm", "--no-deps", "-e", `ADMIN_INICIAL_EMAIL=${ADMIN.email}`, "-e", `ADMIN_INICIAL_PASSWORD=${ADMIN.password}`, "backend",
      "--spring.main.web-application-type=none", "--app.jobs.enabled=false", "--logging.level.root=WARN",
      "--logging.level.com.seminario.heladeria.config.AdminInicialRunner=INFO"]);
    if (!(await entrar())) throw new Error("No se pudo iniciar sesión con el administrador");
  }
  const emails = new Set((await api("GET", "/admin/usuarios")).map((u) => u.email));
  if (!emails.has(CAJERO.email)) {
    const rol = (await api("GET", "/admin/roles")).find((r) => r.nombreRol === "Cajero");
    await api("POST", "/admin/usuarios", { ...CAJERO, idRol: rol.idRol });
  }
  if (!emails.has(CLIENTE.email)) await api("POST", "/auth/register", { ...CLIENTE, telefono: "3420000000" });
}

function archivoCopia(nombre) {
  if (!/^[\w-]+$/.test(nombre)) throw new Error("El nombre de la copia solo puede llevar letras, números y guiones");
  return path.join(COPIAS, `${nombre}.dump`);
}

function guardar(nombre) {
  const destino = archivoCopia(nombre);
  fs.mkdirSync(COPIAS, { recursive: true });
  const parcial = `${destino}.parcial`;
  const fd = fs.openSync(parcial, "w");
  try {
    compose(["exec", "-T", "postgres", "pg_dump", "-U", "uat", "-d", "heladeria", "-Fc"], { stdio: ["ignore", fd, "inherit"] });
  } catch (e) {
    fs.closeSync(fd);
    fs.rmSync(parcial);
    throw e;
  }
  fs.closeSync(fd);
  fs.renameSync(parcial, destino);
  console.log(`Copia guardada: ${path.relative(RAIZ, destino)}`);
}

async function volver(nombre) {
  const origen = archivoCopia(nombre);
  if (!fs.existsSync(origen)) throw new Error(`No existe la copia "${nombre}". Primero: node uat/uat.mjs guardar ${nombre}`);
  if (nombre !== "antes-de-volver") guardar("antes-de-volver");
  compose(["stop", "backend"]);
  const fd = fs.openSync(origen, "r");
  try {
    compose(["exec", "-T", "postgres", "pg_restore", "-U", "uat", "-d", "heladeria", "--clean", "--if-exists", "--no-owner", "--single-transaction"],
      { stdio: [fd, "inherit", "inherit"] });
  } finally {
    fs.closeSync(fd);
    compose(["start", "backend"]);
  }
  await esperar(`${API}/sabores`);
  console.log(`La base volvió a la copia "${nombre}".`);
}

const [comando, argumento] = process.argv.slice(2);
try {
  if (comando === "levantar") {
    compose(["up", "-d", "--build"]);
    await esperar(`${API}/sabores`);
    await crearUsuarios();
    await esperar(TIENDA);
    console.log(`\nListo:
  Tienda y panel   ${TIENDA}
  Mails de prueba  http://localhost:8026
  Administrador    ${ADMIN.email} / ${ADMIN.password}
  Cajero           ${CAJERO.email} / ${CAJERO.password}
  Cliente          ${CLIENTE.email} / ${CLIENTE.password}`);
  } else if (comando === "cargar") {
    if (!(await entrar())) throw new Error("No está el administrador de prueba. Primero: node uat/uat.mjs levantar");
    await cargarCatalogo(api, path.resolve(argumento ?? path.join(RAIZ, "uat/datos")));
    console.log("Catálogo cargado.");
  } else if (comando === "guardar") guardar(argumento ?? "inicial");
  else if (comando === "volver") await volver(argumento ?? "inicial");
  else if (comando === "bajar") compose(["down"]);
  else { console.log(AYUDA); process.exitCode = comando ? 1 : 0; }
} catch (e) {
  console.error(`\n${e.cause?.code === "ECONNREFUSED" ? "La API no responde. ¿Está levantado el entorno? (node uat/uat.mjs levantar)" : e.message}`);
  process.exitCode = 1;
}
