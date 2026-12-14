package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.TipoNotificacion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WhatsAppNotificadorTest {

    private MockRestServiceServer server;
    private WhatsAppNotificador notificador;

    private static AvisoClienteResponse aviso(boolean acepta, String telefono, String motivo) {
        return new AvisoClienteResponse(123L, "RH-1", Instant.now(), "retiro", null, null, List.of("1 × Palito"),
                BigDecimal.TEN, "efectivo", "CANCELADO", motivo, 2L, "c@test.com", telefono, true, acepta);
    }

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        notificador = new WhatsAppNotificador("tok-secreto", "555", "https://graph.test/v21.0", "es_AR",
                Map.of(TipoNotificacion.ACEPTADO, "pedido_aceptado", TipoNotificacion.CANCELADO, "pedido_cancelado"),
                2, 0, builder.build()) {
            @Override
            protected void esperar(long ms) { /* no waiting in tests */ }
        };
    }

    @Test
    void soloConConsentimientoYNumero() {
        assertThat(notificador.activo()).isTrue();
        assertThat(notificador.aplica(aviso(true, "+5493512345678", null))).isTrue();
        assertThat(notificador.aplica(aviso(false, "+5493512345678", null))).isFalse();
        assertThat(notificador.aplica(aviso(true, null, null))).isFalse();
    }

    @Test
    void mandaLaPlantillaConElPedidoYElMotivo() throws Exception {
        server.expect(requestTo("https://graph.test/v21.0/555/messages"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer tok-secreto"))
                .andExpect(jsonPath("$.to").value("5493512345678"))
                .andExpect(jsonPath("$.template.name").value("pedido_cancelado"))
                .andExpect(jsonPath("$.template.language.code").value("es_AR"))
                .andExpect(jsonPath("$.template.components[0].parameters[0].text").value("#123"))
                .andExpect(jsonPath("$.template.components[0].parameters[1].text").value("Sin stock"))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid.X\"}]}", MediaType.APPLICATION_JSON));

        String id = notificador.enviar(aviso(true, "+5493512345678", "Sin stock"), TipoNotificacion.CANCELADO);

        assertThat(id).isEqualTo("wamid.X");
        server.verify();
    }

    @Test
    void reintentaAnte5xx_yNoMuestraElToken() {
        server.expect(times(2), requestTo("https://graph.test/v21.0/555/messages"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"caído tok-secreto\"}}"));

        assertThatThrownBy(() -> notificador.enviar(aviso(true, "+5493512345678", null), TipoNotificacion.ACEPTADO))
                .hasMessageContaining("503")
                .hasMessageNotContaining("tok-secreto");
        server.verify();
    }

    @Test
    void sinConfiguracion_apagado() {
        WhatsAppNotificador apagado = new WhatsAppNotificador("", "", "https://graph.test/v21.0", "es_AR",
                Map.of(), 1, 0, RestClient.create());
        assertThat(apagado.activo()).isFalse();
    }
}
