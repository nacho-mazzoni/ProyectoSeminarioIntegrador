package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ClienteRequest {

    @Email(message = "El email no es válido") @NotBlank(message = "El email es obligatorio")
    private String email;

    /** Phone as the customer types it; it is also the WhatsApp number (normalized to E.164). Empty clears it. */
    @Size(max = 30, message = "El teléfono es demasiado largo")
    private String telefono;

    /** Order updates by e-mail; null keeps the current value. */
    private Boolean aceptaAvisosEmail;

    /** Consent for automatic WhatsApp messages; null keeps the current value. */
    private Boolean aceptaWhatsapp;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public Boolean getAceptaAvisosEmail() { return aceptaAvisosEmail; }
    public void setAceptaAvisosEmail(Boolean aceptaAvisosEmail) { this.aceptaAvisosEmail = aceptaAvisosEmail; }

    public Boolean getAceptaWhatsapp() { return aceptaWhatsapp; }
    public void setAceptaWhatsapp(Boolean aceptaWhatsapp) { this.aceptaWhatsapp = aceptaWhatsapp; }
}
