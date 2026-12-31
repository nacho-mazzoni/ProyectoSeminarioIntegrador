package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.*;
import com.seminario.heladeria.dto.response.*;
import com.seminario.heladeria.facturacion.FacturacionService;
import com.seminario.heladeria.service.AdminService;
import com.seminario.heladeria.service.StockSaborService;
import com.seminario.heladeria.service.TransferenciaService;
import jakarta.validation.Valid;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.Usuario;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final StockSaborService stockSaborService;
    private final FacturacionService facturacionService;
    private final TransferenciaService transferenciaService;

    public AdminController(AdminService adminService, StockSaborService stockSaborService,
                           FacturacionService facturacionService, TransferenciaService transferenciaService) {
        this.adminService = adminService;
        this.stockSaborService = stockSaborService;
        this.facturacionService = facturacionService;
        this.transferenciaService = transferenciaService;
    }

    @GetMapping("/dashboard/stats")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<DashboardStatsResponse> getDashboardStats(
            @RequestParam(required = false) String canal) {
        return ResponseEntity.ok(adminService.getDashboardStats(CanalVenta.parseFiltro(canal)));
    }

    @GetMapping("/dashboard/ingresos-mensuales")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<IngresoMensualResponse>> getIngresosMensuales(
            @RequestParam(defaultValue = "6") int meses,
            @RequestParam(required = false) String canal) {
        return ResponseEntity.ok(adminService.getIngresosMensuales(meses, CanalVenta.parseFiltro(canal)));
    }

    @GetMapping("/pedidos")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<List<PedidoResponse>> listarPedidos(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String canal) {
        return ResponseEntity.ok(adminService.listarPedidos(estado, CanalVenta.parseFiltro(canal)));
    }

    @GetMapping("/pedidos/{id}")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<PedidoResponse> obtenerPedido(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.obtenerPedido(id));
    }

    @PutMapping("/pedidos/{id}/estado")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'CAJERO')")
    public ResponseEntity<PedidoResponse> cambiarEstado(
             @PathVariable Long id,
             @Valid @RequestBody CambioEstadoRequest request,
             @AuthenticationPrincipal Usuario operador) {
        return ResponseEntity.ok(adminService.cambiarEstadoPedido(id, request, operador));
    }

    /** Takes an online order: turns its alert off everywhere (and starts preparing it if it was paid). */
    @PostMapping("/pedidos/{id}/tomar")
    public ResponseEntity<PedidoResponse> tomarPedido(@PathVariable Long id,
                                                      @AuthenticationPrincipal Usuario operador) {
        return ResponseEntity.ok(adminService.tomarPedido(id, operador));
    }

    /** The customer said the transfer was sent, but it is not in the account yet: tells them and stops the alert. */
    @PostMapping("/pedidos/{id}/transferencia-no-vista")
    public ResponseEntity<PedidoResponse> transferenciaNoVista(@PathVariable Long id,
                                                               @AuthenticationPrincipal Usuario operador) {
        transferenciaService.noVista(id, operador);
        return ResponseEntity.ok(adminService.obtenerPedido(id));
    }

    /** A staff member chooses whether a paid order is invoiced ({"facturar": true}) or not (false). */
    @PostMapping("/pedidos/{id}/facturacion")
    public ResponseEntity<PedidoResponse> decidirFacturacion(@PathVariable Long id,
                                                             @Valid @RequestBody FacturacionRequest request,
                                                             @AuthenticationPrincipal Usuario operador) {
        return ResponseEntity.ok(facturacionService.decidir(id, request.getFacturar(), request.getReceptor(), operador));
    }

    // --- SABORES ---

    @GetMapping("/sabores")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<SaborResponse>> listarSabores() {
        return ResponseEntity.ok(adminService.listarSabores());
    }

    @PostMapping("/sabores")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<SaborResponse> crearSabor(@Valid @RequestBody SaborRequest request) {
        return ResponseEntity.ok(adminService.crearSabor(request));
    }

    @PutMapping("/sabores/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<SaborResponse> actualizarSabor(
            @PathVariable Long id, @Valid @RequestBody SaborRequest request) {
        return ResponseEntity.ok(adminService.actualizarSabor(id, request));
    }

    @DeleteMapping("/sabores/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> eliminarSabor(@PathVariable Long id) {
        adminService.eliminarSabor(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sabores/{id}/produccion")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<SaborResponse> cargarProduccion(
            @PathVariable Long id, @Valid @RequestBody ProduccionRequest request,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(stockSaborService.cargarProduccion(id, request, usuario));
    }

    @PostMapping("/sabores/{id}/ajustes")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<SaborResponse> registrarAjuste(
            @PathVariable Long id, @Valid @RequestBody AjusteStockRequest request,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(stockSaborService.registrarAjuste(id, request, usuario));
    }

    @GetMapping("/sabores/{id}/movimientos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<PaginaResponse<MovimientoStockResponse>> historialSabor(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(stockSaborService.historial(id, page, size));
    }

    // --- ADICIONALES ---

    @GetMapping("/adicionales")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<AdicionalResponse>> listarAdicionales() {
        return ResponseEntity.ok(adminService.listarAdicionales());
    }

    @PostMapping("/adicionales")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<AdicionalResponse> crearAdicional(@Valid @RequestBody AdicionalRequest request) {
        return ResponseEntity.ok(adminService.crearAdicional(request));
    }

    @PutMapping("/adicionales/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<AdicionalResponse> actualizarAdicional(
            @PathVariable Long id, @Valid @RequestBody AdicionalRequest request) {
        return ResponseEntity.ok(adminService.actualizarAdicional(id, request));
    }

    @DeleteMapping("/adicionales/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> eliminarAdicional(@PathVariable Long id) {
        adminService.eliminarAdicional(id);
        return ResponseEntity.noContent().build();
    }

    // --- CATEGORIAS ---

    @GetMapping("/categorias")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<CategoriaResponse>> listarCategorias() {
        return ResponseEntity.ok(adminService.listarCategorias());
    }

    @PostMapping("/categorias")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<CategoriaResponse> crearCategoria(@Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.ok(adminService.crearCategoria(request));
    }

    @PutMapping("/categorias/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<CategoriaResponse> actualizarCategoria(
            @PathVariable Long id, @Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.ok(adminService.actualizarCategoria(id, request));
    }

    @DeleteMapping("/categorias/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> eliminarCategoria(@PathVariable Long id) {
        adminService.eliminarCategoria(id);
        return ResponseEntity.noContent().build();
    }

    // --- ZONAS DE ENVIO ---

    @GetMapping("/zonas-envio")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<ZonaEnvioResponse>> listarZonas() {
        return ResponseEntity.ok(adminService.listarZonas());
    }

    @PostMapping("/zonas-envio")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ZonaEnvioResponse> crearZona(@Valid @RequestBody ZonaRequest request) {
        return ResponseEntity.ok(adminService.crearZona(request));
    }

    @PutMapping("/zonas-envio/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<ZonaEnvioResponse> actualizarZona(
            @PathVariable Long id, @Valid @RequestBody ZonaRequest request) {
        return ResponseEntity.ok(adminService.actualizarZona(id, request));
    }

    @DeleteMapping("/zonas-envio/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Void> eliminarZona(@PathVariable Long id) {
        adminService.eliminarZona(id);
        return ResponseEntity.noContent().build();
    }

    // --- USUARIOS ---

    @GetMapping("/usuarios")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<UsuarioResponse>> listarUsuarios() {
        return ResponseEntity.ok(adminService.listarUsuarios());
    }
}
