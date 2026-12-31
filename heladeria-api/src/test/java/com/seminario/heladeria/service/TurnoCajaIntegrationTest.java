package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.ResumenCajaResponse;
import com.seminario.heladeria.dto.response.TurnoCajaResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cash shifts against PostgreSQL: one open shift at a time, sales need it, expected cash =
 * opening cash + cash sales - withdrawals, and a difference needs an explanation.
 * Seed: product 3 "Palito de Crema" costs $800.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class TurnoCajaIntegrationTest {

    @Autowired private TurnoCajaService turnoService;
    @Autowired private VentaMostradorService ventaService;
    @Autowired private JornadaService jornadaService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private MockMvc mockMvc;

    private Usuario cajero;

    @BeforeEach
    void setUp() {
        cajero = usuarioRepository.findById(1L).orElseThrow();
    }

    private Pedido vender(String metodo, int cantidad) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(3L);
        d.setCantidad(cantidad);
        VentaMostradorRequest request = new VentaMostradorRequest();
        request.setMetodoPago(metodo);
        request.setFacturar(false);
        if ("efectivo".equals(metodo)) request.setMontoRecibido(new BigDecimal("10000"));
        request.setDetalles(List.of(d));
        return ventaService.registrarVenta(request, cajero);
    }

    private static BigDecimal bd(String v) { return new BigDecimal(v); }

    private UsernamePasswordAuthenticationToken comoRol(String rol) {
        return new UsernamePasswordAuthenticationToken(cajero, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    @Test
    void soloPuedeHaberUnTurnoAbierto() {
        turnoService.abrir(bd("20000"), cajero);

        assertThatThrownBy(() -> turnoService.abrir(bd("100"), cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Ya hay un turno");
    }

    @Test
    void abrirLaCaja_empiezaLaJornadaDeQuienLaAbre_yCerrarLaCajaNoLaTermina() {
        turnoService.abrir(bd("0"), cajero);
        assertThat(jornadaService.actual(cajero)).isPresent();

        turnoService.cerrar(bd("0"), null, cajero);
        assertThat(jornadaService.actual(cajero)).isPresent();
    }

    @Test
    void abrirLaCaja_conLaJornadaYaEmpezada_conservaLaHoraDeEntrada() {
        var antes = jornadaService.entrada(cajero);
        turnoService.abrir(bd("0"), cajero);

        assertThat(jornadaService.actual(cajero).orElseThrow().idJornada()).isEqualTo(antes.idJornada());
    }

    @Test
    void cerrarSesion_terminaLaJornada_ySinJornadaNoFalla() throws Exception {
        turnoService.abrir(bd("0"), cajero);
        var salir = post("/api/jornadas/salida-al-cerrar-sesion").with(authentication(comoRol("CAJERO")));

        mockMvc.perform(salir).andExpect(status().isOk()).andExpect(jsonPath("$.abierta").value(false));
        assertThat(jornadaService.actual(cajero)).isEmpty();
        assertThat(turnoService.actual()).as("la caja sigue abierta: cerrarla exige contar el efectivo").isPresent();
        mockMvc.perform(salir).andExpect(status().isNoContent());
    }

    @Test
    void sinTurnoAbierto_noSePuedeVender() {
        assertThatThrownBy(() -> vender("debito", 1))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Abrí la caja");
        assertThat(turnoService.actual()).isEmpty();
    }

    @Test
    void elFondoNuncaSeCompletaSolo_ySeRechazaUnImporteNegativo() {
        assertThatThrownBy(() -> turnoService.abrir(null, cajero)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> turnoService.abrir(bd("-1"), cajero)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void esperado_esFondoMasEfectivoMenosRetiros_yLasTarjetasNoCuentan() {
        turnoService.abrir(bd("20000"), cajero);
        vender("efectivo", 2);       // 1600 cash
        vender("debito", 3);         // 2400 card: reported, not counted
        vender("transferencia", 1);  // 800 transfer
        TurnoCajaResponse conRetiro = turnoService.registrarRetiro(bd("5000"), "Pago a proveedor", cajero);

        assertThat(conRetiro.ventasEfectivo()).isEqualByComparingTo("1600");
        assertThat(conRetiro.ventasDebito()).isEqualByComparingTo("2400");
        assertThat(conRetiro.ventasTransferencia()).isEqualByComparingTo("800");
        assertThat(conRetiro.cantidadVentas()).isEqualTo(3);
        assertThat(conRetiro.totalRetiros()).isEqualByComparingTo("5000");
        assertThat(conRetiro.efectivoEsperado()).isEqualByComparingTo("16600");

        TurnoCajaResponse cierre = turnoService.cerrar(bd("16600"), null, cajero);

        assertThat(cierre.abierto()).isFalse();
        assertThat(cierre.efectivoEsperado()).isEqualByComparingTo("16600");
        assertThat(cierre.efectivoContado()).isEqualByComparingTo("16600");
        assertThat(cierre.diferencia()).isEqualByComparingTo("0");
        assertThat(turnoService.actual()).isEmpty();
    }

    @Test
    void siNoCuadra_lasNotasSonObligatorias() {
        turnoService.abrir(bd("1000"), cajero);
        vender("efectivo", 1); // expected 1800

        assertThatThrownBy(() -> turnoService.cerrar(bd("1700"), "  ", cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("notas");
        // The failed close left the shift open.
        assertThat(turnoService.actual()).isPresent();

        TurnoCajaResponse cierre = turnoService.cerrar(bd("1700"), "Faltaron $100 de un vuelto", cajero);
        assertThat(cierre.diferencia()).isEqualByComparingTo("-100");
        assertThat(cierre.notas()).isEqualTo("Faltaron $100 de un vuelto");
    }

    @Test
    void cerrarDosVeces_seRechaza() {
        turnoService.abrir(bd("500"), cajero);
        turnoService.cerrar(bd("500"), null, cajero);

        assertThatThrownBy(() -> turnoService.cerrar(bd("500"), null, cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("No hay un turno");
    }

    @Test
    void noSePuedeRetirarMasDeLoQueHayEnCaja() {
        turnoService.abrir(bd("1000"), cajero);

        assertThatThrownBy(() -> turnoService.registrarRetiro(bd("1000.01"), "Pago", cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("No hay tanto efectivo");
        assertThatThrownBy(() -> turnoService.registrarRetiro(bd("10"), " ", cajero))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("motivo");
        assertThatThrownBy(() -> turnoService.registrarRetiro(bd("0"), "Pago", cajero))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void despuesDeCerrar_noSeAceptanRetirosNiVentasNuevas() {
        turnoService.abrir(bd("1000"), cajero);
        turnoService.cerrar(bd("1000"), null, cajero);

        assertThatThrownBy(() -> turnoService.registrarRetiro(bd("10"), "Tarde", cajero))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> vender("debito", 1)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void laVentaQuedaEnSuTurno_yElResumenSePuedeFiltrarPorTurno() {
        Long primero = turnoService.abrir(bd("0"), cajero).idTurno();
        vender("debito", 1);
        turnoService.cerrar(bd("0"), null, cajero);
        Long segundo = turnoService.abrir(bd("0"), cajero).idTurno();
        vender("debito", 2);
        vender("efectivo", 1);

        ResumenCajaResponse resumenPrimero = ventaService.resumenDelDia(null, primero);
        ResumenCajaResponse resumenSegundo = ventaService.resumenDelDia(null, segundo);

        assertThat(resumenPrimero.cantidadVentas()).isEqualTo(1);
        assertThat(resumenPrimero.total()).isEqualByComparingTo("800");
        assertThat(resumenSegundo.cantidadVentas()).isEqualTo(2);
        assertThat(resumenSegundo.total()).isEqualByComparingTo("2400");
        assertThat(turnoService.detalle(primero).totalVentas()).isEqualByComparingTo("800");
    }

    @Test
    void permisos_cajeroNoVeLoHistorial_yElTurnoActualDevuelve204SinTurno() throws Exception {
        mockMvc.perform(get("/api/caja/turno-actual")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/caja/turno-actual").with(authentication(comoRol("CLIENTE"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/caja/turno-actual").with(authentication(comoRol("CAJERO"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/caja/turnos").with(authentication(comoRol("CAJERO"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/caja/turnos").with(authentication(comoRol("ADMINISTRADOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void api_abrirYCerrarConImportesTipeados() throws Exception {
        mockMvc.perform(post("/api/caja/turnos").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/caja/turnos").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fondoInicial\":20000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.abierto").value(true))
                .andExpect(jsonPath("$.efectivoEsperado").value(20000));
        mockMvc.perform(post("/api/caja/turno-actual/cierre").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"efectivoContado\":19000}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/caja/turno-actual/cierre").with(authentication(comoRol("CAJERO")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"efectivoContado\":20000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diferencia").value(0));
    }
}
