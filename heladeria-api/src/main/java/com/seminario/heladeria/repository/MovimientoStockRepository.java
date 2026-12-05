package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.MovimientoStock;
import com.seminario.heladeria.entity.TipoMovimiento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MovimientoStockRepository extends JpaRepository<MovimientoStock, Long> {

    List<MovimientoStock> findByPedidoIdPedidoAndTipo(Long idPedido, TipoMovimiento tipo);

    boolean existsByPedidoIdPedidoAndTipo(Long idPedido, TipoMovimiento tipo);

    @Query(value = """
            SELECT m FROM MovimientoStock m
              LEFT JOIN FETCH m.usuario
              LEFT JOIN FETCH m.pedido
             WHERE m.sabor.idSabor = :idSabor
             ORDER BY m.fecha DESC, m.idMovimiento DESC
            """,
            countQuery = "SELECT COUNT(m) FROM MovimientoStock m WHERE m.sabor.idSabor = :idSabor")
    Page<MovimientoStock> findHistorialSabor(@Param("idSabor") Long idSabor, Pageable pageable);
}
