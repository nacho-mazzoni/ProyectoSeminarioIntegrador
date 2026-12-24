package com.seminario.heladeria.repository;

import com.seminario.heladeria.dto.response.DashboardResponse;
import com.seminario.heladeria.dto.response.ReporteIngresosResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.Pedido;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Report and dashboard queries take an optional {@code canal} filter ("ONLINE" / "MOSTRADOR"
 * for native queries, {@link CanalVenta} for JPQL): null means every channel.
 */
public interface PedidoRepository extends JpaRepository<Pedido, Long> {
    List<Pedido> findByClienteIdUsuarioOrderByFechaDesc(Long idUsuario);
    List<Pedido> findAllByOrderByFechaDesc();
    List<Pedido> findByFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(Instant desde, Instant hasta);
    List<Pedido> findByCanalAndFechaGreaterThanEqualAndFechaLessThanOrderByFechaDesc(CanalVenta canal, Instant desde, Instant hasta);

    List<Pedido> findByTurnoIdTurnoOrderByFechaDesc(Long idTurno);

    /**
     * Orders of the day, plus the web orders by transfer still open from earlier days: the receipt may arrive the next
     * day, and the order must not disappear from the queue.
     */
    @Query(value = """
        SELECT p.* FROM pedido p
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = p.id_pedido
        WHERE ((p.fecha >= :desde AND p.fecha < :hasta)
            OR (p.fecha < :desde AND p.canal = 'ONLINE' AND h.estado NOT IN ('ENTREGADO', 'CANCELADO', 'RECHAZADO')
                AND EXISTS (SELECT 1 FROM pago pg WHERE pg.id_pedido = p.id_pedido AND pg.metodo_pago = 'transferencia')))
          AND (CAST(:estado AS varchar) IS NULL OR h.estado = CAST(:estado AS varchar))
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        ORDER BY p.fecha DESC
        """, nativeQuery = true)
    List<Pedido> findAdminPedidos(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                                  @Param("estado") String estado, @Param("canal") String canal);
    /**
     * Online orders waiting for somebody to take them (newest last): paid ones, and cash ones as
     * soon as they are placed. Mercado Pago and transfer orders still waiting for the payment do not count.
     */
    @Query(value = """
        SELECT p.* FROM pedido p
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = p.id_pedido
        JOIN pago pg ON pg.id_pedido = p.id_pedido
        WHERE p.canal = 'ONLINE' AND p.id_tomado_por IS NULL AND p.fecha >= :desde
          AND (h.estado = 'PAGADO' OR (h.estado = 'PENDIENTE' AND pg.metodo_pago = 'efectivo'))
        ORDER BY p.fecha
        """, nativeQuery = true)
    List<Pedido> findAvisosPendientes(@Param("desde") Instant desde);

    /** Takes an online order only if nobody took it yet: returns 1 for the winner, 0 otherwise. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = """
        UPDATE pedido SET id_tomado_por = :idUsuario, tomado_en = :ahora
        WHERE id_pedido = :idPedido AND id_tomado_por IS NULL
        """, nativeQuery = true)
    int tomar(@Param("idPedido") Long idPedido, @Param("idUsuario") Long idUsuario, @Param("ahora") Instant ahora);

    /**
     * Records an invoicing decision only if the order is still in one of {@code desde} (names of
     * {@link com.seminario.heladeria.entity.FacturacionEstado}): two people deciding at once never
     * overwrite each other. Returns 1 for the winner, 0 otherwise.
     */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = """
        UPDATE pedido SET facturacion = :nuevo, id_facturacion_por = :idUsuario, facturacion_en = :ahora
        WHERE id_pedido = :idPedido AND facturacion IN (:desde)
        """, nativeQuery = true)
    int decidirFacturacion(@Param("idPedido") Long idPedido, @Param("nuevo") String nuevo,
                           @Param("desde") List<String> desde, @Param("idUsuario") Long idUsuario,
                           @Param("ahora") Instant ahora);

    /** The invoice got its CAE: the order moves from SOLICITADA to EMITIDA. */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = "UPDATE pedido SET facturacion = 'EMITIDA' WHERE id_pedido = :idPedido AND facturacion = 'SOLICITADA'",
            nativeQuery = true)
    int marcarFacturaEmitida(@Param("idPedido") Long idPedido);

    Page<Pedido> findByFechaBetweenOrderByFechaDesc(Instant desde, Instant hasta, Pageable pageable);

    @Query(value = """
        SELECT p.* FROM pedido p
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
              FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = p.id_pedido
        WHERE h.estado = 'ENTREGADO' AND h.fecha_hora BETWEEN :desde AND :hasta
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        ORDER BY p.fecha DESC
        """, countQuery = """
        SELECT COUNT(*) FROM pedido p
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
              FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = p.id_pedido
        WHERE h.estado = 'ENTREGADO' AND h.fecha_hora BETWEEN :desde AND :hasta
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    Page<Pedido> findEntregadosByEntregaBetween(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                                                @Param("canal") String canal, Pageable pageable);

    @Query(value = """
        SELECT COALESCE(SUM(p.total), 0) FROM pedido p
        WHERE p.id_pedido IN (
          SELECT latest.id_pedido FROM (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
          ) latest
          WHERE latest.estado = 'ENTREGADO'
        )
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    BigDecimal sumIngresosSinCancelados(@Param("canal") String canal);

    @Query(value = """
        SELECT COALESCE(SUM(p.total), 0) FROM pedido p
        WHERE p.id_pedido IN (
          SELECT latest.id_pedido FROM (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
          ) latest
          WHERE latest.estado = 'ENTREGADO'
            AND latest.fecha_hora BETWEEN :desde AND :hasta
        )
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    BigDecimal sumIngresosByFechaBetween(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                                         @Param("canal") String canal);

    @Query(value = """
        SELECT COUNT(*) FROM pedido p
        JOIN (
          SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
          FROM historial_estado
          ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
        ) latest ON latest.id_pedido = p.id_pedido
        WHERE latest.estado = 'ENTREGADO'
          AND latest.fecha_hora BETWEEN :desde AND :hasta
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    long countByFechaBetween(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                             @Param("canal") String canal);

    @Query(value = """
        SELECT to_char(latest.fecha_hora, 'YYYY-MM-DD') AS fecha,
               COALESCE(SUM(p.total), 0) AS total,
               COUNT(p.id_pedido) AS cantidad
        FROM pedido p
        JOIN (
          SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
          FROM historial_estado
          ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
        ) latest ON latest.id_pedido = p.id_pedido AND latest.estado = 'ENTREGADO'
        WHERE latest.fecha_hora BETWEEN :desde AND :hasta
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        GROUP BY to_char(latest.fecha_hora, 'YYYY-MM-DD')
        ORDER BY fecha ASC
        """, nativeQuery = true)
    List<ReporteIngresosResponse.IngresoDiario> sumIngresosAgrupadoPorDia(@Param("desde") Instant desde,
                                                                          @Param("hasta") Instant hasta,
                                                                          @Param("canal") String canal);

    @Query("SELECT new com.seminario.heladeria.dto.response.DashboardResponse$TopProducto(" +
           "pr.nombre, COALESCE(SUM(dp.cantidad), 0)) " +
           "FROM DetallePedido dp JOIN dp.producto pr JOIN dp.pedido pe " +
           "WHERE EXISTS (SELECT h.idHist FROM HistorialEstado h WHERE h.pedido = pe AND h.estado = 'ENTREGADO' AND h.fechaHora = (SELECT MAX(h2.fechaHora) FROM HistorialEstado h2 WHERE h2.pedido = pe)) " +
           "AND (:canal IS NULL OR pe.canal = :canal) " +
           "GROUP BY pr.idProducto, pr.nombre ORDER BY SUM(dp.cantidad) DESC")
    List<DashboardResponse.TopProducto> findTopProductos(@Param("canal") CanalVenta canal, Pageable pageable);

    @Query("SELECT new com.seminario.heladeria.dto.response.DashboardResponse$TopSabor(" +
           "s.nombre, SUM(dps.bochas)) FROM DetallePedidoSabor dps JOIN dps.sabor s JOIN dps.detallePedido dp JOIN dp.pedido pe " +
           "WHERE EXISTS (SELECT h.idHist FROM HistorialEstado h WHERE h.pedido = pe AND h.estado = 'ENTREGADO' AND h.fechaHora = (SELECT MAX(h2.fechaHora) FROM HistorialEstado h2 WHERE h2.pedido = pe)) " +
           "AND (:canal IS NULL OR pe.canal = :canal) " +
           "GROUP BY s.idSabor, s.nombre ORDER BY SUM(dps.bochas) DESC")
    List<DashboardResponse.TopSabor> findTopSabores(@Param("canal") CanalVenta canal, Pageable pageable);

    boolean existsByDireccionIdDireccion(Long idDireccion);

    List<Pedido> findByDireccionIdDireccion(Long idDireccion);

    @Query(value = """
        SELECT COUNT(*) FROM pedido p
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado
              FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = p.id_pedido
        WHERE h.estado = 'ENTREGADO'
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    long countPedidosEntregados(@Param("canal") String canal);

    @Query(value = """
        SELECT COALESCE(SUM(p.total), 0) FROM pedido p
        WHERE p.id_pedido IN (
          SELECT latest.id_pedido FROM (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
          ) latest
          WHERE latest.estado = 'ENTREGADO'
            AND date_trunc('month', latest.fecha_hora) = date_trunc('month', CURRENT_DATE)
        )
          AND (CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar))
        """, nativeQuery = true)
    BigDecimal sumIngresosMesActual(@Param("canal") String canal);

    @Query(value = """
        WITH meses AS (
          SELECT generate_series(
            date_trunc('month', CAST(:desde AS timestamptz)),
            date_trunc('month', CAST(:hasta AS timestamptz)),
            interval '1 month'
          ) AS mes
        )
        SELECT to_char(m.mes, 'YYYY-MM') AS mes,
               COALESCE(SUM(p.total), 0) AS total,
               COUNT(p.id_pedido) AS cantidad
        FROM meses m
        LEFT JOIN (
          SELECT p.id_pedido, p.total, latest.fecha_hora AS entrega
          FROM pedido p
          JOIN (
            SELECT DISTINCT ON (id_pedido) id_pedido, estado, fecha_hora
            FROM historial_estado
            ORDER BY id_pedido, fecha_hora DESC, id_hist DESC
          ) latest ON latest.id_pedido = p.id_pedido AND latest.estado = 'ENTREGADO'
          WHERE CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar)
        ) p ON date_trunc('month', p.entrega) = m.mes
        GROUP BY m.mes
        ORDER BY m.mes ASC
        """, nativeQuery = true)
    List<Object[]> sumIngresosPorMes(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                                     @Param("canal") String canal);

    @Query(value = """
        SELECT pr.nombre, SUM(dp.cantidad) FROM detalle_pedido dp
        JOIN producto pr ON dp.id_producto = pr.id_producto
        JOIN pedido p ON p.id_pedido = dp.id_pedido
        JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado
              FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
          ON h.id_pedido = dp.id_pedido AND h.estado = 'ENTREGADO'
        WHERE CAST(:canal AS varchar) IS NULL OR p.canal = CAST(:canal AS varchar)
        GROUP BY pr.nombre ORDER BY SUM(dp.cantidad) DESC LIMIT 5
        """, nativeQuery = true)
    List<Object[]> findProductosMasVendidos(@Param("canal") String canal);
}
