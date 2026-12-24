package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/** Counter sale: the lines plus how it was charged. Prices are always computed by the server. */
public class VentaMostradorRequest {

    @NotBlank(message = "Seleccioná un medio de pago")
    private String metodoPago;

    /** Cash handed over by the customer. Required for "efectivo", ignored for the rest. */
    @DecimalMin(value = "0.00", message = "El monto recibido no puede ser negativo")
    @Digits(integer = 8, fraction = 2, message = "Monto recibido inválido")
    private BigDecimal montoRecibido;

    /** The cashier always chooses: true = invoice the sale, false = no invoice. Never assumed. */
    @NotNull(message = "Elegí si la venta se factura o no")
    private Boolean facturar;

    /** Who the invoice is for; empty = consumidor final. Only with facturar = true. */
    @Valid
    private ReceptorRequest receptor;

    @NotEmpty(message = "La venta debe tener al menos un producto") @Valid
    @Size(max = 100, message = "La venta admite hasta 100 productos distintos")
    private List<PedidoRequest.DetalleRequest> detalles;

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public void setMontoRecibido(BigDecimal montoRecibido) { this.montoRecibido = montoRecibido; }

    public Boolean getFacturar() { return facturar; }
    public void setFacturar(Boolean facturar) { this.facturar = facturar; }

    public ReceptorRequest getReceptor() { return receptor; }
    public void setReceptor(ReceptorRequest receptor) { this.receptor = receptor; }

    public List<PedidoRequest.DetalleRequest> getDetalles() { return detalles; }
    public void setDetalles(List<PedidoRequest.DetalleRequest> detalles) { this.detalles = detalles; }
}
