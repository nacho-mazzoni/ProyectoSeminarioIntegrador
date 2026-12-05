import { cn } from "@/lib/utils";

/**
 * Indicador de estado con la paleta de marca:
 * pistacho = ok / disponible · dorado = pendiente · caramelo = en curso · terracota = error / cancelado.
 * Siempre lleva texto (el color solo no alcanza).
 */
export type TonoEstado = "ok" | "pendiente" | "curso" | "error" | "neutro";

const TONOS: Record<TonoEstado, string> = {
  ok: "bg-pistacho text-chocolate",
  pendiente: "bg-dorado/50 text-chocolate",
  curso: "bg-caramelo/30 text-chocolate",
  error: "bg-terracota/15 text-terracota",
  neutro: "bg-secondary text-secondary-foreground",
};

export function StatusBadge({ tono, children, className }: { tono: TonoEstado; children: React.ReactNode; className?: string }) {
  return (
    <span className={cn("inline-flex items-center whitespace-nowrap rounded-md px-2 py-0.5 text-xs font-semibold", TONOS[tono], className)}>
      {children}
    </span>
  );
}
