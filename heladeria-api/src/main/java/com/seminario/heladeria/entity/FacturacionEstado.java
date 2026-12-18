package com.seminario.heladeria.entity;

/**
 * Whether an order gets an electronic invoice. Nothing is invoiced on its own: a staff member
 * decides (the cashier while charging a counter sale, anyone of the staff for an online order).
 * Orders older than invoicing have no value at all (null) and are never invoiced from the system.
 */
public enum FacturacionEstado {
    /** Nobody decided yet (online orders until someone of the staff chooses). */
    PENDIENTE,
    /** Someone chose to invoice it; the receipt still has to be issued with ARCA. */
    SOLICITADA,
    /** The receipt was authorized by ARCA (it has a CAE). */
    EMITIDA,
    /** Someone chose not to invoice it. The sale is still recorded; it can be invoiced later. */
    SIN_FACTURA
}
