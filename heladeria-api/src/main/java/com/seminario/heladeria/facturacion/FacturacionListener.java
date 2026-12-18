package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.notificacion.PedidoEstadoCambiadoEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * After the commit (a sale whose transaction failed is never invoiced): issues a requested
 * receipt and cancels the invoice of a cancelled order. Both run on the issuing thread.
 */
@Component
public class FacturacionListener {

    private final EmisorComprobantes emisor;

    public FacturacionListener(EmisorComprobantes emisor) {
        this.emisor = emisor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFacturaSolicitada(FacturaSolicitadaEvent evento) {
        emisor.encolar(evento.idComprobante());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEstadoCambiado(PedidoEstadoCambiadoEvent evento) {
        if (evento.nuevo() == EstadoPedido.CANCELADO) {
            emisor.pedidoCancelado(evento.idPedido());
        }
    }
}
