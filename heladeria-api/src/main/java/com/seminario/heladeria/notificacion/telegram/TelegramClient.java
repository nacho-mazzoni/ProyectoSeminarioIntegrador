package com.seminario.heladeria.notificacion.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thin Telegram Bot API client on Spring's {@link RestClient} (no extra dependency). Only the API
 * goes out to {@code api.telegram.org}, so it works from a local network without HTTPS.
 * The token is part of the URL: it is never logged nor put in exception messages.
 */
@Component
public class TelegramClient {

    private final String token;
    private final String apiUrl;
    private final RestClient rest;
    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired
    public TelegramClient(@Value("${app.telegram.bot-token:}") String token,
                          @Value("${app.telegram.api-url:https://api.telegram.org}") String apiUrl,
                          RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        // Long polling waits up to 25 s for an update.
        factory.setReadTimeout(Duration.ofSeconds(40));
        this.token = token == null ? "" : token.trim();
        this.apiUrl = apiUrl.replaceAll("/+$", "");
        this.rest = builder.requestFactory(factory).build();
    }

    /** For tests: a client already bound to a mock server. */
    TelegramClient(String token, String apiUrl, RestClient rest) {
        this.token = token;
        this.apiUrl = apiUrl;
        this.rest = rest;
    }

    public boolean configurado() {
        return !token.isEmpty();
    }

    /** Sends a message (HTML). Returns its message_id. */
    public long enviarMensaje(String chatId, String html, Object tecladoInline, Long responderA) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", chatId);
        body.put("text", html);
        body.put("parse_mode", "HTML");
        body.put("disable_web_page_preview", true);
        if (tecladoInline != null) body.put("reply_markup", tecladoInline);
        if (responderA != null) {
            body.put("reply_parameters", Map.of("message_id", responderA, "allow_sending_without_reply", true));
        }
        return llamar("sendMessage", body).path("message_id").asLong();
    }

    /** Replaces the text of a sent message; without a keyboard the old buttons go away. */
    public void editarMensaje(String chatId, long idMensaje, String html) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", chatId);
        body.put("message_id", idMensaje);
        body.put("text", html);
        body.put("parse_mode", "HTML");
        body.put("disable_web_page_preview", true);
        try {
            llamar("editMessageText", body);
        } catch (TelegramException e) {
            // Editing twice with the same text is not an error for us.
            if (e.getMessage() == null || !e.getMessage().contains("message is not modified")) throw e;
        }
    }

    /** The small toast Telegram shows to whoever pressed an inline button. */
    public void responderBoton(String idCallback, String texto) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("callback_query_id", idCallback);
        if (texto != null) body.put("text", texto);
        body.put("show_alert", texto != null && texto.length() > 60);
        llamar("answerCallbackQuery", body);
    }

    /** Long polling: waits up to {@code timeoutSegundos} for button presses after {@code offset}. */
    public JsonNode obtenerActualizaciones(long offset, int timeoutSegundos) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offset", offset);
        body.put("timeout", timeoutSegundos);
        body.put("allowed_updates", List.of("callback_query"));
        return llamar("getUpdates", body);
    }

    JsonNode llamar(String metodo, Map<String, Object> body) {
        if (!configurado()) {
            throw new TelegramException("Telegram no está configurado", 0, false, 0);
        }
        JsonNode respuesta;
        try {
            respuesta = rest.post()
                    // A ready URI: a template variable would encode the ":" of the token.
                    .uri(URI.create(apiUrl + "/bot" + token + "/" + metodo))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((req, res) -> {
                        try {
                            return mapper.readTree(res.getBody());
                        } catch (IOException e) {
                            throw new TelegramException("Respuesta ilegible de Telegram (HTTP " + res.getStatusCode().value() + ")",
                                    res.getStatusCode().value(), res.getStatusCode().is5xxServerError(), 0);
                        }
                    });
        } catch (TelegramException e) {
            throw e;
        } catch (RestClientException e) {
            // Network problem: the message of the cause may contain the URL (and the token).
            throw new TelegramException("No se pudo conectar con Telegram en " + metodo + ": " + sinToken(e.getMessage()), 0, true, 0);
        }
        if (respuesta == null || !respuesta.path("ok").asBoolean(false)) {
            int codigo = respuesta == null ? 0 : respuesta.path("error_code").asInt(0);
            String descripcion = respuesta == null ? "sin respuesta" : respuesta.path("description").asText("error desconocido");
            int esperar = respuesta == null ? 0 : respuesta.path("parameters").path("retry_after").asInt(0);
            boolean reintentable = codigo == 0 || codigo == 429 || codigo >= 500;
            throw new TelegramException("Telegram " + metodo + " falló (" + codigo + "): " + sinToken(descripcion),
                    codigo, reintentable, esperar);
        }
        return respuesta.path("result");
    }

    private String sinToken(String texto) {
        if (texto == null) return "";
        return token.isEmpty() ? texto : texto.replace(token, "***");
    }
}
