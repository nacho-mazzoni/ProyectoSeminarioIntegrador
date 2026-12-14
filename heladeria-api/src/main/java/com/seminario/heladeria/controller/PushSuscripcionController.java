package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.PushSuscripcionRequest;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.notificacion.cliente.PushSuscripcionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** The customer turns push notifications on or off for this browser (role CLIENTE, see SecurityConfig). */
@RestController
@RequestMapping("/api/clientes/push-suscripciones")
public class PushSuscripcionController {

    private final PushSuscripcionService service;

    public PushSuscripcionController(PushSuscripcionService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Void> suscribir(@AuthenticationPrincipal Usuario usuario,
                                          @Valid @RequestBody PushSuscripcionRequest request) {
        service.suscribir(usuario.getIdUsuario(), request.getEndpoint(),
                request.getKeys().getP256dh(), request.getKeys().getAuth());
        return ResponseEntity.noContent().build();
    }

    /** Body: {"endpoint": "..."} (the URL is too long and too private for a query string). */
    @PostMapping("/baja")
    public ResponseEntity<Void> desuscribir(@AuthenticationPrincipal Usuario usuario,
                                            @RequestBody Map<String, String> body) {
        service.desuscribir(usuario.getIdUsuario(), body.get("endpoint"));
        return ResponseEntity.noContent().build();
    }
}
