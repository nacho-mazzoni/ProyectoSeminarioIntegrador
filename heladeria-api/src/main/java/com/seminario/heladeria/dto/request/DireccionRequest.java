package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class DireccionRequest {

    @NotBlank(message = "La calle es obligatoria")
    @Size(max = 200, message = "La calle admite hasta 200 caracteres")
    private String calle;

    @NotBlank(message = "El número es obligatorio")
    @Size(max = 20, message = "El número admite hasta 20 caracteres")
    private String numero;

    @NotBlank(message = "La ciudad es obligatoria")
    @Size(max = 100, message = "La ciudad admite hasta 100 caracteres")
    private String ciudad;

    @Size(max = 300, message = "La referencia admite hasta 300 caracteres")
    private String referencia;

    @NotNull(message = "Seleccioná una zona de envío")
    private Long idZona;

    public String getCalle() { return calle; }
    public void setCalle(String calle) { this.calle = calle; }

    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }

    public String getCiudad() { return ciudad; }
    public void setCiudad(String ciudad) { this.ciudad = ciudad; }

    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }

    public Long getIdZona() { return idZona; }
    public void setIdZona(Long idZona) { this.idZona = idZona; }
}
