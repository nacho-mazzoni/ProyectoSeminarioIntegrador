export interface SaborColor {
  fondo: string;
  /** Dark flavors need cream text to stay readable. */
  oscuro: boolean;
}

// First match wins: specific names go before generic ones ("chocolate blanco" before "chocolate").
const COLORES: [palabras: string[], variable: string, oscuro?: boolean][] = [
  [["chocolate blanco", "crema", "coco", "americana", "mascarpone"], "--sabor-crema"],
  [["dulce de leche", "caramelo"], "--sabor-dulce-de-leche"],
  [["chocolate", "cacao"], "--sabor-chocolate", true],
  [["vainilla", "banana", "sambayon"], "--sabor-vainilla"],
  [["limon", "anana"], "--sabor-limon"],
  [["frutilla", "cereza"], "--sabor-frutilla"],
  [["frambuesa", "frutos rojos", "mora", "arandano"], "--sabor-frutos-rojos", true],
  [["maracuya", "mango", "durazno", "naranja"], "--sabor-maracuya"],
  [["pistacho", "menta"], "--pistacho"],
  [["cafe", "tiramisu"], "--sabor-cafe", true],
];

/** Color of a flavor in the store, by name. Unknown flavors use the brand gold. */
export function getSaborColor(nombre: string): SaborColor {
  const limpio = nombre.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
  const match = COLORES.find(([palabras]) => palabras.some((p) => limpio.includes(p)));
  return { fondo: `var(${match?.[1] ?? "--dorado"})`, oscuro: match?.[2] ?? false };
}
