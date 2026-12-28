package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.TiendaOnlineCambio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TiendaOnlineCambioRepository extends JpaRepository<TiendaOnlineCambio, Long> {

    Optional<TiendaOnlineCambio> findFirstByOrderByIdCambioDesc();
}
