"use client";

import { Copy, MessageCircle } from "lucide-react";
import { toast } from "sonner";
import type { PedidoResponse } from "@/lib/types";
import { formatPrice } from "@/lib/cart-utils";
import { linkWhatsapp, textoComprobante } from "@/lib/avisos-cliente";
import { useDatosTransferencia } from "@/hooks/use-datos-transferencia";
import { Button } from "@/components/ui/button";

/** What the customer still has to do: transfer the total and send the receipt by WhatsApp. */
export function TransferenciaPendiente({ order, alternativa = false }: { order: PedidoResponse; /** Mercado Pago failed: the transfer is plan B. */ alternativa?: boolean }) {
  const { data } = useDatosTransferencia(true);
  if (alternativa && !data) return null;

  return (
    <section aria-label="Datos para transferir" className="mt-4 space-y-3 rounded-2xl bg-secondary p-4 text-sm">
      <p>
        {alternativa ? "O transferí" : "Transferí"} <strong className="text-base">{formatPrice(order.total)}</strong> y mandanos el comprobante por WhatsApp.
        Cuando lo confirmemos, empezamos a prepararlo.
      </p>
      {data && (
        <>
          <dl className="space-y-1.5">
            {data.alias && <Dato nombre="Alias" valor={data.alias} copiable />}
            {data.cbu && <Dato nombre="CBU" valor={data.cbu} copiable />}
            {data.titular && <Dato nombre="Titular" valor={data.titular} />}
          </dl>
          <Button asChild className="w-full rounded-full">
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
