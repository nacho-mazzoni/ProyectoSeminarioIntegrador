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
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PedidoService {

    static final String ENTREGA_DELIVERY = "delivery";
    static final String ENTREGA_RETIRO = "retiro";

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;
    private final PromocionRepository promocionRepository;
    private final DireccionService direccionService;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PagoService pagoService;
    private final StockService stockService;

    public PedidoService(PedidoRepository pedidoRepository,
                         DetallePedidoRepository detallePedidoRepository,
                         ProductoRepository productoRepository,
                         SaborRepository saborRepository,
                         AdicionalRepository adicionalRepository,
                         PromocionRepository promocionRepository,
                         DireccionService direccionService,
                         HistorialEstadoRepository historialEstadoRepository,
                         PagoService pagoService,
                         StockService stockService) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
        this.promocionRepository = promocionRepository;
        this.direccionService = direccionService;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pagoService = pagoService;
        this.stockService = stockService;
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
        return cancelar(pedido, "Cancelado por el cliente", null);
    }

    @Transactional
    public Pedido cancelar(Pedido pedido, String motivo) {
        return cancelar(pedido, motivo, null);
    }

    /** Only PENDIENTE or EN_PREPARACION orders can be cancelled; stock is given back. */
    @Transactional
    public Pedido cancelar(Pedido pedido, String motivo, Usuario operador) {
        EstadoPedido estadoActual = EstadoPedido.parse(getUltimoEstado(pedido.getIdPedido()));

        if (estadoActual != EstadoPedido.PENDIENTE && estadoActual != EstadoPedido.EN_PREPARACION) {
            log.error("Intento de cancelar pedido {} con estado {}", pedido.getIdPedido(), estadoActual);
            throw new BusinessRuleException("Solo se pueden cancelar pedidos pendientes o en preparación");
        }

        stockService.reponerPedido(pedido.getIdPedido());

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado(EstadoPedido.CANCELADO.name());
        historial.setNotas(motivo);
        historial.setPedido(pedido);
        historial.setOperador(operador);
        historialEstadoRepository.save(historial);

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
        if (EstadoPedido.CANCELADO.name().equals(estadoActual)) {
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
        String metodoEntrega = normalizar(request.getMetodoEntrega());
        String metodoPago = normalizar(request.getMetodoPago());
        if (!ENTREGA_RETIRO.equals(metodoEntrega) && !ENTREGA_DELIVERY.equals(metodoEntrega)) {
            throw new BusinessRuleException("Método de entrega inválido");
        }
        if (!PagoService.EFECTIVO.equals(metodoPago) && !PagoService.MERCADO_PAGO.equals(metodoPago)) {
            throw new BusinessRuleException("Método de pago inválido");
        }
        if (request.getDetalles() == null || request.getDetalles().isEmpty()) {
            throw new BusinessRuleException("El pedido debe tener al menos un producto");
        }

        Direccion direccion = resolverDireccion(metodoEntrega, request.getIdDireccion(), cliente);
        Promocion promocion = resolverPromocion(request.getCodigoPromocion());

        Pedido pedido = new Pedido();
        pedido.setFecha(Instant.now());
        pedido.setNumeroSeguimiento(generarNumeroSeguimiento());
        pedido.setMetodoEntrega(metodoEntrega);
        pedido.setCliente(cliente);
        pedido.setDireccion(direccion);
        pedido.setPromocion(promocion);
        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal subtotal = BigDecimal.ZERO;
        for (PedidoRequest.DetalleRequest detReq : request.getDetalles()) {
            subtotal = subtotal.add(construirDetalle(pedido, detReq));
        }
        stockService.descontar(request.getDetalles());

        pedido.setTotal(calcularTotal(subtotal, promocion, metodoEntrega, direccion));
        pedido = pedidoRepository.save(pedido);

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado(EstadoPedido.PENDIENTE.name());
        historial.setPedido(pedido);
        historialEstadoRepository.save(historial);

        if (PagoService.MERCADO_PAGO.equals(metodoPago)) {
            pagoService.crearPagoConMP(pedido);
        } else {
            pagoService.crearPagoEfectivo(pedido);
        }

        return pedido;
    }

    private static String generarNumeroSeguimiento() {
        return "RH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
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

    private Promocion resolverPromocion(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return promocionRepository.findVigenteByCodigo(codigo.trim().toUpperCase(Locale.ROOT), Instant.now())
                .orElseThrow(() -> new BusinessRuleException("Promoción inválida, inactiva o fuera de vigencia"));
    }

    /** Validates and saves one order line. Returns its subtotal (unit price x quantity). */
    private BigDecimal construirDetalle(Pedido pedido, PedidoRequest.DetalleRequest detReq) {
        Producto producto = productoRepository.findById(detReq.getIdProducto())
                .orElseThrow(() -> {
                    log.error("Producto no encontrado al crear pedido: {}", detReq.getIdProducto());
                    return new ResourceNotFoundException("Producto no encontrado: " + detReq.getIdProducto());
                });
        if (!Boolean.TRUE.equals(producto.getActivo())) {
            throw new BusinessRuleException("El producto no está disponible: " + producto.getNombre());
        }
        if (detReq.getCantidad() == null || detReq.getCantidad() <= 0) {
            throw new BusinessRuleException("La cantidad debe ser positiva");
        }

        List<Long> idsSabor = detReq.getIdsSabor() != null ? detReq.getIdsSabor() : List.of();
        List<Long> idsAdicional = detReq.getIdsAdicional() != null ? detReq.getIdsAdicional() : List.of();
        validarSabores(producto, idsSabor);

        DetallePedido detalle = new DetallePedido();
        detalle.setCantidad(detReq.getCantidad());
        detalle.setPedido(pedido);
        detalle.setProducto(producto);

        Set<DetallePedidoSabor> sabores = new HashSet<>();
        for (Long idSabor : idsSabor) {
            Sabor sabor = saborRepository.findById(idSabor)
                    .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
            if (!Boolean.TRUE.equals(sabor.getDisponible())) {
                throw new BusinessRuleException("El sabor no está disponible: " + sabor.getNombre());
            }
            DetallePedidoSabor dps = new DetallePedidoSabor();
            dps.setId(new DetallePedidoSaborId(null, idSabor));
            dps.setDetallePedido(detalle);
            dps.setSabor(sabor);
            sabores.add(dps);
        }
        detalle.setSabores(sabores);

        BigDecimal precioAdicionales = BigDecimal.ZERO;
        Set<DetallePedidoAdicional> adicionales = new HashSet<>();
        for (Long idAdicional : idsAdicional) {
            Adicional adic = adicionalRepository.findById(idAdicional)
                    .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado: " + idAdicional));
            if (!Boolean.TRUE.equals(adic.getDisponible())) {
                throw new BusinessRuleException("El adicional no está disponible: " + adic.getNombre());
            }
            if (adic.getPrecioExtra() != null) {
                precioAdicionales = precioAdicionales.add(adic.getPrecioExtra());
            }
            DetallePedidoAdicional dpa = new DetallePedidoAdicional();
            dpa.setId(new DetallePedidoAdicionalId(null, idAdicional));
            dpa.setDetallePedido(detalle);
            dpa.setAdicional(adic);
            adicionales.add(dpa);
        }
        detalle.setAdicionales(adicionales);

        BigDecimal precioUnitario = calcularPrecioUnitario(producto, idsSabor.size(), precioAdicionales);
        detalle.setPrecioUnitHist(precioUnitario);
        detallePedidoRepository.save(detalle);

        return precioUnitario.multiply(BigDecimal.valueOf(detReq.getCantidad()));
    }

    private void validarSabores(Producto producto, List<Long> idsSabor) {
        if (new HashSet<>(idsSabor).size() != idsSabor.size()) {
            throw new BusinessRuleException("No se permiten sabores repetidos");
        }
        boolean requiereSabores = Boolean.TRUE.equals(producto.getCategoria().getRequiereSabores());
        if (!requiereSabores && !idsSabor.isEmpty()) {
            throw new BusinessRuleException("El producto no admite sabores");
        }
        if (requiereSabores && idsSabor.isEmpty()) {
            throw new BusinessRuleException("El producto " + producto.getNombre() + " requiere al menos un sabor");
        }
        if (idsSabor.size() > producto.getMaxSabores()) {
            log.error("Producto {} excede maximo de sabores: {} > {}", producto.getNombre(),
                    idsSabor.size(), producto.getMaxSabores());
            throw new BusinessRuleException("Máximo " + producto.getMaxSabores() + " sabores para " + producto.getNombre());
        }
        if (producto.getMaxBochas() != null) {
            if (idsSabor.isEmpty()) {
                throw new BusinessRuleException("El producto " + producto.getNombre() + " requiere al menos 1 bocha");
            }
            if (idsSabor.size() > producto.getMaxBochas()) {
                throw new BusinessRuleException("Máximo " + producto.getMaxBochas() + " bochas para " + producto.getNombre());
            }
        }
        if (!idsSabor.isEmpty() && producto.getSabores() != null && !producto.getSabores().isEmpty()) {
            Set<Long> permitidos = producto.getSabores().stream()
                    .map(Sabor::getIdSabor)
                    .collect(Collectors.toSet());
            for (Long idSabor : idsSabor) {
                if (!permitidos.contains(idSabor)) {
                    log.error("Sabor {} no está permitido para el producto {}", idSabor, producto.getNombre());
                    throw new BusinessRuleException("El sabor seleccionado no está disponible para " + producto.getNombre());
                }
            }
        }
    }

    /** Base price + extra scoops + add-ons. Must match the price shown by the web cart (cart-utils.ts). */
    static BigDecimal calcularPrecioUnitario(Producto producto, int cantidadSabores, BigDecimal precioAdicionales) {
        BigDecimal precio = producto.getPrecioBase();
        if (producto.getMaxBochas() != null && producto.getPrecioPorBocha() != null && cantidadSabores > 1) {
            precio = precio.add(producto.getPrecioPorBocha().multiply(BigDecimal.valueOf(cantidadSabores - 1)));
        }
        return precio.add(precioAdicionales);
    }

    static BigDecimal calcularTotal(BigDecimal subtotal, Promocion promocion, String metodoEntrega, Direccion direccion) {
        BigDecimal total = subtotal;
        if (promocion != null) {
            BigDecimal descuento = subtotal.multiply(promocion.getPorcDesc())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            total = total.subtract(descuento);
        }
        if (ENTREGA_DELIVERY.equalsIgnoreCase(metodoEntrega) && direccion != null) {
            total = total.add(direccion.getZonaEnvio().getCostoEnvio());
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    // ---------------------------------------------------------------------
    // Responses / helpers
    // ---------------------------------------------------------------------

    public PedidoResponse buildResponse(Pedido pedido) {
        PedidoResponse response = PedidoResponse.from(pedido);

        response.setMetodoPago(pagoService.getMetodoPago(pedido.getIdPedido()));
        response.setEstadoPago(pagoService.getEstadoPago(pedido.getIdPedido()));
        response.setInitPoint(pagoService.getInitPoint(pedido.getIdPedido()));

        List<DetallePedido> detalles = detallePedidoRepository.findByPedidoIdPedido(pedido.getIdPedido());
        List<PedidoResponse.DetallePedidoResponse> detalleResponses = new ArrayList<>();
        for (DetallePedido d : detalles) {
            PedidoResponse.DetallePedidoResponse dr = new PedidoResponse.DetallePedidoResponse();
            dr.setIdDetalle(d.getIdDetalle());
            dr.setCantidad(d.getCantidad());
            dr.setPrecioUnitHist(d.getPrecioUnitHist());
            dr.setProducto(d.getProducto().getNombre());
            dr.setSabores(d.getSabores().stream()
                    .map(s -> s.getSabor().getNombre())
                    .toList());
            dr.setAdicionales(d.getAdicionales().stream()
                    .map(a -> a.getAdicional().getNombre())
                    .toList());
            detalleResponses.add(dr);
        }
        response.setDetalles(detalleResponses);

        List<HistorialEstado> historial = historialEstadoRepository
                .findByPedidoIdPedidoOrderByFechaHoraAsc(pedido.getIdPedido());
        response.setHistorial(historial.stream()
                .map(PedidoResponse.HistorialResponse::from)
                .toList());

        return response;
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
