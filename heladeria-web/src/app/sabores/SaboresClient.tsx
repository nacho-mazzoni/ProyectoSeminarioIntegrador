"use client";

import { useQuery } from "@tanstack/react-query";
import { AlertCircle, IceCreamCone } from "lucide-react";
import Link from "next/link";
import { SaboresLista } from "@/components/sabores/SaboresLista";
import { SaboresMosaico } from "@/components/sabores/SaboresMosaico";
import { EmptyState } from "@/components/shared/EmptyState";
import { PageContainer } from "@/components/shared/PageContainer";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { api } from "@/services/api";

export function SaboresClient() {
  const { data: sabores = [], isLoading, error } = useQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar });
  const disponibles = sabores
    .filter((s) => s.disponible)
    .sort((a, b) => a.nombre.localeCompare(b.nombre, "es"));

  return (
    <PageContainer className="py-10 md:py-14">
      <div className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
        <div className="space-y-3">
          <h1 className="text-headline">Nuestros sabores</h1>
          <p className="max-w-lg text-muted-foreground">Estos son los que hay ahora. Los elegís al armar tu cucurucho, vasito o pote.</p>
        </div>
        <Button asChild size="lg" className="self-start rounded-full sm:self-auto">
          <Link href="/catalog">Elegir mi helado</Link>
        </Button>
      </div>

      <div className="mt-6 md:mt-10">
        {error ? (
          <EmptyState icon={AlertCircle} title="No pudimos cargar los sabores" description={error.message} />
        ) : isLoading ? (
          <>
            <Skeleton className="hidden h-[32rem] rounded-2xl md:block lg:h-[40rem]" />
            <Skeleton className="h-80 rounded-lg md:hidden" />
          </>
        ) : disponibles.length === 0 ? (
          <EmptyState icon={IceCreamCone} title="Ahora no hay sabores disponibles" description="Volvé a mirar en un rato." />
        ) : (
          <>
            <SaboresMosaico sabores={disponibles} className="hidden md:grid" />
            <SaboresLista sabores={disponibles} className="md:hidden" />
          </>
        )}
      </div>
    </PageContainer>
  );
}
