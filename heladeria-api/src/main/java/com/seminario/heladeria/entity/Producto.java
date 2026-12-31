package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** Only changed columns are written: editing the name or price never overwrites the stock a sale just took. */
@Entity
@DynamicUpdate
@Table(name = "producto")
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Long idProducto;

    @Column(nullable = false, length = 150)
    private String nombre;

    @Column(name = "stock_envases", nullable = false)
    private Integer stockEnvases = 0;

    @Column(name = "precio_base", nullable = false, precision = 10, scale = 2)
    private BigDecimal precioBase;

    @Column(name = "max_sabores", nullable = false)
    private Integer maxSabores = 0;

    @Column(name = "max_bochas")
    private Integer maxBochas;

    @Column(name = "precio_por_bocha", precision = 10, scale = 2)
    private BigDecimal precioPorBocha;

    /** Potes: gramos de helado por unidad, repartidos entre los sabores elegidos. NULL = no consume sabores por peso. */
    @Column(name = "gramos_por_unidad")
    private Integer gramosPorUnidad;

    /** Cucuruchos y vasitos: gramos que descuenta cada bocha de su sabor. */
    @Column(name = "gramos_por_bocha")
    private Integer gramosPorBocha;

    @Column(nullable = false)
    private Boolean activo = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_categoria", nullable = false)
    private Categoria categoria;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "producto_sabor",
        joinColumns = @JoinColumn(name = "id_producto"),
        inverseJoinColumns = @JoinColumn(name = "id_sabor")
    )
    private Set<Sabor> sabores = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Producto() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getIdProducto() { return idProducto; }
    public void setIdProducto(Long idProducto) { this.idProducto = idProducto; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public Integer getStockEnvases() { return stockEnvases; }
    public void setStockEnvases(Integer stockEnvases) { this.stockEnvases = stockEnvases; }

    public BigDecimal getPrecioBase() { return precioBase; }
    public void setPrecioBase(BigDecimal precioBase) { this.precioBase = precioBase; }

    public Integer getMaxSabores() { return maxSabores; }
    public void setMaxSabores(Integer maxSabores) { this.maxSabores = maxSabores; }
    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }

    public Integer getMaxBochas() { return maxBochas; }
    public void setMaxBochas(Integer maxBochas) { this.maxBochas = maxBochas; }

    public BigDecimal getPrecioPorBocha() { return precioPorBocha; }
    public void setPrecioPorBocha(BigDecimal precioPorBocha) { this.precioPorBocha = precioPorBocha; }

    public Integer getGramosPorUnidad() { return gramosPorUnidad; }
    public void setGramosPorUnidad(Integer gramosPorUnidad) { this.gramosPorUnidad = gramosPorUnidad; }

    public Integer getGramosPorBocha() { return gramosPorBocha; }
    public void setGramosPorBocha(Integer gramosPorBocha) { this.gramosPorBocha = gramosPorBocha; }

    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }

    public Set<Sabor> getSabores() { return sabores; }
    public void setSabores(Set<Sabor> sabores) { this.sabores = sabores; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
