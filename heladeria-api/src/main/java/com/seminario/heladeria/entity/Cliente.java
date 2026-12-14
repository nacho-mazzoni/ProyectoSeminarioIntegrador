package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "cliente")
public class Cliente {

    @Id
    @Column(name = "id_usuario")
    private Long idUsuario;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(length = 50)
    private String telefono;

    /** WhatsApp number in E.164 ("+5493512345678"), normalized from {@code telefono}; null when unknown. */
    @Column(name = "telefono_whatsapp", length = 20)
    private String telefonoWhatsapp;

    /** Order updates by e-mail (on by default; the customer can turn them off in /account). */
    @Column(name = "acepta_avisos_email", nullable = false)
    private boolean aceptaAvisosEmail = true;

    /** Explicit consent for automatic WhatsApp messages (Cloud API); off by default. */
    @Column(name = "acepta_whatsapp", nullable = false)
    private boolean aceptaWhatsapp;

    @Column(name = "acepta_whatsapp_en")
    private Instant aceptaWhatsappEn;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Cliente() {}

    @PrePersist
    void prePersist() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }

    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }

    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }

    public String getTelefonoWhatsapp() { return telefonoWhatsapp; }
    public void setTelefonoWhatsapp(String telefonoWhatsapp) { this.telefonoWhatsapp = telefonoWhatsapp; }

    public boolean isAceptaAvisosEmail() { return aceptaAvisosEmail; }
    public void setAceptaAvisosEmail(boolean aceptaAvisosEmail) { this.aceptaAvisosEmail = aceptaAvisosEmail; }

    public boolean isAceptaWhatsapp() { return aceptaWhatsapp; }
    public void setAceptaWhatsapp(boolean aceptaWhatsapp) { this.aceptaWhatsapp = aceptaWhatsapp; }

    public Instant getAceptaWhatsappEn() { return aceptaWhatsappEn; }
    public void setAceptaWhatsappEn(Instant aceptaWhatsappEn) { this.aceptaWhatsappEn = aceptaWhatsappEn; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
