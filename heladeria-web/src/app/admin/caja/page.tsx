"use client";

import { useCallback, useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { AlertCircle, Banknote, HandCoins, LockKeyhole, Printer, ReceiptText } from "lucide-react";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { formatPrice } from "@/lib/cart-utils";
import { metodoPagoLabel } from "@/lib/mostrador-utils";
import { FACTURACION_LABELS, FACTURACION_TONOS } from "@/lib/facturacion-utils";
import type { PedidoResponse, TurnoCajaResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { AperturaCaja } from "@/components/caja/AperturaCaja";
import { CierreCajaDialog } from "@/components/caja/CierreCajaDialog";
import { ComprobanteCierre } from "@/components/caja/ComprobanteCierre";
import { RetiroDialog } from "@/components/caja/RetiroDialog";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { TicketImprimible } from "@/components/mostrador/TicketImprimible";
import { EmptyState } from "@/components/shared/EmptyState";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

function hora(iso: string): string {
  return new Date(iso).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" });
}
function fechaHora(iso: string | null): string {
  if (!iso) return "—";
  return `${new Date(iso).toLocaleDateString("es-AR", { day: "2-digit", month: "2-digit" })} ${hora(iso)}`;
}

/** Chip with the closing difference: pistachio when it matches, terracotta when it does not. */
function Diferencia({ valor }: { valor: number | null }) {
  if (valor === null) return <span className="text-muted-foreground">—</span>;
  return (
    <span
      className={cn(
        "inline-block rounded px-2 py-0.5 text-xs font-semibold tabular-nums",
        valor === 0 ? "bg-pistacho text-chocolate" : "bg-terracota text-crema",
      )}
    >
      {valor === 0 ? "Cuadra" : `${valor > 0 ? "+" : "−"}${formatPrice(Math.abs(valor))}`}
    </span>
  );
}

/** Cash register: open the shift, see what is in the drawer, withdraw cash and close with a count. */
export default function CajaPage() {
  const { isReady, isAuthenticated, user } = useAuth();
  const esAdmin = user?.rol === "ADMINISTRADOR";
  const [vista, setVista] = useState<"turno" | "historial">("turno");
  const [retiroOpen, setRetiroOpen] = useState(false);
  const [cierreOpen, setCierreOpen] = useState(false);
  const [recienCerrado, setRecienCerrado] = useState<TurnoCajaResponse | null>(null);
  const [comprobante, setComprobante] = useState<{ turno: TurnoCajaResponse; n: number } | null>(null);
  const [ticket, setTicket] = useState<{ venta: PedidoResponse; n: number } | null>(null);

  const enabled = isReady && isAuthenticated;
  const turnoQuery = useQuery({
    queryKey: ["turno-actual"],
    queryFn: api.caja.turnoActual,
    enabled,
    refetchInterval: 30_000,
  });
  const turno = turnoQuery.data ?? null;

  const ventasQuery = useQuery({
    queryKey: ["caja-resumen", "turno", turno?.idTurno],
    queryFn: () => api.mostrador.resumen(undefined, turno!.idTurno),
    enabled: enabled && !!turno,
    refetchInterval: 30_000,
  });

  // Print once the receipt is in the DOM.
  useEffect(() => {
    if (!comprobante && !ticket) return;
    const id = setTimeout(() => window.print(), 150);
    return () => clearTimeout(id);
  }, [comprobante, ticket]);
  const imprimirComprobante = useCallback((t: TurnoCajaResponse) => { setTicket(null); setComprobante((p) => ({ turno: t, n: (p?.n ?? 0) + 1 })); }, []);
  const imprimirTicket = useCallback((v: PedidoResponse) => { setComprobante(null); setTicket((p) => ({ venta: v, n: (p?.n ?? 0) + 1 })); }, []);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-title">Caja</h2>
          <p className="text-sm text-muted-foreground">Turno, efectivo en caja, retiros y cierre con arqueo.</p>
        </div>
        {esAdmin && (
          <div className="inline-flex rounded-md border border-border p-0.5" role="tablist" aria-label="Vista de caja">
            {(["turno", "historial"] as const).map((v) => (
              <button
                key={v}
                type="button"
                role="tab"
                aria-selected={vista === v}
                onClick={() => setVista(v)}
                className={cn("rounded px-3 py-1.5 text-sm font-medium pointer-coarse:min-h-10", vista === v ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground")}
              >
                {v === "turno" ? "Turno actual" : "Historial"}
              </button>
            ))}
          </div>
        )}
      </div>

      {recienCerrado && vista === "turno" && (
        <section className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-border bg-card p-4" aria-live="polite">
          <div className="space-y-1">
            <p className="font-semibold">Caja cerrada</p>
            <p className="text-sm text-muted-foreground">
              Esperado {formatPrice(recienCerrado.efectivoEsperado)} · contado {formatPrice(recienCerrado.efectivoContado ?? 0)}
            </p>
            <Diferencia valor={recienCerrado.diferencia} />
          </div>
          <div className="flex gap-2">
            <Button variant="outline" onClick={() => imprimirComprobante(recienCerrado)}>
              <Printer />
              Imprimir comprobante
            </Button>
            <Button variant="ghost" onClick={() => setRecienCerrado(null)}>Cerrar</Button>
          </div>
        </section>
      )}

      {vista === "historial" && esAdmin ? (
        <Historial onImprimir={imprimirComprobante} />
      ) : turnoQuery.isLoading ? (
        <div className="grid gap-3 sm:grid-cols-3">{Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-28" />)}</div>
      ) : turnoQuery.error ? (
        <EmptyState icon={AlertCircle} title="No se pudo cargar la caja" description={turnoQuery.error.message} />
      ) : !turno ? (
        <AperturaCaja titulo="La caja está cerrada" />
      ) : (
        <>
          <section className="grid gap-3 lg:grid-cols-[minmax(0,1.2fr)_minmax(0,2fr)]">
            <div className="flex flex-col justify-between gap-4 rounded-lg bg-primary p-5 text-primary-foreground">
              <div>
                <p className="flex items-center gap-2 text-sm font-medium opacity-90">
                  <Banknote className="size-4" aria-hidden="true" /> Efectivo que tiene que haber
                </p>
                <p className="mt-1 text-5xl font-semibold tabular-nums">{formatPrice(turno.efectivoEsperado)}</p>
                <p className="mt-1 text-xs opacity-80 tabular-nums">
                  {formatPrice(turno.fondoInicial)} de inicio + {formatPrice(turno.ventasEfectivo)} en ventas − {formatPrice(turno.totalRetiros)} de retiros
                </p>
              </div>
              <div className="flex flex-wrap gap-2">
                <Button variant="secondary" onClick={() => setRetiroOpen(true)}>
                  <HandCoins />
                  Retiro
                </Button>
                <Button variant="secondary" onClick={() => setCierreOpen(true)}>
                  <LockKeyhole />
                  Cerrar caja
                </Button>
              </div>
              <p className="text-xs opacity-80">
                Abierta por {turno.abiertoPor} desde las {hora(turno.fechaApertura)}
              </p>
            </div>

            <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-2 xl:grid-cols-4">
              {[
                ["Efectivo", turno.ventasEfectivo],
                ["Débito", turno.ventasDebito],
                ["Crédito", turno.ventasCredito],
                ["Transferencia", turno.ventasTransferencia],
              ].map(([nombre, monto]) => (
                <div key={nombre as string} className="rounded-lg border border-border bg-card p-4">
                  <p className="text-sm text-muted-foreground">{nombre}</p>
                  <p className="text-2xl font-semibold tabular-nums">{formatPrice(monto as number)}</p>
                </div>
              ))}
              <div className="col-span-2 rounded-lg border border-border bg-card p-4 sm:col-span-4 lg:col-span-2 xl:col-span-4">
                <p className="text-sm text-muted-foreground">Total vendido en el turno</p>
                <p className="text-2xl font-semibold tabular-nums">
                  {formatPrice(turno.totalVentas)} <span className="text-sm font-normal text-muted-foreground">· {turno.cantidadVentas} {turno.cantidadVentas === 1 ? "venta" : "ventas"}</span>
                </p>
              </div>
            </div>
          </section>

          {turno.retiros.length > 0 && (
            <section className="rounded-lg border border-border bg-card">
              <h3 className="border-b border-border px-4 py-2.5 text-sm font-semibold">Retiros del turno</h3>
              <ul className="divide-y divide-border">
                {turno.retiros.map((r) => (
                  <li key={r.idRetiro} className="flex items-center justify-between gap-3 px-4 py-2 text-sm">
                    <span>{r.motivo} <span className="text-xs text-muted-foreground">· {hora(r.fecha)} · {r.usuario}</span></span>
                    <span className="font-semibold tabular-nums">− {formatPrice(r.monto)}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          <section className="rounded-lg border border-border bg-card">
            <h3 className="border-b border-border px-4 py-2.5 text-sm font-semibold">Ventas del turno</h3>
            {ventasQuery.isLoading ? (
              <div className="space-y-2 p-4">{Array.from({ length: 3 }).map((_, i) => <Skeleton key={i} className="h-8" />)}</div>
            ) : (ventasQuery.data?.ventas.length ?? 0) === 0 ? (
              <EmptyState icon={ReceiptText} title="Sin ventas todavía" description="Las ventas del mostrador y las transferencias de la web van a aparecer acá." />
            ) : (
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Hora</TableHead>
                    <TableHead>Productos</TableHead>
                    <TableHead>Medio</TableHead>
                    <TableHead>Atendió</TableHead>
                    <TableHead>Factura</TableHead>
                    <TableHead className="text-right">Total</TableHead>
                    <TableHead className="w-24" />
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {ventasQuery.data!.ventas.map((v) => (
                    <TableRow key={v.idPedido}>
                      <TableCell className="text-sm text-muted-foreground tabular-nums">{hora(v.fecha)}</TableCell>
                      <TableCell className="max-w-72 truncate text-sm">{v.detalles.map((d) => `${d.cantidad} × ${d.producto}`).join(", ")}</TableCell>
                      <TableCell className="text-sm">{metodoPagoLabel(v.metodoPago)}</TableCell>
                      <TableCell className="text-sm text-muted-foreground">{v.vendedor ?? (v.canal === "ONLINE" ? "Web" : "—")}</TableCell>
                      <TableCell>
                        {v.facturacion ? (
                          <StatusBadge tono={FACTURACION_TONOS[v.facturacion]}>{FACTURACION_LABELS[v.facturacion]}</StatusBadge>
                        ) : (
                          <span className="text-sm text-muted-foreground">—</span>
                        )}
                      </TableCell>
                      <TableCell className="text-right font-semibold tabular-nums">{formatPrice(v.total)}</TableCell>
                      <TableCell className="text-right">
                        <Button variant="ghost" size="sm" onClick={() => imprimirTicket(v)} aria-label="Reimprimir ticket">
                          <Printer />
                        </Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
          </section>

          <RetiroDialog open={retiroOpen} disponible={turno.efectivoEsperado} onClose={() => setRetiroOpen(false)} />
          <CierreCajaDialog
            open={cierreOpen}
            turno={turno}
            onClose={() => setCierreOpen(false)}
            onCerrado={(t) => { setCierreOpen(false); setRecienCerrado(t); }}
          />
        </>
      )}

      {comprobante && <ComprobanteCierre turno={comprobante.turno} />}
      {ticket && <TicketImprimible venta={ticket.venta} />}
    </div>
  );
}

function Historial({ onImprimir }: { onImprimir: (t: TurnoCajaResponse) => void }) {
  const hoy = new Date();
  const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  const [desde, setDesde] = useState(() => iso(new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() - 30)));
  const [hasta, setHasta] = useState(() => iso(hoy));
  const [soloDiferencias, setSoloDiferencias] = useState(false);
  const { isReady, isAuthenticated } = useAuth();

  const { data, isLoading, error } = useQuery({
    queryKey: ["caja-turnos", desde, hasta],
    queryFn: () => api.caja.historial(desde, hasta),
    enabled: isReady && isAuthenticated,
  });
  const datos = (data ?? []).filter((t) => !soloDiferencias || (t.diferencia !== null && t.diferencia !== 0));

  const columnas: Columna<TurnoCajaResponse>[] = [
    { id: "apertura", header: "Apertura", cell: (t) => fechaHora(t.fechaApertura), orden: (t) => t.fechaApertura },
    { id: "cierre", header: "Cierre", cell: (t) => (t.abierto ? <span className="text-xs font-semibold text-primary">Abierto</span> : fechaHora(t.fechaCierre)), ocultarDebajo: "sm" },
    { id: "por", header: "Cajero", cell: (t) => <span className="text-sm">{t.abiertoPor}</span>, orden: (t) => t.abiertoPor, ocultarDebajo: "md" },
    { id: "ventas", header: "Ventas", cell: (t) => <span className="tabular-nums">{formatPrice(t.totalVentas)}</span>, orden: (t) => t.totalVentas, align: "right" },
    { id: "esperado", header: "Esperado", cell: (t) => <span className="tabular-nums">{formatPrice(t.efectivoEsperado)}</span>, orden: (t) => t.efectivoEsperado, align: "right", ocultarDebajo: "md" },
    { id: "contado", header: "Contado", cell: (t) => (t.efectivoContado === null ? "—" : <span className="tabular-nums">{formatPrice(t.efectivoContado)}</span>), orden: (t) => t.efectivoContado, align: "right", ocultarDebajo: "md" },
    { id: "dif", header: "Diferencia", cell: (t) => <Diferencia valor={t.diferencia} />, orden: (t) => t.diferencia, align: "right" },
    { id: "notas", header: "Notas", cell: (t) => <span className="line-clamp-1 max-w-56 text-xs text-muted-foreground">{t.notas ?? ""}</span>, ocultarDebajo: "lg" },
    {
      id: "imprimir",
      header: <span className="sr-only">Comprobante</span>,
      cell: (t) => t.abierto ? null : (
        <Button variant="ghost" size="sm" onClick={() => onImprimir(t)} aria-label="Imprimir comprobante de cierre">
          <Printer />
        </Button>
      ),
      align: "right",
    },
  ];

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-end gap-3">
        <label className="text-xs text-muted-foreground">
          Desde
          <input type="date" value={desde} max={hasta} onChange={(e) => setDesde(e.target.value)} className="mt-1 block h-9 rounded-md border border-border bg-background px-2 text-sm text-foreground" />
        </label>
        <label className="text-xs text-muted-foreground">
          Hasta
          <input type="date" value={hasta} min={desde} max={iso(hoy)} onChange={(e) => setHasta(e.target.value)} className="mt-1 block h-9 rounded-md border border-border bg-background px-2 text-sm text-foreground" />
        </label>
        <label className="flex h-9 items-center gap-2 text-sm">
          <input type="checkbox" checked={soloDiferencias} onChange={(e) => setSoloDiferencias(e.target.checked)} className="size-4 accent-[var(--color-primary)]" />
          Solo con diferencias
        </label>
      </div>
      {error ? (
        <EmptyState icon={AlertCircle} title="No se pudo cargar el historial" description={error.message} />
      ) : (
        <DataTable
          columnas={columnas}
          datos={datos}
          idFila={(t) => t.idTurno}
          cargando={isLoading}
          ordenInicial={{ columna: "apertura", asc: false }}
          vacio={<EmptyState icon={LockKeyhole} title="Sin turnos" description="No hay turnos de caja en este período." />}
        />
      )}
    </div>
  );
}
