package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.TipoNotificacion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EmailPlantillaTest {

    static AvisoClienteResponse aviso(String entrega, String estado, String motivo) {
        return new AvisoClienteResponse(123L, "RH-ABC", Instant.parse("2026-12-12T18:00:00Z"), entrega, "Centro",
                "delivery".equals(entrega) ? "San Martín 100" : null,
                List.of("1 × Pote 1/4 Kg (Chocolate, Dulce de leche)", "2 × Palito de Agua (Limón)"),
                new BigDecimal("12500.00"), "efectivo", estado, motivo, 2L, "cliente@test.com",
                "+5493512345678", true, false);
    }

    @Test
    void aceptado_retiro() {
        EmailPlantilla.Email e = EmailPlantilla.armar(aviso("retiro", "EN_PREPARACION", null),
                TipoNotificacion.ACEPTADO, "http://192.168.0.10:3000/orders");
        assertThat(e.asunto()).isEqualTo("¡Aceptamos tu pedido #123!");
        assertThat(e.texto())
                .contains("Ya lo estamos preparando. Te avisamos cuando esté listo para retirar.")
                .contains("- 1 × Pote 1/4 Kg (Chocolate, Dulce de leche)")
                .contains("Total: $ 12.500")
                .contains("Retiro en el local")
                .contains("Seguí tu pedido: http://192.168.0.10:3000/orders");
        assertThat(e.html()).contains("href=\"http://192.168.0.10:3000/orders\"").contains("#BD8B5A").doesNotContain("%s");
    }

    @Test
    void enCamino_conDireccion_ySinLink() {
        EmailPlantilla.Email e = EmailPlantilla.armar(aviso("delivery", "EN_CAMINO", null), TipoNotificacion.EN_CAMINO, null);
        assertThat(e.asunto()).isEqualTo("Tu pedido #123 está en camino");
        assertThat(e.texto()).contains("Ya salió para San Martín 100.").doesNotContain("Seguí tu pedido");
        assertThat(e.html()).doesNotContain("Seguí tu pedido</a>");
    }

    @Test
    void cancelado_conMotivoEscapado_yBandaTerracota() {
        EmailPlantilla.Email e = EmailPlantilla.armar(aviso("retiro", "CANCELADO", "Sin <b>stock</b> & \"chau\""),
                TipoNotificacion.CANCELADO, null);
        assertThat(e.asunto()).isEqualTo("Cancelamos tu pedido #123");
        assertThat(e.texto()).contains("Tuvimos que cancelarlo. Motivo: Sin <b>stock</b> & \"chau\"");
        assertThat(e.html())
                .contains("Sin &lt;b&gt;stock&lt;/b&gt; &amp; &quot;chau&quot;")
                .doesNotContain("<b>stock</b>")
                .contains("#9C4429");
    }

    @Test
    void rechazado_hablaDelPago() {
        EmailPlantilla.Email e = EmailPlantilla.armar(aviso("retiro", "RECHAZADO", null), TipoNotificacion.CANCELADO, null);
        assertThat(e.asunto()).isEqualTo("No pudimos cobrar tu pedido #123");
        assertThat(e.texto()).contains("El pago no se acreditó");
    }

    @Test
    void precio() {
        assertThat(TextosCliente.precio(new BigDecimal("12500.00"))).isEqualTo("$ 12.500");
        assertThat(TextosCliente.precio(new BigDecimal("1234.5"))).isEqualTo("$ 1.234,50");
        assertThat(TextosCliente.precio(new BigDecimal("800"))).isEqualTo("$ 800");
    }
}
