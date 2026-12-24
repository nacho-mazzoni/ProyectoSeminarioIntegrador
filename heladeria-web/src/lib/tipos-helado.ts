import type { ProductoResponse } from "@/lib/types";

export type GrupoId = "individuales" | "compartir" | "otros";

export interface TipoHelado {
  id: string;
  nombre: string;
  grupo: GrupoId;
  imagen: string;
}

export const GRUPOS: { id: GrupoId; nombre: string; descripcion: string }[] = [
  { id: "individuales", nombre: "Individuales", descripcion: "Un helado para vos, para comer en el momento." },
  { id: "compartir", nombre: "Para compartir", descripcion: "Potes desde 1/4 kg y postres para llevar a la mesa." },
  { id: "otros", nombre: "Más del menú", descripcion: "" },
];

/**
 * How the store names and groups the backend categories. Only presentation: the panel, the POS and the
 * database keep the original names. Matched by words in the category name, first match wins.
 */
const TIPOS: (TipoHelado & { palabras: string[] })[] = [
  { id: "cucuruchos-y-vasitos", nombre: "Cucuruchos y vasitos", grupo: "individuales", imagen: "/assets/products/heladosporgusto.webp", palabras: ["cucurucho", "vasito"] },
  { id: "palitos", nombre: "Palitos", grupo: "individuales", imagen: "/assets/products/palitodeagua.webp", palabras: ["palito"] },
  { id: "potes", nombre: "Potes", grupo: "compartir", imagen: "/assets/products/pote1Kg.webp", palabras: ["pote"] },
  { id: "postres", nombre: "Postres especiales", grupo: "compartir", imagen: "/assets/products/postreespecial.webp", palabras: ["postre"] },
];

/** A category the store doesn't know yet keeps its own name, under "Más del menú". */
export function getTipo(nombreCategoria: string): TipoHelado {
  const lower = nombreCategoria.toLowerCase();
  const tipo = TIPOS.find((t) => t.palabras.some((p) => lower.includes(p)));
  if (tipo) return { id: tipo.id, nombre: tipo.nombre, grupo: tipo.grupo, imagen: tipo.imagen };
  return { id: lower.replace(/\s+/g, "-"), nombre: nombreCategoria, grupo: "otros", imagen: "/assets/products/heladosporgusto.webp" };
}

export interface TipoConProductos extends TipoHelado {
  productos: ProductoResponse[];
}

/** Products by type, in store order; types without products are left out. */
export function agruparPorTipo(productos: ProductoResponse[]): TipoConProductos[] {
  const porId = new Map<string, TipoConProductos>();
  for (const p of productos) {
    const tipo = getTipo(p.categoria.nombre);
    const actual = porId.get(tipo.id);
    if (actual) actual.productos.push(p);
    else porId.set(tipo.id, { ...tipo, productos: [p] });
  }
  // Tubs from the smallest to the largest; the rest keep the order they came in.
  for (const t of porId.values()) t.productos.sort((a, b) => (a.gramosPorUnidad ?? 0) - (b.gramosPorUnidad ?? 0));

  const orden = (id: string) => {
    const i = TIPOS.findIndex((t) => t.id === id);
    return i === -1 ? TIPOS.length : i;
  };
  return [...porId.values()].sort((a, b) => orden(a.id) - orden(b.id));
}

export function textoSabores(maxSabores: number): string {
  return maxSabores === 1 ? "1 sabor" : `Hasta ${maxSabores} sabores`;
}
