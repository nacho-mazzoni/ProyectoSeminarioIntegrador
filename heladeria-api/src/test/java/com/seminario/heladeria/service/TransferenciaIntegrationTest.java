package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.SaborResponse;
import com.seminario.heladeria.dto.response.TurnoCajaResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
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

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

/** CP-29 (plan_pruebas.md): a web order paid by transfer, from the store to the cash shift. */
@SpringBootTest(properties = {
        "app.transferencia.alias=ALIAS.DE.PRUEBA",
        "app.whatsapp.numero-local=+12025550123",
})
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class TransferenciaIntegrationTest {

    private static final long PALITO = 3L; // $800, stock 20

    @Autowired private PedidoService pedidoService;
    @Autowired private AdminService adminService;
    @Autowired private ProductoService productoService;
    @Autowired private TurnoCajaService turnoService;
    @Autowired private VentaMostradorService ventaService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @MockitoBean private MercadoPagoGateway mercadoPagoGateway;

    private Usuario cajero;

    @BeforeEach
    void preparar() {
        cajero = usuarioRepository.findById(1L).orElseThrow();
    }

    private long pedir() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(PALITO);
        d.setCantidad(2);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("transferencia");
        request.setDetalles(List.of(d));
        long id = pedidoService.crear(clienteRepository.findById(2L).orElseThrow(), request).getIdPedido();
        entityManager.flush();
        return id;
    }

    private PedidoResponse pasarA(long id, String estado) {
        CambioEstadoRequest request = new CambioEstadoRequest();
        request.setEstado(estado);
        request.setMotivo("CANCELADO".equals(estado) ? "No llegó la transferencia" : null);
        PedidoResponse r = adminService.cambiarEstadoPedido(id, request, cajero);
        entityManager.flush();
        return r;
    }

    private static String estado(PedidoResponse p) {
        return p.getHistorial().get(p.getHistorial().size() - 1).getEstado();
    }

    private int stock() {
        return productoRepository.findById(PALITO).orElseThrow().getStockEnvases();
    }

    @Test
    void elPedidoQuedaEsperandoLaTransferencia_sinPasarPorMercadoPago() {
        PedidoResponse pedido = adminService.obtenerPedido(pedir());

        assertThat(estado(pedido)).isEqualTo("PENDIENTE");
        assertThat(pedido.getMetodoPago()).isEqualTo("transferencia");
        assertThat(pedido.getEstadoPago()).isEqualTo("pendiente");
        assertThat(stock()).isEqualTo(18);
        verifyNoInteractions(mercadoPagoGateway);
    }

    @Test
    void sinConfirmar_noSePuedeTomarNiPreparar() {
        long id = pedir();
        assertThatThrownBy(() -> adminService.tomarPedido(id, cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("transferencia");
        assertThatThrownBy(() -> pasarA(id, "EN_PREPARACION")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void conLaCajaCerrada_noSeConfirmaNada() {
        long id = pedir();
        assertThatThrownBy(() -> pasarA(id, "PAGADO"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Abrí la caja");
        assertThat(adminService.obtenerPedido(id).getEstadoPago()).isEqualTo("pendiente");
    }

    @Test
    void confirmar_sumaElIngresoALaCaja_sinTocarElEfectivoEsperado() {
        long id = pedir();
        turnoService.abrir(new BigDecimal("10000"), cajero);

        PedidoResponse pedido = pasarA(id, "PAGADO");

        assertThat(estado(pedido)).isEqualTo("PAGADO");
        assertThat(pedido.getEstadoPago()).isEqualTo("aprobado");
        TurnoCajaResponse turno = turnoService.actual().orElseThrow();
        assertThat(turno.ventasTransferencia()).isEqualByComparingTo("1600");
        assertThat(turno.totalVentas()).isEqualByComparingTo("1600");
        assertThat(turno.efectivoEsperado()).isEqualByComparingTo("10000");
        assertThat(ventaService.resumenDelDia(null, turno.idTurno()).ventas())
                .extracting(PedidoResponse::getIdPedido).containsExactly(id);
    }

    @Test
    void confirmarDosVeces_noSumaDosVeces() {
        long id = pedir();
        turnoService.abrir(new BigDecimal("0"), cajero);
        pasarA(id, "PAGADO");

        assertThatThrownBy(() -> pasarA(id, "PAGADO")).isInstanceOf(BusinessRuleException.class);
        assertThat(turnoService.actual().orElseThrow().ventasTransferencia()).isEqualByComparingTo("1600");
    }

    @Test
    void siNoLlega_seCancela_vuelveElStockYNoSumaALaCaja() {
        long id = pedir();
        turnoService.abrir(new BigDecimal("0"), cajero);

        PedidoResponse pedido = pasarA(id, "CANCELADO");

        assertThat(pedido.getEstadoPago()).isEqualTo("cancelado");
        assertThat(stock()).isEqualTo(20);
        assertThat(turnoService.actual().orElseThrow().totalVentas()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> pasarA(id, "PAGADO")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void saboresMasPedidos_cuentaSoloLosPedidosPagados_ySoloLosDisponibles() {
        // Orders use Chocolate; with no paid order the list goes by name and leaves out what is not on sale.
        List<String> sinVentas = productoService.findSaboresMasPedidos(14).stream().map(SaborResponse::getNombre).toList();
        assertThat(sinVentas).isSorted().doesNotContain("Dulce de Leche");

        jdbcTemplate.update("UPDATE sabor SET nombre = 'Zz último' WHERE id_sabor = 1");
        entityManager.clear();
        long id = pedir();
        assertThat(productoService.findSaboresMasPedidos(1).get(0).getIdSabor()).isNotEqualTo(1L);

        turnoService.abrir(new BigDecimal("0"), cajero);
        pasarA(id, "PAGADO");
        assertThat(productoService.findSaboresMasPedidos(1)).extracting(SaborResponse::getIdSabor).containsExactly(1L);
    }

    @Test
    void elDeAyerSigueEnLaCola_hastaQueTermina() {
        long id = pedir();
        jdbcTemplate.update("UPDATE pedido SET fecha = fecha - interval '1 day' WHERE id_pedido = ?", id);
        entityManager.clear();
        assertThat(adminService.listarPedidos(null, CanalVenta.ONLINE)).extracting(PedidoResponse::getIdPedido).contains(id);

        pasarA(id, "CANCELADO");
        assertThat(adminService.listarPedidos(null, CanalVenta.ONLINE)).extracting(PedidoResponse::getIdPedido).doesNotContain(id);
    }
}
