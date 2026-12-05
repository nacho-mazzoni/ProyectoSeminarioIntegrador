import Link from "next/link";
import Image from "next/image";
import { ArrowRight, Leaf, Snowflake, Truck } from "lucide-react";
import { Button } from "@/components/ui/button";
import { PageContainer } from "@/components/shared/PageContainer";
import { Rumbin } from "@/components/brand/Rumbin";

/** Home hero (manual de marca): promesa con la palabra clave en Yellowtail, Rumbín de cuerpo entero y el CTA principal. */
export function Hero() {
  return (
    <section className="relative overflow-hidden">
      <PageContainer className="relative grid items-center gap-10 py-12 md:grid-cols-[1.05fr_0.95fr] md:py-20">
        <div className="max-w-xl space-y-7">
          <p className="eyebrow eyebrow-rule animate-fade-up">Heladería artesanal</p>
          <h1
            className="text-display animate-fade-up stagger text-foreground"
            style={{ "--delay": "80ms" } as React.CSSProperties}
          >
            El helado más rico, con{" "}
            <span className="font-script whitespace-nowrap text-[1.12em] font-normal text-foreground underline decoration-caramelo decoration-[0.08em] underline-offset-[0.12em]">ritmo de rumba</span>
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
                Armá tu pote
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
              <Truck className="size-4 text-primary" aria-hidden="true" /> Envío a domicilio
            </li>
            <li className="inline-flex items-center gap-2">
              <Leaf className="size-4 text-primary" aria-hidden="true" /> Ingredientes naturales
            </li>
            <li className="inline-flex items-center gap-2">
              <Snowflake className="size-4 text-primary" aria-hidden="true" /> Elaboración diaria
            </li>
          </ul>
        </div>

        <div className="animate-fade-up stagger relative pl-6" style={{ "--delay": "120ms" } as React.CSSProperties}>
          <div className="relative overflow-hidden rounded-4xl border border-border">
            <Image
              src="/assets/hero.webp"
              alt="Helados artesanales de Rumba Habana"
              width={1600}
              height={1200}
              priority
              sizes="(min-width: 768px) 45vw, 100vw"
              className="aspect-[4/5] w-full object-cover"
            />
          </div>
          {/* Rumbín saluda desde la esquina de la foto. */}
          <div className="absolute -bottom-2 left-0">
            <Rumbin pose="saludando" alto={190} alt="Rumbín, la mascota de Rumba Habana, te saluda" className="h-auto" />
          </div>
        </div>
      </PageContainer>
    </section>
  );
}
