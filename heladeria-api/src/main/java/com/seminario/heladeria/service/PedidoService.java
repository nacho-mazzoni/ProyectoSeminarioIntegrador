package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.EditarPedidoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PedidoService {

    private static final String ENTREGA_DELIVERY = "delivery";

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;
    private final PromocionRepository promocionRepository;
    private final DireccionService direccionService;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PagoService pagoService;
    private final EntityManager entityManager;

    public PedidoService(PedidoRepository pedidoRepository,
                         DetallePedidoRepository detallePedidoRepository,
                         ProductoRepository productoRepository,
                         SaborRepository saborRepository,
                         AdicionalRepository adicionalRepository,
                         PromocionRepository promocionRepository,
                         DireccionService direccionService,
                         HistorialEstadoRepository historialEstadoRepository,
                         PagoService pagoService,
                         EntityManager entityManager) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
        this.promocionRepository = promocionRepository;
        this.direccionService = direccionService;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pagoService = pagoService;
        this.entityManager = entityManager;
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

    @Transactional
    public Pedido cancelar(Pedido pedido) {
        return cancelar(pedido, "Cancelado por el cliente");
    }

    @Transactional
    public Pedido cancelar(Pedido pedido, String notas) {
        String estadoActual = getUltimoEstado(pedido.getIdPedido());

        if (!"PENDIENTE".equals(estadoActual) && !"EN_PREPARACION".equals(estadoActual)) {
            log.error("Intento de cancelar pedido {} con estado {}", pedido.getIdPedido(), estadoActual);
            throw new BusinessRuleException("Solo se pueden cancelar pedidos pendientes o en preparación");
        }

        restaurarStock(pedido.getIdPedido());

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado("CANCELADO");
        historial.setNotas(notas != null ? notas : "Cancelado por el cliente");
        historial.setPedido(pedido);
        historialEstadoRepository.save(historial);

        return pedido;
    }

    @Transactional
    public Pedido editar(Pedido pedido, EditarPedidoRequest request) {
        String estadoActual = getUltimoEstado(pedido.getIdPedido());
        if (!"PENDIENTE".equals(estadoActual)) {
            log.error("Intento de editar pedido {} con estado {}", pedido.getIdPedido(), estadoActual);
            throw new BusinessRuleException("Solo se pueden editar pedidos pendientes");
        }
        if (PagoService.MERCADO_PAGO.equals(pagoService.getMetodoPago(pedido.getIdPedido()))) {
            // The MP checkout preference was created with the original total.
            throw new BusinessRuleException(
                    "Los pedidos con Mercado Pago no se pueden editar. Cancelalo y hacé uno nuevo.");
        }

        restaurarStock(pedido.getIdPedido());
        detallePedidoRepository.deleteByPedidoIdPedido(pedido.getIdPedido());

        if (request.getIdDireccion() != null && request.getIdDireccion() > 0) {
            pedido.setDireccion(resolverDireccion(request.getIdDireccion(), pedido.getCliente()));
        }
        validarEntrega(pedido.getMetodoEntrega(), pedido.getDireccion());

        Promocion promocion = resolverPromocion(request.getCodigoPromocion());
        pedido.setPromocion(promocion);

        BigDecimal subtotal = agregarDetalles(pedido, request.getDetalles());
        pedido.setTotal(calcularTotal(subtotal, promocion, pedido.getMetodoEntrega(), pedido.getDireccion()));
        pedido = pedidoRepository.save(pedido);
        pagoService.actualizarMonto(pedido);

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado("PENDIENTE");
        historial.setNotas("Pedido modificado por el cliente");
        historial.setPedido(pedido);
        historialEstadoRepository.save(historial);

        return pedido;
    }

    public record PedidoCreado(Pedido pedido, String initPoint) {}

    /**
     * Creates the order, its payment record and (for Mercado Pago) the checkout preference
     * in a single transaction: if Mercado Pago fails, the order and stock changes roll back.
     */
    @Transactional
    public PedidoCreado crearConPago(Cliente cliente, PedidoRequest request) {
        Pedido pedido = crear(cliente, request);
        String initPoint = null;
        if (PagoService.MERCADO_PAGO.equals(request.getMetodoPago())) {
            initPoint = pagoService.crearPreferenciaMP(pedido);
        }
        return new PedidoCreado(pedido, initPoint);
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

        if ("PENDIENTE".equals(estadoActual)) {
            cancelar(pedido, "Cancelado automáticamente: el pago con Mercado Pago no se completó a tiempo");
            pagoService.marcarCancelado(pago);
            return true;
        }
        if ("CANCELADO".equals(estadoActual)) {
            pagoService.marcarCancelado(pago);
        }
        return false;
    }

    @Transactional
    public Pedido crear(Cliente cliente, PedidoRequest request) {
        Direccion direccion = resolverDireccion(request.getIdDireccion(), cliente);
        validarEntrega(request.getMetodoEntrega(), direccion);
        Promocion promocion = resolverPromocion(request.getCodigoPromocion());

        Pedido pedido = new Pedido();
        pedido.setFecha(Instant.now());
        pedido.setMetodoEntrega(request.getMetodoEntrega());
        pedido.setCliente(cliente);
        pedido.setDireccion(direccion);
        pedido.setPromocion(promocion);
        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal subtotal = agregarDetalles(pedido, request.getDetalles());
        pedido.setTotal(calcularTotal(subtotal, promocion, request.getMetodoEntrega(), direccion));
        pedido = pedidoRepository.save(pedido);

        if (PagoService.MERCADO_PAGO.equals(request.getMetodoPago())) {
            pagoService.crearPagoConMP(pedido);
        } else {
            pagoService.crearPagoEfectivo(pedido);
        }

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado("PENDIENTE");
        historial.setPedido(pedido);
        historialEstadoRepository.save(historial);

        return pedido;
    }

    // ---------------------------------------------------------------------
    // Shared order building / validation (used by crear and editar)
    // ---------------------------------------------------------------------

    private Direccion resolverDireccion(Long idDireccion, Cliente cliente) {
        if (idDireccion == null || idDireccion <= 0) {
            return null;
        }
        Direccion direccion = direccionService.findById(idDireccion);
        if (direccion.getCliente() == null
                || !direccion.getCliente().getIdUsuario().equals(cliente.getIdUsuario())) {
            log.error("Cliente {} intentó usar la dirección {} que no le pertenece", cliente.getIdUsuario(), idDireccion);
            throw new BusinessRuleException("La dirección no pertenece al usuario");
        }
        return direccion;
    }

    private void validarEntrega(String metodoEntrega, Direccion direccion) {
        if (ENTREGA_DELIVERY.equalsIgnoreCase(metodoEntrega) && direccion == null) {
            throw new BusinessRuleException("Para delivery tenés que elegir una dirección de entrega");
        }
    }

    private Promocion resolverPromocion(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        Promocion promocion = promocionRepository.findByCodigoAndActivaTrue(codigo)
                .orElseThrow(() -> new BusinessRuleException("Promoción inválida o inactiva"));
        if (!promocion.estaVigente(Instant.now())) {
            log.error("Intento de usar promoción fuera de vigencia: {}", codigo);
            throw new BusinessRuleException("La promoción no está vigente");
        }
        return promocion;
    }

    /** Validates and saves every order line, then discounts stock. Returns the subtotal. */
    private BigDecimal agregarDetalles(Pedido pedido, List<PedidoRequest.DetalleRequest> detalles) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (PedidoRequest.DetalleRequest detReq : detalles) {
            subtotal = subtotal.add(construirDetalle(pedido, detReq));
        }
        descontarStock(detalles);
        return subtotal;
    }

    private BigDecimal construirDetalle(Pedido pedido, PedidoRequest.DetalleRequest detReq) {
        Producto producto = productoRepository.findById(detReq.getIdProducto())
                .orElseThrow(() -> {
                    log.error("Producto no encontrado al crear/editar pedido: {}", detReq.getIdProducto());
                    return new ResourceNotFoundException("Producto no encontrado: " + detReq.getIdProducto());
                });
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
                throw new BusinessRuleException("El sabor " + sabor.getNombre() + " no está disponible");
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
                throw new BusinessRuleException("El adicional " + adic.getNombre() + " no está disponible");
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
        if (Boolean.TRUE.equals(producto.getCategoria().getRequiereSabores()) && idsSabor.isEmpty()) {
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

    public PedidoResponse buildResponse(Pedido pedido) {
        PedidoResponse response = PedidoResponse.from(pedido);

        String metodoPago = pagoService.getMetodoPago(pedido.getIdPedido());
        String estadoPago = pagoService.getEstadoPago(pedido.getIdPedido());
        response.setMetodoPago(metodoPago);
        response.setEstadoPago(estadoPago);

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
                .orElse("PENDIENTE");
    }

    private void restaurarStock(Long idPedido) {
        Map<Long, Integer> porProducto = new TreeMap<>();
        for (DetallePedido detalle : detallePedidoRepository.findByPedidoIdPedido(idPedido)) {
            porProducto.merge(detalle.getProducto().getIdProducto(), detalle.getCantidad(), Integer::sum);
        }
        Instant ahora = Instant.now();
        porProducto.forEach((idProducto, cantidad) -> {
            productoRepository.reponerStock(idProducto, cantidad, ahora);
            refrescarProducto(idProducto);
        });
    }

    /**
     * Bulk UPDATEs bypass the persistence context: reload the Producto if it is already
     * managed so later reads in the same transaction see the real stock.
     */
    private void refrescarProducto(Long idProducto) {
        Producto cargado = entityManager.find(Producto.class, idProducto);
        if (cargado != null) {
            entityManager.refresh(cargado);
        }
    }

    /**
     * Discounts stock with one atomic UPDATE per product. Quantities are grouped per product
     * (two lines of the same product can't jointly exceed stock) and processed in id order
     * so concurrent orders lock rows in the same order and don't deadlock.
     */
    private void descontarStock(List<PedidoRequest.DetalleRequest> detalles) {
        Map<Long, Integer> porProducto = new TreeMap<>();
        for (PedidoRequest.DetalleRequest d : detalles) {
            porProducto.merge(d.getIdProducto(), d.getCantidad(), Integer::sum);
        }
        Instant ahora = Instant.now();
        porProducto.forEach((idProducto, cantidad) -> {
            if (productoRepository.descontarStock(idProducto, cantidad, ahora) == 0) {
                String nombre = productoRepository.findById(idProducto)
                        .map(Producto::getNombre)
                        .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + idProducto));
                log.error("Stock insuficiente para {} (solicitado {})", nombre, cantidad);
                throw new BusinessRuleException("Stock insuficiente para: " + nombre);
            }
            refrescarProducto(idProducto);
        });
    }
}