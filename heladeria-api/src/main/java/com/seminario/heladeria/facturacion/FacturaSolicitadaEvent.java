package com.seminario.heladeria.facturacion;

/** A receipt was created (or retried) and has to be issued with ARCA after the commit. */
public record FacturaSolicitadaEvent(Long idComprobante) {
}
