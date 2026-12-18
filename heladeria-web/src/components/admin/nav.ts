import {
  BadgePercent,
  Droplets,
  FileText,
  Clock,
  IceCream,
  LayoutDashboard,
  Package,
  Sparkles,
  Store,
  Tags,
  Truck,
  Users,
  Wallet,
  type LucideIcon,
} from "lucide-react";

export interface AdminLink {
  href: string;
  label: string;
  icon: LucideIcon;
  /** Palabras extra que encuentra la barra de comandos. */
  keywords?: string;
}

export const ADMIN_LINKS: AdminLink[] = [
  { href: "/admin", label: "Dashboard", icon: LayoutDashboard, keywords: "inicio resumen estadisticas" },
  { href: "/admin/mostrador", label: "Mostrador", icon: Store, keywords: "venta pos cobrar ticket" },
  { href: "/admin/caja", label: "Caja", icon: Wallet, keywords: "arqueo turno efectivo cierre" },
  { href: "/admin/pedidos", label: "Pedidos", icon: Package, keywords: "online ordenes" },
  { href: "/admin/facturas", label: "Facturas", icon: FileText, keywords: "arca afip cae comprobantes nota de credito" },
  { href: "/admin/productos", label: "Productos", icon: IceCream, keywords: "precios stock" },
  { href: "/admin/sabores", label: "Sabores", icon: Droplets, keywords: "gustos baldes stock produccion" },
  { href: "/admin/adicionales", label: "Adicionales", icon: Sparkles, keywords: "extras toppings" },
  { href: "/admin/categorias", label: "Categorías", icon: Tags },
  { href: "/admin/zonas", label: "Zonas de envío", icon: Truck, keywords: "delivery" },
  { href: "/admin/promociones", label: "Promociones", icon: BadgePercent, keywords: "descuentos cupones" },
  { href: "/admin/personal", label: "Personal", icon: Clock, keywords: "horas fichaje jornadas turnos empleados" },
  { href: "/admin/usuarios", label: "Usuarios", icon: Users, keywords: "cajeros roles" },
];

/** El cajero ve el mostrador, la caja y los pedidos. */
export const CAJERO_LINKS = ["/admin/mostrador", "/admin/caja", "/admin/pedidos"];

export function linksPara(rol?: string): AdminLink[] {
  return rol === "CAJERO" ? ADMIN_LINKS.filter((l) => CAJERO_LINKS.includes(l.href)) : ADMIN_LINKS;
}

export function esActivo(href: string, pathname: string): boolean {
  return href === "/admin" ? pathname === "/admin" : pathname === href || pathname.startsWith(`${href}/`);
}
