package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Datos editables de un sabor. El stock NO se edita acá: cambia solo con movimientos. */
public class SaborRequest {

    @NotBlank(message = "El nombre es obligatorio")
    private String nombre;

    @NotNull(message = "Indicá los gramos por balde") @Positive(message = "Debe ser un valor positivo")
    private Integer gramosPorBalde;

    @NotNull(message = "Indicá el stock mínimo") @PositiveOrZero(message = "No puede ser negativo")
    private Integer stockMinimoGramos;

    @NotNull(message = "Indicá si está disponible")
    private Boolean disponible;

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public Integer getGramosPorBalde() { return gramosPorBalde; }
    public void setGramosPorBalde(Integer gramosPorBalde) { this.gramosPorBalde = gramosPorBalde; }

    public Integer getStockMinimoGramos() { return stockMinimoGramos; }
    public void setStockMinimoGramos(Integer stockMinimoGramos) { this.stockMinimoGramos = stockMinimoGramos; }

    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }
}
