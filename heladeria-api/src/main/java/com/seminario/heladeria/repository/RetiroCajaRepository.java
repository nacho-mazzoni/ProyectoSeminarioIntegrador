package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.RetiroCaja;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface RetiroCajaRepository extends JpaRepository<RetiroCaja, Long> {

    List<RetiroCaja> findByTurnoIdTurnoOrderByFechaAsc(Long idTurno);

    @Query("select coalesce(sum(r.monto), 0) from RetiroCaja r where r.turno.idTurno = :id")
    BigDecimal totalRetiros(@Param("id") Long idTurno);
}
