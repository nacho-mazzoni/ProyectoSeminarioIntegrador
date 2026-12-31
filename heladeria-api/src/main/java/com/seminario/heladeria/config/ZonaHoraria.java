package com.seminario.heladeria.config;

import java.time.ZoneId;

/** The shop's time zone: a business day goes from 00:00 to 24:00 in Buenos Aires, wherever the server runs. */
public final class ZonaHoraria {

    public static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private ZonaHoraria() {}
}
