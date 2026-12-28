package com.seminario.heladeria.dto.response;

import java.time.Instant;

/** Public: it never says who changed it. {@code desde} is null until it opens for the first time. */
public record TiendaOnlineResponse(boolean abierta, Instant desde) {}
