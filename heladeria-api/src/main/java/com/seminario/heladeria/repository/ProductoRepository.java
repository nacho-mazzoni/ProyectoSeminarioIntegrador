package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Long>, JpaSpecificationExecutor<Producto> {
    List<Producto> findByCategoriaIdCategoria(Long idCategoria);

    /**
     * Atomically discounts stock only if enough is available (row-level lock in Postgres),
     * so two concurrent orders can never oversell. Returns 0 when stock is insufficient.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Producto p
               SET p.stockEnvases = p.stockEnvases - :cantidad, p.updatedAt = :ahora
             WHERE p.idProducto = :id AND p.stockEnvases >= :cantidad
            """)
    int descontarStock(@Param("id") Long id, @Param("cantidad") int cantidad, @Param("ahora") Instant ahora);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Producto p
               SET p.stockEnvases = p.stockEnvases + :cantidad, p.updatedAt = :ahora
             WHERE p.idProducto = :id
            """)
    int reponerStock(@Param("id") Long id, @Param("cantidad") int cantidad, @Param("ahora") Instant ahora);

    /** Sets the stock by hand only if it is still {@code visto}. Returns 0 when it changed (or there is no product). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Producto p
               SET p.stockEnvases = :nuevo, p.updatedAt = :ahora
             WHERE p.idProducto = :id AND p.stockEnvases = :visto
            """)
    int cambiarStock(@Param("id") Long id, @Param("visto") int visto, @Param("nuevo") int nuevo, @Param("ahora") Instant ahora);

    List<Producto> findByActivoTrueAndStockEnvasesGreaterThan(int stock);
}
