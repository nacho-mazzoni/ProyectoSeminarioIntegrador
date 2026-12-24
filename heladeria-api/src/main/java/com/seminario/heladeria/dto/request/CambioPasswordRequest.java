package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CambioPasswordRequest {

    @NotBlank(message = "La contraseña actual es obligatoria")
    @Size(max = 200, message = "La contraseña admite hasta 200 caracteres")
    private String passwordActual;

    @NotBlank(message = "La nueva contraseña es obligatoria") @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$", message = "La nueva contraseña debe tener al menos 8 caracteres, letras y números")
    private String passwordNueva;

    public String getPasswordActual() { return passwordActual; }
    public void setPasswordActual(String passwordActual) { this.passwordActual = passwordActual; }

    public String getPasswordNueva() { return passwordNueva; }
    public void setPasswordNueva(String passwordNueva) { this.passwordNueva = passwordNueva; }
}
