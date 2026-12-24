package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.DetallePedido;
import com.seminario.heladeria.entity.GustosEstado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface DetallePedidoRepository extends JpaRepository<DetallePedido, Long> {

    /** Of many orders in one query, for the lists. */
    List<DetallePedido> findByPedidoIdPedidoIn(java.util.Collection<Long> idsPedido);
    List<DetallePedido> findByPedidoIdPedido(Long idPedido);
    void deleteByPedidoIdPedido(Long idPedido);

    /** Counter lines that still wait for their flavours, oldest first. */
    @Query("""
            SELECT d FROM DetallePedido d
              JOIN FETCH d.producto JOIN FETCH d.pedido p
             WHERE d.gustosEstado = com.seminario.heladeria.entity.GustosEstado.PENDIENTE
             ORDER BY p.fecha ASC, d.idDetalle ASC
            """)
    List<DetallePedido> findGustosPendientes();

    long countByGustosEstado(GustosEstado estado);

    /**
     * Closes a PENDIENTE line (REGISTRADO / OMITIDO). Returns 0 when it was not pending, which makes
     * the registration idempotent and safe against two cashiers loading the same line.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE DetallePedido d
               SET d.gustosEstado = :nuevo, d.gustosNota = :nota, d.gustosFecha = :ahora
             WHERE d.idDetalle = :id
               AND d.gustosEstado = com.seminario.heladeria.entity.GustosEstado.PENDIENTE
            """)
    int cerrarGustos(@Param("id") Long id, @Param("nuevo") GustosEstado nuevo,
                     @Param("nota") String nota, @Param("ahora") Instant ahora);

    /** A cancelled order never gets its flavours registered. */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE DetallePedido d
               SET d.gustosEstado = com.seminario.heladeria.entity.GustosEstado.OMITIDO,
                   d.gustosNota = 'Pedido cancelado', d.gustosFecha = :ahora
             WHERE d.pedido.idPedido = :idPedido
               AND d.gustosEstado = com.seminario.heladeria.entity.GustosEstado.PENDIENTE
            """)
    int omitirPendientesDelPedido(@Param("idPedido") Long idPedido, @Param("ahora") Instant ahora);
}
