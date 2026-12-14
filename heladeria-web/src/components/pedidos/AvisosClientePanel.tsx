"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { MessageCircle } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import type { PedidoResponse } from "@/lib/types";
import { ultimoEstado } from "@/lib/pedidos-utils";
import { nombreCorto } from "@/lib/avisos-utils";
import {
  ETIQUETA_AVISO,
  ETIQUETA_CANAL,
  avisoSugerido,
  formatearWhatsapp,
  linkWhatsapp,
  textoWhatsapp,
} from "@/lib/avisos-cliente";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

const hora = (iso: string) => new Date(iso).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" });

/**
 * "Avisos al cliente" inside the order panel: which alerts reached the customer (e-mail, push,
 * WhatsApp) and the one-click WhatsApp: it opens the shop's WhatsApp with the text already
 * written (wa.me, free) and records who sent it.
 */
export function AvisosClientePanel({ pedido }: { pedido: PedidoResponse }) {
  const qc = useQueryClient();
  const estado = ultimoEstado(pedido);
  const clave = ["admin-order-avisos", pedido.idPedido, estado];
  const { data, isLoading, isError } = useQuery({
    queryKey: clave,
    queryFn: () => api.admin.pedidos.avisos(pedido.idPedido),
    // E-mails go out a moment after the change: look again for a while.
    refetchInterval: 15_000,
  });
  const registrar = useMutation({
    mutationFn: (tipo: NonNullable<ReturnType<typeof avisoSugerido>>) => api.admin.pedidos.avisoWhatsapp(pedido.idPedido, tipo),
    onSuccess: (r) => qc.setQueryData(clave, r),
    onError: (e) => toast.error(e instanceof Error ? e.message : "No se pudo registrar el aviso"),
  });

  if (isLoading) return <p className="text-xs text-muted-foreground">Cargando avisos…</p>;
  if (isError || !data) return null;

  const sugerido = avisoSugerido(pedido);
  const yaAvisado = sugerido
    ? data.avisos.find((a) => a.canal === "WHATSAPP_MANUAL" && a.tipo === sugerido)
    : undefined;

  return (
    <div className="space-y-2">
      {data.avisos.length > 0 ? (
        <ul className="space-y-1 text-xs">
          {data.avisos.map((a) => (
            <li key={`${a.canal}-${a.tipo}`} className="flex items-baseline justify-between gap-2">
              <span>
                <span className="font-medium">{ETIQUETA_CANAL[a.canal] ?? a.canal}</span>
                {" · "}
                {ETIQUETA_AVISO[a.tipo] ?? a.tipo}
                {a.operador && <span className="text-muted-foreground"> · {nombreCorto(a.operador)}</span>}
                {a.estado === "FALLIDO" && <span className="font-medium text-terracota"> · no salió</span>}
                {a.estado === "PENDIENTE" && <span className="text-muted-foreground"> · enviando…</span>}
              </span>
              <span className="tabular-nums text-muted-foreground">{hora(a.fecha)}</span>
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-xs text-muted-foreground">
          {data.aceptaAvisosEmail ? "Todavía no se le avisó nada." : "Pidió no recibir mails."}
        </p>
      )}

      {sugerido && (
        data.telefonoWhatsapp ? (
          <div className="space-y-1">
            <Button asChild variant="outline" className="w-full" disabled={registrar.isPending}>
              <a
                href={linkWhatsapp(data.telefonoWhatsapp, textoWhatsapp(sugerido, pedido))}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => registrar.mutate(sugerido)}
              >
                <MessageCircle />
                {yaAvisado ? "Avisar de nuevo por WhatsApp" : `Avisar por WhatsApp: ${ETIQUETA_AVISO[sugerido].toLowerCase()}`}
              </a>
            </Button>
            <p className={cn("text-xs text-muted-foreground", yaAvisado && "font-medium text-foreground")}>
              {yaAvisado
                ? `Avisado por WhatsApp ${hora(yaAvisado.fecha)}${yaAvisado.operador ? ` · ${nombreCorto(yaAvisado.operador)}` : ""}`
                : formatearWhatsapp(data.telefonoWhatsapp)}
            </p>
          </div>
        ) : (
          <Button variant="outline" className="w-full" disabled title="El cliente no cargó su WhatsApp">
            <MessageCircle />
            Sin WhatsApp: el cliente no lo cargó
          </Button>
        )
      )}
    </div>
  );
}
