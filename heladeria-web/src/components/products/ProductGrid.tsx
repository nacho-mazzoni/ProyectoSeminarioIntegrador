import type { ProductoResponse } from "@/lib/types";
import { ProductCard } from "./ProductCard";
import { ProductCardSkeleton } from "./ProductCardSkeleton";

interface ProductGridProps {
  products: ProductoResponse[];
  loading?: boolean;
  skeletonCount?: number;
  /** First N cards load their photo eagerly (above the fold). */
  priorityCount?: number;
}

export function ProductGrid({ products, loading, skeletonCount = 8, priorityCount = 0 }: ProductGridProps) {
  if (loading) {
    return (
      <div className="grid grid-cols-2 gap-4 sm:gap-6 lg:grid-cols-3 xl:grid-cols-4">
        {Array.from({ length: skeletonCount }).map((_, i) => (
          <ProductCardSkeleton key={i} />
        ))}
      </div>
    );
  }

  return (
    <div className="grid grid-cols-2 gap-4 sm:gap-6 lg:grid-cols-3 xl:grid-cols-4">
      {products.map((product, i) => (
        <ProductCard key={product.idProducto} product={product} priority={i < priorityCount} />
      ))}
    </div>
  );
}
