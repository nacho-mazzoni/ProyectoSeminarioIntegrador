package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Cliente;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.RolRepository;
import com.seminario.heladeria.repository.TiendaOnlineCambioRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CP-32 (plan_pruebas.md): the online store opens and closes with the till, and can be paused by hand. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class TiendaOnlineIntegrationTest {

    private static final long PALITO = 3L;

    @Autowired private MockMvc mvc;
    @Autowired private JwtTokenProvider tokens;
    @Autowired private TiendaOnlineService tienda;
    @Autowired private TiendaOnlineCambioRepository cambios;
    @Autowired private TurnoCajaService caja;
    @Autowired private PedidoService pedidoService;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private ClienteRepository clientes;
    @Autowired private ProductoRepository productos;
    @Autowired private RolRepository roles;

    private Usuario admin;
    private Cliente cliente;

    @BeforeEach
    void preparar() {
        admin = usuarios.findById(1L).orElseThrow();
        cliente = clientes.findById(2L).orElseThrow();
        cambios.deleteAllInBatch(); // The seed leaves the store open: here, a new shop.
    }

    private void abrirCaja() {
        caja.abrir(new BigDecimal("1000"), admin);
    }

    private void cerrarCaja() {
        caja.cerrar(new BigDecimal("1000"), null, admin);
    }

    private PedidoRequest pedido() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(PALITO);
        d.setCantidad(2);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("transferencia");
        request.setDetalles(List.of(d));
        return request;
    }

    private ResultActions cambiar(Usuario quien, String cuerpo) throws Exception {
        MockHttpServletRequestBuilder r = put("/api/tienda/estado").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        if (quien != null) r.header("Authorization", "Bearer " + tokens.generateToken(quien));
        return mvc.perform(r);
    }

    @Test
    void sigueALaCaja_yCualquieraLoVe() throws Exception {
        mvc.perform(get("/api/tienda/estado")).andExpect(status().isOk()).andExpect(jsonPath("$.abierta").value(false));
        abrirCaja();
        mvc.perform(get("/api/tienda/estado")).andExpect(jsonPath("$.abierta").value(true));
        cerrarCaja();
        mvc.perform(get("/api/tienda/estado")).andExpect(jsonPath("$.abierta").value(false));
        abrirCaja();
        assertThat(tienda.estado().abierta()).isTrue();
    }

    @Test
    void conLaCajaCerrada_noSeAbreAMano() {
        assertThatThrownBy(() -> tienda.cambiar(true, admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Abrí la caja");
        assertThat(tienda.estado().abierta()).isFalse();
    }

    @Test
    void unCierreQueNoCuadra_noCierraLaTienda() {
        abrirCaja();
        assertThatThrownBy(() -> caja.cerrar(BigDecimal.ONE, null, admin)).isInstanceOf(BusinessRuleException.class);
        assertThat(tienda.estado().abierta()).isTrue();
    }

    @Test
    void pausadaAMano_laCajaCierraIgual_yLaProximaAperturaLaAbre() {
        abrirCaja();
        tienda.cambiar(false, admin);
        cerrarCaja();
        assertThat(tienda.estado().abierta()).isFalse();
        abrirCaja();
        assertThat(tienda.estado().abierta()).isTrue();
    }

    @Test
    void cerrada_noEntranPedidosNiSeTocaElStock_yAlAbrirVuelvenAEntrar() {
        int stock = productos.findById(PALITO).orElseThrow().getStockEnvases();
        abrirCaja();
        cerrarCaja();

        assertThatThrownBy(() -> pedidoService.crear(cliente, pedido()))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("cerrada");
        assertThat(productos.findById(PALITO).orElseThrow().getStockEnvases()).isEqualTo(stock);

        abrirCaja();
        assertThat(pedidoService.crear(cliente, pedido()).getIdPedido()).isNotNull();
    }

    @Test
    void repetirElMismoEstado_noSumaCambios_yQuedaQuienLoHizo() {
        tienda.cambiar(false, admin);
        assertThat(cambios.count()).isZero();
        abrirCaja();
        tienda.cambiar(true, admin);
        assertThat(cambios.findAll()).singleElement()
                .satisfies(c -> assertThat(c.getUsuario().getIdUsuario()).isEqualTo(admin.getIdUsuario()));
    }

    @Test
    void laCambianElAdminYElCajero_noElClienteNiUnAnonimo() throws Exception {
        abrirCaja();
        String cerrar = "{\"abierta\":false}";
        cambiar(null, cerrar).andExpect(status().isUnauthorized());
        cambiar(usuarios.findById(2L).orElseThrow(), cerrar).andExpect(status().isForbidden());
        assertThat(tienda.estado().abierta()).isTrue();

        cambiar(admin, cerrar).andExpect(status().isOk()).andExpect(jsonPath("$.abierta").value(false));

        Usuario cajero = new Usuario();
        cajero.setEmail("cajero.tienda@test.com");
        cajero.setClave("x");
        cajero.setActivo(true);
        cajero.setRol(roles.findById(3L).orElseThrow());
        cajero = usuarios.saveAndFlush(cajero);
        cambiar(cajero, "{\"abierta\":true}").andExpect(status().isOk()).andExpect(jsonPath("$.abierta").value(true));
        cambiar(cajero, "{}").andExpect(status().isBadRequest());
    }
}
