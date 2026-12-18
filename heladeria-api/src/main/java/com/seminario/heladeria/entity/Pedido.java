package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "pedido")
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pedido")
    private Long idPedido;

    @Column(name = "numero_seguimiento", nullable = false, unique = true, length = 40)
    private String numeroSeguimiento;

    @Column(nullable = false)
    private Instant fecha;

    @Column(name = "metodo_entrega", nullable = false, length = 50)
    private String metodoEntrega;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CanalVenta canal = CanalVenta.ONLINE;

    /** Null for counter sales to walk-in customers (canal MOSTRADOR). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_cliente")
    private Cliente cliente;

    /** Staff member who charged a counter sale; null for online orders. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_vendedor")
    private Usuario vendedor;

    /** Cash shift in which a counter sale was charged; null for online orders. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_turno")
    private TurnoCaja turno;

    /** Staff member who took an online order (turns its alert off everywhere); null until then. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_tomado_por")
    private Usuario tomadoPor;

    @Column(name = "tomado_en")
    private Instant tomadoEn;

    /** Whether it gets an invoice; new orders start PENDIENTE, older ones have none (null). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private FacturacionEstado facturacion = FacturacionEstado.PENDIENTE;

    /** Staff member who made the last invoicing decision, and when. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_facturacion_por")
    private Usuario facturacionPor;

    @Column(name = "facturacion_en")
    private Instant facturacionEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_direccion")
    private Direccion direccion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_promocion")
    private Promocion promocion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Pedido() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getIdPedido() { return idPedido; }
    public void setIdPedido(Long idPedido) { this.idPedido = idPedido; }

    public String getNumeroSeguimiento() { return numeroSeguimiento; }
    public void setNumeroSeguimiento(String numeroSeguimiento) { this.numeroSeguimiento = numeroSeguimiento; }

    public Instant getFecha() { return fecha; }
    public void setFecha(Instant fecha) { this.fecha = fecha; }

    public String getMetodoEntrega() { return metodoEntrega; }
    public void setMetodoEntrega(String metodoEntrega) { this.metodoEntrega = metodoEntrega; }

    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }

    public CanalVenta getCanal() { return canal; }
    public void setCanal(CanalVenta canal) { this.canal = canal; }

    public Cliente getCliente() { return cliente; }
    public void setCliente(Cliente cliente) { this.cliente = cliente; }

    public TurnoCaja getTurno() { return turno; }
    public void setTurno(TurnoCaja turno) { this.turno = turno; }

    public Usuario getVendedor() { return vendedor; }
    public void setVendedor(Usuario vendedor) { this.vendedor = vendedor; }

    public Usuario getTomadoPor() { return tomadoPor; }
    public void setTomadoPor(Usuario tomadoPor) { this.tomadoPor = tomadoPor; }

    public Instant getTomadoEn() { return tomadoEn; }
    public void setTomadoEn(Instant tomadoEn) { this.tomadoEn = tomadoEn; }

    public FacturacionEstado getFacturacion() { return facturacion; }
    public void setFacturacion(FacturacionEstado facturacion) { this.facturacion = facturacion; }

    public Usuario getFacturacionPor() { return facturacionPor; }
    public void setFacturacionPor(Usuario facturacionPor) { this.facturacionPor = facturacionPor; }

    public Instant getFacturacionEn() { return facturacionEn; }
    public void setFacturacionEn(Instant facturacionEn) { this.facturacionEn = facturacionEn; }

    /** Records an invoicing decision: what, who and when. */
    public void decidirFacturacion(FacturacionEstado estado, Usuario por, Instant en) {
        this.facturacion = estado;
        this.facturacionPor = por;
        this.facturacionEn = en;
    }

    /** True when the order belongs to the given customer (counter sales belong to nobody). */
    public boolean perteneceA(Long idUsuario) {
        return cliente != null && idUsuario != null && idUsuario.equals(cliente.getIdUsuario());
    }

    public Direccion getDireccion() { return direccion; }
    public void setDireccion(Direccion direccion) { this.direccion = direccion; }

    public Promocion getPromocion() { return promocion; }
    public void setPromocion(Promocion promocion) { this.promocion = promocion; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
