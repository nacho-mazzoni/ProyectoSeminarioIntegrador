package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public class CambioEstadoRequest {

    @NotBlank(message = "El estado es obligatorio")
    private String estado;
    @Size(max = 500, message = "El motivo admite hasta 500 caracteres")
    private String motivo;

    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
