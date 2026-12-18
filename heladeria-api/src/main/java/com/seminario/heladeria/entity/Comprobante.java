package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** An electronic receipt of an order (invoice or credit note), issued with ARCA. See V16. */
@Entity
@Table(name = "comprobante")
public class Comprobante {

    /** ARCA document types of the customer. */
    public static final int DOC_CUIT = 80;
    public static final int DOC_DNI = 96;
    public static final int DOC_SIN_IDENTIFICAR = 99;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_comprobante")
    private Long idComprobante;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido")
    private Pedido pedido;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoComprobante tipo;

    @Column(name = "cbte_tipo", nullable = false)
    private int cbteTipo;

    @Column(name = "punto_venta", nullable = false)
    private int puntoVenta;

    private Long numero;

    /** Date of the receipt (the day it was issued). */
    private LocalDate fecha;

    @Column(nullable = false, length = 15)
    private String ambiente;

    @Column(name = "importe_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal importeTotal;

    @Column(name = "importe_neto", nullable = false, precision = 12, scale = 2)
    private BigDecimal importeNeto;

    @Column(name = "importe_iva", nullable = false, precision = 12, scale = 2)
    private BigDecimal importeIva;

    @Column(name = "doc_tipo", nullable = false)
    private int docTipo = DOC_SIN_IDENTIFICAR;

    @Column(name = "doc_nro", nullable = false)
    private long docNro;

    @Column(name = "condicion_iva_receptor", nullable = false)
    private int condicionIvaReceptor = CondicionIvaReceptor.CONSUMIDOR_FINAL.getCodigo();

    @Column(name = "receptor_nombre", length = 150)
    private String receptorNombre;

    @Column(length = 14)
    private String cae;

    @Column(name = "cae_vencimiento")
    private LocalDate caeVencimiento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ComprobanteEstado estado = ComprobanteEstado.PENDIENTE;

    @Column(nullable = false)
    private int intentos;

    @Column(name = "proximo_intento", nullable = false)
    private Instant proximoIntento = Instant.now();

    @Column(name = "ultimo_error", length = 1000)
    private String ultimoError;

    @Column(length = 1000)
    private String observaciones;

    /** The invoice a credit note cancels. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_comprobante_asociado")
    private Comprobante asociado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_solicitado_por")
    private Usuario solicitadoPor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public void setTipo(TipoComprobante tipo) {
        this.tipo = tipo;
        this.cbteTipo = tipo.getCodigo();
    }

    /** "0003-00000123" (empty until it has a number). */
    public String numeroFormateado() {
        return numero == null ? "" : String.format("%04d-%08d", puntoVenta, numero);
    }

    /** Text shown to the staff, at most 1000 characters (the column size). */
    public void setUltimoError(String error) {
        this.ultimoError = error == null ? null : (error.length() > 1000 ? error.substring(0, 1000) : error);
    }

    public void setObservaciones(String obs) {
        this.observaciones = obs == null ? null : (obs.length() > 1000 ? obs.substring(0, 1000) : obs);
    }

    public Long getIdComprobante() { return idComprobante; }
    public void setIdComprobante(Long idComprobante) { this.idComprobante = idComprobante; }
    public Pedido getPedido() { return pedido; }
    public void setPedido(Pedido pedido) { this.pedido = pedido; }
    public TipoComprobante getTipo() { return tipo; }
    public int getCbteTipo() { return cbteTipo; }
    public int getPuntoVenta() { return puntoVenta; }
    public void setPuntoVenta(int puntoVenta) { this.puntoVenta = puntoVenta; }
    public Long getNumero() { return numero; }
    public void setNumero(Long numero) { this.numero = numero; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public String getAmbiente() { return ambiente; }
    public void setAmbiente(String ambiente) { this.ambiente = ambiente; }
    public BigDecimal getImporteTotal() { return importeTotal; }
    public void setImporteTotal(BigDecimal importeTotal) { this.importeTotal = importeTotal; }
    public BigDecimal getImporteNeto() { return importeNeto; }
    public void setImporteNeto(BigDecimal importeNeto) { this.importeNeto = importeNeto; }
    public BigDecimal getImporteIva() { return importeIva; }
    public void setImporteIva(BigDecimal importeIva) { this.importeIva = importeIva; }
    public int getDocTipo() { return docTipo; }
    public void setDocTipo(int docTipo) { this.docTipo = docTipo; }
    public long getDocNro() { return docNro; }
    public void setDocNro(long docNro) { this.docNro = docNro; }
    public int getCondicionIvaReceptor() { return condicionIvaReceptor; }
    public void setCondicionIvaReceptor(int condicionIvaReceptor) { this.condicionIvaReceptor = condicionIvaReceptor; }
    public String getReceptorNombre() { return receptorNombre; }
    public void setReceptorNombre(String receptorNombre) { this.receptorNombre = receptorNombre; }
    public String getCae() { return cae; }
    public void setCae(String cae) { this.cae = cae; }
    public LocalDate getCaeVencimiento() { return caeVencimiento; }
    public void setCaeVencimiento(LocalDate caeVencimiento) { this.caeVencimiento = caeVencimiento; }
    public ComprobanteEstado getEstado() { return estado; }
    public void setEstado(ComprobanteEstado estado) { this.estado = estado; }
    public int getIntentos() { return intentos; }
    public void setIntentos(int intentos) { this.intentos = intentos; }
    public Instant getProximoIntento() { return proximoIntento; }
    public void setProximoIntento(Instant proximoIntento) { this.proximoIntento = proximoIntento; }
    public String getUltimoError() { return ultimoError; }
    public String getObservaciones() { return observaciones; }
    public Comprobante getAsociado() { return asociado; }
    public void setAsociado(Comprobante asociado) { this.asociado = asociado; }
    public Usuario getSolicitadoPor() { return solicitadoPor; }
    public void setSolicitadoPor(Usuario solicitadoPor) { this.solicitadoPor = solicitadoPor; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
