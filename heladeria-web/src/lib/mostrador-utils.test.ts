import { describe, expect, it } from "vitest";
import { buildCartItem } from "@/lib/cart-utils";
import {
  agruparPorCategoria,
  calcularVuelto,
  maxSaboresPermitidos,
  montosSugeridos,
  necesitaElegirSabores,
  toVentaRequest,
  totalTicket,
  unidadesEnTicket,
} from "@/lib/mostrador-utils";
import type { ProductoResponse, SaborResponse } from "@/lib/types";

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

const sabor = (idSabor: number, nombre: string): SaborResponse => ({
  idSabor,
  nombre,
  stockGramos: 15000,
  gramosPorBalde: 5000,
  stockMinimoGramos: 0,
  stockBaldes: 3,
  bajoMinimo: false,
  disponible: true,
  agotadoAuto: false,
});
const chocolate = sabor(1, "Chocolate");
const vainilla = sabor(2, "Vainilla");

describe("mostrador", () => {
  it("limits flavours to the lower of max sabores and max bochas", () => {
    expect(maxSaboresPermitidos(cucurucho)).toBe(2);
    expect(maxSaboresPermitidos({ ...cucurucho, maxBochas: undefined })).toBe(3);
    expect(necesitaElegirSabores(cucurucho)).toBe(true);
    expect(necesitaElegirSabores(agua)).toBe(false);
    expect(necesitaElegirSabores({ ...agua, maxSabores: 2 })).toBe(false);
  });

  it("groups active products by category", () => {
    const grupos = agruparPorCategoria([cucurucho, agua, { ...agua, idProducto: 3, activo: false }]);

    expect(grupos.map((g) => g.categoria.nombre)).toEqual(["Bebidas", "Helados"]);
    expect(grupos[0].productos).toHaveLength(1);
  });

  it("computes the ticket total with the same pricing as the cart", () => {
    const items = [buildCartItem(cucurucho, 2, [chocolate, vainilla], []), buildCartItem(agua, 1, [], [])];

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

  it("only sends the cash received for cash payments", () => {
    const items = [buildCartItem(cucurucho, 1, [chocolate], [])];

    expect(toVentaRequest(items, "efectivo", 2000)).toEqual({
      metodoPago: "efectivo",
      montoRecibido: 2000,
      detalles: [{ idProducto: 1, cantidad: 1, idsSabor: [1], idsAdicional: [] }],
    });
    expect(toVentaRequest(items, "debito", 2000)).not.toHaveProperty("montoRecibido");
  });
});
