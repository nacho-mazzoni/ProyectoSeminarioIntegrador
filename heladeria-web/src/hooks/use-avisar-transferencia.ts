"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useLiquidarCarrito } from "@/hooks/use-liquidar-carrito";
import type { PedidoResponse } from "@/lib/types";

/** "Ya transferí": alerts the shop (screen and Telegram) and empties the cart, because the purchase is done. */
export function useAvisarTransferencia(idPedido: number, alTerminar?: () => void) {
  const queryClient = useQueryClient();
  const liquidar = useLiquidarCarrito();
  return useMutation({
    mutationFn: () => api.pedidos.avisarTransferencia(idPedido),
    onSuccess: (pedido) => {
      liquidar(pedido);
      queryClient.setQueryData<PedidoResponse[]>(["orders"], (prev) => prev?.map((p) => (p.idPedido === idPedido ? pedido : p)));
      toast.success("Le avisamos al local");
      alTerminar?.();
    },
    onError: (e) => toast.error(e instanceof Error ? e.message : "No pudimos avisarle al local. Probá de nuevo."),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ["orders"] }),
  });
}
