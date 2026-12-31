package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.response.DashboardResponse;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Counter sale end to end against PostgreSQL: security, V7 schema (nullable customer,
 * canal, vendedor, monto_recibido) and the channel filter of reports and dashboard.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class VentaMostradorIntegrationTest {

    /** Product 3 "Palito de Crema": $800, 1 flavour, stock 20; flavour 1 Chocolate. */
    private static final String VENTA_JSON = """
            {"metodoPago":"efectivo","montoRecibido":2000,"facturar":false,
             "detalles":[{"idProducto":3,"cantidad":2}]}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PedidoRepository pedidoRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private HistorialEstadoRepository historialEstadoRepository;
    @Autowired private ReporteService reporteService;
    @Autowired private TurnoCajaService turnoCajaService;
    @Autowired private VentaMostradorService ventaMostradorService;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    /** Counter sales need an open cash shift. */
    @org.junit.jupiter.api.BeforeEach
    void abrirCaja() {
        turnoCajaService.abrir(BigDecimal.ZERO, usuarioRepository.findById(1L).orElseThrow());
    }

    private UsernamePasswordAuthenticationToken comoRol(String rol) {
        Usuario usuario = usuarioRepository.findById(1L).orElseThrow();
        return new UsernamePasswordAuthenticationToken(usuario, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    @Test
    void soloCajeroOAdministradorPuedenVender() throws Exception {
        mockMvc.perform(post("/api/mostrador/ventas").contentType(MediaType.APPLICATION_JSON).content(VENTA_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/mostrador/ventas").with(authentication(comoRol("CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON).content(VENTA_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void ventaEnMostrador_seGuardaEntregadaYSeFiltraPorCanal() throws Exception {
        mockMvc.perform(post("/api/mostrador/ventas").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content(VENTA_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.canal").value("MOSTRADOR"))
                .andExpect(jsonPath("$.cliente").doesNotExist())
                .andExpect(jsonPath("$.vendedor").value("admin@heladeria.com"))
                .andExpect(jsonPath("$.total").value(1600.00))
                .andExpect(jsonPath("$.metodoPago").value("efectivo"))
                .andExpect(jsonPath("$.estadoPago").value("aprobado"))
                .andExpect(jsonPath("$.montoRecibido").value(2000.00))
                .andExpect(jsonPath("$.vuelto").value(400.00))
                .andExpect(jsonPath("$.historial[0].estado").value("ENTREGADO"))
                .andExpect(jsonPath("$.facturacion").value("SIN_FACTURA"))
                .andExpect(jsonPath("$.facturacionPor").value("admin@heladeria.com"));

        entityManager.flush();
        entityManager.clear();

        Pedido venta = pedidoRepository.findAll().stream()
                .filter(p -> p.getCanal() == CanalVenta.MOSTRADOR)
                .findFirst().orElseThrow();
        assertThat(venta.getCliente()).isNull();
        assertThat(venta.getVendedor().getIdUsuario()).isEqualTo(1L);
        assertThat(productoRepository.findById(3L).orElseThrow().getStockEnvases()).isEqualTo(18);

        // Seed: order 2 is ONLINE, delivered this month for $2400.
        assertThat(historialEstadoRepository.countByUltimoEstado("ENTREGADO", null)).isEqualTo(2);
        assertThat(historialEstadoRepository.countByUltimoEstado("ENTREGADO", "ONLINE")).isEqualTo(1);
        assertThat(pedidoRepository.sumIngresosDesde(
                LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant(), "MOSTRADOR")).isEqualByComparingTo("1600.00");
        assertThat(pedidoRepository.sumIngresosDesde(
                LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant(), "ONLINE")).isEqualByComparingTo("2400.00");
        assertThat(historialEstadoRepository.countByUltimoEstado("ENTREGADO", "MOSTRADOR")).isEqualTo(1);
        assertThat(pedidoRepository.findProductosMasVendidos("MOSTRADOR"))
                .singleElement()
                .satisfies(row -> assertThat(row[0]).isEqualTo("Palito de Crema"));

        Instant inicioDelDia = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant();
        Instant manana = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();
        assertThat(pedidoRepository.findAdminPedidos(inicioDelDia, manana, null, "MOSTRADOR"))
                .extracting(Pedido::getIdPedido).containsExactly(venta.getIdPedido());
        assertThat(pedidoRepository.findEntregadosByEntregaBetween(
                Instant.now().minusSeconds(3600), Instant.now().plusSeconds(60), "ONLINE", PageRequest.of(0, 10)))
                .isEmpty();

        DashboardResponse dashboard = reporteService.getDashboard(CanalVenta.MOSTRADOR);
        assertThat(dashboard.getIngresosTotales()).isEqualByComparingTo("1600.00");
        assertThat(dashboard.getTopProductos()).singleElement()
                .satisfies(t -> assertThat(t.getCantidadVendida()).isEqualTo(2));

        ResumenCajaResponse caja = ventaMostradorService.resumenDelDia(LocalDate.now());
        assertThat(caja.cantidadVentas()).isEqualTo(1);
        assertThat(caja.total()).isEqualByComparingTo("1600.00");
        assertThat(caja.porMedio()).anySatisfy(m -> {
            assertThat(m.metodoPago()).isEqualTo("efectivo");
            assertThat(m.cantidad()).isEqualTo(1);
            assertThat(m.total()).isEqualByComparingTo(new BigDecimal("1600.00"));
        });
    }

    @Test
    void efectivoInsuficiente_devuelve400() throws Exception {
        mockMvc.perform(post("/api/mostrador/ventas").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VENTA_JSON.replace("2000", "1000")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void esquema_pedidoOnlineSinClienteEsRechazado() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO pedido (numero_seguimiento, fecha, total, metodo_entrega, canal)
                VALUES ('RH-SIN-CLIENTE', now(), 100, 'retiro', 'ONLINE')
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void esquema_metodoDePagoDesconocidoEsRechazado() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO pago (monto, metodo_pago, id_pedido) VALUES (100, 'bitcoin', 1)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
