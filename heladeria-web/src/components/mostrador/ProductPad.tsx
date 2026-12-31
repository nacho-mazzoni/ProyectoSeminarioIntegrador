"use client";

import { IceCreamCone, Plus, SlidersHorizontal } from "lucide-react";
import { admiteAdicionales, AVISO_ADICIONALES, formatPrice } from "@/lib/cart-utils";
import { maxBochasPermitidas, necesitaElegirBochas, type GrupoCategoria } from "@/lib/mostrador-utils";
import type { AdicionalResponse, ProductoResponse } from "@/lib/types";
import { cn } from "@/lib/utils";

interface ProductPadProps {
  grupos: GrupoCategoria[];
  /** Units of each product already in the ticket, to disable products without stock left. */
  enTicket: (idProducto: number) => number;
  /** Adds the product in one tap (bochas only for cones and cups). */
  onAgregar: (product: ProductoResponse, bochas?: number) => void;
  /** Opens the full configuration (add-ons, quantity). */
  onConfigurar?: (product: ProductoResponse) => void;
  /** Add-ons, one tap each. Off until the ticket has a product that takes them. */
  adicionales: AdicionalResponse[];
  adicionalesActivos: boolean;
  onAgregarAdicional: (adicional: AdicionalResponse) => void;
  /** Show the title of every category (the "all" tab). */
  conTitulos: boolean;
}

/**
 * Product tiles for the register. One tap adds the product; cones and cups carry quick scoop buttons
 * (1 · 2 · 3) so the cashier never opens a dialog for the usual sale. Flavours are loaded after the sale.
 */
export function ProductPad({ grupos, enTicket, onAgregar, onConfigurar, adicionales, adicionalesActivos, onAgregarAdicional, conTitulos }: ProductPadProps) {
  return (
    <div className="space-y-5">
      {grupos.map((g) => (
        <section key={g.categoria.idCategoria} aria-labelledby={`titulo-categoria-${g.categoria.idCategoria}`}>
          {conTitulos && (
            <h2 id={`titulo-categoria-${g.categoria.idCategoria}`} className="mb-2 text-sm font-semibold uppercase tracking-wide text-muted-foreground">
              {g.categoria.nombre}
            </h2>
          )}
          <div className="grid grid-cols-[repeat(auto-fill,minmax(10rem,1fr))] gap-2">
            {g.productos.map((p) => {
              const restante = p.stockEnvases - enTicket(p.idProducto);
              const agotado = restante <= 0;
              const conBochas = necesitaElegirBochas(p);
              const max = maxBochasPermitidas(p);
              return (
                <div
                  key={p.idProducto}
                  className={cn(
                    "flex min-w-0 flex-col overflow-hidden rounded-lg border border-border bg-card transition-colors",
                    agotado ? "opacity-50" : "hover:border-primary",
                  )}
                >
                  <button
                    type="button"
                    disabled={agotado}
                    onClick={() => onAgregar(p, conBochas ? 1 : undefined)}
                    aria-label={`Agregar ${p.nombre}`}
                    className="flex min-h-20 flex-1 flex-col justify-between gap-2 p-3 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring disabled:cursor-not-allowed"
                  >
                    <span className="text-sm font-semibold leading-snug">{p.nombre}</span>
                    <span className="flex flex-col gap-0.5">
                      <span className="text-xl font-semibold tabular-nums text-primary">{formatPrice(p.precioBase)}</span>
                      <span className={cn("text-xs tabular-nums", restante <= 3 ? "font-semibold text-destructive" : "text-muted-foreground")}>
                        {agotado ? "Sin stock" : `Stock ${restante}`}
                      </span>
                    </span>
                  </button>

                  {conBochas && (
                    <div className="flex items-center gap-1 border-t border-border bg-secondary/40 p-1.5" role="group" aria-label={`Bochas de ${p.nombre}`}>
                      <IceCreamCone className="ml-1 size-3.5 shrink-0 text-muted-foreground max-sm:hidden" aria-hidden="true" />
                      {Array.from({ length: max }, (_, i) => i + 1).map((n) => (
                        <button
                          key={n}
                          type="button"
                          disabled={agotado}
                          onClick={() => onAgregar(p, n)}
                          aria-label={`${n} ${n === 1 ? "bocha" : "bochas"}`}
                          className="h-8 min-w-8 flex-1 pointer-coarse:h-11 rounded-md border border-border bg-card text-sm font-semibold transition-colors hover:border-primary hover:bg-primary hover:text-primary-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed"
                        >
                          {n}
                        </button>
                      ))}
                      {onConfigurar && (
                        <button
                          type="button"
                          disabled={agotado}
                          onClick={() => onConfigurar(p)}
                          aria-label={`Extras y cantidad de ${p.nombre}`}
                          title="Extras y cantidad"
                          className="grid size-8 shrink-0 pointer-coarse:h-11 sm:pointer-coarse:w-11 place-items-center rounded-md text-muted-foreground hover:bg-card hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                        >
                          <SlidersHorizontal className="size-4" />
                        </button>
                      )}
                    </div>
                  )}
                  {!conBochas && onConfigurar && !agotado && (
                    <button
                      type="button"
                      onClick={() => onConfigurar(p)}
                      aria-label={`${admiteAdicionales(p) ? "Extras y cantidad" : "Cantidad"} de ${p.nombre}`}
                      title={admiteAdicionales(p) ? "Extras y cantidad" : "Cantidad"}
                      className="flex items-center justify-center gap-1 border-t border-border bg-secondary/40 py-1.5 pointer-coarse:min-h-11 text-xs font-medium text-muted-foreground hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring"
                    >
                      <Plus className="size-3.5" />
                      {admiteAdicionales(p) ? "Extras y cantidad" : "Cantidad"}
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </section>
      ))}
      {adicionales.length > 0 && (
        <section aria-labelledby="titulo-adicionales">
          <h2 id="titulo-adicionales" className="mb-2 text-sm font-semibold uppercase tracking-wide text-muted-foreground">Adicionales</h2>
          {!adicionalesActivos && <p className="mb-2 text-xs text-muted-foreground">{AVISO_ADICIONALES}.</p>}
          <div className="grid grid-cols-[repeat(auto-fill,minmax(10rem,1fr))] gap-2">
            {adicionales.map((a) => (
              <button
                key={a.idAdicional}
                type="button"
                disabled={!adicionalesActivos}
                onClick={() => onAgregarAdicional(a)}
                aria-label={`Agregar ${a.nombre}`}
                className="flex min-h-16 min-w-0 flex-col justify-between gap-1 rounded-lg border border-border bg-card p-3 text-left transition-colors enabled:hover:border-primary disabled:cursor-not-allowed disabled:opacity-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                <span className="text-sm font-semibold leading-snug">{a.nombre}</span>
                <span className="text-base font-semibold tabular-nums text-primary">{formatPrice(a.precioExtra)}</span>
              </button>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
