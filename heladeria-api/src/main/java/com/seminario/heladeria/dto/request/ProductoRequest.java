package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.Set;

public class ProductoRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre admite hasta 150 caracteres")
    private String nombre;

    /** Required to create. When editing, null leaves the stock alone (sales keep moving it meanwhile). */
    @PositiveOrZero(message = "No puede ser negativo")
    private Integer stockEnvases;

    /** When editing the stock: the one the person was looking at. If it changed since, nothing is saved. */
    @PositiveOrZero(message = "No puede ser negativo")
    private Integer stockEnvasesAnterior;

    @NotNull(message = "El precio es obligatorio") @Positive(message = "Debe ser un valor positivo")
    @Digits(integer = 8, fraction = 2, message = "Precio inválido")
    private BigDecimal precioBase;

    @NotNull(message = "El límite de sabores es obligatorio") @PositiveOrZero(message = "No puede ser negativo")
    private Integer maxSabores;

    private Integer maxBochas;

    @PositiveOrZero(message = "No puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "Precio inválido")
    private BigDecimal precioPorBocha;

    @Positive(message = "Debe ser un valor positivo")
    private Integer gramosPorUnidad;

    @Positive(message = "Debe ser un valor positivo")
    private Integer gramosPorBocha;

    @NotNull(message = "Seleccioná una categoría")
    private Long idCategoria;

    private Set<Long> idsSabor;

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public Integer getStockEnvases() { return stockEnvases; }
    public void setStockEnvases(Integer stockEnvases) { this.stockEnvases = stockEnvases; }

    public Integer getStockEnvasesAnterior() { return stockEnvasesAnterior; }
    public void setStockEnvasesAnterior(Integer stockEnvasesAnterior) { this.stockEnvasesAnterior = stockEnvasesAnterior; }

    public BigDecimal getPrecioBase() { return precioBase; }
    public void setPrecioBase(BigDecimal precioBase) { this.precioBase = precioBase; }

    public Integer getMaxSabores() { return maxSabores; }
    public void setMaxSabores(Integer maxSabores) { this.maxSabores = maxSabores; }

    public Integer getMaxBochas() { return maxBochas; }
    public void setMaxBochas(Integer maxBochas) { this.maxBochas = maxBochas; }

    public BigDecimal getPrecioPorBocha() { return precioPorBocha; }
    public void setPrecioPorBocha(BigDecimal precioPorBocha) { this.precioPorBocha = precioPorBocha; }

    public Integer getGramosPorUnidad() { return gramosPorUnidad; }
    public void setGramosPorUnidad(Integer gramosPorUnidad) { this.gramosPorUnidad = gramosPorUnidad; }

    public Integer getGramosPorBocha() { return gramosPorBocha; }
    public void setGramosPorBocha(Integer gramosPorBocha) { this.gramosPorBocha = gramosPorBocha; }

    public Long getIdCategoria() { return idCategoria; }
    public void setIdCategoria(Long idCategoria) { this.idCategoria = idCategoria; }

    public Set<Long> getIdsSabor() { return idsSabor; }
    public void setIdsSabor(Set<Long> idsSabor) { this.idsSabor = idsSabor; }
}
