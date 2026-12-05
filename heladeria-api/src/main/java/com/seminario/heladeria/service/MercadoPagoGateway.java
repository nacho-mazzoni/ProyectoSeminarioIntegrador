package com.seminario.heladeria.service;

import com.mercadopago.client.payment.PaymentClient;
import com.mercadopago.client.preference.PreferenceClient;
import com.mercadopago.client.preference.PreferenceItemRequest;
import com.mercadopago.client.preference.PreferenceRequest;
import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.mercadopago.resources.payment.Payment;
import com.mercadopago.resources.preference.Preference;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Thin wrapper around the Mercado Pago SDK so services can be unit tested with mocks.
 */
@Component
public class MercadoPagoGateway {

    public record PagoMP(String status, String externalReference, BigDecimal transactionAmount) {}

    public String crearPreferencia(Long idPedido, BigDecimal total, String notificationUrl,
                                   OffsetDateTime expiracion) throws MPException, MPApiException {
        PreferenceItemRequest item = PreferenceItemRequest.builder()
                .title("Pedido #" + idPedido)
                .quantity(1)
                .unitPrice(total)
                .currencyId("ARS")
                .build();

        var builder = PreferenceRequest.builder()
                .items(List.of(item))
                .externalReference(idPedido.toString())
                .expires(true)
                .expirationDateTo(expiracion);

        if (notificationUrl != null && !notificationUrl.isBlank()) {
            builder.notificationUrl(notificationUrl);
        }

        Preference preference = new PreferenceClient().create(builder.build());
        return preference.getInitPoint();
    }

    public PagoMP obtenerPago(Long paymentId) throws MPException, MPApiException {
        Payment payment = new PaymentClient().get(paymentId);
        return new PagoMP(payment.getStatus(), payment.getExternalReference(), payment.getTransactionAmount());
    }
}
