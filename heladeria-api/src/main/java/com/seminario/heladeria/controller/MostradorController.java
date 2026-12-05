package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.PedidoService;
import com.seminario.heladeria.service.VentaMostradorService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/mostrador")
@PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
public class MostradorController {

    private final VentaMostradorService ventaMostradorService;
    private final PedidoService pedidoService;

    public MostradorController(VentaMostradorService ventaMostradorService, PedidoService pedidoService) {
        this.ventaMostradorService = ventaMostradorService;
        this.pedidoService = pedidoService;
    }

    /** Registers a counter sale (already delivered and paid) and returns it with the change. */
    @PostMapping("/ventas")
    public ResponseEntity<PedidoResponse> registrarVenta(
            @AuthenticationPrincipal Usuario vendedor,
            @Valid @RequestBody VentaMostradorRequest request) {
        Pedido pedido = ventaMostradorService.registrarVenta(request, vendedor);
        return ResponseEntity.status(HttpStatus.CREATED).body(pedidoService.buildResponse(pedido));
    }

    /** Counter sales of a day (default today) with totals per payment method. */
    @GetMapping("/ventas/resumen")
    public ResponseEntity<ResumenCajaResponse> resumen(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return ResponseEntity.ok(ventaMostradorService.resumenDelDia(fecha));
    }
}
