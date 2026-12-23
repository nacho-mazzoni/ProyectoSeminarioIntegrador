/**
 * Photo of each flavor for /sabores, by exact flavor name in lowercase. Save it in public/assets/sabores/ and
 * add it here, e.g. "dulce de leche granizado": "/assets/sabores/dulce-de-leche-granizado.webp".
 * Flavors without a photo show the illustrated scoop.
 */
const FOTOS: Record<string, string> = {};

export function getSaborImage(nombre: string): string | undefined {
  return FOTOS[nombre.trim().toLowerCase()];
}
