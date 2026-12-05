import type { GustoPendienteResponse, RegistroGustosRequest, SaborResponse } from "@/lib/types";

/** Scoops (or shares of a pot) chosen so far, by flavour id. */
export type Seleccion = Record<number, number>;

/** Most shares a single flavour can take in a pot: keeps the split readable. */
export const MAX_PARTES_POTE = 6;

export function totalElegido(sel: Seleccion): number {
  return Object.values(sel).reduce((sum, n) => sum + n, 0);
}

/** Different flavours picked. */
export function gustosElegidos(sel: Seleccion): number {
  return Object.values(sel).filter((n) => n > 0).length;
}

/** Scoops still to assign (cones and cups); 0 for pots. */
export function bochasFaltantes(linea: GustoPendienteResponse, sel: Seleccion): number {
  return linea.tipoConsumo === "BOCHA" ? Math.max(0, (linea.bochasTotales ?? 0) - totalElegido(sel)) : 0;
}

/** Cones/cups must split exactly the sold scoops; pots need 1..max flavours. */
export function puedeRegistrar(linea: GustoPendienteResponse, sel: Seleccion): boolean {
  if (linea.tipoConsumo === "BOCHA") return totalElegido(sel) === (linea.bochasTotales ?? 0) && totalElegido(sel) > 0;
  const n = gustosElegidos(sel);
  return n > 0 && (linea.maxGustos == null || n <= linea.maxGustos);
}

/** Adds one scoop/share of a flavour, or returns the same selection when the limits forbid it. */
export function sumarGusto(linea: GustoPendienteResponse, sel: Seleccion, idSabor: number): Seleccion {
  const actual = sel[idSabor] ?? 0;
  if (linea.tipoConsumo === "BOCHA") {
    if (bochasFaltantes(linea, sel) <= 0) return sel;
  } else {
    if (actual === 0 && linea.maxGustos != null && gustosElegidos(sel) >= linea.maxGustos) return sel;
    if (actual >= MAX_PARTES_POTE) return sel;
  }
  return { ...sel, [idSabor]: actual + 1 };
}

export function restarGusto(sel: Seleccion, idSabor: number): Seleccion {
  const actual = sel[idSabor] ?? 0;
  if (actual <= 0) return sel;
  const { [idSabor]: _quitado, ...resto } = sel;
  void _quitado;
  return actual === 1 ? resto : { ...resto, [idSabor]: actual - 1 };
}

/** Every remaining scoop goes to one flavour (the usual "2 bochas de dulce de leche"). */
export function completarConGusto(linea: GustoPendienteResponse, sel: Seleccion, idSabor: number): Seleccion {
  const faltan = bochasFaltantes(linea, sel);
  return faltan > 0 ? { ...sel, [idSabor]: (sel[idSabor] ?? 0) + faltan } : sel;
}

export function toRegistroRequest(sel: Seleccion): RegistroGustosRequest {
  return {
    gustos: Object.entries(sel)
      .filter(([, bochas]) => bochas > 0)
      .map(([idSabor, bochas]) => ({ idSabor: Number(idSabor), bochas })),
  };
}

/** Flavours a line accepts: its own list, or every flavour when it has none. Sorted by name. */
export function saboresParaLinea(linea: GustoPendienteResponse, todos: SaborResponse[]): SaborResponse[] {
  const permitidos = linea.idsSaborPermitidos;
  const base = permitidos.length > 0 ? todos.filter((s) => permitidos.includes(s.idSabor)) : todos;
  return [...base].sort((a, b) => a.nombre.localeCompare(b.nombre, "es"));
}

/** "Pote 1 Kg" / "2 bochas": what the cashier must serve, for the queue headings. */
export function resumenLinea(linea: GustoPendienteResponse): string {
  if (linea.tipoConsumo === "BOCHA") {
    const n = linea.bochasTotales ?? 0;
    return `${n} ${n === 1 ? "bocha" : "bochas"} en total`;
  }
  return linea.maxGustos ? `hasta ${linea.maxGustos} ${linea.maxGustos === 1 ? "gusto" : "gustos"}` : "elegí los gustos";
}
