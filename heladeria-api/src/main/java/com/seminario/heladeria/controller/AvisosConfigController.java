package com.seminario.heladeria.controller;

import com.seminario.heladeria.notificacion.cliente.PushNotificador;
import com.seminario.heladeria.notificacion.cliente.WhatsAppNotificador;
import com.seminario.heladeria.service.TelefonoWhatsapp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Public settings the store needs for the customer alerts (no login, see SecurityConfig):
 * the VAPID public key to subscribe to push (null = push off), the shop's WhatsApp for the
 * "Seguí tu pedido por WhatsApp" button (null = no button) and whether automatic WhatsApp is on
 * (only then the store asks for the consent).
 */
@RestController
@RequestMapping("/api/avisos")
public class AvisosConfigController {

    private final PushNotificador pushNotificador;
    private final WhatsAppNotificador whatsAppNotificador;
    private final String whatsappLocal;

    public AvisosConfigController(PushNotificador pushNotificador,
                                  WhatsAppNotificador whatsAppNotificador,
                                  @Value("${app.whatsapp.numero-local:}") String numeroLocal) {
        this.pushNotificador = pushNotificador;
        this.whatsAppNotificador = whatsAppNotificador;
        String n = null;
        try {
            n = TelefonoWhatsapp.normalizar(numeroLocal);
        } catch (IllegalArgumentException ignored) {
            // a badly configured number simply hides the button
        }
        this.whatsappLocal = n;
    }

    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> config() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("pushClavePublica", pushNotificador.clavePublica());
        config.put("whatsappLocal", whatsappLocal);
        config.put("whatsappAutomatico", whatsAppNotificador.activo());
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5))).body(config);
    }
}
