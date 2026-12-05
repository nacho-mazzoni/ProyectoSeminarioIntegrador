package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "sabor")
public class Sabor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_sabor")
    private Long idSabor;

    @Column(nullable = false, length = 150)
    private String nombre;

    /** Stock en gramos. Solo cambia a traves de StockService / StockSaborService (con movimiento). */
    @Column(name = "stock_gramos", nullable = false)
    private Integer stockGramos = 0;

    @Column(name = "gramos_por_balde", nullable = false)
    private Integer gramosPorBalde = 5000;

    @Column(name = "stock_minimo_gramos", nullable = false)
    private Integer stockMinimoGramos = 0;

    @Column(nullable = false)
    private Boolean disponible = true;

    /** true si el sistema lo marco como no disponible por quedarse sin stock. */
    @Column(name = "agotado_auto", nullable = false)
    private Boolean agotadoAuto = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Sabor() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getIdSabor() { return idSabor; }
    public void setIdSabor(Long idSabor) { this.idSabor = idSabor; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public Integer getStockGramos() { return stockGramos; }
    public void setStockGramos(Integer stockGramos) { this.stockGramos = stockGramos; }

    public Integer getGramosPorBalde() { return gramosPorBalde; }
    public void setGramosPorBalde(Integer gramosPorBalde) { this.gramosPorBalde = gramosPorBalde; }

    public Integer getStockMinimoGramos() { return stockMinimoGramos; }
    public void setStockMinimoGramos(Integer stockMinimoGramos) { this.stockMinimoGramos = stockMinimoGramos; }

    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }

    public Boolean getAgotadoAuto() { return agotadoAuto; }
    public void setAgotadoAuto(Boolean agotadoAuto) { this.agotadoAuto = agotadoAuto; }

    public boolean isBajoMinimo() {
        return stockMinimoGramos > 0 && stockGramos < stockMinimoGramos;
    }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
