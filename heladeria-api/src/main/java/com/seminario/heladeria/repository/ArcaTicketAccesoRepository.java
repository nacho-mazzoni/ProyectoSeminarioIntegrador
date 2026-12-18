package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.ArcaTicketAcceso;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArcaTicketAccesoRepository extends JpaRepository<ArcaTicketAcceso, ArcaTicketAcceso.Clave> {
}
