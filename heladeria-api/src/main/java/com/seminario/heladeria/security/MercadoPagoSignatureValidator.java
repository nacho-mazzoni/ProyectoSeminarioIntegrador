package com.seminario.heladeria.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Validates the {@code x-signature} header Mercado Pago sends with webhook notifications.
 * Manifest format: {@code id:<data.id>;request-id:<x-request-id>;ts:<ts>;}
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
        if (xSignature == null || dataId == null || dataId.isBlank()) {
            return false;
        }

        String ts = null;
        String v1 = null;
        for (String part : xSignature.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) continue;
            String key = kv[0].trim();
            if ("ts".equals(key)) ts = kv[1].trim();
            else if ("v1".equals(key)) v1 = kv[1].trim();
        }
        if (ts == null || v1 == null) {
            return false;
        }

        StringBuilder manifest = new StringBuilder();
        manifest.append("id:").append(dataId.toLowerCase(Locale.ROOT)).append(';');
        if (xRequestId != null && !xRequestId.isBlank()) {
            manifest.append("request-id:").append(xRequestId).append(';');
        }
        manifest.append("ts:").append(ts).append(';');

        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String esperado = HexFormat.of().formatHex(mac.doFinal(manifest.toString().getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    esperado.getBytes(StandardCharsets.UTF_8),
                    v1.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.error("Error validando firma de Mercado Pago", e);
            return false;
        }
    }
}
