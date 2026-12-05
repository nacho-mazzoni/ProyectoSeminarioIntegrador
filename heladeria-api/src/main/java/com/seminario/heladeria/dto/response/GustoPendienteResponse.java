package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.DetallePedido;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;

import java.time.Instant;
import java.util.List;

/** A counter-sale line whose flavours still have to be registered. */
public class GustoPendienteResponse {

    private Long idDetalle;
    private Long idPedido;
    private String numeroSeguimiento;
    private Instant fecha;
    private Long idProducto;
    private String producto;
    private Integer cantidad;
    /** BOCHA (cone/cup: scoops per flavour) or PESO (pot: shares of the pot). */
    private String tipoConsumo;
    /** Scoops that must be registered in total (cantidad x bochas); null for weight-based lines. */
    private Integer bochasTotales;
    /** Max flavours (per unit x quantity) for weight-based lines; null for scoop-based ones. */
    private Integer maxGustos;
    /** Flavours the product allows; empty = any flavour. */
    private List<Long> idsSaborPermitidos;

    public static GustoPendienteResponse from(DetallePedido d) {
        Producto p = d.getProducto();
        GustoPendienteResponse r = new GustoPendienteResponse();
        r.idDetalle = d.getIdDetalle();
        r.idPedido = d.getPedido().getIdPedido();
        r.numeroSeguimiento = d.getPedido().getNumeroSeguimiento();
        r.fecha = d.getPedido().getFecha();
        r.idProducto = p.getIdProducto();
        r.producto = p.getNombre();
        r.cantidad = d.getCantidad();
        boolean porBocha = p.getGramosPorBocha() != null;
        r.tipoConsumo = porBocha ? "BOCHA" : "PESO";
        if (porBocha) {
            r.bochasTotales = d.getCantidad() * (d.getCantidadBochas() != null ? d.getCantidadBochas() : 1);
        } else {
            r.maxGustos = p.getMaxSabores() != null && p.getMaxSabores() > 0 ? p.getMaxSabores() * d.getCantidad() : null;
        }
        r.idsSaborPermitidos = p.getSabores() == null ? List.of()
                : p.getSabores().stream().map(Sabor::getIdSabor).sorted().toList();
        return r;
    }

    public Long getIdDetalle() { return idDetalle; }
    public Long getIdPedido() { return idPedido; }
    public String getNumeroSeguimiento() { return numeroSeguimiento; }
    public Instant getFecha() { return fecha; }
    public Long getIdProducto() { return idProducto; }
    public String getProducto() { return producto; }
    public Integer getCantidad() { return cantidad; }
    public String getTipoConsumo() { return tipoConsumo; }
    public Integer getBochasTotales() { return bochasTotales; }
    public Integer getMaxGustos() { return maxGustos; }
    public List<Long> getIdsSaborPermitidos() { return idsSaborPermitidos; }
}
