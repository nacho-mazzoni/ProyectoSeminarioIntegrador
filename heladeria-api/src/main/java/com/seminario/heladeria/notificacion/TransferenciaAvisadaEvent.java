package com.seminario.heladeria.notificacion;

/** The customer says the transfer of a web order was sent: somebody has to look for it in the account. */
public record TransferenciaAvisadaEvent(Long idPedido) {}
