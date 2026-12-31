package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.DetallePedido;
import com.seminario.heladeria.entity.MovimientoStock;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.MovimientoStockRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Único lugar que mueve el stock de las ventas: envases de productos (unidades) y sabores (gramos).
 *
 * <p>Cada cambio es un UPDATE atómico por fila ({@code WHERE stock >= cantidad} al descontar), así que
 * pedidos concurrentes nunca pueden vender de más. Las cantidades se agrupan por fila y se procesan
 * en orden de id para que las transacciones bloqueen siempre en el mismo orden. Cada cambio deja un
 * {@link MovimientoStock}.</p>
 *
 * <p>Consumo de sabores por producto:</p>
 * <ul>
 *   <li>Por peso (potes, {@code gramosPorUnidad}): los gramos de la unidad se reparten entre los
 *       sabores elegidos (el resto de la división se asigna de a 1 g a los primeros sabores).</li>
 *   <li>Por bocha (cucuruchos y vasitos, {@code gramosPorBocha}): cada sabor elegido es una bocha y
 *       descuenta {@code gramosPorBocha}.</li>
 *   <li>Sin ninguno (palitos, postres): no consume sabores, solo envases.</li>
 * </ul>
 */
@Slf4j
@Service
public class StockService {

    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final MovimientoStockRepository movimientoRepository;
    private final EntityManager entityManager;

    public StockService(ProductoRepository productoRepository,
                        SaborRepository saborRepository,
                        DetallePedidoRepository detallePedidoRepository,
                        MovimientoStockRepository movimientoRepository,
                        EntityManager entityManager) {
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.movimientoRepository = movimientoRepository;
        this.entityManager = entityManager;
    }

    /**
     * Descuenta el stock que necesita el pedido (ya persistido) o falla, y la transacción del
     * llamador se revierte entera. Registra un movimiento VENTA por producto y por sabor.
     */
    @Transactional
    public void descontar(Pedido pedido, List<PedidoRequest.DetalleRequest> detalles) {
        Map<Long, Integer> envasesPorProducto = new TreeMap<>();
        Map<Long, Integer> gramosPorSabor = new TreeMap<>();
        for (PedidoRequest.DetalleRequest d : detalles) {
            if (d.getIdProducto() == null) continue; // los adicionales no llevan stock
            envasesPorProducto.merge(d.getIdProducto(), d.getCantidad(), Integer::sum);
            Producto producto = productoRepository.findById(d.getIdProducto())
                    .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + d.getIdProducto()));
            consumoDeSabores(producto, d.getCantidad(), d.getIdsSabor())
                    .forEach((idSabor, gramos) -> gramosPorSabor.merge(idSabor, gramos, Integer::sum));
        }

        Usuario usuario = pedido.getVendedor();
        Instant ahora = Instant.now();
        envasesPorProducto.forEach((idProducto, cantidad) -> {
            if (productoRepository.descontarStock(idProducto, cantidad, ahora) == 0) {
                String nombre = productoRepository.findById(idProducto)
                        .map(Producto::getNombre)
                        .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado: " + idProducto));
                log.error("Stock insuficiente para {} (solicitado {})", nombre, cantidad);
                throw new BusinessRuleException("Stock insuficiente para: " + nombre);
            }
            refrescar(Producto.class, idProducto);
            registrar(TipoMovimiento.VENTA, null, idProducto, -cantidad, pedido, usuario, null);
        });
        gramosPorSabor.forEach((idSabor, gramos) -> {
            if (saborRepository.descontarGramos(idSabor, gramos, ahora) == 0) {
                String nombre = saborRepository.findById(idSabor)
                        .map(Sabor::getNombre)
                        .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
                log.error("Stock insuficiente para el sabor {} (solicitado {} g)", nombre, gramos);
                throw new BusinessRuleException("Stock insuficiente para el sabor: " + nombre);
            }
            refrescar(Sabor.class, idSabor);
            registrar(TipoMovimiento.VENTA, idSabor, null, -gramos, pedido, usuario, null);
        });
    }

    /**
     * Gramos que una línea (producto x cantidad con sus sabores) descuenta de cada sabor.
     * Vacío para productos que no consumen sabores por peso.
     */
    static Map<Long, Integer> consumoDeSabores(Producto producto, int cantidad, List<Long> idsSabor) {
        Map<Long, Integer> consumo = new TreeMap<>();
        if (idsSabor == null || idsSabor.isEmpty()) {
            return consumo;
        }
        if (producto.getGramosPorUnidad() != null) {
            int total = producto.getGramosPorUnidad() * cantidad;
            int base = total / idsSabor.size();
            int resto = total % idsSabor.size();
            for (int i = 0; i < idsSabor.size(); i++) {
                consumo.merge(idsSabor.get(i), base + (i < resto ? 1 : 0), Integer::sum);
            }
        } else if (producto.getGramosPorBocha() != null) {
            int porSabor = producto.getGramosPorBocha() * cantidad;
            for (Long idSabor : idsSabor) {
                consumo.merge(idSabor, porSabor, Integer::sum);
            }
        }
        return consumo;
    }

    /** Whether selling this product consumes flavour buckets (by scoop or by weight). */
    static boolean consumeSabores(Producto producto) {
        return producto.getGramosPorUnidad() != null || producto.getGramosPorBocha() != null;
    }

    /**
     * Grams a line takes from each flavour when its flavours are registered after the sale.
     * {@code partes} are the scoops per flavour (cones/cups) or the shares of the pot (weight-based:
     * the grams of all the units are split in proportion, the remainder going 1 g at a time to the
     * first flavours).
     */
    static Map<Long, Integer> gramosDeGustos(Producto producto, int cantidad, Map<Long, Integer> partes) {
        Map<Long, Integer> gramos = new TreeMap<>();
        if (producto.getGramosPorBocha() != null) {
            partes.forEach((idSabor, p) -> gramos.put(idSabor, p * producto.getGramosPorBocha()));
        } else if (producto.getGramosPorUnidad() != null) {
            int total = producto.getGramosPorUnidad() * cantidad;
            int suma = partes.values().stream().mapToInt(Integer::intValue).sum();
            Map<Long, Integer> ordenado = new TreeMap<>(partes);
            int asignado = 0;
            for (Map.Entry<Long, Integer> e : ordenado.entrySet()) {
                int g = (int) ((long) total * e.getValue() / suma);
                gramos.put(e.getKey(), g);
                asignado += g;
            }
            int resto = total - asignado;
            for (Long idSabor : gramos.keySet()) {
                if (resto == 0) break;
                gramos.merge(idSabor, 1, Integer::sum);
                resto--;
            }
        }
        return gramos;
    }

    /**
     * Counter sales: discounts the flavours once the cashier registers what was served. Works on
     * flavours switched off by hand too (the ice cream is already in the cone). One VENTA movement per
     * flavour, linked to the order, so cancelling it gives back exactly this.
     */
    @Transactional
    public void descontarGustos(Pedido pedido, Producto producto, int cantidad,
                                Map<Long, Integer> partes, Usuario usuario) {
        Instant ahora = Instant.now();
        gramosDeGustos(producto, cantidad, partes).forEach((idSabor, gramos) -> {
            if (saborRepository.restarGramos(idSabor, gramos, ahora) == 0) {
                String nombre = saborRepository.findById(idSabor)
                        .map(Sabor::getNombre)
                        .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
                throw new BusinessRuleException("Stock insuficiente para el sabor: " + nombre);
            }
            refrescar(Sabor.class, idSabor);
            registrar(TipoMovimiento.VENTA, idSabor, null, -gramos, pedido, usuario, "Gustos del mostrador");
        });
    }

    /** Devuelve todo lo que tomó un pedido (cancelación, pago rechazado o vencido), sin usuario. */
    @Transactional
    public void reponerPedido(Long idPedido) {
        reponerPedido(idPedido, null);
    }

    /**
     * Devuelve todo lo que tomó un pedido. Repone exactamente lo que registraron sus movimientos VENTA
     * (aunque después hayan cambiado los gramos del producto) y es idempotente: si el pedido ya tiene
     * movimientos CANCELACION no hace nada. Los sabores apagados por agotarse vuelven a estar disponibles.
     *
     * <p>Pedidos anteriores a los movimientos (sin VENTA) solo reponen envases: su consumo de sabores se
     * calculaba en baldes enteros y ya no se puede reconstruir en gramos.</p>
     */
    @Transactional
    public void reponerPedido(Long idPedido, Usuario usuario) {
        if (movimientoRepository.existsByPedidoIdPedidoAndTipo(idPedido, TipoMovimiento.CANCELACION)) {
            return;
        }
        Pedido pedido = entityManager.getReference(Pedido.class, idPedido);
        detallePedidoRepository.omitirPendientesDelPedido(idPedido, Instant.now());
        Map<Long, Integer> envasesPorProducto = new TreeMap<>();
        Map<Long, Integer> gramosPorSabor = new TreeMap<>();

        List<MovimientoStock> ventas = movimientoRepository.findByPedidoIdPedidoAndTipo(idPedido, TipoMovimiento.VENTA);
        if (ventas.isEmpty()) {
            for (DetallePedido detalle : detallePedidoRepository.findByPedidoIdPedido(idPedido)) {
                if (detalle.getProducto() == null) continue; // los adicionales no llevan stock
                envasesPorProducto.merge(detalle.getProducto().getIdProducto(), detalle.getCantidad(), Integer::sum);
            }
        } else {
            for (MovimientoStock venta : ventas) {
                int devolver = -venta.getCantidad();
                if (venta.getProducto() != null) {
                    envasesPorProducto.merge(venta.getProducto().getIdProducto(), devolver, Integer::sum);
                } else {
                    gramosPorSabor.merge(venta.getSabor().getIdSabor(), devolver, Integer::sum);
                }
            }
        }

        Instant ahora = Instant.now();
        envasesPorProducto.forEach((id, cantidad) -> {
            productoRepository.reponerStock(id, cantidad, ahora);
            refrescar(Producto.class, id);
            registrar(TipoMovimiento.CANCELACION, null, id, cantidad, pedido, usuario, null);
        });
        gramosPorSabor.forEach((id, gramos) -> {
            saborRepository.sumarGramos(id, gramos, ahora);
            refrescar(Sabor.class, id);
            registrar(TipoMovimiento.CANCELACION, id, null, gramos, pedido, usuario, null);
        });
    }

    /** Guarda un movimiento. Exactamente uno de idSabor / idProducto debe venir cargado. */
    void registrar(TipoMovimiento tipo, Long idSabor, Long idProducto, int cantidad,
                   Pedido pedido, Usuario usuario, String motivo) {
        MovimientoStock m = new MovimientoStock();
        m.setTipo(tipo);
        if (idSabor != null) {
            m.setSabor(entityManager.getReference(Sabor.class, idSabor));
        }
        if (idProducto != null) {
            m.setProducto(entityManager.getReference(Producto.class, idProducto));
        }
        m.setCantidad(cantidad);
        m.setPedido(pedido);
        m.setUsuario(usuario);
        m.setMotivo(motivo);
        m.setFecha(Instant.now());
        movimientoRepository.save(m);
    }

    /**
     * Los UPDATE masivos no pasan por el contexto de persistencia: si la entidad ya está cargada
     * se vuelve a leer, así las lecturas posteriores de la misma transacción ven el stock real.
     */
    private <T> void refrescar(Class<T> tipo, Long id) {
        T cargado = entityManager.find(tipo, id);
        if (cargado != null) {
            entityManager.refresh(cargado);
        }
    }
}
