package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.MovimientoStockRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Ventas simultáneas sobre el último stock de un sabor: nunca se vende de más (sin @Transactional: hilos reales). */
@SpringBootTest
@ActiveProfiles("test")
@Sql("/test-seed.sql")
class StockConcurrenciaTest {

    @Autowired private StockService stockService;
    @Autowired private PedidoRepository pedidoRepository;
    @Autowired private MovimientoStockRepository movimientoRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager txManager;

    @Test
    void ventasSimultaneas_sobreElUltimoStock_soloPasanLasQueAlcanzan() throws Exception {
        jdbc.update("UPDATE sabor SET stock_gramos = 1000 WHERE id_sabor = 3"); // alcanza para 2 potes de 500 g
        Pedido pedido = pedidoRepository.findById(2L).orElseThrow();

        int hilos = 8;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch largada = new CountDownLatch(1);
        AtomicInteger exitos = new AtomicInteger();
        AtomicInteger sinStock = new AtomicInteger();
        List<Future<?>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            futuros.add(pool.submit(() -> {
                PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
                d.setIdProducto(1L); // pote 1/2 kg = 500 g
                d.setCantidad(1);
                d.setIdsSabor(List.of(3L));
                largada.await();
                try {
                    new TransactionTemplate(txManager).executeWithoutResult(s -> stockService.descontar(pedido, List.of(d)));
                    exitos.incrementAndGet();
                } catch (BusinessRuleException e) {
                    sinStock.incrementAndGet();
                }
                return null;
            }));
        }
        largada.countDown();
        for (Future<?> f : futuros) {
            f.get();
        }
        pool.shutdown();

        assertThat(exitos.get()).isEqualTo(2);
        assertThat(sinStock.get()).isEqualTo(hilos - 2);
        assertThat(jdbc.queryForObject("SELECT stock_gramos FROM sabor WHERE id_sabor = 3", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT disponible FROM sabor WHERE id_sabor = 3", Boolean.class)).isFalse();
        // Las ventas rechazadas hicieron rollback: solo quedan los movimientos de las 2 que pasaron
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM movimiento_stock WHERE id_sabor = 3 AND tipo = 'VENTA'", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT stock_envases FROM producto WHERE id_producto = 1", Integer.class)).isEqualTo(8);
        assertThat(movimientoRepository.findByPedidoIdPedidoAndTipo(2L, TipoMovimiento.VENTA)).hasSize(4);
    }
}
