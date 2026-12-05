// Convierte los originales de ../../Marca (carpeta hermana del repo) en los assets livianos de public/brand.
//   node scripts/procesar-marca.mjs [carpetaMarca]
// - Poses y expresiones vienen en láminas JPEG con fondo plano: se recortan por celda y se les quita el
//   fondo (relleno desde los bordes, así el interior crema de la guayabera no se pierde).
// - El isotipo y el logo ya traen transparencia: solo se redimensionan.
// Los originales pesados NO se copian al repo; solo las salidas de public/brand.
import path from "node:path";
import { fileURLToPath } from "node:url";
import fs from "node:fs/promises";
import sharp from "sharp";

const aqui = path.dirname(fileURLToPath(import.meta.url));
const web = path.resolve(aqui, "..");
const marca = path.resolve(process.argv[2] ?? path.join(web, "../../Marca"));
const salida = path.join(web, "public/brand");
const iconos = path.join(web, "src/app");

const TOLERANCIA = 34; // distancia RGB al color de fondo para considerarlo fondo
const SUAVIZADO = 14; // por debajo de TOLERANCIA - SUAVIZADO el borde es totalmente transparente

/** nombre -> medidas de cada WebP generado; se escribe en src/lib/brand-assets.generated.ts */
const medidas = {};
async function registrar(nombre, buf) {
  const { width, height } = await sharp(buf).metadata();
  medidas[nombre] = { src: `/brand/${nombre}.webp`, width, height };
}

const dist = (d, i, bg) => Math.hypot(d[i] - bg[0], d[i + 1] - bg[1], d[i + 2] - bg[2]);

/** Quita el fondo plano de una imagen RGB(A) rellenando desde el borde. Devuelve un sharp RGBA. */
async function quitarFondo(buffer) {
  const { data, info } = await sharp(buffer).ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const { width: w, height: h } = info;
  // color de fondo: promedio de las 4 esquinas
  const esquinas = [[0, 0], [w - 24, 0], [0, h - 24], [w - 24, h - 24]];
  const bg = [0, 0, 0];
  let n = 0;
  for (const [ex, ey] of esquinas) {
    for (let y = ey; y < ey + 24; y++) for (let x = ex; x < ex + 24; x++) {
      const i = (y * w + x) * 4;
      bg[0] += data[i]; bg[1] += data[i + 1]; bg[2] += data[i + 2]; n++;
    }
  }
  bg[0] /= n; bg[1] /= n; bg[2] /= n;

  const fondo = new Uint8Array(w * h);
  const pila = [];
  const empujar = (x, y) => {
    if (x < 0 || y < 0 || x >= w || y >= h) return;
    const p = y * w + x;
    if (fondo[p]) return;
    if (dist(data, p * 4, bg) > TOLERANCIA) return;
    fondo[p] = 1;
    pila.push(p);
  };
  for (let x = 0; x < w; x++) { empujar(x, 0); empujar(x, h - 1); }
  for (let y = 0; y < h; y++) { empujar(0, y); empujar(w - 1, y); }
  while (pila.length) {
    const p = pila.pop();
    const x = p % w, y = (p / w) | 0;
    empujar(x + 1, y); empujar(x - 1, y); empujar(x, y + 1); empujar(x, y - 1);
  }
  // alfa: fondo = 0; el píxel pegado al fondo se degrada según su parecido con el fondo
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const p = y * w + x, i = p * 4;
    if (fondo[p]) { data[i + 3] = 0; continue; }
    const vecinoFondo = (x > 0 && fondo[p - 1]) || (x < w - 1 && fondo[p + 1]) || (y > 0 && fondo[p - w]) || (y < h - 1 && fondo[p + w]);
    if (vecinoFondo) {
      const d = dist(data, i, bg);
      const a = Math.min(1, Math.max(0, (d - (TOLERANCIA - SUAVIZADO)) / SUAVIZADO));
      data[i + 3] = Math.round(255 * Math.max(a, 0.55));
    }
  }
  return sharp(data, { raw: { width: w, height: h, channels: 4 } });
}

/** Recorta al contenido visible (alfa > 16) con un margen chico. sharp.trim falla con algunas celdas. */
async function recortarContenido(img, margen = 6) {
  const { data, info } = await img.ensureAlpha().raw().toBuffer({ resolveWithObject: true });
  const { width: w, height: h } = info;
  let x0 = w, y0 = h, x1 = -1, y1 = -1;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    if (data[(y * w + x) * 4 + 3] > 16) {
      if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y;
    }
  }
  if (x1 < 0) throw new Error("La imagen quedó vacía después de quitar el fondo");
  const left = Math.max(0, x0 - margen), top = Math.max(0, y0 - margen);
  return sharp(data, { raw: { width: w, height: h, channels: 4 } })
    .extract({ left, top, width: Math.min(w, x1 + margen + 1) - left, height: Math.min(h, y1 + margen + 1) - top });
}

async function guardar(img, nombre, alto, calidad = 82) {
  const recortada = await recortarContenido(img);
  const buf = await recortada.resize({ height: alto, withoutEnlargement: true }).webp({ quality: calidad, alphaQuality: 90 }).toBuffer();
  await fs.writeFile(path.join(salida, `${nombre}.webp`), buf);
  await registrar(nombre, buf);
  console.log(`${nombre}.webp  ${(buf.length / 1024).toFixed(0)} KB`);
}

async function lamina(archivo, nombres, alto) {
  const img = await quitarFondo(await fs.readFile(path.join(marca, archivo)));
  const png = await img.png().toBuffer();
  const { width, height } = await sharp(png).metadata();
  const cw = Math.floor(width / 3), ch = Math.floor(height / 2);
  for (let i = 0; i < nombres.length; i++) {
    const celda = sharp(png).extract({ left: (i % 3) * cw, top: Math.floor(i / 3) * ch, width: cw, height: ch });
    await guardar(celda, nombres[i], alto);
  }
}

/**
 * Los rostros terminan en un corte curvo sin contorno y la camisa crema se confunde con el fondo, así
 * que no se les quita el fondo: se recortan en círculo (queda como un sello/avatar) conservando el color.
 */
async function laminaCircular(archivo, nombres, lado) {
  const original = sharp(path.join(marca, archivo));
  const { width, height } = await original.metadata();
  const cw = Math.floor(width / 3), ch = Math.floor(height / 2);
  const diametro = Math.min(cw, ch) - 8;
  const mascara = await sharp(Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${diametro}" height="${diametro}" viewBox="0 0 ${diametro} ${diametro}"><circle cx="${diametro / 2}" cy="${diametro / 2}" r="${diametro / 2 - 1}" fill="#fff"/></svg>`))
    .resize(diametro, diametro)
    .png()
    .toBuffer();
  for (let i = 0; i < nombres.length; i++) {
    const left = (i % 3) * cw + Math.floor((cw - diametro) / 2);
    const top = Math.floor(i / 3) * ch + Math.floor((ch - diametro) / 2);
    const recorte = await sharp(path.join(marca, archivo))
      .extract({ left, top, width: diametro, height: diametro })
      .ensureAlpha()
      .png()
      .toBuffer();
    // sharp aplica resize antes que composite dentro de un mismo pipeline: se hace en dos pasos
    const recortada = await sharp(recorte).composite([{ input: mascara, blend: "dest-in" }]).png().toBuffer();
    const buf = await sharp(recortada)
      .resize(lado, lado)
      .webp({ quality: 82, alphaQuality: 90 })
      .toBuffer();
    await fs.writeFile(path.join(salida, `${nombres[i]}.webp`), buf);
    await registrar(nombres[i], buf);
    console.log(`${nombres[i]}.webp  ${(buf.length / 1024).toFixed(0)} KB`);
  }
}

await fs.mkdir(salida, { recursive: true });

// Isotipo: rostro de Rumbín (símbolo principal de la marca)
const isotipo = sharp(path.join(marca, "Isotipo.png"));
await guardar(isotipo.clone(), "isotipo", 512);
await guardar(isotipo.clone(), "isotipo-96", 96);
await (await recortarContenido(isotipo.clone())).resize(256, 256, { fit: "contain", background: { r: 0, g: 0, b: 0, alpha: 0 } }).png({ compressionLevel: 9, palette: true }).toFile(path.join(iconos, "icon.png"));
await (await recortarContenido(isotipo.clone())).resize(180, 180, { fit: "contain", background: "#EBDCC2" }).flatten({ background: "#EBDCC2" }).png({ compressionLevel: 9, palette: true }).toFile(path.join(iconos, "apple-icon.png"));

// Logo con lettering + personaje (hero, tienda)
await guardar(sharp(path.join(marca, "cuerpo entero.png")), "rumbin-logo", 900);

// Ilustración outline (línea chocolate sobre transparente)
await guardar(sharp(path.join(marca, "outline ilustration.png")), "rumbin-outline", 800);

// Poses (láminas de 3 x 2): disfrutando, saludando, festejando / pensando, presentando, caminando
await lamina("Rumbin Poses.jpeg", ["pose-disfrutando", "pose-saludando", "pose-festejando", "pose-pensando", "pose-presentando", "pose-caminando"], 900);
// Expresiones (rostros): alegre, carcajada, sorpresa / confiado, pensativo, goloso
await laminaCircular("Rumbin Expresiones.jpeg", ["expr-alegre", "expr-carcajada", "expr-sorpresa", "expr-confiado", "expr-pensativo", "expr-goloso"], 480);
const cuerpo = Object.entries(medidas)
  .map(([n, m]) => `  "${n}": { src: "${m.src}", width: ${m.width}, height: ${m.height} },`)
  .join("\n");
await fs.writeFile(
  path.join(web, "src/lib/brand-assets.generated.ts"),
  `// Generado por scripts/procesar-marca.mjs: no editar a mano.\nexport const BRAND_ASSETS = {\n${cuerpo}\n} as const;\n\nexport type BrandAssetName = keyof typeof BRAND_ASSETS;\n`,
);
console.log("Listo:", salida);
