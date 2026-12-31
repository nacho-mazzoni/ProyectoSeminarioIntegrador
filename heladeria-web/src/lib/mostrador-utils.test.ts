import { describe, expect, it } from "vitest";
import {
  agruparPorCategoria,
  buildItemMostrador,
  calcularVuelto,
  etiquetaBochas,
  maxBochasPermitidas,
  montosSugeridos,
  necesitaElegirBochas,
  toVentaRequest,
  totalTicket,
  unidadesEnTicket,
} from "@/lib/mostrador-utils";
import { buildAdicionalItem } from "@/lib/cart-utils";
import type { ProductoResponse } from "@/lib/types";

const helados = { idCategoria: 1, nombre: "Helados", requiereSabores: true };
const bebidas = { idCategoria: 2, nombre: "Bebidas", requiereSabores: false };

const cucurucho: ProductoResponse = {
  idProducto: 1,
  nombre: "Cucurucho",
  stockEnvases: 10,
  precioBase: 1000,
  precioPorBocha: 400,
  maxSabores: 3,
  maxBochas: 2,
  activo: true,
  categoria: helados,
};

const agua: ProductoResponse = {
  idProducto: 2,
  nombre: "Agua",
  stockEnvases: 5,
  precioBase: 800,
  maxSabores: 0,
  activo: true,
  categoria: bebidas,
};


describe("mostrador", () => {
  it("only cones and cups ask for scoops at the register (flavours come later)", () => {
    expect(necesitaElegirBochas(cucurucho)).toBe(true);
    expect(maxBochasPermitidas(cucurucho)).toBe(2);
    expect(necesitaElegirBochas(agua)).toBe(false);
    expect(maxBochasPermitidas(agua)).toBe(0);
    expect(necesitaElegirBochas({ ...agua, maxSabores: 4 })).toBe(false);
    expect(etiquetaBochas(1)).toBe("1 bocha");
    expect(etiquetaBochas(3)).toBe("3 bochas");
    expect(etiquetaBochas(undefined)).toBeNull();
  });

  it("groups active products by category", () => {
    const grupos = agruparPorCategoria([cucurucho, agua, { ...agua, idProducto: 3, activo: false }]);

    expect(grupos.map((g) => g.categoria.nombre)).toEqual(["Bebidas", "Helados"]);
    expect(grupos[0].productos).toHaveLength(1);
  });

  it("computes the ticket total with the same pricing as the cart", () => {
    const items = [buildItemMostrador(cucurucho, 2, 2), buildItemMostrador(agua, 1, undefined)];

    // (1000 + 400 extra scoop) * 2 + 800
    expect(totalTicket(items)).toBe(3600);
    expect(unidadesEnTicket(items, 1)).toBe(2);
  });

  it("computes change and rejects cash that does not cover the total", () => {
    expect(calcularVuelto(3600, 5000)).toBe(1400);
    expect(calcularVuelto(3600, 3600)).toBe(0);
    expect(calcularVuelto(3600, 3000)).toBeNull();
    expect(calcularVuelto(0.3, 0.5)).toBe(0.2);
  });

  it("suggests the exact amount and common notes", () => {
    expect(montosSugeridos(3600)).toEqual([3600, 4000, 5000, 10000]);
    expect(montosSugeridos(5000)).toEqual([5000, 6000, 10000, 20000]);
    expect(montosSugeridos(0)).toEqual([]);
  });

  it("never sends flavours from the counter and prices by scoops", () => {
    const item = buildItemMostrador(cucurucho, 1, 2);

    expect(item.sabores).toEqual([]);
    expect(item.unitPrice).toBe(1400);
    expect(toVentaRequest([item], "debito", false).detalles[0]).not.toHaveProperty("idsSabor");
    expect(toVentaRequest([buildItemMostrador(agua, 1, undefined)], "debito", false).detalles[0])
      .not.toHaveProperty("cantidadBochas");
  });

  it("sends add-ons as their own lines, with their quantity", () => {
    const vasito = buildAdicionalItem({ idAdicional: 7, nombre: "Vasito", precioExtra: 100, disponible: true }, 4);
    const items = [buildItemMostrador(agua, 1, undefined), vasito];

    expect(totalTicket(items)).toBe(1200);
    expect(unidadesEnTicket(items, 2)).toBe(1);
    expect(toVentaRequest(items, "debito", false).detalles).toEqual([{ idProducto: 2, cantidad: 1 }, { idAdicional: 7, cantidad: 4 }]);
  });

  it("only sends the cash received for cash payments", () => {
    const items = [buildItemMostrador(cucurucho, 1, 1)];

    expect(toVentaRequest(items, "efectivo", true, 2000)).toEqual({
      metodoPago: "efectivo",
      facturar: true,
      montoRecibido: 2000,
      detalles: [{ idProducto: 1, cantidad: 1, cantidadBochas: 1 }],
    });
    expect(toVentaRequest(items, "debito", false, 2000)).not.toHaveProperty("montoRecibido");
    expect(toVentaRequest(items, "debito", false, 2000).facturar).toBe(false);
  });
});
