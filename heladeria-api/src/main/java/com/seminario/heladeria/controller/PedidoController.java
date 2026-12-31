package com.seminario.heladeria.controller;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.DatosTransferenciaResponse;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.notificacion.SseHub;
import com.seminario.heladeria.service.ClienteService;
import com.seminario.heladeria.service.DatosTransferencia;
import com.seminario.heladeria.service.PagoService;
import com.seminario.heladeria.service.PedidoService;
import com.seminario.heladeria.service.TransferenciaService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pedidos")
@PreAuthorize("hasRole('CLIENTE')")
public class PedidoController {

    private final PedidoService pedidoService;
    private final ClienteService clienteService;
    private final PagoService pagoService;
    private final SseHub hub;
    private final DatosTransferencia datosTransferencia;
    private final TransferenciaService transferenciaService;

    public PedidoController(PedidoService pedidoService,
                            ClienteService clienteService,
                            PagoService pagoService,
                            SseHub hub,
                            DatosTransferencia datosTransferencia,
                            TransferenciaService transferenciaService) {
        this.pedidoService = pedidoService;
        this.clienteService = clienteService;
        this.pagoService = pagoService;
        this.hub = hub;
        this.datosTransferencia = datosTransferencia;
        this.transferenciaService = transferenciaService;
    }

    /**
     * Live updates of the customer's own orders (/orders): events {@code conectado} and
     * {@code pedido-estado {idPedido, estado, tipo}}, plus a heartbeat comment. The browser reads
     * it with fetch (it needs the Authorization header) and reloads its orders on every event.
     */
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal Usuario usuario) {
        return hub.suscribirCliente(usuario.getIdUsuario());
    }

    @GetMapping
    public ResponseEntity<List<PedidoResponse>> listar(
            @AuthenticationPrincipal Usuario usuario) {
        var cliente = clienteService.findById(usuario.getIdUsuario());
        var pedidos = pedidoService.findByCliente(cliente.getIdUsuario());
        var responses = pedidoService.buildResponses(pedidos).stream()
                .map(PedidoResponse::paraCliente)
                .toList();
        return ResponseEntity.ok(responses);
    }

    /** The account to transfer to, or 204 when the store does not take transfers. */
    @GetMapping("/transferencia")
    public ResponseEntity<DatosTransferenciaResponse> transferencia() {
        return datosTransferencia.datos().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponse> obtener(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id) {
        Pedido pedido = pedidoService.findById(id);
        if (!pedido.perteneceA(usuario.getIdUsuario())) {
            return ResponseEntity.status(403).build();
        }
        return ResponseEntity.ok(pedidoService.buildResponse(pedido).paraCliente());
    }

    @PostMapping
    public ResponseEntity<?> crear(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody PedidoRequest request) {
        var cliente = clienteService.findById(usuario.getIdUsuario());
        if (cliente == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Completá tus datos de perfil antes de realizar un pedido"));
        }
        Pedido pedido = pedidoService.crear(cliente, request);
        PedidoResponse response = pedidoService.buildResponse(pedido).paraCliente();
        response.setInitPoint(pagoService.getInitPoint(pedido.getIdPedido()));
        return ResponseEntity.ok(response);
    }

    /** "Ya transferí": alerts the shop (screens and Telegram) so somebody checks the account. */
    @PostMapping("/{id}/transferencia-avisada")
    public ResponseEntity<PedidoResponse> avisarTransferencia(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id) {
        Pedido pedido = pedidoService.findById(id);
        if (!pedido.perteneceA(usuario.getIdUsuario())) {
            return ResponseEntity.status(403).build();
        }
        transferenciaService.avisar(id);
        return ResponseEntity.ok(pedidoService.buildResponse(pedido).paraCliente());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> editar() {
        throw new BusinessRuleException("Los pedidos no se pueden editar; cancelá el pedido y creá otro");
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<PedidoResponse> cancelar(
            @AuthenticationPrincipal Usuario usuario,
            @PathVariable Long id) {
        Pedido pedido = pedidoService.findById(id);
        if (!pedido.perteneceA(usuario.getIdUsuario())) {
            return ResponseEntity.status(403).build();
        }
        pedido = pedidoService.cancelar(pedido);
        return ResponseEntity.ok(pedidoService.buildResponse(pedido).paraCliente());
    }
}
