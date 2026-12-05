package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.DetallePedido;
import com.seminario.heladeria.entity.MovimientoStock;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.MovimientoStockRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests (Mockito, sin base de datos) de los movimientos atómicos de stock: envases y sabores en gramos.
 */
@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock private ProductoRepository productoRepository;
    @Mock private SaborRepository saborRepository;
    @Mock private DetallePedidoRepository detallePedidoRepository;
    @Mock private MovimientoStockRepository movimientoRepository;
    @Mock private EntityManager entityManager;

    @InjectMocks
    private StockService stockService;

    private final Pedido pedido = new Pedido();

    private static PedidoRequest.DetalleRequest detalle(long idProducto, int cantidad, List<Long> sabores) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(sabores);
        return d;
    }

    private static Producto producto(long id, String nombre, Integer gramosPorUnidad, Integer gramosPorBocha) {
        Producto p = new Producto();
        p.setIdProducto(id);
        p.setNombre(nombre);
        p.setGramosPorUnidad(gramosPorUnidad);
        p.setGramosPorBocha(gramosPorBocha);
        return p;
    }

    private void productoExiste(Producto p) {
        when(productoRepository.findById(p.getIdProducto())).thenReturn(Optional.of(p));
        when(productoRepository.descontarStock(eq(p.getIdProducto()), anyInt(), any())).thenReturn(1);
    }

    // --- consumo por producto -------------------------------------------------------------------

    @Test
    void consumo_potePorPeso_repartePesoEntreSaboresYElRestoVaALosPrimeros() {
        Producto pote = producto(1L, "Pote 1 Kg", 1000, null);

        Map<Long, Integer> consumo = StockService.consumoDeSabores(pote, 1, List.of(1L, 2L, 3L));

        assertThat(consumo).containsOnly(Map.entry(1L, 334), Map.entry(2L, 333), Map.entry(3L, 333));
        assertThat(consumo.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(1000);
    }

    @Test
    void consumo_potePorPeso_multiplicaPorCantidad() {
        Producto pote = producto(1L, "Pote 1/2 Kg", 500, null);

        Map<Long, Integer> consumo = StockService.consumoDeSabores(pote, 2, List.of(1L, 2L));

        assertThat(consumo).containsOnly(Map.entry(1L, 500), Map.entry(2L, 500));
    }

    @Test
    void consumo_porBocha_cadaSaborDescuentaGramosPorBocha() {
        Producto cucurucho = producto(7L, "Cucurucho", null, 220);

        Map<Long, Integer> consumo = StockService.consumoDeSabores(cucurucho, 2, List.of(4L, 5L, 6L));

        assertThat(consumo).containsOnly(Map.entry(4L, 440), Map.entry(5L, 440), Map.entry(6L, 440));
    }

    @Test
    void consumo_sinPesoNiBocha_noConsumeSabores() {
        Producto palito = producto(3L, "Palito de Crema", null, null);

        assertThat(StockService.consumoDeSabores(palito, 5, List.of(1L))).isEmpty();
        assertThat(StockService.consumoDeSabores(palito, 5, List.of())).isEmpty();
        assertThat(StockService.consumoDeSabores(palito, 5, null)).isEmpty();
    }

    // --- descontar ------------------------------------------------------------------------------

    @Test
    void descontar_agrupaGramosPorSaborYEnvasesPorProducto() {
        productoExiste(producto(10L, "Pote 1/2 Kg", 500, null));
        when(saborRepository.descontarGramos(eq(1L), eq(750), any())).thenReturn(1);
        when(saborRepository.descontarGramos(eq(2L), eq(250), any())).thenReturn(1);

        // 1 pote con el sabor 1 (500 g) + 1 pote con los sabores 1 y 2 (250 g cada uno)
        stockService.descontar(pedido, List.of(detalle(10L, 1, List.of(1L)), detalle(10L, 1, List.of(1L, 2L))));

        verify(productoRepository).descontarStock(eq(10L), eq(2), any());
        verify(saborRepository).descontarGramos(eq(1L), eq(750), any());
        verify(saborRepository).descontarGramos(eq(2L), eq(250), any());
    }

    @Test
    void descontar_registraUnMovimientoVentaPorProductoYPorSaborConCantidadNegativa() {
        productoExiste(producto(10L, "Pote 1 Kg", 1000, null));
        when(saborRepository.descontarGramos(eq(1L), eq(500), any())).thenReturn(1);
        when(saborRepository.descontarGramos(eq(2L), eq(500), any())).thenReturn(1);

        stockService.descontar(pedido, List.of(detalle(10L, 1, List.of(1L, 2L))));

        ArgumentCaptor<MovimientoStock> captor = ArgumentCaptor.forClass(MovimientoStock.class);
        verify(movimientoRepository, times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(m -> {
            assertThat(m.getTipo()).isEqualTo(TipoMovimiento.VENTA);
            assertThat(m.getCantidad()).isNegative();
            assertThat(m.getPedido()).isSameAs(pedido);
        });
        assertThat(captor.getAllValues()).extracting(MovimientoStock::getCantidad).containsExactly(-1, -500, -500);
    }

    @Test
    void descontar_palitoSoloDescuentaEnvases() {
        productoExiste(producto(3L, "Palito de Crema", null, null));

        stockService.descontar(pedido, List.of(detalle(3L, 4, List.of(1L))));

        verify(productoRepository).descontarStock(eq(3L), eq(4), any());
        verifyNoInteractions(saborRepository);
    }

    @Test
    void descontar_sinStockDeProducto_falla() {
        Producto pote = producto(2L, "Pote 1 Kg", 1000, null);
        when(productoRepository.findById(2L)).thenReturn(Optional.of(pote));
        when(productoRepository.descontarStock(eq(2L), eq(100), any())).thenReturn(0);

        assertThatThrownBy(() -> stockService.descontar(pedido, List.of(detalle(2L, 100, List.of()))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Stock insuficiente para: Pote 1 Kg");
        verifyNoInteractions(saborRepository);
    }

    @Test
    void descontar_sinStockDeSabor_falla() {
        Sabor limon = new Sabor();
        limon.setNombre("Limón");
        productoExiste(producto(10L, "Pote 1/2 Kg", 500, null));
        when(saborRepository.descontarGramos(eq(6L), eq(500), any())).thenReturn(0);
        when(saborRepository.findById(6L)).thenReturn(Optional.of(limon));

        assertThatThrownBy(() -> stockService.descontar(pedido, List.of(detalle(10L, 1, List.of(6L)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Stock insuficiente para el sabor: Limón");
    }

    // --- reponerPedido --------------------------------------------------------------------------

    private static MovimientoStock venta(Long idSabor, Long idProducto, int cantidad) {
        MovimientoStock m = new MovimientoStock();
        m.setTipo(TipoMovimiento.VENTA);
        m.setCantidad(cantidad);
        if (idSabor != null) {
            Sabor s = new Sabor();
            s.setIdSabor(idSabor);
            m.setSabor(s);
        }
        if (idProducto != null) {
            m.setProducto(producto(idProducto, "P", null, null));
        }
        return m;
    }

    @Test
    void reponer_devuelveExactamenteLoQueRegistraronLosMovimientosVenta() {
        when(movimientoRepository.existsByPedidoIdPedidoAndTipo(42L, TipoMovimiento.CANCELACION)).thenReturn(false);
        when(movimientoRepository.findByPedidoIdPedidoAndTipo(42L, TipoMovimiento.VENTA))
                .thenReturn(List.of(venta(null, 10L, -2), venta(1L, null, -334), venta(2L, null, -333)));

        stockService.reponerPedido(42L, null);

        verify(productoRepository).reponerStock(eq(10L), eq(2), any());
        verify(saborRepository).sumarGramos(eq(1L), eq(334), any());
        verify(saborRepository).sumarGramos(eq(2L), eq(333), any());
        ArgumentCaptor<MovimientoStock> captor = ArgumentCaptor.forClass(MovimientoStock.class);
        verify(movimientoRepository, times(3)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(m -> {
            assertThat(m.getTipo()).isEqualTo(TipoMovimiento.CANCELACION);
            assertThat(m.getCantidad()).isPositive();
        });
    }

    @Test
    void reponer_esIdempotente() {
        when(movimientoRepository.existsByPedidoIdPedidoAndTipo(42L, TipoMovimiento.CANCELACION)).thenReturn(true);

        stockService.reponerPedido(42L, null);

        verifyNoInteractions(productoRepository, saborRepository, detallePedidoRepository);
        verify(movimientoRepository, never()).save(any());
    }

    @Test
    void reponer_pedidoAnteriorALosMovimientos_soloRepoeneEnvases() {
        DetallePedido detalle = new DetallePedido();
        detalle.setProducto(producto(10L, "Pote", 500, null));
        detalle.setCantidad(3);
        when(movimientoRepository.findByPedidoIdPedidoAndTipo(42L, TipoMovimiento.VENTA)).thenReturn(List.of());
        when(detallePedidoRepository.findByPedidoIdPedido(42L)).thenReturn(List.of(detalle));

        stockService.reponerPedido(42L, null);

        verify(productoRepository).reponerStock(eq(10L), eq(3), any());
        verifyNoInteractions(saborRepository);
    }
}
