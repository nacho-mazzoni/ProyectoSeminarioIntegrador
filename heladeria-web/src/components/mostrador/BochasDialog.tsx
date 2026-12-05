"use client";

import { useState } from "react";
import { Minus, Plus } from "lucide-react";
import { computeUnitPrice, formatPrice } from "@/lib/cart-utils";
import { maxBochasPermitidas, necesitaElegirBochas } from "@/lib/mostrador-utils";
import type { AdicionalResponse, ProductoResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";

interface BochasDialogProps {
  product: ProductoResponse | null;
  adicionales: AdicionalResponse[];
  /** Units that can still be added (stock minus what is already in the ticket). */
  maxCantidad: number;
  onClose: () => void;
  onConfirm: (product: ProductoResponse, cantidad: number, bochas: number | undefined, adicionales: AdicionalResponse[]) => void;
}

/**
 * Counter choice for a cone or cup: how many scoops (sets the price) and the add-ons.
 * Flavours are NOT asked here: the customer picks them after paying and the cashier registers
 * them later. Enter adds the item, Esc closes.
 */
export function BochasDialog(props: BochasDialogProps) {
  return (
    <Dialog open={!!props.product} onOpenChange={(open) => !open && props.onClose()}>
      {props.product && <BochasDialogBody key={props.product.idProducto} {...props} product={props.product} />}
    </Dialog>
  );
}

function BochasDialogBody({
  product,
  adicionales: todosLosAdicionales,
  maxCantidad,
  onConfirm,
}: BochasDialogProps & { product: ProductoResponse }) {
  const conBochas = necesitaElegirBochas(product);
  const maxBochas = maxBochasPermitidas(product);
  const [bochas, setBochas] = useState(1);
  const [extras, setExtras] = useState<AdicionalResponse[]>([]);
  const [cantidad, setCantidad] = useState(1);

  const adicionales = todosLosAdicionales.filter((a) => a.disponible);
  const valido = cantidad >= 1 && cantidad <= maxCantidad;
  const precioUnitario = computeUnitPrice(product, extras, conBochas ? bochas : undefined);

  const toggleExtra = (adicional: AdicionalResponse) =>
    setExtras((prev) =>
      prev.some((a) => a.idAdicional === adicional.idAdicional)
        ? prev.filter((a) => a.idAdicional !== adicional.idAdicional)
        : [...prev, adicional],
    );

  const confirmar = () => {
    if (valido) onConfirm(product, cantidad, conBochas ? bochas : undefined, extras);
  };

  return (
    <DialogContent
      className="max-h-[90dvh] max-w-lg overflow-y-auto rounded-xl bg-card"
      onKeyDown={(e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          confirmar();
        }
      }}
    >
      <DialogHeader>
        <DialogTitle>{product.nombre}</DialogTitle>
        <DialogDescription>
          Los gustos se cargan después, cuando el cliente los elige.
          {conBochas && product.precioPorBocha
            ? ` Cada bocha extra suma ${formatPrice(product.precioPorBocha)}.`
            : ""}
        </DialogDescription>
      </DialogHeader>

      <div className="space-y-5">
        {conBochas && (
          <div>
            <p className="mb-2 text-sm font-semibold">Bochas</p>
            <div className="flex flex-wrap gap-2" role="group" aria-label="Cantidad de bochas">
              {Array.from({ length: maxBochas }, (_, i) => i + 1).map((n) => (
                <button
                  key={n}
                  type="button"
                  aria-pressed={bochas === n}
                  onClick={() => setBochas(n)}
                  className={cn(
                    "h-14 min-w-14 rounded-lg border px-4 text-lg font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    bochas === n ? "border-primary bg-primary text-primary-foreground" : "border-border bg-background hover:bg-secondary",
                  )}
                >
                  {n}
                </button>
              ))}
            </div>
          </div>
        )}

        {adicionales.length > 0 && (
          <div>
            <p className="mb-2 text-sm font-semibold">Adicionales</p>
            <div className="flex flex-wrap gap-2">
              {adicionales.map((a) => {
                const activo = extras.some((e) => e.idAdicional === a.idAdicional);
                return (
                  <button
                    key={a.idAdicional}
                    type="button"
                    aria-pressed={activo}
                    onClick={() => toggleExtra(a)}
                    className={cn(
                      "rounded-md border px-3 py-1.5 text-sm transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                      activo ? "border-primary bg-secondary font-semibold" : "border-border hover:bg-secondary/60",
                    )}
                  >
                    {a.nombre} +{formatPrice(a.precioExtra)}
                  </button>
                );
              })}
            </div>
          </div>
        )}

        <div className="flex items-center justify-between rounded-lg bg-secondary/40 px-4 py-3">
          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="icon"
              aria-label="Restar unidad"
              disabled={cantidad <= 1}
              onClick={() => setCantidad((c) => Math.max(1, c - 1))}
            >
              <Minus />
            </Button>
            <span className="w-8 text-center text-lg font-semibold tabular-nums" aria-live="polite">{cantidad}</span>
            <Button
              type="button"
              variant="outline"
              size="icon"
              aria-label="Sumar unidad"
              disabled={cantidad >= maxCantidad}
              onClick={() => setCantidad((c) => Math.min(maxCantidad, c + 1))}
            >
              <Plus />
            </Button>
          </div>
          <span className="text-2xl font-semibold tabular-nums">{formatPrice(precioUnitario * cantidad)}</span>
        </div>
      </div>

      <DialogFooter className="gap-2">
        <Button type="button" size="lg" className="w-full sm:w-auto" disabled={!valido} onClick={confirmar}>
          Agregar al ticket
          <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
        </Button>
      </DialogFooter>
    </DialogContent>
  );
}
