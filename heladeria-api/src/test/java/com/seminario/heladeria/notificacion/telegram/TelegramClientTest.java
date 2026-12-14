package com.seminario.heladeria.notificacion.telegram;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** HTTP side of the Telegram client against a mock server: what is sent and how errors map. */
class TelegramClientTest {

    private static final String TOKEN = "123:SECRETO";
    private MockRestServiceServer server;
    private TelegramClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TelegramClient(TOKEN, "https://api.telegram.org", builder.build());
    }

    @Test
    void enviarMensaje_devuelveElId() {
        server.expect(requestTo("https://api.telegram.org/bot123:SECRETO/sendMessage"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.chat_id").value("-100123"))
                .andExpect(jsonPath("$.parse_mode").value("HTML"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":{\"message_id\":42}}", MediaType.APPLICATION_JSON));

        assertThat(client.enviarMensaje("-100123", "hola", null, null)).isEqualTo(42L);
        server.verify();
    }

    @Test
    void errorDeTelegram_noEsReintentableSiEsDeConfiguracionYNuncaMuestraElToken() {
        server.expect(requestTo("https://api.telegram.org/bot123:SECRETO/sendMessage"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: chat not found 123:SECRETO\"}"));

        assertThatThrownBy(() -> client.enviarMensaje("-1", "hola", null, null))
                .isInstanceOfSatisfying(TelegramException.class, e -> {
                    assertThat(e.isReintentable()).isFalse();
                    assertThat(e.getCodigo()).isEqualTo(400);
                    assertThat(e.getMessage()).contains("chat not found").doesNotContain("SECRETO");
                });
    }

    @Test
    void demasiadosPedidos_esReintentableConLaEsperaQuePideTelegram() {
        server.expect(requestTo("https://api.telegram.org/bot123:SECRETO/sendMessage"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error_code\":429,\"description\":\"Too Many Requests\",\"parameters\":{\"retry_after\":3}}"));

        assertThatThrownBy(() -> client.enviarMensaje("-1", "hola", null, null))
                .isInstanceOfSatisfying(TelegramException.class, e -> {
                    assertThat(e.isReintentable()).isTrue();
                    assertThat(e.getEsperarSegundos()).isEqualTo(3);
                });
    }

    @Test
    void editarConElMismoTexto_noEsError() {
        server.expect(requestTo("https://api.telegram.org/bot123:SECRETO/editMessageText"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: message is not modified\"}"));

        client.editarMensaje("-1", 5L, "igual");
        server.verify();
    }

    @Test
    void sinToken_noLlamaANadie() {
        TelegramClient sinToken = new TelegramClient("", "https://api.telegram.org", RestClient.create());

        assertThat(sinToken.configurado()).isFalse();
        assertThatThrownBy(() -> sinToken.enviarMensaje("-1", "hola", null, null))
                .isInstanceOf(TelegramException.class);
    }
}
