/** Stock de sabores: se guarda en gramos y se muestra en baldes (ej. "2,4 baldes"). */

const decimal = new Intl.NumberFormat("es-AR", { maximumFractionDigits: 1 });
const entero = new Intl.NumberFormat("es-AR", { maximumFractionDigits: 0 });

export function gramosABaldes(gramos: number, gramosPorBalde: number): number {
  return gramosPorBalde > 0 ? gramos / gramosPorBalde : 0;
}

export function baldesAGramos(baldes: number, gramosPorBalde: number): number {
  return Math.round(baldes * gramosPorBalde);
}

/** "2,4 baldes", "1 balde". Con signo explícito si se pide (movimientos). */
export function formatBaldes(gramos: number, gramosPorBalde: number, conSigno = false): string {
  const baldes = gramosABaldes(gramos, gramosPorBalde);
  const texto = decimal.format(Math.abs(baldes));
  const unidad = texto === "1" ? "balde" : "baldes";
  const signo = gramos < 0 ? "−" : conSigno && gramos > 0 ? "+" : "";
  return `${signo}${texto} ${unidad}`;
}

export function formatGramos(gramos: number, conSigno = false): string {
  const signo = gramos < 0 ? "−" : conSigno && gramos > 0 ? "+" : "";
  return `${signo}${entero.format(Math.abs(gramos))} g`;
}

export const ETIQUETA_MOVIMIENTO = {
  PRODUCCION: "Producción",
  VENTA: "Venta",
  CANCELACION: "Cancelación",
  AJUSTE: "Ajuste",
  MERMA: "Merma",
} as const;
