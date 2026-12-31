"use client";

import { useEffect, useState } from "react";
import { usePathname } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { useLiquidarCarrito } from "@/hooks/use-liquidar-carrito";
import { isStaff } from "@/lib/utils";
import { guardarUltimoPedido, leerUltimoPedido, resultadoDelPago } from "@/lib/ultimo-pedido";

/**
 * Empties the cart once the customer says they transferred, or the payment is confirmed, on whatever page they are.
 * A cancelled order leaves the cart as it was, to try again.
 */
export function useVaciarCarritoPagado(): void {
  const { user, isAuthenticated, isReady } = useAuth();
  const liquidar = useLiquidarCarrito();
  const pathname = usePathname();
  const [esperando, setEsperando] = useState(false);

  useEffect(() => {
    const revisar = () => setEsperando(!!leerUltimoPedido()?.carrito);
    revisar();
    window.addEventListener("pageshow", revisar); // "back" restores the page as it was
    return () => window.removeEventListener("pageshow", revisar);
  }, [pathname]);

  const { data: pedidos } = useQuery({
    queryKey: ["orders"],
    queryFn: api.pedidos.listar,
    enabled: esperando && isReady && isAuthenticated && !isStaff(user?.rol),
    refetchInterval: 60_000,
    refetchOnWindowFocus: true,
  });

  useEffect(() => {
    const ultimo = leerUltimoPedido();
    if (!ultimo?.carrito) return;
    const pedido = pedidos?.find((p) => p.idPedido === ultimo.order.idPedido);
    if (!pedido) return;
    const resultado = resultadoDelPago(pedido);
    if (resultado === "esperando") return;
    if (resultado === "pagado") liquidar(pedido);
    else guardarUltimoPedido({ order: pedido, paymentPending: pedido.metodoPago === "mercado_pago" });
    // Still there when the cart was not loaded yet: this runs again as soon as it is.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setEsperando(!!leerUltimoPedido()?.carrito);
  }, [pedidos, liquidar]);
}
