"use client";

import Image from "next/image";
import { Sparkles, X } from "lucide-react";
import type { CartItem } from "@/lib/types";
import { formatPrice, lineTotal, maximoLinea, nombreLinea } from "@/lib/cart-utils";
import { getProductImage } from "@/lib/product-images";
import { cn } from "@/lib/utils";
import { useCart } from "@/context/cart-context";
import { QuantitySelector } from "@/components/shared/QuantitySelector";

export function CartItemRow({ item, compact = false }: { item: CartItem; compact?: boolean }) {
  const { updateQuantity, removeItem } = useCart();
  const nombre = nombreLinea(item);
  const meta = item.product ? item.sabores.map((s) => s.nombre).join(", ") : `Adicional · ${formatPrice(item.unitPrice)} c/u`;

  return (
    <div className="flex gap-4">
      {item.product ? (
        <Image
          src={getProductImage(nombre)}
          alt={nombre}
          width={800}
          height={800}
          className={compact ? "size-16 rounded-xl object-cover" : "size-20 rounded-2xl object-cover sm:size-24"}
        />
      ) : (
        <span className={cn("grid shrink-0 place-items-center bg-secondary", compact ? "size-16 rounded-xl" : "size-20 rounded-2xl sm:size-24")}>
          <Sparkles className="size-6 text-muted-foreground" aria-hidden="true" />
        </span>
      )}
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex items-start justify-between gap-2">
          <h3 className="truncate font-semibold text-foreground">{nombre}</h3>
          <button
            type="button"
            onClick={() => removeItem(item.id)}
            aria-label={`Eliminar ${nombre}`}
            className="-mr-2 -mt-1 grid size-7 shrink-0 pointer-coarse:size-10 place-items-center rounded-full text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <X className="size-4" />
          </button>
        </div>
        {meta && <p className="truncate text-xs text-muted-foreground">{meta}</p>}
        <div className="mt-auto flex flex-wrap items-center justify-between gap-x-3 gap-y-1 pt-2">
          <QuantitySelector
            size="sm"
            value={item.quantity}
            max={maximoLinea(item)}
            label={`Cantidad de ${nombre}`}
            onChange={(q) => updateQuantity(item.id, q)}
          />
          <span className="font-semibold text-foreground">{formatPrice(lineTotal(item))}</span>
        </div>
      </div>
    </div>
  );
}
