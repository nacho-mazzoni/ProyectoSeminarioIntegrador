"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Printer } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { FACTURACION_LABELS, FACTURACION_TONOS, opcionesFacturacion } from "@/lib/facturacion-utils";
import { COMPROBANTE_ESTADO_LABELS, COMPROBANTE_ESTADO_TONOS, facturaDe } from "@/lib/factura-utils";
import { nombreCorto } from "@/lib/avisos-utils";
import { ultimoEstado } from "@/lib/pedidos-utils";
import type { PedidoResponse, ReceptorRequest } from "@/lib/types";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { ReceptorFields, receptorParaEnviar } from "@/components/facturacion/ReceptorFields";
import { useImprimirFactura } from "@/components/facturacion/ImprimirFactura";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

const AYUDA: Record<string, string> = {
  PENDIENTE: "Elegí si este pedido se factura. Nada se factura solo.",
  SOLICITADA: "Se está emitiendo en ARCA.",
  EMITIDA: "La factura tiene CAE.",
  SIN_FACTURA: "Registrada sin factura. Si el cliente la pide, se puede facturar ahora.",
};

/** One line under the badge: what the state means, or why nothing can be chosen yet. */
function ayuda(pedido: PedidoResponse, puedeFacturar: boolean): string {
  if (pedido.facturacion !== "PENDIENTE" || puedeFacturar) return AYUDA[pedido.facturacion ?? "PENDIENTE"];
  const estado = ultimoEstado(pedido);
  return estado === "CANCELADO" || estado === "RECHAZADO"
    ? "Pedido cancelado: no se factura."
    : "Se decide cuando el pago esté aprobado.";
}

const hora = (iso: string) => new Date(iso).toLocaleString("es-AR", { day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });

/**
 * "Factura" of an order: its invoicing state, who decided, the buttons a staff member can use now
 * ("Facturar" with optional customer data / "Sin factura"), its receipts and printing (always by
 * hand). `compacto` fits it into a list row: badge, "Facturar" and "Factura" (print).
 */
export function FacturacionPanel({ pedido, compacto = false }: { pedido: PedidoResponse; compacto?: boolean }) {
  const qc = useQueryClient();
  // The server answer wins over the (maybe stale) order passed in, until the lists refresh.
  const [actualizado, setActualizado] = useState<PedidoResponse | null>(null);
  const [conCliente, setConCliente] = useState(false);
  const [receptor, setReceptor] = useState<ReceptorRequest>({});
  const actual = actualizado?.idPedido === pedido.idPedido ? actualizado : pedido;
  const impresion = useImprimirFactura();

  const conComprobantes = actual.facturacion === "SOLICITADA" || actual.facturacion === "EMITIDA";
  const comprobantes = useQuery({
    queryKey: ["admin-order", actual.idPedido, "comprobantes"],
    queryFn: () => api.admin.pedidos.comprobantes(actual.idPedido),
    enabled: conComprobantes,
    // While ARCA is issuing it, look again now and then.
    refetchInterval: (q) => {
      const f = facturaDe(q.state.data);
      return f && (f.estado === "PENDIENTE" || f.estado === "ENVIANDO") ? 5000 : false;
    },
  });

  const decidir = useMutation({
    mutationFn: (facturar: boolean) =>
      api.admin.pedidos.facturacion(actual.idPedido, facturar, facturar && conCliente ? receptorParaEnviar(receptor) : undefined),
    onSuccess: (r, facturar) => {
      setActualizado(r);
      setConCliente(false);
      toast.success(facturar ? "Factura pedida: se emite en ARCA" : "Registrado sin factura");
      qc.invalidateQueries({ queryKey: ["admin-orders"] });
      qc.invalidateQueries({ queryKey: ["admin-order"] });
      qc.invalidateQueries({ queryKey: ["caja-resumen"] });
    },
    onError: (e) => toast.error(e instanceof Error ? e.message : "No se pudo guardar la facturación"),
  });

  if (!actual.facturacion) {
    return compacto ? null : <p className="text-xs text-muted-foreground">Pedido anterior a la facturación electrónica.</p>;
  }

  const opciones = opcionesFacturacion(actual);
  const factura = facturaDe(comprobantes.data);
  const badge = <StatusBadge tono={FACTURACION_TONOS[actual.facturacion]}>{FACTURACION_LABELS[actual.facturacion]}</StatusBadge>;
  const botonFacturar = opciones.facturar && (
    <Button
      type="button"
      size="sm"
      variant={compacto ? "outline" : "default"}
      loading={decidir.isPending && decidir.variables === true}
      disabled={decidir.isPending}
      onClick={() => decidir.mutate(true)}
    >
      Facturar
    </Button>
  );

  if (compacto) {
    return (
      <span className="flex items-center gap-2">
        {badge}
        {botonFacturar}
        {factura?.estado === "AUTORIZADO" && (
          <Button type="button" size="sm" variant="outline" onClick={() => impresion.imprimir(factura, actual)} aria-label="Imprimir factura">
            <Printer />
            Factura
          </Button>
        )}
        {impresion.nodo}
      </span>
    );
  }

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center gap-2">
        {badge}
        {actual.facturacionPor && (
          <span className="text-xs text-muted-foreground">
            {nombreCorto(actual.facturacionPor)}
            {actual.facturacionEn && ` · ${hora(actual.facturacionEn)}`}
          </span>
        )}
      </div>
      <p className="text-xs text-muted-foreground">{ayuda(actual, opciones.facturar)}</p>

      {opciones.facturar && (
        <div className="rounded-md border border-border px-3 py-2">
          <button
            type="button"
            aria-expanded={conCliente}
            onClick={() => setConCliente((v) => !v)}
            className="text-xs font-medium underline-offset-2 hover:underline"
          >
            {conCliente ? "Consumidor final sin datos" : "Agregar datos del cliente (DNI, CUIT, factura A)"}
          </button>
          {conCliente && <ReceptorFields className="mt-2" idPrefix={`receptor-${actual.idPedido}`} value={receptor} onChange={setReceptor} />}
        </div>
      )}

      {(opciones.facturar || opciones.sinFactura) && (
        <div className={cn("flex gap-2", opciones.sinFactura && "[&>*]:flex-1")}>
          {botonFacturar}
          {opciones.sinFactura && (
            <Button
              type="button"
              size="sm"
              variant="outline"
              loading={decidir.isPending && decidir.variables === false}
              disabled={decidir.isPending}
              onClick={() => decidir.mutate(false)}
            >
              Sin factura
            </Button>
          )}
        </div>
      )}

      {(comprobantes.data?.length ?? 0) > 0 && (
        <ul className="space-y-2 border-t border-border pt-2">
          {comprobantes.data!.map((c) => (
            <li key={c.idComprobante} className="space-y-1 text-xs">
              <div className="flex items-center justify-between gap-2">
                <span>
                  <span className="font-medium">{c.etiqueta}</span>
                  {c.numeroFormateado && <span className="tabular-nums"> {c.numeroFormateado}</span>}
                  {c.ambiente === "HOMOLOGACION" && <span className="text-muted-foreground"> · prueba</span>}
                </span>
                <StatusBadge tono={COMPROBANTE_ESTADO_TONOS[c.estado]}>{COMPROBANTE_ESTADO_LABELS[c.estado]}</StatusBadge>
              </div>
              {c.cae && <p className="text-muted-foreground">CAE {c.cae}</p>}
              {c.ultimoError && c.estado !== "AUTORIZADO" && <p className="text-muted-foreground">{c.ultimoError}</p>}
              {c.estado === "AUTORIZADO" && (
                <Button type="button" size="sm" variant="outline" onClick={() => impresion.imprimir(c, actual)}>
                  <Printer />
                  Imprimir
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
      {impresion.nodo}
    </div>
  );
}
