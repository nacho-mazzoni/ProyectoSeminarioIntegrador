package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.notificacion.telegram.TelegramClient;
import com.seminario.heladeria.notificacion.telegram.TelegramEscalamientoJob;
import com.seminario.heladeria.notificacion.telegram.TelegramNotificador;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AdminService;
import com.seminario.heladeria.service.PedidoService;
import com.seminario.heladeria.service.TurnoCajaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * CP-34 (plan_pruebas.md): "Ya transferí", from the customer to the shop's Telegram and back. Commits for real (the
 * alerts go out after the commit); only the Telegram API is simulated.
 */
@SpringBootTest(properties = {
        "app.transferencia.alias=ALIAS.DE.PRUEBA",
        "app.whatsapp.numero-local=+12025550123",
        "app.telegram.chat-id=-100123",
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql("/test-seed.sql")
class AvisoTransferenciaIntegrationTest {

    private static final String CHAT = "-100123";

    @Autowired private MockMvc mockMvc;
    @Autowired private AvisosListener avisosListener;
    @Autowired private AvisoPedidoService avisoPedidoService;
    @Autowired private PedidoService pedidoService;
    @Autowired private AdminService adminService;
    @Autowired private TurnoCajaService turnoService;
    @Autowired private TelegramNotificador telegram;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private NotificacionEnviadaRepository notificacionRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TransactionTemplate tx;
    @MockitoBean private TelegramClient telegramClient;

    private Usuario staff;
    private Usuario cliente;
    private long id;

    @BeforeEach
    void preparar() {
        staff = usuarioRepository.findById(1L).orElseThrow();
        cliente = usuarioRepository.findById(2L).orElseThrow();
        when(telegramClient.configurado()).thenReturn(true);
        when(telegramClient.enviarMensaje(anyString(), anyString(), any(), any())).thenReturn(555L, 556L, 557L);
        turnoService.abrir(new BigDecimal("1000"), staff);
        id = pedir("transferencia");
    }

    @AfterEach
    void esperarAvisos() throws InterruptedException {
        avisosListener.esperarQueTermine(5000);
    }

    private long pedir(String metodoPago) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(3L); // Palito de Crema, $800
        d.setCantidad(1);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        boolean efectivo = "efectivo".equals(metodoPago); // only for deliveries
        request.setMetodoEntrega(efectivo ? "delivery" : "retiro");
        request.setIdDireccion(efectivo ? 1L : null);
        request.setMetodoPago(metodoPago);
        request.setDetalles(List.of(d));
        return tx.execute(s -> pedidoService.crear(clienteRepository.findById(2L).orElseThrow(), request).getIdPedido());
    }

    private ResultActions como(Usuario usuario, String rol, String ruta) throws Exception {
        ResultActions r = mockMvc.perform(post(ruta).with(authentication(new UsernamePasswordAuthenticationToken(
                usuario, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol))))));
        assertThat(avisosListener.esperarQueTermine(5000)).isTrue();
        return r;
    }

    private ResultActions yaTransferi() throws Exception {
        return como(cliente, "CLIENTE", "/api/pedidos/" + id + "/transferencia-avisada");
    }

    private ResultActions noLaVeo() throws Exception {
        return como(staff, "CAJERO", "/api/admin/pedidos/" + id + "/transferencia-no-vista");
    }

    private void pasarA(String estado) throws InterruptedException {
        CambioEstadoRequest request = new CambioEstadoRequest();
        request.setEstado(estado);
        request.setMotivo("No llegó");
        adminService.cambiarEstadoPedido(id, request, staff);
        assertThat(avisosListener.esperarQueTermine(5000)).isTrue();
    }

    private void escalar() {
        new TelegramEscalamientoJob(telegram, notificacionRepository, avisoPedidoService, 2, 5).escalar();
    }

    private void pasaronMinutos(int minutos) {
        jdbcTemplate.update("UPDATE notificacion_enviada SET fecha = fecha - make_interval(mins => ?)", minutos);
    }

    @Test
    void yaTransferi_avisaUnaSolaVezPorTelegramYQuedaEnPantalla_sinDarloPorPagado() throws Exception {
        verify(telegramClient, never()).enviarMensaje(any(), any(), any(), any()); // placing it alerts nobody

        yaTransferi().andExpect(status().isOk())
                .andExpect(jsonPath("$.transferenciaAvisadaEn").isNotEmpty())
                .andExpect(jsonPath("$.estadoPago").value("pendiente"));
        yaTransferi().andExpect(status().isOk());

        verify(telegramClient, times(1)).enviarMensaje(eq(CHAT),
                argThat(t -> t.contains("Revisar transferencia · Pedido #" + id) && t.contains("$800")), isNull(), isNull());
        List<AvisoPedidoResponse> pendientes = avisoPedidoService.pendientes();
        assertThat(pendientes).extracting(AvisoPedidoResponse::idPedido).containsExactly(id);
        assertThat(pendientes.get(0).transferenciaAvisadaEn()).isNotNull();
        assertThat(pendientes.get(0).pendiente()).as("no se puede tomar sin confirmar").isFalse();
    }

    @Test
    void siNadieLaRevisa_insisteUnaVez() throws Exception {
        yaTransferi();
        escalar();
        verify(telegramClient, never()).enviarMensaje(any(), contains("Nadie revisó"), any(), any());

        pasaronMinutos(6);
        escalar();
        escalar();
        verify(telegramClient, times(1)).enviarMensaje(eq(CHAT), contains("Nadie revisó la transferencia del pedido #" + id),
                isNull(), eq(555L));
    }

    @Test
    void confirmarla_cierraElAvisoYRecienAhiSaleElPedidoNuevo() throws Exception {
        yaTransferi();
        pasarA("PAGADO");

        verify(telegramClient).editarMensaje(eq(CHAT), eq(555L), contains("Transferencia confirmada"));
        verify(telegramClient).enviarMensaje(eq(CHAT), contains("Pedido nuevo #" + id), any(), any());
        pasaronMinutos(6);
        escalar();
        verify(telegramClient, never()).enviarMensaje(any(), contains("Nadie revisó"), any(), any());
        yaTransferi().andExpect(status().isBadRequest());
    }

    @Test
    void cancelarlo_cierraElAviso() throws Exception {
        yaTransferi();
        pasarA("CANCELADO");

        verify(telegramClient).editarMensaje(eq(CHAT), eq(555L), contains("Pedido cancelado"));
        assertThat(avisoPedidoService.pendientes()).isEmpty();
    }

    @Test
    void todaviaNoLaVeo_apagaElAviso_elPedidoSigueYElClientePuedeInsistir() throws Exception {
        noLaVeo().andExpect(status().isBadRequest()); // nothing to check yet
        yaTransferi();
        noLaVeo().andExpect(status().isOk())
                .andExpect(jsonPath("$.transferenciaAvisadaEn").isEmpty())
                .andExpect(jsonPath("$.transferenciaNoVistaEn").isNotEmpty())
                .andExpect(jsonPath("$.historial.length()").value(1));
        verify(telegramClient).editarMensaje(eq(CHAT), eq(555L), contains("Todavía no llegó"));
        assertThat(avisoPedidoService.pendientes()).isEmpty();

        yaTransferi().andExpect(jsonPath("$.transferenciaNoVistaEn").isEmpty());
        verify(telegramClient, times(2)).enviarMensaje(eq(CHAT), contains("Revisar transferencia"), any(), any());
        pasarA("PAGADO");
        verify(telegramClient).editarMensaje(eq(CHAT), eq(556L), contains("Transferencia confirmada"));
    }

    @Test
    void unaTransferenciaDeAyer_sigueEsperandoQueLaRevisen() throws Exception {
        yaTransferi();
        jdbcTemplate.update("UPDATE pedido SET fecha = fecha - interval '20 hours'");
        jdbcTemplate.update("UPDATE pago SET transferencia_avisada_en = transferencia_avisada_en - interval '20 hours'");
        assertThat(avisoPedidoService.pendientes()).extracting(AvisoPedidoResponse::idPedido).containsExactly(id);
    }

    @Test
    void siTelegramFalla_elAvisoQuedaIgualEnPantalla() throws Exception {
        reset(telegramClient);
        when(telegramClient.configurado()).thenReturn(true);
        when(telegramClient.enviarMensaje(any(), any(), any(), any())).thenThrow(new IllegalStateException("caído"));

        yaTransferi().andExpect(status().isOk());
        assertThat(avisoPedidoService.pendientes()).hasSize(1);
        assertThat(notificacionRepository.buscar(id, "TELEGRAM", "TRANSF_AVISADA").orElseThrow().getEstado()).isEqualTo("FALLIDO");
    }

    @Test
    void cadaUnoLoSuyo() throws Exception {
        como(staff, "CLIENTE", "/api/pedidos/" + id + "/transferencia-avisada").andExpect(status().isForbidden()); // not the owner
        como(staff, "CAJERO", "/api/pedidos/" + id + "/transferencia-avisada").andExpect(status().isForbidden());
        como(cliente, "CLIENTE", "/api/admin/pedidos/" + id + "/transferencia-no-vista").andExpect(status().isForbidden());
        id = pedir("efectivo");
        yaTransferi().andExpect(status().isBadRequest());
        verify(telegramClient, never()).enviarMensaje(any(), contains("Revisar transferencia"), any(), any());
    }
}
