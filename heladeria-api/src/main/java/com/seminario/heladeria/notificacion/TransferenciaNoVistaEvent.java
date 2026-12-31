package com.seminario.heladeria.notificacion;

/** A staff member looked for the transfer and it was not in the account yet: the customer has to know. */
public record TransferenciaNoVistaEvent(Long idPedido) {}
