"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { PageContainer } from "@/components/shared/PageContainer";
import { Skeleton } from "@/components/ui/skeleton";
import { getSaborColor } from "@/lib/sabor-color";
import { cn } from "@/lib/utils";
import { api } from "@/services/api";

/** Two rows of seven on a desktop. */
const CANTIDAD = 14;

/** The most ordered flavors on sale right now, as the tubs of the shop's display case. */
export function Vitrina() {
  const { data: sabores = [], isLoading } = useQuery({
    queryKey: ["sabores", "mas-pedidos", CANTIDAD],
    queryFn: () => api.sabores.masPedidos(CANTIDAD),
  });

  if (!isLoading && sabores.length === 0) return null;

  return (
    <section aria-labelledby="vitrina-titulo" className="pt-6">
      <PageContainer className="flex flex-col gap-2 pb-6 md:flex-row md:items-baseline md:justify-between md:gap-10">
        <h2 id="vitrina-titulo" className="text-headline">Hoy en la vitrina</h2>
        <Link href="/sabores" className="font-medium underline decoration-caramelo decoration-2 underline-offset-4">Ver todos los sabores</Link>
      </PageContainer>
      <div aria-hidden="true" className="toldo h-3" />
      {isLoading ? (
        <Skeleton className="h-[42rem] rounded-none lg:h-88" />
      ) : (
        // The basis fits 7 per row (2 below lg); growing fills the row when fewer flavors are on sale.
        <ul className="flex flex-wrap">
          {sabores.map((s) => {
            const { fondo, oscuro } = getSaborColor(s);
            return (
              <li
                key={s.idSabor}
                style={{ backgroundColor: fondo }}
                className={cn(
                  "flex h-24 min-w-0 flex-[1_1_40%] items-end p-4 ring-1 ring-inset ring-crema/20 lg:h-44 lg:flex-[1_1_13%]",
                  oscuro ? "text-crema-claro" : "text-chocolate",
                )}
              >
                <span className="font-display text-lg font-semibold leading-tight text-balance xl:text-xl">{s.nombre}</span>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
