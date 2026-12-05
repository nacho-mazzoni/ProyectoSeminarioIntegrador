package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.TurnoCajaRequests;
import com.seminario.heladeria.dto.response.TurnoCajaResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.TurnoCajaService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Cash shifts: open, withdrawals, close with count. The shift history is for administrators only. */
@RestController
@RequestMapping("/api/caja")
public class CajaController {

    private final TurnoCajaService turnoService;

    public CajaController(TurnoCajaService turnoService) {
        this.turnoService = turnoService;
    }

    /** The open shift, or 204 when the cash register is closed. */
    @GetMapping("/turno-actual")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<TurnoCajaResponse> actual() {
        return turnoService.actual().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/turnos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<TurnoCajaResponse> abrir(@AuthenticationPrincipal Usuario usuario,
                                                   @Valid @RequestBody TurnoCajaRequests.Apertura request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(turnoService.abrir(request.fondoInicial(), usuario));
    }

    @PostMapping("/turno-actual/retiros")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<TurnoCajaResponse> retirar(@AuthenticationPrincipal Usuario usuario,
                                                     @Valid @RequestBody TurnoCajaRequests.Retiro request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(turnoService.registrarRetiro(request.monto(), request.motivo(), usuario));
    }

    @PostMapping("/turno-actual/cierre")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<TurnoCajaResponse> cerrar(@AuthenticationPrincipal Usuario usuario,
                                                    @Valid @RequestBody TurnoCajaRequests.Cierre request) {
        return ResponseEntity.ok(turnoService.cerrar(request.efectivoContado(), request.notas(), usuario));
    }

    @GetMapping("/turnos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<TurnoCajaResponse>> historial(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(turnoService.historial(desde, hasta));
    }

    @GetMapping("/turnos/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<TurnoCajaResponse> detalle(@PathVariable Long id) {
        return ResponseEntity.ok(turnoService.detalle(id));
    }
}
