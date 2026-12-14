import { Check } from "lucide-react";
import type { PedidoResponse } from "@/lib/types";
import { fraseDelEstado, motivoCancelacion, pasosDelPedido } from "@/lib/avisos-cliente";
import { cn } from "@/lib/utils";

type PedidoTimeline = Pick<PedidoResponse, "historial" | "aceptadoEn" | "metodoEntrega" | "metodoPago" | "estadoPago">;

/**
 * Where the order is, for the customer: Recibido → Aceptado → Listo / En camino → Entregado.
 * Done steps in pistacho with a check (the colour never goes alone); a cancellation shows its
 * reason in terracota instead.
 */
export function OrderTimeline({ order }: { order: PedidoTimeline }) {
  const pasos = pasosDelPedido(order);
  const frase = fraseDelEstado(order);
  const motivo = motivoCancelacion(order);

  if (pasos.length === 0) {
    return (
      <div className="mt-4 rounded-2xl bg-terracota/10 p-3 text-sm text-terracota" role="status">
        <p className="font-medium">{frase}</p>
        {motivo && <p className="mt-0.5">Motivo: {motivo}</p>}
      </div>
    );
  }

  return (
    <div className="mt-4" aria-live="polite">
      <ol className="grid grid-cols-4 gap-1" aria-label="Estado del pedido">
        {pasos.map((p, i) => (
          <li key={p.clave} className="flex flex-col items-center gap-1.5 text-center">
            <div className="flex w-full items-center">
              <span className={cn("h-0.5 flex-1", i === 0 ? "invisible" : p.hecho ? "bg-pistacho" : "bg-border")} />
              <span
                className={cn(
                  "grid size-6 shrink-0 place-items-center rounded-full border-2 transition-colors",
                  p.hecho ? "border-pistacho bg-pistacho text-chocolate" : "border-border bg-card text-transparent",
                  p.actual && "ring-4 ring-pistacho/35",
                )}
                aria-hidden
              >
                <Check className="size-3.5" strokeWidth={3} />
              </span>
              <span className={cn("h-0.5 flex-1", i === pasos.length - 1 ? "invisible" : pasos[i + 1].hecho ? "bg-pistacho" : "bg-border")} />
            </div>
            <span className={cn("text-[11px] leading-tight sm:text-xs", p.actual ? "font-semibold text-foreground" : "text-muted-foreground")}>
              {p.etiqueta}
              <span className="sr-only">{p.hecho ? " (hecho)" : " (pendiente)"}</span>
            </span>
          </li>
        ))}
      </ol>
      <p className="mt-3 text-sm font-medium">{frase}</p>
    </div>
  );
}
