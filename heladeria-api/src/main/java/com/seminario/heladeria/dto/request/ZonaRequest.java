package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public class ZonaRequest {

    @NotBlank(message = "El nombre de la zona es obligatorio")
    @Size(max = 100, message = "El nombre admite hasta 100 caracteres")
    private String nombreZona;

    @NotNull(message = "El costo de envío es obligatorio")
    @PositiveOrZero(message = "El costo no puede ser negativo") @Digits(integer = 8, fraction = 2, message = "Costo inválido")
    private BigDecimal costoEnvio;

    public String getNombreZona() { return nombreZona; }
    public void setNombreZona(String nombreZona) { this.nombreZona = nombreZona; }

    public BigDecimal getCostoEnvio() { return costoEnvio; }
    public void setCostoEnvio(BigDecimal costoEnvio) { this.costoEnvio = costoEnvio; }
}
