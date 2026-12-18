package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.JornadaRequest;
import com.seminario.heladeria.dto.response.JornadaResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Staff time clock against PostgreSQL: server time only, one open period per person, admin corrections
 * with a reason that keep the clocked times, no overlaps, and "a revisar" after 14 h.
 * Seed: user 1 is an administrator, user 2 a customer.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class JornadaIntegrationTest {

    private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");
    /** Monday 14 dic 2026, 10:00 in Buenos Aires. */
    private static final Instant LUNES_10 = LocalDate.of(2026, 12, 14).atTime(10, 0).atZone(BA).toInstant();

    @Autowired private JornadaService jornadaService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mockMvc;

    private Usuario admin;
    private Usuario cliente;

    @BeforeEach
    void setUp() {
        admin = usuarioRepository.findById(1L).orElseThrow();
        cliente = usuarioRepository.findById(2L).orElseThrow();
        reloj(LUNES_10);
    }

    @AfterEach
    void restaurarReloj() {
        jornadaService.setClock(Clock.systemDefaultZone());
    }

    private void reloj(Instant ahora) {
        jornadaService.setClock(Clock.fixed(ahora, BA));
    }

    private UsernamePasswordAuthenticationToken comoRol(Usuario u, String rol) {
        return new UsernamePasswordAuthenticationToken(u, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
    }

    @Test
    void entradaYSalida_conLaHoraDelServidor() {
        JornadaResponse entrada = jornadaService.entrada(admin);
        assertThat(entrada.abierta()).isTrue();
        assertThat(entrada.entrada()).isEqualTo(LUNES_10);
        assertThat(jornadaService.actual(admin)).isPresent();

        reloj(LUNES_10.plus(Duration.ofHours(6).plusMinutes(30)));
        JornadaResponse salida = jornadaService.salida(admin);

        assertThat(salida.abierta()).isFalse();
        assertThat(salida.salida()).isEqualTo(LUNES_10.plus(Duration.ofMinutes(390)));
        assertThat(salida.minutos()).isEqualTo(390);
        assertThat(salida.aRevisar()).isFalse();
        assertThat(jornadaService.actual(admin)).isEmpty();
    }

    @Test
    void unaSolaJornadaAbiertaPorPersona() {
        jornadaService.entrada(admin);
        assertThatThrownBy(() -> jornadaService.entrada(admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("10:00");
        assertThat(jdbc.queryForObject("select count(*) from jornada where salida is null", Integer.class)).isEqualTo(1);
    }

    @Test
    void salidaSinEntrada_falla() {
        assertThatThrownBy(() -> jornadaService.salida(admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("No tenés un turno");
    }

    @Test
    void unClienteNoFicha() {
        assertThatThrownBy(() -> jornadaService.entrada(cliente))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("personal");
    }

    @Test
    void abiertaMasDe14Horas_quedaARevisar() {
        jornadaService.entrada(admin);
        reloj(LUNES_10.plus(Duration.ofHours(15)));
        JornadaResponse abierta = jornadaService.actual(admin).orElseThrow();
        assertThat(abierta.minutos()).isEqualTo(15 * 60);
        assertThat(abierta.aRevisar()).isTrue();
    }

    @Test
    void corregir_guardaLoMarcadoQuienYPorQue() {
        Long id = jornadaService.entrada(admin).idJornada();
        reloj(LUNES_10.plus(Duration.ofHours(20))); // forgot to clock out

        JornadaResponse corregida = jornadaService.corregir(id,
                new JornadaRequest(null, LUNES_10, LUNES_10.plus(Duration.ofHours(8)), "  Se olvidó de marcar la salida "), admin);

        assertThat(corregida.abierta()).isFalse();
        assertThat(corregida.minutos()).isEqualTo(480);
        assertThat(corregida.motivoEdicion()).isEqualTo("Se olvidó de marcar la salida");
        assertThat(corregida.editadaPor()).isEqualTo("admin@heladeria.com");
        assertThat(corregida.entradaOriginal()).isEqualTo(LUNES_10);
        assertThat(corregida.salidaOriginal()).isNull();

        // A second correction keeps the times the person clocked, not the first correction.
        JornadaResponse otra = jornadaService.corregir(id,
                new JornadaRequest(null, LUNES_10.plus(Duration.ofMinutes(30)), LUNES_10.plus(Duration.ofHours(8)), "Llegó 10:30"), admin);
        assertThat(otra.entradaOriginal()).isEqualTo(LUNES_10);
    }

    @Test
    void corregir_rechazaHorasImposiblesYSuperposiciones() {
        jornadaService.cargar(new JornadaRequest(1L, LUNES_10.minus(Duration.ofHours(30)), LUNES_10.minus(Duration.ofHours(22)), "Domingo"), admin);
        Long id = jornadaService.entrada(admin).idJornada();
        reloj(LUNES_10.plus(Duration.ofHours(4)));

        assertThatThrownBy(() -> jornadaService.corregir(id, new JornadaRequest(null, LUNES_10, LUNES_10.minus(Duration.ofMinutes(1)), "x"), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("posterior");
        assertThatThrownBy(() -> jornadaService.corregir(id, new JornadaRequest(null, LUNES_10, LUNES_10.plus(Duration.ofHours(5)), "x"), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("futuro");
        assertThatThrownBy(() -> jornadaService.corregir(id, new JornadaRequest(null, LUNES_10.minus(Duration.ofHours(23)), LUNES_10, "x"), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("superpone");
        assertThatThrownBy(() -> jornadaService.corregir(id, new JornadaRequest(null, LUNES_10, LUNES_10.plus(Duration.ofHours(1)), " "), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("motivo");
    }

    @Test
    void cargarAMano_necesitaSalidaYQuedaMarcada() {
        assertThatThrownBy(() -> jornadaService.cargar(new JornadaRequest(1L, LUNES_10.minus(Duration.ofHours(5)), null, "Sin sistema"), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("salida");
        assertThatThrownBy(() -> jornadaService.cargar(new JornadaRequest(2L, LUNES_10.minus(Duration.ofHours(5)), LUNES_10.minus(Duration.ofHours(1)), "x"), admin))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("personal");

        JornadaResponse cargada = jornadaService.cargar(
                new JornadaRequest(1L, LUNES_10.minus(Duration.ofHours(5)), LUNES_10.minus(Duration.ofHours(1)), "No había luz"), admin);
        assertThat(cargada.manual()).isTrue();
        assertThat(cargada.minutos()).isEqualTo(240);
        assertThat(cargada.entradaOriginal()).isNull();
    }

    @Test
    void listar_porDiaDeBuenosAiresYPorPersona() {
        jornadaService.cargar(new JornadaRequest(1L, LUNES_10.minus(Duration.ofDays(1)), LUNES_10.minus(Duration.ofDays(1)).plus(Duration.ofHours(3)), "Domingo"), admin);
        jornadaService.entrada(admin);

        assertThat(jornadaService.listar(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 14), null)).hasSize(1);
        assertThat(jornadaService.listar(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 14), 1L)).hasSize(2);
        assertThat(jornadaService.listar(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 14), 2L)).isEmpty();
        assertThatThrownBy(() -> jornadaService.listar(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 14), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void esquema_unaAbiertaPorPersona() {
        jdbc.update("insert into jornada (id_usuario, entrada) values (1, now() - interval '1 hour')");
        assertThatThrownBy(() -> jdbc.update("insert into jornada (id_usuario, entrada) values (1, now())"))
                .hasMessageContaining("uq_jornada_abierta");
    }

    @Test
    void api_permisos() throws Exception {
        mockMvc.perform(get("/api/jornadas/actual")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/jornadas/actual").with(authentication(comoRol(cliente, "CLIENTE"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/jornadas/actual").with(authentication(comoRol(admin, "CAJERO"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/jornadas/entrada").with(authentication(comoRol(admin, "CAJERO"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.abierta").value(true));
        mockMvc.perform(get("/api/jornadas/mias").with(authentication(comoRol(admin, "CAJERO"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/admin/jornadas").with(authentication(comoRol(admin, "CAJERO"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/jornadas").with(authentication(comoRol(admin, "ADMINISTRADOR"))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/jornadas/999").with(authentication(comoRol(admin, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"entrada\":\"2026-12-14T13:00:00Z\"}"))
                .andExpect(status().isBadRequest());
    }
}
