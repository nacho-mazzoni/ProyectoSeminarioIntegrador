package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PagoRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.service.PagoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Reads what the alerts need about an online order and decides when an order is "new" and when
 * it still waits for somebody ({@link #esPendiente}).
 */
@Service
public class AvisoPedidoService {

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PagoRepository pagoRepository;
    /** Older orders never ring again (e.g. a cash order from yesterday nobody closed). */
    private final Duration ventana;

    public AvisoPedidoService(PedidoRepository pedidoRepository,
                              DetallePedidoRepository detallePedidoRepository,
                              HistorialEstadoRepository historialEstadoRepository,
                              PagoRepository pagoRepository,
                              @Value("${app.avisos.ventana-horas:12}") long ventanaHoras) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pagoRepository = pagoRepository;
        this.ventana = Duration.ofHours(ventanaHoras);
    }

    /**
     * An online order becomes "new" (ready to be prepared) when a cash order is placed or when a
     * Mercado Pago payment is approved or a transfer is confirmed. An order that is never paid never alerts.
     */
    public static boolean esPedidoNuevo(EstadoPedido anterior, EstadoPedido nuevo, String metodoPago) {
        if (anterior == null && nuevo == EstadoPedido.PENDIENTE) {
            return PagoService.EFECTIVO.equals(metodoPago);
        }
        return nuevo == EstadoPedido.PAGADO
                && (PagoService.MERCADO_PAGO.equals(metodoPago) || PagoService.TRANSFERENCIA.equals(metodoPago));
    }

    /** True while the order waits for somebody: not taken, and paid (or cash, still to be charged). */
    public static boolean esPendiente(CanalVenta canal, String estado, String metodoPago, boolean tomado) {
        if (canal != CanalVenta.ONLINE || tomado) return false;
        return EstadoPedido.PAGADO.name().equals(estado)
                || (EstadoPedido.PENDIENTE.name().equals(estado) && PagoService.EFECTIVO.equals(metodoPago));
    }

    @Transactional(readOnly = true)
    public Optional<AvisoPedidoResponse> cargar(Long idPedido) {
        return pedidoRepository.findById(idPedido).map(this::armar);
    }

    /**
     * The order as the customer alerts see it, with the customer's contact data and preferences.
     * Empty for counter sales and orders without a customer.
     */
    @Transactional(readOnly = true)
    public Optional<AvisoClienteResponse> cargarParaCliente(Long idPedido) {
        return pedidoRepository.findById(idPedido)
                .filter(p -> p.getCanal() == CanalVenta.ONLINE && p.getCliente() != null)
                .map(p -> {
                    AvisoPedidoResponse a = armar(p);
                    Cliente c = p.getCliente();
                    String motivo = null;
                    if (EstadoPedido.CANCELADO.name().equals(a.estado()) || EstadoPedido.RECHAZADO.name().equals(a.estado())) {
                        motivo = historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(p.getIdPedido()).stream()
                                .reduce((x, y) -> y)
                                .map(HistorialEstado::getNotas)
                                .orElse(null);
                    }
                    return new AvisoClienteResponse(
                            a.idPedido(), a.numeroSeguimiento(), a.fecha(), a.metodoEntrega(), a.zona(), a.direccion(),
                            a.items(), a.total(), a.metodoPago(), a.estado(), motivo,
                            c.getIdUsuario(), c.getUsuario() != null ? c.getUsuario().getEmail() : null,
                            c.getTelefonoWhatsapp(), c.isAceptaAvisosEmail(), c.isAceptaWhatsapp());
                });
    }

    /**
     * Orders that still wait for somebody, oldest first (the banner and the 30 s fallback poll): the ones to prepare
     * and the transfers to check. A transfer has no time limit: the customer may already have paid it.
     */
    @Transactional(readOnly = true)
    public List<AvisoPedidoResponse> pendientes() {
        return Stream.concat(
                        pedidoRepository.findAvisosPendientes(Instant.now().minus(ventana)).stream(),
                        pagoRepository.findTransferenciasPorRevisar().stream().map(Pago::getPedido))
                .map(this::armar)
                .sorted(Comparator.comparing(a -> a.transferenciaAvisadaEn() != null ? a.transferenciaAvisadaEn() : a.fecha()))
                .toList();
    }

    public Duration getVentana() {
        return ventana;
    }

    private AvisoPedidoResponse armar(Pedido p) {
        Pago pago = pagoRepository.findByPedidoIdPedido(p.getIdPedido()).orElse(null);
        String metodoPago = pago == null ? null : pago.getMetodoPago();
        String estado = historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(p.getIdPedido()).stream()
                .reduce((a, b) -> b)
                .map(HistorialEstado::getEstado)
                .orElse(EstadoPedido.PENDIENTE.name());

        List<String> items = new ArrayList<>();
        int cantidad = 0;
        for (DetallePedido d : detallePedidoRepository.findByPedidoIdPedido(p.getIdPedido())) {
            cantidad += d.getCantidad();
            StringBuilder linea = new StringBuilder()
                    .append(d.getCantidad()).append(" × ").append(d.getProducto().getNombre());
            if (d.getCantidadBochas() != null) {
                linea.append(" de ").append(d.getCantidadBochas()).append(d.getCantidadBochas() == 1 ? " bocha" : " bochas");
            }
            String sabores = d.getSabores().stream().map(s -> s.getSabor().getNombre()).sorted()
                    .collect(Collectors.joining(", "));
            if (!sabores.isEmpty()) linea.append(" (").append(sabores).append(")");
            String adicionales = d.getAdicionales().stream().map(a -> a.getAdicional().getNombre()).sorted()
                    .collect(Collectors.joining(", "));
            if (!adicionales.isEmpty()) linea.append(" + ").append(adicionales);
            items.add(linea.toString());
        }

        Direccion dir = p.getDireccion();
        String zona = dir != null && dir.getZonaEnvio() != null ? dir.getZonaEnvio().getNombreZona() : null;
        String direccion = dir == null ? null
                : dir.getCalle() + " " + dir.getNumero() + (dir.getReferencia() == null || dir.getReferencia().isBlank()
                        ? "" : " (" + dir.getReferencia() + ")");
        String cliente = p.getCliente() != null && p.getCliente().getUsuario() != null
                ? p.getCliente().getUsuario().getEmail() : null;
        boolean tomado = p.getTomadoPor() != null;

        return new AvisoPedidoResponse(
                p.getIdPedido(), p.getNumeroSeguimiento(), p.getFecha(), p.getMetodoEntrega(), zona, direccion,
                cliente, cantidad, items, p.getTotal(), metodoPago, pago == null ? null : pago.getEstadoPago(),
                estado, p.getCanal().name(), tomado ? p.getTomadoPor().getEmail() : null,
                esPendiente(p.getCanal(), estado, metodoPago, tomado) && p.getFecha().isAfter(Instant.now().minus(ventana)),
                pago != null && pago.transferenciaPorRevisar() ? pago.getTransferenciaAvisadaEn() : null);
    }
}
