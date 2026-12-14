package com.seminario.heladeria.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One alert per order, channel and type (unique key): it makes alerts idempotent and keeps the
 * external message id (Telegram) so the message can be edited later. Rows are claimed with
 * {@code NotificacionEnviadaRepository.reservar} before sending.
 */
@Entity
@Table(name = "notificacion_enviada")
public class NotificacionEnviada {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String FALLIDO = "FALLIDO";
    public static final String OMITIDO = "OMITIDO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_notificacion")
    private Long idNotificacion;

    @Column(name = "id_pedido", nullable = false)
    private Long idPedido;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CanalNotificacion canal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoNotificacion tipo;

    @Column(name = "id_mensaje_externo", length = 100)
    private String idMensajeExterno;

    @Column(nullable = false, length = 20)
    private String estado = PENDIENTE;

    @Column(nullable = false)
    private Instant fecha;

    /** Who sent a manual alert (WhatsApp from the panel); null for automatic ones. */
    @Column(name = "id_usuario")
    private Long idUsuario;

    public NotificacionEnviada() {}

    @PrePersist
    void prePersist() {
        if (fecha == null) fecha = Instant.now();
    }

    public Long getIdNotificacion() { return idNotificacion; }
    public Long getIdPedido() { return idPedido; }
    public void setIdPedido(Long idPedido) { this.idPedido = idPedido; }
    public CanalNotificacion getCanal() { return canal; }
    public void setCanal(CanalNotificacion canal) { this.canal = canal; }
    public TipoNotificacion getTipo() { return tipo; }
    public void setTipo(TipoNotificacion tipo) { this.tipo = tipo; }
    public String getIdMensajeExterno() { return idMensajeExterno; }
    public void setIdMensajeExterno(String idMensajeExterno) { this.idMensajeExterno = idMensajeExterno; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public Instant getFecha() { return fecha; }
    public void setFecha(Instant fecha) { this.fecha = fecha; }
    public Long getIdUsuario() { return idUsuario; }
    public void setIdUsuario(Long idUsuario) { this.idUsuario = idUsuario; }
}
