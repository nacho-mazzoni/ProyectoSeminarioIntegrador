"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { api } from "@/services/api";
import type { PedidoResponse } from "@/lib/types";
import { Button } from "@/components/ui/button";

/**
 * The customer said the transfer was sent: somebody looks at the account and either confirms it (the panel's main
 * button) or answers "not there yet", which stops the alert and tells the customer. Nothing is cancelled by itself.
 */
export function TransferenciaPorRevisar({ pedido }: { pedido: PedidoResponse }) {
  const qc = useQueryClient();
  const noVista = useMutation({
    mutationFn: () => api.admin.pedidos.transferenciaNoVista(pedido.idPedido),
    onSuccess: () => toast.success("Le avisamos al cliente que todavía no llegó"),
    onError: (e) => toast.error(e instanceof Error ? e.message : "No se pudo avisar al cliente"),
    onSettled: () => {
      qc.invalidateQueries({ queryKey: ["admin-orders"] });
      qc.invalidateQueries({ queryKey: ["avisos-pendientes"] });
      qc.invalidateQueries({ queryKey: ["admin-order-avisos", pedido.idPedido] });
    },
  });
  const hora = (iso: string) => new Date(iso).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" });

  if (!pedido.transferenciaAvisadaEn) {
    return pedido.transferenciaNoVistaEn ? (
      <p className="text-sm text-muted-foreground">
        A las {hora(pedido.transferenciaNoVistaEn)} todavía no había llegado. El cliente puede volver a avisar.
      </p>
    ) : null;
  }
  return (
    <div className="space-y-2">
      <p className="text-sm">
        El cliente avisó a las <strong className="tabular-nums">{hora(pedido.transferenciaAvisadaEn)}</strong> que ya transfirió. Mirá la cuenta.
      </p>
      <Button variant="outline" className="w-full" loading={noVista.isPending} onClick={() => noVista.mutate()}>
        Todavía no la veo
      </Button>
    </div>
  );
}
