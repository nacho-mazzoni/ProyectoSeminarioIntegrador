import type { TonoEstado } from "@/components/shared/StatusBadge";
import { ultimoEstado } from "@/lib/pedidos-utils";
import type { FacturacionEstado, PedidoResponse } from "@/lib/types";

export const FACTURACION_LABELS: Record<FacturacionEstado, string> = {
  PENDIENTE: "Factura a decidir",
  SOLICITADA: "Factura pedida",
  EMITIDA: "Facturada",
  SIN_FACTURA: "Sin factura",
};

export const FACTURACION_TONOS: Record<FacturacionEstado, TonoEstado> = {
  PENDIENTE: "pendiente",
  SOLICITADA: "curso",
  EMITIDA: "ok",
  SIN_FACTURA: "neutro",
};

export interface OpcionesFacturacion {
  /** "Facturar": nobody decided yet, or it was sold without an invoice and gets one now. */
  facturar: boolean;
  /** "Sin factura": only while nobody decided (a requested invoice is never taken back). */
  sinFactura: boolean;
}

const NINGUNA: OpcionesFacturacion = { facturar: false, sinFactura: false };

/**
 * What a staff member can choose now, following the server rules (FacturacionService): only paid
 * orders that are not cancelled, and never for orders older than invoicing.
 */
export function opcionesFacturacion(
  pedido: Pick<PedidoResponse, "facturacion" | "estadoPago" | "historial">,
): OpcionesFacturacion {
  if (!pedido.facturacion || pedido.estadoPago !== "aprobado") return NINGUNA;
  const estado = ultimoEstado(pedido);
  if (estado === "CANCELADO" || estado === "RECHAZADO") return NINGUNA;
  return {
    facturar: pedido.facturacion === "PENDIENTE" || pedido.facturacion === "SIN_FACTURA",
    sinFactura: pedido.facturacion === "PENDIENTE",
  };
}
