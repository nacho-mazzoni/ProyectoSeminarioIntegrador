import type { CartItem, ProductoResponse, SaborResponse, AdicionalResponse } from "@/lib/types";

export function formatPrice(value: number): string {
  return new Intl.NumberFormat("es-AR", {
    style: "currency",
    currency: "ARS",
    minimumFractionDigits: 2,
  }).format(value);
}

/** An add-on and how many of it. */
export interface AdicionalElegido {
  adicional: AdicionalResponse;
  cantidad: number;
}

export function computeUnitPrice(product: ProductoResponse, saboresCount?: number): number {
  let price = product.precioBase;
  if (product.maxBochas && product.precioPorBocha && saboresCount && saboresCount > 1) {
    price += product.precioPorBocha * (saboresCount - 1);
  }
  return price;
}

export function lineTotal(item: CartItem): number {
  return item.unitPrice * item.quantity;
}

export function totalAdicionales(elegidos: AdicionalElegido[]): number {
  return elegidos.reduce((sum, e) => sum + e.adicional.precioExtra * e.cantidad, 0);
}

export function buildCartItem(product: ProductoResponse, quantity: number, sabores: SaborResponse[]): CartItem {
  const saboresKey = sabores.map((s) => s.idSabor).sort().join("-");
  return {
    // The last ":" is kept so the lines of carts saved by earlier versions still match.
    id: `${product.idProducto}:${saboresKey}:`,
    product,
    quantity,
    sabores,
    unitPrice: computeUnitPrice(product, sabores.length),
  };
}

/** An add-on is a line of its own: its quantity does not depend on any product. */
export function buildAdicionalItem(adicional: AdicionalResponse, quantity: number): CartItem {
  return {
    id: `adicional:${adicional.idAdicional}`,
    product: null,
    adicional,
    quantity,
    sabores: [],
    unitPrice: adicional.precioExtra,
  };
}

/** Potes, cones and cups: the products with loose ice cream (same rule as ArmadoPedido). */
export function admiteAdicionales(product: ProductoResponse): boolean {
  return product.gramosPorUnidad != null || product.gramosPorBocha != null;
}

export const AVISO_ADICIONALES = "Los adicionales van con un pote, un cucurucho o un vasito";

export function puedeLlevarAdicionales(items: CartItem[]): boolean {
  return items.some((i) => i.product && admiteAdicionales(i.product));
}

/** Add-ons are never sold alone: they leave with the last product that takes them. Same array when nothing changes. */
export function quitarAdicionalesSueltos(items: CartItem[]): CartItem[] {
  if (puedeLlevarAdicionales(items) || !items.some((i) => i.adicional)) return items;
  return items.filter((i) => !i.adicional);
}

export function nombreLinea(item: CartItem): string {
  return item.product?.nombre ?? item.adicional?.nombre ?? "";
}

const MAX_ADICIONAL = 99;

/** Most units a line can have: the stock of its product; add-ons have no stock. */
export function maximoLinea(item: CartItem): number {
  return item.product ? item.product.stockEnvases : MAX_ADICIONAL;
}

/** Adds the lines to the cart, joining the ones that are the same and never going over the maximum. */
export function sumarLineas(items: CartItem[], nuevas: CartItem[]): CartItem[] {
  const resultado = [...items];
  for (const nueva of nuevas) {
    const i = resultado.findIndex((r) => r.id === nueva.id);
    const quantity = Math.min(maximoLinea(nueva), (i >= 0 ? resultado[i].quantity : 0) + nueva.quantity);
    if (quantity <= 0) continue;
    if (i >= 0) resultado[i] = { ...resultado[i], quantity };
    else resultado.push({ ...nueva, quantity });
  }
  return resultado;
}

/** Carts saved when add-ons hung from a product (one of each per unit): moves them to their own lines. */
export function separarAdicionales(guardados: (CartItem & { adicionales?: AdicionalResponse[] })[]): CartItem[] {
  return guardados.reduce<CartItem[]>((lineas, { adicionales = [], ...item }) => {
    if (adicionales.length === 0) return sumarLineas(lineas, [item]);
    const extras = adicionales.reduce((sum, a) => sum + a.precioExtra, 0);
    return sumarLineas(lineas, [
      { ...item, id: item.id.slice(0, item.id.lastIndexOf(":") + 1), unitPrice: item.unitPrice - extras },
      ...adicionales.map((a) => buildAdicionalItem(a, item.quantity)),
    ]);
  }, []);
}
