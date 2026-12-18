package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Comprobante;
import com.seminario.heladeria.entity.ComprobanteEstado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ComprobanteRepository extends JpaRepository<Comprobante, Long> {

    List<Comprobante> findByPedidoIdPedidoOrderByIdComprobanteAsc(Long idPedido);

    @Query("SELECT c FROM Comprobante c WHERE c.pedido.idPedido = :idPedido AND c.tipo IN "
            + "(com.seminario.heladeria.entity.TipoComprobante.FACTURA_A, com.seminario.heladeria.entity.TipoComprobante.FACTURA_B)")
    Optional<Comprobante> findFactura(@Param("idPedido") Long idPedido);

    @Query("SELECT c FROM Comprobante c WHERE c.pedido.idPedido = :idPedido AND c.tipo IN "
            + "(com.seminario.heladeria.entity.TipoComprobante.NOTA_CREDITO_A, com.seminario.heladeria.entity.TipoComprobante.NOTA_CREDITO_B)")
    Optional<Comprobante> findNotaCredito(@Param("idPedido") Long idPedido);

    /** Receipts the job has to (re)issue now, oldest first. */
    @Query("SELECT c.idComprobante FROM Comprobante c WHERE c.estado IN :estados AND c.proximoIntento <= :ahora "
            + "ORDER BY c.proximoIntento ASC")
    List<Long> findIdsAEmitir(@Param("estados") Collection<ComprobanteEstado> estados, @Param("ahora") Instant ahora);

    /** The tray of the back office: by state (null = all) and creation date, newest first. */
    @Query("SELECT c FROM Comprobante c WHERE (:estado IS NULL OR c.estado = :estado) "
            + "AND c.createdAt >= :desde AND c.createdAt < :hasta ORDER BY c.createdAt DESC")
    List<Comprobante> buscar(@Param("estado") ComprobanteEstado estado, @Param("desde") Instant desde,
                             @Param("hasta") Instant hasta);

    long countByEstadoIn(Collection<ComprobanteEstado> estados);
}
