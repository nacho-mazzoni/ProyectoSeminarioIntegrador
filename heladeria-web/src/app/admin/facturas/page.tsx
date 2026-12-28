"use client";

import { useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertTriangle, CheckCircle2, Printer, RotateCw } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { formatPrice } from "@/lib/cart-utils";
import { COMPROBANTE_ESTADO_LABELS, COMPROBANTE_ESTADO_TONOS, documentoReceptor } from "@/lib/factura-utils";
import type { ComprobanteEstado, ComprobanteResponse, ReceptorRequest } from "@/lib/types";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { ReceptorFields, receptorParaEnviar } from "@/components/facturacion/ReceptorFields";
import { useImprimirFactura } from "@/components/facturacion/ImprimirFactura";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { cn } from "@/lib/utils";

const FILTROS: { valor: ComprobanteEstado | ""; etiqueta: string }[] = [
  { valor: "", etiqueta: "Todas" },
  { valor: "PENDIENTE", etiqueta: "Pendientes" },
  { valor: "ENVIANDO", etiqueta: "Enviándose" },
  { valor: "RECHAZADO", etiqueta: "Rechazadas" },
  { valor: "AUTORIZADO", etiqueta: "Autorizadas" },
  { valor: "ANULADO", etiqueta: "Anuladas" },
];

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const fechaHora = (s: string) => new Date(s).toLocaleString("es-AR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });

/**
 * Electronic receipts tray (administrators): whether ARCA is set up, what is pending or rejected,
 * retry (a rejected invoice can change its customer) and reprint.
 */
export default function FacturasPage() {
  const { isReady, isAuthenticated } = useAuth();
  const enabled = isReady && isAuthenticated;
  const qc = useQueryClient();
  const hoy = new Date();
  const [estado, setEstado] = useState<ComprobanteEstado | "">("");
  const [desde, setDesde] = useState(() => iso(new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() - 30)));
  const [hasta, setHasta] = useState(() => iso(hoy));
  const [corrigiendo, setCorrigiendo] = useState<ComprobanteResponse | null>(null);
  const [receptor, setReceptor] = useState<ReceptorRequest>({});
  const impresion = useImprimirFactura();

  const estadoArca = useQuery({ queryKey: ["facturas-estado"], queryFn: api.admin.facturas.estado, enabled, refetchInterval: 60_000 });
  const lista = useQuery({
    queryKey: ["facturas", estado, desde, hasta],
    queryFn: () => api.admin.facturas.listar(estado || undefined, desde, hasta),
    enabled,
    refetchInterval: 15_000,
  });

  const reintentar = useMutation({
    mutationFn: ({ id, r }: { id: number; r?: ReceptorRequest }) => api.admin.facturas.reintentar(id, r),
    onSuccess: () => {
      toast.success("Reintentando en ARCA");
      setCorrigiendo(null);
      qc.invalidateQueries({ queryKey: ["facturas"] });
      qc.invalidateQueries({ queryKey: ["facturas-estado"] });
    },
    onError: (e) => toast.error(e instanceof Error ? e.message : "No se pudo reintentar"),
  });

  const imprimir = async (c: ComprobanteResponse) => {
    try {
      impresion.imprimir(c, await api.admin.pedidos.obtener(c.idPedido));
    } catch {
      toast.error("No se pudo cargar el pedido");
    }
  };

  const columnas: Columna<ComprobanteResponse>[] = [
    { id: "fecha", header: "Creada", cell: (c) => <span className="tabular-nums">{fechaHora(c.creado)}</span>, orden: (c) => c.creado },
    {
      id: "comprobante",
      header: "Comprobante",
      cell: (c) => (
        <span>
          <span className="font-medium">{c.etiqueta}</span>
          {c.numeroFormateado && <span className="tabular-nums"> {c.numeroFormateado}</span>}
          {c.asociado && <span className="block text-xs text-muted-foreground">Anula {c.asociado}</span>}
        </span>
      ),
      orden: (c) => c.numero,
    },
    {
      id: "pedido",
      header: "Pedido",
      cell: (c) => <Link href={`/admin/pedidos/${c.idPedido}`} className="underline-offset-2 hover:underline">#{c.idPedido}</Link>,
      orden: (c) => c.idPedido,
      ocultarDebajo: "sm",
    },
    {
      id: "receptor",
      header: "Cliente",
      cell: (c) => (
        <span className="text-sm">
          {c.receptorNombre ?? (c.docTipo === 99 ? "Consumidor final" : "")}
          {documentoReceptor(c) && <span className="block text-xs text-muted-foreground">{documentoReceptor(c)}</span>}
        </span>
      ),
      ocultarDebajo: "md",
    },
    { id: "total", header: "Total", cell: (c) => <span className="tabular-nums">{formatPrice(c.total)}</span>, orden: (c) => c.total, align: "right" },
    {
      id: "estado",
      header: "Estado",
      cell: (c) => (
        <span className="space-y-0.5">
          <StatusBadge tono={COMPROBANTE_ESTADO_TONOS[c.estado]}>{COMPROBANTE_ESTADO_LABELS[c.estado]}</StatusBadge>
          {c.ultimoError && c.estado !== "AUTORIZADO" && (
            <span className="line-clamp-2 block max-w-72 text-xs text-muted-foreground" title={c.ultimoError}>{c.ultimoError}</span>
          )}
        </span>
      ),
      orden: (c) => c.estado,
    },
    {
      id: "acciones",
      header: <span className="sr-only">Acciones</span>,
      cell: (c) => (
        <span className="flex justify-end gap-1">
          {c.estado === "AUTORIZADO" && (
            <Button variant="ghost" size="sm" onClick={() => imprimir(c)} aria-label="Imprimir">
              <Printer />
            </Button>
          )}
          {(c.estado === "PENDIENTE" || c.estado === "ENVIANDO") && (
            <Button variant="outline" size="sm" disabled={reintentar.isPending} onClick={() => reintentar.mutate({ id: c.idComprobante })}>
              <RotateCw />
              Reintentar
            </Button>
          )}
          {c.estado === "RECHAZADO" && (
            <Button variant="outline" size="sm" onClick={() => { setReceptor({}); setCorrigiendo(c); }}>
              Corregir
            </Button>
          )}
        </span>
      ),
      align: "right",
    },
  ];

  const e = estadoArca.data;
  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-title">Facturas</h2>
        <p className="text-sm text-muted-foreground">Comprobantes electrónicos de ARCA: pendientes, rechazados y reimpresión.</p>
      </div>

      {e && (
        <section
          className={cn("flex flex-wrap items-center gap-3 rounded-lg border px-4 py-3 text-sm", e.configurado ? "border-border bg-card" : "border-dorado bg-dorado/20")}
          aria-live="polite"
        >
          {e.configurado ? <CheckCircle2 className="size-5 text-success" aria-hidden="true" /> : <AlertTriangle className="size-5" aria-hidden="true" />}
          <p className="flex-1">
            {e.configurado ? (
              <>
                ARCA conectada · <span className="font-medium">{e.ambiente === "PRODUCCION" ? "Producción" : "Homologación (pruebas, sin validez fiscal)"}</span> · punto de venta {e.puntoVenta}
              </>
            ) : (
              <>ARCA sin configurar ({e.faltante}). Las facturas quedan pendientes y se emiten cuando esté configurada.</>
            )}
          </p>
          {e.porResolver > 0 && <StatusBadge tono="pendiente">{e.porResolver} por resolver</StatusBadge>}
        </section>
      )}

      <DataTable
        columnas={columnas}
        datos={lista.data}
        cargando={lista.isLoading}
        idFila={(c) => c.idComprobante}
        textoBusqueda={(c) => `${c.numeroFormateado} ${c.idPedido} ${c.receptorNombre ?? ""} ${c.docNro} ${c.cae ?? ""}`}
        placeholderBusqueda="Buscar por número, pedido, cliente o CAE…"
        ordenInicial={{ columna: "fecha", asc: false }}
        vacio={<p className="p-6 text-center text-sm text-muted-foreground">No hay comprobantes en este período.</p>}
        barra={
          <div className="flex max-w-full min-w-0 flex-wrap items-center gap-2 max-sm:w-full">
            <div className="flex max-w-full overflow-x-auto rounded-md border border-border p-0.5 max-sm:w-full">
              {FILTROS.map((f) => (
                <button
                  key={f.valor}
                  type="button"
                  aria-pressed={estado === f.valor}
                  onClick={() => setEstado(f.valor)}
                  className={cn("shrink-0 rounded px-2.5 py-1 text-xs font-medium pointer-coarse:min-h-10 pointer-coarse:px-3 pointer-coarse:text-sm", estado === f.valor ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground")}
                >
                  {f.etiqueta}
                </button>
              ))}
            </div>
            <label className="flex items-center text-xs text-muted-foreground max-sm:flex-1 max-sm:flex-col max-sm:items-start">
              Desde
              <input type="date" value={desde} max={hasta} onChange={(ev) => setDesde(ev.target.value)} className="h-8 rounded-md border border-input bg-background px-2 text-sm text-foreground pointer-coarse:h-11 pointer-coarse:text-base max-sm:w-full sm:ml-1" />
            </label>
            <label className="flex items-center text-xs text-muted-foreground max-sm:flex-1 max-sm:flex-col max-sm:items-start">
              Hasta
              <input type="date" value={hasta} min={desde} onChange={(ev) => setHasta(ev.target.value)} className="h-8 rounded-md border border-input bg-background px-2 text-sm text-foreground pointer-coarse:h-11 pointer-coarse:text-base max-sm:w-full sm:ml-1" />
            </label>
          </div>
        }
      />

      <Dialog open={!!corrigiendo} onOpenChange={(o) => !o && setCorrigiendo(null)}>
        {corrigiendo && (
          <DialogContent className="max-w-md">
            <DialogHeader>
              <DialogTitle>Corregir y reintentar</DialogTitle>
              <DialogDescription>{corrigiendo.ultimoError}</DialogDescription>
            </DialogHeader>
            <ReceptorFields idPrefix="corregir" value={receptor} onChange={setReceptor} />
            <DialogFooter>
              <Button variant="outline" onClick={() => setCorrigiendo(null)}>Cancelar</Button>
              <Button
                loading={reintentar.isPending}
                onClick={() => reintentar.mutate({ id: corrigiendo.idComprobante, r: receptorParaEnviar(receptor) ?? { condicionIva: "CONSUMIDOR_FINAL" } })}
              >
                Reintentar
              </Button>
            </DialogFooter>
          </DialogContent>
        )}
      </Dialog>
      {impresion.nodo}
    </div>
  );
}
