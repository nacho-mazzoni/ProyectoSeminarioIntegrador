package com.seminario.heladeria.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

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

    @NotEmpty(message = "La venta debe tener al menos un producto") @Valid
    private List<PedidoRequest.DetalleRequest> detalles;

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public void setMontoRecibido(BigDecimal montoRecibido) { this.montoRecibido = montoRecibido; }

    public List<PedidoRequest.DetalleRequest> getDetalles() { return detalles; }
    public void setDetalles(List<PedidoRequest.DetalleRequest> detalles) { this.detalles = detalles; }
}
