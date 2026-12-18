package com.seminario.heladeria.entity;

/** Where an electronic receipt stands with ARCA. */
public enum ComprobanteEstado {
    /** To be issued (also when ARCA did not answer: it is retried). */
    PENDIENTE,
    /**
     * A number was reserved and sent to ARCA without a sure answer. Before retrying, ARCA is asked
     * whether it authorized that number, so a sale is never invoiced twice.
     */
    ENVIANDO,
    /** It has a CAE: a valid receipt. Never deleted. */
    AUTORIZADO,
    /** ARCA rejected it; it can be retried (for example with other customer data). */
    RECHAZADO,
    /** The order was cancelled before the receipt reached ARCA. */
    ANULADO
}
