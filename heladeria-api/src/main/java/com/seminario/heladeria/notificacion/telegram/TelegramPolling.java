package com.seminario.heladeria.notificacion.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Without HTTPS there is no webhook, so the API asks Telegram for button presses with long
 * polling ({@code getUpdates}) in a virtual thread. It only starts when the "Tomar" button is on
 * ({@link TelegramNotificador#tomarHabilitado()}).
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramPolling {

    private static final int ESPERA_LARGA_SEGUNDOS = 25;

    private final TelegramClient client;
    private final TelegramNotificador telegram;
    private final TelegramTomaHandler handler;
    private volatile boolean activo;
    private Thread hilo;

    public TelegramPolling(TelegramClient client, TelegramNotificador telegram, TelegramTomaHandler handler) {
        this.client = client;
        this.telegram = telegram;
        this.handler = handler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void iniciar() {
        if (!telegram.tomarHabilitado()) {
            if (telegram.activo()) {
                log.info("Telegram: avisos activos; botón \"Tomar\" apagado (sin TELEGRAM_USUARIOS o con polling desactivado)");
            }
            return;
        }
        activo = true;
        hilo = Thread.ofVirtual().name("telegram-polling").start(this::bucle);
        log.info("Telegram: escuchando el botón \"Tomar\" por long polling");
    }

    private void bucle() {
        long offset = 0;
        long espera = 1;
        while (activo) {
            try {
                JsonNode updates = client.obtenerActualizaciones(offset, ESPERA_LARGA_SEGUNDOS);
                for (JsonNode update : updates) {
                    offset = Math.max(offset, update.path("update_id").asLong() + 1);
                    procesar(update);
                }
                espera = 1;
            } catch (TelegramException e) {
                if (!activo) break;
                if (e.getCodigo() == 409) {
                    log.warn("Telegram: getUpdates rechazado (¿hay un webhook configurado u otra instancia escuchando?): {}", e.getMessage());
                } else {
                    log.warn("Telegram: error en getUpdates, reintento en {} s: {}", espera, e.getMessage());
                }
                if (!dormir(espera)) break;
                espera = Math.min(espera * 2, 60);
            } catch (RuntimeException e) {
                log.error("Telegram: error inesperado en el long polling", e);
                if (!dormir(espera)) break;
                espera = Math.min(espera * 2, 60);
            }
        }
    }

    void procesar(JsonNode update) {
        JsonNode cb = update.path("callback_query");
        if (cb.isMissingNode()) return;
        String respuesta = handler.procesar(
                cb.path("message").path("chat").path("id").asText(),
                cb.path("from").path("id").asLong(),
                cb.path("data").asText(null));
        try {
            client.responderBoton(cb.path("id").asText(), respuesta);
        } catch (TelegramException e) {
            log.warn("Telegram: no se pudo responder al botón: {}", e.getMessage());
        }
    }

    private static boolean dormir(long segundos) {
        try {
            Thread.sleep(segundos * 1000);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @PreDestroy
    void detener() {
        activo = false;
        if (hilo != null) hilo.interrupt();
    }
}
