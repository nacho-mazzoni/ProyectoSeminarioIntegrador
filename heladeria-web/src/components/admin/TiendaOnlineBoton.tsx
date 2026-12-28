"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Globe } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useTiendaOnline } from "@/hooks/use-tienda-online";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";

/**
 * "Web abierta / Web cerrada": the store opens and closes with the till; this shows it and pauses or resumes it during
 * a shift, with confirmation. With the till closed it only sends to open it. `sobreOscuro` for the cashier's bar.
 */
export function TiendaOnlineBoton({ sobreOscuro = false }: { sobreOscuro?: boolean }) {
  const qc = useQueryClient();
  const { cerrada, desde, cargando } = useTiendaOnline();
  // What the dialog is going to do, fixed when it opens: a refresh in between must not flip it.
  const [abrir, setAbrir] = useState(false);
  const [confirmar, setConfirmar] = useState(false);

  const { data: turno } = useQuery({ queryKey: ["turno-actual"], queryFn: api.caja.turnoActual, enabled: confirmar && abrir });
  const faltaCaja = abrir && turno === null;

  const cambiar = useMutation({
    mutationFn: (abierta: boolean) => api.tienda.cambiar(abierta),
    onSuccess: async (estado) => {
      // A refresh already on its way would bring back the previous state.
      await qc.cancelQueries({ queryKey: ["tienda-online"] });
      qc.setQueryData(["tienda-online"], estado);
      setConfirmar(false);
      toast.success(estado.abierta ? "Tienda online abierta: ya pueden entrar pedidos" : "Tienda online cerrada: no entran pedidos nuevos");
    },
    onError: (e) => toast.error(e instanceof Error ? e.message : "No se pudo cambiar la tienda online"),
  });

  if (cargando) return null;

  const texto = cerrada ? "Web cerrada" : "Web abierta";
  const cuando = desde
    ? ` desde el ${new Date(desde).toLocaleString("es-AR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" })}`
    : "";

  return (
    <>
      <Button
        type="button"
        size="sm"
        variant="ghost"
        className={cn(
          "h-8 gap-1.5",
          cerrada
            ? "bg-dorado text-chocolate hover:bg-dorado/80 hover:text-chocolate"
            : sobreOscuro && "text-primary-foreground/80 hover:bg-primary-foreground/10 hover:text-primary-foreground",
        )}
        title={`${texto}${cuando}. Tocá para ${cerrada ? "abrirla" : "cerrarla"}.`}
        onClick={() => { setAbrir(cerrada); setConfirmar(true); }}
      >
        <Globe className="size-4" aria-hidden="true" />
        <span><span className="max-sm:sr-only">Web </span>{cerrada ? "cerrada" : "abierta"}</span>
      </Button>
      <AlertDialog open={confirmar} onOpenChange={setConfirmar}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{faltaCaja ? "La caja está cerrada" : abrir ? "¿Abrir la tienda online?" : "¿Cerrar la tienda online?"}</AlertDialogTitle>
            <AlertDialogDescription>
              {faltaCaja
                ? "La tienda online se abre sola al abrir la caja."
                : abrir
                ? "Los clientes van a poder hacer pedidos desde la web."
                : "No van a entrar pedidos nuevos hasta que la vuelvas a abrir. La caja sigue abierta y los pedidos ya hechos siguen su curso."}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Volver</AlertDialogCancel>
            {faltaCaja ? (
              <AlertDialogAction asChild>
                <Link href="/admin/caja">Ir a la caja</Link>
              </AlertDialogAction>
            ) : (
              <AlertDialogAction
                disabled={cambiar.isPending}
                onClick={(e) => {
                  e.preventDefault();
                  cambiar.mutate(abrir);
                }}
              >
                {abrir ? "Abrir tienda" : "Cerrar tienda"}
              </AlertDialogAction>
            )}
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
