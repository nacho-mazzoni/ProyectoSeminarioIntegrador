import Link from "next/link";
import { PageContainer } from "@/components/shared/PageContainer";
import { Button } from "@/components/ui/button";
import { formatPrice } from "@/lib/cart-utils";
import { textoSabores } from "@/lib/tipos-helado";
import type { ProductoResponse } from "@/lib/types";

const MAX_PRODUCTOS = 10;

/** Price board: real products and prices, each row opens its product. */
export function Pizarra({ products }: { products: ProductoResponse[] }) {
  if (products.length === 0) return null;

  return (
    <section aria-labelledby="pizarra-titulo" className="section bg-primary text-primary-foreground">
      <PageContainer className="grid gap-10 lg:grid-cols-[1fr_2fr] lg:gap-16">
        <div className="space-y-5">
          <h2 id="pizarra-titulo" className="text-headline">La pizarra</h2>
          <p className="max-w-sm text-primary-foreground/80">
            Retirás en el local o te lo llevamos. El costo de envío lo ves antes de confirmar.
          </p>
          <Button asChild size="lg" variant="secondary" className="h-12 rounded-full px-8 text-base">
            <Link href="/catalog">Hacer un pedido</Link>
          </Button>
        </div>

        <ul className="grid content-start gap-x-12 md:grid-cols-2">
          {products.slice(0, MAX_PRODUCTOS).map((p) => (
            <li key={p.idProducto} className="border-b border-primary-foreground/20">
              <Link
                href={`/products/${p.idProducto}`}
                className="group flex items-baseline justify-between gap-4 py-4 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground"
              >
                <span>
                  <span className="text-title block decoration-caramelo decoration-2 underline-offset-4 group-hover:underline">{p.nombre}</span>
                  {p.maxSabores > 0 && (
                    <span className="text-sm text-primary-foreground/70">
                      {textoSabores(p.maxSabores)}
                    </span>
                  )}
                </span>
                <span className="shrink-0 text-lg font-medium tabular-nums">{formatPrice(p.precioBase)}</span>
              </Link>
            </li>
          ))}
        </ul>
      </PageContainer>
    </section>
  );
}
