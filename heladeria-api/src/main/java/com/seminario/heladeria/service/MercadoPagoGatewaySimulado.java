package com.seminario.heladeria.service;

import com.seminario.heladeria.repository.PedidoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Simulated Mercado Pago for the end-to-end tests (profile {@code e2e}, never together with {@code prod}).
 * Nothing leaves the machine:
 * <ul>
 *   <li>the "checkout" link sends the buyer straight back to the store ({@code app.e2e.url-retorno-pago});</li>
 *   <li>a notification with payment id {@code N} means "order N was paid" and one with {@code -N} means
 *       "order N was rejected", so a test drives the real webhook ({@code POST /api/pagos/notificacion}) and the
 *       whole payment flow runs as in production.</li>
 * </ul>
 */
@Slf4j
@Primary
@Component
@Profile("e2e & !prod")
public class MercadoPagoGatewaySimulado extends MercadoPagoGateway {

    private final PedidoRepository pedidoRepository;
    private final String urlRetorno;

    public MercadoPagoGatewaySimulado(PedidoRepository pedidoRepository,
                                      @Value("${app.e2e.url-retorno-pago:http://localhost:3100/orders}") String urlRetorno) {
        this.pedidoRepository = pedidoRepository;
        this.urlRetorno = urlRetorno;
        log.warn("Mercado Pago SIMULADO (perfil e2e): ningún pago es real. No usar fuera de las pruebas.");
    }

    @Override
    public String crearPreferencia(Long idPedido, BigDecimal total, String notificationUrl, OffsetDateTime expiracion) {
        return urlRetorno + "?pago-simulado=" + idPedido;
    }

    @Override
    public PagoMP obtenerPago(Long paymentId) {
        long idPedido = Math.abs(paymentId);
        return pedidoRepository.findById(idPedido)
                .map(p -> new PagoMP(paymentId > 0 ? "approved" : "rejected", String.valueOf(idPedido), p.getTotal()))
                .orElse(new PagoMP("rejected", null, null));
    }
}
