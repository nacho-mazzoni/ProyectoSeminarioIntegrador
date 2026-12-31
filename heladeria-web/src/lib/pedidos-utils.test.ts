import { describe, expect, it } from "vitest";
import { agruparCola, cobraAlEntregar, esperaMercadoPago, esperaTransferencia, etiquetaEspera, minutosDesde, puedeTomar, sePuedeCancelar, siguienteAccion, ultimoEstado } from "@/lib/pedidos-utils";
import type { PedidoResponse } from "@/lib/types";

function pedido(estados: string[], metodoEntrega = "retiro", fecha = "2026-12-05T10:00:00Z", id = 1): PedidoResponse {
  return {
    idPedido: id, fecha, metodoEntrega, total: 1000, cliente: "a@b.com", direccion: "", detalles: [],
    historial: estados.map((estado, i) => ({ idHist: i, fechaHora: fecha, estado })),
  };
}

describe("pedidos", () => {
  it("reads the latest state and defaults to PENDIENTE", () => {
    expect(ultimoEstado(pedido(["PENDIENTE", "PAGADO"]))).toBe("PAGADO");
    expect(ultimoEstado(pedido([]))).toBe("PENDIENTE");
  });

  it("advances one step following the server rules", () => {
    expect(siguienteAccion(pedido(["PENDIENTE"]))).toBeNull();
    expect(siguienteAccion(pedido(["PAGADO"]))?.estado).toBe("EN_PREPARACION");
    expect(siguienteAccion(pedido(["PAGADO", "EN_PREPARACION"], "retiro"))?.estado).toBe("LISTO_PARA_RETIRO");
    expect(siguienteAccion(pedido(["PAGADO", "EN_PREPARACION"], "delivery"))?.estado).toBe("EN_CAMINO");
    expect(siguienteAccion(pedido(["EN_PREPARACION", "EN_CAMINO"], "delivery"))?.estado).toBe("ENTREGADO");
    expect(siguienteAccion(pedido(["LISTO_PARA_RETIRO"]))?.estado).toBe("ENTREGADO");
    expect(siguienteAccion(pedido(["ENTREGADO"]))).toBeNull();
    expect(siguienteAccion(pedido(["CANCELADO"]))).toBeNull();
  });

  it("only pending and in-preparation orders can be cancelled", () => {
    expect(sePuedeCancelar(pedido(["PENDIENTE"]))).toBe(true);
    expect(sePuedeCancelar(pedido(["EN_PREPARACION"]))).toBe(true);
    expect(sePuedeCancelar(pedido(["PAGADO"]))).toBe(false);
    expect(sePuedeCancelar(pedido(["ENTREGADO"]))).toBe(false);
  });

  it("can take paid or cash online orders nobody took yet (same rule as the server)", () => {
    expect(puedeTomar({ ...pedido(["PAGADO"]), canal: "ONLINE", metodoPago: "mercado_pago" })).toBe(true);
    expect(puedeTomar({ ...pedido(["PENDIENTE"]), canal: "ONLINE", metodoPago: "efectivo" })).toBe(true);
    expect(puedeTomar({ ...pedido(["PENDIENTE"]), canal: "ONLINE", metodoPago: "mercado_pago" })).toBe(false);
    expect(puedeTomar({ ...pedido(["PAGADO"]), canal: "ONLINE", metodoPago: "efectivo", tomadoPor: "a@b.com" })).toBe(false);
    expect(puedeTomar({ ...pedido(["EN_PREPARACION"]), canal: "ONLINE", metodoPago: "efectivo" })).toBe(false);
    expect(puedeTomar({ ...pedido(["ENTREGADO"]), canal: "MOSTRADOR", metodoPago: "efectivo" })).toBe(false);
  });

  it("a delivery in cash is prepared unpaid and charged at the door", () => {
    const efectivo = (estados: string[], estadoPago = "pendiente") =>
      ({ ...pedido(estados, "delivery"), canal: "ONLINE" as const, metodoPago: "efectivo", estadoPago });
    expect(agruparCola([efectivo(["PENDIENTE"])]).pagado).toHaveLength(1);
    expect(siguienteAccion(efectivo(["PENDIENTE"]))?.estado).toBe("EN_PREPARACION");
    expect(siguienteAccion(efectivo(["PENDIENTE", "EN_PREPARACION", "EN_CAMINO"]))).toEqual({ estado: "ENTREGADO", etiqueta: "Entregar y cobrar" });
    expect(sePuedeCancelar(efectivo(["EN_PREPARACION", "EN_CAMINO"]))).toBe(true);
    expect(sePuedeCancelar({ ...pedido(["EN_CAMINO"], "delivery"), metodoPago: "transferencia", estadoPago: "aprobado" })).toBe(false);
    expect(cobraAlEntregar(efectivo(["ENTREGADO"], "aprobado"))).toBe(false);
  });

  it("a web transfer waits for a person to confirm it before anybody can take it", () => {
    const transferencia = { ...pedido(["PENDIENTE"]), canal: "ONLINE" as const, metodoPago: "transferencia" };
    expect(esperaTransferencia(transferencia)).toBe(true);
    expect(puedeTomar(transferencia)).toBe(false);
    const confirmada = { ...transferencia, ...pedido(["PENDIENTE", "PAGADO"]) };
    expect(esperaTransferencia(confirmada)).toBe(false);
    expect(puedeTomar(confirmada)).toBe(true);
    expect(esperaTransferencia({ ...transferencia, metodoPago: "mercado_pago" })).toBe(false);
    expect(esperaMercadoPago({ ...transferencia, metodoPago: "mercado_pago" })).toBe(true);
    expect(esperaMercadoPago(transferencia)).toBe(false);
  });

  it("groups the queue oldest first and drops cancelled orders", () => {
    const cola = agruparCola([
      pedido(["PAGADO"], "retiro", "2026-12-05T11:00:00Z", 2),
      pedido(["PAGADO"], "retiro", "2026-12-05T09:00:00Z", 1),
      pedido(["CANCELADO"], "retiro", "2026-12-05T09:30:00Z", 3),
      pedido(["EN_CAMINO"], "delivery", "2026-12-05T10:00:00Z", 4),
    ]);
    expect(cola.pagado.map((p) => p.idPedido)).toEqual([1, 2]);
    expect(cola.listo.map((p) => p.idPedido)).toEqual([4]);
    expect(Object.values(cola).flat().some((p) => p.idPedido === 3)).toBe(false);
  });

  it("formats the waiting time", () => {
    expect(minutosDesde("2026-12-05T10:00:00Z", Date.parse("2026-12-05T10:25:00Z"))).toBe(25);
    expect(minutosDesde("2026-12-05T10:00:00Z", Date.parse("2026-12-05T09:00:00Z"))).toBe(0);
    expect(etiquetaEspera(0)).toBe("recién");
    expect(etiquetaEspera(25)).toBe("25 min");
    expect(etiquetaEspera(135)).toBe("2 h 15 min");
  });
});
