package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.MovimientoStock;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.MovimientoStockRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** StockService contra la base real: descuento por peso y por bocha, baja/alta automática y reposición. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class StockServiceIntegrationTest {

    @Autowired private StockService stockService;
    @Autowired private SaborRepository saborRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private PedidoRepository pedidoRepository;
    @Autowired private MovimientoStockRepository movimientoRepository;

    private Pedido pedido;

    @BeforeEach
    void setUp() {
        pedido = pedidoRepository.findById(2L).orElseThrow();
    }

    private static PedidoRequest.DetalleRequest detalle(long idProducto, int cantidad, Long... sabores) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(List.of(sabores));
        return d;
    }

    private int gramos(long idSabor) {
        return saborRepository.findById(idSabor).orElseThrow().getStockGramos();
    }

    private Sabor sabor(long idSabor) {
        return saborRepository.findById(idSabor).orElseThrow();
    }

    @Test
    void descontar_pote1Kg_con3Sabores_repartePesoYRegistraMovimientos() {
        stockService.descontar(pedido, List.of(detalle(2L, 1, 1L, 2L, 3L)));

        assertThat(gramos(1L)).isEqualTo(50_000 - 334);
        assertThat(gramos(2L)).isEqualTo(40_000 - 333);
        assertThat(gramos(3L)).isEqualTo(25_000 - 333);
        assertThat(productoRepository.findById(2L).orElseThrow().getStockEnvases()).isEqualTo(4);

        List<MovimientoStock> ventas = movimientoRepository.findByPedidoIdPedidoAndTipo(2L, TipoMovimiento.VENTA);
        assertThat(ventas).hasSize(4); // 1 producto + 3 sabores
        assertThat(ventas).allMatch(m -> m.getCantidad() < 0);
    }

    @Test
    void descontar_cucuruchoPorBocha_descuentaGramosPorBochaDeCadaSabor() {
        Producto postre = productoRepository.findById(5L).orElseThrow();
        postre.setMaxBochas(2);
        postre.setGramosPorBocha(220);
        productoRepository.saveAndFlush(postre);

        stockService.descontar(pedido, List.of(detalle(5L, 3, 1L, 2L)));

        assertThat(gramos(1L)).isEqualTo(50_000 - 660);
        assertThat(gramos(2L)).isEqualTo(40_000 - 660);
    }

    @Test
    void descontar_palito_noTocaLosSabores() {
        stockService.descontar(pedido, List.of(detalle(3L, 2, 1L)));

        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThat(productoRepository.findById(3L).orElseThrow().getStockEnvases()).isEqualTo(18);
    }

    @Test
    void descontar_hastaCero_apagaElSaborYLaSiguienteVentaFalla() {
        saborRepository.restarGramos(3L, 24_500, Instant.now()); // quedan 500 g de Frutilla

        stockService.descontar(pedido, List.of(detalle(1L, 1, 3L)));

        Sabor frutilla = sabor(3L);
        assertThat(frutilla.getStockGramos()).isZero();
        assertThat(frutilla.getDisponible()).isFalse();
        assertThat(frutilla.getAgotadoAuto()).isTrue();
        assertThatThrownBy(() -> stockService.descontar(pedido, List.of(detalle(1L, 1, 3L))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Stock insuficiente para el sabor: Frutilla");
    }

    @Test
    void descontar_sinStockSuficiente_noDescuentaNada() {
        saborRepository.restarGramos(3L, 24_800, Instant.now()); // quedan 200 g

        assertThatThrownBy(() -> stockService.descontar(pedido, List.of(detalle(1L, 1, 3L))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(gramos(3L)).isEqualTo(200);
    }

    @Test
    void reponer_devuelveLosGramosVendidosYReactivaElSaborAgotado() {
        saborRepository.restarGramos(3L, 24_500, Instant.now());
        stockService.descontar(pedido, List.of(detalle(1L, 1, 3L)));
        assertThat(sabor(3L).getDisponible()).isFalse();

        stockService.reponerPedido(2L, null);

        Sabor frutilla = sabor(3L);
        assertThat(frutilla.getStockGramos()).isEqualTo(500);
        assertThat(frutilla.getDisponible()).isTrue();
        assertThat(frutilla.getAgotadoAuto()).isFalse();
        assertThat(productoRepository.findById(1L).orElseThrow().getStockEnvases()).isEqualTo(10);
    }

    @Test
    void reponer_noReactivaUnSaborApagadoAMano() {
        stockService.descontar(pedido, List.of(detalle(1L, 1, 3L)));
        Sabor frutilla = sabor(3L);
        frutilla.setDisponible(false);
        saborRepository.saveAndFlush(frutilla);

        stockService.reponerPedido(2L, null);

        assertThat(sabor(3L).getDisponible()).isFalse();
        assertThat(gramos(3L)).isEqualTo(25_000);
    }

    @Test
    void reponer_esIdempotente() {
        stockService.descontar(pedido, List.of(detalle(2L, 1, 1L, 2L)));

        stockService.reponerPedido(2L, null);
        stockService.reponerPedido(2L, null);

        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThat(gramos(2L)).isEqualTo(40_000);
        assertThat(productoRepository.findById(2L).orElseThrow().getStockEnvases()).isEqualTo(5);
        assertThat(movimientoRepository.findByPedidoIdPedidoAndTipo(2L, TipoMovimiento.CANCELACION)).hasSize(3);
    }

    @Test
    void reponer_usaLoQueSeDescontoAunqueHayanCambiadoLosGramosDelProducto() {
        stockService.descontar(pedido, List.of(detalle(1L, 1, 1L)));
        Producto pote = productoRepository.findById(1L).orElseThrow();
        pote.setGramosPorUnidad(900);
        productoRepository.saveAndFlush(pote);

        stockService.reponerPedido(2L, null);

        assertThat(gramos(1L)).isEqualTo(50_000);
    }

    @Test
    void reponer_pedidoAnteriorALosMovimientos_soloRepoeneEnvases() {
        // El pedido 1 del seed (2 potes de 1/2 kg con 2 sabores) no tiene movimientos de stock.
        stockService.reponerPedido(1L, null);

        assertThat(productoRepository.findById(1L).orElseThrow().getStockEnvases()).isEqualTo(12);
        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThat(gramos(2L)).isEqualTo(40_000);
    }
}
