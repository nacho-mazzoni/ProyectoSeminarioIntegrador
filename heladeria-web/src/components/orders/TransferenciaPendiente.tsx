"use client";

import { Check, MessageCircle } from "lucide-react";
import type { PedidoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { linkWhatsapp, textoComprobante } from "@/lib/avisos-cliente";
import { useAvisarTransferencia } from "@/hooks/use-avisar-transferencia";
import { useDatosTransferencia } from "@/hooks/use-datos-transferencia";
import { DatosCuenta } from "@/components/orders/DatosCuenta";
import { Button } from "@/components/ui/button";

/**
 * What the customer still has to do: transfer the total and tell the shop, which gets an alert to check the account.
 * The receipt by WhatsApp is still there to help find it.
 */
export function TransferenciaPendiente({ order, alternativa = false }: { order: PedidoResponse; /** Mercado Pago failed: the transfer is plan B, and only the receipt tells the shop. */ alternativa?: boolean }) {
  const { data } = useDatosTransferencia(true);
  const avisar = useAvisarTransferencia(order.idPedido);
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
          <DatosCuenta datos={data} />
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
