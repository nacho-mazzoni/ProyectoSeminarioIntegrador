package com.seminario.heladeria.notificacion;

import java.time.Instant;

/** A staff member took an online order (web or Telegram): its alert goes off everywhere. */
public record PedidoTomadoEvent(Long idPedido, Long idUsuario, String tomadoPor, Instant fecha) {
}
