// node --test uat/planillas.test.mjs
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { decodificar, leerCatalogo, leerCsv, numero } from "./planillas.mjs";

const conArchivos = (archivos) => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "uat-"));
  try {
    for (const [n, t] of Object.entries(archivos)) fs.writeFileSync(path.join(dir, `${n}.csv`), t);
    return leerCatalogo(dir);
  } finally {
    fs.rmSync(dir, { recursive: true });
  }
};

test("numero entiende el formato argentino y el de Google Sheets", () => {
  for (const [t, n] of [["$ 12.500,50", 12500.5], ["12.500", 12500], ["1.250.000", 1250000], ["2,5", 2.5], ["12500.5", 12500.5], ["0", 0], ["", null]]) assert.equal(numero(t), n, t);
  for (const t of ["doce", "1.25.0", "12,500.50"]) assert.ok(Number.isNaN(numero(t)), t);
});

test("leerCsv acepta ; o , con comillas, y lee Windows-1252", () => {
  assert.deepEqual(leerCsv('Nombre;Gramos balde\r\n"Coco; con ""DDL""";5000\r\n;\r\n').filas, [{ linea: 2, nombre: 'Coco; con "DDL"', gramos_balde: "5000" }]);
  assert.equal(leerCsv('nombre,precio\nLimón,"1.200,50"').filas[0].precio, "1.200,50");
  assert.equal(decodificar(Buffer.from([0x4c, 0x69, 0x6d, 0xf3, 0x6e])), "Limón");
});

test("las plantillas son válidas", () => {
  const { datos, errores } = leerCatalogo(path.join(path.dirname(fileURLToPath(import.meta.url)), "plantillas"));
  assert.deepEqual(errores, []);
  assert.equal(datos.productos[0].precio, 12500);
  assert.equal(datos.promociones[0].hasta, "2027-01-31");
});

test("junta todos los errores con su línea", () => {
  const { errores } = conArchivos({
    categorias: "nombre;elige_sabores\nPotes;si\n",
    sabores: "nombre;color\nLimón;amarillo\nLIMON;\n",
    productos: "nombre;categoria;precio;stock;gramos_pote;max_bochas;sabores\nPote;Potes;mil;5;;;Menta\nVaso;Vasos;10;1,5;500;3;\n",
    promociones: "codigo;descuento;hasta\nX;10;31/02/2027\n",
  });
  const todo = errores.join("\n");
  for (const e of [/sabores\.csv, línea 2, color/, /línea 3: "LIMON" está repetido \(línea 2\)/, /línea 2, precio: "mil"/, /línea 2: .*completá max_sabores/, /"Menta" no está/,
    /categoría "Vasos" no está/, /línea 3, stock: .*entero/, /gramos_pote o las bochas/, /31\/02\/2027/]) assert.match(todo, e);
});

test("avisa columnas que faltan o que no conoce", () => {
  assert.match(conArchivos({ zonas: "nombre;precio\nCentro;1\n" }).errores.join("\n"), /falta la columna costo[\s\S]*no conozco la columna precio/);
});
