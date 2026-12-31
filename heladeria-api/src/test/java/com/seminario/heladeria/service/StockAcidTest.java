package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.notificacion.AvisosListener;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * ACID properties of the stock against the real PostgreSQL. Not @Transactional on purpose: every sale commits or
 * rolls back for real, on its own thread and connection. Durability after a crash of the server is checked by
 * {@code pruebas-acid/durabilidad.mjs}, which kills PostgreSQL.
 *
 * <p>Seed: product 1 = 1/2 kg pot (10 units, 500 g), 2 = 1 kg pot (5 units, 1000 g); flavours 1 = 50000 g,
 * 2 = 40000 g, 3 = 25000 g.
 */
@SpringBootTest(properties = "app.pedidos.max-sin-pagar=1000") // one customer places them all
@ActiveProfiles("test")
@Sql("/test-seed.sql")
@Timeout(60)
class StockAcidTest {

    @Autowired private StockService stockService;
    @Autowired private PedidoService pedidoService;
    @Autowired private PedidoRepository pedidoRepository;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SaborRepository saborRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager txManager;

    /** Muted: its threads would still be reading while the next test truncates the tables. */
    @MockitoBean private AvisosListener avisosListener;

    private final ExecutorService pool = Executors.newFixedThreadPool(12);
    private Pedido pedido;

    @BeforeEach
    void setUp() {
        pedido = pedidoRepository.findById(2L).orElseThrow();
    }

    @AfterEach
    void cerrarHilos() {
        pool.shutdownNow();
    }

    // --- Atomicity ---

    @Test
    @DisplayName("A: si falta un sabor, no se descuenta ni el envase ni el sabor que sí alcanzaba")
    void atomicidad_ventaQueFallaALaMitad() {
        jdbc.update("UPDATE sabor SET stock_gramos = 100 WHERE id_sabor = 2");

        // Product 1 and flavour 1 are discounted first; flavour 2 does not have enough.
        assertThatThrownBy(() -> vender(1L, 1, 1L, 2L)).isInstanceOf(BusinessRuleException.class);

        assertThat(envases(1)).isEqualTo(10);
        assertThat(gramos(1)).isEqualTo(50_000);
        assertThat(gramos(2)).isEqualTo(100);
        assertThat(contar("movimiento_stock")).isZero();
    }

    @Test
    @DisplayName("A: un pedido web sin stock no deja pedido, líneas, pago, historial ni movimientos")
    void atomicidad_pedidoCompleto() {
        List<String> tablas = List.of("pedido", "detalle_pedido", "detalle_pedido_sabor", "pago", "historial_estado", "movimiento_stock");
        List<Integer> antes = tablas.stream().map(this::contar).toList();
        jdbc.update("UPDATE sabor SET stock_gramos = 100 WHERE id_sabor = 2");

        assertThatThrownBy(() -> crearPedidoWeb(linea(3L, 1, 1L), linea(1L, 1, 1L, 2L)))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(tablas.stream().map(this::contar).toList()).isEqualTo(antes);
        assertThat(envases(3)).isEqualTo(20);
        assertThat(envases(1)).isEqualTo(10);
        assertThat(gramos(1)).isEqualTo(50_000);
    }

    @Test
    @DisplayName("A: si se corta la conexión antes del commit, la venta se deshace entera")
    void atomicidad_conexionCortada() {
        assertThatThrownBy(() -> enTransaccion(() -> {
            stockService.descontar(pedido, List.of(linea(1L, 1, 1L)));
            Integer pid = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
            pool.submit(() -> jdbc.queryForObject("SELECT pg_terminate_backend(?)", Boolean.class, pid)).get();
            return null;
        })).isInstanceOf(Exception.class);

        assertThat(envases(1)).isEqualTo(10);
        assertThat(gramos(1)).isEqualTo(50_000);
        assertThat(contar("movimiento_stock")).isZero();
    }

    // --- Consistency ---

    @Test
    @DisplayName("C: la base rechaza stock negativo y movimientos inválidos aunque no pasen por la aplicación")
    void consistencia_restriccionesDeLaBase() {
        for (String sql : List.of(
                "UPDATE producto SET stock_envases = -1 WHERE id_producto = 1",
                "UPDATE sabor SET stock_gramos = -1 WHERE id_sabor = 1",
                "INSERT INTO movimiento_stock (tipo, id_producto, cantidad) VALUES ('VENTA', 1, 0)",
                "INSERT INTO movimiento_stock (tipo, id_producto, id_sabor, cantidad) VALUES ('VENTA', 1, 1, -1)",
                "INSERT INTO movimiento_stock (tipo, id_producto, cantidad) VALUES ('MERMA', 1, -1)",
                "INSERT INTO movimiento_stock (tipo, id_producto, cantidad) VALUES ('VENTA', 9999, -1)")) {
            assertThatThrownBy(() -> jdbc.update(sql)).as(sql).isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    @DisplayName("C: con ventas y cancelaciones mezcladas, stock = inicial + suma de movimientos")
    void consistencia_elStockCoincideConLosMovimientos() throws Exception {
        List<Callable<Object>> tareas = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            boolean cancela = i % 3 == 0;
            tareas.add(() -> {
                Pedido p = crearPedidoWeb(linea(1L, 1, 1L, 2L));
                if (cancela) pedidoService.cancelar(p);
                return null;
            });
        }
        List<Object> resultados = ejecutarJuntas(tareas);

        assertThat(resultados.stream().filter(r -> r != null)).allMatch(r -> r instanceof BusinessRuleException);
        assertThat(envases(1)).isEqualTo(10 + movimientos("id_producto", 1)).isNotNegative();
        assertThat(gramos(1)).isEqualTo(50_000 + movimientos("id_sabor", 1));
        assertThat(gramos(2)).isEqualTo(40_000 + movimientos("id_sabor", 2));
    }

    // --- Isolation ---

    @Test
    @DisplayName("I: una venta sin confirmar no se ve desde afuera, y la siguiente espera su resultado")
    void aislamiento_sinLecturasSucias() throws Exception {
        jdbc.update("UPDATE producto SET stock_envases = 1 WHERE id_producto = 1");
        CountDownLatch descontado = new CountDownLatch(1);
        CountDownLatch confirmar = new CountDownLatch(1);
        Future<?> primera = pool.submit(() -> enTransaccion(() -> {
            stockService.descontar(pedido, List.of(linea(1L, 1, 1L)));
            descontado.countDown();
            confirmar.await();
            return null;
        }));
        assertThat(descontado.await(10, TimeUnit.SECONDS)).isTrue();

        assertThat(envases(1)).isEqualTo(1);
        Future<?> segunda = pool.submit(() -> vender(1L, 1, 1L));
        assertThatThrownBy(() -> segunda.get(700, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);

        confirmar.countDown();
        primera.get();
        assertThatThrownBy(segunda::get).hasCauseInstanceOf(BusinessRuleException.class);
        assertThat(envases(1)).isZero();
    }

    @Test
    @DisplayName("I: productos y sabores pedidos en orden inverso no se bloquean entre sí")
    void aislamiento_sinDeadlocks() throws Exception {
        jdbc.update("UPDATE producto SET stock_envases = 100 WHERE id_producto IN (1, 2)");
        List<Callable<Object>> tareas = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            List<PedidoRequest.DetalleRequest> lineas = i % 2 == 0
                    ? List.of(linea(1L, 1, 1L, 2L), linea(2L, 1, 1L, 2L))
                    : List.of(linea(2L, 1, 2L, 1L), linea(1L, 1, 2L, 1L));
            tareas.add(() -> enTransaccion(() -> {
                stockService.descontar(pedido, lineas);
                return null;
            }));
        }

        assertThat(ejecutarJuntas(tareas)).containsOnlyNulls();
        assertThat(envases(1)).isEqualTo(76);
        assertThat(envases(2)).isEqualTo(76);
        assertThat(gramos(1)).isEqualTo(50_000 - 24 * 750);
    }

    @Test
    @DisplayName("I: cancelar el mismo pedido varias veces a la vez repone el stock una sola vez")
    void aislamiento_cancelacionesSimultaneas() throws Exception {
        Pedido web = crearPedidoWeb(linea(1L, 2, 1L));
        assertThat(envases(1)).isEqualTo(8);

        List<Callable<Object>> tareas = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> {
                pedidoService.cancelar(web);
                return null;
            });
        }
        List<Object> resultados = ejecutarJuntas(tareas);

        assertThat(resultados.stream().filter(r -> r == null)).hasSize(1);
        assertThat(resultados.stream().filter(r -> r != null)).allMatch(r -> r instanceof BusinessRuleException);
        assertThat(envases(1)).isEqualTo(10);
        assertThat(gramos(1)).isEqualTo(50_000);
    }

    @Test
    @DisplayName("I: editar un producto mientras se vende no pisa el stock (actualización perdida)")
    void aislamiento_editarProductoNoPisaLaVenta() throws Exception {
        enTransaccion(() -> {
            Producto producto = productoRepository.findById(1L).orElseThrow();
            pool.submit(() -> vender(1L, 1, 1L)).get();
            producto.setActivo(false);
            return null;
        });

        assertThat(envases(1)).isEqualTo(9);
    }

    @Test
    @DisplayName("I: editar un sabor mientras se vende no pisa el stock (actualización perdida)")
    void aislamiento_editarSaborNoPisaLaVenta() throws Exception {
        enTransaccion(() -> {
            Sabor sabor = saborRepository.findById(1L).orElseThrow();
            pool.submit(() -> vender(1L, 1, 1L)).get();
            sabor.setStockMinimoGramos(1234);
            return null;
        });

        assertThat(gramos(1)).isEqualTo(49_500);
    }

    // --- Durability ---

    @Test
    @DisplayName("D: PostgreSQL escribe a disco antes de confirmar")
    void durabilidad_configuracionDeLaBase() {
        for (String parametro : List.of("fsync", "synchronous_commit", "full_page_writes")) {
            assertThat(jdbc.queryForObject("SELECT current_setting(?)", String.class, parametro)).as(parametro).isEqualTo("on");
        }
        for (String tabla : List.of("producto", "sabor", "movimiento_stock")) {
            assertThat(jdbc.queryForObject("SELECT relpersistence::text FROM pg_class WHERE oid = ?::regclass", String.class, tabla))
                    .as("%s se guarda en el WAL (no es UNLOGGED)", tabla).isEqualTo("p");
        }
    }

    // --- Helpers ---

    private Object vender(long idProducto, int cantidad, Long... sabores) throws Exception {
        return enTransaccion(() -> {
            stockService.descontar(pedido, List.of(linea(idProducto, cantidad, sabores)));
            return null;
        });
    }

    private Pedido crearPedidoWeb(PedidoRequest.DetalleRequest... lineas) {
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("transferencia");
        request.setDetalles(List.of(lineas));
        return pedidoService.crear(clienteRepository.findById(2L).orElseThrow(), request);
    }

    private static PedidoRequest.DetalleRequest linea(long idProducto, int cantidad, Long... sabores) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(List.of(sabores));
        return d;
    }

    /** Runs the work in a real transaction; checked exceptions reach the caller unchanged. */
    private Object enTransaccion(Callable<Object> trabajo) throws Exception {
        return new TransactionTemplate(txManager).execute(s -> {
            try {
                return trabajo.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
    }

    /** Starts every task at once; returns null for each success or the exception it threw. */
    private List<Object> ejecutarJuntas(List<Callable<Object>> tareas) throws Exception {
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Object>> futuros = new ArrayList<>();
        for (Callable<Object> tarea : tareas) {
            futuros.add(pool.submit(() -> {
                largada.await();
                try {
                    tarea.call();
                    return null;
                } catch (Exception e) {
                    return e;
                }
            }));
        }
        largada.countDown();
        List<Object> resultados = new ArrayList<>();
        for (Future<Object> f : futuros) {
            resultados.add(f.get());
        }
        return resultados;
    }

    private int envases(long idProducto) {
        return jdbc.queryForObject("SELECT stock_envases FROM producto WHERE id_producto = ?", Integer.class, idProducto);
    }

    private int gramos(long idSabor) {
        return jdbc.queryForObject("SELECT stock_gramos FROM sabor WHERE id_sabor = ?", Integer.class, idSabor);
    }

    private int movimientos(String columna, long id) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(cantidad), 0) FROM movimiento_stock WHERE " + columna + " = ?", Integer.class, id);
    }

    private int contar(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Integer.class);
    }
}
