"use client";

import { Clock } from "lucide-react";
import { useTiendaOnline } from "@/hooks/use-tienda-online";

/** Banner over the whole store while the shop is closed. */
export function TiendaCerradaAviso() {
  const { cerrada } = useTiendaOnline();
  if (!cerrada) return null;
  return (
    <div role="status" className="flex items-center justify-center gap-2 bg-primary px-4 py-2.5 text-center text-sm text-primary-foreground">
      <Clock className="size-4 shrink-0" aria-hidden="true" />
      <p><strong>Ahora estamos cerrados.</strong> Mirá el menú tranquilo: cuando abramos, podés hacer tu pedido.</p>
    </div>
  );
}
