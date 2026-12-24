package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.HistorialEstado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface HistorialEstadoRepository extends JpaRepository<HistorialEstado, Long> {

    /** Of many orders in one query, for the lists. */
    List<HistorialEstado> findByPedidoIdPedidoInOrderByFechaHoraAsc(java.util.Collection<Long> idsPedido);
    List<HistorialEstado> findByPedidoIdPedidoOrderByFechaHoraAsc(Long idPedido);

    /** Orders per current state; {@code canal} ("ONLINE"/"MOSTRADOR") is optional, null = all. */
    @Query(value = """
        SELECT latest.estado, COUNT(*) as cantidad FROM (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
        ) latest
        JOIN pedido p ON p.id_pedido = latest.id_pedido
        WHERE CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar)
        GROUP BY latest.estado
    """, nativeQuery = true)
    List<Object[]> countPedidosByUltimoEstado(@Param("canal") String canal);

    @Query(value = """
        SELECT COUNT(*) FROM (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
        ) latest
        JOIN pedido p ON p.id_pedido = latest.id_pedido
        WHERE latest.estado = :estado
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
    """, nativeQuery = true)
    Long countByUltimoEstado(@Param("estado") String estado, @Param("canal") String canal);
}
