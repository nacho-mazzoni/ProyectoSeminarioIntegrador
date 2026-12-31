package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.response.DashboardResponse;
import com.seminario.heladeria.dto.response.ReporteIngresosResponse;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;

@ExtendWith(MockitoExtension.class)
class ReporteServiceTest {

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private HistorialEstadoRepository historialEstadoRepository;

    @Mock
    private PedidoService pedidoService;

    @Mock
    private DiaDeCaja diaDeCaja;

    @InjectMocks
    private ReporteService reporteService;

    @Test
    void dashboardReturnsZeroAndEmptyRankingsWithoutSales() {
        when(pedidoRepository.sumIngresosSinCancelados(null)).thenReturn(BigDecimal.ZERO);
        when(pedidoRepository.findTopProductos(isNull(), any())).thenReturn(List.of());
        when(pedidoRepository.findTopSabores(isNull(), any())).thenReturn(List.of());

        DashboardResponse response = reporteService.getDashboard(null);

        assertThat(response.getIngresosTotales()).isZero();
        assertThat(response.getTopProductos()).isEmpty();
        assertThat(response.getTopSabores()).isEmpty();
    }

    @Test
    void ingresosReturnsZeroAverageWhenThereAreNoDeliveredOrders() {
        Instant now = Instant.now();
        when(diaDeCaja.periodo(any(), any())).thenReturn(new DiaDeCaja.Periodo(now, now, now, null));
        when(pedidoRepository.sumIngresosAgrupadoPorDia(now, now, null)).thenReturn(List.of());
        when(pedidoRepository.contarPedidosPorDia(now, now, null)).thenReturn(List.of());

        ReporteIngresosResponse response = reporteService.getIngresos(now, now, null);

        assertThat(response.getTotalIngresos()).isZero();
        assertThat(response.getCantidadPedidos()).isZero();
        assertThat(response.getPromedio()).isZero();
        assertThat(response.getPorDia()).isEmpty();
    }

    @Test
    void dashboardCuentaTodosLosPedidosYSeparaEntregadosYCancelados() {
        when(historialEstadoRepository.countPedidosByUltimoEstado(null)).thenReturn(List.of(
                new Object[]{"ENTREGADO", 5L}, new Object[]{"CANCELADO", 2L}, new Object[]{"RECHAZADO", 1L},
                new Object[]{"EN_PREPARACION", 3L}));

        DashboardResponse response = reporteService.getDashboard(null);

        assertThat(response.getTotalPedidos()).isEqualTo(11);
        assertThat(response.getPedidosEntregados()).isEqualTo(5);
        assertThat(response.getPedidosCancelados()).isEqualTo(3);
    }

    @Test
    void ingresosUnePedidosYPlataDeCadaDia() {
        Instant now = Instant.now();
        when(diaDeCaja.periodo(any(), any())).thenReturn(new DiaDeCaja.Periodo(now, now, now, null));
        when(pedidoRepository.sumIngresosAgrupadoPorDia(now, now, null)).thenReturn(List.of(
                new Object[]{"2026-12-02", new BigDecimal("3000"), 2L}, new Object[]{"2026-12-03", new BigDecimal("1000"), 1L}));
        when(pedidoRepository.contarPedidosPorDia(now, now, null)).thenReturn(List.<Object[]>of(
                new Object[]{"2026-12-02", 5L, 3L, 1L}));

        ReporteIngresosResponse response = reporteService.getIngresos(now, now, null);

        assertThat(response.getTotalIngresos()).isEqualByComparingTo("4000");
        assertThat(response.getCantidadVentas()).isEqualTo(3);
        assertThat(response.getPromedio()).isEqualByComparingTo("1333.33");
        assertThat(response.getCantidadPedidos()).isEqualTo(5);
        assertThat(response.getPedidosEntregados()).isEqualTo(3);
        assertThat(response.getPedidosCancelados()).isEqualTo(1);
        assertThat(response.getPorDia()).extracting(ReporteIngresosResponse.IngresoDiario::getFecha)
                .containsExactly("2026-12-02", "2026-12-03");
    }

    @Test
    void losPeriodosTerminanEnElDiaDeCajaActual() {
        LocalDate hoy = LocalDate.of(2026, 12, 10);
        Instant fin = Instant.parse("2026-12-11T02:59:59.999Z");

        assertThat(ReporteService.rango("dia", null, null, hoy))
                .isEqualTo(new ReporteService.Rango(Instant.parse("2026-12-10T03:00:00Z"), fin));
        assertThat(ReporteService.rango("semana", null, null, hoy).desde()).isEqualTo(Instant.parse("2026-12-03T03:00:00Z"));
        assertThat(ReporteService.rango(null, null, null, hoy))
                .isEqualTo(new ReporteService.Rango(Instant.parse("2026-11-10T03:00:00Z"), fin));
    }
}
