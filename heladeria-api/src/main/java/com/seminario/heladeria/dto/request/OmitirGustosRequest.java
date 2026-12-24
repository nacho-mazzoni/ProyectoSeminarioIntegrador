package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public class OmitirGustosRequest {

    @NotBlank(message = "Indicá el motivo")
    @Size(max = 300, message = "El motivo admite hasta 300 caracteres")
    private String motivo;

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
