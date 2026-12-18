import { describe, expect, it } from "vitest";
import { opcionesFacturacion } from "@/lib/facturacion-utils";
import type { FacturacionEstado, PedidoResponse } from "@/lib/types";

function pedido(
  facturacion: FacturacionEstado | null,
  estadoPago = "aprobado",
  estados = ["PENDIENTE", "PAGADO"],
): Pick<PedidoResponse, "facturacion" | "estadoPago" | "historial"> {
  return {
    facturacion,
    estadoPago,
    historial: estados.map((estado, i) => ({ idHist: i, fechaHora: "2026-12-14T10:00:00Z", estado })),
  };
}

describe("facturación", () => {
  it("lets the staff choose either option while nobody decided", () => {
    expect(opcionesFacturacion(pedido("PENDIENTE"))).toEqual({ facturar: true, sinFactura: true });
  });

  it("a sale without an invoice can still be invoiced, never the other way round", () => {
    expect(opcionesFacturacion(pedido("SIN_FACTURA"))).toEqual({ facturar: true, sinFactura: false });
    expect(opcionesFacturacion(pedido("SOLICITADA"))).toEqual({ facturar: false, sinFactura: false });
    expect(opcionesFacturacion(pedido("EMITIDA"))).toEqual({ facturar: false, sinFactura: false });
  });

  it("offers nothing for unpaid, cancelled or older orders", () => {
    expect(opcionesFacturacion(pedido("PENDIENTE", "pendiente"))).toEqual({ facturar: false, sinFactura: false });
    expect(opcionesFacturacion(pedido("PENDIENTE", "aprobado", ["PAGADO", "CANCELADO"]))).toEqual({ facturar: false, sinFactura: false });
    expect(opcionesFacturacion(pedido(null))).toEqual({ facturar: false, sinFactura: false });
  });
});
