package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class RegisterRequest {

    @Email(message = "El email no es válido") @NotBlank(message = "El email es obligatorio")
    @Size(max = 255, message = "El email admite hasta 255 caracteres")
    private String email;

    @NotBlank(message = "La contraseña es obligatoria")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$", message = "La contraseña debe tener al menos 8 caracteres, letras y números")
    @Size(max = 72, message = "La contraseña admite hasta 72 caracteres")
    private String password;

    @Size(max = 30, message = "El teléfono admite hasta 30 caracteres")
    private String telefono;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
}
