package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.NotificacionEnviada;

/**
 * A pluggable alert channel of {@link NotificacionService} (screens, Telegram and, later, WhatsApp).
 * Implementations may throw: the service records the failure and the order is never affected.
 */
public interface CanalAviso {

    CanalNotificacion canal();

    /** False when the channel is not configured: it is skipped and nothing is recorded. */
    boolean activo();

    /** Sends the "new order" alert. Returns the external message id, or null if there is none. */
    String pedidoNuevo(AvisoPedidoResponse aviso) throws Exception;

    /**
     * The order was taken or moved on: turn the alert off.
     *
     * @param nuevo the "new order" record of this channel (with the external message id)
     */
    void avisoCerrado(AvisoPedidoResponse aviso, NotificacionEnviada nuevo) throws Exception;
}
