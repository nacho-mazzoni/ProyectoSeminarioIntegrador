package com.seminario.heladeria.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class ReporteIngresosResponse {

    /** First opening of the till in the period; null if it never opened. */
    private Instant apertura;
    /** Last close; null while the till is open (or never opened). */
    private Instant cierre;
    /** Income of the delivered orders, by delivery date. */
    private BigDecimal totalIngresos;
    /** Delivered orders behind {@code totalIngresos}. */
    private long cantidadVentas;
    /** Every order placed in the period, by the date it was placed; the rest are still in progress. */
    private long cantidadPedidos;
    private long pedidosEntregados;
    private long pedidosCancelados;
    private BigDecimal promedio;
    private List<IngresoDiario> porDia;

    /** The totals are the sum of the days, so they always match the detail. */
    public ReporteIngresosResponse(Instant apertura, Instant cierre, BigDecimal totalIngresos, long cantidadVentas,
                                    BigDecimal promedio, List<IngresoDiario> porDia) {
        this.apertura = apertura;
        this.cierre = cierre;
        this.totalIngresos = totalIngresos;
        this.cantidadVentas = cantidadVentas;
        this.cantidadPedidos = porDia.stream().mapToLong(IngresoDiario::getCantidad).sum();
        this.pedidosEntregados = porDia.stream().mapToLong(IngresoDiario::getEntregados).sum();
        this.pedidosCancelados = porDia.stream().mapToLong(IngresoDiario::getCancelados).sum();
        this.promedio = promedio;
        this.porDia = porDia;
    }

    public Instant getApertura() { return apertura; }
    public Instant getCierre() { return cierre; }
    public BigDecimal getTotalIngresos() { return totalIngresos; }
    public long getCantidadVentas() { return cantidadVentas; }
    public long getCantidadPedidos() { return cantidadPedidos; }
    public long getPedidosEntregados() { return pedidosEntregados; }
    public long getPedidosCancelados() { return pedidosCancelados; }
    public BigDecimal getPromedio() { return promedio; }
    public List<IngresoDiario> getPorDia() { return porDia; }

    public static class IngresoDiario {
        private String fecha;
        private BigDecimal total;
        /** Every order placed that day. */
        private long cantidad;
        private long entregados;
        private long cancelados;

        public IngresoDiario(String fecha, BigDecimal total, long cantidad, long entregados, long cancelados) {
            this.fecha = fecha;
            this.total = total;
            this.cantidad = cantidad;
            this.entregados = entregados;
            this.cancelados = cancelados;
        }

        public String getFecha() { return fecha; }
        public BigDecimal getTotal() { return total; }
        public long getCantidad() { return cantidad; }
        public long getEntregados() { return entregados; }
        public long getCancelados() { return cancelados; }
    }
}