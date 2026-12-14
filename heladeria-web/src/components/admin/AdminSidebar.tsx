"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { ArrowLeft, LogOut, PanelLeftClose, PanelLeftOpen, X } from "lucide-react";
import { useAuth } from "@/context/auth-context";
import { cn, staffHome } from "@/lib/utils";
import { Logo } from "@/components/brand/Logo";
import { Button } from "@/components/ui/button";
import { ScrollArea } from "@/components/ui/scroll-area";
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from "@/components/ui/tooltip";
import { esActivo, linksPara } from "@/components/admin/nav";
import { ContadorPedidos } from "@/components/admin/avisos/AvisoPedidos";

interface AdminSidebarProps {
  /** Cierra el panel (versión móvil). */
  onClose?: () => void;
  /** Solo íconos (escritorio). */
  colapsada?: boolean;
  onAlternar?: () => void;
}

/** Menú lateral: 240 px o 64 px con solo íconos y tooltip. En móvil se abre como panel. */
export function AdminSidebar({ onClose, colapsada = false, onAlternar }: AdminSidebarProps) {
  const pathname = usePathname();
  const { user, logout } = useAuth();
  const router = useRouter();
  const links = linksPara(user?.rol);

  const itemBase = "flex items-center gap-3 rounded-md text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground/60";
  const tono = (activo: boolean) =>
    activo ? "bg-primary-foreground/15 text-primary-foreground" : "text-primary-foreground/70 hover:bg-primary-foreground/10 hover:text-primary-foreground";

  const conTooltip = (etiqueta: string, nodo: React.ReactNode) =>
    colapsada ? (
      <Tooltip>
        <TooltipTrigger asChild>{nodo}</TooltipTrigger>
        <TooltipContent side="right">{etiqueta}</TooltipContent>
      </Tooltip>
    ) : nodo;

  return (
    <TooltipProvider delayDuration={150}>
      <aside className="flex h-full flex-col bg-primary text-primary-foreground" aria-label="Menú del panel">
        <div className={cn("flex h-14 items-center", colapsada ? "justify-center px-2" : "justify-between px-4")}>
          <Link href={staffHome(user?.rol)} aria-label="Rumba Habana, ir al inicio" className="rounded-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground/60">
            {colapsada ? <Logo variante="isotipo" tamano="sm" sobreOscuro alt="" /> : <Logo tamano="sm" sobreOscuro alt="" />}
          </Link>
          {onClose && (
            <Button variant="ghost" size="icon" className="text-primary-foreground/70 hover:bg-primary-foreground/10 hover:text-primary-foreground" onClick={onClose} aria-label="Cerrar menú">
              <X className="size-5" />
            </Button>
          )}
        </div>

        <ScrollArea className="flex-1 px-2 py-2">
          <nav className="flex flex-col gap-0.5">
            {links.map((link) => {
              const activo = esActivo(link.href, pathname);
              return (
                <div key={link.href}>
                  {conTooltip(
                    link.label,
                    <Link
                      href={link.href}
                      onClick={onClose}
                      aria-current={activo ? "page" : undefined}
                      aria-label={colapsada ? link.label : undefined}
                      className={cn(itemBase, tono(activo), "relative", colapsada ? "h-10 justify-center" : "px-3 py-2")}
                    >
                      <link.icon className="size-[1.125rem] shrink-0" />
                      {!colapsada && link.label}
                      {link.href === "/admin/pedidos" && (
                        <ContadorPedidos className={colapsada ? "absolute right-1 top-1 min-w-4 px-1 text-[0.625rem]" : "ml-auto"} />
                      )}
                    </Link>,
                  )}
                </div>
              );
            })}
          </nav>
        </ScrollArea>

        <div className="space-y-0.5 border-t border-primary-foreground/15 p-2">
          {conTooltip(
            "Volver a la tienda",
            <Link href="/" aria-label={colapsada ? "Volver a la tienda" : undefined} className={cn(itemBase, tono(false), colapsada ? "h-10 justify-center" : "px-3 py-2")}>
              <ArrowLeft className="size-[1.125rem] shrink-0" />
              {!colapsada && "Volver a la tienda"}
            </Link>,
          )}
          {conTooltip(
            "Cerrar sesión",
            <button
              type="button"
              aria-label={colapsada ? "Cerrar sesión" : undefined}
              onClick={() => { logout(); router.push("/"); }}
              className={cn(itemBase, tono(false), "w-full", colapsada ? "h-10 justify-center" : "px-3 py-2")}
            >
              <LogOut className="size-[1.125rem] shrink-0" />
              {!colapsada && "Cerrar sesión"}
            </button>,
          )}
          {onAlternar && (
            <button
              type="button"
              onClick={onAlternar}
              aria-label={colapsada ? "Expandir menú" : "Contraer menú"}
              aria-pressed={colapsada}
              className={cn(itemBase, tono(false), "hidden w-full lg:flex", colapsada ? "h-10 justify-center" : "px-3 py-2")}
            >
              {colapsada ? <PanelLeftOpen className="size-[1.125rem]" /> : <PanelLeftClose className="size-[1.125rem]" />}
              {!colapsada && "Contraer menú"}
            </button>
          )}
        </div>
      </aside>
    </TooltipProvider>
  );
}
