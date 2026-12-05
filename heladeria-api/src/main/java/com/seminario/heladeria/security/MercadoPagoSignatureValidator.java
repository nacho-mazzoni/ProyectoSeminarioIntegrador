package com.seminario.heladeria.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Validates the {@code x-signature} header Mercado Pago sends with webhook notifications,
 * using the secret configured in {@code MP_WEBHOOK_SECRET}. The HMAC itself is computed by
 * {@link MercadoPagoWebhookSignature}.
 *
 * <p>When no secret is configured the signature is not checked; this is safe because the
 * payment is always re-read from the Mercado Pago API before changing any order.</p>
 */
@Slf4j
@Component
public class MercadoPagoSignatureValidator {

    private final String secret;

    public MercadoPagoSignatureValidator(@Value("${mercadopago.webhook-secret:}") String secret) {
        this.secret = secret == null ? "" : secret.trim();
        if (this.secret.isEmpty()) {
            log.warn("MP_WEBHOOK_SECRET no configurado: no se valida la firma de los webhooks de Mercado Pago "
                    + "(los pagos igual se verifican contra la API de Mercado Pago)");
        }
    }

    public boolean isEnabled() {
        return !secret.isEmpty();
    }

    public boolean esValida(String xSignature, String xRequestId, String dataId) {
        if (dataId == null || dataId.isBlank()) {
            return false;
        }
        // Mercado Pago signs alphanumeric ids in lowercase.
        return MercadoPagoWebhookSignature.isValid(
                xSignature, xRequestId, dataId.toLowerCase(Locale.ROOT), secret);
    }
}
