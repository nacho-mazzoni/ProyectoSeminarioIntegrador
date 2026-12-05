import Link from "next/link";
import Image from "next/image";
import { ArrowRight, Leaf, Snowflake, Truck } from "lucide-react";
import { Button } from "@/components/ui/button";
import { PageContainer } from "@/components/shared/PageContainer";

export function Hero() {
  return (
    <section className="relative overflow-hidden">
      {/* Soft sand halo behind the photo */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute -right-40 top-0 size-[44rem] rounded-full bg-secondary/50 blur-3xl"
      />

      <PageContainer className="relative grid items-center gap-12 py-12 md:grid-cols-[1.05fr_0.95fr] md:py-24">
        <div className="max-w-xl space-y-7">
          <p className="eyebrow eyebrow-rule animate-fade-up">Heladería artesanal</p>
          <h1
            className="text-display animate-fade-up stagger text-foreground"
            style={{ "--delay": "80ms" } as React.CSSProperties}
          >
            Helado de verdad, hecho cada día.
          </h1>
          <p
            className="animate-fade-up stagger max-w-md text-lg leading-relaxed text-muted-foreground"
            style={{ "--delay": "160ms" } as React.CSSProperties}
          >
            Ingredientes naturales y pequeños lotes. Elegí tus sabores favoritos y recibilos en
            casa o retiralos en el local.
          </p>
          <div
            className="animate-fade-up stagger flex flex-col gap-3 sm:flex-row"
            style={{ "--delay": "240ms" } as React.CSSProperties}
          >
            <Button asChild size="lg" className="h-12 rounded-full px-8 text-base">
              <Link href="/catalog">
                Pedir ahora
                <ArrowRight className="size-4" />
              </Link>
            </Button>
            <Button asChild size="lg" variant="outline" className="h-12 rounded-full px-8 text-base">
              <Link href="/catalog">Ver el menú</Link>
            </Button>
          </div>
          <ul
            className="animate-fade-up stagger flex flex-wrap gap-x-7 gap-y-2 pt-2 text-sm text-muted-foreground"
            style={{ "--delay": "320ms" } as React.CSSProperties}
          >
            <li className="inline-flex items-center gap-2">
              <Truck className="size-4 text-primary" /> Envío a domicilio
            </li>
            <li className="inline-flex items-center gap-2">
              <Leaf className="size-4 text-primary" /> Ingredientes naturales
            </li>
            <li className="inline-flex items-center gap-2">
              <Snowflake className="size-4 text-primary" /> Elaboración diaria
            </li>
          </ul>
        </div>

        <div className="animate-fade-up stagger relative" style={{ "--delay": "120ms" } as React.CSSProperties}>
          <div className="absolute -bottom-4 -left-4 size-full rounded-4xl border border-border" aria-hidden="true" />
          <div className="relative overflow-hidden rounded-4xl border border-border shadow-lift">
            <Image
              src="/assets/hero.webp"
              alt="Helados artesanales de Rumba Habana"
              width={1600}
              height={1200}
              priority
              sizes="(min-width: 768px) 45vw, 100vw"
              className="aspect-[4/5] w-full object-cover md:aspect-[4/5]"
            />
          </div>
        </div>
      </PageContainer>
    </section>
  );
}
