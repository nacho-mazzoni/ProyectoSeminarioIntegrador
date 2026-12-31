package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public class PedidoRequest {

    @NotBlank(message = "Seleccioná un método de entrega")
    private String metodoEntrega;

    private Long idDireccion;

    private String codigoPromocion;

    @NotBlank(message = "Seleccioná un método de pago")
    private String metodoPago;

    @NotEmpty(message = "El pedido debe tener al menos un producto") @Valid
    @Size(max = 100, message = "El pedido admite hasta 100 productos distintos")
    private List<DetalleRequest> detalles;

    public String getMetodoEntrega() { return metodoEntrega; }
    public void setMetodoEntrega(String metodoEntrega) { this.metodoEntrega = metodoEntrega; }

    public Long getIdDireccion() { return idDireccion; }
    public void setIdDireccion(Long idDireccion) { this.idDireccion = idDireccion; }

    public String getCodigoPromocion() { return codigoPromocion; }
    public void setCodigoPromocion(String codigoPromocion) { this.codigoPromocion = codigoPromocion; }

    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }

    public List<DetalleRequest> getDetalles() { return detalles; }
    public void setDetalles(List<DetalleRequest> detalles) { this.detalles = detalles; }

    public static class DetalleRequest {

        /** Each line is a product or an add-on, never both ({@code ArmadoPedido} checks it). */
        private Long idProducto;
        private Long idAdicional;

        @NotNull(message = "La cantidad es obligatoria")
        @Positive(message = "La cantidad debe ser positiva")
        @Max(value = 1000, message = "Se pueden pedir hasta 1000 unidades por producto")
        private Integer cantidad;

        @Size(max = 50, message = "Demasiados sabores")
        private List<Long> idsSabor;
        /** Add-ons inside a product line, one of each per unit. The web sends them as their own lines. */
        @Size(max = 50, message = "Demasiados adicionales")
        private List<Long> idsAdicional;

        /**
         * Scoops of a cone/cup. Only used by counter sales, where the flavours are not known yet
         * (they are registered after the sale); online orders derive it from the chosen flavours.
         */
        @Positive(message = "La cantidad de bochas debe ser positiva")
        private Integer cantidadBochas;

        public Long getIdProducto() { return idProducto; }
        public void setIdProducto(Long idProducto) { this.idProducto = idProducto; }

        public Long getIdAdicional() { return idAdicional; }
        public void setIdAdicional(Long idAdicional) { this.idAdicional = idAdicional; }

        public Integer getCantidad() { return cantidad; }
        public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

        public List<Long> getIdsSabor() { return idsSabor; }
        public void setIdsSabor(List<Long> idsSabor) { this.idsSabor = idsSabor; }

        public Integer getCantidadBochas() { return cantidadBochas; }
        public void setCantidadBochas(Integer cantidadBochas) { this.cantidadBochas = cantidadBochas; }

        public List<Long> getIdsAdicional() { return idsAdicional; }
        public void setIdsAdicional(List<Long> idsAdicional) { this.idsAdicional = idsAdicional; }
    }
}
