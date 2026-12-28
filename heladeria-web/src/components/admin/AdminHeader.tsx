"use client";

import { usePathname } from "next/navigation";
import { Menu, Search } from "lucide-react";
import { useAuth } from "@/context/auth-context";
import { ADMIN_LINKS, esActivo } from "@/components/admin/nav";
import { Button } from "@/components/ui/button";
import { JornadaBoton } from "@/components/admin/JornadaBoton";
import { TiendaOnlineBoton } from "@/components/admin/TiendaOnlineBoton";

interface AdminHeaderProps {
  onMenuClick?: () => void;
  onBuscar?: () => void;
}

/** Barra superior compacta: sección actual, búsqueda rápida (Ctrl K) y usuario. */
export function AdminHeader({ onMenuClick, onBuscar }: AdminHeaderProps) {
  const pathname = usePathname();
  const { user } = useAuth();
  const titulo = ADMIN_LINKS.find((l) => esActivo(l.href, pathname))?.label ?? "Panel";

  return (
    <header className="sticky top-0 z-20 flex h-12 items-center justify-between gap-3 border-b border-border bg-card px-3 sm:px-4">
      <div className="flex min-w-0 items-center gap-2">
        {onMenuClick && (
          <Button variant="ghost" size="icon" className="lg:hidden" onClick={onMenuClick} aria-label="Abrir menú">
            <Menu className="size-5" />
          </Button>
        )}
        <h1 className="truncate text-base font-semibold max-sm:sr-only">{titulo}</h1>
      </div>
      <div className="flex items-center gap-2">
        {onBuscar && (
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="h-8 gap-2 px-2.5 text-muted-foreground"
            onClick={onBuscar}
            aria-label="Buscar o ir a… (Ctrl K)"
          >
            <Search className="size-3.5" />
            <span className="hidden sm:inline">Buscar o ir a…</span>
            <kbd className="hidden rounded bg-secondary px-1.5 text-[0.65rem] font-semibold sm:inline">Ctrl K</kbd>
          </Button>
        )}
        <TiendaOnlineBoton />
        <JornadaBoton />
        <div className="flex items-center gap-2 text-sm">
          <span className="hidden rounded bg-secondary px-1.5 py-0.5 text-xs font-semibold sm:inline">{user?.rol === "CAJERO" ? "Cajero" : "Admin"}</span>
          <span className="hidden max-w-48 truncate text-muted-foreground md:block">{user?.email}</span>
        </div>
      </div>
    </header>
  );
}
