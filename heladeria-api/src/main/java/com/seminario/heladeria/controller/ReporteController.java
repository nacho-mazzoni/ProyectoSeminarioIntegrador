package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.response.DashboardResponse;
import com.seminario.heladeria.dto.response.ReporteIngresosResponse;
import com.seminario.heladeria.dto.response.ReportePedidosResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.service.ReporteService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/admin/reportes")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class ReporteController {

    private final ReporteService reporteService;

    public ReporteController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardResponse> dashboard(@RequestParam(required = false) String canal) {
        return ResponseEntity.ok(reporteService.getDashboard(CanalVenta.parseFiltro(canal)));
    }

    @GetMapping("/pedidos")
    public ResponseEntity<ReportePedidosResponse> pedidos(
             @RequestParam(required = false) String periodo,
             @RequestParam(defaultValue = "#{T(java.time.Instant).now().minus(30, T(java.time.temporal.ChronoUnit).DAYS)}") Instant desde,
            @RequestParam(defaultValue = "#{T(java.time.Instant).now()}") Instant hasta,
            @RequestParam(required = false) String canal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var rango = reporteService.rango(periodo, desde, hasta);
        return ResponseEntity.ok(reporteService.getPedidos(rango.desde(), rango.hasta(), CanalVenta.parseFiltro(canal), page, size));
    }

    @GetMapping("/ingresos")
    public ResponseEntity<ReporteIngresosResponse> ingresos(
            @RequestParam(required = false) String periodo,
            @RequestParam(required = false) Instant desde,
            @RequestParam(required = false) Instant hasta,
            @RequestParam(required = false) String canal) {
        if (desde == null) desde = Instant.now().minus(java.time.Duration.ofDays(30));
        if (hasta == null) hasta = Instant.now();
        var rango = reporteService.rango(periodo, desde, hasta);
        return ResponseEntity.ok(reporteService.getIngresos(rango.desde(), rango.hasta(), CanalVenta.parseFiltro(canal)));
    }
}
