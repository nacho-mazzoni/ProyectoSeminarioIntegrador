package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotBlank;

public class OmitirGustosRequest {

    @NotBlank(message = "Indicá el motivo")
    private String motivo;

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
