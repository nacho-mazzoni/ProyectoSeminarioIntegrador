"use client";

import { formatPrice, type AdicionalElegido } from "@/lib/cart-utils";
import type { AdicionalResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { QuantitySelector } from "@/components/shared/QuantitySelector";

interface AdicionalesSelectorProps {
  adicionales: AdicionalResponse[];
  elegidos: AdicionalElegido[];
  onChange: (elegidos: AdicionalElegido[]) => void;
}

/** How many of each add-on. The amount is the total, whatever the quantity of the product is. */
export function AdicionalesSelector({ adicionales, elegidos, onChange }: AdicionalesSelectorProps) {
  const cambiar = (adicional: AdicionalResponse, cantidad: number) => {
    const resto = elegidos.filter((e) => e.adicional.idAdicional !== adicional.idAdicional);
    onChange(cantidad > 0 ? [...resto, { adicional, cantidad }] : resto);
  };

  return (
    <ul className="grid gap-2 sm:grid-cols-2">
      {adicionales.map((a) => {
        const cantidad = elegidos.find((e) => e.adicional.idAdicional === a.idAdicional)?.cantidad ?? 0;
        return (
          <li
            key={a.idAdicional}
            className={cn(
              "flex items-center justify-between gap-2 rounded-2xl border py-2 pl-4 pr-2 text-sm transition-colors",
              cantidad > 0 ? "border-primary bg-secondary" : "border-border bg-card",
            )}
          >
            <span className="min-w-0">
              <span className="block break-words font-medium">{a.nombre}</span>
              <span className="text-xs text-muted-foreground">{formatPrice(a.precioExtra)} c/u</span>
            </span>
            <QuantitySelector size="sm" min={0} value={cantidad} label={`Cantidad de ${a.nombre}`} onChange={(n) => cambiar(a, n)} />
          </li>
        );
      })}
    </ul>
  );
}
