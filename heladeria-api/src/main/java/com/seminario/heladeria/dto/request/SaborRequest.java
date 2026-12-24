package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Datos editables de un sabor. El stock NO se edita acá: cambia solo con movimientos. */
public class SaborRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre admite hasta 150 caracteres")
    private String nombre;

    @NotNull(message = "Indicá los gramos por balde") @Positive(message = "Debe ser un valor positivo")
    private Integer gramosPorBalde;

    @NotNull(message = "Indicá el stock mínimo") @PositiveOrZero(message = "No puede ser negativo")
    private Integer stockMinimoGramos;

    @NotNull(message = "Indicá si está disponible")
    private Boolean disponible;

    /** Apariencia en la tienda. Sin color, lo decide el nombre. */
    @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "El color debe tener el formato #RRGGBB")
    private String color;

    private boolean conChips;
    private boolean conVetas;
    private boolean conFruta;

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public Integer getGramosPorBalde() { return gramosPorBalde; }
    public void setGramosPorBalde(Integer gramosPorBalde) { this.gramosPorBalde = gramosPorBalde; }

    public Integer getStockMinimoGramos() { return stockMinimoGramos; }
    public void setStockMinimoGramos(Integer stockMinimoGramos) { this.stockMinimoGramos = stockMinimoGramos; }

    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public boolean isConChips() { return conChips; }
    public void setConChips(boolean conChips) { this.conChips = conChips; }

    public boolean isConVetas() { return conVetas; }
    public void setConVetas(boolean conVetas) { this.conVetas = conVetas; }

    public boolean isConFruta() { return conFruta; }
    public void setConFruta(boolean conFruta) { this.conFruta = conFruta; }
}
