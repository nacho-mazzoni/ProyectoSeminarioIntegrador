package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotBlank;

/** The customer alert a staff member just sent by WhatsApp from the panel (ACEPTADO, LISTO, EN_CAMINO, CANCELADO). */
public class AvisoWhatsappRequest {

    @NotBlank(message = "Indicá qué aviso se mandó")
    private String tipo;

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
}
