package com.seminario.heladeria.security;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests (no Spring context, no database) for the webhook signature validator
 * and the login rate limiter.
 */
class SeguridadUnitTest {

    private static final String SECRET = "secreto-de-prueba";

    private static String firmar(String manifest) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void firmaCorrecta_esValida() throws Exception {
        var validator = new MercadoPagoSignatureValidator(SECRET);
        String v1 = firmar("id:123;request-id:abc;ts:1700000000;");

        assertThat(validator.esValida("ts=1700000000,v1=" + v1, "abc", "123")).isTrue();
    }

    @Test
    void firmaAlterada_noEsValida() throws Exception {
        var validator = new MercadoPagoSignatureValidator(SECRET);
        String v1 = firmar("id:123;request-id:abc;ts:1700000000;");

        // same signature, different payment id
        assertThat(validator.esValida("ts=1700000000,v1=" + v1, "abc", "999")).isFalse();
        assertThat(validator.esValida(null, "abc", "123")).isFalse();
        assertThat(validator.esValida("v1=" + v1, "abc", "123")).isFalse();
    }

    @Test
    void sinSecreto_validacionDeshabilitada() {
        assertThat(new MercadoPagoSignatureValidator("").isEnabled()).isFalse();
        assertThat(new MercadoPagoSignatureValidator(SECRET).isEnabled()).isTrue();
    }

    @Test
    void login_bloqueaDespuesDeMaxIntentosYSeReiniciaConExito() {
        var limiter = new LoginRateLimiter(3, 60);

        for (int i = 0; i < 3; i++) {
            assertThat(limiter.estaBloqueado("1.1.1.1", "a@b.com")).isFalse();
            limiter.registrarFallo("1.1.1.1", "A@b.com ");
        }
        assertThat(limiter.estaBloqueado("1.1.1.1", "a@b.com")).isTrue();
        // other IP / other email are independent
        assertThat(limiter.estaBloqueado("2.2.2.2", "a@b.com")).isFalse();
        assertThat(limiter.estaBloqueado("1.1.1.1", "otro@b.com")).isFalse();

        limiter.reiniciar("1.1.1.1", "a@b.com");
        assertThat(limiter.estaBloqueado("1.1.1.1", "a@b.com")).isFalse();
    }
}
