"use client";

import { useCallback } from "react";
import { useCart } from "@/context/cart-context";
import { guardarUltimoPedido, leerUltimoPedido } from "@/lib/ultimo-pedido";
import type { PedidoResponse } from "@/lib/types";

/** Takes a finished purchase out of the cart, once: without `carrito` the order is already settled. */
export function useLiquidarCarrito(): (pedido: PedidoResponse) => void {
  const { quitarComprados } = useCart();
  return useCallback((pedido) => {
    const ultimo = leerUltimoPedido();
    if (!ultimo?.carrito || ultimo.order.idPedido !== pedido.idPedido) return;
    // First the cart, then the mark: if the page closes in between, the next one takes it out again.
    if (quitarComprados(ultimo.carrito)) guardarUltimoPedido({ order: pedido, paymentPending: false });
  }, [quitarComprados]);
}
