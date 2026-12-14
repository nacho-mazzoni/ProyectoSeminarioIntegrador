package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.PushSuscripcion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface PushSuscripcionRepository extends JpaRepository<PushSuscripcion, Long> {

    List<PushSuscripcion> findByIdCliente(Long idCliente);

    Optional<PushSuscripcion> findByEndpoint(String endpoint);

    boolean existsByIdCliente(Long idCliente);

    @Modifying
    @Transactional
    @Query("DELETE FROM PushSuscripcion s WHERE s.endpoint = :endpoint")
    int borrarPorEndpoint(@Param("endpoint") String endpoint);

    @Modifying
    @Transactional
    @Query("DELETE FROM PushSuscripcion s WHERE s.endpoint = :endpoint AND s.idCliente = :idCliente")
    int borrarDelCliente(@Param("endpoint") String endpoint, @Param("idCliente") Long idCliente);
}
