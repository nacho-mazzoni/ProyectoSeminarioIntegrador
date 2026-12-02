package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.Pago;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Cancels orders whose Mercado Pago payment was never approved once the checkout
 * preference has expired, so their stock goes back on sale.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class PagoExpiracionJob {

    /** Extra margin over the preference TTL, for payments that finish right at the deadline. */
    private static final int MARGEN_MINUTOS = 5;

    private final PagoService pagoService;
    private final PedidoService pedidoService;

    public PagoExpiracionJob(PagoService pagoService, PedidoService pedidoService) {
        this.pagoService = pagoService;
        this.pedidoService = pedidoService;
    }

    @Scheduled(fixedDelayString = "${mercadopago.expiracion-check-ms:600000}", initialDelay = 60_000)
    public void cancelarPagosVencidos() {
        Instant limite = Instant.now()
                .minus(pagoService.getPreferenceTtlMinutes() + MARGEN_MINUTOS, ChronoUnit.MINUTES);
        List<Pago> vencidos = pagoService.findPagosMPVencidos(limite);

        for (Pago pago : vencidos) {
            try {
                if (pedidoService.cancelarPorPagoVencido(pago.getIdPago())) {
                    log.info("Pago {} vencido: pedido cancelado y stock repuesto", pago.getIdPago());
                }
            } catch (Exception e) {
                log.error("No se pudo cancelar el pedido del pago {} vencido", pago.getIdPago(), e);
            }
        }
    }
}
