// Dibuja la textura de helado de cada sabor para el mosaico de /sabores (public/assets/sabores/*.webp).
//   npm run sabores [-- limon frutilla]   (sin nombres, los hace todos)
// Son texturas generadas por código (no fotos): un relieve de pliegues de espátula iluminado desde arriba a la
// izquierda, más lo que lleva cada gusto (vetas, chips, fruta, ralladura). Siempre da el mismo resultado.
// Para usar una foto real, guardala en la misma carpeta y registrala en src/lib/sabor-images.ts.
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { isMainThread, Worker, workerData } from "node:worker_threads";
import fs from "node:fs/promises";
import sharp from "sharp";

const salida = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../public/assets/sabores");
const W = 1200;
const H = 900;

// Cada rampa va de la sombra a la luz: [sombra, medio, luz].
const CHOCOLATE_CHIP = ["#1c0d07", "#3d2114", "#84583d"];
const DULCE = ["#80420f", "#bd752e", "#f0bd75"];

const SABORES = {
  "chocolate": { rampa: ["#1d0e08", "#4a2a1a", "#93654a"], pliegues: 3.4, relieve: 1.25 },
  "dulce-de-leche": { rampa: ["#9a6130", "#d6a068", "#f6d9ae"], pliegues: 2.8, vetas: { rampa: DULCE, ancho: 0.034 } },
  "dulce-de-leche-granizado": { rampa: ["#96602f", "#d29d66", "#f4d6ab"], pliegues: 2.5, chips: 150 },
  "frutilla": { rampa: ["#bd6470", "#eba9ab", "#fde0dc"], pliegues: 2.7, fruta: 60, semillas: 170 },
  "limon": { rampa: ["#d0b054", "#f5e49a", "#fffadc"], pliegues: 2.9, ralladura: 130 },
  "menta-granizada": { rampa: ["#7ba98b", "#b9dcc0", "#e9f7e8"], pliegues: 2.5, chips: 135 },
  "tramontana": { rampa: ["#c3a273", "#f0dfc0", "#fffaec"], pliegues: 2.4, vetas: { rampa: DULCE, ancho: 0.04 }, chips: 60 },
  "crema-americana": { rampa: ["#cdb795", "#f5ead6", "#fffdf6"], pliegues: 2.8 },
  // Para los sabores que se arman desde el panel: la base se tiñe con el color elegido y las capas van encima.
  // Comparten semilla para que los pliegues coincidan; `capa` guarda solo los agregados, con transparencia.
  "base": { rampa: ["#b0937c", "#f2eeea", "#ffffff"], pliegues: 2.6, semilla: "base" },
  "capa-chips": { rampa: ["#a39c96", "#f1efed", "#ffffff"], pliegues: 2.6, semilla: "base", capa: true, chips: 110 },
  "capa-vetas": { rampa: ["#a39c96", "#f1efed", "#ffffff"], pliegues: 2.6, semilla: "base", capa: true, vetas: { rampa: DULCE, ancho: 0.04 } },
  "capa-fruta": { rampa: ["#a39c96", "#f1efed", "#ffffff"], pliegues: 2.6, semilla: "base", capa: true, fruta: 55, semillas: 120 },
  "vainilla": { rampa: ["#c9a657", "#f1dc9f", "#fef6d9"], pliegues: 3 },
};

const rgb = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const mix = (a, b, t) => a + (b - a) * t;
const smooth = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };

function azar(semilla) {
  let s = semilla >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = Math.imul(s ^ (s >>> 15), 1 | s);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Ruido de gradiente 2D, aprox. entre -1 y 1. */
function crearRuido(rnd) {
  const perm = Array.from({ length: 256 }, (_, i) => i);
  for (let i = 255; i > 0; i--) { const j = Math.floor(rnd() * (i + 1)); [perm[i], perm[j]] = [perm[j], perm[i]]; }
  const grad = Array.from({ length: 256 }, () => { const a = rnd() * Math.PI * 2; return [Math.cos(a), Math.sin(a)]; });
  const g = (ix, iy, dx, dy) => { const v = grad[perm[(perm[ix & 255] + iy) & 255]]; return v[0] * dx + v[1] * dy; };
  const f = (t) => t * t * t * (t * (t * 6 - 15) + 10);
  return (x, y) => {
    const ix = Math.floor(x), iy = Math.floor(y), dx = x - ix, dy = y - iy, u = f(dx);
    return 1.5 * mix(mix(g(ix, iy, dx, dy), g(ix + 1, iy, dx - 1, dy), u), mix(g(ix, iy + 1, dx, dy - 1), g(ix + 1, iy + 1, dx - 1, dy - 1), u), f(dy));
  };
}

const rampa = (r, t) => (t < 0.5 ? [0, 1, 2].map((k) => mix(r[0][k], r[1][k], t * 2)) : [0, 1, 2].map((k) => mix(r[1][k], r[2][k], t * 2 - 1)));

function dibujar(nombre, s) {
  const semillaDe = (texto) => azar([...texto].reduce((a, c) => Math.imul(a, 31) + c.charCodeAt(0), 7));
  let rnd = semillaDe(s.semilla ?? nombre);
  const ruido = crearRuido(rnd);
  const alto = new Float32Array(W * H);
  const veta = new Float32Array(W * H);
  const giro = -0.35 + rnd() * 0.3;
  const [c, sn] = [Math.cos(giro), Math.sin(giro)];

  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const px = x / H, py = y / H;
    const wx = ruido(px * 1.3 + 5, py * 1.3), wy = ruido(px * 1.1, py * 1.1 + 9);
    const u = px * c - py * sn + wx * 0.22;
    const v = px * sn + py * c + wy * 0.3 + 0.05 * ruido(px * 4, py * 4);
    // Pliegue de espátula: sube despacio y cae de golpe.
    const t = v * s.pliegues + 0.35 * ruido(u * 1.6, v * 0.8 + 3);
    const fr = t - Math.floor(t);
    const pliegue = Math.pow(fr, 1.4) * (1 - smooth(0.8, 1, fr));
    const estrias = ruido(u * 2.2, v * 34) * 0.5 + ruido(u * 4, v * 80) * 0.22;
    const poros = Math.max(0, ruido(px * 38, py * 38) - 0.35) * -0.5;
    const i = y * W + x;
    alto[i] = 62 * pliegue + 3.4 * estrias * (0.4 + fr) + 14 * ruido(px * 2.4 + 20, py * 2.4) + 3.5 * poros + 0.5 * ruido(px * 150, py * 150);
    if (s.vetas) {
      const n = Math.abs(ruido(u * 1.1 + 40, v * 2.6 + 7) + 0.12 * ruido(px * 7, py * 7));
      const ancho = s.vetas.ancho * (1 + 0.8 * ruido(u * 2.5, v * 2.5 + 60));
      veta[i] = 1 - smooth(ancho * 0.75, ancho * 1.25, n);
      alto[i] = alto[i] * (1 - 0.25 * veta[i]) + 7 * veta[i];
    }
  }

  // Agregados: cada uno es un polígono convexo (chips, fruta) o una cápsula (semillas, ralladura).
  const capa = new Float32Array(W * H);
  const sombra = new Float32Array(W * H);
  const tono = new Uint8Array(W * H);
  const tonos = [];
  const agregar = (cantidad, colores, medida, { lados = 0, altura = 6 }) => {
    if (!cantidad) return;
    tonos.push(colores.map(rgb));
    const id = tonos.length - 1;
    for (let k = 0; k < cantidad; k++) {
      const cx = rnd() * W, cy = rnd() * H, a = rnd() * Math.PI * 2, [largo, anchoP] = medida(rnd);
      const n = lados ? lados + Math.floor(rnd() * 3) : 0;
      const vert = Array.from({ length: n }, (_, j) => { const b = ((j + rnd() * 0.6) / n) * Math.PI * 2; return [Math.cos(b), Math.sin(b), 0.75 + rnd() * 0.25]; });
      const curva = (rnd() - 0.5) * 0.03;
      const dentro = (x, y) => {
        const dx = x - cx, dy = y - cy;
        const lx = dx * Math.cos(a) + dy * Math.sin(a);
        const ly = -dx * Math.sin(a) + dy * Math.cos(a) + (lados ? 0 : curva * lx * lx);
        if (!lados) return anchoP - Math.hypot(Math.max(0, Math.abs(lx) - largo), ly);
        let m = Infinity;
        for (const [ex, ey, r] of vert) m = Math.min(m, r * (Math.abs(ex) * largo + Math.abs(ey) * anchoP) - (lx * ex + ly * ey));
        return m + 1.3 * ruido(x * 0.09, y * 0.09);
      };
      const R = Math.ceil(largo + anchoP + 14);
      for (let y = Math.max(0, Math.floor(cy - R)); y < Math.min(H, cy + R); y++) for (let x = Math.max(0, Math.floor(cx - R)); x < Math.min(W, cx + R); x++) {
        const i = y * W + x;
        const d = dentro(x, y);
        const m = smooth(-0.8, 0.8, d);
        if (m > 0) { capa[i] = Math.max(capa[i], m); tono[i] = id; alto[i] += altura * smooth(0, 5, d) + (lados ? 1.2 * ruido(x * 0.12, y * 0.12) : 0); }
        sombra[i] = Math.max(sombra[i], smooth(-5, 5, dentro(x - altura * 0.6, y - altura * 0.9)));
      }
    }
  };
  if (s.semilla) rnd = semillaDe(nombre); // cada capa reparte lo suyo en otros lugares
  agregar(s.fruta, ["#8e2436", "#cf5563", "#f5a3a0"], (r) => [9 + r() * r() * 34, 7 + r() * 13], { lados: 6, altura: 5 });
  agregar(s.semillas, ["#8a5a2a", "#dcae5e", "#fbe6ad"], (r) => [2 + r() * 1.5, 1.8], { altura: 3 });
  agregar(s.ralladura, ["#b08a1c", "#e0bd3a", "#f8e88c"], (r) => [5 + r() * 15, 1.5 + r() * 0.9], { altura: 3 });
  agregar(s.chips, CHOCOLATE_CHIP, (r) => [8 + r() * r() * 42, 5 + r() * 15], { lados: 4, altura: 8 });

  const base = s.rampa.map(rgb);
  const vetaR = s.vetas?.rampa.map(rgb);
  const fuerza = 0.42 * (s.relieve ?? 1);
  const L = [-0.46, -0.62, 0.64];
  const canales = s.capa ? 4 : 3;
  const px = Buffer.alloc(W * H * canales);
  const en = (x, y) => alto[clamp(y, 0, H - 1) * W + clamp(x, 0, W - 1)];
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = y * W + x;
    const nx = -(en(x + 1, y) - en(x - 1, y)) * 0.5 * fuerza * 2, ny = -(en(x, y + 1) - en(x, y - 1)) * 0.5 * fuerza * 2;
    const inv = 1 / Math.hypot(nx, ny, 1);
    const luz = (nx * L[0] + ny * L[1] + L[2]) * inv;
    // Oclusión: un punto más bajo que su entorno recibe menos luz.
    const hueco = (en(x - 22, y - 26) + en(x - 10, y - 12) + en(x + 18, y + 6) + en(x, y + 24)) / 4 - alto[i];
    const t = clamp(0.5 + (luz - 0.64) * 0.75 - clamp(hueco / 60, -0.12, 0.3));
    let col = rampa(base, t);
    if (veta[i] > 0) { const b = rampa(vetaR, clamp(t * 1.05)); col = col.map((v, k) => mix(v, b[k], veta[i])); }
    const oscuro = 1 - 0.38 * sombra[i] * (1 - capa[i]);
    col = col.map((v) => v * oscuro);
    if (capa[i] > 0) { const b = rampa(tonos[tono[i]], t); col = col.map((v, k) => mix(v, b[k], capa[i])); }
    const brillo = Math.pow(clamp((nx * -0.25 + ny * -0.35 + 0.9) * inv), 40) * (veta[i] > 0.5 || capa[i] > 0.5 ? 26 : 9);
    if (s.capa) {
      // Solo el agregado y su sombra: el resto queda transparente.
      const solido = Math.max(capa[i], veta[i]);
      const alfa = solido + (1 - solido) * 0.38 * sombra[i];
      const agregado = capa[i] > 0 ? rampa(tonos[tono[i]], t) : veta[i] > 0 ? rampa(vetaR, clamp(t * 1.05)) : [0, 0, 0];
      const parte = alfa > 0 ? solido / alfa : 0;
      col = agregado.map((v) => v * parte);
      px[i * 4 + 3] = Math.round(alfa * 255);
    }
    for (let k = 0; k < 3; k++) px[i * canales + k] = clamp(col[k] + (s.capa && !(capa[i] > 0 || veta[i] > 0) ? 0 : brillo), 0, 255);
  }
  return sharp(px, { raw: { width: W, height: H, channels: canales } });
}

if (isMainThread) {
  const pedidos = process.argv.slice(2);
  const desconocido = pedidos.find((n) => !SABORES[n]);
  if (desconocido) throw new Error(`No hay textura definida para "${desconocido}". Opciones: ${Object.keys(SABORES).join(", ")}`);
  await fs.mkdir(salida, { recursive: true });
  // Un hilo por sabor, de a 4 como mucho.
  const cola = pedidos.length ? pedidos : Object.keys(SABORES);
  const hilo = async () => {
    for (let nombre = cola.shift(); nombre; nombre = cola.shift()) {
      await new Promise((ok, mal) => new Worker(new URL(import.meta.url), { workerData: nombre }).on("error", mal).on("exit", ok));
    }
  };
  await Promise.all(Array.from({ length: Math.min(4, os.availableParallelism()) }, hilo));
} else {
  const { size } = await dibujar(workerData, SABORES[workerData]).webp({ quality: 76, effort: 6 }).toFile(path.join(salida, `${workerData}.webp`));
  console.log(`${workerData}.webp  ${Math.round(size / 1024)} KB`);
}
