package com.seminario.heladeria.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Counter sales of one day: totals per payment method and the sales themselves. */
public record ResumenCajaResponse(
        LocalDate fecha,
        long cantidadVentas,
        BigDecimal total,
        List<TotalPorMedio> porMedio,
        List<PedidoResponse> ventas) {

    public record TotalPorMedio(String metodoPago, long cantidad, BigDecimal total) {}
}
