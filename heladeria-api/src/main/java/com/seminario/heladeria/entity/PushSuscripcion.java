package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** A browser that accepted Web Push notifications for a customer (one row per endpoint). */
@Entity
@Table(name = "push_suscripcion")
public class PushSuscripcion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_suscripcion")
    private Long idSuscripcion;

    @Column(name = "id_cliente", nullable = false)
    private Long idCliente;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String endpoint;

    /** Public key of the browser (P-256, base64url). */
    @Column(nullable = false, length = 200)
    private String p256dh;

    /** Authentication secret of the browser (16 bytes, base64url). */
    @Column(nullable = false, length = 100)
    private String auth;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    public PushSuscripcion() {}

    @PrePersist
    void prePersist() {
        if (creadaEn == null) creadaEn = Instant.now();
    }

    public Long getIdSuscripcion() { return idSuscripcion; }
    public Long getIdCliente() { return idCliente; }
    public void setIdCliente(Long idCliente) { this.idCliente = idCliente; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public String getP256dh() { return p256dh; }
    public void setP256dh(String p256dh) { this.p256dh = p256dh; }
    public String getAuth() { return auth; }
    public void setAuth(String auth) { this.auth = auth; }
    public Instant getCreadaEn() { return creadaEn; }
}
