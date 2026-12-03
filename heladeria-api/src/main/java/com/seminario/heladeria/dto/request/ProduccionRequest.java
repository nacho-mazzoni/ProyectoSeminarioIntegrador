package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** Carga de producción: baldes (admite decimales, ej. 1,5) que entran al stock de un sabor. */
public record ProduccionRequest(
        @NotNull(message = "Indicá cuántos baldes se produjeron")
        @DecimalMin(value = "0.01", message = "Debe ser mayor a cero")
        @DecimalMax(value = "1000", message = "Cantidad demasiado grande")
        BigDecimal baldes,
        String motivo) {
}
