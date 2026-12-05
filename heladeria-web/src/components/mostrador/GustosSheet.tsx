"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, IceCreamCone, Minus, Plus } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import {
  bochasFaltantes,
  completarConGusto,
  gustosElegidos,
  puedeRegistrar,
  restarGusto,
  resumenLinea,
  saboresParaLinea,
  sumarGusto,
  toRegistroRequest,
  totalElegido,
  type Seleccion,
} from "@/lib/gustos-utils";
import type { GustoPendienteResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";

interface GustosSheetProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  pendientes: GustoPendienteResponse[];
}

/**
 * Registers the flavours served for counter sales. The ticket is charged without flavours; once the
 * cashier has assembled the ice cream they load which flavours (and how many scoops of each) went in,
 * and only then the buckets go down. Cones/cups must split exactly the sold scoops; pots take shares.
 */
export function GustosSheet({ open, onOpenChange, pendientes }: GustosSheetProps) {
  const queryClient = useQueryClient();
  const saboresQuery = useQuery({ queryKey: ["sabores"], queryFn: api.sabores.listar, enabled: open, staleTime: 30_000 });
  const [selecciones, setSelecciones] = useState<Record<number, Seleccion>>({});
  const [activoId, setActivoId] = useState<number | null>(null);
  const [omitiendo, setOmitiendo] = useState<GustoPendienteResponse | null>(null);
  const [motivo, setMotivo] = useState("");

  const activa = pendientes.find((p) => p.idDetalle === activoId) ?? pendientes[0] ?? null;
  const sel: Seleccion = (activa && selecciones[activa.idDetalle]) || {};

  const sabores = useMemo(
    () => (activa ? saboresParaLinea(activa, saboresQuery.data ?? []) : []),
    [activa, saboresQuery.data],
  );

  const cambiar = (linea: GustoPendienteResponse, fn: (s: Seleccion) => Seleccion) =>
    setSelecciones((prev) => ({ ...prev, [linea.idDetalle]: fn(prev[linea.idDetalle] ?? {}) }));

  const refrescar = () => {
    queryClient.invalidateQueries({ queryKey: ["gustos-pendientes"] });
    queryClient.invalidateQueries({ queryKey: ["sabores"] });
    queryClient.invalidateQueries({ queryKey: ["admin-dashboard"] });
  };

  const registrar = useMutation({
    mutationFn: (linea: GustoPendienteResponse) => api.mostrador.registrarGustos(linea.idDetalle, toRegistroRequest(selecciones[linea.idDetalle] ?? {})),
    onSuccess: (_res, linea) => {
      toast.success(`Gustos registrados · ${linea.numeroSeguimiento}`);
      setSelecciones(({ [linea.idDetalle]: _hecho, ...resto }) => { void _hecho; return resto; });
      setActivoId(null);
      refrescar();
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudieron registrar los gustos");
      refrescar();
    },
  });

  const omitir = useMutation({
    mutationFn: ({ linea, texto }: { linea: GustoPendienteResponse; texto: string }) => api.mostrador.omitirGustos(linea.idDetalle, texto),
    onSuccess: () => {
      toast("Línea cerrada sin registrar gustos");
      setOmitiendo(null);
      setMotivo("");
      setActivoId(null);
      refrescar();
    },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo omitir"),
  });

  const intentarRegistrar = () => {
    if (activa && puedeRegistrar(activa, sel) && !registrar.isPending) registrar.mutate(activa);
  };

  return (
    <>
      <Sheet open={open} onOpenChange={onOpenChange}>
        <SheetContent
          side="right"
          className="flex w-full flex-col gap-0 p-0 sm:max-w-xl"
          onKeyDown={(e) => {
            if (e.key === "Enter" && !(e.target as HTMLElement).closest("textarea, button")) {
              e.preventDefault();
              intentarRegistrar();
            }
          }}
        >
          <SheetHeader className="border-b border-border px-5 py-4 text-left">
            <SheetTitle>Gustos pendientes</SheetTitle>
            <SheetDescription>
              Cargá qué gustos llevó cada helado para descontarlos de los baldes.
            </SheetDescription>
          </SheetHeader>

          {pendientes.length === 0 ? (
            <div className="flex flex-1 flex-col items-center justify-center gap-2 px-6 text-center text-sm text-muted-foreground">
              <CheckCircle2 className="size-10 text-success" aria-hidden="true" />
              <p className="font-medium text-foreground">No hay gustos pendientes</p>
              <p>Todo lo vendido en el mostrador ya está descontado de los baldes.</p>
            </div>
          ) : (
            <div className="flex min-h-0 flex-1 flex-col">
              <ul className="max-h-48 shrink-0 divide-y divide-border overflow-y-auto border-b border-border" aria-label="Líneas pendientes">
                {pendientes.map((p) => {
                  const esActiva = p.idDetalle === activa?.idDetalle;
                  const listo = puedeRegistrar(p, selecciones[p.idDetalle] ?? {});
                  return (
                    <li key={p.idDetalle}>
                      <button
                        type="button"
                        onClick={() => setActivoId(p.idDetalle)}
                        aria-current={esActiva}
                        className={cn(
                          "flex w-full items-center justify-between gap-3 px-5 py-2.5 text-left text-sm transition-colors hover:bg-secondary/60",
                          esActiva && "bg-secondary",
                        )}
                      >
                        <span className="min-w-0">
                          <span className="block truncate font-semibold">
                            {p.cantidad} × {p.producto}
                          </span>
                          <span className="block text-xs text-muted-foreground">
                            {p.numeroSeguimiento.slice(-6)} · {new Date(p.fecha).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })} · {resumenLinea(p)}
                          </span>
                        </span>
                        {listo && <CheckCircle2 className="size-4 shrink-0 text-success" aria-label="Listo para registrar" />}
                      </button>
                    </li>
                  );
                })}
              </ul>

              {activa && (
                <div className="flex min-h-0 flex-1 flex-col">
                  <div className="flex items-center justify-between gap-3 px-5 py-3 text-sm">
                    <span className="font-semibold">
                      {activa.cantidad} × {activa.producto}
                    </span>
                    {activa.tipoConsumo === "BOCHA" ? (
                      <span className={cn("font-medium tabular-nums", bochasFaltantes(activa, sel) === 0 ? "text-success" : "text-muted-foreground")}>
                        {totalElegido(sel)} / {activa.bochasTotales} bochas
                      </span>
                    ) : (
                      <span className="font-medium tabular-nums text-muted-foreground">
                        {gustosElegidos(sel)}{activa.maxGustos ? ` / ${activa.maxGustos}` : ""} gustos · partes iguales salvo que sumes más
                      </span>
                    )}
                  </div>

                  <div className="min-h-0 flex-1 overflow-y-auto px-5 pb-4">
                    {saboresQuery.isLoading ? (
                      <div className="grid grid-cols-2 gap-2">
                        {Array.from({ length: 6 }).map((_, i) => <Skeleton key={i} className="h-16" />)}
                      </div>
                    ) : (
                      <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
                        {sabores.map((s) => {
                          const n = sel[s.idSabor] ?? 0;
                          const sinStock = s.stockGramos <= 0;
                          return (
                            <div
                              key={s.idSabor}
                              className={cn(
                                "flex flex-col rounded-lg border text-sm",
                                n > 0 ? "border-primary bg-secondary" : "border-border bg-card",
                                sinStock && "opacity-50",
                              )}
                            >
                              <button
                                type="button"
                                disabled={sinStock}
                                onClick={() => cambiar(activa, (x) => sumarGusto(activa, x, s.idSabor))}
                                className="flex min-h-14 flex-1 items-start justify-between gap-1 rounded-t-lg px-2.5 py-2 text-left font-medium focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed"
                              >
                                <span>
                                  {s.nombre}
                                  <span className="block text-xs font-normal text-muted-foreground">
                                    {sinStock ? "Sin stock" : `${s.stockBaldes.toLocaleString("es-AR", { maximumFractionDigits: 1 })} baldes`}
                                  </span>
                                </span>
                                {n > 0 && (
                                  <span className="grid size-6 shrink-0 place-items-center rounded-full bg-primary text-xs font-semibold text-primary-foreground tabular-nums">
                                    {n}
                                  </span>
                                )}
                              </button>
                              {n > 0 && (
                                <div className="flex items-center justify-between border-t border-border px-1 py-0.5">
                                  <Button type="button" variant="ghost" size="icon" className="size-7" aria-label={`Quitar una de ${s.nombre}`} onClick={() => cambiar(activa, (x) => restarGusto(x, s.idSabor))}>
                                    <Minus />
                                  </Button>
                                  {activa.tipoConsumo === "BOCHA" && bochasFaltantes(activa, sel) > 0 ? (
                                    <button
                                      type="button"
                                      className="rounded px-1.5 py-0.5 text-xs font-medium text-primary hover:bg-card"
                                      onClick={() => cambiar(activa, (x) => completarConGusto(activa, x, s.idSabor))}
                                    >
                                      +{bochasFaltantes(activa, sel)} del mismo
                                    </button>
                                  ) : (
                                    <Button type="button" variant="ghost" size="icon" className="size-7" aria-label={`Sumar una de ${s.nombre}`} onClick={() => cambiar(activa, (x) => sumarGusto(activa, x, s.idSabor))}>
                                      <Plus />
                                    </Button>
                                  )}
                                </div>
                              )}
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </div>

                  <div className="flex items-center gap-2 border-t border-border px-5 py-3">
                    <Button type="button" variant="ghost" className="text-muted-foreground" onClick={() => { setOmitiendo(activa); setMotivo(""); }}>
                      Omitir…
                    </Button>
                    <Button
                      type="button"
                      className="ml-auto h-11 flex-1 sm:flex-none sm:px-8"
                      disabled={!puedeRegistrar(activa, sel)}
                      loading={registrar.isPending}
                      onClick={intentarRegistrar}
                    >
                      <IceCreamCone />
                      Registrar
                      <kbd className="ml-1 rounded bg-primary-foreground/15 px-1.5 text-xs">Enter</kbd>
                    </Button>
                  </div>
                </div>
              )}
            </div>
          )}
        </SheetContent>
      </Sheet>

      <Dialog open={!!omitiendo} onOpenChange={(abierto) => !abierto && setOmitiendo(null)}>
        <DialogContent className="max-w-md rounded-xl bg-card">
          <DialogHeader>
            <DialogTitle>Omitir gustos</DialogTitle>
            <DialogDescription>
              {omitiendo ? `${omitiendo.cantidad} × ${omitiendo.producto}` : ""} se cierra sin descontar helado de los baldes. Queda registrado el motivo.
            </DialogDescription>
          </DialogHeader>
          <Textarea
            autoFocus
            value={motivo}
            onChange={(e) => setMotivo(e.target.value)}
            placeholder="Ej.: se regaló, se olvidó cargar…"
            aria-label="Motivo"
            rows={3}
          />
          <DialogFooter className="gap-2">
            <Button type="button" variant="outline" onClick={() => setOmitiendo(null)}>Volver</Button>
            <Button
              type="button"
              variant="destructive"
              disabled={!motivo.trim()}
              loading={omitir.isPending}
              onClick={() => omitiendo && omitir.mutate({ linea: omitiendo, texto: motivo.trim() })}
            >
              Omitir gustos
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}
