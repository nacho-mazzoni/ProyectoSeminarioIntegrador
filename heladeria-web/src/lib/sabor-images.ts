import { normalizar } from "@/lib/sabor-color";

/**
 * Full-bleed image of each flavor for the /sabores mosaic, by flavor name (lowercase, no accents). The current ones
 * are generated textures (`npm run sabores`); to use a real photo, save it in public/assets/sabores/ and point to it here.
 */
const IMAGENES: Record<string, string> = {
  "chocolate": "/assets/sabores/chocolate.webp",
  "dulce de leche": "/assets/sabores/dulce-de-leche.webp",
  "dulce de leche granizado": "/assets/sabores/dulce-de-leche-granizado.webp",
  "frutilla": "/assets/sabores/frutilla.webp",
  "limon": "/assets/sabores/limon.webp",
  "menta granizada": "/assets/sabores/menta-granizada.webp",
  "tramontana": "/assets/sabores/tramontana.webp",
  "crema americana": "/assets/sabores/crema-americana.webp",
  "vainilla": "/assets/sabores/vainilla.webp",
};

/** Plain ice cream texture, to tint with the flavor's color when it has no image of its own. */
export const TEXTURA_NEUTRA = "/assets/sabores/crema-americana.webp";

export function getSaborImage(nombre: string): string | undefined {
  return IMAGENES[normalizar(nombre)];
}
