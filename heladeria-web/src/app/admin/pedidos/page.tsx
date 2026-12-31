"use client";

import { Suspense, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, ArrowRight, Bell, BellOff, Package } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { formatPrice } from "@/lib/cart-utils";
import { CONSUMIDOR_FINAL } from "@/lib/mostrador-utils";
import { COLUMNAS_COLA, agruparCola, cobraAlEntregar, esperaTransferencia, etiquetaEspera, minutosDesde, puedeTomar, siguienteAccion, ultimoEstado } from "@/lib/pedidos-utils";
import { nombreCorto } from "@/lib/avisos-utils";
import { useAvisos } from "@/components/admin/avisos/AvisosProvider";
import type { PedidoResponse } from "@/lib/types";
import { cn } from "@/lib/utils";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { OrderStatusBadge } from "@/components/orders/OrderStatusBadge";
import { PedidoPanel } from "@/components/pedidos/PedidoPanel";
import { EmptyState } from "@/components/shared/EmptyState";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";

export default function AdminOrdersPage() {
  return (
    <Suspense fallback={<Skeleton className="h-64" />}>
      <Pedidos />
    </Suspense>
  );
}

function Pedidos() {
  const { isReady, isAuthenticated } = useAuth();
  const queryClient = useQueryClient();
  const busquedaUrl = useSearchParams().get("q") ?? "";
  const [vista, setVista] = useState<"cola" | "lista">(busquedaUrl ? "lista" : "cola");
  const [seleccionadoId, setSeleccionadoId] = useState<number | null>(null);
  const avisos = useAvisos();
  const sonido = avisos?.sonido ?? false;
  const [ahora, setAhora] = useState(() => Date.now());

  // Today's orders of both channels: the queue shows the online ones, the list all of them.
  const { data: pedidos = [], isLoading, error } = useQuery({
    queryKey: ["admin-orders", "hoy"],
    queryFn: () => api.admin.pedidos.listar(),
    refetchInterval: 30_000,
    enabled: isReady && isAuthenticated,
  });
  const online = useMemo(() => pedidos.filter((p) => p.canal !== "MOSTRADOR"), [pedidos]);
  const cola = useMemo(() => agruparCola(online), [online]);
  const seleccionado = pedidos.find((p) => p.idPedido === seleccionadoId) ?? null;

  useEffect(() => {
    const id = setInterval(() => setAhora(Date.now()), 30_000);
    return () => clearInterval(id);
  }, []);
  // New orders are announced by the global banner (AvisoPedidos), with its sound, on every screen.

  const cambiar = useMutation({
    mutationFn: ({ pedido, estado, motivo }: { pedido: PedidoResponse; estado: string; motivo?: string }) =>
      api.admin.pedidos.cambiarEstado(pedido.idPedido, { estado, motivo }),
    onSuccess: (actualizado) => {
      queryClient.setQueryData<PedidoResponse[]>(["admin-orders", "hoy"], (prev) =>
        prev?.map((p) => (p.idPedido === actualizado.idPedido ? actualizado : p)));
      queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
      queryClient.invalidateQueries({ queryKey: ["admin-dashboard"] });
      // A confirmed transfer, or cash collected on delivery, adds to the open cash shift.
      queryClient.invalidateQueries({ queryKey: ["turno-actual"] });
      queryClient.invalidateQueries({ queryKey: ["caja-resumen"] });
    },
    onError: (err) => {
      toast.error(err instanceof Error ? err.message : "No se pudo cambiar el estado");
      queryClient.invalidateQueries({ queryKey: ["admin-orders"] });
    },
  });
  const onCambiarEstado = (pedido: PedidoResponse, estado: string, motivo?: string) =>
    cambiar.mutate({ pedido, estado, motivo }, { onSuccess: () => { if (estado === "CANCELADO") setSeleccionadoId(null); } });


  const columnas: Columna<PedidoResponse>[] = [
    { id: "hora", header: "Hora", cell: (p) => <span className="tabular-nums text-muted-foreground">{new Date(p.fecha).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" })}</span>, orden: (p) => p.fecha },
    { id: "seguimiento", header: "Pedido", cell: (p) => <span className="font-medium">{p.numeroSeguimiento ?? `#${p.idPedido}`}</span>, orden: (p) => p.numeroSeguimiento ?? p.idPedido },
    { id: "cliente", header: "Cliente", cell: (p) => p.cliente ?? <span className="text-muted-foreground">{CONSUMIDOR_FINAL}</span>, orden: (p) => p.cliente ?? "", ocultarDebajo: "md" },
    { id: "canal", header: "Canal", cell: (p) => p.canal === "MOSTRADOR" ? <StatusBadge tono="neutro">Mostrador</StatusBadge> : <span className="text-sm capitalize">Online · {p.metodoEntrega}</span>, ocultarDebajo: "sm" },
    { id: "total", header: "Total", cell: (p) => <span className="tabular-nums">{formatPrice(p.total)}</span>, orden: (p) => p.total, align: "right" },
    { id: "estado", header: "Estado", cell: (p) => <OrderStatusBadge status={ultimoEstado(p)} />, orden: (p) => ultimoEstado(p) },
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-title">Pedidos</h2>
          <p className="text-sm text-muted-foreground">Cola de pedidos online de hoy. Se actualiza sola al llegar cada pedido.</p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" aria-pressed={sonido} onClick={avisos?.alternarSonido} title="Sonido al llegar un pedido online (se repite hasta que alguien lo toma)">
            {sonido ? <Bell /> : <BellOff />}
            Sonido {sonido ? "activado" : "apagado"}
          </Button>
          <div className="inline-flex rounded-md border border-border p-0.5" role="tablist" aria-label="Vista de pedidos">
            {(["cola", "lista"] as const).map((v) => (
              <button
                key={v}
                type="button"
                role="tab"
                aria-selected={vista === v}
                onClick={() => setVista(v)}
                className={cn("rounded px-3 py-1.5 text-sm font-medium pointer-coarse:min-h-10", vista === v ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground")}
              >
                {v === "cola" ? "Cola" : "Lista"}
              </button>
            ))}
          </div>
        </div>
      </div>

      {error ? (
        <EmptyState icon={AlertCircle} title="Error al cargar" description={error.message} />
      ) : vista === "lista" ? (
        <DataTable
          columnas={columnas}
          datos={pedidos}
          idFila={(p) => p.idPedido}
          cargando={isLoading}
          onFila={(p) => setSeleccionadoId(p.idPedido)}
          textoBusqueda={(p) => `${p.numeroSeguimiento ?? ""} ${p.idPedido} ${p.cliente ?? ""}`}
          busquedaInicial={busquedaUrl}
          placeholderBusqueda="Buscar por pedido o cliente…"
          ordenInicial={{ columna: "hora", asc: false }}
          vacio={<EmptyState icon={Package} title="Sin pedidos hoy" description="Esta vista muestra solo los pedidos de hoy." />}
        />
      ) : isLoading ? (
        <div className="grid gap-3 md:grid-cols-3 xl:grid-cols-5">{Array.from({ length: 5 }).map((_, i) => <Skeleton key={i} className="h-64" />)}</div>
      ) : (
        <div className={cn("grid items-start gap-3 md:grid-cols-3", cola.pendiente.length > 0 ? "xl:grid-cols-5" : "xl:grid-cols-4")}>
          {COLUMNAS_COLA.filter((col) => col.id !== "pendiente" || cola.pendiente.length > 0).map((col) => {
            const items = cola[col.id];
            return (
              <section key={col.id} aria-label={col.titulo} className="rounded-lg border border-border bg-secondary/40">
                <h3 className="flex items-center justify-between px-3 py-2 text-sm font-semibold">
                  {col.titulo}
                  <span className="grid min-w-6 place-items-center rounded bg-card px-1.5 text-xs tabular-nums">{items.length}</span>
                </h3>
                <ul className="space-y-2 p-2 pt-0">
                  {items.length === 0 && <li className="px-1 py-4 text-center text-xs text-muted-foreground">Sin pedidos</li>}
                  {items.map((p) => {
                    const tomable = puedeTomar(p);
                    const accion = tomable ? null : siguienteAccion(p);
                    const espera = minutosDesde(p.fecha, ahora);
                    const urgente = col.id !== "entregado" && espera >= 30;
                    return (
                      <li key={p.idPedido} className="rounded-md border border-border bg-card">
                        <button type="button" onClick={() => setSeleccionadoId(p.idPedido)} className="block w-full space-y-1 p-3 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring">
                          <span className="flex items-center justify-between gap-2">
                            <span className="text-sm font-semibold">{p.numeroSeguimiento ?? `#${p.idPedido}`}</span>
                            <span className={cn("text-xs tabular-nums", urgente ? "font-semibold text-destructive" : "text-muted-foreground")}>
                              {col.id === "entregado" ? new Date(p.fecha).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" }) : etiquetaEspera(espera)}
                            </span>
                          </span>
                          <span className="block truncate text-xs text-muted-foreground">{p.cliente ?? CONSUMIDOR_FINAL}</span>
                          <span className="block truncate text-xs">{p.detalles.map((d) => `${d.cantidad} × ${d.producto}`).join(", ")}</span>
                          {esperaTransferencia(p) && <StatusBadge tono="pendiente">{p.transferenciaAvisadaEn ? "Avisó que transfirió" : "Transferencia, a confirmar"}</StatusBadge>}
                          {p.estadoPago === "rechazado" && ultimoEstado(p) === "PENDIENTE" && <StatusBadge tono="error">Pago rechazado</StatusBadge>}
                          {cobraAlEntregar(p) && <StatusBadge tono="pendiente">Efectivo, se cobra al entregar</StatusBadge>}
                          {p.tomadoPor && <span className="block truncate text-xs text-muted-foreground">Tomado por {nombreCorto(p.tomadoPor)}</span>}
                          <span className="flex items-center justify-between text-xs">
                            <span className="capitalize text-muted-foreground">{p.metodoEntrega}</span>
                            <span className="text-sm font-semibold tabular-nums">{formatPrice(p.total)}</span>
                          </span>
                        </button>
                        {esperaTransferencia(p) && (
                          <Button className="h-9 w-full rounded-t-none" onClick={() => setSeleccionadoId(p.idPedido)}>
                            Confirmar transferencia
                          </Button>
                        )}
                        {tomable && avisos && (
                          <Button
                            className="h-9 w-full rounded-t-none"
                            loading={avisos.tomando === p.idPedido}
                            disabled={avisos.tomando !== null}
                            onClick={() => avisos.tomar(p.idPedido)}
                          >
                            Tomar y preparar
                          </Button>
                        )}
                        {accion && (
                          <Button
                            className="h-9 w-full rounded-t-none"
                            disabled={cambiar.isPending}
                            onClick={() => onCambiarEstado(p, accion.estado)}
                          >
                            {accion.etiqueta}
                            <ArrowRight />
                          </Button>
                        )}
                      </li>
                    );
                  })}
                </ul>
              </section>
            );
          })}
        </div>
      )}

      <PedidoPanel
        pedido={seleccionado}
        procesando={cambiar.isPending || avisos?.tomando === seleccionado?.idPedido}
        onClose={() => setSeleccionadoId(null)}
        onCambiarEstado={onCambiarEstado}
        onTomar={avisos ? (p) => avisos.tomar(p.idPedido) : undefined}
      />
    </div>
  );
}
