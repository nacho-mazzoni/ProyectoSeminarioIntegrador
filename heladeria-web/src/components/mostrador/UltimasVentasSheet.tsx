"use client";

import { useQuery } from "@tanstack/react-query";
import { Printer } from "lucide-react";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { metodoPagoLabel } from "@/lib/mostrador-utils";
import type { PedidoResponse } from "@/lib/types";
import { FacturacionPanel } from "@/components/pedidos/FacturacionPanel";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";

interface UltimasVentasSheetProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onReimprimir: (venta: PedidoResponse) => void;
}

/** Today's counter sales, newest first: reprint the ticket, or invoice one sold without an invoice. */
export function UltimasVentasSheet({ open, onOpenChange, onReimprimir }: UltimasVentasSheetProps) {
  const { data, isLoading } = useQuery({
    queryKey: ["caja-resumen", "ultimas"],
    queryFn: () => api.mostrador.resumen(),
    enabled: open,
    staleTime: 10_000,
  });
  const ventas = (data?.ventas ?? []).slice(0, 20);

  return (
    <Sheet open={open} onOpenChange={onOpenChange}>
      <SheetContent side="right" className="flex w-full flex-col gap-0 p-0 sm:max-w-md">
        <SheetHeader className="border-b border-border px-5 py-4 text-left">
          <SheetTitle>Últimas ventas</SheetTitle>
          <SheetDescription>Las 20 más recientes de hoy. Reimprimí el ticket o facturá una venta si el cliente lo pide.</SheetDescription>
        </SheetHeader>
        <div className="min-h-0 flex-1 overflow-y-auto">
          {isLoading ? (
            <div className="space-y-2 p-5">{Array.from({ length: 5 }).map((_, i) => <Skeleton key={i} className="h-14" />)}</div>
          ) : ventas.length === 0 ? (
            <p className="p-8 text-center text-sm text-muted-foreground">Todavía no hay ventas hoy.</p>
          ) : (
            <ul className="divide-y divide-border">
              {ventas.map((v) => (
                <li key={v.idPedido} className="flex items-center justify-between gap-3 px-5 py-3">
                  <div className="min-w-0 text-sm">
                    <p className="font-semibold tabular-nums">
                      {formatPrice(v.total)} <span className="font-normal text-muted-foreground">· {metodoPagoLabel(v.metodoPago)}</span>
                    </p>
                    <p className="truncate text-xs text-muted-foreground">
                      {new Date(v.fecha).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })} ·{" "}
                      {v.detalles.map((d) => `${d.cantidad}× ${d.producto}`).join(", ")}
                    </p>
                  </div>
                  <div className="flex shrink-0 flex-col items-end gap-1.5">
                    <Button type="button" variant="outline" size="sm" onClick={() => onReimprimir(v)} aria-label={`Reimprimir ticket de ${formatPrice(v.total)}`}>
                      <Printer />
                      Ticket
                    </Button>
                    <FacturacionPanel pedido={v} compacto />
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>
      </SheetContent>
    </Sheet>
  );
}
