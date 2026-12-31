package com.seminario.heladeria.entity;

/**
 * Staff alerts: NUEVO (an online order is ready to be prepared), ESCALADO (nobody took it in
 * time) and CERRADO (somebody took it, or it moved on).
 * Customer alerts: ACEPTADO (taken or being prepared), LISTO (ready for pick-up), EN_CAMINO
 * (out for delivery) and CANCELADO (cancelled or rejected, with the reason).
 * Transfers of web orders: TRANSF_AVISADA (staff: the customer says it was sent), TRANSF_ESCALADA (staff: nobody
 * checked it in time), TRANSF_CERRADA (staff: checked) and TRANSF_NO_VISTA (customer: it is not in the account yet).
 */
public enum TipoNotificacion {
    NUEVO,
    ESCALADO,
    CERRADO,
    ACEPTADO,
    LISTO,
    EN_CAMINO,
    CANCELADO,
    TRANSF_AVISADA,
    TRANSF_ESCALADA,
    TRANSF_CERRADA,
    TRANSF_NO_VISTA;

    /** The customer alerts, in the order they can happen. */
    public static final java.util.List<TipoNotificacion> DEL_CLIENTE = java.util.List.of(TRANSF_NO_VISTA, ACEPTADO, LISTO, EN_CAMINO, CANCELADO);
}
