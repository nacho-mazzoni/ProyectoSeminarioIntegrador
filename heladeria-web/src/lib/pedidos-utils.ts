import type { PedidoResponse } from "@/lib/types";

/** Latest state of an order (the history is chronological). */
export function ultimoEstado(pedido: Pick<PedidoResponse, "historial">): string {
  const h = pedido.historial;
  return h.length > 0 ? h[h.length - 1].estado : "PENDIENTE";
}

export interface AccionPedido {
  estado: string;
  etiqueta: string;
}

/**
 * The step that moves an order forward one state, following the server rules:
 * PAGADO -> EN_PREPARACION -> (retiro) LISTO_PARA_RETIRO | (delivery) EN_CAMINO -> ENTREGADO.
 * PENDIENTE has none while it waits for the payment. Cash is charged on delivery, so it goes straight to the kitchen.
 */
export function siguienteAccion(pedido: Pick<PedidoResponse, "historial" | "metodoEntrega" | "canal" | "metodoPago" | "estadoPago">): AccionPedido | null {
  switch (ultimoEstado(pedido)) {
    case "PENDIENTE":
      return cobraAlEntregar(pedido) ? { estado: "EN_PREPARACION", etiqueta: "Preparar" } : null;
    case "PAGADO":
      return { estado: "EN_PREPARACION", etiqueta: "Preparar" };
    case "EN_PREPARACION":
      return pedido.metodoEntrega.toLowerCase() === "delivery"
        ? { estado: "EN_CAMINO", etiqueta: "Enviar" }
        : { estado: "LISTO_PARA_RETIRO", etiqueta: "Listo para retirar" };
    case "LISTO_PARA_RETIRO":
    case "EN_CAMINO":
      return { estado: "ENTREGADO", etiqueta: cobraAlEntregar(pedido) ? "Entregar y cobrar" : "Entregar" };
    default:
      return null;
  }
}

/** A web order in cash whose money was not collected yet: delivering it adds the total to the open cash shift. */
export function cobraAlEntregar(pedido: Pick<PedidoResponse, "canal" | "metodoPago" | "estadoPago">): boolean {
  return pedido.canal !== "MOSTRADOR" && pedido.metodoPago === "efectivo" && pedido.estadoPago === "pendiente";
}

/** Orders that can still be cancelled by staff (server rule): also a cash delivery that nobody paid at the door. */
export function sePuedeCancelar(pedido: Pick<PedidoResponse, "historial" | "canal" | "metodoPago" | "estadoPago">): boolean {
  const e = ultimoEstado(pedido);
  return e === "PENDIENTE" || e === "EN_PREPARACION" || (e === "EN_CAMINO" && cobraAlEntregar(pedido));
}

/**
 * Whether somebody can take the order (same rule as the server, AvisoPedidoService.esPendiente):
 * online, not taken yet, and paid or in cash (charged on delivery). Taking it also starts preparing it.
 */
export function puedeTomar(pedido: Pick<PedidoResponse, "historial" | "canal" | "tomadoPor" | "metodoPago">): boolean {
  if (pedido.canal === "MOSTRADOR" || pedido.tomadoPor) return false;
  const e = ultimoEstado(pedido);
  return e === "PAGADO" || (e === "PENDIENTE" && pedido.metodoPago === "efectivo");
}

/** A web order by transfer that somebody still has to confirm (it cannot be prepared before that). */
export function esperaTransferencia(pedido: Pick<PedidoResponse, "historial" | "canal" | "metodoPago">): boolean {
  return pedido.canal !== "MOSTRADOR" && pedido.metodoPago === "transferencia" && ultimoEstado(pedido) === "PENDIENTE";
}

/**
 * A web order still unpaid in Mercado Pago (or rejected there). It is cancelled by itself when its time runs out; if
 * the customer sends a transfer instead, somebody confirms it like any other.
 */
export function esperaMercadoPago(pedido: Pick<PedidoResponse, "historial" | "canal" | "metodoPago">): boolean {
  return pedido.canal !== "MOSTRADOR" && pedido.metodoPago === "mercado_pago" && ultimoEstado(pedido) === "PENDIENTE";
}

export interface ColumnaCola {
  id: string;
  titulo: string;
  estados: string[];
}

export const COLUMNAS_COLA: ColumnaCola[] = [
  // Transfers to confirm and Mercado Pago orders still being paid; the queue hides the column when it is empty.
  { id: "pendiente", titulo: "Esperando pago", estados: ["PENDIENTE"] },
  // Paid ones, and deliveries in cash (agruparCola).
  { id: "pagado", titulo: "Para preparar", estados: ["PAGADO"] },
  { id: "preparacion", titulo: "En preparación", estados: ["EN_PREPARACION"] },
  { id: "listo", titulo: "Listos / en camino", estados: ["LISTO_PARA_RETIRO", "EN_CAMINO"] },
  { id: "entregado", titulo: "Entregados hoy", estados: ["ENTREGADO"] },
];

/** Groups orders in the queue columns (oldest first inside a column: the one waiting longest goes first). */
export function agruparCola(pedidos: PedidoResponse[]): Record<string, PedidoResponse[]> {
  const out: Record<string, PedidoResponse[]> = Object.fromEntries(COLUMNAS_COLA.map((c) => [c.id, []]));
  for (const p of pedidos) {
    const estado = ultimoEstado(p);
    const col = COLUMNAS_COLA.find((c) => estado === "PENDIENTE" && cobraAlEntregar(p) ? c.id === "pagado" : c.estados.includes(estado));
    if (col) out[col.id].push(p);
  }
  for (const id of Object.keys(out)) {
    out[id].sort((a, b) => (id === "entregado" ? b.fecha.localeCompare(a.fecha) : a.fecha.localeCompare(b.fecha)));
  }
  return out;
}

/** Minutes since a date (never negative). */
export function minutosDesde(fecha: string, ahora: number): number {
  return Math.max(0, Math.floor((ahora - new Date(fecha).getTime()) / 60_000));
}

export function etiquetaEspera(minutos: number): string {
  if (minutos < 1) return "recién";
  if (minutos < 60) return `${minutos} min`;
  return `${Math.floor(minutos / 60)} h ${minutos % 60} min`;
}
