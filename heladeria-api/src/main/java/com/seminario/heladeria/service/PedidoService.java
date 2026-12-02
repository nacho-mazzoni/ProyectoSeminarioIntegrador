package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.EditarPedidoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;
    private final PromocionRepository promocionRepository;
    private final DireccionService direccionService;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PagoService pagoService;

    public PedidoService(PedidoRepository pedidoRepository,
                         DetallePedidoRepository detallePedidoRepository,
                         ProductoRepository productoRepository,
                         SaborRepository saborRepository,
                         AdicionalRepository adicionalRepository,
                         PromocionRepository promocionRepository,
                         DireccionService direccionService,
                         HistorialEstadoRepository historialEstadoRepository,
                         PagoService pagoService) {
        this.pedidoRepository = pedidoRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
        this.promocionRepository = promocionRepository;
        this.direccionService = direccionService;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pagoService = pagoService;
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

        restaurarStock(pedido.getIdPedido());

        detallePedidoRepository.deleteByPedidoIdPedido(pedido.getIdPedido());

        if (request.getIdDireccion() != null) {
            Direccion direccion = direccionService.findById(request.getIdDireccion());
            pedido.setDireccion(direccion);
        }

        Long pedidoId = pedido.getIdPedido();
        Promocion promocion = null;
        if (request.getCodigoPromocion() != null && !request.getCodigoPromocion().isBlank()) {
            promocion = promocionRepository.findByCodigoAndActivaTrue(request.getCodigoPromocion())
                    .orElseThrow(() -> {
                        log.error("Promoción inválida o inactiva al editar pedido {}: {}", pedidoId, request.getCodigoPromocion());
                        return new BusinessRuleException("Promoción inválida o inactiva");
                    });
            pedido.setPromocion(promocion);
        } else {
            pedido.setPromocion(null);
        }

        BigDecimal total = BigDecimal.ZERO;

        for (PedidoRequest.DetalleRequest detReq : request.getDetalles()) {
            Producto producto = productoRepository.findById(detReq.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + detReq.getIdProducto()));

            if (producto.getStockEnvases() < detReq.getCantidad()) {
                throw new BusinessRuleException("Stock insuficiente para: " + producto.getNombre());
            }

            DetallePedido detalle = new DetallePedido();
            detalle.setCantidad(detReq.getCantidad());
            BigDecimal precioUnitario = producto.getPrecioBase();
            if (producto.getMaxBochas() != null && detReq.getIdsSabor() != null && detReq.getIdsSabor().size() > 1) {
                precioUnitario = precioUnitario.add(
                        producto.getPrecioPorBocha().multiply(BigDecimal.valueOf(detReq.getIdsSabor().size() - 1)));
            }
            detalle.setPrecioUnitHist(precioUnitario);
            detalle.setPedido(pedido);
            detalle.setProducto(producto);

            Set<DetallePedidoSabor> sabores = new HashSet<>();
            if (detReq.getIdsSabor() != null) {
                for (Long idSabor : detReq.getIdsSabor()) {
                    Sabor sabor = saborRepository.findById(idSabor)
                            .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
                    DetallePedidoSabor dps = new DetallePedidoSabor();
                    dps.setId(new DetallePedidoSaborId(null, idSabor));
                    dps.setDetallePedido(detalle);
                    dps.setSabor(sabor);
                    sabores.add(dps);
                }
            }
            detalle.setSabores(sabores);

            Set<DetallePedidoAdicional> adicionales = new HashSet<>();
            if (detReq.getIdsAdicional() != null) {
                for (Long idAdicional : detReq.getIdsAdicional()) {
                    Adicional adic = adicionalRepository.findById(idAdicional)
                            .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado: " + idAdicional));
                    DetallePedidoAdicional dpa = new DetallePedidoAdicional();
                    dpa.setId(new DetallePedidoAdicionalId(null, idAdicional));
                    dpa.setDetallePedido(detalle);
                    dpa.setAdicional(adic);
                    adicionales.add(dpa);
                }
            }
            detalle.setAdicionales(adicionales);

            detallePedidoRepository.save(detalle);

            BigDecimal subtotal = precioUnitario
                    .multiply(BigDecimal.valueOf(detReq.getCantidad()));
            total = total.add(subtotal);

            producto.setStockEnvases(producto.getStockEnvases() - detReq.getCantidad());
            productoRepository.save(producto);
        }

        if (promocion != null) {
            BigDecimal descuento = total.multiply(promocion.getPorcDesc())
                    .divide(BigDecimal.valueOf(100));
            total = total.subtract(descuento);
        }

        if ("delivery".equalsIgnoreCase(pedido.getMetodoEntrega())) {
            total = total.add(pedido.getDireccion().getZonaEnvio().getCostoEnvio());
        }

        pedido.setTotal(total);
        pedido = pedidoRepository.save(pedido);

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
        Pedido pedido = new Pedido();
        pedido.setFecha(Instant.now());
        pedido.setMetodoEntrega(request.getMetodoEntrega());
        pedido.setCliente(cliente);

        if (request.getIdDireccion() != null && request.getIdDireccion() > 0) {
            Direccion direccion = direccionService.findById(request.getIdDireccion());
            pedido.setDireccion(direccion);
        }

        Promocion promocion = null;
        if (request.getCodigoPromocion() != null && !request.getCodigoPromocion().isBlank()) {
            promocion = promocionRepository.findByCodigoAndActivaTrue(request.getCodigoPromocion())
                    .orElseThrow(() -> new BusinessRuleException("Promoción inválida o inactiva"));
            pedido.setPromocion(promocion);
        }

        pedido.setTotal(BigDecimal.ZERO);
        pedido = pedidoRepository.save(pedido);

        BigDecimal total = BigDecimal.ZERO;

        for (PedidoRequest.DetalleRequest detReq : request.getDetalles()) {
            Producto producto = productoRepository.findById(detReq.getIdProducto())
                    .orElseThrow(() -> {
                        log.error("Producto no encontrado al crear/editar pedido: {}", detReq.getIdProducto());
                        return new ResourceNotFoundException("Producto no encontrado: " + detReq.getIdProducto());
                    });

            if (producto.getStockEnvases() < detReq.getCantidad()) {
                log.error("Stock insuficiente para {}: disponible {}, solicitado {}",
                        producto.getNombre(), producto.getStockEnvases(), detReq.getCantidad());
                throw new BusinessRuleException("Stock insuficiente para: " + producto.getNombre());
            }

            if (producto.getCategoria().getRequiereSabores() &&
                    (detReq.getIdsSabor() == null || detReq.getIdsSabor().isEmpty())) {
                log.error("Producto {} requiere sabores pero no se enviaron", producto.getNombre());
                throw new BusinessRuleException("El producto " + producto.getNombre() + " requiere al menos un sabor");
            }
            if (detReq.getIdsSabor() != null && detReq.getIdsSabor().size() > producto.getMaxSabores()) {
                log.error("Producto {} excede maximo de sabores: {} > {}", producto.getNombre(),
                        detReq.getIdsSabor().size(), producto.getMaxSabores());
                throw new BusinessRuleException("Máximo " + producto.getMaxSabores() + " sabores para " + producto.getNombre());
            }

            if (producto.getMaxBochas() != null) {
                int bochas = detReq.getIdsSabor() != null ? detReq.getIdsSabor().size() : 0;
                if (bochas < 1) {
                    throw new BusinessRuleException("El producto " + producto.getNombre() + " requiere al menos 1 bocha");
                }
                if (bochas > producto.getMaxBochas()) {
                    throw new BusinessRuleException("Máximo " + producto.getMaxBochas() + " bochas para " + producto.getNombre());
                }
            }

            if (detReq.getIdsSabor() != null && !detReq.getIdsSabor().isEmpty() &&
                    producto.getSabores() != null && !producto.getSabores().isEmpty()) {
                Set<Long> allowedIds = producto.getSabores().stream()
                        .map(Sabor::getIdSabor)
                        .collect(java.util.stream.Collectors.toSet());
                for (Long idSabor : detReq.getIdsSabor()) {
                    if (!allowedIds.contains(idSabor)) {
                        log.error("Sabor {} no está permitido para el producto {}", idSabor, producto.getNombre());
                        throw new BusinessRuleException("El sabor seleccionado no está disponible para " + producto.getNombre());
                    }
                }
            }

            DetallePedido detalle = new DetallePedido();
            detalle.setCantidad(detReq.getCantidad());
            BigDecimal precioUnitario = producto.getPrecioBase();
            if (producto.getMaxBochas() != null && detReq.getIdsSabor() != null && detReq.getIdsSabor().size() > 1) {
                precioUnitario = precioUnitario.add(
                        producto.getPrecioPorBocha().multiply(BigDecimal.valueOf(detReq.getIdsSabor().size() - 1)));
            }
            detalle.setPrecioUnitHist(precioUnitario);
            detalle.setPedido(pedido);
            detalle.setProducto(producto);

            Set<DetallePedidoSabor> sabores = new HashSet<>();
            if (detReq.getIdsSabor() != null) {
                for (Long idSabor : detReq.getIdsSabor()) {
                    Sabor sabor = saborRepository.findById(idSabor)
                            .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
                    DetallePedidoSabor dps = new DetallePedidoSabor();
                    dps.setId(new DetallePedidoSaborId(null, idSabor));
                    dps.setDetallePedido(detalle);
                    dps.setSabor(sabor);
                    sabores.add(dps);
                }
            }
            detalle.setSabores(sabores);

            Set<DetallePedidoAdicional> adicionales = new HashSet<>();
            if (detReq.getIdsAdicional() != null) {
                for (Long idAdicional : detReq.getIdsAdicional()) {
                    Adicional adic = adicionalRepository.findById(idAdicional)
                            .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado: " + idAdicional));
                    DetallePedidoAdicional dpa = new DetallePedidoAdicional();
                    dpa.setId(new DetallePedidoAdicionalId(null, idAdicional));
                    dpa.setDetallePedido(detalle);
                    dpa.setAdicional(adic);
                    adicionales.add(dpa);
                }
            }
            detalle.setAdicionales(adicionales);

            detallePedidoRepository.save(detalle);

            BigDecimal subtotal = precioUnitario
                    .multiply(BigDecimal.valueOf(detReq.getCantidad()));
            total = total.add(subtotal);

            producto.setStockEnvases(producto.getStockEnvases() - detReq.getCantidad());
            productoRepository.save(producto);
        }

        if (promocion != null) {
            BigDecimal descuento = total.multiply(promocion.getPorcDesc())
                    .divide(BigDecimal.valueOf(100));
            total = total.subtract(descuento);
        }

        if ("delivery".equalsIgnoreCase(request.getMetodoEntrega()) && pedido.getDireccion() != null) {
            total = total.add(pedido.getDireccion().getZonaEnvio().getCostoEnvio());
        }

        pedido.setTotal(total);
        pedido = pedidoRepository.save(pedido);

        if ("mercado_pago".equals(request.getMetodoPago())) {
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
        List<DetallePedido> detalles = detallePedidoRepository.findByPedidoIdPedido(idPedido);
        for (DetallePedido detalle : detalles) {
            Producto producto = detalle.getProducto();
            producto.setStockEnvases(producto.getStockEnvases() + detalle.getCantidad());
            productoRepository.save(producto);
        }
    }
}