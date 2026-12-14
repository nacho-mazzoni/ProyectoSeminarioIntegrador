package com.seminario.heladeria.notificacion.cliente;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.notificacion.CanalCliente;
import lombok.extern.slf4j.Slf4j;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional (plan, phase 5): automatic WhatsApp through Meta's official Cloud API. Off unless
 * {@code WHATSAPP_TOKEN} and {@code WHATSAPP_PHONE_NUMBER_ID} are set, and only for customers who
 * gave their number and explicit consent. Messages the business starts must be approved
 * templates: {{1}} is the order ("#123") and, in the cancellation one, {{2}} the reason.
 *
 * <p>Meta may charge for business-initiated messages outside the 24 h window that opens when the
 * customer writes first (the "Seguí tu pedido por WhatsApp" button helps open it). Never use
 * unofficial libraries: they break WhatsApp's terms and the number can be banned.</p>
 */
@Slf4j
@Component
public class WhatsAppNotificador implements CanalCliente {

    private final String token;
    private final String phoneNumberId;
    private final String apiUrl;
    private final String idioma;
    private final Map<TipoNotificacion, String> plantillas;
    private final RestClient rest;
    private final int reintentos;
    private final long esperaInicialMs;
    private final ObjectMapper mapper = new ObjectMapper();

    @Autowired
    public WhatsAppNotificador(@Value("${app.whatsapp.token:}") String token,
                               @Value("${app.whatsapp.phone-number-id:}") String phoneNumberId,
                               @Value("${app.whatsapp.api-url:https://graph.facebook.com}") String apiUrl,
                               @Value("${app.whatsapp.api-version:v21.0}") String apiVersion,
                               @Value("${app.whatsapp.idioma:es_AR}") String idioma,
                               @Value("${app.whatsapp.plantillas.aceptado:pedido_aceptado}") String aceptado,
                               @Value("${app.whatsapp.plantillas.listo:pedido_listo}") String listo,
                               @Value("${app.whatsapp.plantillas.en-camino:pedido_en_camino}") String enCamino,
                               @Value("${app.whatsapp.plantillas.cancelado:pedido_cancelado}") String cancelado,
                               @Value("${app.avisos-cliente.reintentos:3}") int reintentos,
                               @Value("${app.avisos-cliente.espera-inicial-ms:1000}") long esperaInicialMs,
                               RestClient.Builder builder) {
        this(token, phoneNumberId, apiUrl.replaceAll("/+$", "") + "/" + apiVersion, idioma,
                Map.of(TipoNotificacion.ACEPTADO, aceptado, TipoNotificacion.LISTO, listo,
                        TipoNotificacion.EN_CAMINO, enCamino, TipoNotificacion.CANCELADO, cancelado),
                reintentos, esperaInicialMs, builder.requestFactory(fabrica()).build());
    }

    /** For tests: a client bound to a mock server. */
    WhatsAppNotificador(String token, String phoneNumberId, String apiUrl, String idioma,
                        Map<TipoNotificacion, String> plantillas, int reintentos, long esperaInicialMs, RestClient rest) {
        this.token = token == null ? "" : token.trim();
        this.phoneNumberId = phoneNumberId == null ? "" : phoneNumberId.trim();
        this.apiUrl = apiUrl;
        this.idioma = idioma;
        this.plantillas = plantillas;
        this.reintentos = Math.max(1, reintentos);
        this.esperaInicialMs = esperaInicialMs;
        this.rest = rest;
    }

    private static SimpleClientHttpRequestFactory fabrica() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return factory;
    }

    @Override
    public CanalNotificacion canal() {
        return CanalNotificacion.WHATSAPP;
    }

    @Override
    public boolean activo() {
        return !token.isEmpty() && !phoneNumberId.isEmpty();
    }

    @Override
    public boolean aplica(AvisoClienteResponse aviso) {
        return aviso.aceptaWhatsapp() && aviso.telefonoWhatsapp() != null;
    }

    @Override
    public String enviar(AvisoClienteResponse aviso, TipoNotificacion tipo) throws Exception {
        String plantilla = plantillas.get(tipo);
        if (plantilla == null || plantilla.isBlank()) {
            throw new IllegalStateException("No hay plantilla de WhatsApp para " + tipo);
        }
        List<Map<String, Object>> parametros = new ArrayList<>();
        parametros.add(Map.of("type", "text", "text", aviso.etiqueta()));
        if (tipo == TipoNotificacion.CANCELADO) {
            String motivo = aviso.motivo() == null || aviso.motivo().isBlank() ? "sin motivo informado" : aviso.motivo().trim();
            parametros.add(Map.of("type", "text", "text", motivo));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messaging_product", "whatsapp");
        body.put("to", aviso.telefonoWhatsapp().replace("+", ""));
        body.put("type", "template");
        body.put("template", Map.of(
                "name", plantilla,
                "language", Map.of("code", idioma),
                "components", List.of(Map.of("type", "body", "parameters", parametros))));

        long espera = esperaInicialMs;
        for (int intento = 1; ; intento++) {
            try {
                return llamar(body);
            } catch (WhatsAppException e) {
                if (!e.reintentable || intento >= reintentos) throw e;
                log.warn("WhatsApp del pedido {}: intento {} fallido, reintento en {} ms ({})",
                        aviso.idPedido(), intento, espera, e.getMessage());
                esperar(espera);
                espera *= 2;
            }
        }
    }

    /** Overridable in tests. */
    protected void esperar(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    private String llamar(Map<String, Object> body) {
        record Respuesta(int status, JsonNode json) {}
        Respuesta r;
        try {
            r = rest.post()
                    .uri(URI.create(apiUrl + "/" + phoneNumberId + "/messages"))
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((req, res) -> {
                        int status = res.getStatusCode().value();
                        try {
                            return new Respuesta(status, mapper.readTree(res.getBody()));
                        } catch (IOException e) {
                            return new Respuesta(status, null);
                        }
                    });
        } catch (RestClientException e) {
            throw new WhatsAppException("No se pudo conectar con WhatsApp: " + sinToken(e.getMessage()), true);
        }
        if (r.status() >= 200 && r.status() < 300 && r.json() != null) {
            return r.json().path("messages").path(0).path("id").asText(null);
        }
        String detalle = r.json() == null ? "" : r.json().path("error").path("message").asText("");
        throw new WhatsAppException("WhatsApp respondió " + r.status() + ": " + sinToken(detalle),
                r.status() == 429 || r.status() >= 500);
    }

    private String sinToken(String texto) {
        if (texto == null) return "";
        return token.isEmpty() ? texto : texto.replace(token, "***");
    }

    static class WhatsAppException extends RuntimeException {
        final boolean reintentable;

        WhatsAppException(String mensaje, boolean reintentable) {
            super(mensaje);
            this.reintentable = reintentable;
        }
    }
}
