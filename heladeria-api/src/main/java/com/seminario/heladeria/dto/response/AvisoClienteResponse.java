package com.seminario.heladeria.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * What the customer alerts (e-mail, push, WhatsApp) need about an online order and its customer.
 *
 * @param estado current state (EN_PREPARACION, LISTO_PARA_RETIRO, CANCELADO...)
 * @param motivo reason of a cancellation or rejection; null otherwise
 * @param telefonoWhatsapp customer's WhatsApp in E.164; null when unknown
 */
public record AvisoClienteResponse(
        Long idPedido,
        String numeroSeguimiento,
        Instant fecha,
        String metodoEntrega,
        String zona,
        String direccion,
        List<String> items,
        BigDecimal total,
        String metodoPago,
        String estado,
        String motivo,
        Long idCliente,
        String email,
        String telefonoWhatsapp,
        boolean aceptaAvisosEmail,
        boolean aceptaWhatsapp) {

    public boolean esDelivery() {
        return "delivery".equalsIgnoreCase(metodoEntrega);
    }

    /** "#123": the short number people at the shop use. */
    public String etiqueta() {
        return "#" + idPedido;
    }
}
