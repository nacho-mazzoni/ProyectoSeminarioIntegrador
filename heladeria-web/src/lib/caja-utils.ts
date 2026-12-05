/** Helpers of the cash shift screens (opening, counting, closing). Pure, so they are tested. */

/** Argentine banknotes, largest first. */
export const BILLETES = [20000, 10000, 2000, 1000, 500, 200, 100] as const;

/** Parses what the person typed; empty or invalid -> null (never a default amount). */
export function parseMonto(texto: string): number | null {
  const limpio = texto.trim().replace(",", ".");
  if (limpio === "") return null;
  const n = Number(limpio);
  return Number.isFinite(n) && n >= 0 ? Math.round(n * 100) / 100 : null;
}

/** Total of a count by denomination ({ 1000: 3, 500: 2 } -> 4000). Negative or fractional counts are ignored. */
export function totalBilletes(cantidades: Record<number, number>): number {
  return Object.entries(cantidades).reduce((suma, [valor, n]) => {
    const cantidad = Number.isInteger(n) && n > 0 ? n : 0;
    return suma + Number(valor) * cantidad;
  }, 0);
}

export type EstadoDiferencia = "cuadra" | "sobra" | "falta";

/** counted - expected, rounded to cents so 0.1 + 0.2 style noise does not flag a difference. */
export function calcularDiferencia(contado: number, esperado: number): { monto: number; estado: EstadoDiferencia } {
  const monto = Math.round((contado - esperado) * 100) / 100;
  return { monto, estado: monto === 0 ? "cuadra" : monto > 0 ? "sobra" : "falta" };
}

const ULTIMO_FONDO_KEY = "rumba-habana-ultimo-fondo";

/** Last opening cash, only offered as a "Usar $X" shortcut: it is never filled in by itself. */
export function leerUltimoFondo(): number | null {
  try {
    const guardado = localStorage.getItem(ULTIMO_FONDO_KEY);
    return guardado === null ? null : parseMonto(guardado);
  } catch {
    return null;
  }
}

export function guardarUltimoFondo(monto: number): void {
  try {
    localStorage.setItem(ULTIMO_FONDO_KEY, String(monto));
  } catch { /* ignore */ }
}
