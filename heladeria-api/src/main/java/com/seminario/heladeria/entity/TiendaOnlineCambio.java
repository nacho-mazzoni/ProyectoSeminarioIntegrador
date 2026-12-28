package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** Somebody opened or closed the online store. Rows are only added: the last one is the current state. */
@Entity
@Table(name = "tienda_online_cambio")
public class TiendaOnlineCambio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cambio")
    private Long idCambio;

    @Column(nullable = false, updatable = false)
    private boolean abierta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", updatable = false)
    private Usuario usuario;

    @Column(nullable = false, updatable = false)
    private Instant fecha;

    protected TiendaOnlineCambio() {}

    public TiendaOnlineCambio(boolean abierta, Usuario usuario, Instant fecha) {
        this.abierta = abierta;
        this.usuario = usuario;
        this.fecha = fecha;
    }

    public boolean isAbierta() { return abierta; }
    public Usuario getUsuario() { return usuario; }
    public Instant getFecha() { return fecha; }
}
