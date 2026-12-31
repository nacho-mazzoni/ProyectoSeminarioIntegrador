package com.seminario.heladeria.service;

import com.seminario.heladeria.config.ZonaHoraria;
import com.seminario.heladeria.dto.response.DashboardResponse;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.ReporteIngresosResponse;
import com.seminario.heladeria.dto.response.ReportePedidosResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@Service
public class ReporteService {

    private final PedidoRepository pedidoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final PedidoService pedidoService;
    private final DiaDeCaja diaDeCaja;

    public ReporteService(PedidoRepository pedidoRepository, HistorialEstadoRepository historialEstadoRepository,
                          PedidoService pedidoService, DiaDeCaja diaDeCaja) {
        this.pedidoRepository = pedidoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.pedidoService = pedidoService;
        this.diaDeCaja = diaDeCaja;
    }

    /** {@code canal} null means every channel (online + counter). */
    public DashboardResponse getDashboard(CanalVenta canal) {
        String filtroCanal = CanalVenta.nombreOrNull(canal);
        DashboardResponse r = new DashboardResponse();
        for (Object[] f : historialEstadoRepository.countPedidosByUltimoEstado(filtroCanal)) {
            long cantidad = ((Number) f[1]).longValue();
            r.setTotalPedidos(r.getTotalPedidos() + cantidad);
            switch (EstadoPedido.parse((String) f[0])) {
                case ENTREGADO -> r.setPedidosEntregados(cantidad);
                case CANCELADO, RECHAZADO -> r.setPedidosCancelados(r.getPedidosCancelados() + cantidad);
                default -> { /* still in progress */ }
            }
        }
        BigDecimal ingresos = pedidoRepository.sumIngresosSinCancelados(filtroCanal);
        r.setIngresosTotales(ingresos != null ? ingresos : BigDecimal.ZERO);
        r.setTopProductos(pedidoRepository.findTopProductos(filtroCanal, PageRequest.of(0, 5)).stream()
                .map(f -> new DashboardResponse.TopProducto((String) f[0], ((Number) f[1]).longValue())).toList());
        r.setTopSabores(pedidoRepository.findTopSabores(filtroCanal, PageRequest.of(0, 5)).stream()
                .map(f -> new DashboardResponse.TopSabor((String) f[0], ((Number) f[1]).longValue())).toList());
        return r;
    }

    public ReportePedidosResponse getPedidos(Instant desde, Instant hasta, CanalVenta canal, int page, int size) {
        DiaDeCaja.Periodo periodo = periodo(desde, hasta);
        Page<Pedido> pedidosPage = pedidoRepository.findEntregadosByEntregaBetween(
                periodo.desde(), periodo.hasta(), CanalVenta.nombreOrNull(canal), PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 200))));
        List<PedidoResponse> responses = pedidoService.buildResponses(pedidosPage.getContent());
        return new ReportePedidosResponse(responses, pedidosPage.getTotalPages(), pedidosPage.getTotalElements());
    }

    /**
     * Money by delivery date (only what was delivered is income) and orders by the date they were placed, split into
     * delivered and cancelled. Both dates are whole business days: from the opening to the close of the till.
     */
    public ReporteIngresosResponse getIngresos(Instant desde, Instant hasta, CanalVenta canal) {
        String filtroCanal = CanalVenta.nombreOrNull(canal);
        DiaDeCaja.Periodo periodo = periodo(desde, hasta);
        Map<String, BigDecimal> ingresos = new HashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        long ventas = 0;
        for (Object[] f : pedidoRepository.sumIngresosAgrupadoPorDia(periodo.desde(), periodo.hasta(), filtroCanal)) {
            BigDecimal delDia = (BigDecimal) f[1];
            ingresos.put((String) f[0], delDia);
            total = total.add(delDia);
            ventas += ((Number) f[2]).longValue();
        }
        Map<String, Object[]> pedidos = new HashMap<>();
        for (Object[] f : pedidoRepository.contarPedidosPorDia(periodo.desde(), periodo.hasta(), filtroCanal)) {
            pedidos.put((String) f[0], f);
        }
        // A day may have only one of the two: placed on Monday, delivered on Tuesday.
        TreeSet<String> dias = new TreeSet<>(ingresos.keySet());
        dias.addAll(pedidos.keySet());
        List<ReporteIngresosResponse.IngresoDiario> porDia = dias.stream().map(dia -> {
            Object[] p = pedidos.getOrDefault(dia, new Object[]{dia, 0L, 0L, 0L});
            return new ReporteIngresosResponse.IngresoDiario(dia, ingresos.getOrDefault(dia, BigDecimal.ZERO),
                    ((Number) p[1]).longValue(), ((Number) p[2]).longValue(), ((Number) p[3]).longValue());
        }).toList();
        BigDecimal promedio = ventas > 0 ? total.divide(BigDecimal.valueOf(ventas), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
        return new ReporteIngresosResponse(periodo.apertura(), periodo.cierre(), total, ventas, promedio, porDia);
    }

    private DiaDeCaja.Periodo periodo(Instant desde, Instant hasta) {
        return diaDeCaja.periodo(DiaDeCaja.fecha(desde), DiaDeCaja.fecha(hasta));
    }

    public Rango rango(String periodo, Instant desde, Instant hasta) {
        return rango(periodo, desde, hasta, diaDeCaja.actual());
    }

    /** "dia" is the current business day; "semana" and "mes" add the 7 or 30 days before. */
    static Rango rango(String periodo, Instant desde, Instant hasta, LocalDate hoy) {
        Instant fin = hoy.plusDays(1).atStartOfDay(ZonaHoraria.ARGENTINA).toInstant().minusMillis(1);
        String p = periodo == null || periodo.isBlank() ? "rango" : periodo.trim().toLowerCase();
        return switch (p) {
            case "dia", "día" -> new Rango(medianoche(hoy), fin);
            case "semana" -> new Rango(medianoche(hoy.minusDays(7)), fin);
            case "mes" -> new Rango(medianoche(hoy.minusDays(30)), fin);
            case "rango" -> new Rango(desde != null ? desde : medianoche(hoy.minusDays(30)), hasta != null ? hasta : fin);
            default -> throw new IllegalArgumentException("Período inválido");
        };
    }

    private static Instant medianoche(LocalDate dia) {
        return dia.atStartOfDay(ZonaHoraria.ARGENTINA).toInstant();
    }

    public record Rango(Instant desde, Instant hasta) {}
}
