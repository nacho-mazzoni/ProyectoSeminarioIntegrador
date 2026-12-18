package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.TurnoCajaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Invoicing decision (part 1) against PostgreSQL: the cashier always chooses at the counter,
 * staff decide on paid online orders, "no invoice" can become "invoice" later but never the
 * other way round, and the V15 constraints hold.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class FacturacionIntegrationTest {

    /** Product 3 "Palito de Crema": $800. */
    private static final String VENTA = """
            {"metodoPago":"debito",%s"detalles":[{"idProducto":3,"cantidad":1}]}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TurnoCajaService turnoCajaService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void abrirCaja() {
        turnoCajaService.abrir(BigDecimal.ZERO, usuarioRepository.findById(1L).orElseThrow());
    }

    private UsernamePasswordAuthenticationToken comoRol(String rol) {
        Usuario usuario = usuarioRepository.findById(1L).orElseThrow();
        return new UsernamePasswordAuthenticationToken(usuario, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    private ResultActions vender(String facturar) throws Exception {
        return mockMvc.perform(post("/api/mostrador/ventas").with(authentication(comoRol("CAJERO")))
                .contentType(MediaType.APPLICATION_JSON).content(VENTA.formatted(facturar)));
    }

    private ResultActions decidir(long idPedido, String rol, boolean facturar) throws Exception {
        return mockMvc.perform(post("/api/admin/pedidos/{id}/facturacion", idPedido).with(authentication(comoRol(rol)))
                .contentType(MediaType.APPLICATION_JSON).content("{\"facturar\":" + facturar + "}"));
    }

    private long idDe(ResultActions venta) throws Exception {
        String json = venta.andReturn().getResponse().getContentAsString();
        return Long.parseLong(json.replaceAll(".*\"idPedido\":(\\d+).*", "$1"));
    }

    /** Seed order 2 (online, delivered) as a paid order whose invoicing nobody decided yet. */
    private void pedidoOnlinePagadoSinDecidir() {
        jdbcTemplate.update("UPDATE pedido SET facturacion = 'PENDIENTE' WHERE id_pedido = 2");
        jdbcTemplate.update("INSERT INTO pago (monto, metodo_pago, estado_pago, id_pedido) VALUES (2400, 'mercado_pago', 'aprobado', 2)");
    }

    @Test
    void elCajeroSiempreElige_sinElegirLaVentaNoSeRegistra() throws Exception {
        vender("").andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM pedido WHERE canal = 'MOSTRADOR'", Long.class)).isZero();
    }

    @Test
    void ventaFacturada_quedaSolicitadaConQuienYCuando() throws Exception {
        vender("\"facturar\":true,")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.facturacion").value("SOLICITADA"))
                .andExpect(jsonPath("$.facturacionPor").value("admin@heladeria.com"))
                .andExpect(jsonPath("$.facturacionEn").exists());
    }

    @Test
    void ventaSinFactura_seRegistraIgualYSePuedeFacturarDespues() throws Exception {
        long id = idDe(vender("\"facturar\":false,")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.facturacion").value("SIN_FACTURA"))
                .andExpect(jsonPath("$.estadoPago").value("aprobado")));

        // The sale counts like any other: same order table, same cash shift.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pedido WHERE id_pedido = ? AND id_turno IS NOT NULL", Long.class, id)).isEqualTo(1);

        decidir(id, "CAJERO", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facturacion").value("SOLICITADA"));
        // Once requested, it cannot go back to "no invoice"; asking again for it is harmless.
        decidir(id, "CAJERO", false).andExpect(status().isBadRequest());
        decidir(id, "CAJERO", true).andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT facturacion FROM pedido WHERE id_pedido = ?", String.class, id))
                .isEqualTo("SOLICITADA");
    }

    @Test
    void pedidoOnlinePagado_loDecideElStaff() throws Exception {
        pedidoOnlinePagadoSinDecidir();
        decidir(2, "CLIENTE", false).andExpect(status().isForbidden());

        decidir(2, "CAJERO", false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facturacion").value("SIN_FACTURA"))
                .andExpect(jsonPath("$.facturacionPor").value("admin@heladeria.com"));
    }

    @Test
    void pedidoSinPagar_anteriorOCancelado_noSeDecide() throws Exception {
        // Order 1: online, still unpaid.
        jdbcTemplate.update("UPDATE pedido SET facturacion = 'PENDIENTE' WHERE id_pedido = 1");
        decidir(1, "ADMINISTRADOR", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El pedido todavía no está pagado"));

        // Order 2 before V15: never invoiced from the system.
        decidir(2, "ADMINISTRADOR", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Este pedido es anterior a la facturación electrónica"));

        pedidoOnlinePagadoSinDecidir();
        jdbcTemplate.update("INSERT INTO historial_estado (fecha_hora, estado, notas, id_pedido) VALUES (now(), 'CANCELADO', 'test', 2)");
        decidir(2, "ADMINISTRADOR", true).andExpect(status().isBadRequest());
    }

    @Test
    void elClienteNoVeLaDecisionDeFacturacion() throws Exception {
        pedidoOnlinePagadoSinDecidir();
        Usuario cliente = usuarioRepository.findById(2L).orElseThrow();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/pedidos/2")
                        .with(authentication(new UsernamePasswordAuthenticationToken(cliente, null,
                                List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facturacion").doesNotExist());
    }

    @Test
    void esquema_unaDecisionSinQuienEsRechazada() {
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE pedido SET facturacion = 'SIN_FACTURA' WHERE id_pedido = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void esquema_unEstadoDeFacturacionDesconocidoEsRechazado() {
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE pedido SET facturacion = 'REGALADA' WHERE id_pedido = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
