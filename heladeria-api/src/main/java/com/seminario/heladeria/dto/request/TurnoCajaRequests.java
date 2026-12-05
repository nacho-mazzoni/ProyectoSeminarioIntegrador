package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Request bodies of the cash shift endpoints. Every amount is typed by the person: the server never fills it in. */
public final class TurnoCajaRequests {

    private TurnoCajaRequests() {}

    public record Apertura(
            @NotNull(message = "Ingresá el efectivo que hay en caja")
            @DecimalMin(value = "0.00", message = "El efectivo inicial no puede ser negativo") BigDecimal fondoInicial) {}

    public record Retiro(
            @NotNull(message = "Ingresá el monto a retirar")
            @DecimalMin(value = "0.01", message = "El monto a retirar debe ser mayor a cero") BigDecimal monto,
            @NotBlank(message = "Indicá el motivo del retiro")
            @Size(max = 200, message = "El motivo es demasiado largo") String motivo) {}

    public record Cierre(
            @NotNull(message = "Ingresá el efectivo contado")
            @DecimalMin(value = "0.00", message = "El efectivo contado no puede ser negativo") BigDecimal efectivoContado,
            @Size(max = 500, message = "Las notas son demasiado largas") String notas) {}
}
