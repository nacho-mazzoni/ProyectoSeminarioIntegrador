package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.Jornada;

import java.time.Duration;
import java.time.Instant;

/**
 * A work period. {@code minutos} counts an open one until now. {@code aRevisar}: lasting (or open for) more than the
 * review limit (someone probably forgot to clock out), so an admin should look at it.
 */
public record JornadaResponse(
        Long idJornada,
        Long idUsuario,
        String usuario,
        String rol,
        Instant entrada,
        Instant salida,
        boolean abierta,
        long minutos,
        boolean aRevisar,
        boolean manual,
        String editadaPor,
        Instant editadaEn,
        String motivoEdicion,
        Instant entradaOriginal,
        Instant salidaOriginal) {

    public static JornadaResponse from(Jornada j, Instant ahora, Duration limiteRevision) {
        Duration duracion = j.duracion(ahora);
        return new JornadaResponse(
                j.getIdJornada(),
                j.getUsuario().getIdUsuario(),
                j.getUsuario().getEmail(),
                j.getUsuario().getRol() != null ? j.getUsuario().getRol().getNombreRol() : null,
                j.getEntrada(),
                j.getSalida(),
                j.estaAbierta(),
                duracion.toMinutes(),
                duracion.compareTo(limiteRevision) > 0,
                j.isManual(),
                j.getEditadaPor() != null ? j.getEditadaPor().getEmail() : null,
                j.getEditadaEn(),
                j.getMotivoEdicion(),
                j.getEntradaOriginal(),
                j.getSalidaOriginal());
    }
}
