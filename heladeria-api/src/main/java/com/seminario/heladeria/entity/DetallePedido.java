package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "detalle_pedido")
public class DetallePedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    private Long idDetalle;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unit_hist", nullable = false, precision = 10, scale = 2)
    private BigDecimal precioUnitHist;

    /** Scoops sold in this line (cones and cups); null for the rest of the products. */
    @Column(name = "cantidad_bochas")
    private Integer cantidadBochas;

    @Enumerated(EnumType.STRING)
    @Column(name = "gustos_estado", nullable = false, length = 12)
    private GustosEstado gustosEstado = GustosEstado.NO_APLICA;

    /** Why the flavours were skipped (OMITIDO). */
    @Column(name = "gustos_nota")
    private String gustosNota;

    @Column(name = "gustos_fecha")
    private Instant gustosFecha;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_producto")
    private Producto producto;

    /** Set when the line is an add-on sold on its own, with its own quantity; then there is no product. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_adicional")
    private Adicional adicional;

    @OneToMany(mappedBy = "detallePedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<DetallePedidoSabor> sabores = new HashSet<>();

    @OneToMany(mappedBy = "detallePedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<DetallePedidoAdicional> adicionales = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public DetallePedido() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
    }

    public Long getIdDetalle() { return idDetalle; }
    public void setIdDetalle(Long idDetalle) { this.idDetalle = idDetalle; }

    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

    public BigDecimal getPrecioUnitHist() { return precioUnitHist; }
    public void setPrecioUnitHist(BigDecimal precioUnitHist) { this.precioUnitHist = precioUnitHist; }

    public Integer getCantidadBochas() { return cantidadBochas; }
    public void setCantidadBochas(Integer cantidadBochas) { this.cantidadBochas = cantidadBochas; }

    public GustosEstado getGustosEstado() { return gustosEstado; }
    public void setGustosEstado(GustosEstado gustosEstado) { this.gustosEstado = gustosEstado; }

    public String getGustosNota() { return gustosNota; }
    public Instant getGustosFecha() { return gustosFecha; }

    public Pedido getPedido() { return pedido; }
    public void setPedido(Pedido pedido) { this.pedido = pedido; }

    public Producto getProducto() { return producto; }
    public void setProducto(Producto producto) { this.producto = producto; }

    public Set<DetallePedidoSabor> getSabores() { return sabores; }
    public void setSabores(Set<DetallePedidoSabor> sabores) { this.sabores = sabores; }

    public Adicional getAdicional() { return adicional; }
    public void setAdicional(Adicional adicional) { this.adicional = adicional; }

    /** What the line sells: the name of its product or of its add-on. */
    public String getNombre() { return producto != null ? producto.getNombre() : adicional.getNombre(); }

    public Set<DetallePedidoAdicional> getAdicionales() { return adicionales; }
    public void setAdicionales(Set<DetallePedidoAdicional> adicionales) { this.adicionales = adicionales; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
