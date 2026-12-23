"use client";

import { useQuery } from "@tanstack/react-query";
import { AlertCircle } from "lucide-react";
import { api } from "@/services/api";
import { Hero } from "@/components/home/Hero";
import { Pizarra } from "@/components/home/Pizarra";
import { StoreLocation } from "@/components/home/StoreLocation";
import { Vitrina } from "@/components/home/Vitrina";
import { PageContainer } from "@/components/shared/PageContainer";
import { TipoCard } from "@/components/products/TipoCard";
import { EmptyState } from "@/components/shared/EmptyState";
import { Skeleton } from "@/components/ui/skeleton";
import { agruparPorTipo, GRUPOS } from "@/lib/tipos-helado";

export default function HomePage() {
  const { data: products = [], isLoading, error } = useQuery({
    queryKey: ["products"],
    queryFn: api.productos.listar,
  });

  const tipos = agruparPorTipo(products);
  const grupos = GRUPOS.map((g) => ({ ...g, tipos: tipos.filter((t) => t.grupo === g.id) })).filter((g) => g.tipos.length > 0);

  return (
    <>
      <Hero />

      <Vitrina />

      {error ? (
        <PageContainer className="section">
          <EmptyState icon={AlertCircle} title="No pudimos cargar los productos" description={error.message} />
        </PageContainer>
      ) : isLoading ? (
        <PageContainer className="section">
          <Skeleton className="h-96 w-full" />
        </PageContainer>
      ) : (
        <>
          {grupos.length > 0 && (
            <section aria-labelledby="tipos-titulo" className="section">
              <PageContainer className="space-y-8">
                <h2 id="tipos-titulo" className="text-headline">¿Para qué estás hoy?</h2>
                <div className="grid gap-x-10 gap-y-12 lg:grid-cols-2">
                  {grupos.map((g) => (
                    <div key={g.id} className="space-y-4">
                      <h3 className="border-b border-border pb-3 font-sans text-lg font-semibold">{g.nombre}</h3>
                      <ul className="grid grid-cols-2 gap-x-4 gap-y-8">
                        {g.tipos.map((t) => <li key={t.id}><TipoCard tipo={t} /></li>)}
                      </ul>
                    </div>
                  ))}
                </div>
              </PageContainer>
            </section>
          )}
          <Pizarra products={tipos.flatMap((t) => t.productos)} />
        </>
      )}

      <StoreLocation />
    </>
  );
}
