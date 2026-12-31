import { describe, expect, it } from "vitest";
import { admiteAdicionales, buildAdicionalItem, buildCartItem, computeUnitPrice, lineTotal, quitarAdicionalesSueltos, separarAdicionales, sumarLineas } from "@/lib/cart-utils";
import type { AdicionalResponse, CartItem, ProductoResponse } from "@/lib/types";

const product: ProductoResponse = {
  idProducto: 1,
  nombre: "Pote",
  stockEnvases: 10,
  precioBase: 2500,
  maxSabores: 2,
  activo: true,
  categoria: { idCategoria: 1, nombre: "Pote", requiereSabores: true },
};

const extra: AdicionalResponse = {
  idAdicional: 1,
  nombre: "Salsa",
  precioExtra: 250,
  disponible: true,
};

describe("cart pricing", () => {
  it("computes unit and line totals", () => {
    expect(computeUnitPrice(product)).toBe(2500);
    expect(lineTotal(buildCartItem(product, 2, []))).toBe(5000);
    expect(lineTotal(buildAdicionalItem(extra, 4))).toBe(1000);
  });

  it("keeps add-ons in their own line: one pote and four of them", () => {
    const carrito = sumarLineas([], [buildCartItem(product, 1, []), buildAdicionalItem(extra, 3)]);
    const conUnoMas = sumarLineas(carrito, [buildAdicionalItem(extra, 1)]);

    expect(conUnoMas.map((i) => i.quantity)).toEqual([1, 4]);
    expect(conUnoMas.reduce((sum, i) => sum + lineTotal(i), 0)).toBe(3500);
  });

  it("only potes, cones and cups take add-ons, which are never alone", () => {
    const pote = buildCartItem({ ...product, gramosPorUnidad: 500 }, 1, []);
    const palito = buildCartItem({ ...product, idProducto: 2 }, 1, []);
    const vasito = buildAdicionalItem(extra, 4);

    expect(admiteAdicionales({ ...product, gramosPorBocha: 220 })).toBe(true);
    expect(admiteAdicionales(product)).toBe(false);
    const valido = [pote, palito, vasito];
    expect(quitarAdicionalesSueltos(valido)).toBe(valido);
    expect(quitarAdicionalesSueltos([palito, vasito])).toEqual([palito]);
    expect(quitarAdicionalesSueltos([vasito])).toEqual([]);
  });

  it("never goes over the stock of the product", () => {
    const carrito = sumarLineas([buildCartItem(product, 8, [])], [buildCartItem(product, 5, [])]);

    expect(carrito[0].quantity).toBe(10);
    expect(sumarLineas([], [buildCartItem({ ...product, stockEnvases: 0 }, 1, [])])).toEqual([]);
  });

  it("splits the add-ons of carts saved by earlier versions without changing the total", () => {
    const viejo = { id: "1::1", product, quantity: 2, sabores: [], adicionales: [extra], unitPrice: 2750 } as CartItem;
    const lineas = separarAdicionales([viejo, { ...viejo, id: "1::", adicionales: [], unitPrice: 2500 } as CartItem]);

    expect(lineas).toEqual([{ ...buildCartItem(product, 4, []) }, buildAdicionalItem(extra, 2)]);
    expect(separarAdicionales(lineas)).toEqual(lineas);
  });
});
