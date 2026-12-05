"use client";

import Link from "next/link";
import Image from "next/image";
import { Plus } from "lucide-react";
import { useQueryClient } from "@tanstack/react-query";
import type { ProductoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { getProductImage } from "@/lib/product-images";
import { useCart } from "@/context/cart-context";
import { useAuth } from "@/context/auth-context";
import { Button } from "@/components/ui/button";
import { toast } from "sonner";
import { api } from "@/services/api";
import { cn, isStaff } from "@/lib/utils";

export function ProductCard({ product, priority = false }: { product: ProductoResponse; priority?: boolean }) {
  const { addItem } = useCart();
  const { isAuthenticated, user } = useAuth();
  const sinStock = product.stockEnvases <= 0;
  const qc = useQueryClient();

  // Warm the cache so the detail page opens instantly (same keys as products/[productId]).
  const prefetch = () => {
    qc.prefetchQuery({ queryKey: ["product", String(product.idProducto)], queryFn: () => api.productos.obtener(product.idProducto) });
    qc.prefetchQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar });
    qc.prefetchQuery({ queryKey: ["adicionales"], queryFn: api.adicionales.listar });
  };

  const handleAdd = (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    if (product.categoria.requiereSabores || product.maxSabores > 0 || product.maxBochas) {
      toast.info("Elegí tus sabores en la página del producto");
      return;
    }
    if (sinStock) { toast.error("Este producto no tiene stock disponible"); return; }
    addItem(product, 1, [], []);
    toast.success(`${product.nombre} agregado al carrito`);
  };

  const canAdd = isAuthenticated && !isStaff(user?.rol) && !sinStock;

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
        {sinStock ? (
          <span className="absolute left-3 top-3 rounded-full bg-card px-3 py-1 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
            Agotado
          </span>
        ) : (
          <span className="absolute left-3 top-3 rounded-full bg-pistacho px-3 py-1 text-xs font-semibold uppercase tracking-wider text-chocolate">
            Disponible
          </span>
        )}
      </div>

      <div className="flex flex-1 flex-col gap-2 p-4 sm:gap-2.5 sm:p-6">
        <p className="eyebrow !tracking-[0.16em]">{product.categoria.nombre}</p>
        <h3 className="text-title text-foreground">{product.nombre}</h3>
        {product.maxSabores > 0 && (
          <p className="text-xs text-muted-foreground">
            Hasta {product.maxSabores} sabor{product.maxSabores > 1 ? "es" : ""}
          </p>
        )}

        <div className="mt-auto flex items-center justify-between gap-2 border-t border-border/70 pt-4 sm:pt-5">
          <span className="font-display text-lg font-semibold text-foreground sm:text-[1.375rem]">
            {formatPrice(product.precioBase)}
          </span>
          <Button
            size="icon"
            onClick={handleAdd}
            disabled={!canAdd}
            aria-label={`Agregar ${product.nombre} al carrito`}
            className={cn(
              "size-9 shrink-0 rounded-full transition-transform group-hover:scale-105 sm:size-10",
              !canAdd && "pointer-events-auto opacity-30 grayscale hover:bg-primary",
            )}
          >
            <Plus className="size-5" />
          </Button>
        </div>
      </div>
    </Link>
  );
}
