import Image from "next/image";
import type { Sabor } from "@/lib/types";
import { getSaborColor } from "@/lib/sabor-color";
import { getSaborImage, TEXTURA_NEUTRA } from "@/lib/sabor-images";
import { filasMosaico } from "@/lib/sabores-utils";
import { cn } from "@/lib/utils";

// 12-column grid: tiles per row → column span. Written out so Tailwind finds the classes.
const SPAN_TABLET: Record<number, string> = { 1: "md:col-span-12", 2: "md:col-span-6" };
const SPAN_DESKTOP: Record<number, string> = { 1: "lg:col-span-12", 2: "lg:col-span-6", 3: "lg:col-span-4", 4: "lg:col-span-3" };

/** One entry per tile: how many tiles share its row. */
const porFila = (total: number, max: number) => filasMosaico(total, max).flatMap((n) => Array<number>(n).fill(n));

/** Seamless edge-to-edge mosaic of flavors (tablet and desktop). */
export function SaboresMosaico({ sabores, className }: { sabores: Sabor[]; className?: string }) {
  const tablet = porFila(sabores.length, 2);
  const desktop = porFila(sabores.length, 4);

  return (
    <ul className={cn("grid-cols-12 gap-0 overflow-hidden rounded-2xl", className)}>
      {sabores.map((s, i) => {
        const imagen = getSaborImage(s.nombre);
        return (
          <li
            key={s.idSabor}
            style={{ backgroundColor: getSaborColor(s.nombre).fondo }}
            className={cn("group relative isolate h-64 overflow-hidden lg:h-80", SPAN_TABLET[tablet[i]], SPAN_DESKTOP[desktop[i]])}
          >
            <Image
              src={imagen ?? TEXTURA_NEUTRA}
              alt=""
              fill
              sizes={`(min-width: 1280px) ${Math.round(1216 / desktop[i])}px, (min-width: 1024px) ${Math.round(100 / desktop[i])}vw, ${Math.round(100 / tablet[i])}vw`}
              className={cn(
                "object-cover transition-transform duration-(--duration-slow) ease-out-expo group-hover:scale-105",
                !imagen && "mix-blend-multiply",
              )}
            />
            <div aria-hidden="true" className="absolute inset-x-0 bottom-0 h-3/5 bg-linear-to-t from-[#2a170d]/85 via-[#2a170d]/45 to-transparent" />
            <h2 className="text-title absolute inset-x-0 bottom-0 p-6 text-white transition-transform duration-(--duration-base) ease-out-expo group-hover:-translate-y-1.5">
              {s.nombre}
            </h2>
          </li>
        );
      })}
    </ul>
  );
}
