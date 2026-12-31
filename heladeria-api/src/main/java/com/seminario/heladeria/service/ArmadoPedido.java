package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Order-building rules shared by every sales channel (online shop and counter):
 * validates and saves the order lines, prices them and discounts stock.
 *
 * <p>All prices are computed here from the database, never trusted from the client.
 * Callers must run inside a transaction so a failure rolls back lines and stock together.</p>
 */
@Slf4j
@Component
public class ArmadoPedido {

    /** Together they keep every sum of units and grams far from the limit of an int. */
    public static final int MAX_LINEAS = 100;
    public static final int MAX_CANTIDAD = 1000;
    private static final String SIN_HELADO = "Los adicionales van con un pote, un cucurucho o un vasito";

    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final AdicionalRepository adicionalRepository;
    private final PromocionRepository promocionRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final StockService stockService;

    public ArmadoPedido(ProductoRepository productoRepository,
                        SaborRepository saborRepository,
                        AdicionalRepository adicionalRepository,
                        PromocionRepository promocionRepository,
                        DetallePedidoRepository detallePedidoRepository,
                        StockService stockService) {
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.adicionalRepository = adicionalRepository;
        this.promocionRepository = promocionRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.stockService = stockService;
    }

    /**
     * Validates and saves every line of an already persisted order, then discounts the stock
     * they need. Returns the subtotal (sum of unit price x quantity), before discounts/shipping.
     */
    public BigDecimal armarDetalles(Pedido pedido, List<PedidoRequest.DetalleRequest> detalles) {
        if (detalles == null || detalles.isEmpty()) {
            throw new BusinessRuleException("El pedido debe tener al menos un producto");
        }
        if (detalles.size() > MAX_LINEAS) {
            throw new BusinessRuleException("El pedido admite hasta " + MAX_LINEAS + " productos distintos");
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        for (PedidoRequest.DetalleRequest detReq : detalles) {
            subtotal = subtotal.add(construirDetalle(pedido, detReq));
        }
        validarAdicionales(detalles);
        stockService.descontar(pedido, detalles);
        return subtotal;
    }

    public Promocion resolverPromocion(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return promocionRepository.findVigenteByCodigo(codigo.trim().toUpperCase(Locale.ROOT), Instant.now())
                .orElseThrow(() -> new BusinessRuleException("Promoción inválida, inactiva o fuera de vigencia"));
    }

    public static String generarNumeroSeguimiento() {
        return "RH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
    }

    /** Validates and saves one order line. Returns its subtotal (unit price x quantity). */
    private BigDecimal construirDetalle(Pedido pedido, PedidoRequest.DetalleRequest detReq) {
        if (detReq.getIdAdicional() != null) {
            return construirDetalleAdicional(pedido, detReq);
        }
        if (detReq.getIdProducto() == null) {
            throw new BusinessRuleException("El producto es obligatorio");
        }
        Producto producto = productoRepository.findById(detReq.getIdProducto())
                .orElseThrow(() -> {
                    log.error("Producto no encontrado al crear pedido: {}", detReq.getIdProducto());
                    return new ResourceNotFoundException("Producto no encontrado: " + detReq.getIdProducto());
                });
        if (!Boolean.TRUE.equals(producto.getActivo())) {
            throw new BusinessRuleException("El producto no está disponible: " + producto.getNombre());
        }
        validarCantidad(detReq.getCantidad());

        List<Long> idsSabor = detReq.getIdsSabor() != null ? detReq.getIdsSabor() : List.of();
        List<Long> idsAdicional = detReq.getIdsAdicional() != null ? detReq.getIdsAdicional() : List.of();
        boolean mostrador = pedido.getCanal() == CanalVenta.MOSTRADOR;
        // Counter: flavours are registered after the sale, so the scoops come from the line itself.
        int bochas = mostrador ? validarVentaMostrador(producto, idsSabor, detReq.getCantidadBochas())
                : idsSabor.size();
        if (!mostrador) {
            validarSabores(producto, idsSabor);
        }

        DetallePedido detalle = new DetallePedido();
        detalle.setCantidad(detReq.getCantidad());
        detalle.setCantidadBochas(producto.getMaxBochas() != null ? bochas : null);
        if (mostrador && StockService.consumeSabores(producto)) {
            detalle.setGustosEstado(GustosEstado.PENDIENTE);
        }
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

        if (!idsAdicional.isEmpty() && !admiteAdicionales(producto)) {
            throw new BusinessRuleException(SIN_HELADO);
        }
        BigDecimal precioAdicionales = BigDecimal.ZERO;
        Set<DetallePedidoAdicional> adicionales = new HashSet<>();
        for (Long idAdicional : idsAdicional) {
            Adicional adic = adicionalDisponible(idAdicional);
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

        BigDecimal precioUnitario = calcularPrecioUnitario(producto, bochas, precioAdicionales);
        detalle.setPrecioUnitHist(precioUnitario);
        detallePedidoRepository.save(detalle);

        return precioUnitario.multiply(BigDecimal.valueOf(detReq.getCantidad()));
    }

    /** Potes, cones and cups: the products with loose ice cream. Must match cart-utils.ts. */
    static boolean admiteAdicionales(Producto producto) {
        return StockService.consumeSabores(producto);
    }

    /** Add-ons are never sold alone: the order needs a product that takes them. */
    private void validarAdicionales(List<PedidoRequest.DetalleRequest> detalles) {
        boolean lleva = detalles.stream().anyMatch(d -> d.getIdAdicional() != null);
        if (lleva && detalles.stream()
                .filter(d -> d.getIdProducto() != null)
                .noneMatch(d -> productoRepository.findById(d.getIdProducto()).map(ArmadoPedido::admiteAdicionales).orElse(false))) {
            throw new BusinessRuleException(SIN_HELADO);
        }
    }

    /** An add-on sold as its own line: no flavours, no scoops and no stock to discount. */
    private BigDecimal construirDetalleAdicional(Pedido pedido, PedidoRequest.DetalleRequest detReq) {
        if (detReq.getIdProducto() != null || tiene(detReq.getIdsSabor()) || tiene(detReq.getIdsAdicional())
                || detReq.getCantidadBochas() != null) {
            throw new BusinessRuleException("Un adicional va en su propia línea del pedido");
        }
        validarCantidad(detReq.getCantidad());
        Adicional adicional = adicionalDisponible(detReq.getIdAdicional());

        DetallePedido detalle = new DetallePedido();
        detalle.setCantidad(detReq.getCantidad());
        detalle.setPedido(pedido);
        detalle.setAdicional(adicional);
        detalle.setPrecioUnitHist(adicional.getPrecioExtra());
        detallePedidoRepository.save(detalle);

        return adicional.getPrecioExtra().multiply(BigDecimal.valueOf(detReq.getCantidad()));
    }

    private Adicional adicionalDisponible(Long idAdicional) {
        Adicional adicional = adicionalRepository.findById(idAdicional)
                .orElseThrow(() -> new ResourceNotFoundException("Adicional no encontrado: " + idAdicional));
        if (!Boolean.TRUE.equals(adicional.getDisponible())) {
            throw new BusinessRuleException("El adicional no está disponible: " + adicional.getNombre());
        }
        return adicional;
    }

    private static boolean tiene(List<Long> ids) {
        return ids != null && !ids.isEmpty();
    }

    private static void validarCantidad(Integer cantidad) {
        if (cantidad == null || cantidad <= 0) {
            throw new BusinessRuleException("La cantidad debe ser positiva");
        }
        if (cantidad > MAX_CANTIDAD) {
            throw new BusinessRuleException("Se pueden pedir hasta " + MAX_CANTIDAD + " unidades por producto");
        }
    }

    /**
     * Counter sales never carry flavours (the customer has not chosen yet). Returns the scoops of
     * the line: the requested amount for cones/cups, 0 for every other product.
     */
    private int validarVentaMostrador(Producto producto, List<Long> idsSabor, Integer cantidadBochas) {
        if (!idsSabor.isEmpty()) {
            throw new BusinessRuleException("En el mostrador los gustos se cargan después de la venta");
        }
        Integer maxBochas = producto.getMaxBochas();
        if (maxBochas == null) {
            return 0;
        }
        if (cantidadBochas == null || cantidadBochas < 1) {
            throw new BusinessRuleException("Indicá cuántas bochas lleva " + producto.getNombre());
        }
        if (cantidadBochas > maxBochas) {
            throw new BusinessRuleException("Máximo " + maxBochas + " bochas para " + producto.getNombre());
        }
        return cantidadBochas;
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

    /** Base price + extra scoops + add-ons. Must match the price shown by the web (cart-utils.ts). */
    public static BigDecimal calcularPrecioUnitario(Producto producto, int cantidadSabores, BigDecimal precioAdicionales) {
        BigDecimal precio = producto.getPrecioBase();
        if (producto.getMaxBochas() != null && producto.getPrecioPorBocha() != null && cantidadSabores > 1) {
            precio = precio.add(producto.getPrecioPorBocha().multiply(BigDecimal.valueOf(cantidadSabores - 1)));
        }
        return precio.add(precioAdicionales);
    }

    /** Subtotal - promotion discount (HALF_UP to cents) + shipping cost for deliveries. */
    public static BigDecimal calcularTotal(BigDecimal subtotal, Promocion promocion, String metodoEntrega, Direccion direccion) {
        BigDecimal total = subtotal;
        if (promocion != null) {
            BigDecimal descuento = subtotal.multiply(promocion.getPorcDesc())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            total = total.subtract(descuento);
        }
        if (PedidoService.ENTREGA_DELIVERY.equalsIgnoreCase(metodoEntrega) && direccion != null) {
            total = total.add(direccion.getZonaEnvio().getCostoEnvio());
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
