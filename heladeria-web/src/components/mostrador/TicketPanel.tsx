"use client";

import { Minus, Plus, ReceiptText, Trash2, Undo2, X } from "lucide-react";
import { formatPrice, lineTotal } from "@/lib/cart-utils";
import { etiquetaBochas } from "@/lib/mostrador-utils";
import type { CartItem } from "@/lib/types";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";

interface TicketPanelProps {
  items: CartItem[];
  total: number;
  /** Units that can still be added for a product (stock minus ticket). */
  disponible: (idProducto: number) => number;
  onCantidad: (id: string, cantidad: number) => void;
  onQuitar: (id: string) => void;
  onCancelar: () => void;
  onCobrar: () => void;
  onDeshacer: () => void;
  puedeDeshacer: boolean;
  className?: string;
}

/** Current sale: lines (the last one is the one the number keys edit), huge total and charge/cancel. */
export function TicketPanel({ items, total, disponible, onCantidad, onQuitar, onCancelar, onCobrar, onDeshacer, puedeDeshacer, className }: TicketPanelProps) {
  const unidades = items.reduce((sum, i) => sum + i.quantity, 0);

  return (
    <aside aria-label="Ticket de la venta" className={cn("min-h-0 flex-col rounded-lg border border-border bg-card", className)}>
      <header className="flex items-center justify-between border-b border-border px-4 py-2.5">
        <div className="flex items-center gap-2">
          <ReceiptText className="size-4 text-primary" aria-hidden="true" />
          <h2 className="text-base font-semibold">Ticket</h2>
          <span className="text-xs text-muted-foreground">
            {unidades} {unidades === 1 ? "unidad" : "unidades"}
          </span>
        </div>
        <Button type="button" variant="ghost" size="sm" className="h-7 gap-1 px-2 text-xs text-muted-foreground" disabled={!puedeDeshacer} onClick={onDeshacer}>
          <Undo2 className="size-3.5" />
          Deshacer
          <kbd className="rounded bg-secondary px-1 text-[0.65rem]">Ctrl Z</kbd>
        </Button>
      </header>

      {items.length === 0 ? (
        <div className="flex flex-1 flex-col items-center justify-center gap-2 px-6 py-8 text-center text-sm text-muted-foreground">
          <ReceiptText className="size-9 opacity-40" aria-hidden="true" />
          <p>Tocá un producto para empezar la venta.</p>
        </div>
      ) : (
        <ul className="min-h-0 flex-1 divide-y divide-border overflow-y-auto px-4">
          {items.map((item, idx) => {
            const ultimo = idx === items.length - 1;
            return (
              <li key={item.id} className={cn("py-2.5", ultimo && "-mx-4 bg-secondary/40 px-4")} aria-current={ultimo ? "true" : undefined}>
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <p className="text-sm font-semibold leading-snug">{item.product.nombre}</p>
                    <p className="text-xs tabular-nums text-muted-foreground">{formatPrice(item.unitPrice)} c/u</p>
                    {item.bochas ? <p className="text-xs text-muted-foreground">{etiquetaBochas(item.bochas)}</p> : null}
                    {item.adicionales.length > 0 && (
                      <p className="text-xs text-muted-foreground">+ {item.adicionales.map((a) => a.nombre).join(", ")}</p>
                    )}
                  </div>
                  <Button type="button" variant="ghost" size="icon" className="size-7 shrink-0 text-muted-foreground" aria-label={`Quitar ${item.product.nombre}`} onClick={() => onQuitar(item.id)}>
                    <X />
                  </Button>
                </div>
                <div className="mt-1.5 flex items-center justify-between">
                  <div className="flex items-center gap-1">
                    <Button type="button" variant="outline" size="icon" className="size-8" aria-label="Restar unidad" onClick={() => onCantidad(item.id, item.quantity - 1)}>
                      <Minus />
                    </Button>
                    <span className="w-8 text-center text-base font-semibold tabular-nums">{item.quantity}</span>
                    <Button type="button" variant="outline" size="icon" className="size-8" aria-label="Sumar unidad" disabled={disponible(item.product.idProducto) <= 0} onClick={() => onCantidad(item.id, item.quantity + 1)}>
                      <Plus />
                    </Button>
                  </div>
                  <span className="text-sm font-semibold tabular-nums">{formatPrice(lineTotal(item))}</span>
                </div>
              </li>
            );
          })}
        </ul>
      )}

      <footer className="space-y-2 border-t border-border px-4 py-3">
        <div className="flex items-baseline justify-between">
          <span className="text-sm font-medium text-muted-foreground">Total</span>
          <span className="text-4xl font-semibold tabular-nums max-xl:text-3xl" aria-live="polite">{formatPrice(total)}</span>
        </div>
        <Button type="button" size="lg" className="h-14 w-full text-lg" disabled={items.length === 0} onClick={onCobrar}>
          Cobrar
          <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
        </Button>
        <Button type="button" variant="ghost" className="w-full text-muted-foreground" disabled={items.length === 0} onClick={onCancelar}>
          <Trash2 />
          Cancelar venta
          <kbd className="ml-1 rounded bg-secondary px-1.5 text-xs">Esc</kbd>
        </Button>
      </footer>
    </aside>
  );
}
