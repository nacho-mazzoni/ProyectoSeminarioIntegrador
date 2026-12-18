import { computeUnitPrice } from "@/lib/cart-utils";
import type {
  AdicionalResponse,
  CartItem,
  CategoriaResponse,
  MetodoPagoMostrador,
  ProductoResponse,
  SaborResponse,
  ReceptorRequest,
  VentaMostradorRequest,
} from "@/lib/types";

/** Labels for every payment method the API can return (online and counter). */
export const METODO_PAGO_LABELS: Record<string, string> = {
  efectivo: "Efectivo",
  mercado_pago: "Mercado Pago",
  debito: "Débito",
  credito: "Crédito",
  transferencia: "Transferencia",
};

export function metodoPagoLabel(metodo?: string | null): string {
  if (!metodo) return "—";
  return METODO_PAGO_LABELS[metodo] ?? metodo;
}

export const METODOS_MOSTRADOR: MetodoPagoMostrador[] = ["efectivo", "debito", "credito", "transferencia"];

/** Name shown when an order has no registered customer (counter sale). */
export const CONSUMIDOR_FINAL = "Consumidor final";

/**
 * Counter sales never carry flavours (the customer picks them after paying). Only cones and
 * cups need a choice at the register: how many scoops, which sets the price.
 */
export function necesitaElegirBochas(product: ProductoResponse): boolean {
  return (product.maxBochas ?? 0) > 0;
}

export function maxBochasPermitidas(product: ProductoResponse): number {
  return Math.max(0, product.maxBochas ?? 0);
}

/** Scoops of the ticket line (1 for products without scoops). */
export function etiquetaBochas(bochas: number | null | undefined): string | null {
  if (!bochas) return null;
  return `${bochas} ${bochas === 1 ? "bocha" : "bochas"}`;
}

/** Counter ticket line: no flavours, scoops only. Same price rule as the API. */
export function buildItemMostrador(
  product: ProductoResponse,
  quantity: number,
  bochas: number | undefined,
  adicionales: AdicionalResponse[],
): CartItem {
  const adicKey = adicionales.map((a) => a.idAdicional).sort().join("-");
  return {
    id: `${product.idProducto}:b${bochas ?? 0}:${adicKey}`,
    product,
    quantity,
    sabores: [],
    adicionales,
    bochas,
    unitPrice: computeUnitPrice(product, adicionales, bochas),
  };
}

/** Flavours offered for a product: its own list, or every flavour when it has none. */
export function saboresDelProducto(product: ProductoResponse, todos: SaborResponse[]): SaborResponse[] {
  const base = product.sabores && product.sabores.length > 0 ? product.sabores : todos;
  return base.filter((s) => s.disponible);
}

export interface GrupoCategoria {
  categoria: CategoriaResponse
  productos: ProductoResponse[]
}

/** Active products grouped by category, both sorted by name. */
export function agruparPorCategoria(productos: ProductoResponse[]): GrupoCategoria[] {
  const grupos = new Map<number, GrupoCategoria>();
  for (const p of productos) {
    if (!p.activo) continue;
    const grupo = grupos.get(p.categoria.idCategoria) ?? { categoria: p.categoria, productos: [] };
    grupo.productos.push(p);
    grupos.set(p.categoria.idCategoria, grupo);
  }
  const porNombre = (a: string, b: string) => a.localeCompare(b, "es");
  return [...grupos.values()]
    .map((g) => ({ ...g, productos: [...g.productos].sort((a, b) => porNombre(a.nombre, b.nombre)) }))
    .sort((a, b) => porNombre(a.categoria.nombre, b.categoria.nombre));
}

/** Units of a product already in the ticket (all its configurations). */
export function unidadesEnTicket(items: CartItem[], idProducto: number): number {
  return items
    .filter((i) => i.product.idProducto === idProducto)
    .reduce((sum, i) => sum + i.quantity, 0);
}

const redondear = (n: number) => Math.round(n * 100) / 100;

export function totalTicket(items: CartItem[]): number {
  return redondear(items.reduce((sum, i) => sum + i.unitPrice * i.quantity, 0));
}

/** Change to give back, or null when the cash received does not cover the total. */
export function calcularVuelto(total: number, recibido: number): number | null {
  if (!Number.isFinite(recibido)) return null;
  const vuelto = redondear(recibido - total);
  return vuelto < 0 ? null : vuelto;
}

const BILLETES = [1000, 2000, 5000, 10000, 20000];

/**
 * Quick cash amounts for the payment dialog: the exact total, then the total rounded up to
 * common notes (no duplicates, ascending, at most `max` values).
 */
export function montosSugeridos(total: number, max = 4): number[] {
  if (total <= 0) return [];
  const sugeridos = new Set<number>([redondear(total)]);
  for (const billete of BILLETES) {
    const monto = Math.ceil(total / billete) * billete;
    if (monto > total) sugeridos.add(monto);
  }
  return [...sugeridos].sort((a, b) => a - b).slice(0, max);
}

/** Ticket lines -> API request. Prices are not sent: the API computes them. */
export function toVentaRequest(
  items: CartItem[],
  metodoPago: MetodoPagoMostrador,
  facturar: boolean,
  montoRecibido?: number,
  receptor?: ReceptorRequest,
): VentaMostradorRequest {
  return {
    metodoPago,
    facturar,
    ...(facturar && receptor ? { receptor } : {}),
    ...(metodoPago === "efectivo" && montoRecibido !== undefined ? { montoRecibido: redondear(montoRecibido) } : {}),
    detalles: items.map((i) => ({
      idProducto: i.product.idProducto,
      cantidad: i.quantity,
      ...(i.bochas ? { cantidadBochas: i.bochas } : {}),
      idsAdicional: i.adicionales.map((a) => a.idAdicional),
    })),
  };
}
