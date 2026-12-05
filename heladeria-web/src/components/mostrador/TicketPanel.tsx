"use client";

import { Minus, Plus, ReceiptText, Trash2, X } from "lucide-react";
import { formatPrice, lineTotal } from "@/lib/cart-utils";
import type { CartItem } from "@/lib/types";
import { Button } from "@/components/ui/button";
import { ScrollArea } from "@/components/ui/scroll-area";

interface TicketPanelProps {
  items: CartItem[];
  total: number;
  /** Units that can still be added for a product (stock minus ticket). */
  disponible: (idProducto: number) => number;
  onCantidad: (id: string, cantidad: number) => void;
  onQuitar: (id: string) => void;
  onCancelar: () => void;
  onCobrar: () => void;
}

/** Current sale: lines, total and the charge/cancel actions (Enter / Esc). */
export function TicketPanel({ items, total, disponible, onCantidad, onQuitar, onCancelar, onCobrar }: TicketPanelProps) {
  const unidades = items.reduce((sum, i) => sum + i.quantity, 0);

  return (
    <aside
      aria-label="Ticket de la venta"
      className="flex h-full min-h-[28rem] flex-col rounded-3xl border border-border bg-card shadow-card"
    >
      <header className="flex items-center justify-between border-b border-border px-5 py-4">
        <div className="flex items-center gap-2">
          <ReceiptText className="size-5 text-primary" aria-hidden="true" />
          <h2 className="font-display text-lg font-semibold">Ticket</h2>
        </div>
        <span className="text-sm text-muted-foreground">
          {unidades} {unidades === 1 ? "unidad" : "unidades"}
        </span>
      </header>

      {items.length === 0 ? (
        <div className="flex flex-1 flex-col items-center justify-center gap-2 px-6 text-center text-sm text-muted-foreground">
          <ReceiptText className="size-10 opacity-40" aria-hidden="true" />
          <p>Tocá un producto para empezar la venta.</p>
        </div>
      ) : (
        <ScrollArea className="flex-1">
          <ul className="divide-y divide-border px-5">
            {items.map((item) => (
              <li key={item.id} className="py-3">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <p className="font-semibold leading-snug">{item.product.nombre}</p>
                    {item.sabores.length > 0 && (
                      <p className="text-xs text-muted-foreground">{item.sabores.map((s) => s.nombre).join(", ")}</p>
                    )}
                    {item.adicionales.length > 0 && (
                      <p className="text-xs text-muted-foreground">+ {item.adicionales.map((a) => a.nombre).join(", ")}</p>
                    )}
                  </div>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="size-7 shrink-0 rounded-full text-muted-foreground"
                    aria-label={`Quitar ${item.product.nombre}`}
                    onClick={() => onQuitar(item.id)}
                  >
                    <X />
                  </Button>
                </div>
                <div className="mt-2 flex items-center justify-between">
                  <div className="flex items-center gap-1">
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      className="size-8 rounded-full"
                      aria-label="Restar unidad"
                      onClick={() => onCantidad(item.id, item.quantity - 1)}
                    >
                      <Minus />
                    </Button>
                    <span className="w-8 text-center font-semibold">{item.quantity}</span>
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      className="size-8 rounded-full"
                      aria-label="Sumar unidad"
                      disabled={disponible(item.product.idProducto) <= 0}
                      onClick={() => onCantidad(item.id, item.quantity + 1)}
                    >
                      <Plus />
                    </Button>
                    <span className="ml-2 text-xs text-muted-foreground">× {formatPrice(item.unitPrice)}</span>
                  </div>
                  <span className="font-semibold">{formatPrice(lineTotal(item))}</span>
                </div>
              </li>
            ))}
          </ul>
        </ScrollArea>
      )}

      <footer className="space-y-3 border-t border-border px-5 py-4">
        <div className="flex items-baseline justify-between">
          <span className="text-sm font-medium text-muted-foreground">Total</span>
          <span className="font-display text-3xl font-semibold" aria-live="polite">{formatPrice(total)}</span>
        </div>
        <Button
          type="button"
          size="lg"
          className="h-14 w-full rounded-full text-base"
          disabled={items.length === 0}
          onClick={onCobrar}
        >
          Cobrar
          <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
        </Button>
        <Button
          type="button"
          variant="ghost"
          className="w-full rounded-full text-muted-foreground"
          disabled={items.length === 0}
          onClick={onCancelar}
        >
          <Trash2 />
          Cancelar venta
          <kbd className="ml-1 rounded bg-secondary px-1.5 text-xs">Esc</kbd>
        </Button>
      </footer>
    </aside>
  );
}
