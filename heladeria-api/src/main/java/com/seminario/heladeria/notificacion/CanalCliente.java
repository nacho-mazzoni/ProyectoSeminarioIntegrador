package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.TipoNotificacion;

/**
 * A pluggable channel of {@link AvisoClienteService}: e-mail, Web Push and WhatsApp (Cloud API).
 * Implementations may throw: the service records the failure and the order is never affected.
 */
public interface CanalCliente {

    CanalNotificacion canal();

    /** False when the channel is not configured: it is skipped and nothing is recorded. */
    boolean activo();

    /** Whether this customer can be reached here (opted in, has a number, has a subscription...). */
    boolean aplica(AvisoClienteResponse aviso);

    /** Sends the alert. Returns the external message id, or null if there is none. */
    String enviar(AvisoClienteResponse aviso, TipoNotificacion tipo) throws Exception;
}
