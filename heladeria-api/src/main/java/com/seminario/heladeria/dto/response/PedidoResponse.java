package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class PedidoResponse {

    private Long idPedido;
    private String numeroSeguimiento;
    private Instant fecha;
    private String metodoEntrega;
    private BigDecimal total;
    private String canal;
    /** Customer e-mail; null for counter sales to walk-in customers. */
    private String cliente;
    /** E-mail of the staff member who charged a counter sale; null for online orders. */
    private String vendedor;
    private String direccion;
    private String promocion;
    private String metodoPago;
    private String estadoPago;
    private String initPoint;
    /** The customer says the transfer was sent and nobody checked it yet. */
    private Instant transferenciaAvisadaEn;
    /** The shop looked for the transfer and it was not in the account yet. */
    private Instant transferenciaNoVistaEn;
    /** Cash handed over at the counter; null for online orders. */
    private BigDecimal montoRecibido;
    /** Change given back (montoRecibido - total); null for online orders. */
    private BigDecimal vuelto;
    /** E-mail of the staff member who took an online order; null until somebody takes it. */
    private String tomadoPor;
    private Instant tomadoEn;
    /**
     * When the order was accepted: the first of "somebody took it" and "it moved to EN_PREPARACION".
     * The customer sees this one (never who took it).
     */
    private Instant aceptadoEn;
    /** PENDIENTE | SOLICITADA | EMITIDA | SIN_FACTURA; null for orders older than invoicing. Staff only. */
    private String facturacion;
    /** E-mail of who made the invoicing decision, and when. Staff only. */
    private String facturacionPor;
    private Instant facturacionEn;
    private List<DetallePedidoResponse> detalles;
    private List<HistorialResponse> historial;

    public static PedidoResponse from(Pedido p) {
        PedidoResponse r = new PedidoResponse();
        r.idPedido = p.getIdPedido();
        r.numeroSeguimiento = p.getNumeroSeguimiento();
        r.fecha = p.getFecha();
        r.metodoEntrega = p.getMetodoEntrega();
        r.total = p.getTotal();
        r.canal = p.getCanal() != null ? p.getCanal().name() : CanalVenta.ONLINE.name();
        if (p.getCliente() != null && p.getCliente().getUsuario() != null) {
            r.cliente = p.getCliente().getUsuario().getEmail();
        }
        if (p.getVendedor() != null) {
            r.vendedor = p.getVendedor().getEmail();
        }
        if (p.getTomadoPor() != null) {
            r.tomadoPor = p.getTomadoPor().getEmail();
            r.tomadoEn = p.getTomadoEn();
        }
        if (p.getFacturacion() != null) {
            r.facturacion = p.getFacturacion().name();
            r.facturacionEn = p.getFacturacionEn();
            if (p.getFacturacionPor() != null) {
                r.facturacionPor = p.getFacturacionPor().getEmail();
            }
        }
        if (p.getDireccion() != null) {
            r.direccion = p.getDireccion().getCalle() + " " + p.getDireccion().getNumero();
        } else {
            r.direccion = p.getCanal() == CanalVenta.MOSTRADOR ? "Venta en mostrador" : "Retiro en local";
        }
        if (p.getPromocion() != null) {
            r.promocion = p.getPromocion().getCodigo();
        }
        return r;
    }

    /** Copies the payment data (method, status, Mercado Pago link, cash received and change). */
    public void setPago(Pago pago) {
        this.metodoPago = pago.getMetodoPago();
        this.estadoPago = pago.getEstadoPago();
        this.initPoint = pago.getInitPoint();
        this.transferenciaAvisadaEn = pago.transferenciaPorRevisar() ? pago.getTransferenciaAvisadaEn() : null;
        this.transferenciaNoVistaEn = pago.getTransferenciaNoVistaEn();
        this.montoRecibido = pago.getMontoRecibido();
        this.vuelto = pago.getMontoRecibido() != null && pago.getMonto() != null
                ? pago.getMontoRecibido().subtract(pago.getMonto())
                : null;
    }

    public Long getIdPedido() { return idPedido; }
    public String getNumeroSeguimiento() { return numeroSeguimiento; }
    public Instant getFecha() { return fecha; }
    public String getMetodoEntrega() { return metodoEntrega; }
    public BigDecimal getTotal() { return total; }
    public String getCanal() { return canal; }
    public String getCliente() { return cliente; }
    public String getVendedor() { return vendedor; }
    public BigDecimal getMontoRecibido() { return montoRecibido; }
    public BigDecimal getVuelto() { return vuelto; }
    public String getDireccion() { return direccion; }
    public String getPromocion() { return promocion; }
    public String getMetodoPago() { return metodoPago; }
    public String getEstadoPago() { return estadoPago; }
    public String getInitPoint() { return initPoint; }
    public Instant getTransferenciaAvisadaEn() { return transferenciaAvisadaEn; }
    public Instant getTransferenciaNoVistaEn() { return transferenciaNoVistaEn; }
    public String getTomadoPor() { return tomadoPor; }
    public Instant getTomadoEn() { return tomadoEn; }
    public Instant getAceptadoEn() { return aceptadoEn; }
    public void setAceptadoEn(Instant aceptadoEn) { this.aceptadoEn = aceptadoEn; }
    public String getFacturacion() { return facturacion; }
    public String getFacturacionPor() { return facturacionPor; }
    public Instant getFacturacionEn() { return facturacionEn; }

    /**
     * Removes what only the staff should see (who took or charged the order, the invoicing decision)
     * before answering a customer. Only "EMITIDA" stays, so the customer can download the invoice.
     */
    public PedidoResponse paraCliente() {
        this.tomadoPor = null;
        this.tomadoEn = null;
        this.vendedor = null;
        // The customer only learns that an invoice exists (to download it), never the decision.
        if (!"EMITIDA".equals(this.facturacion)) this.facturacion = null;
        this.facturacionPor = null;
        this.facturacionEn = null;
        return this;
    }
    public List<DetallePedidoResponse> getDetalles() { return detalles; }
    public List<HistorialResponse> getHistorial() { return historial; }

    public void setDetalles(List<DetallePedidoResponse> detalles) { this.detalles = detalles; }
    public void setHistorial(List<HistorialResponse> historial) { this.historial = historial; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }
    public void setEstadoPago(String estadoPago) { this.estadoPago = estadoPago; }
    public void setInitPoint(String initPoint) { this.initPoint = initPoint; }

    public static class DetallePedidoResponse {
        private Long idDetalle;
        private Integer cantidad;
        private BigDecimal precioUnitHist;
        private String producto;
        /** Scoops of a cone/cup line; null for other products. */
        private Integer cantidadBochas;
        /** Flavours allowed per unit (pots); lets the ticket say "hasta N gustos". */
        private Integer maxSabores;
        /** NO_APLICA | PENDIENTE | REGISTRADO | OMITIDO: whether the flavours of a counter line are loaded. */
        private String gustosEstado;
        private List<String> sabores;
        private List<String> adicionales;

        public Long getIdDetalle() { return idDetalle; }
        public Integer getCantidad() { return cantidad; }
        public BigDecimal getPrecioUnitHist() { return precioUnitHist; }
        public String getProducto() { return producto; }
        public Integer getCantidadBochas() { return cantidadBochas; }
        public Integer getMaxSabores() { return maxSabores; }
        public String getGustosEstado() { return gustosEstado; }
        public List<String> getSabores() { return sabores; }
        public List<String> getAdicionales() { return adicionales; }

        public void setIdDetalle(Long idDetalle) { this.idDetalle = idDetalle; }
        public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
        public void setPrecioUnitHist(BigDecimal precioUnitHist) { this.precioUnitHist = precioUnitHist; }
        public void setProducto(String producto) { this.producto = producto; }
        public void setCantidadBochas(Integer cantidadBochas) { this.cantidadBochas = cantidadBochas; }
        public void setMaxSabores(Integer maxSabores) { this.maxSabores = maxSabores; }
        public void setGustosEstado(String gustosEstado) { this.gustosEstado = gustosEstado; }
        public void setSabores(List<String> sabores) { this.sabores = sabores; }
        public void setAdicionales(List<String> adicionales) { this.adicionales = adicionales; }
    }

    public static class HistorialResponse {
        private Long idHist;
        private Instant fechaHora;
        private String estado;
        private String notas;

        public static HistorialResponse from(HistorialEstado h) {
            HistorialResponse r = new HistorialResponse();
            r.idHist = h.getIdHist();
            r.fechaHora = h.getFechaHora();
            r.estado = h.getEstado();
            r.notas = h.getNotas();
            return r;
        }

        public Long getIdHist() { return idHist; }
        public Instant getFechaHora() { return fechaHora; }
        public String getEstado() { return estado; }
        public String getNotas() { return notas; }
    }
}
