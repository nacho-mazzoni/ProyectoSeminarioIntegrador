package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;

import java.time.Instant;

/**
 * Published on every order state change (see {@code EstadoPedidoRegistro}). Listeners run after
 * the commit, so an order whose transaction failed never triggers an alert.
 *
 * @param anterior previous state, null when the order was just created
 * @param idOperador staff member who made the change; null for the customer or the system
 */
public record PedidoEstadoCambiadoEvent(
        Long idPedido,
        CanalVenta canal,
        EstadoPedido anterior,
        EstadoPedido nuevo,
        Long idOperador,
        String operador,
        Instant fecha) {
}
