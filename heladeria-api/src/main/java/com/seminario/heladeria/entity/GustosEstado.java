package com.seminario.heladeria.entity;

/** Where the flavours of an order line stand. Only counter sales ever have PENDIENTE lines. */
public enum GustosEstado {
    /** The line does not consume flavours, or already came with them (online orders). */
    NO_APLICA,
    /** Counter sale: the flavours still have to be registered to discount the buckets. */
    PENDIENTE,
    REGISTRADO,
    /** Closed without registering (forgotten, gift...). Never moves stock; has a reason. */
    OMITIDO
}
