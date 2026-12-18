package com.seminario.heladeria.facturacion;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Prices already include VAT (21 %). The invoice splits them: net = total / 1.21 (rounded to
 * cents) and VAT = total - net, so both always add up to the total.
 */
public record ImportesIva(BigDecimal total, BigDecimal neto, BigDecimal iva) {

    public static final BigDecimal ALICUOTA = new BigDecimal("0.21");

    public static ImportesIva deTotal(BigDecimal total) {
        BigDecimal t = total.setScale(2, RoundingMode.HALF_UP);
        BigDecimal neto = t.divide(BigDecimal.ONE.add(ALICUOTA), 2, RoundingMode.HALF_UP);
        return new ImportesIva(t, neto, t.subtract(neto));
    }
}
