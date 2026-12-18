package com.seminario.heladeria.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** A staff member's decision on invoicing an order: true = invoice it, false = no invoice. */
public class FacturacionRequest {

    @NotNull(message = "Elegí si el pedido se factura o no")
    private Boolean facturar;

    /** Who the invoice is for; empty = consumidor final. Ignored for "no invoice". */
    @Valid
    private ReceptorRequest receptor;

    public Boolean getFacturar() { return facturar; }
    public void setFacturar(Boolean facturar) { this.facturar = facturar; }
    public ReceptorRequest getReceptor() { return receptor; }
    public void setReceptor(ReceptorRequest receptor) { this.receptor = receptor; }
}
