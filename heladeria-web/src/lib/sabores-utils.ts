import { normalizar } from "@/lib/sabor-color";

// First match wins; anything unmatched is a "Crema" (vainilla, tramontana, menta, americana...).
const CATEGORIAS: [nombre: string, palabras: string[]][] = [
  ["Dulces de Leche", ["dulce de leche"]],
  ["Chocolates", ["chocolate", "cacao"]],
  ["Frutales", [
    "frutilla", "limon", "frambuesa", "frutos", "mora", "arandano", "cereza", "maracuya", "mango", "durazno", "naranja",
    "anana", "banana", "melon", "sandia", "kiwi", "uva", "pomelo", "manzana",
  ]],
];
const ORDEN = ["Chocolates", "Dulces de Leche", "Frutales", "Cremas"];

/** Flavors grouped for the mobile list, in a fixed order and without empty categories. */
export function agruparSabores<T extends { nombre: string }>(sabores: T[]): { nombre: string; sabores: T[] }[] {
  const categoria = (s: T) => {
    const limpio = normalizar(s.nombre);
    return CATEGORIAS.find(([, palabras]) => palabras.some((p) => limpio.includes(p)))?.[0] ?? "Cremas";
  };
  return ORDEN
    .map((nombre) => ({ nombre, sabores: sabores.filter((s) => categoria(s) === nombre) }))
    .filter((g) => g.sabores.length > 0);
}

/**
 * Tiles per row (up to `max`) so the mosaic is always a full rectangle, whatever the number of flavors:
 * 5 → [3, 2], 7 → [4, 3], 8 → [4, 4].
 */
export function filasMosaico(total: number, max: number): number[] {
  const filas = Math.ceil(total / max);
  return Array.from({ length: filas }, (_, i) => Math.floor(total / filas) + (i < total % filas ? 1 : 0));
}
