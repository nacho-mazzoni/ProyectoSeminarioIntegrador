import { quitarAdicionalesSueltos } from "@/lib/cart-utils";
import type { CartItem, PedidoResponse } from "@/lib/types";

/** The order just placed, kept in the browser until the customer closes its confirmation in /orders. */
export interface UltimoPedido {
  order: PedidoResponse;
  paymentPending: boolean;
  /** What was in the cart: it leaves the cart once the customer says they transferred, or the payment is approved. */
  carrito?: LineaComprada[];
  /** What was asked for, as sent. Confirming exactly the same again shows this order instead of placing another one. */
  solicitud?: string;
}

export interface LineaComprada {
  id: string;
  cantidad: number;
}

const CLAVE = "rumba-habana-last-order";

export function leerUltimoPedido(): UltimoPedido | null {
  try {
    const guardado = localStorage.getItem(CLAVE);
    return guardado ? (JSON.parse(guardado) as UltimoPedido) : null;
  } catch {
    localStorage.removeItem(CLAVE);
    return null;
  }
}

export function guardarUltimoPedido(ultimo: UltimoPedido): void {
  localStorage.setItem(CLAVE, JSON.stringify(ultimo));
}

export function olvidarUltimoPedido(): void {
  localStorage.removeItem(CLAVE);
}

export type ResultadoPago = "esperando" | "pagado" | "fallido";

/**
 * What happened with the payment, for the cart and the confirmation. Looks at the whole history: a paid order may
 * already be in preparation, or even cancelled. A transfer the customer says they sent ends the purchase.
 */
export function resultadoDelPago(pedido: Pick<PedidoResponse, "historial" | "transferenciaAvisadaEn">): ResultadoPago {
  const estados = pedido.historial.map((h) => h.estado);
  if (estados.includes("PAGADO")) return "pagado";
  if (estados.includes("RECHAZADO") || estados.includes("CANCELADO")) return "fallido";
  return pedido.transferenciaAvisadaEn ? "pagado" : "esperando";
}

export function lineasCompradas(items: CartItem[]): LineaComprada[] {
  return items.map((i) => ({ id: i.id, cantidad: i.quantity }));
}

/** Takes out only what was bought: anything added to the cart after paying stays. */
export function quitarComprados(items: CartItem[], comprados: LineaComprada[]): CartItem[] {
  const cantidades = new Map(comprados.map((c) => [c.id, c.cantidad]));
  return quitarAdicionalesSueltos(items
    .map((i) => ({ ...i, quantity: i.quantity - (cantidades.get(i.id) ?? 0) }))
    .filter((i) => i.quantity > 0));
}
