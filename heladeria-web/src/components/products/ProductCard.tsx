"use client";

import Link from "next/link";
import Image from "next/image";
import { ArrowRight, Plus } from "lucide-react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import type { ProductoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { getProductImage } from "@/lib/product-images";
import { getSaborColor } from "@/lib/sabor-color";
import { textoSabores } from "@/lib/tipos-helado";
import { useCart } from "@/context/cart-context";
import { useAuth } from "@/context/auth-context";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { api } from "@/services/api";
import { cn, isStaff } from "@/lib/utils";

const MAX_COLORES = 6;

export function ProductCard({ product, priority = false }: { product: ProductoResponse; priority?: boolean }) {
  const { addItem } = useCart();
  const { isAuthenticated, user } = useAuth();
  const sinStock = product.stockEnvases <= 0;
  const qc = useQueryClient();
  const { data: todosLosSabores = [] } = useQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar });
  // Same rule as the product page: without its own list, a product takes every flavor.
  const sabores = (product.sabores?.length ? product.sabores : todosLosSabores)
    .filter((s) => s.disponible)
    .sort((a, b) => a.nombre.localeCompare(b.nombre, "es"));

  // Warm the cache so the detail page opens instantly (same keys as products/[productId]).
  const prefetch = () => {
    qc.prefetchQuery({ queryKey: ["product", String(product.idProducto)], queryFn: () => api.productos.obtener(product.idProducto) });
    qc.prefetchQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar });
    qc.prefetchQuery({ queryKey: ["adicionales"], queryFn: api.adicionales.listar });
  };

  const handleAdd = (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    addItem(product, 1, [], []);
    toast.success(`${product.nombre} agregado al carrito`);
  };

  // With flavors to choose (or no session) the card only leads to the product page.
  const eligeSabores = product.categoria.requiereSabores || product.maxSabores > 0 || !!product.maxBochas;
  const canAdd = isAuthenticated && !isStaff(user?.rol) && !sinStock && !eligeSabores;

  return (
    <Link
      href={`/products/${product.idProducto}`}
      onPointerEnter={prefetch}
      onFocus={prefetch}
      className="group flex flex-col overflow-hidden rounded-[1.75rem] border border-border bg-card shadow-soft transition-[transform,box-shadow,border-color] duration-300 hover:-translate-y-1 hover:border-primary/40 hover:shadow-lift focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
    >
      <div className="relative aspect-[3/2] overflow-hidden bg-secondary/60">
        <Image
          src={getProductImage(product.nombre)}
          alt={product.nombre}
          width={800}
          height={600}
          sizes="(min-width: 1280px) 22vw, (min-width: 1024px) 30vw, 46vw"
          priority={priority}
          className={cn(
            "size-full object-cover transition-transform duration-[900ms] ease-out group-hover:scale-110",
            sinStock && "opacity-60 grayscale",
          )}
        />
        {sinStock && (
          <span className="absolute left-3 top-3 rounded-full bg-card px-3 py-1 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
            Agotado
          </span>
        )}
      </div>

      <div className="flex flex-1 flex-col gap-2 p-4 sm:gap-2.5 sm:p-6">
        <h3 className="text-title text-foreground">{product.nombre}</h3>
        {product.maxSabores > 0 && (
          <div className="flex flex-wrap items-center justify-between gap-x-3 gap-y-2">
            <p className="text-sm text-muted-foreground">{textoSabores(product.maxSabores)}</p>
            {sabores.length > 0 && (
              <div className="flex items-center pr-1" title={sabores.map((s) => s.nombre).join(", ")}>
                <span className="sr-only">Para elegir: {sabores.map((s) => s.nombre).join(", ")}</span>
                {sabores.slice(0, MAX_COLORES).map((s) => (
                  <span
                    key={s.idSabor}
                    aria-hidden="true"
                    style={{ backgroundColor: getSaborColor(s.nombre).fondo }}
                    className="-mr-1 size-4 rounded-full border border-chocolate/40"
                  />
                ))}
                {sabores.length > MAX_COLORES && (
                  <span aria-hidden="true" className="pl-2 text-xs text-muted-foreground">+{sabores.length - MAX_COLORES}</span>
                )}
              </div>
            )}
          </div>
        )}

        <div className="mt-auto flex items-center justify-between gap-2 border-t border-border/70 pt-4 sm:pt-5">
          <span className="font-display text-lg font-semibold text-foreground sm:text-[1.375rem]">
            {formatPrice(product.precioBase)}
          </span>
          {canAdd ? (
            <Button
              size="icon"
              onClick={handleAdd}
              aria-label={`Agregar ${product.nombre} al carrito`}
              className="size-9 shrink-0 rounded-full sm:size-10"
            >
              <Plus className="size-5" />
            </Button>
          ) : (
            <ArrowRight aria-hidden="true" className="size-5 shrink-0 transition-transform group-hover:translate-x-1" />
          )}
        </div>
      </div>
    </Link>
  );
}
