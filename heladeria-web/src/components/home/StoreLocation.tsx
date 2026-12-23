import Image from "next/image";
import Link from "next/link";
import { ExternalLink } from "lucide-react";
import { PageContainer } from "@/components/shared/PageContainer";
import { Button } from "@/components/ui/button";
import { LOCAL } from "@/lib/local";

export function StoreLocation() {
  return (
    <section aria-labelledby="local-titulo" className="section">
      <PageContainer className="grid items-center gap-8 lg:grid-cols-[3fr_2fr] lg:gap-14">
        <Image
          src="/assets/sucursal.webp"
          alt="Frente del local de Rumba Habana"
          width={1200}
          height={900}
          sizes="(min-width: 1024px) 60vw, 100vw"
          className="aspect-[4/3] w-full rounded-lg object-cover"
        />

        <div className="space-y-6">
          <h2 id="local-titulo" className="text-headline">Te esperamos en San Vicente</h2>
          <p className="text-muted-foreground">
            También hay chipa artesanal y opciones sin TACC. Podés llevarte el helado o tomarlo en el salón.
          </p>
          <address className="space-y-1 not-italic">
            <p className="text-lg font-semibold">{LOCAL.direccion}</p>
            <p>{LOCAL.zona}</p>
            <p>
              <a href={`tel:${LOCAL.telefono.replace(/[^+\d]/g, "")}`} className="underline underline-offset-4">{LOCAL.telefono}</a>
            </p>
          </address>
          <div className="flex flex-wrap gap-3">
            <Button asChild className="rounded-full">
              <a href={LOCAL.mapa} target="_blank" rel="noopener noreferrer">
                Cómo llegar
                <ExternalLink className="size-4" />
              </a>
            </Button>
            <Button asChild variant="outline" className="rounded-full">
              <Link href="/catalog">Pedir para retirar</Link>
            </Button>
          </div>
        </div>
      </PageContainer>
    </section>
  );
}
