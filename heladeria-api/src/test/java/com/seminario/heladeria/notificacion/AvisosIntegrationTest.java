package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Cliente;
import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AdminService;
import com.seminario.heladeria.service.PedidoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Order alerts against PostgreSQL. Not {@code @Transactional}: alerts only go out after a real
 * commit, so these tests commit (test-seed.sql cleans the tables before every test).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql("/test-seed.sql")
class AvisosIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AvisosListener avisosListener;
    @Autowired private SseHub hub;
    @Autowired private PedidoService pedidoService;
    @Autowired private AdminService adminService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private HistorialEstadoRepository historialEstadoRepository;
    @Autowired private NotificacionEnviadaRepository notificacionRepository;
    @Autowired private TransactionTemplate tx;
    @MockitoSpyBean private NotificacionService notificacionService;

    private Usuario admin;

    /** Alerts run after the commit in another thread: let them finish before the next test truncates. */
    @AfterEach
    void esperarAvisos() throws InterruptedException {
        avisosListener.esperarQueTermine(5000);
    }

    @BeforeEach
    void setUp() {
        admin = usuarioRepository.findById(1L).orElseThrow();
    }

    private UsernamePasswordAuthenticationToken como(Usuario usuario, String rol) {
        return new UsernamePasswordAuthenticationToken(usuario, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private static PedidoRequest pedidoEnEfectivo() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(3L); // Palito de Crema, $800
        d.setCantidad(1);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("efectivo");
        request.setDetalles(List.of(d));
        return request;
    }

    /** Places a cash order and commits it. */
    private Long crearPedidoEnEfectivo() {
        return tx.execute(status -> {
            Cliente cliente = clienteRepository.findById(2L).orElseThrow();
            return pedidoService.crear(cliente, pedidoEnEfectivo()).getIdPedido();
        });
    }

    private static <T> T esperar(Supplier<Optional<T>> condicion) throws InterruptedException {
        for (int i = 0; i < 50; i++) {
            Optional<T> valor = condicion.get();
            if (valor.isPresent()) return valor.get();
            Thread.sleep(100);
        }
        throw new AssertionError("La condición no se cumplió en 5 s");
    }

    // --- SSE ---------------------------------------------------------------------------------

    @Test
    void stream_sinToken_401() throws Exception {
        mockMvc.perform(get("/api/notificaciones/stream")).andExpect(status().isUnauthorized());
    }

    @Test
    void stream_comoCliente_403() throws Exception {
        Usuario cliente = usuarioRepository.findById(2L).orElseThrow();
        mockMvc.perform(get("/api/notificaciones/stream").with(authentication(como(cliente, "CLIENTE"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/notificaciones/pendientes").with(authentication(como(cliente, "CLIENTE"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void stream_comoCajero_recibeLosEventos() throws Exception {
        MvcResult resultado = mockMvc.perform(get("/api/notificaciones/stream").with(authentication(como(admin, "CAJERO"))))
                .andExpect(request().asyncStarted())
                .andReturn();

        hub.enviar("pedido-nuevo", Map.of("idPedido", 99));

        String cuerpo = resultado.getResponse().getContentAsString();
        assertThat(cuerpo).contains("event:conectado").contains("event:pedido-nuevo").contains("\"idPedido\":99");
    }

    // --- After commit ------------------------------------------------------------------------

    @Test
    void transaccionQueFalla_noAvisa() {
        tx.executeWithoutResult(status -> {
            Cliente cliente = clienteRepository.findById(2L).orElseThrow();
            pedidoService.crear(cliente, pedidoEnEfectivo());
            status.setRollbackOnly();
        });

        verify(notificacionService, after(700).never()).estadoCambiado(any());
    }

    @Test
    void pedidoEnEfectivo_avisaDespuesDelCommitUnaSolaVez() throws Exception {
        Long id = crearPedidoEnEfectivo();

        verify(notificacionService, timeout(5000)).estadoCambiado(argThat(e -> e.idPedido().equals(id)));
        NotificacionEnviada aviso = esperar(() -> notificacionRepository.buscar(id, "PANTALLA", "NUEVO")
                .filter(n -> NotificacionEnviada.ENVIADO.equals(n.getEstado())));
        assertThat(aviso.getIdPedido()).isEqualTo(id);
        // Telegram is not configured in tests: nothing is recorded for it.
        assertThat(notificacionRepository.buscar(id, "TELEGRAM", "NUEVO")).isEmpty();
        // Claiming the same alert again fails: a repeated event never sends twice.
        assertThat(notificacionRepository.reservar(id, "PANTALLA", "NUEVO")).isZero();
    }

    // --- Take order --------------------------------------------------------------------------

    @Test
    void tomar_apagaElAvisoYOtroNoPuedeTomarlo() throws Exception {
        Long id = crearPedidoEnEfectivo();
        esperar(() -> notificacionRepository.buscar(id, "PANTALLA", "NUEVO")
                .filter(n -> NotificacionEnviada.ENVIADO.equals(n.getEstado())));

        mockMvc.perform(get("/api/notificaciones/pendientes").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].idPedido", hasItem(id.intValue())))
                .andExpect(jsonPath("$[0].items[0]").value("1 × Palito de Crema (Chocolate)"));

        mockMvc.perform(post("/api/admin/pedidos/" + id + "/tomar").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tomadoPor").value("admin@heladeria.com"));

        // Cash order: it stays "por cobrar", only the alert goes off.
        assertThat(ultimoEstado(id)).isEqualTo("PENDIENTE");
        mockMvc.perform(get("/api/notificaciones/pendientes").with(authentication(como(admin, "CAJERO"))))
                .andExpect(jsonPath("$[*].idPedido", not(hasItem(id.intValue()))));
        esperar(() -> notificacionRepository.buscar(id, "PANTALLA", "CERRADO"));

        Usuario otro = new Usuario();
        otro.setIdUsuario(999L);
        otro.setEmail("otro@heladeria.com");
        mockMvc.perform(post("/api/admin/pedidos/" + id + "/tomar").with(authentication(como(otro, "CAJERO"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ya lo tomó admin"));
    }

    @Test
    void tomarUnPedidoPagado_loPasaAEnPreparacion() {
        Long id = crearPedidoEnEfectivo();
        CambioEstadoRequest pagado = new CambioEstadoRequest();
        pagado.setEstado("PAGADO");
        adminService.cambiarEstadoPedido(id, pagado, admin);

        adminService.tomarPedido(id, admin);

        List<HistorialEstado> historial = historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(id);
        HistorialEstado ultimo = historial.get(historial.size() - 1);
        assertThat(ultimo.getEstado()).isEqualTo("EN_PREPARACION");
        assertThat(ultimo.getNotas()).isEqualTo("Tomado por admin");
    }

    @Test
    void pedidoYaEntregado_noSeToma() throws Exception {
        mockMvc.perform(post("/api/admin/pedidos/2/tomar").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isBadRequest());
    }

    private String ultimoEstado(Long id) {
        List<HistorialEstado> h = historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(id);
        return h.get(h.size() - 1).getEstado();
    }
}
