package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.OmitirGustosRequest;
import com.seminario.heladeria.dto.request.RegistroGustosRequest;
import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.GustoPendienteResponse;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.GustosMostradorService;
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
import java.util.List;

@RestController
@RequestMapping("/api/mostrador")
@PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
public class MostradorController {

    private final VentaMostradorService ventaMostradorService;
    private final PedidoService pedidoService;
    private final GustosMostradorService gustosService;

    public MostradorController(VentaMostradorService ventaMostradorService, PedidoService pedidoService,
                               GustosMostradorService gustosService) {
        this.ventaMostradorService = ventaMostradorService;
        this.pedidoService = pedidoService;
        this.gustosService = gustosService;
    }

    /** Registers a counter sale (already delivered and paid) and returns it with the change. */
    @PostMapping("/ventas")
    public ResponseEntity<PedidoResponse> registrarVenta(
            @AuthenticationPrincipal Usuario vendedor,
            @Valid @RequestBody VentaMostradorRequest request) {
        Pedido pedido = ventaMostradorService.registrarVenta(request, vendedor);
        return ResponseEntity.status(HttpStatus.CREATED).body(pedidoService.buildResponse(pedido));
    }

    /** Lines sold at the counter whose flavours were not registered yet, oldest first. */
    @GetMapping("/gustos-pendientes")
    public ResponseEntity<List<GustoPendienteResponse>> gustosPendientes() {
        return ResponseEntity.ok(gustosService.pendientes());
    }

    /** Registers the flavours served for a line and discounts them from the buckets. */
    @PostMapping("/detalles/{idDetalle}/gustos")
    public ResponseEntity<PedidoResponse> registrarGustos(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long idDetalle,
            @Valid @RequestBody RegistroGustosRequest request) {
        return ResponseEntity.ok(gustosService.registrar(idDetalle, request, usuario));
    }

    /** Closes a line without registering flavours (forgotten, gift...). Moves no stock. */
    @PostMapping("/detalles/{idDetalle}/omitir-gustos")
    public ResponseEntity<Void> omitirGustos(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long idDetalle,
            @Valid @RequestBody OmitirGustosRequest request) {
        gustosService.omitir(idDetalle, request.getMotivo(), usuario);
        return ResponseEntity.noContent().build();
    }

    /** Counter sales of a day (default today) with totals per payment method. */
    @GetMapping("/ventas/resumen")
    public ResponseEntity<ResumenCajaResponse> resumen(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false) Long idTurno) {
        return ResponseEntity.ok(ventaMostradorService.resumenDelDia(fecha, idTurno));
    }
}
