import { StatusBadge, type TonoEstado } from "@/components/shared/StatusBadge";

export const ESTADO_LABELS: Record<string, { label: string; tono: TonoEstado }> = {
  PENDIENTE: { label: "Pendiente", tono: "pendiente" },
  PAGADO: { label: "Pagado", tono: "ok" },
  RECHAZADO: { label: "Rechazado", tono: "error" },
  EN_PREPARACION: { label: "En preparación", tono: "curso" },
  LISTO_PARA_RETIRAR: { label: "Listo para retirar", tono: "curso" },
  LISTO_PARA_ENVIO: { label: "Listo para envío", tono: "curso" },
  EN_CAMINO: { label: "En camino", tono: "curso" },
  LISTO_PARA_RETIRO: { label: "Listo para retiro", tono: "curso" },
  ENTREGADO: { label: "Entregado", tono: "ok" },
  FINALIZADO: { label: "Finalizado", tono: "ok" },
  CANCELADO: { label: "Cancelado", tono: "error" },
};

export function OrderStatusBadge({ status }: { status: string }) {
  const resolved = ESTADO_LABELS[status] ?? { label: status, tono: "neutro" as const };
  return <StatusBadge tono={resolved.tono}>{resolved.label}</StatusBadge>;
}
