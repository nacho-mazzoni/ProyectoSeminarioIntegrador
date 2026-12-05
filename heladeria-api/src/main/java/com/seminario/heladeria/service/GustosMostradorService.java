package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.RegistroGustosRequest;
import com.seminario.heladeria.dto.response.GustoPendienteResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.DetallePedidoSaborRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Flavours of counter sales. The ticket is charged without flavours (the customer has not chosen yet);
 * once the ice cream is served the cashier registers which flavours went in and how much of each, and
 * only then the buckets are discounted ({@link StockService#descontarGustos}).
 *
 * <p>Registering is atomic and idempotent: the PENDIENTE line is closed with a conditional UPDATE, so a
 * second attempt (or another cashier) is rejected, and any failure rolls back the whole thing.</p>
 */
@Slf4j
@Service
public class GustosMostradorService {

    private final DetallePedidoRepository detallePedidoRepository;
    private final DetallePedidoSaborRepository detallePedidoSaborRepository;
    private final SaborRepository saborRepository;
    private final StockService stockService;
    private final PedidoService pedidoService;
    private final EntityManager entityManager;

    public GustosMostradorService(DetallePedidoRepository detallePedidoRepository,
                                  DetallePedidoSaborRepository detallePedidoSaborRepository,
                                  SaborRepository saborRepository,
                                  StockService stockService,
                                  PedidoService pedidoService,
                                  EntityManager entityManager) {
        this.detallePedidoRepository = detallePedidoRepository;
        this.detallePedidoSaborRepository = detallePedidoSaborRepository;
        this.saborRepository = saborRepository;
        this.stockService = stockService;
        this.pedidoService = pedidoService;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<GustoPendienteResponse> pendientes() {
        return detallePedidoRepository.findGustosPendientes().stream()
                .map(GustoPendienteResponse::from)
                .toList();
    }

    @Transactional
    public com.seminario.heladeria.dto.response.PedidoResponse registrar(Long idDetalle,
                                                                          RegistroGustosRequest request,
                                                                          Usuario usuario) {
        DetallePedido detalle = detallePedidoRepository.findById(idDetalle)
                .orElseThrow(() -> new ResourceNotFoundException("Línea no encontrada: " + idDetalle));
        Producto producto = detalle.getProducto();
        if (detalle.getPedido().getCanal() != CanalVenta.MOSTRADOR || !StockService.consumeSabores(producto)) {
            throw new BusinessRuleException("Esta línea no lleva gustos para registrar");
        }

        // Validate first, so the user sees the real reason; the closing UPDATE below makes it atomic.
        Map<Long, Integer> partes = new TreeMap<>();
        for (RegistroGustosRequest.Gusto g : request.getGustos()) {
            if (partes.putIfAbsent(g.getIdSabor(), g.getBochas()) != null) {
                throw new BusinessRuleException("No repitas un gusto: sumá las bochas en una sola fila");
            }
        }
        validarCantidades(detalle, producto, partes);
        validarPermitidos(producto, partes.keySet());

        if (detallePedidoRepository.cerrarGustos(idDetalle, GustosEstado.REGISTRADO, null, Instant.now()) == 0) {
            throw new BusinessRuleException("Los gustos de esta línea ya fueron registrados u omitidos");
        }

        for (Map.Entry<Long, Integer> e : partes.entrySet()) {
            Sabor sabor = saborRepository.findById(e.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Sabor no encontrado: " + e.getKey()));
            DetallePedidoSabor dps = new DetallePedidoSabor();
            dps.setId(new DetallePedidoSaborId(idDetalle, sabor.getIdSabor()));
            dps.setDetallePedido(detalle);
            dps.setSabor(sabor);
            dps.setBochas(e.getValue());
            detallePedidoSaborRepository.save(dps);
        }
        stockService.descontarGustos(detalle.getPedido(), producto, detalle.getCantidad(), partes, usuario);

        entityManager.flush();
        entityManager.refresh(detalle);
        log.info("Gustos registrados en la línea {} del pedido {} por {}: {}", idDetalle,
                detalle.getPedido().getNumeroSeguimiento(), usuario != null ? usuario.getEmail() : "?", partes);
        return pedidoService.buildResponse(detalle.getPedido());
    }

    @Transactional
    public void omitir(Long idDetalle, String motivo, Usuario usuario) {
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessRuleException("Indicá el motivo");
        }
        if (!detallePedidoRepository.existsById(idDetalle)) {
            throw new ResourceNotFoundException("Línea no encontrada: " + idDetalle);
        }
        if (detallePedidoRepository.cerrarGustos(idDetalle, GustosEstado.OMITIDO, motivo.trim(), Instant.now()) == 0) {
            throw new BusinessRuleException("Los gustos de esta línea ya fueron registrados u omitidos");
        }
        log.info("Gustos omitidos en la línea {} por {}: {}", idDetalle,
                usuario != null ? usuario.getEmail() : "?", motivo.trim());
    }

    private void validarCantidades(DetallePedido detalle, Producto producto, Map<Long, Integer> partes) {
        int suma = partes.values().stream().mapToInt(Integer::intValue).sum();
        if (producto.getGramosPorBocha() != null) {
            int esperadas = detalle.getCantidad() * (detalle.getCantidadBochas() != null ? detalle.getCantidadBochas() : 1);
            if (suma != esperadas) {
                throw new BusinessRuleException("Tenés que repartir exactamente " + esperadas + " bochas (cargaste " + suma + ")");
            }
        } else {
            int maximo = producto.getMaxSabores() != null && producto.getMaxSabores() > 0
                    ? producto.getMaxSabores() * detalle.getCantidad() : Integer.MAX_VALUE;
            if (partes.size() > maximo) {
                throw new BusinessRuleException("Máximo " + maximo + " gustos para " + producto.getNombre());
            }
        }
    }

    private void validarPermitidos(Producto producto, Set<Long> idsSabor) {
        if (producto.getSabores() == null || producto.getSabores().isEmpty()) {
            return;
        }
        Set<Long> permitidos = producto.getSabores().stream().map(Sabor::getIdSabor).collect(Collectors.toSet());
        for (Long id : idsSabor) {
            if (!permitidos.contains(id)) {
                throw new BusinessRuleException("El gusto elegido no está disponible para " + producto.getNombre());
            }
        }
    }
}
