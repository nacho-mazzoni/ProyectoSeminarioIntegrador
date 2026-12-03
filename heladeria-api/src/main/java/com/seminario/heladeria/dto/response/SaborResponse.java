package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.Sabor;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class SaborResponse {

    private Long idSabor;
    private String nombre;
    private Integer stockGramos;
    private Integer gramosPorBalde;
    private Integer stockMinimoGramos;
    /** stockGramos / gramosPorBalde, con 2 decimales. */
    private BigDecimal stockBaldes;
    private Boolean bajoMinimo;
    private Boolean disponible;
    private Boolean agotadoAuto;

    public SaborResponse() {}

    public static SaborResponse from(Sabor s) {
        SaborResponse r = new SaborResponse();
        r.idSabor = s.getIdSabor();
        r.nombre = s.getNombre();
        r.stockGramos = s.getStockGramos();
        r.gramosPorBalde = s.getGramosPorBalde();
        r.stockMinimoGramos = s.getStockMinimoGramos();
        r.stockBaldes = BigDecimal.valueOf(s.getStockGramos())
                .divide(BigDecimal.valueOf(s.getGramosPorBalde()), 2, RoundingMode.HALF_UP);
        r.bajoMinimo = s.isBajoMinimo();
        r.disponible = s.getDisponible();
        r.agotadoAuto = s.getAgotadoAuto();
        return r;
    }

    public Long getIdSabor() { return idSabor; }
    public String getNombre() { return nombre; }
    public Integer getStockGramos() { return stockGramos; }
    public Integer getGramosPorBalde() { return gramosPorBalde; }
    public Integer getStockMinimoGramos() { return stockMinimoGramos; }
    public BigDecimal getStockBaldes() { return stockBaldes; }
    public Boolean getBajoMinimo() { return bajoMinimo; }
    public Boolean getDisponible() { return disponible; }
    public Boolean getAgotadoAuto() { return agotadoAuto; }
}
