"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { PageContainer } from "@/components/shared/PageContainer";
import { Skeleton } from "@/components/ui/skeleton";
import { getSaborColor } from "@/lib/sabor-color";
import { cn } from "@/lib/utils";
import { api } from "@/services/api";

/** The flavors on sale right now, as the tubs of the shop's display case. */
export function Vitrina() {
  const { data: sabores = [], isLoading } = useQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar });
  const disponibles = sabores.filter((s) => s.disponible);

  if (!isLoading && disponibles.length === 0) return null;

  return (
    <section aria-labelledby="vitrina-titulo" className="pt-6">
      <PageContainer className="flex flex-col gap-2 pb-6 md:flex-row md:items-baseline md:justify-between md:gap-10">
        <h2 id="vitrina-titulo" className="text-headline">Hoy en la vitrina</h2>
        <Link href="/sabores" className="font-medium underline decoration-caramelo decoration-2 underline-offset-4">Ver todos los sabores</Link>
      </PageContainer>
      <div aria-hidden="true" className="toldo h-3" />
      {isLoading ? (
        <Skeleton className="h-72 rounded-none md:h-60" />
      ) : (
        <ul className="flex flex-wrap">
          {disponibles.map((s) => {
            const { fondo, oscuro } = getSaborColor(s.nombre);
            return (
              <li
                key={s.idSabor}
                style={{ backgroundColor: fondo }}
                className={cn(
                  "flex h-24 flex-[1_1_10rem] items-end p-4 md:h-60 md:flex-[1_1_13rem] md:p-6",
                  oscuro ? "text-crema-claro" : "text-chocolate",
                )}
              >
                <span className="text-title">{s.nombre}</span>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
