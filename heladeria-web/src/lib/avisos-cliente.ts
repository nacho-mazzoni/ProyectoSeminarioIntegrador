import type { PedidoResponse, TipoAvisoCliente } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { ultimoEstado } from "@/lib/pedidos-utils";

/** One step of the order timeline the customer sees in /orders. */
export interface PasoPedido {
  clave: "RECIBIDO" | "ACEPTADO" | "LISTO" | "ENTREGADO";
  etiqueta: string;
  hecho: boolean;
  actual: boolean;
}

const TERMINADOS = new Set(["ENTREGADO", "CANCELADO", "RECHAZADO"]);

function esDelivery(p: Pick<PedidoResponse, "metodoEntrega">): boolean {
  return p.metodoEntrega.toLowerCase() === "delivery";
}

/** True while the order still moves (not delivered nor cancelled): /orders keeps it live. */
export function pedidoActivo(p: Pick<PedidoResponse, "historial">): boolean {
  return !TERMINADOS.has(ultimoEstado(p));
}

/** Whether the shop already accepted the order (taken or being prepared, or any later step). */
export function estaAceptado(p: Pick<PedidoResponse, "historial" | "aceptadoEn">): boolean {
  if (p.aceptadoEn) return true;
  const e = ultimoEstado(p);
  return ["EN_PREPARACION", "LISTO_PARA_RETIRO", "EN_CAMINO", "ENTREGADO"].includes(e);
}

/**
 * Recibido → Aceptado → Listo para retirar / En camino → Entregado. A cancelled or rejected order
 * has no timeline (the card shows the reason instead).
 */
export function pasosDelPedido(p: Pick<PedidoResponse, "historial" | "aceptadoEn" | "metodoEntrega">): PasoPedido[] {
  const e = ultimoEstado(p);
  if (e === "CANCELADO" || e === "RECHAZADO") return [];
  const aceptado = estaAceptado(p);
  const listo = ["LISTO_PARA_RETIRO", "EN_CAMINO", "ENTREGADO"].includes(e);
  const entregado = e === "ENTREGADO";
  const hechos = [true, aceptado, listo, entregado];
  const actual = hechos.lastIndexOf(true);
  const etiquetas: [PasoPedido["clave"], string][] = [
    ["RECIBIDO", "Recibido"],
    ["ACEPTADO", "Aceptado"],
    ["LISTO", esDelivery(p) ? "En camino" : "Listo para retirar"],
    ["ENTREGADO", "Entregado"],
  ];
  return etiquetas.map(([clave, etiqueta], i) => ({ clave, etiqueta, hecho: hechos[i], actual: i === actual }));
}

/** The sentence under the timeline: where the order is now, with voseo. */
export function fraseDelEstado(p: Pick<PedidoResponse, "historial" | "aceptadoEn" | "metodoEntrega" | "metodoPago" | "estadoPago" | "transferenciaAvisadaEn" | "transferenciaNoVistaEn">): string {
  const e = ultimoEstado(p);
  switch (e) {
    case "PENDIENTE":
      if (p.metodoPago === "mercado_pago" && p.estadoPago === "rechazado") {
        return "Mercado Pago rechazó el pago. Te guardamos el pedido unos minutos para que lo intentes de nuevo.";
      }
      if (p.metodoPago === "mercado_pago" && p.estadoPago !== "aprobado") return "Esperamos la confirmación de Mercado Pago.";
      if (p.transferenciaAvisadaEn) return "Nos avisaste que transferiste. En cuanto la veamos, te lo confirmamos.";
      if (p.transferenciaNoVistaEn) return "Todavía no vemos tu transferencia.";
      if (p.metodoPago === "transferencia") return "Registramos tu pedido. Esperamos tu transferencia.";
      return estaAceptado(p) ? "¡Aceptamos tu pedido! Lo estamos preparando." : "Recibimos tu pedido. En un ratito lo confirmamos.";
    case "PAGADO":
      return estaAceptado(p) ? "¡Aceptamos tu pedido! Lo estamos preparando." : "Pago recibido. En un ratito lo confirmamos.";
    case "EN_PREPARACION":
      return "¡Aceptamos tu pedido! Lo estamos preparando.";
    case "LISTO_PARA_RETIRO":
      return "Ya está listo: pasá a buscarlo por el local.";
    case "EN_CAMINO":
      return p.metodoPago === "efectivo" && p.estadoPago === "pendiente"
        ? "Ya salió para tu casa. Lo pagás en efectivo cuando llega."
        : "Ya salió para tu casa.";
    case "ENTREGADO":
      return "Entregado. ¡Que lo disfrutes!";
    case "RECHAZADO":
      return "El pago no se acreditó y el pedido quedó sin efecto.";
    case "CANCELADO":
      return "Este pedido se canceló.";
    default:
      return "";
  }
}

/** Reason of a cancellation or rejection (the note of the last history row). */
export function motivoCancelacion(p: Pick<PedidoResponse, "historial">): string | null {
  const e = ultimoEstado(p);
  if (e !== "CANCELADO" && e !== "RECHAZADO") return null;
  const notas = p.historial[p.historial.length - 1]?.notas?.trim();
  return notas ? notas : null;
}

/** Toast shown on /orders when a live event arrives (null = nothing worth a toast). */
export function mensajeEnVivo(idPedido: number, tipo: string | null | undefined): string | null {
  switch (tipo) {
    case "ACEPTADO":
      return `¡Aceptamos tu pedido #${idPedido}! Ya lo estamos preparando.`;
    case "LISTO":
      return `Tu pedido #${idPedido} está listo para retirar.`;
    case "EN_CAMINO":
      return `Tu pedido #${idPedido} está en camino.`;
    case "CANCELADO":
      return `Tu pedido #${idPedido} se canceló.`;
    case "TRANSF_NO_VISTA":
      return `Todavía no vemos la transferencia de tu pedido #${idPedido}.`;
    default:
      return null;
  }
}

// --- WhatsApp manual (panel) -------------------------------------------------------------

/** The customer alert that fits the order's current state, for the panel's WhatsApp button. */
export function avisoSugerido(p: Pick<PedidoResponse, "historial" | "aceptadoEn" | "transferenciaNoVistaEn">): TipoAvisoCliente | null {
  switch (ultimoEstado(p)) {
    case "LISTO_PARA_RETIRO":
      return "LISTO";
    case "EN_CAMINO":
      return "EN_CAMINO";
    case "CANCELADO":
    case "RECHAZADO":
      return "CANCELADO";
    case "EN_PREPARACION":
      return "ACEPTADO";
    case "PENDIENTE":
      if (p.transferenciaNoVistaEn) return "TRANSF_NO_VISTA";
      return p.aceptadoEn ? "ACEPTADO" : null;
    case "PAGADO":
      return p.aceptadoEn ? "ACEPTADO" : null;
    default:
      return null;
  }
}

export const ETIQUETA_AVISO: Record<TipoAvisoCliente, string> = {
  ACEPTADO: "Aceptado",
  LISTO: "Listo para retirar",
  EN_CAMINO: "En camino",
  CANCELADO: "Cancelado",
  TRANSF_NO_VISTA: "Transferencia sin llegar",
};

export const ETIQUETA_CANAL: Record<string, string> = {
  EMAIL: "Email",
  PUSH: "Notificación",
  WHATSAPP: "WhatsApp automático",
  WHATSAPP_MANUAL: "WhatsApp",
};

/** Text the staff sends by WhatsApp (voseo, short). The order number is what people say at the shop. */
export function textoWhatsapp(tipo: TipoAvisoCliente, p: Pick<PedidoResponse, "idPedido" | "historial">): string {
  const n = `#${p.idPedido}`;
  switch (tipo) {
    case "ACEPTADO":
      return `¡Hola! Te escribimos de Rumba Habana 🍦 Aceptamos tu pedido ${n} y ya lo estamos preparando.`;
    case "LISTO":
      return `¡Hola! Te escribimos de Rumba Habana 🍦 Tu pedido ${n} está listo para retirar.`;
    case "EN_CAMINO":
      return `¡Hola! Te escribimos de Rumba Habana 🍦 Tu pedido ${n} ya está en camino.`;
    case "TRANSF_NO_VISTA":
      return `¡Hola! Te escribimos de Rumba Habana 🍦 Todavía no vemos la transferencia de tu pedido ${n}. ¿Nos mandás el comprobante?`;
    case "CANCELADO": {
      const motivo = motivoCancelacion(p);
      return `¡Hola! Te escribimos de Rumba Habana. Tuvimos que cancelar tu pedido ${n}${motivo ? `: ${motivo}` : "."} Disculpá las molestias.`;
    }
  }
}

/** What the customer sends to the shop along with the receipt of the transfer. */
export function textoComprobante(p: Pick<PedidoResponse, "idPedido" | "numeroSeguimiento" | "total">): string {
  const seguimiento = p.numeroSeguimiento ? ` (${p.numeroSeguimiento})` : "";
  return `¡Hola! Les mando el comprobante de la transferencia de ${formatPrice(p.total)} por mi pedido #${p.idPedido}${seguimiento}.`;
}

/** wa.me link with the text already written (WhatsApp wants the number without "+"). */
export function linkWhatsapp(e164: string, texto?: string): string {
  const numero = e164.replace(/\D/g, "");
  return `https://wa.me/${numero}${texto ? `?text=${encodeURIComponent(texto)}` : ""}`;
}

/** "+5493512345678" -> "+54 9 351 234-5678" (Argentine mobiles; others are left as they are). */
export function formatearWhatsapp(e164?: string | null): string {
  if (!e164) return "";
  const m = /^\+549(\d{10})$/.exec(e164);
  if (!m) return e164;
  const n = m[1];
  // Area codes: 11 (2 digits), most of 2xx/3xx (3 digits); 4-digit ones are shown as 3 + rest.
  const area = n.startsWith("11") ? 2 : 3;
  const abonado = n.slice(area);
  return `+54 9 ${n.slice(0, area)} ${abonado.slice(0, abonado.length - 4)}-${abonado.slice(-4)}`;
}

// --- Web Push -------------------------------------------------------------------------------

/** The VAPID public key (base64url) as the bytes PushManager.subscribe() wants. */
export function claveVapidABytes(base64url: string): Uint8Array<ArrayBuffer> {
  const relleno = "=".repeat((4 - (base64url.length % 4)) % 4);
  const base64 = (base64url + relleno).replace(/-/g, "+").replace(/_/g, "/");
  const binario = atob(base64);
  const bytes = new Uint8Array(new ArrayBuffer(binario.length));
  for (let i = 0; i < binario.length; i++) bytes[i] = binario.charCodeAt(i);
  return bytes;
}
