"use client";

import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import { Navbar } from "@/components/layout/Navbar";
import { TiendaCerradaAviso } from "@/components/layout/TiendaCerradaAviso";
import { Footer } from "@/components/layout/Footer";
import { useVaciarCarritoPagado } from "@/hooks/use-vaciar-carrito-pagado";

export function PublicChrome({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  useVaciarCarritoPagado();
  const isAdmin = pathname === "/admin" || pathname.startsWith("/admin/");

  return <>{!isAdmin && <TiendaCerradaAviso />}{!isAdmin && <Navbar />}<main className="flex-1">{children}</main>{!isAdmin && <Footer />}</>;
}
