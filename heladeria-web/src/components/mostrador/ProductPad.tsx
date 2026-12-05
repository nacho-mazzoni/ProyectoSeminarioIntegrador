"use client";

import { IceCreamCone } from "lucide-react";
import { formatPrice } from "@/lib/cart-utils";
import { maxSaboresPermitidos, necesitaElegirSabores, type GrupoCategoria } from "@/lib/mostrador-utils";
import type { ProductoResponse } from "@/lib/types";
import { cn } from "@/lib/utils";

interface ProductPadProps {
  grupos: GrupoCategoria[];
  /** Units of each product already in the ticket, to disable products without stock left. */
  enTicket: (idProducto: number) => number;
  onSelect: (product: ProductoResponse) => void;
}

/** Big touch-friendly buttons, one section per category. */
export function ProductPad({ grupos, enTicket, onSelect }: ProductPadProps) {
  return (
    <div className="space-y-6">
      {grupos.length > 1 && (
        <nav aria-label="Categorías" className="flex flex-wrap gap-2">
          {grupos.map((g) => (
            <a
              key={g.categoria.idCategoria}
              href={`#categoria-${g.categoria.idCategoria}`}
              className="rounded-full border border-border bg-card px-4 py-1.5 text-sm font-medium text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground"
            >
              {g.categoria.nombre}
            </a>
          ))}
        </nav>
      )}

      {grupos.map((g) => (
        <section
          key={g.categoria.idCategoria}
          id={`categoria-${g.categoria.idCategoria}`}
          aria-labelledby={`titulo-categoria-${g.categoria.idCategoria}`}
          className="scroll-mt-4"
        >
          <h2
            id={`titulo-categoria-${g.categoria.idCategoria}`}
            className="mb-3 font-display text-lg font-semibold"
          >
            {g.categoria.nombre}
          </h2>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-4">
            {g.productos.map((p) => {
              const restante = p.stockEnvases - enTicket(p.idProducto);
              const agotado = restante <= 0;
              const conSabores = necesitaElegirSabores(p);
              const max = maxSaboresPermitidos(p);
              return (
                <button
                  key={p.idProducto}
                  type="button"
                  disabled={agotado}
                  onClick={() => onSelect(p)}
                  className={cn(
                    "group flex min-h-28 min-w-0 flex-col justify-between rounded-2xl border border-border bg-card p-4 text-left shadow-soft transition-all",
                    "hover:-translate-y-0.5 hover:border-primary hover:shadow-card focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring",
                    "disabled:cursor-not-allowed disabled:opacity-50 disabled:hover:translate-y-0 disabled:hover:border-border",
                  )}
                >
                  <span className="text-base font-semibold leading-snug text-foreground">{p.nombre}</span>
                  <span className="mt-3 flex flex-wrap items-end justify-between gap-x-2 gap-y-1">
                    <span className="font-display text-lg font-semibold text-primary sm:text-xl">{formatPrice(p.precioBase)}</span>
                    {conSabores && (
                      <span className="flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full bg-secondary px-2 py-0.5 text-xs font-medium text-secondary-foreground">
                        <IceCreamCone className="size-3" aria-hidden="true" />
                        hasta {max}
                      </span>
                    )}
                  </span>
                  <span className={cn("mt-1 text-xs", restante <= 3 ? "font-semibold text-destructive" : "text-muted-foreground")}>
                    {agotado ? "Sin stock" : `Stock: ${restante}`}
                  </span>
                </button>
              );
            })}
          </div>
        </section>
      ))}
    </div>
  );
}
