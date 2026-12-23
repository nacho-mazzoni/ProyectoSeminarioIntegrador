import type { Sabor } from "@/lib/types";
import { getSaborColor } from "@/lib/sabor-color";
import { agruparSabores } from "@/lib/sabores-utils";
import { cn } from "@/lib/utils";

/** Compact text-only list of flavors by category (mobile). */
export function SaboresLista({ sabores, className }: { sabores: Sabor[]; className?: string }) {
  return (
    <div className={cn("space-y-4", className)}>
      <p className="inline-flex items-center gap-2 rounded-full bg-card px-3 py-1.5 text-sm font-medium">
        <span aria-hidden="true" className="size-2 rounded-full bg-success" />
        Sabores disponibles en este momento
      </p>
      <div className="space-y-4 rounded-lg bg-card/50 px-4 py-4">
        {agruparSabores(sabores).map((g) => (
          <section key={g.nombre}>
            <h2 className="text-lg font-semibold">{g.nombre}</h2>
            <ul className="divide-y divide-border/60">
              {g.sabores.map((s) => (
                <li key={s.idSabor} className="flex items-center gap-3 py-2">
                  <span
                    aria-hidden="true"
                    style={{ backgroundColor: getSaborColor(s.nombre).fondo }}
                    className="size-3.5 shrink-0 rounded-full ring-1 ring-chocolate/25"
                  />
                  {s.nombre}
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </div>
  );
}
