import { describe, expect, it } from "vitest";
import { crearParserSse, idsNuevos, nombreCorto, pagoAviso, resumenAviso, tituloConContador, type EventoSse } from "./avisos-utils";

describe("crearParserSse", () => {
  it("arma los eventos aunque lleguen cortados en cualquier parte", () => {
    const eventos: EventoSse[] = [];
    const feed = crearParserSse((e) => eventos.push(e));
    feed("event:conectado\ndata:ok\n\nev");
    feed("ent:pedido-nuevo\ndata:{\"idPedido\":");
    feed("7}\n");
    expect(eventos).toHaveLength(1);
    feed("\n");
    expect(eventos).toEqual([
      { evento: "conectado", datos: "ok" },
      { evento: "pedido-nuevo", datos: "{\"idPedido\":7}" },
    ]);
  });

  it("ignora los comentarios del latido y acepta CRLF y espacio después de los dos puntos", () => {
    const eventos: EventoSse[] = [];
    const feed = crearParserSse((e) => eventos.push(e));
    feed(":latido\n\nevent: pedido-tomado\r\ndata: {\"idPedido\":1}\r\n\r\n");
    expect(eventos).toEqual([{ evento: "pedido-tomado", datos: "{\"idPedido\":1}" }]);
  });

  it("junta varias líneas data con salto de línea", () => {
    const eventos: EventoSse[] = [];
    crearParserSse((e) => eventos.push(e))("data:a\ndata:b\n\n");
    expect(eventos).toEqual([{ evento: "message", datos: "a\nb" }]);
  });
});

describe("avisos", () => {
  it("resume el pedido en una línea", () => {
    expect(resumenAviso({ idPedido: 123, metodoEntrega: "delivery", zona: "Norte", cantidadItems: 3, total: 12500 }))
      .toMatch(/^Pedido #123 · Delivery \(Norte\) · 3 ítems · \$\s?12\.500/);
    expect(resumenAviso({ idPedido: 5, metodoEntrega: "retiro", zona: null, cantidadItems: 1, total: 800 }))
      .toContain("Retira en el local · 1 ítem");
  });

  it("pone y saca el contador del título", () => {
    expect(tituloConContador("Rumba Habana", 2)).toBe("(2) Rumba Habana");
    expect(tituloConContador("(2) Rumba Habana", 3)).toBe("(3) Rumba Habana");
    expect(tituloConContador("(3) Rumba Habana", 0)).toBe("Rumba Habana");
  });

  it("detecta los pedidos recién llegados", () => {
    expect(idsNuevos(new Set([1, 2]), [{ idPedido: 2 }, { idPedido: 3 }])).toEqual([3]);
  });

  it("nombres y medios de pago", () => {
    expect(nombreCorto("cajero@rumba.com")).toBe("cajero");
    expect(nombreCorto(null)).toBe("alguien");
    expect(pagoAviso("efectivo")).toBe("Efectivo, se cobra al entregar");
    expect(pagoAviso("mercado_pago")).toBe("Pagado con Mercado Pago");
  });
});
