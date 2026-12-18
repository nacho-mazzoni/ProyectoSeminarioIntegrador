package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Admin correction or manual entry of a work period. {@code salida} null leaves it open. */
public record JornadaRequest(
        Long idUsuario,
        @NotNull(message = "Indicá la hora de entrada") Instant entrada,
        Instant salida,
        @NotBlank(message = "El motivo es obligatorio") @Size(max = 300, message = "El motivo admite hasta 300 caracteres") String motivo) {
}
