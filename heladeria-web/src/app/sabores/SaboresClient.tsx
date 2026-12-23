"use client";

import { useQuery } from "@tanstack/react-query";
import { AlertCircle, IceCreamCone } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { Bocha } from "@/components/sabores/Bocha";
import { EmptyState } from "@/components/shared/EmptyState";
import { PageContainer } from "@/components/shared/PageContainer";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { getSaborImage } from "@/lib/sabor-images";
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

      <div className="mt-10">
        {error ? (
          <EmptyState icon={AlertCircle} title="No pudimos cargar los sabores" description={error.message} />
        ) : isLoading ? (
          <div className="grid grid-cols-2 gap-x-4 gap-y-10 sm:gap-x-6 md:grid-cols-3 lg:grid-cols-4">
            {Array.from({ length: 8 }).map((_, i) => <Skeleton key={i} className="aspect-square rounded-lg" />)}
          </div>
        ) : disponibles.length === 0 ? (
          <EmptyState icon={IceCreamCone} title="Ahora no hay sabores disponibles" description="Volvé a mirar en un rato." />
        ) : (
          <ul className="grid grid-cols-2 gap-x-4 gap-y-10 sm:gap-x-6 md:grid-cols-3 lg:grid-cols-4">
            {disponibles.map((s) => {
              const foto = getSaborImage(s.nombre);
              return (
                <li key={s.idSabor}>
                  <div className="relative aspect-square overflow-hidden rounded-lg bg-card">
                    {foto ? (
                      <Image src={foto} alt={`Helado de ${s.nombre}`} fill sizes="(min-width: 1024px) 25vw, (min-width: 768px) 33vw, 50vw" className="object-cover" />
                    ) : (
                      <Bocha nombre={s.nombre} className="size-full p-[12%]" />
                    )}
                  </div>
                  <h2 className="text-title pt-3">{s.nombre}</h2>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </PageContainer>
  );
}
