"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { LogOut, Search } from "lucide-react";
import { useAuth } from "@/context/auth-context";
import { cn, staffHome } from "@/lib/utils";
import { Logo } from "@/components/brand/Logo";
import { Button } from "@/components/ui/button";
import { esActivo, linksPara } from "@/components/admin/nav";
import { ContadorPedidos } from "@/components/admin/avisos/AvisoPedidos";
import { JornadaBoton } from "@/components/admin/JornadaBoton";
import { TiendaOnlineBoton } from "@/components/admin/TiendaOnlineBoton";

/** Barra superior del cajero: sin menú lateral, todo el ancho para el mostrador. */
export function CajeroBar({ onBuscar }: { onBuscar?: () => void }) {
  const pathname = usePathname();
  const router = useRouter();
  const { user, logout } = useAuth();
  const [hora, setHora] = useState("");

  useEffect(() => {
    const actualizar = () => setHora(new Date().toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" }));
    actualizar();
    const id = setInterval(actualizar, 15_000);
    return () => clearInterval(id);
  }, []);

  return (
    <header className="sticky top-0 z-30 flex h-14 items-center gap-3 bg-primary px-3 max-lg:h-26 max-lg:flex-wrap max-lg:content-center max-lg:gap-y-1 text-primary-foreground sm:px-4">
      <Link href={staffHome(user?.rol)} aria-label="Rumba Habana, ir al mostrador" className="shrink-0 rounded-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground/60">
        <Logo variante="isotipo" tamano="sm" sobreOscuro alt="" />
      </Link>
      <nav aria-label="Secciones" className="flex items-center gap-1">
        {linksPara(user?.rol).map((l) => {
          const activo = esActivo(l.href, pathname);
          return (
            <Link
              key={l.href}
              href={l.href}
              aria-current={activo ? "page" : undefined}
              className={cn(
                "flex h-9 items-center gap-2 rounded-md px-3 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground/60",
                activo ? "bg-primary-foreground/15" : "text-primary-foreground/70 hover:bg-primary-foreground/10 hover:text-primary-foreground",
              )}
            >
              <l.icon className="size-4" />
              <span className="max-sm:sr-only">{l.label}</span>
              {l.href === "/admin/pedidos" && <ContadorPedidos />}
            </Link>
          );
        })}
      </nav>
      <div className="ml-auto flex items-center gap-2 text-sm max-lg:w-full max-lg:justify-between max-sm:gap-1">
        {onBuscar && (
          <Button type="button" variant="ghost" size="icon" className="text-primary-foreground/70 hover:bg-primary-foreground/10 hover:text-primary-foreground" onClick={onBuscar} aria-label="Buscar o ir a… (Ctrl K)">
            <Search className="size-4" />
          </Button>
        )}
        <TiendaOnlineBoton sobreOscuro />
        <JornadaBoton sobreOscuro />
        <span className="hidden tabular-nums text-primary-foreground/70 sm:inline" aria-label="Hora">{hora}</span>
        <span className="hidden max-w-44 truncate text-primary-foreground/70 md:inline">{user?.email}</span>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          className="text-primary-foreground/70 hover:bg-primary-foreground/10 hover:text-primary-foreground"
          onClick={() => { logout(); router.push("/"); }}
        >
          <LogOut className="size-4" />
          <span className="max-sm:sr-only">Salir</span>
        </Button>
      </div>
    </header>
  );
}
