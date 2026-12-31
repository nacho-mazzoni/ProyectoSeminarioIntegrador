"use client";

import { Check } from "lucide-react";
import type { DatosTransferencia, PedidoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { useAvisarTransferencia } from "@/hooks/use-avisar-transferencia";
import { DatosCuenta } from "@/components/orders/DatosCuenta";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";

/**
 * Last step of a purchase by transfer: how much, where to, and "Ya transferí". Closing it loses nothing: the order is
 * already placed and "Mis pedidos" shows the same data.
 */
export function TransferenciaDialog({ order, datos, onCerrar }: { order: PedidoResponse; datos: DatosTransferencia; onCerrar: () => void }) {
  const avisar = useAvisarTransferencia(order.idPedido, onCerrar);

  return (
    <Dialog open onOpenChange={(abierto) => !abierto && !avisar.isPending && onCerrar()}>
      {/* A tap outside must not close it: on a phone people come and go from the bank's app. */}
      <DialogContent onInteractOutside={(e) => e.preventDefault()}>
        <DialogHeader className="pr-6">
          <DialogTitle>Transferí para terminar tu compra</DialogTitle>
          <DialogDescription>
            Pedido #{order.idPedido}. Enviá el total {datos.alias ? "al alias" : "a la cuenta"} de Rumba Habana.
          </DialogDescription>
        </DialogHeader>
        <div className="rounded-2xl bg-secondary p-4 text-center">
          <p className="text-sm text-muted-foreground">Total a transferir</p>
          <p className="font-display text-4xl font-semibold tabular-nums">{formatPrice(order.total)}</p>
        </div>
        <DatosCuenta datos={datos} />
        <p className="text-sm text-muted-foreground">
          Cuando la hayas hecho, tocá <strong className="text-foreground">Ya transferí</strong>. Una vez que recibamos el pago,
          empezamos a preparar tu pedido.
        </p>
        <div className="space-y-2">
          <Button size="lg" className="w-full rounded-full" loading={avisar.isPending} onClick={() => avisar.mutate()}>
            <Check className="size-4" />
            Ya transferí
          </Button>
          <Button variant="ghost" className="w-full rounded-full" disabled={avisar.isPending} onClick={onCerrar}>
            Transferir más tarde
          </Button>
        </div>
      </DialogContent>
    </Dialog>
  );
}
