package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Pago;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long> {

    /** Of many orders in one query, for the lists. */
    List<Pago> findByPedidoIdPedidoIn(Collection<Long> idsPedido);

    /** Plain read, usable outside a transaction (responses, listings). */
    Optional<Pago> findByPedidoIdPedido(Long idPedido);

    /**
     * Same lookup with a row lock (SELECT ... FOR UPDATE) so concurrent Mercado Pago
     * notifications for one order are processed one at a time. Requires a transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Pago> findForUpdateByPedidoIdPedido(Long idPedido);

    /** Transfers the customer says were sent and nobody checked yet, the one waiting longest first. */
    @Query("""
        SELECT p FROM Pago p JOIN FETCH p.pedido
        WHERE p.transferenciaAvisadaEn IS NOT NULL AND p.metodoPago = 'transferencia' AND p.estadoPago = 'pendiente'
        ORDER BY p.transferenciaAvisadaEn
        """)
    List<Pago> findTransferenciasPorRevisar();

    List<Pago> findByMetodoPagoAndEstadoPagoInAndCreatedAtBefore(String metodoPago,
                                                                  Collection<String> estados,
                                                                  Instant limite);
}
