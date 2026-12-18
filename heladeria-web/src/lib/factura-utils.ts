import type { TonoEstado } from "@/components/shared/StatusBadge";
import type { ComprobanteEstado, ComprobanteResponse, CondicionIva } from "@/lib/types";

export const COMPROBANTE_ESTADO_LABELS: Record<ComprobanteEstado, string> = {
  PENDIENTE: "Pendiente",
  ENVIANDO: "Enviándose",
  AUTORIZADO: "Autorizada",
  RECHAZADO: "Rechazada",
  ANULADO: "Anulada",
};

export const COMPROBANTE_ESTADO_TONOS: Record<ComprobanteEstado, TonoEstado> = {
  PENDIENTE: "pendiente",
  ENVIANDO: "curso",
  AUTORIZADO: "ok",
  RECHAZADO: "error",
  ANULADO: "neutro",
};

export const CONDICIONES_IVA: { valor: CondicionIva; etiqueta: string }[] = [
  { valor: "CONSUMIDOR_FINAL", etiqueta: "Consumidor final" },
  { valor: "RESPONSABLE_INSCRIPTO", etiqueta: "Responsable inscripto" },
  { valor: "MONOTRIBUTO", etiqueta: "Monotributo" },
  { valor: "EXENTO", etiqueta: "Exento" },
];

/** "20-12345678-6" */
export function formatearCuit(cuit: number | string): string {
  const d = String(cuit).replace(/\D/g, "").padStart(11, "0");
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

/** The customer's document as printed: "CUIT 30-71234567-1", "DNI 30123456" or "" (unidentified). */
export function documentoReceptor(c: Pick<ComprobanteResponse, "docTipo" | "docNro">): string {
  if (c.docTipo === 80) return `CUIT ${formatearCuit(c.docNro)}`;
  if (c.docTipo === 96) return `DNI ${c.docNro}`;
  return "";
}

/** ARCA code of the receipt, three digits: "006". */
export function codigoComprobante(codigo: number): string {
  return String(codigo).padStart(3, "0");
}

/** Same rules as the server (ReceptorFactura.cuitValido): 11 digits and the check digit. */
export function cuitValido(cuit: string): boolean {
  const d = cuit.replace(/\D/g, "");
  if (!/^\d{11}$/.test(d)) return false;
  const pesos = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
  const suma = pesos.reduce((acc, p, i) => acc + p * Number(d[i]), 0);
  let verificador = 11 - (suma % 11);
  if (verificador === 11) verificador = 0;
  if (verificador === 10) return false;
  return verificador === Number(d[10]);
}

/** A line amount without VAT (for "A" invoices, which show net prices). */
export function sinIva(importe: number): number {
  return Math.round((importe / 1.21) * 100) / 100;
}

/** The invoice (not the credit note) of an order's receipts, if any. */
export function facturaDe(comprobantes: ComprobanteResponse[] | undefined): ComprobanteResponse | undefined {
  return comprobantes?.find((c) => c.tipo.startsWith("FACTURA"));
}
