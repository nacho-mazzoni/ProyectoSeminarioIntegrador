package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.DetallePedidoSabor;
import com.seminario.heladeria.entity.DetallePedidoSaborId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DetallePedidoSaborRepository extends JpaRepository<DetallePedidoSabor, DetallePedidoSaborId> {
}
