package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Sabor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SaborRepository extends JpaRepository<Sabor, Long> {
    List<Sabor> findByDisponibleTrue();

    /**
     * Atomically discounts flavour buckets only if the flavour is available and has enough
     * stock. Returns 0 otherwise, so concurrent orders cannot oversell a flavour.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Sabor s
               SET s.stockBaldes = s.stockBaldes - :cantidad, s.updatedAt = :ahora
             WHERE s.idSabor = :id AND s.disponible = true AND s.stockBaldes >= :cantidad
            """)
    int descontarBaldes(@Param("id") Long id, @Param("cantidad") int cantidad, @Param("ahora") Instant ahora);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Sabor s
               SET s.stockBaldes = s.stockBaldes + :cantidad, s.updatedAt = :ahora
             WHERE s.idSabor = :id
            """)
    int reponerBaldes(@Param("id") Long id, @Param("cantidad") int cantidad, @Param("ahora") Instant ahora);
}
