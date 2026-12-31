package com.seminario.heladeria.service;

import com.seminario.heladeria.config.ZonaHoraria;
import com.seminario.heladeria.dto.response.ReporteIngresosResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Daily report against PostgreSQL: from the opening to the close of the till, in Argentine dates whatever the session's time zone. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class ReporteZonaHorariaIntegrationTest {

    private static final Instant DESDE = Instant.parse("2025-03-10T03:00:00Z");
    private static final Instant HASTA = Instant.parse("2025-03-12T02:59:59.999Z");

    @Autowired private ReporteService reporteService;
    @Autowired private AdminService adminService;
    @Autowired private DiaDeCaja diaDeCaja;
    @Autowired private JdbcTemplate jdbc;

    private void pedido(long id, String fecha, int total, String... estados) {
        jdbc.update("INSERT INTO pedido (id_pedido, numero_seguimiento, fecha, total, metodo_entrega, id_cliente) "
                + "VALUES (?, ?, ?::timestamptz, ?, 'retiro', 2)", id, "RH-ZONA-" + id, fecha, total);
        for (int i = 0; i < estados.length; i++) {
            jdbc.update("INSERT INTO historial_estado (fecha_hora, estado, id_pedido) "
                    + "VALUES (?::timestamptz + make_interval(mins => ?), ?, ?)", fecha, i, estados[i], id);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "America/Argentina/Buenos_Aires", "Asia/Tokyo"})
    void lasVentasDeLaNocheQuedanEnSuDia(String zonaDeLaSesion) {
        jdbc.execute("SET LOCAL TIME ZONE '" + zonaDeLaSesion + "'");
        pedido(101, "2025-03-10T22:30:00-03:00", 1000, "ENTREGADO");             // already the 11th in UTC
        pedido(102, "2025-03-10T12:00:00-03:00", 2000, "PENDIENTE", "CANCELADO");
        pedido(103, "2025-03-10T13:00:00-03:00", 2000, "PENDIENTE", "RECHAZADO");
        pedido(104, "2025-03-10T14:00:00-03:00", 2000, "PENDIENTE");
        pedido(105, "2025-03-11T23:58:00-03:00", 500, "ENTREGADO");
        pedido(106, "2025-03-12T00:10:00-03:00", 9999, "ENTREGADO");             // out of the range

        ReporteIngresosResponse r = reporteService.getIngresos(DESDE, HASTA, null);

        assertThat(r.getTotalIngresos()).isEqualByComparingTo("1500");
        assertThat(r.getPromedio()).isEqualByComparingTo("750");
        assertThat(r.getCantidadVentas()).isEqualTo(2);
        assertThat(r.getCantidadPedidos()).isEqualTo(5);
        assertThat(r.getPedidosEntregados()).isEqualTo(2);
        assertThat(r.getPedidosCancelados()).isEqualTo(2);
        assertThat(r.getPorDia()).extracting(ReporteIngresosResponse.IngresoDiario::getFecha)
                .containsExactly("2025-03-10", "2025-03-11");
        ReporteIngresosResponse.IngresoDiario dia10 = r.getPorDia().getFirst();
        assertThat(dia10.getTotal()).isEqualByComparingTo("1000");
        assertThat(List.of(dia10.getCantidad(), dia10.getEntregados(), dia10.getCancelados())).containsExactly(4L, 1L, 2L);
    }

    @Test
    void elUltimoDiaDelMesNoPasaAlMesSiguiente() {
        jdbc.execute("SET LOCAL TIME ZONE 'UTC'");
        // 23:00 of the last day of the previous month in Argentina: this month in UTC.
        jdbc.update("UPDATE historial_estado SET fecha_hora = date_trunc('month', now(), 'America/Argentina/Buenos_Aires') "
                + "- interval '1 hour' WHERE id_pedido = 2 AND estado = 'ENTREGADO'");

        assertThat(adminService.getDashboardStats(null).getIngresosMes()).isZero();
        var meses = adminService.getIngresosMensuales(3, null);
        assertThat(meses).hasSize(3);
        assertThat(meses).extracting(m -> m.getTotal().compareTo(BigDecimal.ZERO)).containsExactly(0, 1, 0);
    }

    @Test
    void elPanelCuentaTodosLosPedidos() {
        pedido(107, "2025-03-10T12:00:00-03:00", 2000, "PENDIENTE", "CANCELADO");

        var stats = adminService.getDashboardStats(null);

        // Seed: order 1 still open and order 2 delivered.
        assertThat(stats.getTotalPedidos()).isEqualTo(3);
        assertThat(stats.getPedidosEntregados()).isEqualTo(1);
        assertThat(stats.getPedidosCancelados()).isEqualTo(1);
    }

    private void turno(String apertura, String cierre) {
        jdbc.update("INSERT INTO turno_caja (id_usuario_apertura, fecha_apertura, fondo_inicial, id_usuario_cierre, fecha_cierre, "
                + "efectivo_esperado, efectivo_contado, diferencia) VALUES (1, ?::timestamptz, 0, 1, ?::timestamptz, 0, 0, 0)", apertura, cierre);
    }

    private ReporteIngresosResponse dia(String fecha) {
        Instant mediodia = Instant.parse(fecha + "T15:00:00Z");
        return reporteService.getIngresos(mediodia, mediodia, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"UTC", "America/Argentina/Buenos_Aires"})
    void elDiaVaDeLaAperturaAlCierreDeLaCaja_aunquePaseLaMedianoche(String zonaDeLaSesion) {
        jdbc.execute("SET LOCAL TIME ZONE '" + zonaDeLaSesion + "'");
        turno("2025-03-10T12:00:00-03:00", "2025-03-10T17:00:00-03:00");         // two shifts on the 10th...
        turno("2025-03-10T18:00:00-03:00", "2025-03-11T02:00:00-03:00");         // ...the second one ends on the 11th
        turno("2025-03-11T18:00:00-03:00", "2025-03-12T01:00:00-03:00");
        turno("2025-03-12T18:00:00-03:00", "2025-03-12T23:00:00-03:00");         // ends the 11th
        pedido(201, "2025-03-10T13:00:00-03:00", 100, "ENTREGADO");
        pedido(202, "2025-03-11T00:30:00-03:00", 200, "ENTREGADO");              // after midnight, till open
        pedido(203, "2025-03-11T01:50:00-03:00", 400, "PENDIENTE", "CANCELADO");
        pedido(204, "2025-03-11T02:10:00-03:00", 800, "ENTREGADO");              // handed over after the close
        pedido(205, "2025-03-11T20:00:00-03:00", 1600, "ENTREGADO");
        pedido(206, "2025-03-12T00:20:00-03:00", 3200, "ENTREGADO");

        ReporteIngresosResponse diez = dia("2025-03-10");
        assertThat(diez.getTotalIngresos()).isEqualByComparingTo("1100");
        assertThat(diez.getCantidadPedidos()).isEqualTo(4);
        assertThat(diez.getPedidosCancelados()).isEqualTo(1);
        assertThat(diez.getPorDia()).extracting(ReporteIngresosResponse.IngresoDiario::getFecha).containsExactly("2025-03-10");
        assertThat(diez.getApertura()).isEqualTo(Instant.parse("2025-03-10T15:00:00Z"));
        assertThat(diez.getCierre()).isEqualTo(Instant.parse("2025-03-11T05:00:00Z"));

        assertThat(dia("2025-03-11").getTotalIngresos()).isEqualByComparingTo("4800");
        assertThat(reporteService.getIngresos(DESDE, HASTA, null).getTotalIngresos()).isEqualByComparingTo("5900");
    }

    @Test
    void unDiaSinAbrirLaCaja_quedaVacio() {
        turno("2025-03-10T18:00:00-03:00", "2025-03-10T23:00:00-03:00");
        turno("2025-03-12T18:00:00-03:00", "2025-03-12T23:00:00-03:00");
        pedido(210, "2025-03-10T19:00:00-03:00", 100, "ENTREGADO");
        pedido(211, "2025-03-12T19:00:00-03:00", 200, "ENTREGADO");

        ReporteIngresosResponse once = dia("2025-03-11");

        assertThat(once.getCantidadPedidos()).isZero();
        assertThat(once.getApertura()).isNull();
        assertThat(dia("2025-03-10").getTotalIngresos()).isEqualByComparingTo("100");
    }

    @Test
    void conLaCajaDeAyerAbierta_hoySigueSiendoAyer() {
        LocalDate ayer = LocalDate.now(ZonaHoraria.ARGENTINA).minusDays(1);
        turno(ayer.minusDays(1) + "T18:00:00-03:00", ayer.minusDays(1) + "T23:00:00-03:00");
        jdbc.update("INSERT INTO turno_caja (id_usuario_apertura, fecha_apertura, fondo_inicial) VALUES (1, ?::timestamptz, 0)", ayer + "T18:00:00-03:00");
        pedido(220, ayer + "T19:00:00-03:00", 300, "PENDIENTE", "PAGADO");
        pedido(221, ayer + "T17:00:00-03:00", 300, "PENDIENTE", "PAGADO");       // before opening: another day

        assertThat(diaDeCaja.actual()).isEqualTo(ayer);
        assertThat(adminService.listarPedidos(null, null)).extracting(p -> p.getIdPedido()).contains(220L).doesNotContain(221L);
        var hoy = reporteService.rango("dia", null, null);
        ReporteIngresosResponse r = reporteService.getIngresos(hoy.desde(), hoy.hasta(), null);
        assertThat(r.getCantidadPedidos()).isEqualTo(1);
        assertThat(r.getCierre()).as("sigue abierta").isNull();
    }

    @Test
    void laUltimaNocheDelMes_cuentaEnElMesEnQueAbrioLaCaja() {
        jdbc.update("INSERT INTO turno_caja (id_usuario_apertura, fecha_apertura, fondo_inicial, id_usuario_cierre, fecha_cierre, efectivo_esperado, "
                + "efectivo_contado, diferencia) SELECT 1, m - interval '4 hours', 0, 1, m + interval '2 hours', 0, 0, 0 "
                + "FROM (SELECT date_trunc('month', now(), 'America/Argentina/Buenos_Aires') AS m) x");
        jdbc.update("INSERT INTO turno_caja (id_usuario_apertura, fecha_apertura, fondo_inicial) VALUES (1, "
                + "date_trunc('month', now(), 'America/Argentina/Buenos_Aires') + interval '3 hours', 0)");
        // 01:00 of the 1st, with the till of the last day of the previous month still open.
        jdbc.update("UPDATE historial_estado SET fecha_hora = date_trunc('month', now(), 'America/Argentina/Buenos_Aires') "
                + "+ interval '1 hour' WHERE id_pedido = 2 AND estado = 'ENTREGADO'");

        assertThat(adminService.getDashboardStats(null).getIngresosMes()).isZero();
        assertThat(adminService.getIngresosMensuales(3, null)).extracting(m -> m.getTotal().signum()).containsExactly(0, 1, 0);
    }
}
