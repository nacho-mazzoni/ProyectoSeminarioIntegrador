"use client";

import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import QRCode from "qrcode";
import { toast } from "sonner";
import type { ComprobanteResponse, PedidoResponse } from "@/lib/types";
import { FacturaDocumento } from "@/components/facturacion/FacturaDocumento";

/** ARCA's QR as an image (data URL). */
export async function qrDeComprobante(c: ComprobanteResponse): Promise<string | null> {
  if (!c.qrUrl) return null;
  return QRCode.toDataURL(c.qrUrl, { margin: 1, width: 240, errorCorrectionLevel: "M" });
}

/** Prints an authorized receipt on the 80 mm printer (only what a person asked for, never on its own). */
export function useImprimirFactura() {
  const [trabajo, setTrabajo] = useState<{ comprobante: ComprobanteResponse; pedido: PedidoResponse; qr: string | null; n: number } | null>(null);

  useEffect(() => {
    if (!trabajo) return;
    const id = setTimeout(() => window.print(), 150);
    // Unmounted after printing, so a later print of something else never includes it.
    const listo = () => setTrabajo(null);
    window.addEventListener("afterprint", listo);
    return () => {
      clearTimeout(id);
      window.removeEventListener("afterprint", listo);
    };
  }, [trabajo]);

  const imprimir = async (comprobante: ComprobanteResponse, pedido: PedidoResponse) => {
    if (comprobante.estado !== "AUTORIZADO") {
      toast.error("La factura todavía no tiene CAE");
      return;
    }
    try {
      const qr = await qrDeComprobante(comprobante);
      setTrabajo((prev) => ({ comprobante, pedido, qr, n: (prev?.n ?? 0) + 1 }));
    } catch {
      toast.error("No se pudo armar el código QR de la factura");
    }
  };

  const nodo =
    trabajo && typeof document !== "undefined"
      ? createPortal(
          <div className="ticket-80mm" aria-hidden="true">
            <style>{"@page { size: 80mm auto; margin: 0; }"}</style>
            <FacturaDocumento comprobante={trabajo.comprobante} pedido={trabajo.pedido} qrDataUrl={trabajo.qr} formato="ticket" />
          </div>,
          document.body,
        )
      : null;

  return { imprimir, nodo };
}
