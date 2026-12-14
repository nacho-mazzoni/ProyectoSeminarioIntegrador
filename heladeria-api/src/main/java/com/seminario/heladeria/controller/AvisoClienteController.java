package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.AvisoWhatsappRequest;
import com.seminario.heladeria.dto.response.AvisosClienteResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.notificacion.AvisoClienteService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Customer alerts of an order, for the order panel (ADMINISTRADOR and CAJERO through
 * {@code /api/admin/pedidos/**} in SecurityConfig): which ones went out and the manual WhatsApp.
 */
@RestController
@RequestMapping("/api/admin/pedidos/{id}/avisos")
public class AvisoClienteController {

    private final AvisoClienteService avisoClienteService;

    public AvisoClienteController(AvisoClienteService avisoClienteService) {
        this.avisoClienteService = avisoClienteService;
    }

    @GetMapping
    public ResponseEntity<AvisosClienteResponse> avisos(@PathVariable Long id) {
        return ResponseEntity.ok(avisoClienteService.avisosDelPedido(id));
    }

    /** The staff member opened WhatsApp with the suggested text: keep who and when. */
    @PostMapping("/whatsapp")
    public ResponseEntity<AvisosClienteResponse> whatsapp(@PathVariable Long id,
                                                          @Valid @RequestBody AvisoWhatsappRequest request,
                                                          @AuthenticationPrincipal Usuario operador) {
        return ResponseEntity.ok(avisoClienteService.registrarWhatsappManual(id, request.getTipo(), operador));
    }
}
