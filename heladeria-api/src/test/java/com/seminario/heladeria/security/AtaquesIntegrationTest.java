package com.seminario.heladeria.security;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.AuthService;
import com.seminario.heladeria.service.MercadoPagoGateway;
import com.seminario.heladeria.service.PedidoService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Regressions of the release audit (docs/auditoria-release-1.0.md): what a malicious user tries. */
@SpringBootTest(properties = {"app.transferencia.alias=ALIAS.DE.PRUEBA", "app.whatsapp.numero-local=+12025550123"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class AtaquesIntegrationTest {

    private static final long PALITO = 3L;

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenProvider tokens;
    @Autowired private AuthService authService;
    @Autowired private PedidoService pedidoService;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private ClienteRepository clientes;
    @Autowired private PasswordEncoder encoder;
    @Autowired private EntityManager em;
    @MockitoBean private MercadoPagoGateway mercadoPago;

    private Usuario admin;
    private Usuario cliente;

    @BeforeEach
    void preparar() {
        admin = usuarios.findByEmail("admin@heladeria.com").orElseThrow();
        cliente = usuarios.findByEmail("cliente@test.com").orElseThrow();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/productos/abc,400", "DELETE,/api/auth/login,405", "GET,/api/productos/1/nada,404", "GET,/api/auth/me,401"})
    void pedidosMalFormados_nuncaDan500(String metodo, String ruta, int esperado) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), ruta)).andExpect(status().is(esperado));
    }

    @Test
    void jsonRotoYFormatoRaro_seRechazanSinDetalles() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Los datos enviados no son válidos"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_XML).content("<x/>"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void cantidadConDecimales_noSeRedondea() throws Exception {
        mvc.perform(post("/api/pedidos").header("Authorization", bearer(tokens.generateToken(cliente)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"metodoEntrega\":\"retiro\",\"metodoPago\":\"transferencia\",\"detalles\":[{\"idProducto\":3,\"cantidad\":1.5}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cambiarLaContrasena_cierraLasOtrasSesiones() throws Exception {
        cliente.setClave(encoder.encode("Actual123"));
        usuarios.saveAndFlush(cliente);
        String robado = tokens.generateToken(cliente);
        mvc.perform(get("/api/pedidos").header("Authorization", bearer(robado))).andExpect(status().isOk());

        authService.cambiarPassword(cliente, "Actual123", "Nueva1234");
        em.flush();

        mvc.perform(get("/api/pedidos").header("Authorization", bearer(robado))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/pedidos").header("Authorization", bearer(authService.nuevoToken(cliente))))
                .andExpect(status().isOk());
    }

    @Test
    void elPanelNoCreaAdministradores_niDejaAlAdministradorSinPermisos() throws Exception {
        String token = bearer(tokens.generateToken(admin));
        long rolAdmin = admin.getRol().getIdRol();
        long rolCliente = cliente.getRol().getIdRol();
        mvc.perform(put("/api/admin/usuarios/" + cliente.getIdUsuario() + "/rol").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"idRol\":" + rolAdmin + "}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/usuarios/" + admin.getIdUsuario()).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@heladeria.com\",\"idRol\":" + rolCliente + "}")).andExpect(status().isBadRequest());
    }

    @Test
    void editarUnUsuarioSinContrasena_conservaLaQueTenia() throws Exception {
        String clave = cliente.getClave();
        mvc.perform(put("/api/admin/usuarios/" + cliente.getIdUsuario()).header("Authorization", bearer(tokens.generateToken(admin)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"otro@test.com\",\"idRol\":" + cliente.getRol().getIdRol() + "}"))
                .andExpect(status().isOk());
        assertThat(usuarios.findByEmail("otro@test.com").orElseThrow().getClave()).isEqualTo(clave);
    }

    private Pedido pedir(PedidoRequest.DetalleRequest... detalles) {
        PedidoRequest r = new PedidoRequest();
        r.setMetodoEntrega("retiro");
        r.setMetodoPago("transferencia");
        r.setDetalles(List.of(detalles));
        Pedido p = pedidoService.crear(clientes.findById(cliente.getIdUsuario()).orElseThrow(), r);
        em.flush();
        return p;
    }

    private static PedidoRequest.DetalleRequest palito(int cantidad) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(PALITO);
        d.setCantidad(cantidad);
        d.setIdsSabor(List.of(1L));
        return d;
    }

    @Test
    void cantidadesQueDesbordan_seRechazanAntesDeTocarElStock() {
        assertThatThrownBy(() -> pedir(palito(Integer.MAX_VALUE), palito(Integer.MAX_VALUE)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("hasta 1000 unidades");
    }

    @Test
    void unClienteNoPuedeReservarTodoElStockSinPagar() {
        List<Pedido> pedidos = IntStream.range(0, 5).mapToObj(i -> pedir(palito(1))).toList();

        assertThatThrownBy(() -> pedir(palito(1))).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("5 pedidos sin confirmar");

        pedidoService.cancelar(pedidos.get(0));
        em.flush();
        assertThat(pedir(palito(1)).getIdPedido()).isNotNull();
    }

    @Test
    void laListaDaLoMismoQueElDetalle() throws Exception {
        List<Pedido> pedidos = List.of(pedir(palito(1), palito(2)), pedir(palito(3)));
        pedidoService.cancelar(pedidos.get(1));
        em.flush();
        em.clear();
        List<Pedido> leidos = pedidos.stream().map(p -> pedidoService.findById(p.getIdPedido())).toList();

        List<PedidoResponse> lista = pedidoService.buildResponses(leidos);

        for (int i = 0; i < leidos.size(); i++) {
            assertThat(lista.get(i)).usingRecursiveComparison().ignoringCollectionOrder()
                    .isEqualTo(pedidoService.buildResponse(leidos.get(i)));
        }
        assertThat(lista.get(0).getDetalles()).hasSize(2);
        assertThat(lista.get(1).getHistorial()).hasSize(2);
    }

    @Test
    void unaClaveContraMuchasCuentas_seFrenaPorConexion() {
        LoginRateLimiter limite = new LoginRateLimiter(5, 60, 10, 3);
        IntStream.range(0, 10).forEach(i -> limite.registrarFallo("1.1.1.1", "cuenta" + i + "@test.com"));
        assertThat(limite.estaBloqueado("1.1.1.1", "otra@test.com")).isTrue();
        assertThat(limite.estaBloqueado("2.2.2.2", "otra@test.com")).isFalse();
        IntStream.range(0, 3).forEach(i -> limite.contarRegistro("1.1.1.1"));
        assertThat(limite.registroBloqueado("1.1.1.1")).isTrue();
        assertThat(limite.registroBloqueado("2.2.2.2")).isFalse();
    }
}
