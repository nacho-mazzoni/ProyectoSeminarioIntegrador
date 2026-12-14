package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Cliente;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.PushSuscripcionRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AdminService;
import com.seminario.heladeria.service.PedidoService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Customer alerts against PostgreSQL (plan_avisos_cliente.md). Commits for real, like
 * {@link AvisosIntegrationTest}: alerts only go out after the commit. The SMTP server is a mock.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql("/test-seed.sql")
@TestPropertySource(properties = {"spring.mail.host=smtp.test", "app.public-web-url=http://tienda.test"})
class AvisosClienteIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AvisosListener avisosListener;
    @Autowired private SseHub hub;
    @Autowired private PedidoService pedidoService;
    @Autowired private AdminService adminService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private NotificacionEnviadaRepository notificacionRepository;
    @Autowired private PushSuscripcionRepository pushRepository;
    @Autowired private TransactionTemplate tx;
    @MockitoBean private JavaMailSender mailSender;

    private Usuario admin;
    private Usuario clienteUsuario;

    /** Alerts run after the commit in another thread: let them finish before the next test truncates. */
    @AfterEach
    void esperarAvisos() throws InterruptedException {
        avisosListener.esperarQueTermine(5000);
    }

    @BeforeEach
    void setUp() {
        admin = usuarioRepository.findById(1L).orElseThrow();
        clienteUsuario = usuarioRepository.findById(2L).orElseThrow();
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
    }

    private UsernamePasswordAuthenticationToken como(Usuario usuario, String rol) {
        return new UsernamePasswordAuthenticationToken(usuario, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private Long crearPedidoEnEfectivo() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(3L); // Palito de Crema
        d.setCantidad(1);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("efectivo");
        request.setDetalles(List.of(d));
        return tx.execute(status -> {
            Cliente cliente = clienteRepository.findById(2L).orElseThrow();
            return pedidoService.crear(cliente, request).getIdPedido();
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

    private NotificacionEnviada enviado(Long id, String canal, String tipo) throws InterruptedException {
        return esperar(() -> notificacionRepository.buscar(id, canal, tipo)
                .filter(n -> !NotificacionEnviada.PENDIENTE.equals(n.getEstado())));
    }

    // --- Live stream of the customer -------------------------------------------------------

    @Test
    void streamDelCliente_soloConRolCliente() throws Exception {
        mockMvc.perform(get("/api/pedidos/stream")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/pedidos/stream").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void streamDelCliente_recibeSoloSusPedidos() throws Exception {
        MvcResult resultado = mockMvc.perform(get("/api/pedidos/stream").with(authentication(como(clienteUsuario, "CLIENTE"))))
                .andExpect(request().asyncStarted())
                .andReturn();

        hub.enviarACliente(2L, AvisoClienteService.EVENTO_ESTADO, Map.of("idPedido", 41));
        hub.enviarACliente(3L, AvisoClienteService.EVENTO_ESTADO, Map.of("idPedido", 99));
        hub.enviar("pedido-nuevo", Map.of("idPedido", 77)); // staff screens only

        String cuerpo = resultado.getResponse().getContentAsString();
        assertThat(cuerpo).contains("event:conectado").contains("event:pedido-estado").contains("\"idPedido\":41");
        assertThat(cuerpo).doesNotContain("\"idPedido\":99").doesNotContain("\"idPedido\":77");
    }

    // --- "Accepted" by e-mail, once ---------------------------------------------------------

    @Test
    void tomar_mandaUnSoloMailDeAceptado_aunqueDespuesSePrepare() throws Exception {
        Long id = crearPedidoEnEfectivo();

        mockMvc.perform(post("/api/admin/pedidos/" + id + "/tomar").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isOk());
        assertThat(enviado(id, "EMAIL", "ACEPTADO").getEstado()).isEqualTo(NotificacionEnviada.ENVIADO);

        // Cash: confirm the payment and start preparing it. Still a single "accepted" e-mail.
        CambioEstadoRequest pagado = new CambioEstadoRequest();
        pagado.setEstado("PAGADO");
        adminService.cambiarEstadoPedido(id, pagado, admin);
        CambioEstadoRequest preparar = new CambioEstadoRequest();
        preparar.setEstado("EN_PREPARACION");
        adminService.cambiarEstadoPedido(id, preparar, admin);

        CambioEstadoRequest listo = new CambioEstadoRequest();
        listo.setEstado("LISTO_PARA_RETIRO");
        adminService.cambiarEstadoPedido(id, listo, admin);
        assertThat(enviado(id, "EMAIL", "LISTO").getEstado()).isEqualTo(NotificacionEnviada.ENVIADO);

        verify(mailSender, after(500).times(2)).send(any(MimeMessage.class));
        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(captor.capture());
        assertThat(captor.getAllValues()).extracting(MimeMessage::getSubject)
                .containsExactly("¡Aceptamos tu pedido #" + id + "!", "Tu pedido #" + id + " está listo para retirar");
        assertThat(captor.getAllValues().get(0).getAllRecipients()[0].toString()).isEqualTo("cliente@test.com");

        // The customer sees when it was accepted, never who took it.
        mockMvc.perform(get("/api/pedidos/" + id).with(authentication(como(clienteUsuario, "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aceptadoEn", notNullValue()))
                .andExpect(jsonPath("$.tomadoPor", nullValue()));

        // The panel sees the alerts that went out.
        mockMvc.perform(get("/api/admin/pedidos/" + id + "/avisos").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avisos[*].tipo", hasItem("ACEPTADO")))
                .andExpect(jsonPath("$.avisos[*].canal", hasItem("EMAIL")));
    }

    @Test
    void clienteQueNoQuiereMails_noRecibe() throws Exception {
        tx.executeWithoutResult(s -> {
            Cliente c = clienteRepository.findById(2L).orElseThrow();
            c.setAceptaAvisosEmail(false);
            clienteRepository.save(c);
        });
        Long id = crearPedidoEnEfectivo();
        mockMvc.perform(post("/api/admin/pedidos/" + id + "/tomar").with(authentication(como(admin, "CAJERO"))))
                .andExpect(status().isOk());

        verify(mailSender, after(700).never()).send(any(MimeMessage.class));
        assertThat(notificacionRepository.buscar(id, "EMAIL", "ACEPTADO")).isEmpty();
    }

    @Test
    void cancelacionPorElLocal_avisaConElMotivo_yLaDelClienteNo() throws Exception {
        Long id = crearPedidoEnEfectivo();
        CambioEstadoRequest cancelar = new CambioEstadoRequest();
        cancelar.setEstado("CANCELADO");
        cancelar.setMotivo("Se cortó la luz");
        adminService.cambiarEstadoPedido(id, cancelar, admin);
        assertThat(enviado(id, "EMAIL", "CANCELADO").getEstado()).isEqualTo(NotificacionEnviada.ENVIADO);

        Long propio = crearPedidoEnEfectivo();
        mockMvc.perform(patch("/api/pedidos/" + propio + "/cancelar").with(authentication(como(clienteUsuario, "CLIENTE"))))
                .andExpect(status().isOk());
        verify(mailSender, after(700).times(1)).send(any(MimeMessage.class));
        assertThat(notificacionRepository.buscar(propio, "EMAIL", "CANCELADO")).isEmpty();
    }

    // --- WhatsApp manual from the panel -----------------------------------------------------

    @Test
    void whatsappManual_necesitaElNumero_yGuardaQuienLoMando() throws Exception {
        Long id = crearPedidoEnEfectivo();
        mockMvc.perform(post("/api/admin/pedidos/" + id + "/avisos/whatsapp").with(authentication(como(admin, "CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"ACEPTADO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El cliente no cargó su WhatsApp"));

        mockMvc.perform(put("/api/clientes").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@test.com\",\"telefono\":\"0351 15 234-5678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefonoWhatsapp").value("+5493512345678"));

        mockMvc.perform(post("/api/admin/pedidos/" + id + "/avisos/whatsapp").with(authentication(como(admin, "CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"ACEPTADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefonoWhatsapp").value("+5493512345678"))
                .andExpect(jsonPath("$.avisos[0].canal").value("WHATSAPP_MANUAL"))
                .andExpect(jsonPath("$.avisos[0].operador").value("admin@heladeria.com"));

        mockMvc.perform(post("/api/admin/pedidos/" + id + "/avisos/whatsapp").with(authentication(como(admin, "CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tipo\":\"NUEVO\"}"))
                .andExpect(status().isBadRequest());
    }

    // --- Profile -----------------------------------------------------------------------------

    @Test
    void perfil_validaElWhatsapp_yElConsentimiento() throws Exception {
        mockMvc.perform(put("/api/clientes").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@test.com\",\"telefono\":\"15 1234 5678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Incluí el código de área (por ejemplo: 351 234 5678)"));

        mockMvc.perform(put("/api/clientes").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@test.com\",\"telefono\":\"\",\"aceptaWhatsapp\":true}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/clientes").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@test.com\",\"telefono\":\"351 2345678\",\"aceptaWhatsapp\":true,\"aceptaAvisosEmail\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aceptaWhatsapp").value(true))
                .andExpect(jsonPath("$.aceptaAvisosEmail").value(false));
        Cliente c = clienteRepository.findById(2L).orElseThrow();
        assertThat(c.getAceptaWhatsappEn()).isNotNull();

        // Removing the number takes the consent away.
        mockMvc.perform(put("/api/clientes").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cliente@test.com\",\"telefono\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aceptaWhatsapp").value(false));
    }

    // --- Push --------------------------------------------------------------------------------

    @Test
    void push_soloServiciosDelNavegador_yConfigPublica() throws Exception {
        String claves = "\"keys\":{\"p256dh\":\"BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4\",\"auth\":\"BTBZMqHH6r4Tts7J_aSIgg\"}";
        mockMvc.perform(post("/api/clientes/push-suscripciones").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"http://localhost:8080/api/admin/usuarios\"," + claves + "}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/clientes/push-suscripciones").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"https://fcm.googleapis.com/fcm/send/abc\"," + claves + "}"))
                .andExpect(status().isNoContent());
        assertThat(pushRepository.existsByIdCliente(2L)).isTrue();

        mockMvc.perform(post("/api/clientes/push-suscripciones/baja").with(authentication(como(clienteUsuario, "CLIENTE")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"https://fcm.googleapis.com/fcm/send/abc\"}"))
                .andExpect(status().isNoContent());
        assertThat(pushRepository.existsByIdCliente(2L)).isFalse();

        // Public, no login: push is off in tests (no VAPID keys) and there is no shop WhatsApp.
        mockMvc.perform(get("/api/avisos/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pushClavePublica", nullValue()))
                .andExpect(jsonPath("$.whatsappLocal", nullValue()))
                .andExpect(jsonPath("$.whatsappAutomatico").value(false));
    }
}
