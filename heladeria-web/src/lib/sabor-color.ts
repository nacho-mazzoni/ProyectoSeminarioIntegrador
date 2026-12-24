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
  [["menta"], "--sabor-menta"],
  [["pistacho"], "--pistacho"],
  [["tramontana"], "--sabor-tramontana"],
  [["cafe", "tiramisu"], "--sabor-cafe", true],
];

/** Lowercase and without accents, to match flavors by name. */
export const normalizar = (nombre: string) => nombre.normalize("NFD").replace(/[\u0300-\u036f]/g, "").trim().toLowerCase();

/** WCAG relative luminance of a #RRGGBB color. */
function luminancia(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

// Where --chocolate and --crema-claro text have the same contrast over the color.
const LUMINANCIA_LIMITE = 0.26;

/** Color of a flavor in the store: the one chosen in the panel or, without one, by name (unknown: brand gold). */
export function getSaborColor({ nombre, color }: { nombre: string; color?: string | null }): SaborColor {
  if (color) return { fondo: color, oscuro: luminancia(color) < LUMINANCIA_LIMITE };
  const limpio = normalizar(nombre);
  const match = COLORES.find(([palabras]) => palabras.some((p) => limpio.includes(p)));
  return { fondo: `var(${match?.[1] ?? "--dorado"})`, oscuro: match?.[2] ?? false };
}
