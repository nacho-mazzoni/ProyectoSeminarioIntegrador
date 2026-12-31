import { describe, expect, it } from "vitest";
import {
  avisoSugerido,
  claveVapidABytes,
  estaAceptado,
  formatearWhatsapp,
  fraseDelEstado,
  linkWhatsapp,
  mensajeEnVivo,
  motivoCancelacion,
  pasosDelPedido,
  pedidoActivo,
  textoWhatsapp,
} from "@/lib/avisos-cliente";
import type { PedidoResponse } from "@/lib/types";

function pedido(estados: (string | [string, string])[], extra: Partial<PedidoResponse> = {}): PedidoResponse {
  return {
    idPedido: 42, fecha: "2026-12-12T18:00:00Z", metodoEntrega: "retiro", total: 1000, cliente: "a@b.com",
    direccion: "", detalles: [],
    historial: estados.map((e, i) => {
      const [estado, notas] = Array.isArray(e) ? e : [e, undefined];
      return { idHist: i, fechaHora: "2026-12-12T18:00:00Z", estado, notas };
    }),
    ...extra,
  };
}

describe("aviso de transferencia", () => {
  const base = { metodoPago: "transferencia", estadoPago: "pendiente" };
  it("tells the customer where the transfer is", () => {
    expect(fraseDelEstado(pedido(["PENDIENTE"], base))).toContain("Esperamos tu transferencia");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { ...base, transferenciaAvisadaEn: "2026-12-12T18:05:00Z" }))).toContain("Nos avisaste");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { ...base, transferenciaNoVistaEn: "2026-12-12T18:09:00Z" }))).toContain("Todavía no vemos");
  });
  it("suggests the WhatsApp only while the order is unpaid", () => {
    const noVista = { ...base, transferenciaNoVistaEn: "2026-12-12T18:09:00Z" };
    expect(avisoSugerido(pedido(["PENDIENTE"], noVista))).toBe("TRANSF_NO_VISTA");
    expect(textoWhatsapp("TRANSF_NO_VISTA", pedido(["PENDIENTE"]))).toContain("#42");
    expect(avisoSugerido(pedido(["PENDIENTE", "PAGADO"], noVista))).toBeNull();
    expect(avisoSugerido(pedido(["PENDIENTE", "CANCELADO"], noVista))).toBe("CANCELADO");
  });
});

describe("seguimiento del pedido", () => {
  it("is accepted once taken, even if it is still to be charged", () => {
    expect(estaAceptado(pedido(["PENDIENTE"]))).toBe(false);
    expect(estaAceptado(pedido(["PENDIENTE"], { aceptadoEn: "2026-12-12T18:05:00Z" }))).toBe(true);
    expect(estaAceptado(pedido(["PENDIENTE", "PAGADO", "EN_PREPARACION"]))).toBe(true);
  });

  it("builds the timeline for pick-up and delivery", () => {
    const recibido = pasosDelPedido(pedido(["PENDIENTE"]));
    expect(recibido.map((p) => p.etiqueta)).toEqual(["Recibido", "Aceptado", "Listo para retirar", "Entregado"]);
    expect(recibido.map((p) => p.hecho)).toEqual([true, false, false, false]);
    expect(recibido.find((p) => p.actual)?.clave).toBe("RECIBIDO");

    const enCamino = pasosDelPedido(pedido(["PAGADO", "EN_PREPARACION", "EN_CAMINO"], { metodoEntrega: "delivery" }));
    expect(enCamino[2].etiqueta).toBe("En camino");
    expect(enCamino.map((p) => p.hecho)).toEqual([true, true, true, false]);
    expect(enCamino.find((p) => p.actual)?.clave).toBe("LISTO");

    expect(pasosDelPedido(pedido(["PENDIENTE", "CANCELADO"]))).toEqual([]);
  });

  it("says where the order is", () => {
    expect(fraseDelEstado(pedido(["PENDIENTE"], { metodoPago: "efectivo" }))).toBe("Recibimos tu pedido. En un ratito lo confirmamos.");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { metodoPago: "efectivo", aceptadoEn: "x" }))).toContain("¡Aceptamos tu pedido!");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { metodoPago: "mercado_pago", estadoPago: "pendiente" }))).toContain("Mercado Pago");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { metodoPago: "mercado_pago", estadoPago: "rechazado" }))).toContain("de nuevo");
    expect(fraseDelEstado(pedido(["PENDIENTE"], { metodoPago: "transferencia", estadoPago: "pendiente" }))).toContain("Esperamos tu transferencia");
    expect(fraseDelEstado(pedido(["LISTO_PARA_RETIRO"]))).toContain("pasá a buscarlo");
  });

  it("keeps live only the orders that still move", () => {
    expect(pedidoActivo(pedido(["PENDIENTE"]))).toBe(true);
    expect(pedidoActivo(pedido(["EN_CAMINO"]))).toBe(true);
    expect(pedidoActivo(pedido(["ENTREGADO"]))).toBe(false);
    expect(pedidoActivo(pedido(["CANCELADO"]))).toBe(false);
  });

  it("reads the cancellation reason", () => {
    expect(motivoCancelacion(pedido(["PENDIENTE", ["CANCELADO", " Sin stock "]]))).toBe("Sin stock");
    expect(motivoCancelacion(pedido(["PENDIENTE", "CANCELADO"]))).toBeNull();
    expect(motivoCancelacion(pedido(["PENDIENTE"]))).toBeNull();
  });

  it("only toasts the steps that matter", () => {
    expect(mensajeEnVivo(7, "ACEPTADO")).toBe("¡Aceptamos tu pedido #7! Ya lo estamos preparando.");
    expect(mensajeEnVivo(7, null)).toBeNull();
  });
});

describe("WhatsApp manual", () => {
  it("suggests the alert of the current state", () => {
    expect(avisoSugerido(pedido(["PENDIENTE"]))).toBeNull();
    expect(avisoSugerido(pedido(["PENDIENTE"], { aceptadoEn: "x" }))).toBe("ACEPTADO");
    expect(avisoSugerido(pedido(["PAGADO", "EN_PREPARACION"]))).toBe("ACEPTADO");
    expect(avisoSugerido(pedido(["LISTO_PARA_RETIRO"]))).toBe("LISTO");
    expect(avisoSugerido(pedido(["EN_CAMINO"]))).toBe("EN_CAMINO");
    expect(avisoSugerido(pedido(["CANCELADO"]))).toBe("CANCELADO");
    expect(avisoSugerido(pedido(["ENTREGADO"]))).toBeNull();
  });

  it("writes the text with the order number and the reason", () => {
    expect(textoWhatsapp("LISTO", pedido(["LISTO_PARA_RETIRO"]))).toContain("Tu pedido #42 está listo para retirar");
    expect(textoWhatsapp("CANCELADO", pedido([["CANCELADO", "Se cortó la luz"]]))).toContain("#42: Se cortó la luz");
  });

  it("builds the wa.me link and formats the number", () => {
    expect(linkWhatsapp("+5493512345678", "Hola & chau")).toBe("https://wa.me/5493512345678?text=Hola%20%26%20chau");
    expect(linkWhatsapp("+5493512345678")).toBe("https://wa.me/5493512345678");
    expect(formatearWhatsapp("+5493512345678")).toBe("+54 9 351 234-5678");
    expect(formatearWhatsapp("+5491112345678")).toBe("+54 9 11 1234-5678");
    expect(formatearWhatsapp("+59899123456")).toBe("+59899123456");
    expect(formatearWhatsapp(null)).toBe("");
  });
});

describe("push", () => {
  it("decodes the VAPID key (base64url, no padding)", () => {
    const bytes = claveVapidABytes("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
    expect(bytes.length).toBe(65);
    expect(bytes[0]).toBe(4);
  });
});
