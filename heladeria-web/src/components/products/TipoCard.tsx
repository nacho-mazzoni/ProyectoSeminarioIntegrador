import Image from "next/image";
import Link from "next/link";
import { formatPrice } from "@/lib/cart-utils";
import type { TipoConProductos } from "@/lib/tipos-helado";

export function TipoCard({ tipo }: { tipo: TipoConProductos }) {
  return (
    <Link
      href={`/catalog?tipo=${tipo.id}`}
      className="group block rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
    >
      <div className="relative h-36 overflow-hidden rounded-lg bg-secondary sm:h-64">
        <Image
          src={tipo.imagen}
          alt=""
          fill
          sizes="(min-width: 1024px) 25vw, 50vw"
          className="object-cover transition-transform duration-500 group-hover:scale-105"
        />
      </div>
      <h4 className="text-title pt-3 decoration-caramelo decoration-2 underline-offset-4 group-hover:underline">{tipo.nombre}</h4>
      <p className="text-sm text-muted-foreground">desde {formatPrice(Math.min(...tipo.productos.map((p) => p.precioBase)))}</p>
    </Link>
  );
}
