package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;

/** A staff member's work period: clock-in and clock-out, as the server recorded them or as an admin corrected them. */
@Entity
@Table(name = "jornada")
public class Jornada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_jornada")
    private Long idJornada;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(nullable = false)
    private Instant entrada;

    private Instant salida;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_editada_por")
    private Usuario editadaPor;

    @Column(name = "editada_en")
    private Instant editadaEn;

    @Column(name = "motivo_edicion", length = 300)
    private String motivoEdicion;

    @Column(name = "entrada_original")
    private Instant entradaOriginal;

    @Column(name = "salida_original")
    private Instant salidaOriginal;

    @Column(nullable = false)
    private boolean manual;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Jornada() {}

    public boolean estaAbierta() { return salida == null; }

    /** Worked time; an open period counts until {@code ahora}. */
    public Duration duracion(Instant ahora) {
        Instant fin = salida != null ? salida : ahora;
        return fin.isAfter(entrada) ? Duration.between(entrada, fin) : Duration.ZERO;
    }

    /**
     * Applies an admin correction. The first correction keeps what the person clocked, so the record never
     * loses the original times.
     */
    public void corregir(Instant entrada, Instant salida, String motivo, Usuario admin, Instant ahora) {
        if (editadaPor == null && !manual) {
            this.entradaOriginal = this.entrada;
            this.salidaOriginal = this.salida;
        }
        this.entrada = entrada;
        this.salida = salida;
        this.motivoEdicion = motivo;
        this.editadaPor = admin;
        this.editadaEn = ahora;
    }

    public Long getIdJornada() { return idJornada; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public Instant getEntrada() { return entrada; }
    public void setEntrada(Instant entrada) { this.entrada = entrada; }
    public Instant getSalida() { return salida; }
    public void setSalida(Instant salida) { this.salida = salida; }
    public Usuario getEditadaPor() { return editadaPor; }
    public Instant getEditadaEn() { return editadaEn; }
    public String getMotivoEdicion() { return motivoEdicion; }
    public Instant getEntradaOriginal() { return entradaOriginal; }
    public Instant getSalidaOriginal() { return salidaOriginal; }
    public boolean isManual() { return manual; }
    public void setManual(boolean manual) { this.manual = manual; }
}
