"use client";

import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Clock } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { formatearMinutos, minutosDesde } from "@/lib/jornadas-utils";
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
import { cn } from "@/lib/utils";

const hora = (iso: string) => new Date(iso).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" });

/**
 * "Empezar turno / Terminar turno": the person's clock-in and clock-out with the server's time.
 * Ending asks for confirmation (a slip would cut the day short). `sobreOscuro` for the cashier's bar.
 */
export function JornadaBoton({ sobreOscuro = false }: { sobreOscuro?: boolean }) {
  const { isReady, isAuthenticated } = useAuth();
  const qc = useQueryClient();
  const [confirmar, setConfirmar] = useState(false);
  const [, setTick] = useState(0);

  const { data: jornada, isLoading } = useQuery({
    queryKey: ["jornada-actual"],
    queryFn: api.jornadas.actual,
    enabled: isReady && isAuthenticated,
    staleTime: 60_000,
    refetchInterval: 5 * 60_000,
  });

  // The counter moves every minute while the period is open.
  useEffect(() => {
    if (!jornada) return;
    const id = setInterval(() => setTick((t) => t + 1), 60_000);
    return () => clearInterval(id);
  }, [jornada]);

  const marcar = useMutation({
    mutationFn: (accion: "entrada" | "salida") => (accion === "entrada" ? api.jornadas.entrada() : api.jornadas.salida()),
    onSuccess: (r, accion) => {
      setConfirmar(false);
      qc.setQueryData(["jornada-actual"], accion === "entrada" ? r : null);
      qc.invalidateQueries({ queryKey: ["jornadas"] });
      toast.success(accion === "entrada" ? `Turno empezado a las ${hora(r.entrada)}` : `Turno terminado · ${formatearMinutos(r.minutos)}`);
    },
    onError: (e) => {
      toast.error(e instanceof Error ? e.message : "No se pudo marcar");
      qc.invalidateQueries({ queryKey: ["jornada-actual"] });
    },
  });

  if (isLoading) return null;

  const estilo = sobreOscuro
    ? "text-primary-foreground/80 hover:bg-primary-foreground/10 hover:text-primary-foreground"
    : "";

  if (!jornada) {
    return (
      <Button
        type="button"
        size="sm"
        variant={sobreOscuro ? "ghost" : "outline"}
        className={cn("h-8 gap-1.5", sobreOscuro && "border border-primary-foreground/40", estilo)}
        loading={marcar.isPending}
        onClick={() => marcar.mutate("entrada")}
      >
        <Clock className="size-4" aria-hidden="true" />
        Empezar turno
      </Button>
    );
  }

  const minutos = minutosDesde(jornada.entrada);
  return (
    <>
      <Button
        type="button"
        size="sm"
        variant="ghost"
        className={cn("h-8 gap-1.5", estilo)}
        onClick={() => setConfirmar(true)}
        title={`En turno desde las ${hora(jornada.entrada)}`}
      >
        <span className="size-2 rounded-full bg-pistacho" aria-hidden="true" />
        <span className="tabular-nums max-md:sr-only">En turno · {formatearMinutos(minutos)}</span>
        <span className="md:sr-only">Turno</span>
      </Button>
      <AlertDialog open={confirmar} onOpenChange={setConfirmar}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>¿Terminar tu turno?</AlertDialogTitle>
            <AlertDialogDescription>
              Empezaste a las {hora(jornada.entrada)} · llevás {formatearMinutos(minutos)}. La salida queda con la hora de ahora.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>Seguir trabajando</AlertDialogCancel>
            <AlertDialogAction
              disabled={marcar.isPending}
              onClick={(e) => {
                e.preventDefault();
                marcar.mutate("salida");
              }}
            >
              Terminar turno
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}
