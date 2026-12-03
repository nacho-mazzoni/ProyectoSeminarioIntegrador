"use client";

import { useState } from "react";
import { Check, Minus, Plus } from "lucide-react";
import { computeUnitPrice, formatPrice } from "@/lib/cart-utils";
import { maxSaboresPermitidos, saboresDelProducto } from "@/lib/mostrador-utils";
import type { AdicionalResponse, ProductoResponse, SaborResponse } from "@/lib/types";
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

interface SaboresDialogProps {
  product: ProductoResponse | null;
  sabores: SaborResponse[];
  adicionales: AdicionalResponse[];
  /** Units that can still be added (stock minus what is already in the ticket). */
  maxCantidad: number;
  onClose: () => void;
  onConfirm: (product: ProductoResponse, cantidad: number, sabores: SaborResponse[], adicionales: AdicionalResponse[]) => void;
}

/**
 * Flavour picker. Enforces the lower of "max sabores" and "max bochas" (the same limits
 * the API validates). Enter adds the item, Esc closes.
 */
export function SaboresDialog(props: SaboresDialogProps) {
  return (
    <Dialog open={!!props.product} onOpenChange={(open) => !open && props.onClose()}>
      {/* key: fresh selection state for every product */}
      {props.product && <SaboresDialogBody key={props.product.idProducto} {...props} product={props.product} />}
    </Dialog>
  );
}

function SaboresDialogBody({
  product,
  sabores: todosLosSabores,
  adicionales: todosLosAdicionales,
  maxCantidad,
  onConfirm,
}: SaboresDialogProps & { product: ProductoResponse }) {
  const [elegidos, setElegidos] = useState<SaborResponse[]>([]);
  const [extras, setExtras] = useState<AdicionalResponse[]>([]);
  const [cantidad, setCantidad] = useState(1);

  const max = maxSaboresPermitidos(product);
  const opciones = saboresDelProducto(product, todosLosSabores);
  const adicionales = todosLosAdicionales.filter((a) => a.disponible);
  const completo = elegidos.length >= max;
  const valido = elegidos.length > 0 && elegidos.length <= max && cantidad >= 1 && cantidad <= maxCantidad;
  const precioUnitario = computeUnitPrice(product, extras, elegidos.length);

  const toggleSabor = (sabor: SaborResponse) => {
    setElegidos((prev) => {
      if (prev.some((s) => s.idSabor === sabor.idSabor)) return prev.filter((s) => s.idSabor !== sabor.idSabor);
      if (prev.length >= max) return prev;
      return [...prev, sabor];
    });
  };

  const toggleExtra = (adicional: AdicionalResponse) =>
    setExtras((prev) =>
      prev.some((a) => a.idAdicional === adicional.idAdicional)
        ? prev.filter((a) => a.idAdicional !== adicional.idAdicional)
        : [...prev, adicional],
    );

  const confirmar = () => {
    if (valido) onConfirm(product, cantidad, elegidos, extras);
  };

  return (
    <DialogContent
      className="max-h-[90dvh] max-w-2xl overflow-y-auto rounded-3xl bg-card"
      onKeyDown={(e) => {
        if (e.key === "Enter") {
          e.preventDefault();
          confirmar();
        }
      }}
    >
      <DialogHeader>
        <DialogTitle className="font-display text-2xl">{product.nombre}</DialogTitle>
        <DialogDescription>
          Elegí hasta {max} {max === 1 ? "sabor" : "sabores"}
          {product.maxBochas != null && product.precioPorBocha
            ? ` · cada bocha extra suma ${formatPrice(product.precioPorBocha)}`
            : ""}
          .
        </DialogDescription>
      </DialogHeader>

      <div className="space-y-5">
        <div>
          <div className="mb-2 flex items-center justify-between text-sm">
            <span className="font-semibold">Sabores</span>
            <span className={cn("font-medium", completo ? "text-primary" : "text-muted-foreground")}>
              {elegidos.length} / {max}
            </span>
          </div>
          {opciones.length === 0 ? (
            <p className="rounded-xl bg-secondary/50 p-4 text-sm text-muted-foreground">
              No hay sabores disponibles para este producto.
            </p>
          ) : (
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
              {opciones.map((s) => {
                const seleccionado = elegidos.some((e) => e.idSabor === s.idSabor);
                const sinStock = s.stockGramos <= 0 || !s.disponible;
                const bloqueado = sinStock || (!seleccionado && completo);
                return (
                  <button
                    key={s.idSabor}
                    type="button"
                    disabled={bloqueado}
                    aria-pressed={seleccionado}
                    onClick={() => toggleSabor(s)}
                    className={cn(
                      "flex min-h-14 items-center justify-between gap-2 rounded-xl border px-3 py-2 text-left text-sm font-medium transition-colors",
                      "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                      seleccionado
                        ? "border-primary bg-primary text-primary-foreground"
                        : "border-border bg-background hover:bg-secondary",
                      "disabled:cursor-not-allowed disabled:opacity-50",
                    )}
                  >
                    <span>
                      {s.nombre}
                      {sinStock && <span className="block text-xs font-normal">Sin stock</span>}
                    </span>
                    {seleccionado && <Check className="size-4 shrink-0" aria-hidden="true" />}
                  </button>
                );
              })}
            </div>
          )}
        </div>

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
                      "rounded-full border px-3 py-1.5 text-sm transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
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

        <div className="flex items-center justify-between rounded-2xl bg-secondary/40 px-4 py-3">
          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="icon"
              className="rounded-full"
              aria-label="Restar unidad"
              disabled={cantidad <= 1}
              onClick={() => setCantidad((c) => Math.max(1, c - 1))}
            >
              <Minus />
            </Button>
            <span className="w-8 text-center text-lg font-semibold" aria-live="polite">{cantidad}</span>
            <Button
              type="button"
              variant="outline"
              size="icon"
              className="rounded-full"
              aria-label="Sumar unidad"
              disabled={cantidad >= maxCantidad}
              onClick={() => setCantidad((c) => Math.min(maxCantidad, c + 1))}
            >
              <Plus />
            </Button>
          </div>
          <span className="font-display text-2xl font-semibold">{formatPrice(precioUnitario * cantidad)}</span>
        </div>
      </div>

      <DialogFooter className="gap-2">
        <Button type="button" size="lg" className="w-full rounded-full sm:w-auto" disabled={!valido} onClick={confirmar}>
          Agregar al ticket
          <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
        </Button>
      </DialogFooter>
    </DialogContent>
  );
}
