package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "pago")
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Long idPago;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Column(name = "fecha_pago", nullable = false)
    private Instant fechaPago;

    @Column(name = "metodo_pago", nullable = false, length = 50)
    private String metodoPago;

    @Column(name = "estado_pago", nullable = false, length = 50)
    private String estadoPago = "pendiente";

    @Column(name = "init_point", length = 500)
    private String initPoint;

    /** Amount handed over at the counter (to compute change); null for online payments. */
    @Column(name = "monto_recibido", precision = 10, scale = 2)
    private BigDecimal montoRecibido;

    /** The customer says the transfer was sent and nobody checked it yet; null once the shop did not find it. */
    @Column(name = "transferencia_avisada_en")
    private Instant transferenciaAvisadaEn;

    /** The shop looked for the transfer and it was not there; null again when the customer insists. */
    @Column(name = "transferencia_no_vista_en")
    private Instant transferenciaNoVistaEn;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_pedido", nullable = false, unique = true)
    private Pedido pedido;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Pago() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getIdPago() { return idPago; }
    public void setIdPago(Long idPago) { this.idPago = idPago; }

    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }

    public Instant getFechaPago() { return fechaPago; }
    public void setFechaPago(Instant fechaPago) { this.fechaPago = fechaPago; }

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public String getEstadoPago() { return estadoPago; }
    public void setEstadoPago(String estadoPago) { this.estadoPago = estadoPago; }

    public String getInitPoint() { return initPoint; }
    public void setInitPoint(String initPoint) { this.initPoint = initPoint; }

    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public void setMontoRecibido(BigDecimal montoRecibido) { this.montoRecibido = montoRecibido; }

    public Instant getTransferenciaAvisadaEn() { return transferenciaAvisadaEn; }
    public void setTransferenciaAvisadaEn(Instant transferenciaAvisadaEn) { this.transferenciaAvisadaEn = transferenciaAvisadaEn; }

    public Instant getTransferenciaNoVistaEn() { return transferenciaNoVistaEn; }
    public void setTransferenciaNoVistaEn(Instant transferenciaNoVistaEn) { this.transferenciaNoVistaEn = transferenciaNoVistaEn; }

    /** Whether somebody has to look for the transfer in the account now. */
    public boolean transferenciaPorRevisar() {
        return transferenciaAvisadaEn != null && "transferencia".equals(metodoPago) && "pendiente".equals(estadoPago);
    }

    public Pedido getPedido() { return pedido; }
    public void setPedido(Pedido pedido) { this.pedido = pedido; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
