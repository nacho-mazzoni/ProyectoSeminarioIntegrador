import Link from "next/link";
import { ArrowUpRight } from "lucide-react";
import type { CategoriaResponse } from "@/lib/types";

export function CategoryCard({ category, index = 0 }: { category: CategoriaResponse; index?: number }) {
  return (
    <Link
      href={`/catalog?categoria=${category.idCategoria}`}
      className="group relative flex min-h-32 flex-col justify-between overflow-hidden rounded-3xl border border-border bg-card p-6 shadow-soft transition-[transform,box-shadow,background-color,color] duration-300 hover:-translate-y-1 hover:bg-primary hover:text-primary-foreground hover:shadow-lift focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
    >
      <span className="font-display text-sm text-muted-foreground transition-colors group-hover:text-primary-foreground/70">
        {String(index + 1).padStart(2, "0")}
      </span>
      <div className="flex items-end justify-between gap-3">
        <h3 className="text-title leading-tight">{category.nombre}</h3>
        <ArrowUpRight className="size-5 shrink-0 -translate-x-1 translate-y-1 opacity-40 transition-all duration-300 group-hover:translate-x-0 group-hover:translate-y-0 group-hover:opacity-100" />
      </div>
    </Link>
  );
}
