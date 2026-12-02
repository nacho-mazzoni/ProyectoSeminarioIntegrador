package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.DetallePedido;
import com.seminario.heladeria.entity.DetallePedidoSabor;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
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
 * Single place that moves stock (product containers and flavour buckets) for orders.
 *
 * <p>Every change is one atomic UPDATE per row ({@code WHERE stock >= cantidad} when
 * discounting), so concurrent orders can never oversell. Quantities are grouped per row and
 * processed in id order so concurrent transactions lock rows in the same order.</p>
 */
@Slf4j
@Service
public class StockService {

    private final ProductoRepository productoRepository;
    private final SaborRepository saborRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final EntityManager entityManager;

    public StockService(ProductoRepository productoRepository,
                        SaborRepository saborRepository,
                        DetallePedidoRepository detallePedidoRepository,
                        EntityManager entityManager) {
        this.productoRepository = productoRepository;
        this.saborRepository = saborRepository;
        this.detallePedidoRepository = detallePedidoRepository;
        this.entityManager = entityManager;
    }

    /** Discounts the stock an order needs, or throws (and the caller's transaction rolls back). */
    @Transactional
    public void descontar(List<PedidoRequest.DetalleRequest> detalles) {
        Map<Long, Integer> porProducto = new TreeMap<>();
        Map<Long, Integer> porSabor = new TreeMap<>();
        for (PedidoRequest.DetalleRequest d : detalles) {
            porProducto.merge(d.getIdProducto(), d.getCantidad(), Integer::sum);
            if (d.getIdsSabor() != null) {
                for (Long idSabor : d.getIdsSabor()) {
                    porSabor.merge(idSabor, d.getCantidad(), Integer::sum);
                }
            }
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
            refrescar(Producto.class, idProducto);
        });
        porSabor.forEach((idSabor, cantidad) -> {
            if (saborRepository.descontarBaldes(idSabor, cantidad, ahora) == 0) {
                String nombre = saborRepository.findById(idSabor)
                        .map(Sabor::getNombre)
                        .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + idSabor));
                log.error("Stock insuficiente para el sabor {} (solicitado {})", nombre, cantidad);
                throw new BusinessRuleException("Stock insuficiente para el sabor: " + nombre);
            }
            refrescar(Sabor.class, idSabor);
        });
    }

    /** Gives back everything an order took (cancellation, rejected or expired payment). */
    @Transactional
    public void reponerPedido(Long idPedido) {
        Map<Long, Integer> porProducto = new TreeMap<>();
        Map<Long, Integer> porSabor = new TreeMap<>();
        for (DetallePedido detalle : detallePedidoRepository.findByPedidoIdPedido(idPedido)) {
            porProducto.merge(detalle.getProducto().getIdProducto(), detalle.getCantidad(), Integer::sum);
            for (DetallePedidoSabor dps : detalle.getSabores()) {
                porSabor.merge(dps.getSabor().getIdSabor(), detalle.getCantidad(), Integer::sum);
            }
        }

        Instant ahora = Instant.now();
        porProducto.forEach((id, cantidad) -> {
            productoRepository.reponerStock(id, cantidad, ahora);
            refrescar(Producto.class, id);
        });
        porSabor.forEach((id, cantidad) -> {
            saborRepository.reponerBaldes(id, cantidad, ahora);
            refrescar(Sabor.class, id);
        });
    }

    /**
     * Bulk UPDATEs bypass the persistence context: reload the entity if it is already
     * managed so later reads in the same transaction see the real stock.
     */
    private <T> void refrescar(Class<T> tipo, Long id) {
        T cargado = entityManager.find(tipo, id);
        if (cargado != null) {
            entityManager.refresh(cargado);
        }
    }
}
