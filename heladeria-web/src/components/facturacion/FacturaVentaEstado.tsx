"use client";

import { useQuery } from "@tanstack/react-query";
import { Loader2, Printer } from "lucide-react";
import { api } from "@/services/api";
import { COMPROBANTE_ESTADO_LABELS, COMPROBANTE_ESTADO_TONOS, facturaDe } from "@/lib/factura-utils";
import type { ComprobanteResponse, PedidoResponse } from "@/lib/types";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { Button } from "@/components/ui/button";

/** How long the cashier waits for the CAE on screen; after that it keeps going in the background. */
const ESPERA_MS = 30_000;

/**
 * The invoice of a sale just charged: waits for ARCA's CAE and offers to print it. Printing is
 * always the cashier's choice (button or "I"); if ARCA is slow it is printed later from "Últimas ventas".
 */
export function FacturaVentaEstado({
  pedido,
  onImprimir,
}: {
  pedido: PedidoResponse;
  onImprimir: (c: ComprobanteResponse) => void;
}) {
  const desde = new Date(pedido.fecha).getTime();
  const { data } = useQuery({
    queryKey: ["admin-order", pedido.idPedido, "comprobantes"],
    queryFn: () => api.admin.pedidos.comprobantes(pedido.idPedido),
    refetchInterval: (q) => {
      const f = facturaDe(q.state.data);
      const esperando = !f || f.estado === "PENDIENTE" || f.estado === "ENVIANDO";
      return esperando && Date.now() - desde < ESPERA_MS ? 1500 : false;
    },
  });
  const factura = facturaDe(data);

  if (!factura || ((factura.estado === "PENDIENTE" || factura.estado === "ENVIANDO") && !factura.ultimoError)) {
    return (
      <p className="flex items-center justify-center gap-2 text-sm text-muted-foreground">
        <Loader2 className="size-4 animate-spin" aria-hidden="true" />
        Emitiendo la factura en ARCA…
      </p>
    );
  }

  if (factura.estado === "AUTORIZADO") {
    return (
      <div className="space-y-2">
        <p className="text-sm">
          <span className="font-semibold">{factura.etiqueta} {factura.numeroFormateado}</span>
          <span className="text-muted-foreground"> · CAE {factura.cae}</span>
        </p>
        <Button type="button" variant="outline" onClick={() => onImprimir(factura)}>
          <Printer />
          Imprimir factura
          <kbd className="ml-1 rounded bg-secondary px-1.5 text-xs">I</kbd>
        </Button>
      </div>
    );
  }

  return (
    <div className="space-y-1 text-sm">
      <StatusBadge tono={COMPROBANTE_ESTADO_TONOS[factura.estado]}>Factura {COMPROBANTE_ESTADO_LABELS[factura.estado].toLowerCase()}</StatusBadge>
      {factura.ultimoError && <p className="text-xs text-muted-foreground">{factura.ultimoError}</p>}
      <p className="text-xs text-muted-foreground">
        {factura.estado === "RECHAZADO"
          ? "Se corrige desde Facturas (administración). La venta quedó registrada."
          : "Se reintenta sola; la imprimís después desde Últimas ventas."}
      </p>
    </div>
  );
}
