import { describe, expect, it } from "vitest";
import type { CartItem, PedidoResponse } from "@/lib/types";
import { quitarComprados, resultadoDelPago } from "./ultimo-pedido";

const item = (id: string, quantity: number) => ({ id, quantity }) as CartItem;
const historial = (...estados: string[]) =>
  ({ historial: estados.map((estado, i) => ({ idHist: i, estado, fechaHora: "" })) }) as unknown as PedidoResponse;

describe("quitarComprados", () => {
  it("vacía el carrito cuando se pagó todo lo que había", () => {
    expect(quitarComprados([item("a", 2), item("b", 1)], [{ id: "a", cantidad: 2 }, { id: "b", cantidad: 1 }])).toEqual([]);
  });
  it("conserva lo agregado después de pagar", () => {
    const quedan = quitarComprados([item("a", 3), item("c", 1)], [{ id: "a", cantidad: 2 }]);
    expect(quedan.map((i) => [i.id, i.quantity])).toEqual([["a", 1], ["c", 1]]);
  });
});

describe("resultadoDelPago", () => {
  it("espera mientras el pedido está pendiente", () => {
    expect(resultadoDelPago(historial("PENDIENTE"))).toBe("esperando");
  });
  it("sigue pagado cuando el pedido avanza o se cancela después", () => {
    expect(resultadoDelPago(historial("PENDIENTE", "PAGADO", "EN_PREPARACION"))).toBe("pagado");
    expect(resultadoDelPago(historial("PENDIENTE", "PAGADO", "EN_PREPARACION", "CANCELADO"))).toBe("pagado");
  });
  it("termina la compra cuando el cliente avisa que transfirió, salvo que se cancele", () => {
    const avisada = { transferenciaAvisadaEn: "2026-12-31T20:00:00Z" };
    expect(resultadoDelPago({ ...historial("PENDIENTE"), ...avisada })).toBe("pagado");
    expect(resultadoDelPago({ ...historial("PENDIENTE", "CANCELADO"), ...avisada })).toBe("fallido");
  });
  it("falla si se rechazó o venció", () => {
    expect(resultadoDelPago(historial("PENDIENTE", "RECHAZADO"))).toBe("fallido");
    expect(resultadoDelPago(historial("PENDIENTE", "CANCELADO"))).toBe("fallido");
  });
});
