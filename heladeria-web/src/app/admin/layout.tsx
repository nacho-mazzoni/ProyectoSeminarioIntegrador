"use client";

import { useEffect, useState, type ReactNode } from "react";
import { AdminGate } from "@/components/admin/AdminGate";
import { AdminSidebar } from "@/components/admin/AdminSidebar";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { CajeroBar } from "@/components/admin/CajeroBar";
import { CommandPalette } from "@/components/admin/CommandPalette";
import { AvisosProvider } from "@/components/admin/avisos/AvisosProvider";
import { AvisoPedidos } from "@/components/admin/avisos/AvisoPedidos";
import { useAuth } from "@/context/auth-context";
import { cn } from "@/lib/utils";
import { Sheet, SheetContent, SheetTitle } from "@/components/ui/sheet";

const CLAVE_MENU = "rumba-habana-menu-colapsado";

export default function AdminLayout({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [colapsada, setColapsada] = useState(false);
  const [paletaOpen, setPaletaOpen] = useState(false);
  const esCajero = user?.rol === "CAJERO";

  // Superficie "backoffice": otra densidad que la tienda (ver globals.css). En <body> para que
  // también alcance a los diálogos y paneles.
  useEffect(() => {
    document.body.dataset.surface = "backoffice";
    return () => { delete document.body.dataset.surface; };
  }, []);

  useEffect(() => {
    try {
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setColapsada(localStorage.getItem(CLAVE_MENU) === "1");
    } catch { /* ignore */ }
  }, []);

  const alternar = () =>
    setColapsada((prev) => {
      try { localStorage.setItem(CLAVE_MENU, prev ? "0" : "1"); } catch { /* ignore */ }
      return !prev;
    });

  // Ctrl K / Cmd K abre la búsqueda en todo el panel.
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        setPaletaOpen((open) => !open);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  return (
    <AdminGate>
      <AvisosProvider>
        {esCajero ? (
          <div className="flex min-h-dvh flex-col bg-background">
            <CajeroBar onBuscar={() => setPaletaOpen(true)} />
            <AvisoPedidos className="sticky top-26 lg:top-14" />
            <main className="flex-1 p-3 sm:p-4">{children}</main>
          </div>
        ) : (
          <div className="flex min-h-dvh">
            <div className={cn("hidden shrink-0 transition-[width] duration-150 lg:flex", colapsada ? "lg:w-16" : "lg:w-60")}>
              <div className={cn("fixed left-0 top-0 z-30 h-full transition-[width] duration-150", colapsada ? "w-16" : "w-60")}>
                <AdminSidebar colapsada={colapsada} onAlternar={alternar} />
              </div>
            </div>

            <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
              <SheetContent side="left" className="w-64 p-0">
                <SheetTitle className="sr-only">Menú del panel</SheetTitle>
                <AdminSidebar onClose={() => setMobileOpen(false)} />
              </SheetContent>
            </Sheet>

            <div className="flex min-w-0 flex-1 flex-col">
              <AdminHeader onMenuClick={() => setMobileOpen(true)} onBuscar={() => setPaletaOpen(true)} />
              <AvisoPedidos className="sticky top-12" />
              <main className="flex-1 bg-background p-3 sm:p-4 lg:p-5">{children}</main>
            </div>
          </div>
        )}
        <CommandPalette open={paletaOpen} onOpenChange={setPaletaOpen} />
      </AvisosProvider>
    </AdminGate>
  );
}
