package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/** Flavours served for one counter-sale line: each flavour with its scoops (or shares of the pot). */
public class RegistroGustosRequest {

    @NotEmpty(message = "Elegí al menos un gusto") @Valid
    @Size(max = 100, message = "Demasiados gustos")
    private List<Gusto> gustos;

    public List<Gusto> getGustos() { return gustos; }
    public void setGustos(List<Gusto> gustos) { this.gustos = gustos; }

    public static class Gusto {
        @NotNull(message = "El sabor es obligatorio")
        private Long idSabor;

        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser positiva")
        @Max(value = 10000, message = "Cantidad demasiado grande")
        private Integer bochas;

        public Long getIdSabor() { return idSabor; }
        public void setIdSabor(Long idSabor) { this.idSabor = idSabor; }

        public Integer getBochas() { return bochas; }
        public void setBochas(Integer bochas) { this.bochas = bochas; }
    }
}
