package com.seminario.heladeria.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * What the order panel shows about telling the customer: how to reach them and which alerts went out.
 *
 * @param telefonoWhatsapp customer's WhatsApp in E.164 (for the wa.me link); null when unknown
 * @param avisos customer alerts of the order (e-mail, push, WhatsApp), oldest first
 */
public record AvisosClienteResponse(
        String telefonoWhatsapp,
        boolean aceptaAvisosEmail,
        boolean aceptaWhatsapp,
        List<Aviso> avisos) {

    /**
     * @param operador e-mail of who sent a manual alert; null for automatic ones
     */
    public record Aviso(String canal, String tipo, String estado, Instant fecha, String operador) {}
}
