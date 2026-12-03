package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.MovimientoStock;
import com.seminario.heladeria.entity.TipoMovimiento;

import java.time.Instant;

/** Movimiento de stock de un sabor; {@code gramos} lleva signo (positivo entra, negativo sale). */
public record MovimientoStockResponse(
        Long idMovimiento,
        TipoMovimiento tipo,
        Integer gramos,
        Long idPedido,
        String usuario,
        String motivo,
        Instant fecha) {

    public static MovimientoStockResponse from(MovimientoStock m) {
        return new MovimientoStockResponse(
                m.getIdMovimiento(),
                m.getTipo(),
                m.getCantidad(),
                m.getPedido() != null ? m.getPedido().getIdPedido() : null,
                m.getUsuario() != null ? m.getUsuario().getEmail() : null,
                m.getMotivo(),
                m.getFecha());
    }
}
