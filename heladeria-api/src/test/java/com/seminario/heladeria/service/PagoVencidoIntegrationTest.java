package com.seminario.heladeria.service;

import java.math.BigDecimal;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PagoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/**
 * CP-28 (plan_pruebas.md): an online order whose buyer never pays. The Mercado Pago link expires after
 * {@code mercadopago.preference-ttl-minutes} (30 here) and {@link PagoExpiracionJob} cancels the order 5 minutes later,
 * putting the stock back on sale. Runs against PostgreSQL with Mercado Pago mocked.
 */
@SpringBootTest(properties = {
        "app.pagos.mercado-pago-online=true",
        "mercadopago.access-token=TEST-solo-pruebas",
        "mercadopago.preference-ttl-minutes=30",
})
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class PagoVencidoIntegrationTest {

    /** Product 1 "Pote 1/2 Kg": stock 10, 500 g split between the flavours; flavours 1 Chocolate and 2 Vainilla. */
    private static final long POTE = 1L;
    private static final long CHOCOLATE = 1L;

    @Autowired private PedidoService pedidoService;
    @Autowired private PagoService pagoService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private PagoRepository pagoRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SaborRepository saborRepository;
    @Autowired private HistorialEstadoRepository historialEstadoRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private AdminService adminService;
    @Autowired private TurnoCajaService turnoCajaService;
    @Autowired private UsuarioRepository usuarioRepository;

    @MockitoBean private MercadoPagoGateway mercadoPagoGateway;

    /** Built by hand: the scheduled bean is off in tests (app.jobs.enabled=false). */
    private PagoExpiracionJob job;

    @BeforeEach
    void preparar() throws Exception {
        job = new PagoExpiracionJob(pagoService, pedidoService);
        when(mercadoPagoGateway.crearPreferencia(anyLong(), any(), any(), any())).thenReturn("https://mp.test/checkout");
    }

    private long crearPedidoConMercadoPago() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(POTE);
        d.setCantidad(1);
        d.setIdsSabor(List.of(CHOCOLATE, 2L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("mercado_pago");
        request.setDetalles(List.of(d));
        long id = pedidoService.crear(clienteRepository.findById(2L).orElseThrow(), request).getIdPedido();
        entityManager.flush();
        return id;
    }

    /** Moves the payment's creation back in time, as if the buyer had left the checkout that long ago. */
    private void envejecerPago(long idPedido, int minutos) {
        jdbcTemplate.update("UPDATE pago SET created_at = now() - make_interval(mins => ?) WHERE id_pedido = ?",
                minutos, idPedido);
        entityManager.clear();
    }

    private void ejecutarJob() {
        job.cancelarPagosVencidos();
        entityManager.flush();
        entityManager.clear();
    }

    private List<HistorialEstado> historial(long idPedido) {
        return historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(idPedido);
    }

    private String ultimoEstado(long idPedido) {
        List<HistorialEstado> h = historial(idPedido);
        return h.get(h.size() - 1).getEstado();
    }

    private String estadoPago(long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido).orElseThrow().getEstadoPago();
    }

    private int stockPote() {
        return productoRepository.findById(POTE).orElseThrow().getStockEnvases();
    }

    private int gramosChocolate() {
        return saborRepository.findById(CHOCOLATE).orElseThrow().getStockGramos();
    }

    @Test
    void pedidoSinPagar_alVencerElPlazo_seCancelaYDevuelveElStock() {
        int envasesAntes = stockPote();
        int gramosAntes = gramosChocolate();
        long id = crearPedidoConMercadoPago();
        entityManager.clear();
        assertThat(stockPote()).isEqualTo(envasesAntes - 1);
        assertThat(gramosChocolate()).isEqualTo(gramosAntes - 250);

        envejecerPago(id, 36); // 30 min of the link + 5 of margin, and one more
        ejecutarJob();

        assertThat(ultimoEstado(id)).isEqualTo("CANCELADO");
        assertThat(historial(id).get(historial(id).size() - 1).getNotas()).contains("no se completó a tiempo");
        assertThat(estadoPago(id)).isEqualTo("cancelado");
        assertThat(stockPote()).isEqualTo(envasesAntes);
        assertThat(gramosChocolate()).isEqualTo(gramosAntes);
    }

    @Test
    void pedidoSinPagar_dentroDelPlazo_noSeToca() {
        int envasesAntes = stockPote();
        long id = crearPedidoConMercadoPago();

        envejecerPago(id, 20); // the buyer may still be paying
        ejecutarJob();

        assertThat(ultimoEstado(id)).isEqualTo("PENDIENTE");
        assertThat(estadoPago(id)).isEqualTo("pendiente");
        assertThat(stockPote()).isEqualTo(envasesAntes - 1);
    }

    @Test
    void cancelarPorVencimiento_esIdempotente() {
        int envasesAntes = stockPote();
        long id = crearPedidoConMercadoPago();
        envejecerPago(id, 60);

        ejecutarJob();
        ejecutarJob();

        assertThat(historial(id)).extracting(HistorialEstado::getEstado).containsExactly("PENDIENTE", "CANCELADO");
        assertThat(stockPote()).as("el stock se devuelve una sola vez").isEqualTo(envasesAntes);
    }

    @Test
    void pedidoPagado_noSeCancelaAunqueSeaViejo() throws Exception {
        long id = crearPedidoConMercadoPago();
        var total = entityManager.find(com.seminario.heladeria.entity.Pedido.class, id).getTotal();
        when(mercadoPagoGateway.obtenerPago(555L))
                .thenReturn(new MercadoPagoGateway.PagoMP("approved", String.valueOf(id), total));
        pagoService.procesarNotificacionMP(555L);
        entityManager.flush();

        envejecerPago(id, 120);
        ejecutarJob();

        assertThat(ultimoEstado(id)).isEqualTo("PAGADO");
        assertThat(estadoPago(id)).isEqualTo("aprobado");
    }

    @Test
    void pagoQueLlegaDespuesDeCancelado_noReviveElPedido() throws Exception {
        int envasesAntes = stockPote();
        long id = crearPedidoConMercadoPago();
        var total = entityManager.find(com.seminario.heladeria.entity.Pedido.class, id).getTotal();
        envejecerPago(id, 40);
        ejecutarJob();

        // The buyer finishes paying on a tab left open: money was taken, a person has to refund it.
        when(mercadoPagoGateway.obtenerPago(777L))
                .thenReturn(new MercadoPagoGateway.PagoMP("approved", String.valueOf(id), total));
        pagoService.procesarNotificacionMP(777L);
        entityManager.flush();
        entityManager.clear();

        assertThat(ultimoEstado(id)).isEqualTo("CANCELADO");
        assertThat(estadoPago(id)).as("queda registrado que se cobró").isEqualTo("aprobado");
        assertThat(stockPote()).as("el stock no se vuelve a descontar").isEqualTo(envasesAntes);
    }

    @Test
    void pagoRechazado_elPedidoEspera_ySeCancelaRecienAlVencer() throws Exception {
        int envasesAntes = stockPote();
        long id = crearPedidoConMercadoPago();
        rechazar(id);

        envejecerPago(id, 20);
        ejecutarJob();
        assertThat(ultimoEstado(id)).isEqualTo("PENDIENTE");
        assertThat(estadoPago(id)).isEqualTo("rechazado");
        assertThat(stockPote()).as("el stock sigue reservado").isEqualTo(envasesAntes - 1);

        envejecerPago(id, 36);
        ejecutarJob();
        assertThat(ultimoEstado(id)).isEqualTo("CANCELADO");
        assertThat(estadoPago(id)).isEqualTo("cancelado");
        assertThat(stockPote()).isEqualTo(envasesAntes);
    }

    @Test
    void pagoRechazado_siMandaLaTransferencia_elCajeroLoConfirma() throws Exception {
        Usuario cajero = usuarioRepository.findById(1L).orElseThrow();
        long id = crearPedidoConMercadoPago();
        rechazar(id);
        CambioEstadoRequest pagado = new CambioEstadoRequest();
        pagado.setEstado("PAGADO");
        assertThatThrownBy(() -> adminService.cambiarEstadoPedido(id, pagado, cajero)).hasMessageContaining("Abrí la caja");

        turnoCajaService.abrir(BigDecimal.ZERO, cajero);
        adminService.cambiarEstadoPedido(id, pagado, cajero);
        entityManager.flush();

        assertThat(ultimoEstado(id)).isEqualTo("PAGADO");
        assertThat(estadoPago(id)).isEqualTo("aprobado");
        assertThat(turnoCajaService.actual().orElseThrow().ventasTransferencia()).isEqualByComparingTo("2500");
        envejecerPago(id, 120);
        ejecutarJob();
        assertThat(ultimoEstado(id)).as("ya no vence").isEqualTo("PAGADO");
    }

    private void rechazar(long idPedido) throws Exception {
        when(mercadoPagoGateway.obtenerPago(888L))
                .thenReturn(new MercadoPagoGateway.PagoMP("rejected", String.valueOf(idPedido), BigDecimal.TEN));
        pagoService.procesarNotificacionMP(888L);
        entityManager.flush();
    }
}
