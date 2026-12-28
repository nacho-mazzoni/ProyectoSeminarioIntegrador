package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.TiendaOnlineRequest;
import com.seminario.heladeria.dto.response.TiendaOnlineResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.TiendaOnlineService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Open or closed online store: anyone reads it, cashiers and administrators change it (see SecurityConfig). */
@RestController
@RequestMapping("/api/tienda/estado")
public class TiendaOnlineController {

    private final TiendaOnlineService service;

    public TiendaOnlineController(TiendaOnlineService service) {
        this.service = service;
    }

    @GetMapping
    public TiendaOnlineResponse estado() {
        return service.estado();
    }

    @PutMapping
    public TiendaOnlineResponse cambiar(@AuthenticationPrincipal Usuario operador,
                                        @Valid @RequestBody TiendaOnlineRequest request) {
        return service.cambiar(request.abierta(), operador);
    }
}
