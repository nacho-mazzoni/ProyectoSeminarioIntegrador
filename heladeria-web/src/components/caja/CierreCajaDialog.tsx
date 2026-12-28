"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, Loader2 } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { formatPrice } from "@/lib/cart-utils";
import { calcularDiferencia } from "@/lib/caja-utils";
import type { TurnoCajaResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { ContadorEfectivo } from "@/components/caja/ContadorEfectivo";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";

interface CierreCajaDialogProps {
  open: boolean;
  turno: TurnoCajaResponse;
  onClose: () => void;
  onCerrado: (turno: TurnoCajaResponse) => void;
}

/** Closing with count: expected vs counted, the difference in colour, notes required when it does not match. */
export function CierreCajaDialog({ open, turno, onClose, onCerrado }: CierreCajaDialogProps) {
  return (
    <Dialog open={open} onOpenChange={(o) => !o && onClose()}>
      {open && <Cuerpo turno={turno} onCerrado={onCerrado} />}
    </Dialog>
  );
}

function Cuerpo({ turno, onCerrado }: Pick<CierreCajaDialogProps, "turno" | "onCerrado">) {
  const queryClient = useQueryClient();
  const [contado, setContado] = useState<number | null>(null);
  const [notas, setNotas] = useState("");

  const diferencia = contado === null ? null : calcularDiferencia(contado, turno.efectivoEsperado);
  const necesitaNotas = diferencia !== null && diferencia.estado !== "cuadra";
  const puedeCerrar = contado !== null && (!necesitaNotas || notas.trim() !== "");

  const cerrar = useMutation({
    mutationFn: () => api.caja.cerrar(contado!, notas.trim() || undefined),
    onSuccess: (cerrado) => {
      queryClient.setQueryData(["turno-actual"], null);
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
      queryClient.invalidateQueries({ queryKey: ["caja-turnos"] });
      queryClient.invalidateQueries({ queryKey: ["tienda-online"] });
      toast.success("Caja y tienda online cerradas");
      onCerrado(cerrado);
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo cerrar la caja");
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
    },
  });

  const enviar = (e: React.FormEvent) => {
    e.preventDefault();
    if (puedeCerrar && !cerrar.isPending) cerrar.mutate();
  };

  return (
    <DialogContent className="max-h-[92dvh] max-w-lg overflow-y-auto rounded-xl bg-card">
      <form onSubmit={enviar} className="space-y-4">
        <DialogHeader>
          <DialogTitle>Cerrar caja</DialogTitle>
          <DialogDescription>Contá el efectivo que hay ahora en la caja. También se cierra la tienda online, hasta que se vuelva a abrir la caja.</DialogDescription>
        </DialogHeader>

        {turno.gustosPendientes > 0 && (
          <p className="flex items-start gap-2 rounded-lg bg-dorado/30 px-3 py-2 text-sm">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>
              Quedan {turno.gustosPendientes} {turno.gustosPendientes === 1 ? "venta" : "ventas"} con los gustos sin cargar.{" "}
              <Link href="/admin/mostrador" className="font-semibold underline">Cargarlos</Link>. No bloquea el cierre.
            </span>
          </p>
        )}

        <ContadorEfectivo onChange={setContado} />

        <dl className="space-y-1.5 rounded-lg bg-secondary/50 p-3 text-sm">
          <Fila etiqueta="Esperado en caja" valor={formatPrice(turno.efectivoEsperado)} detalle={`${formatPrice(turno.fondoInicial)} + ${formatPrice(turno.ventasEfectivo)} − ${formatPrice(turno.totalRetiros)}`} />
          <Fila etiqueta="Contado" valor={contado === null ? "—" : formatPrice(contado)} />
          <div
            className={cn(
              "flex items-baseline justify-between rounded-md px-3 py-2 font-semibold",
              diferencia === null && "bg-card text-muted-foreground",
              diferencia?.estado === "cuadra" && "bg-pistacho text-chocolate",
              diferencia && diferencia.estado !== "cuadra" && "bg-terracota text-crema",
            )}
            aria-live="polite"
          >
            <span>{diferencia?.estado === "cuadra" ? "Cuadra" : diferencia?.estado === "sobra" ? "Sobra" : diferencia?.estado === "falta" ? "Falta" : "Diferencia"}</span>
            <span className="text-2xl tabular-nums">
              {diferencia === null ? "—" : formatPrice(Math.abs(diferencia.monto))}
            </span>
          </div>
        </dl>

        {necesitaNotas && (
          <div className="space-y-1.5">
            <Label htmlFor="notas-cierre">Explicá la diferencia (obligatorio)</Label>
            <Textarea id="notas-cierre" value={notas} maxLength={500} onChange={(e) => setNotas(e.target.value)} placeholder="Ej.: faltó el vuelto de una venta" />
          </div>
        )}
        {!necesitaNotas && contado !== null && (
          <div className="space-y-1.5">
            <Label htmlFor="notas-cierre">Notas (opcional)</Label>
            <Textarea id="notas-cierre" value={notas} maxLength={500} onChange={(e) => setNotas(e.target.value)} />
          </div>
        )}

        <Button type="submit" size="lg" className="h-12 w-full text-base" disabled={!puedeCerrar || cerrar.isPending}>
          {cerrar.isPending && <Loader2 className="animate-spin" />}
          Cerrar caja
        </Button>
      </form>
    </DialogContent>
  );
}

function Fila({ etiqueta, valor, detalle }: { etiqueta: string; valor: string; detalle?: string }) {
  return (
    <div className="flex items-baseline justify-between gap-3">
      <dt className="text-muted-foreground">
        {etiqueta}
        {detalle && <span className="ml-1 text-xs">({detalle})</span>}
      </dt>
      <dd className="font-semibold tabular-nums">{valor}</dd>
    </div>
  );
}
