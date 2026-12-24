package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Sabor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/**
 * Los UPDATE de stock son atómicos (una sentencia por fila). El pasaje a "no disponible" al llegar
 * a 0 va en la misma sentencia que el descuento, para que no haya una ventana entre ambos.
 * En SQL todas las expresiones del SET leen la fila ANTES de actualizarla.
 */
public interface SaborRepository extends JpaRepository<Sabor, Long> {
    List<Sabor> findByDisponibleTrue();

    /**
     * Available flavours by units ordered, both channels, without unpaid, rejected or cancelled orders.
     * Flavours nobody ordered yet go last, by name, so a new shop also fills its display.
     */
    @Query(value = """
            SELECT s.* FROM sabor s
              LEFT JOIN (
                SELECT ds.id_sabor, SUM(dp.cantidad) AS unidades
                  FROM detalle_pedido_sabor ds
                  JOIN detalle_pedido dp ON dp.id_detalle = ds.id_detalle
                  JOIN (SELECT DISTINCT ON (id_pedido) id_pedido, estado
                          FROM historial_estado ORDER BY id_pedido, fecha_hora DESC, id_hist DESC) h
                    ON h.id_pedido = dp.id_pedido
                 WHERE h.estado NOT IN ('PENDIENTE', 'RECHAZADO', 'CANCELADO')
                 GROUP BY ds.id_sabor
              ) v ON v.id_sabor = s.id_sabor
             WHERE s.disponible = true
             ORDER BY COALESCE(v.unidades, 0) DESC, s.nombre
             LIMIT :limite
            """, nativeQuery = true)
    List<Sabor> findMasPedidos(@Param("limite") int limite);

    /**
     * Descuenta gramos por una venta, solo si el sabor está disponible y alcanza el stock
     * (devuelve 0 si no). Si queda en 0, lo marca como no disponible (agotado por el sistema).
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Sabor s
               SET s.stockGramos = s.stockGramos - :gramos,
                   s.disponible = CASE WHEN s.stockGramos = :gramos THEN false ELSE s.disponible END,
                   s.agotadoAuto = CASE WHEN s.stockGramos = :gramos THEN true ELSE s.agotadoAuto END,
                   s.updatedAt = :ahora
             WHERE s.idSabor = :id AND s.disponible = true AND s.stockGramos >= :gramos
            """)
    int descontarGramos(@Param("id") Long id, @Param("gramos") int gramos, @Param("ahora") Instant ahora);

    /**
     * Resta gramos por una merma o ajuste del administrador: igual que la venta pero también
     * funciona sobre sabores apagados a mano. Solo apaga el sabor si estaba disponible.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Sabor s
               SET s.stockGramos = s.stockGramos - :gramos,
                   s.disponible = CASE WHEN s.stockGramos = :gramos THEN false ELSE s.disponible END,
                   s.agotadoAuto = CASE WHEN s.stockGramos = :gramos AND s.disponible = true THEN true ELSE s.agotadoAuto END,
                   s.updatedAt = :ahora
             WHERE s.idSabor = :id AND s.stockGramos >= :gramos
            """)
    int restarGramos(@Param("id") Long id, @Param("gramos") int gramos, @Param("ahora") Instant ahora);

    /**
     * Suma gramos (producción, cancelación, ajuste positivo). Reactiva el sabor solo si lo había
     * apagado el sistema por agotarse; uno apagado a mano sigue apagado.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Sabor s
               SET s.stockGramos = s.stockGramos + :gramos,
                   s.disponible = CASE WHEN s.agotadoAuto = true THEN true ELSE s.disponible END,
                   s.agotadoAuto = false,
                   s.updatedAt = :ahora
             WHERE s.idSabor = :id
            """)
    int sumarGramos(@Param("id") Long id, @Param("gramos") int gramos, @Param("ahora") Instant ahora);

    /** Sabores bajo su stock mínimo (se excluyen los apagados a mano: no se están vendiendo). */
    @Query("""
            SELECT s FROM Sabor s
             WHERE s.stockMinimoGramos > 0 AND s.stockGramos < s.stockMinimoGramos
               AND (s.disponible = true OR s.agotadoAuto = true)
             ORDER BY s.nombre
            """)
    List<Sabor> findBajoMinimo();
}
