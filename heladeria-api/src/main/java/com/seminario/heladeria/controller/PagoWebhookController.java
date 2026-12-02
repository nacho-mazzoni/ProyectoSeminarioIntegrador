package com.seminario.heladeria.controller;

import com.seminario.heladeria.security.MercadoPagoSignatureValidator;
import com.seminario.heladeria.service.PagoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/pagos")
public class PagoWebhookController {

    private final PagoService pagoService;
    private final MercadoPagoSignatureValidator signatureValidator;

    public PagoWebhookController(PagoService pagoService,
                                 MercadoPagoSignatureValidator signatureValidator) {
        this.pagoService = pagoService;
        this.signatureValidator = signatureValidator;
    }

    /**
     * Mercado Pago notification endpoint. Supports webhooks ({@code type}/{@code data.id})
     * and legacy IPN ({@code topic}/{@code id}). The notification is only a trigger:
     * the payment status and amount are always fetched from the Mercado Pago API.
     */
    @PostMapping("/notificacion")
    public ResponseEntity<Void> recibirNotificacion(
            @RequestParam(name = "data.id", required = false) String dataIdParam,
            @RequestParam(name = "type", required = false) String typeParam,
            @RequestParam(name = "topic", required = false) String topicParam,
            @RequestParam(name = "id", required = false) String idParam,
            @RequestHeader(name = "x-signature", required = false) String xSignature,
            @RequestHeader(name = "x-request-id", required = false) String xRequestId,
            @RequestBody(required = false) Map<String, Object> body) {

        String type = firstNonBlank(
                body != null ? asString(body.get("type")) : null, typeParam, topicParam);
        if (!"payment".equals(type)) {
            return ResponseEntity.ok().build();
        }

        String dataId = dataIdParam;
        if (isBlank(dataId) && body != null && body.get("data") instanceof Map<?, ?> data) {
            dataId = asString(data.get("id"));
        }
        if (isBlank(dataId) && "payment".equals(topicParam)) {
            dataId = idParam;
        }

        if (signatureValidator.isEnabled() && !signatureValidator.esValida(xSignature, xRequestId, dataId)) {
            log.warn("Notificación de Mercado Pago con firma inválida (data.id={})", dataId);
            return ResponseEntity.status(401).build();
        }

        Long paymentId;
        try {
            paymentId = Long.parseLong(dataId);
        } catch (NumberFormatException | NullPointerException e) {
            log.warn("Notificación de Mercado Pago sin id de pago válido: {}", dataId);
            return ResponseEntity.badRequest().build();
        }

        try {
            pagoService.procesarNotificacionMP(paymentId);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            // Non-2xx makes Mercado Pago retry the notification later.
            log.error("Error procesando notificación de Mercado Pago para pago {}", paymentId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) return v;
        }
        return null;
    }
}
