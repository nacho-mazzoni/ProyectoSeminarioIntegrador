package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.notificacion.AvisoPedidoService;
import com.seminario.heladeria.notificacion.SseHub;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * Live order alerts for the back office (ADMINISTRADOR and CAJERO, see SecurityConfig).
 * The browser reads the stream with fetch (EventSource cannot send the Authorization header)
 * and asks for {@code /pendientes} again after every reconnection.
 */
@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final SseHub hub;
    private final AvisoPedidoService avisoPedidoService;

    public NotificacionController(SseHub hub, AvisoPedidoService avisoPedidoService) {
        this.hub = hub;
        this.avisoPedidoService = avisoPedidoService;
    }

    /** Events: conectado, pedido-nuevo, pedido-estado, pedido-tomado, aviso-cerrado (plus a heartbeat comment). */
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return hub.suscribir();
    }

    /** Online orders still waiting for somebody, oldest first. */
    @GetMapping("/pendientes")
    public ResponseEntity<List<AvisoPedidoResponse>> pendientes() {
        return ResponseEntity.ok(avisoPedidoService.pendientes());
    }
}
