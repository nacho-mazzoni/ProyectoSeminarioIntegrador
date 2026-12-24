// Lee y valida las planillas del catálogo (CSV de Excel o Google Sheets). Sin dependencias.
import fs from "node:fs";
import path from "node:path";

/** Sin tildes, en minúsculas y sin espacios de más: para comparar nombres y encabezados. */
export const clave = (s) => s.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/\s+/g, " ").trim().toLowerCase();

/** "$ 12.500,50", "12500.5" o "12.500" (punto de miles) → número. Vacío → null; si no es un número, NaN. */
export function numero(texto) {
  let t = texto.replace(/[$\s\u00a0]/g, "");
  if (t === "") return null;
  if (/^-?\d{1,3}(\.\d{3})+(,\d+)?$/.test(t)) t = t.replace(/\./g, "");
  t = t.replace(",", ".");
  return /^-?\d+(\.\d+)?$/.test(t) ? Number(t) : NaN;
}

/** Excel en español guarda CSV en Windows-1252 y con ";" como separador; Google Sheets, en UTF-8 y con ",". */
export function decodificar(buffer) {
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(buffer);
  } catch {
    return new TextDecoder("windows-1252").decode(buffer);
  }
}

export function leerCsv(texto) {
  const primera = texto.split(/\r?\n/, 1)[0];
  const separador = (primera.match(/;/g) ?? []).length >= (primera.match(/,/g) ?? []).length ? ";" : ",";
  const filas = [];
  let fila = [], campo = "", comillas = false, linea = 1, inicio = 1;
  const cerrarFila = () => { fila.push(campo.trim()); if (fila.some(Boolean)) filas.push({ linea: inicio, celdas: fila }); fila = []; campo = ""; };
  for (let i = 0; i < texto.length; i++) {
    const c = texto[i];
    if (c === "\n") linea++;
    if (comillas) {
      if (c === '"' && texto[i + 1] === '"') { campo += '"'; i++; } else if (c === '"') comillas = false; else campo += c;
    } else if (c === '"') comillas = true;
    else if (c === separador) { fila.push(campo.trim()); campo = ""; }
    else if (c === "\n") { cerrarFila(); inicio = linea; }
    else if (c !== "\r") campo += c;
  }
  cerrarFila();
  const [encabezado, ...datos] = filas;
  if (!encabezado) return { columnas: [], filas: [] };
  const columnas = encabezado.celdas.map((c) => clave(c).replace(/ /g, "_"));
  return { columnas, filas: datos.map((f) => ({ linea: f.linea, ...Object.fromEntries(columnas.map((c, i) => [c, f.celdas[i] ?? ""])) })) };
}

const texto = { leer: (v) => v || null };
const num = (minimo, { entero = false, max = Infinity } = {}) => ({
  leer: (v) => {
    const n = numero(v);
    if (n === null) return null;
    if (Number.isNaN(n)) throw new Error(`"${v}" no es un número`);
    if (n < minimo || n > max) throw new Error(max === Infinity ? `tiene que ser ${minimo} o más` : `tiene que estar entre ${minimo} y ${max}`);
    if (entero && !Number.isInteger(n)) throw new Error("tiene que ser un número entero");
    return n;
  },
});
const siNo = {
  leer: (v) => {
    const c = clave(v);
    if (["si", "s", "x", "1"].includes(c)) return true;
    if (["no", "n", "", "0"].includes(c)) return false;
    throw new Error(`"${v}": poné "si" o "no"`);
  },
};
const color = {
  leer: (v) => {
    if (!v) return null;
    if (!/^#?[0-9a-f]{6}$/i.test(v)) throw new Error(`"${v}" no es un color (ejemplo: #D9A56C)`);
    return `#${v.replace("#", "").toUpperCase()}`;
  },
};
const fecha = {
  leer: (v) => {
    if (!v) return null;
    const m = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(v);
    const [d, mes, a] = m ? m.slice(1).map(Number) : [];
    const f = m && new Date(Date.UTC(a, mes - 1, d));
    if (!f || f.getUTCDate() !== d || f.getUTCMonth() !== mes - 1) throw new Error(`"${v}" no es una fecha (ejemplo: 31/01/2027)`);
    return `${a}-${String(mes).padStart(2, "0")}-${String(d).padStart(2, "0")}`;
  },
};
const lista = { leer: (v) => v.split(/[|/]/).map((s) => s.trim()).filter(Boolean) };
const obligatorio = (tipo) => ({ ...tipo, obligatorio: true });

/** Columnas de cada planilla. El orden es el de carga: los productos usan categorías y sabores. */
export const PLANILLAS = {
  categorias: { nombre: obligatorio(texto), elige_sabores: siNo },
  sabores: {
    nombre: obligatorio(texto), gramos_balde: num(1, { entero: true }), stock_baldes: num(0, { max: 1000 }), minimo_baldes: num(0),
    color, vetas: siNo, fruta: siNo, chips: siNo,
  },
  adicionales: { nombre: obligatorio(texto), precio: obligatorio(num(0)) },
  zonas: { nombre: obligatorio(texto), costo: obligatorio(num(0)) },
  promociones: { codigo: obligatorio(texto), descripcion: texto, descuento: obligatorio(num(0.01, { max: 100 })), desde: fecha, hasta: fecha },
  productos: {
    nombre: obligatorio(texto), categoria: obligatorio(texto), precio: obligatorio(num(0.01)), stock: obligatorio(num(0, { entero: true })),
    max_sabores: num(0, { entero: true }), gramos_pote: num(1, { entero: true }), max_bochas: num(1, { entero: true }),
    gramos_bocha: num(1, { entero: true }), precio_bocha_extra: num(0), sabores: lista,
  },
};

/** Lee todas las planillas de la carpeta y junta todos los errores antes de cargar nada. */
export function leerCatalogo(carpeta) {
  const errores = [];
  const datos = {};
  for (const [nombre, columnas] of Object.entries(PLANILLAS)) {
    const archivo = path.join(carpeta, `${nombre}.csv`);
    datos[nombre] = [];
    if (!fs.existsSync(archivo)) continue;
    const csv = leerCsv(decodificar(fs.readFileSync(archivo)));
    const faltan = Object.keys(columnas).filter((c) => columnas[c].obligatorio && !csv.columnas.includes(c));
    const sobran = csv.columnas.filter((c) => c && !columnas[c]);
    if (faltan.length) errores.push(`${nombre}.csv: falta la columna ${faltan.join(", ")}`);
    if (sobran.length) errores.push(`${nombre}.csv: no conozco la columna ${sobran.join(", ")} (van: ${Object.keys(columnas).join(", ")})`);
    if (faltan.length || sobran.length) continue;

    const id = nombre === "promociones" ? "codigo" : "nombre";
    const vistos = new Map();
    for (const fila of csv.filas) {
      const donde = `${nombre}.csv, línea ${fila.linea}`;
      const registro = { donde };
      for (const [c, tipo] of Object.entries(columnas)) {
        try {
          registro[c] = tipo.leer(fila[c] ?? "");
          if (tipo.obligatorio && registro[c] === null) throw new Error("está vacío");
        } catch (e) {
          errores.push(`${donde}, ${c}: ${e.message}`);
        }
      }
      const k = clave(fila[id]);
      if (k && vistos.has(k)) errores.push(`${donde}: "${fila[id]}" está repetido (línea ${vistos.get(k)})`);
      vistos.set(k, fila.linea);
      datos[nombre].push(registro);
    }
  }
  errores.push(...validarProductos(datos));
  return { datos, errores };
}

/** Las mismas reglas que ProductoService, para avisar con el número de línea. */
function validarProductos({ categorias, sabores, productos }) {
  const errores = [];
  const categoria = new Map(categorias.map((c) => [clave(c.nombre ?? ""), c]));
  const sabor = new Set(sabores.map((s) => clave(s.nombre ?? "")));
  for (const p of productos) {
    const error = (m) => errores.push(`${p.donde}: ${m}`);
    const cat = p.categoria && categoria.get(clave(p.categoria));
    if (p.categoria && !cat) error(`la categoría "${p.categoria}" no está en categorias.csv`);
    if (cat?.elige_sabores && !p.max_sabores) error("la categoría elige sabores: completá max_sabores");
    if (cat && !cat.elige_sabores && p.max_sabores) error("la categoría no elige sabores: dejá max_sabores vacío");
    if (p.gramos_pote && (p.max_bochas || p.gramos_bocha)) error("completá gramos_pote o las bochas, no ambos");
    if (p.gramos_pote && !p.max_sabores) error("gramos_pote necesita max_sabores");
    if (Boolean(p.max_bochas) !== Boolean(p.gramos_bocha)) error("max_bochas y gramos_bocha van juntos");
    if (p.precio_bocha_extra != null && !p.max_bochas) error("precio_bocha_extra es solo para cucuruchos y vasitos (con max_bochas)");
    for (const s of p.sabores ?? []) if (!sabor.has(clave(s))) error(`el sabor "${s}" no está en sabores.csv`);
  }
  return errores;
}
