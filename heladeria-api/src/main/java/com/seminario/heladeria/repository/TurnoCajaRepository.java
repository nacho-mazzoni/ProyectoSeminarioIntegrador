package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.TurnoCaja;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TurnoCajaRepository extends JpaRepository<TurnoCaja, Long> {

    /** Plain read of the open shift (there is at most one). */
    Optional<TurnoCaja> findFirstByFechaCierreIsNull();

    /** For {@code DiaDeCaja}. */
    Optional<TurnoCaja> findFirstByOrderByFechaAperturaDesc();
    Optional<TurnoCaja> findFirstByFechaAperturaGreaterThanEqualOrderByFechaAperturaAsc(Instant desde);
    boolean existsByFechaAperturaBefore(Instant limite);

    /**
     * Open shift locked FOR SHARE: sales hold it while they are written, so closing (which locks it FOR UPDATE)
     * waits for the sales in flight and a sale never lands in a shift that was just counted.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select t from TurnoCaja t where t.fechaCierre is null")
    Optional<TurnoCaja> findAbiertoCompartido();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TurnoCaja t where t.idTurno = :id")
    Optional<TurnoCaja> findForUpdate(@Param("id") Long id);

    @Query("select t from TurnoCaja t where t.fechaApertura >= :desde and t.fechaApertura < :hasta order by t.fechaApertura desc")
    List<TurnoCaja> findEntre(@Param("desde") Instant desde, @Param("hasta") Instant hasta);

    /** Approved payments of the shift grouped by method: [metodo, cantidad, total]. */
    @Query("select p.metodoPago, count(p), coalesce(sum(p.monto), 0) from Pago p "
            + "where p.pedido.turno.idTurno = :id and p.estadoPago = 'aprobado' group by p.metodoPago")
    List<Object[]> totalesPorMetodo(@Param("id") Long idTurno);
}
