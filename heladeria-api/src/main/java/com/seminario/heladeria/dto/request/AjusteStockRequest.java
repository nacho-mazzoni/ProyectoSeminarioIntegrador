package com.seminario.heladeria.dto.request;

import com.seminario.heladeria.entity.TipoMovimiento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Ajuste o merma de un sabor, en gramos.
 * <ul>
 *   <li>{@code AJUSTE}: {@code gramos} con signo (positivo suma, negativo resta).</li>
 *   <li>{@code MERMA}: {@code gramos} es la cantidad perdida, positiva; siempre resta.</li>
 * </ul>
 * El motivo es obligatorio en los dos casos.
 */
public record AjusteStockRequest(
        @NotNull(message = "Indicá el tipo (AJUSTE o MERMA)") TipoMovimiento tipo,
        @NotNull(message = "Indicá la cantidad en gramos") Integer gramos,
        @NotBlank(message = "El motivo es obligatorio") String motivo) {
}
