"use client";

import { useState } from "react";
import Link from "next/link";
import { ExternalLink, Loader2 } from "lucide-react";
import { formatPrice } from "@/lib/cart-utils";
import { metodoPagoLabel, CONSUMIDOR_FINAL, etiquetaBochas } from "@/lib/mostrador-utils";
import { cobraAlEntregar, esperaMercadoPago, esperaTransferencia, puedeTomar, sePuedeCancelar, siguienteAccion, ultimoEstado } from "@/lib/pedidos-utils";
import { nombreCorto } from "@/lib/avisos-utils";
import type { PedidoResponse } from "@/lib/types";
import { OrderStatusBadge } from "@/components/orders/OrderStatusBadge";
import { AvisosClientePanel } from "@/components/pedidos/AvisosClientePanel";
import { FacturacionPanel } from "@/components/pedidos/FacturacionPanel";
import { TransferenciaPorRevisar } from "@/components/pedidos/TransferenciaPorRevisar";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { Textarea } from "@/components/ui/textarea";

interface PedidoPanelProps {
  pedido: PedidoResponse | null;
  procesando: boolean;
  onClose: () => void;
  onCambiarEstado: (pedido: PedidoResponse, estado: string, motivo?: string) => void;
  /** Takes the order (turns its alert off everywhere and starts preparing it). */
  onTomar?: (pedido: PedidoResponse) => void;
}

/** Side panel with the order detail and its actions (advance, confirm payment, cancel with a reason). */
export function PedidoPanel({ pedido, procesando, onClose, onCambiarEstado, onTomar }: PedidoPanelProps) {
  return (
    <Sheet open={!!pedido} onOpenChange={(o) => !o && onClose()}>
      <SheetContent side="right" className="flex w-full flex-col gap-0 p-0 sm:max-w-md">
        {pedido && <Contenido key={pedido.idPedido} pedido={pedido} procesando={procesando} onCambiarEstado={onCambiarEstado} onTomar={onTomar} />}
      </SheetContent>
    </Sheet>
  );
}

function Contenido({ pedido, procesando, onCambiarEstado, onTomar }: Omit<PedidoPanelProps, "onClose" | "pedido"> & { pedido: PedidoResponse }) {
  const [cancelando, setCancelando] = useState(false);
  const [motivo, setMotivo] = useState("");
  const [confirmandoPago, setConfirmandoPago] = useState(false);
  const estado = ultimoEstado(pedido);
  const tomable = !!onTomar && puedeTomar(pedido);
  // Taking an order already moves it to "en preparación": one button instead of two.
  const accion = tomable ? null : siguienteAccion(pedido);
  const efectivo = cobraAlEntregar(pedido) && (accion !== null || tomable);
  const transferencia = esperaTransferencia(pedido);
  const mercadoPago = esperaMercadoPago(pedido);
  const delivery = pedido.metodoEntrega.toLowerCase() === "delivery";

  return (
    <>
      <SheetHeader className="border-b border-border px-5 py-4 text-left">
        <div className="flex items-center gap-2">
          <SheetTitle>{pedido.numeroSeguimiento ?? `Pedido #${pedido.idPedido}`}</SheetTitle>
          <OrderStatusBadge status={estado} />
        </div>
        <SheetDescription>
          {new Date(pedido.fecha).toLocaleString("es-AR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}
          {" · "}
          {delivery ? "Delivery" : "Retiro en local"}
        </SheetDescription>
      </SheetHeader>

      <div className="min-h-0 flex-1 space-y-5 overflow-y-auto px-5 py-4 text-sm">
        <section className="space-y-1">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Cliente</h3>
          <p>{pedido.cliente ?? CONSUMIDOR_FINAL}</p>
          {delivery && pedido.direccion && <p className="text-muted-foreground">{pedido.direccion}</p>}
          {pedido.tomadoPor && (
            <p className="text-xs text-muted-foreground">
              Tomado por <span className="font-medium text-foreground">{nombreCorto(pedido.tomadoPor)}</span>
              {pedido.tomadoEn && ` a las ${new Date(pedido.tomadoEn).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}`}
            </p>
          )}
        </section>

        {pedido.facturacion && (
          <section className="space-y-2">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Factura</h3>
            <FacturacionPanel pedido={pedido} />
          </section>
        )}

        {pedido.canal !== "MOSTRADOR" && pedido.cliente && (
          <section className="space-y-2">
            <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Avisos al cliente</h3>
            <AvisosClientePanel pedido={pedido} />
          </section>
        )}

        <section className="space-y-2">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Productos</h3>
          <ul className="space-y-2">
            {pedido.detalles.map((d) => (
              <li key={d.idDetalle} className="flex justify-between gap-3">
                <div>
                  <p className="font-medium">{d.cantidad} × {d.producto}</p>
                  {d.cantidadBochas ? <p className="text-xs text-muted-foreground">{etiquetaBochas(d.cantidadBochas)}</p> : null}
                  {d.sabores.length > 0 && <p className="text-xs text-muted-foreground">{d.sabores.join(", ")}</p>}
                  {d.adicionales.length > 0 && <p className="text-xs text-muted-foreground">+ {d.adicionales.join(", ")}</p>}
                </div>
                <span className="tabular-nums">{formatPrice(d.precioUnitHist * d.cantidad)}</span>
              </li>
            ))}
          </ul>
          <p className="flex justify-between border-t border-border pt-2 font-semibold">
            <span>Total{pedido.promocion ? ` (${pedido.promocion})` : ""}</span>
            <span className="tabular-nums">{formatPrice(pedido.total)}</span>
          </p>
          <p className="text-xs text-muted-foreground">
            Pago: {metodoPagoLabel(pedido.metodoPago)}{pedido.estadoPago ? ` · ${pedido.estadoPago}` : ""}
          </p>
        </section>

        <section className="space-y-2">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Historial</h3>
          <ol className="space-y-1.5">
            {[...pedido.historial].reverse().map((h) => (
              <li key={h.idHist} className="flex items-baseline justify-between gap-2">
                <span><OrderStatusBadge status={h.estado} />{h.notas && <span className="ml-2 text-xs text-muted-foreground">{h.notas}</span>}</span>
                <span className="text-xs tabular-nums text-muted-foreground">
                  {new Date(h.fechaHora).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}
                </span>
              </li>
            ))}
          </ol>
        </section>
      </div>

      <footer className="space-y-2 border-t border-border px-5 py-4">
        {cancelando ? (
          <div className="space-y-2">
            <Textarea autoFocus value={motivo} onChange={(e) => setMotivo(e.target.value)} placeholder="Motivo de la cancelación (obligatorio)" maxLength={300} />
            <div className="flex gap-2">
              <Button variant="outline" className="flex-1" onClick={() => setCancelando(false)}>Volver</Button>
              <Button
                variant="destructive"
                className="flex-1"
                disabled={motivo.trim() === "" || procesando}
                onClick={() => onCambiarEstado(pedido, "CANCELADO", motivo.trim())}
              >
                {procesando && <Loader2 className="animate-spin" />}
                Cancelar pedido
              </Button>
            </div>
          </div>
        ) : (transferencia || mercadoPago) && confirmandoPago ? (
          <div className="space-y-3">
            <p className="text-sm">
              ¿Ya viste los <strong className="tabular-nums">{formatPrice(pedido.total)}</strong> en la cuenta? El pedido pasa a pagado y el
              importe se suma a la caja abierta. No se puede deshacer.
            </p>
            <div className="flex gap-2">
              <Button variant="outline" className="flex-1" disabled={procesando} onClick={() => setConfirmandoPago(false)}>Volver</Button>
              <Button className="flex-1" loading={procesando} onClick={() => onCambiarEstado(pedido, "PAGADO")}>Sí, llegó</Button>
            </div>
          </div>
        ) : (
          <>
            {transferencia && (
              <Button size="lg" className="h-12 w-full text-base" disabled={procesando} onClick={() => setConfirmandoPago(true)}>
                Confirmar transferencia
              </Button>
            )}
            {transferencia && <TransferenciaPorRevisar pedido={pedido} />}
            {mercadoPago && (
              <>
                <p className="text-sm text-muted-foreground">
                  {pedido.estadoPago === "rechazado" ? "Mercado Pago rechazó el pago." : "Todavía no pagó en Mercado Pago."} Si no
                  paga a tiempo, se cancela solo.
                </p>
                <Button variant="outline" className="w-full" disabled={procesando} onClick={() => setConfirmandoPago(true)}>
                  Pagó por transferencia
                </Button>
              </>
            )}
            {efectivo && (
              <p className="text-sm text-muted-foreground">
                Se cobran <strong className="tabular-nums text-foreground">{formatPrice(pedido.total)}</strong> en efectivo al entregarlo, y se
                suman a la caja abierta.
              </p>
            )}
            {tomable && (
              <Button size="lg" className="h-12 w-full text-base" loading={procesando} onClick={() => onTomar!(pedido)}>
                Tomar y preparar
              </Button>
            )}
            {accion && (
              <Button size="lg" className="h-12 w-full text-base" disabled={procesando} onClick={() => onCambiarEstado(pedido, accion.estado)}>
                {procesando && <Loader2 className="animate-spin" />}
                {accion.etiqueta}
              </Button>
            )}
            {estado === "PENDIENTE" && !transferencia && !mercadoPago && !efectivo && (
              <Button variant="outline" className="w-full" disabled={procesando} onClick={() => onCambiarEstado(pedido, "PAGADO")}>
                Confirmar pago manualmente
              </Button>
            )}
            <div className="flex gap-2">
              {sePuedeCancelar(pedido) && (
                <Button variant="ghost" className="flex-1 text-destructive" onClick={() => setCancelando(true)}>Cancelar pedido</Button>
              )}
              <Button asChild variant="ghost" className="flex-1">
                <Link href={`/admin/pedidos/${pedido.idPedido}`}>
                  Ver completo <ExternalLink />
                </Link>
              </Button>
            </div>
          </>
        )}
      </footer>
    </>
  );
}
