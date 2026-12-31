package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.JornadaRequest;
import com.seminario.heladeria.dto.response.JornadaResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.service.JornadaService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Staff time clock. {@code /api/jornadas}: the person's own clock-in/out (cashiers and admins).
 * {@code /api/admin/jornadas}: everyone's hours and corrections (admins only, see SecurityConfig).
 */
@RestController
public class JornadaController {

    private final JornadaService jornadaService;

    public JornadaController(JornadaService jornadaService) {
        this.jornadaService = jornadaService;
    }

    /** The open period, or 204 when the person has not clocked in. */
    @GetMapping("/api/jornadas/actual")
    public ResponseEntity<JornadaResponse> actual(@AuthenticationPrincipal Usuario usuario) {
        return jornadaService.actual(usuario).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/jornadas/entrada")
    public ResponseEntity<JornadaResponse> entrada(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jornadaService.entrada(usuario));
    }

    @PostMapping("/api/jornadas/salida")
    public ResponseEntity<JornadaResponse> salida(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(jornadaService.salida(usuario));
    }

    /** Logging out: ends the open period, or 204 when there was none. */
    @PostMapping("/api/jornadas/salida-al-cerrar-sesion")
    public ResponseEntity<JornadaResponse> salidaAlCerrarSesion(@AuthenticationPrincipal Usuario usuario) {
        return jornadaService.salidaSiHay(usuario).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/api/jornadas/mias")
    public ResponseEntity<List<JornadaResponse>> mias(
            @AuthenticationPrincipal Usuario usuario,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(jornadaService.mias(usuario, desde, hasta));
    }

    @GetMapping("/api/admin/jornadas")
    public ResponseEntity<List<JornadaResponse>> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Long idUsuario) {
        return ResponseEntity.ok(jornadaService.listar(desde, hasta, idUsuario));
    }

    @PostMapping("/api/admin/jornadas")
    public ResponseEntity<JornadaResponse> cargar(@AuthenticationPrincipal Usuario admin,
                                                  @Valid @RequestBody JornadaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jornadaService.cargar(request, admin));
    }

    @PutMapping("/api/admin/jornadas/{id}")
    public ResponseEntity<JornadaResponse> corregir(@PathVariable Long id, @AuthenticationPrincipal Usuario admin,
                                                    @Valid @RequestBody JornadaRequest request) {
        return ResponseEntity.ok(jornadaService.corregir(id, request, admin));
    }
}
