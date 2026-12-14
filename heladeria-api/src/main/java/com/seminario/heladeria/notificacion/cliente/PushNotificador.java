package com.seminario.heladeria.notificacion.cliente;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.PushSuscripcion;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.notificacion.CanalCliente;
import com.seminario.heladeria.repository.PushSuscripcionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Customer alerts as Web Push notifications (free; the phone shows them even with the browser
 * closed). Needs the VAPID keys ({@code npm run vapid} in heladeria-web) and a site served over
 * HTTPS (or http://localhost). Subscriptions the push service reports as gone (404/410) are deleted.
 */
@Slf4j
@Component
public class PushNotificador implements CanalCliente {

    /** How long the push service keeps an undelivered notification (the phone may be offline). */
    private static final int TTL_SEGUNDOS = 6 * 60 * 60;

    private final PushSuscripcionRepository suscripciones;
    private final ObjectMapper objectMapper;
    private final String clavePublica;
    private final String clavePrivada;
    private final String subject;
    private final boolean activo;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public PushNotificador(PushSuscripcionRepository suscripciones,
                           ObjectMapper objectMapper,
                           @Value("${app.push.vapid-public-key:}") String clavePublica,
                           @Value("${app.push.vapid-private-key:}") String clavePrivada,
                           @Value("${app.push.vapid-subject:mailto:avisos@rumbahabana.local}") String subject) {
        this.suscripciones = suscripciones;
        this.objectMapper = objectMapper;
        this.clavePublica = clavePublica == null ? "" : clavePublica.trim();
        this.clavePrivada = clavePrivada == null ? "" : clavePrivada.trim();
        this.subject = subject;
        boolean ok = false;
        if (!this.clavePublica.isEmpty() && !this.clavePrivada.isEmpty()) {
            try {
                WebPush.validarClaves(this.clavePublica, this.clavePrivada);
                ok = true;
            } catch (Exception e) {
                log.error("Push: las claves VAPID no son válidas, el canal queda apagado ({})", e.getMessage());
            }
        }
        this.activo = ok;
    }

    @Override
    public CanalNotificacion canal() {
        return CanalNotificacion.PUSH;
    }

    @Override
    public boolean activo() {
        return activo;
    }

    /** The public key the browser needs to subscribe; null when push is not configured. */
    public String clavePublica() {
        return activo ? clavePublica : null;
    }

    @Override
    public boolean aplica(AvisoClienteResponse aviso) {
        return aviso.idCliente() != null && suscripciones.existsByIdCliente(aviso.idCliente());
    }

    @Override
    public String enviar(AvisoClienteResponse aviso, TipoNotificacion tipo) throws Exception {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("titulo", TextosCliente.titulo(aviso, tipo));
        datos.put("cuerpo", TextosCliente.cuerpo(aviso, tipo));
        datos.put("url", "/orders");
        datos.put("tag", "pedido-" + aviso.idPedido());
        datos.put("idPedido", aviso.idPedido());
        byte[] payload = objectMapper.writeValueAsBytes(datos);

        List<PushSuscripcion> destinos = suscripciones.findByIdCliente(aviso.idCliente());
        int entregados = 0;
        StringBuilder errores = new StringBuilder();
        for (PushSuscripcion s : destinos) {
            try {
                int status = mandar(s, payload);
                if (status >= 200 && status < 300) {
                    entregados++;
                } else if (status == 404 || status == 410) {
                    suscripciones.borrarPorEndpoint(s.getEndpoint());
                    log.info("Push: suscripción vencida del cliente {}, se borra", aviso.idCliente());
                } else {
                    errores.append(" HTTP ").append(status);
                }
            } catch (Exception e) {
                errores.append(" ").append(e.getClass().getSimpleName()).append(": ").append(e.getMessage());
            }
        }
        if (entregados == 0 && !errores.isEmpty()) {
            throw new IllegalStateException("Ningún navegador recibió el aviso:" + errores);
        }
        return entregados + (entregados == 1 ? " navegador" : " navegadores");
    }

    private int mandar(PushSuscripcion s, byte[] payload) throws Exception {
        byte[] cuerpo = WebPush.cifrar(payload, s.getP256dh(), s.getAuth());
        long expira = Instant.now().plus(Duration.ofHours(12)).getEpochSecond();
        HttpRequest request = HttpRequest.newBuilder(java.net.URI.create(s.getEndpoint()))
                .timeout(Duration.ofSeconds(10))
                .header("TTL", String.valueOf(TTL_SEGUNDOS))
                .header("Urgency", "high")
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .header("Authorization", WebPush.autorizacionVapid(s.getEndpoint(), subject, clavePublica, clavePrivada, expira))
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() >= 300 && response.statusCode() != 404 && response.statusCode() != 410) {
            log.warn("Push rechazado por el servicio ({}): {}", response.statusCode(),
                    response.body() == null ? "" : response.body().substring(0, Math.min(200, response.body().length())));
        }
        return response.statusCode();
    }
}
