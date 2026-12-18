package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.ReceptorRequest;
import com.seminario.heladeria.dto.response.ComprobanteResponse;
import com.seminario.heladeria.dto.response.FacturacionEstadoResponse;
import com.seminario.heladeria.entity.ComprobanteEstado;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.facturacion.FacturacionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Electronic receipts. Access is set in SecurityConfig: /api/admin/pedidos/** for the staff,
 * /api/admin/facturas/** for administrators, /api/pedidos/** for the customer who owns the order.
 */
@RestController
@RequestMapping("/api")
public class FacturacionController {

    private final FacturacionService facturacionService;

    public FacturacionController(FacturacionService facturacionService) {
        this.facturacionService = facturacionService;
    }

    /** Receipts of an order (invoice and credit note), for the staff: printing and state. */
    @GetMapping("/admin/pedidos/{id}/comprobantes")
    public ResponseEntity<List<ComprobanteResponse>> comprobantes(@PathVariable Long id) {
        return ResponseEntity.ok(facturacionService.comprobantes(id));
    }

    /** The customer's authorized receipts of one of their orders. */
    @GetMapping("/pedidos/{id}/comprobantes")
    public ResponseEntity<List<ComprobanteResponse>> comprobantesDelCliente(@PathVariable Long id,
                                                                           @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(facturacionService.comprobantesDelCliente(id, usuario.getIdUsuario()));
    }

    /** The tray: receipts by state and date (default: last 30 days). */
    @GetMapping("/admin/facturas")
    public ResponseEntity<List<ComprobanteResponse>> buscar(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(facturacionService.buscar(estado(estado), desde, hasta));
    }

    /** Whether ARCA is configured and how many receipts wait for something. */
    @GetMapping("/admin/facturas/estado")
    public ResponseEntity<FacturacionEstadoResponse> estado() {
        return ResponseEntity.ok(facturacionService.estado());
    }

    /** Retries a pending or rejected receipt now (a rejected invoice may change its customer). */
    @PostMapping("/admin/facturas/{id}/reintentar")
    public ResponseEntity<ComprobanteResponse> reintentar(@PathVariable Long id,
                                                          @Valid @RequestBody(required = false) ReceptorRequest receptor) {
        return ResponseEntity.ok(facturacionService.reintentar(id, receptor));
    }

    private static ComprobanteEstado estado(String valor) {
        if (valor == null || valor.isBlank()) return null;
        try {
            return ComprobanteEstado.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Estado de comprobante inválido");
        }
    }
}
