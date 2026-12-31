import { formatPrice } from "@/lib/cart-utils";
import type { AvisoPedido } from "@/lib/types";

/** One Server-Sent Event: its name ("message" when the server gave none) and its raw data. */
export interface EventoSse {
  evento: string;
  datos: string;
}

/**
 * Incremental SSE parser: feed it text chunks as they arrive (they can cut an event anywhere) and
 * it calls `onEvento` once per complete event. Comments (": latido") are ignored.
 */
export function crearParserSse(onEvento: (e: EventoSse) => void): (chunk: string) => void {
  let buffer = "";
  return (chunk: string) => {
    buffer += chunk.replace(/\r\n?/g, "\n");
    let fin: number;
    while ((fin = buffer.indexOf("\n\n")) >= 0) {
      const bloque = buffer.slice(0, fin);
      buffer = buffer.slice(fin + 2);
      let evento = "message";
      const datos: string[] = [];
      for (const linea of bloque.split("\n")) {
        if (linea === "" || linea.startsWith(":")) continue;
        const sep = linea.indexOf(":");
        const campo = sep < 0 ? linea : linea.slice(0, sep);
        const valor = sep < 0 ? "" : linea.slice(sep + 1).replace(/^ /, "");
        if (campo === "event") evento = valor;
        else if (campo === "data") datos.push(valor);
      }
      if (datos.length > 0 || evento !== "message") onEvento({ evento, datos: datos.join("\n") });
    }
  };
}

/** "Pedido #123 · Delivery · 3 ítems · $12.500" */
export function resumenAviso(a: Pick<AvisoPedido, "idPedido" | "metodoEntrega" | "cantidadItems" | "total" | "zona">): string {
  const entrega = a.metodoEntrega.toLowerCase() === "delivery" ? `Delivery${a.zona ? ` (${a.zona})` : ""}` : "Retira en el local";
  const items = `${a.cantidadItems} ${a.cantidadItems === 1 ? "ítem" : "ítems"}`;
  return `Pedido #${a.idPedido} · ${entrega} · ${items} · ${formatPrice(a.total)}`;
}

/** How the order is paid, for the banner: cash still has to be charged. */
export function pagoAviso(metodoPago?: string | null): string {
  if (metodoPago === "mercado_pago") return "Pagado con Mercado Pago";
  if (metodoPago === "transferencia") return "Transferencia confirmada";
  if (metodoPago === "efectivo") return "Efectivo, se cobra al entregar";
  return "Sin pago";
}

/** "(2) Rumba Habana": prefixes the tab title with the number of orders waiting (and removes it at 0). */
export function tituloConContador(titulo: string, pendientes: number): string {
  const base = titulo.replace(/^\(\d+\)\s*/, "");
  return pendientes > 0 ? `(${pendientes}) ${base}` : base;
}

/** Ids in `actuales` that were not in `anteriores`: the orders that just arrived. */
export function idsNuevos(anteriores: ReadonlySet<number>, actuales: readonly { idPedido: number }[]): number[] {
  return actuales.filter((a) => !anteriores.has(a.idPedido)).map((a) => a.idPedido);
}

/** "cajero@rumba.com" -> "cajero" (users have no name: the alerts use this). */
export function nombreCorto(email?: string | null): string {
  if (!email) return "alguien";
  const i = email.indexOf("@");
  return i > 0 ? email.slice(0, i) : email;
}
