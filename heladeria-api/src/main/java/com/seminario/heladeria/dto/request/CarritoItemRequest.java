package com.seminario.heladeria.dto.request;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public class CarritoItemRequest {

    @NotNull(message = "El producto es obligatorio")
    private Long idProducto;

    @NotNull(message = "La cantidad es obligatoria")
    @Positive(message = "La cantidad debe ser positiva") @Max(value = 1000, message = "Cantidad demasiado grande")
    private Integer cantidad;

    @Size(max = 50, message = "Demasiados sabores")
    private List<Long> idsSabor;
    @Size(max = 50, message = "Demasiados adicionales")
    private List<Long> idsAdicional;

    public Long getIdProducto() { return idProducto; }
    public void setIdProducto(Long idProducto) { this.idProducto = idProducto; }

    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

    public List<Long> getIdsSabor() { return idsSabor; }
    public void setIdsSabor(List<Long> idsSabor) { this.idsSabor = idsSabor; }

    public List<Long> getIdsAdicional() { return idsAdicional; }
    public void setIdsAdicional(List<Long> idsAdicional) { this.idsAdicional = idsAdicional; }
}
