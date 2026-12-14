package com.seminario.heladeria.entity;

/**
 * Where an order alert goes.
 * Staff: the back-office screens (SSE) and the Telegram group.
 * Customer: e-mail, Web Push, WhatsApp through the Cloud API (automatic, needs consent) and
 * WHATSAPP_MANUAL (a staff member sends it from the panel with a wa.me link; only recorded).
 */
public enum CanalNotificacion {
    PANTALLA,
    TELEGRAM,
    WHATSAPP,
    EMAIL,
    PUSH,
    WHATSAPP_MANUAL
}
