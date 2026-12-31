package com.seminario.heladeria.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Summary of an online order for the alerts (back-office banner and Telegram message).
 *
 * @param pendiente true while nobody took it and it still waits to be prepared
 * @param transferenciaAvisadaEn when the customer said the transfer was sent; null when there is none to check
 * @param items one line per order line: "2 × Pote 1/4 kg (Chocolate, Dulce de leche) + Rocklets"
 */
public record AvisoPedidoResponse(
        Long idPedido,
        String numeroSeguimiento,
        Instant fecha,
        String metodoEntrega,
        String zona,
        String direccion,
        String cliente,
        int cantidadItems,
        List<String> items,
        BigDecimal total,
        String metodoPago,
        String estadoPago,
        String estado,
        String canal,
        String tomadoPor,
        boolean pendiente,
        Instant transferenciaAvisadaEn) {

    /** Short label used by people at the shop: "#123" (the tracking number is too long to read aloud). */
    public String etiqueta() {
        return "#" + idPedido;
    }
}
