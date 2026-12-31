package com.seminario.heladeria.service;

import com.seminario.heladeria.config.ZonaHoraria;
import com.seminario.heladeria.entity.TurnoCaja;
import com.seminario.heladeria.repository.TurnoCajaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * The business day: it starts when the till opens and ends when it closes, even after midnight. A day takes the date
 * (in Argentina) its shift was opened, and several shifts opened on one date are one day. What is recorded after the
 * close (an order handed over late) stays in the day that just ended. Before the very first shift, calendar days.
 * <p>{@code PedidoRepository.DIA_DE_ENTREGA} and {@code DIA_DEL_PEDIDO} apply the same rule in SQL.
 */
@Service
public class DiaDeCaja {

    /** Later than any order: the current day has no end yet. */
    private static final Instant SIN_FIN = Instant.parse("9999-01-01T00:00:00Z");

    private final TurnoCajaRepository turnoRepository;

    public DiaDeCaja(TurnoCajaRepository turnoRepository) {
        this.turnoRepository = turnoRepository;
    }

    /** Both ends included. {@code apertura}: first shift of the period; {@code cierre}: null while the till is open. */
    public record Periodo(Instant desde, Instant hasta, Instant apertura, Instant cierre) {}

    /** The day of the last shift opened: at 1 AM with the till still open it is yesterday's date. */
    @Transactional(readOnly = true)
    public LocalDate actual() {
        return turnoRepository.findFirstByOrderByFechaAperturaDesc()
                .map(t -> fecha(t.getFechaApertura()))
                .orElseGet(() -> LocalDate.now(ZonaHoraria.ARGENTINA));
    }

    /** From when things belong to {@code dia} or a later day. */
    @Transactional(readOnly = true)
    public Instant inicio(LocalDate dia) {
        Instant medianoche = dia.atStartOfDay(ZonaHoraria.ARGENTINA).toInstant();
        if (!turnoRepository.existsByFechaAperturaBefore(medianoche)) {
            return medianoche;
        }
        return turnoRepository.findFirstByFechaAperturaGreaterThanEqualOrderByFechaAperturaAsc(medianoche)
                .map(TurnoCaja::getFechaApertura).orElse(SIN_FIN);
    }

    /** Whole business days, both included. */
    @Transactional(readOnly = true)
    public Periodo periodo(LocalDate desde, LocalDate hasta) {
        Instant inicio = inicio(desde);
        Instant siguiente = inicio(hasta.plusDays(1));
        List<TurnoCaja> turnos = turnoRepository.findEntre(inicio, siguiente); // newest first
        return new Periodo(inicio, siguiente.minusNanos(1_000),
                turnos.isEmpty() ? null : turnos.getLast().getFechaApertura(),
                turnos.isEmpty() ? null : turnos.getFirst().getFechaCierre());
    }

    public static LocalDate fecha(Instant instante) {
        return LocalDate.ofInstant(instante, ZonaHoraria.ARGENTINA);
    }
}
