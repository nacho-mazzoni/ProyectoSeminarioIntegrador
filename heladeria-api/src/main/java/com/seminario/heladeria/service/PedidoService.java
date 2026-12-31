package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PedidoService {

    /** Reason recorded when the customer cancels their own order (they are not e-mailed about it). */
    public static final String MOTIVO_CANCELADO_POR_CLIENTE = "Cancelado por el cliente";

    static final String ENTREGA_DELIVERY = "delivery";
    static final String ENTREGA_RETIRO = "retiro";

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final DireccionService direccionService;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PagoService pagoService;
    private final StockService stockService;
    private final ArmadoPedido armadoPedido;
    private final EstadoPedidoRegistro estadoPedidoRegistro;
    private final DatosTransferencia datosTransferencia;
    private final TiendaOnlineService tiendaOnline;
    /**
     * Off while the shop does not want to pay Mercado Pago's commission: new web orders cannot use it. Orders that
     * already chose it keep working.
     */
    private boolean mercadoPagoOnline;
    /** Unpaid web orders one customer may hold at once. */
    private int maxSinPagar = 5;

    public PedidoService(PedidoRepository pedidoRepository,
                         DetallePedidoRepository detallePedidoRepository,
                         DireccionService direccionService,
                         HistorialEstadoRepository historialEstadoRepository,
                         PagoService pagoService,
                         StockService stockService,
                         ArmadoPedido armadoPedido,
                         EstadoPedidoRegistro estadoPedidoRegistro,
                         DatosTransferencia datosTransferencia,
                         TiendaOnlineService tiendaOnline) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.direccionService = direccionService;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pagoService = pagoService;
        this.stockService = stockService;
        this.armadoPedido = armadoPedido;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
        this.datosTransferencia = datosTransferencia;
        this.tiendaOnline = tiendaOnline;
    }

    @org.springframework.beans.factory.annotation.Value("${app.pagos.mercado-pago-online:false}")
    public void setMercadoPagoOnline(boolean mercadoPagoOnline) {
        this.mercadoPagoOnline = mercadoPagoOnline;
    }

    @org.springframework.beans.factory.annotation.Value("${app.pedidos.max-sin-pagar:5}")
    public void setMaxSinPagar(int maxSinPagar) {
        this.maxSinPagar = maxSinPagar;
    }

    public List<Pedido> findByCliente(Long idCliente) {
        return pedidoRepository.findByClienteIdUsuarioOrderByFechaDesc(idCliente);
    }

    public Pedido findById(Long id) {
        return pedidoRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Pedido no encontrado: {}", id);
                    return new ResourceNotFoundException("Pedido no encontrado");
                });
    }

    public List<Pedido> findAll() {
        return pedidoRepository.findAllByOrderByFechaDesc();
    }
    // ---------------------------------------------------------------------
    // Cancellation
    // ---------------------------------------------------------------------

    @Transactional
    public Pedido cancelar(Pedido pedido) {
        return cancelar(pedido, MOTIVO_CANCELADO_POR_CLIENTE, null);
    }

    @Transactional
    public Pedido cancelar(Pedido pedido, String motivo) {
        return cancelar(pedido, motivo, null);
    }

    /**
     * Only PENDIENTE or EN_PREPARACION orders can be cancelled; stock is given back. The staff can also cancel a cash
     * delivery that nobody paid at the door.
     */
    @Transactional
    public Pedido cancelar(Pedido pedido, String motivo, Usuario operador) {
        pagoService.bloquear(pedido.getIdPedido());
        EstadoPedido estadoActual = EstadoPedido.parse(getUltimoEstado(pedido.getIdPedido()));

        boolean volvioSinCobrar = operador != null && estadoActual == EstadoPedido.EN_CAMINO
                && pagoService.esEfectivoSinCobrar(pedido.getIdPedido());
        if (estadoActual != EstadoPedido.PENDIENTE && estadoActual != EstadoPedido.EN_PREPARACION && !volvioSinCobrar) {
            log.error("Intento de cancelar pedido {} con estado {}", pedido.getIdPedido(), estadoActual);
            throw new BusinessRuleException("Solo se pueden cancelar pedidos pendientes o en preparación");
        }

        stockService.reponerPedido(pedido.getIdPedido(), operador);
        pagoService.cerrarPagoPendiente(pedido.getIdPedido(), "cancelado");
        estadoPedidoRegistro.registrar(pedido, estadoActual, EstadoPedido.CANCELADO, motivo, operador);

        return pedido;
    }

    /**
     * Cancels an order whose Mercado Pago payment was never completed, restoring stock.
     * Returns true when the order was cancelled.
     */
    @Transactional
    public boolean cancelarPorPagoVencido(Long idPago) {
        Pago pago = pagoService.findById(idPago);
        Pedido pedido = pago.getPedido();
        String estadoActual = getUltimoEstado(pedido.getIdPedido());

        if (EstadoPedido.PENDIENTE.name().equals(estadoActual)) {
            cancelar(pedido, "Cancelado automáticamente: el pago con Mercado Pago no se completó a tiempo", null);
            pagoService.marcarCancelado(pago);
            return true;
        }
        if (EstadoPedido.CANCELADO.name().equals(estadoActual) || EstadoPedido.RECHAZADO.name().equals(estadoActual)) {
            pagoService.marcarCancelado(pago);
        }
        return false;
    }

    // ---------------------------------------------------------------------
    // Creation
    // ---------------------------------------------------------------------

    /**
     * Creates the order, discounts stock and creates its payment (for Mercado Pago also the
     * checkout preference) in one transaction: any failure rolls everything back.
     * All prices and totals are computed here, never trusted from the client.
     */
    @Transactional
    public Pedido crear(Cliente cliente, PedidoRequest request) {
        tiendaOnline.exigirAbierta();
        String metodoEntrega = normalizar(request.getMetodoEntrega());
        String metodoPago = normalizar(request.getMetodoPago());
        if (!ENTREGA_RETIRO.equals(metodoEntrega) && !ENTREGA_DELIVERY.equals(metodoEntrega)) {
            throw new BusinessRuleException("Método de entrega inválido");
        }
        if (!PagoService.EFECTIVO.equals(metodoPago) && !PagoService.MERCADO_PAGO.equals(metodoPago)
                && !PagoService.TRANSFERENCIA.equals(metodoPago)) {
            throw new BusinessRuleException("Método de pago inválido");
        }
        if (PagoService.MERCADO_PAGO.equals(metodoPago) && !mercadoPagoOnline) {
            throw new BusinessRuleException("Por ahora no tomamos pagos con Mercado Pago: elegí transferencia");
        }
        // Nobody prepares a pick-up order on a promise: cash is only for the delivery, charged at the door.
        if (PagoService.EFECTIVO.equals(metodoPago) && !ENTREGA_DELIVERY.equals(metodoEntrega)) {
            throw new BusinessRuleException("Los pedidos para retirar en el local se pagan por transferencia");
        }
        if (PagoService.TRANSFERENCIA.equals(metodoPago) && datosTransferencia.datos().isEmpty()) {
            throw new BusinessRuleException("El pago por transferencia no está disponible en este momento");
        }
        if (request.getDetalles() == null || request.getDetalles().isEmpty()) {
            throw new BusinessRuleException("El pedido debe tener al menos un producto");
        }

        // Each unpaid order holds stock: without a limit one account could leave the shop with nothing to sell.
        if (pedidoRepository.countSinPagar(cliente.getIdUsuario()) >= maxSinPagar) {
            throw new BusinessRuleException("Tenés " + maxSinPagar
                    + " pedidos sin confirmar: pagalos o cancelalos desde Mis pedidos antes de hacer otro");
        }

        Direccion direccion = resolverDireccion(metodoEntrega, request.getIdDireccion(), cliente);
        Promocion promocion = armadoPedido.resolverPromocion(request.getCodigoPromocion());

        Pedido pedido = new Pedido();
        pedido.setFecha(Instant.now());
        pedido.setNumeroSeguimiento(ArmadoPedido.generarNumeroSeguimiento());
        pedido.setCanal(CanalVenta.ONLINE);
        pedido.setMetodoEntrega(metodoEntrega);
        pedido.setCliente(cliente);
        pedido.setDireccion(direccion);
        pedido.setPromocion(promocion);
        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal subtotal = armadoPedido.armarDetalles(pedido, request.getDetalles());
        pedido.setTotal(ArmadoPedido.calcularTotal(subtotal, promocion, metodoEntrega, direccion));
        pedido = pedidoRepository.save(pedido);

        if (PagoService.MERCADO_PAGO.equals(metodoPago)) {
            pagoService.crearPagoConMP(pedido);
        } else if (PagoService.TRANSFERENCIA.equals(metodoPago)) {
            pagoService.crearPagoTransferencia(pedido);
        } else {
            pagoService.crearPagoEfectivo(pedido);
        }
        // After the payment exists: the alert listener needs the payment method (cash alerts now,
        // Mercado Pago and transfers only once they are paid).
        estadoPedidoRegistro.registrar(pedido, null, EstadoPedido.PENDIENTE, null, null);

        return pedido;
    }

    private Direccion resolverDireccion(String metodoEntrega, Long idDireccion, Cliente cliente) {
        boolean tieneDireccion = idDireccion != null && idDireccion > 0;
        if (!ENTREGA_DELIVERY.equals(metodoEntrega)) {
            if (tieneDireccion) {
                throw new BusinessRuleException("El retiro en local no admite dirección");
            }
            return null;
        }
        if (!tieneDireccion) {
            throw new BusinessRuleException("La entrega a domicilio requiere una dirección");
        }
        Direccion direccion = direccionService.findById(idDireccion);
        if (direccion.getCliente() == null
                || !direccion.getCliente().getIdUsuario().equals(cliente.getIdUsuario())) {
            log.error("Cliente {} intentó usar la dirección {} que no le pertenece", cliente.getIdUsuario(), idDireccion);
            throw new BusinessRuleException("La dirección no pertenece al usuario");
        }
        return direccion;
    }

    // ---------------------------------------------------------------------
    // Responses / helpers
    // ---------------------------------------------------------------------

    public PedidoResponse buildResponse(Pedido pedido) {
        return armarResponse(pedido, pagoService.findByPedido(pedido.getIdPedido()).orElse(null),
                detallePedidoRepository.findByPedidoIdPedido(pedido.getIdPedido()),
                historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(pedido.getIdPedido()));
    }

    /**
     * Same as {@link #buildResponse} for a list, with a fixed number of queries instead of several per
     * order. Use it for every list: the day's orders of a busy Saturday are hundreds.
     */
    @Transactional(readOnly = true)
    public List<PedidoResponse> buildResponses(List<Pedido> pedidos) {
        if (pedidos.isEmpty()) return List.of();
        List<Long> ids = pedidos.stream().map(Pedido::getIdPedido).toList();
        Map<Long, Pago> pagos = pagoService.findByPedidos(ids).stream()
                .collect(Collectors.toMap(p -> p.getPedido().getIdPedido(), p -> p));
        Map<Long, List<DetallePedido>> detalles = detallePedidoRepository.findByPedidoIdPedidoIn(ids).stream()
                .collect(Collectors.groupingBy(d -> d.getPedido().getIdPedido()));
        Map<Long, List<HistorialEstado>> historiales = historialEstadoRepository
                .findByPedidoIdPedidoInOrderByFechaHoraAsc(ids).stream()
                .collect(Collectors.groupingBy(h -> h.getPedido().getIdPedido()));
        return pedidos.stream().map(p -> armarResponse(p, pagos.get(p.getIdPedido()),
                detalles.getOrDefault(p.getIdPedido(), List.of()),
                historiales.getOrDefault(p.getIdPedido(), List.of()))).toList();
    }

    private static PedidoResponse armarResponse(Pedido pedido, Pago pago, List<DetallePedido> detalles,
                                                List<HistorialEstado> historial) {
        PedidoResponse response = PedidoResponse.from(pedido);
        if (pago != null) response.setPago(pago);

        List<PedidoResponse.DetallePedidoResponse> detalleResponses = new ArrayList<>();
        for (DetallePedido d : detalles) {
            PedidoResponse.DetallePedidoResponse dr = new PedidoResponse.DetallePedidoResponse();
            dr.setIdDetalle(d.getIdDetalle());
            dr.setCantidad(d.getCantidad());
            dr.setPrecioUnitHist(d.getPrecioUnitHist());
            dr.setProducto(d.getNombre());
            dr.setCantidadBochas(d.getCantidadBochas());
            dr.setMaxSabores(d.getProducto() != null ? d.getProducto().getMaxSabores() : null);
            dr.setGustosEstado(d.getGustosEstado().name());
            dr.setSabores(d.getSabores().stream()
                    .map(s -> s.getSabor().getNombre())
                    .toList());
            dr.setAdicionales(d.getAdicionales().stream()
                    .map(a -> a.getAdicional().getNombre())
                    .toList());
            detalleResponses.add(dr);
        }
        response.setDetalles(detalleResponses);

        response.setHistorial(historial.stream()
                .map(PedidoResponse.HistorialResponse::from)
                .toList());
        response.setAceptadoEn(aceptadoEn(pedido.getTomadoEn(), historial));

        return response;
    }

    /** The first of "taken" and "moved to EN_PREPARACION"; null while neither happened. */
    static Instant aceptadoEn(Instant tomadoEn, List<HistorialEstado> historial) {
        Instant preparacion = historial.stream()
                .filter(h -> EstadoPedido.EN_PREPARACION.name().equals(h.getEstado()))
                .map(HistorialEstado::getFechaHora)
                .min(Instant::compareTo)
                .orElse(null);
        if (tomadoEn == null) return preparacion;
        if (preparacion == null) return tomadoEn;
        return tomadoEn.isBefore(preparacion) ? tomadoEn : preparacion;
    }

    /** Payment method of an order ("efectivo", "mercado_pago", ...), null if it has no payment. */
    public String metodoPago(Long idPedido) {
        return pagoService.getMetodoPago(idPedido);
    }

    /** Current state of an order: the last one of its history. */
    public EstadoPedido estadoActual(Long idPedido) {
        return EstadoPedido.parse(getUltimoEstado(idPedido));
    }

    private String getUltimoEstado(Long idPedido) {
        return historialEstadoRepository
                .findByPedidoIdPedidoOrderByFechaHoraAsc(idPedido)
                .stream()
                .reduce((first, second) -> second)
                .map(HistorialEstado::getEstado)
                .orElse(EstadoPedido.PENDIENTE.name());
    }

    private static String normalizar(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
