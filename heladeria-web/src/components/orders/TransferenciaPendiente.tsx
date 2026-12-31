"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Check, Copy, MessageCircle } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import type { PedidoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { linkWhatsapp, textoComprobante } from "@/lib/avisos-cliente";
import { useDatosTransferencia } from "@/hooks/use-datos-transferencia";
import { Button } from "@/components/ui/button";

/**
 * What the customer still has to do: transfer the total and tell the shop, which gets an alert to check the account.
 * The receipt by WhatsApp is still there to help find it.
 * `alternativa`: Mercado Pago failed and the transfer is plan B. The order is still a Mercado Pago one, so the API does
 * not take "Ya transferí" for it: the receipt goes by WhatsApp and the staff confirms it.
 */
export function TransferenciaPendiente({ order, alternativa = false }: { order: PedidoResponse; alternativa?: boolean }) {
  const { data } = useDatosTransferencia(true);
  const queryClient = useQueryClient();
  const avisar = useMutation({
    mutationFn: () => api.pedidos.avisarTransferencia(order.idPedido),
    onSuccess: () => toast.success("Le avisamos al local"),
    onError: (e) => toast.error(e instanceof Error ? e.message : "No pudimos avisarle al local. Probá de nuevo."),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ["orders"] }),
  });
  if (alternativa && !data) return null;

  return (
    <section aria-label="Datos para transferir" className="mt-4 space-y-3 rounded-2xl bg-secondary p-4 text-sm">
      {alternativa ? (
        <p>
          O transferí <strong className="text-base">{formatPrice(order.total)}</strong> y mandanos el comprobante por WhatsApp.
          Cuando lo confirmemos, empezamos a prepararlo.
        </p>
      ) : order.transferenciaAvisadaEn ? (
        <p role="status">
          <strong>Ya le avisamos al local.</strong> Alguien va a revisar la cuenta y, cuando vea tus {formatPrice(order.total)},
          empezamos a preparar tu pedido.
        </p>
      ) : order.transferenciaNoVistaEn ? (
        <p role="status">
          <strong>Todavía no vemos tu transferencia de {formatPrice(order.total)}.</strong> Fijate que haya salido y avisanos de
          nuevo. Tu pedido sigue reservado.
        </p>
      ) : (
        <p>
          Transferí <strong className="text-base">{formatPrice(order.total)}</strong> y tocá <strong>Ya transferí</strong>.
          Cuando lo confirmemos, empezamos a prepararlo.
        </p>
      )}
      {data && (
        <>
          <dl className="space-y-1.5">
            {data.alias && <Dato nombre="Alias" valor={data.alias} copiable />}
            {data.cbu && <Dato nombre="CBU" valor={data.cbu} copiable />}
            {data.titular && <Dato nombre="Titular" valor={data.titular} />}
          </dl>
          {!alternativa && !order.transferenciaAvisadaEn && (
            <Button className="w-full rounded-full" loading={avisar.isPending} onClick={() => avisar.mutate()}>
              <Check className="size-4" />
              {order.transferenciaNoVistaEn ? "Avisar de nuevo" : "Ya transferí"}
            </Button>
          )}
          <Button asChild variant="outline" className="w-full rounded-full">
            <a href={linkWhatsapp(data.whatsapp, textoComprobante(order))} target="_blank" rel="noopener noreferrer">
              <MessageCircle className="size-4" />
              Enviar por WhatsApp
            </a>
          </Button>
        </>
      )}
    </section>
  );
}

function Dato({ nombre, valor, copiable = false }: { nombre: string; valor: string; copiable?: boolean }) {
  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(valor);
      toast.success(`${nombre} copiado`);
    } catch {
      toast.error("No se pudo copiar. Mantené apretado el texto para copiarlo.");
    }
  };
  return (
    <div className="flex items-center justify-between gap-3">
      <div className="min-w-0">
        <dt className="text-xs text-muted-foreground">{nombre}</dt>
        <dd className="break-all font-semibold">{valor}</dd>
      </div>
      {copiable && (
        <Button type="button" variant="ghost" size="sm" onClick={copiar} aria-label={`Copiar ${nombre}`}>
          <Copy className="size-4" />
          Copiar
        </Button>
      )}
    </div>
  );
}
