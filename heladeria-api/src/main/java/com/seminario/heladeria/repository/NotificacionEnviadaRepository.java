package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.NotificacionEnviada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificacionEnviadaRepository extends JpaRepository<NotificacionEnviada, Long> {

    /**
     * Claims the (order, channel, type) alert. Returns 1 when this call claimed it and 0 when it
     * already existed: whoever gets 1 sends it, so a repeated webhook never sends twice.
     */
    @Modifying
    @Transactional
    @Query(value = """
        INSERT INTO notificacion_enviada (id_pedido, canal, tipo, estado, fecha)
        VALUES (:idPedido, :canal, :tipo, 'PENDIENTE', now())
        ON CONFLICT (id_pedido, canal, tipo) DO NOTHING
        """, nativeQuery = true)
    int reservar(@Param("idPedido") Long idPedido, @Param("canal") String canal, @Param("tipo") String tipo);

    @Modifying
    @Transactional
    @Query(value = """
        UPDATE notificacion_enviada SET estado = :estado, id_mensaje_externo = :idMensaje
        WHERE id_pedido = :idPedido AND canal = :canal AND tipo = :tipo
        """, nativeQuery = true)
    int marcar(@Param("idPedido") Long idPedido, @Param("canal") String canal, @Param("tipo") String tipo,
               @Param("estado") String estado, @Param("idMensaje") String idMensaje);

    @Query(value = """
        SELECT * FROM notificacion_enviada WHERE id_pedido = :idPedido AND canal = :canal AND tipo = :tipo
        """, nativeQuery = true)
    Optional<NotificacionEnviada> buscar(@Param("idPedido") Long idPedido, @Param("canal") String canal,
                                         @Param("tipo") String tipo);

    /** Sent "new order" alerts of a channel older than {@code limite} that were neither escalated nor closed. */
    @Query(value = """
        SELECT n.* FROM notificacion_enviada n
        WHERE n.canal = :canal AND n.tipo = 'NUEVO' AND n.estado = 'ENVIADO' AND n.fecha < :limite
          AND n.fecha > :desde
          AND NOT EXISTS (SELECT 1 FROM notificacion_enviada o
                          WHERE o.id_pedido = n.id_pedido AND o.canal = n.canal AND o.tipo IN ('ESCALADO', 'CERRADO'))
        ORDER BY n.fecha
        """, nativeQuery = true)
    List<NotificacionEnviada> findParaEscalar(@Param("canal") String canal, @Param("limite") Instant limite,
                                              @Param("desde") Instant desde);

    /** Same as {@link #findParaEscalar} for the transfers the customer says were sent. */
    @Query(value = """
        SELECT n.* FROM notificacion_enviada n
        WHERE n.canal = :canal AND n.tipo = 'TRANSF_AVISADA' AND n.estado = 'ENVIADO' AND n.fecha < :limite
          AND n.fecha > :desde
          AND NOT EXISTS (SELECT 1 FROM notificacion_enviada o
                          WHERE o.id_pedido = n.id_pedido AND o.canal = n.canal
                            AND o.tipo IN ('TRANSF_ESCALADA', 'TRANSF_CERRADA'))
        ORDER BY n.fecha
        """, nativeQuery = true)
    List<NotificacionEnviada> findTransferenciasParaEscalar(@Param("canal") String canal, @Param("limite") Instant limite,
                                                            @Param("desde") Instant desde);

    /** The customer insists after "not there yet": forgets that round so the alerts go out again. */
    @Modifying
    @Transactional
    @Query(value = """
        DELETE FROM notificacion_enviada WHERE id_pedido = :idPedido
          AND tipo IN ('TRANSF_AVISADA', 'TRANSF_ESCALADA', 'TRANSF_CERRADA', 'TRANSF_NO_VISTA')
        """, nativeQuery = true)
    int olvidarTransferencia(@Param("idPedido") Long idPedido);

    /** Every alert of an order, oldest first (the panel shows which ones reached the customer). */
    List<NotificacionEnviada> findByIdPedidoOrderByFechaAsc(Long idPedido);

    /**
     * Records that a staff member opened WhatsApp to tell the customer (wa.me link). Repeating it
     * is allowed (the customer may not have seen it): it keeps the latest time and person.
     */
    @Modifying
    @Transactional
    @Query(value = """
        INSERT INTO notificacion_enviada (id_pedido, canal, tipo, estado, fecha, id_usuario)
        VALUES (:idPedido, 'WHATSAPP_MANUAL', :tipo, 'ENVIADO', now(), :idUsuario)
        ON CONFLICT (id_pedido, canal, tipo)
        DO UPDATE SET estado = 'ENVIADO', fecha = now(), id_usuario = EXCLUDED.id_usuario
        """, nativeQuery = true)
    int registrarWhatsappManual(@Param("idPedido") Long idPedido, @Param("tipo") String tipo,
                                @Param("idUsuario") Long idUsuario);
}
