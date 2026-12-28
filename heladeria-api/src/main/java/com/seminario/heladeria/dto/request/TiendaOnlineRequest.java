package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotNull;

public record TiendaOnlineRequest(@NotNull(message = "Indicá si la tienda queda abierta o cerrada") Boolean abierta) {}
