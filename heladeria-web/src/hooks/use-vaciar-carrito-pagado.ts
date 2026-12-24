"use client";

import { useEffect, useState } from "react";
import { usePathname } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { useCart } from "@/context/cart-context";
import { isStaff } from "@/lib/utils";
import { guardarUltimoPedido, leerUltimoPedido, resultadoDelPago } from "@/lib/ultimo-pedido";

/**
 * Empties the cart once Mercado Pago approves the payment, on whatever page the customer comes back to.
 * A rejected or expired payment leaves the cart as it was, to try again.
 */
export function useVaciarCarritoPagado(): void {
  const { user, isAuthenticated, isReady } = useAuth();
  const { quitarComprados } = useCart();
  const pathname = usePathname();
  const [esperando, setEsperando] = useState(false);

  useEffect(() => {
    const revisar = () => setEsperando(!!leerUltimoPedido()?.carrito);
    revisar();
    window.addEventListener("pageshow", revisar); // "back" from Mercado Pago restores the page as it was
    return () => window.removeEventListener("pageshow", revisar);
  }, [pathname]);

  const { data: pedidos } = useQuery({
    queryKey: ["orders"],
    queryFn: api.pedidos.listar,
    enabled: esperando && isReady && isAuthenticated && !isStaff(user?.rol),
    refetchInterval: 15_000,
    refetchOnWindowFocus: true,
  });

  useEffect(() => {
    const ultimo = leerUltimoPedido();
    if (!ultimo?.carrito) return;
    const pedido = pedidos?.find((p) => p.idPedido === ultimo.order.idPedido);
    if (!pedido) return;
    const resultado = resultadoDelPago(pedido);
    if (resultado === "esperando") return;
    if (resultado === "pagado") quitarComprados(ultimo.carrito);
    // Without `carrito` the order is settled: it is never taken out of the cart twice.
    guardarUltimoPedido({ order: pedido, paymentPending: resultado !== "pagado" });
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setEsperando(false);
  }, [pedidos, quitarComprados]);
}
