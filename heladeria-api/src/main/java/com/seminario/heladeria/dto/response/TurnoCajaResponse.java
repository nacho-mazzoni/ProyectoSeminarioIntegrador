package com.seminario.heladeria.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A cash shift with its figures. {@code efectivoEsperado} is the live expectation while the shift is open
 * (fondo + cash sales - withdrawals) and the stored value once closed.
 */
public record TurnoCajaResponse(
        Long idTurno,
        boolean abierto,
        String abiertoPor,
        Instant fechaApertura,
        BigDecimal fondoInicial,
        String cerradoPor,
        Instant fechaCierre,
        long cantidadVentas,
        BigDecimal totalVentas,
        BigDecimal ventasEfectivo,
        BigDecimal ventasDebito,
        BigDecimal ventasCredito,
        BigDecimal ventasTransferencia,
        BigDecimal totalRetiros,
        List<Retiro> retiros,
        BigDecimal efectivoEsperado,
        BigDecimal efectivoContado,
        BigDecimal diferencia,
        String notas,
        long gustosPendientes) {

    public record Retiro(Long idRetiro, BigDecimal monto, String motivo, String usuario, Instant fecha) {}
}
