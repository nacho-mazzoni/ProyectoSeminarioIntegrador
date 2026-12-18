package com.seminario.heladeria.dto.response;

import com.seminario.heladeria.entity.Comprobante;
import com.seminario.heladeria.entity.CondicionIvaReceptor;
import com.seminario.heladeria.facturacion.ArcaConfig;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;

/**
 * An electronic receipt with everything needed to print it: the shop's fiscal data, the customer,
 * the amounts (VAT included for "B", split for "A"), CAE and the link of ARCA's QR code.
 */
public record ComprobanteResponse(
        Long idComprobante,
        Long idPedido,
        String tipo,
        String letra,
        String etiqueta,
        int codigo,
        int puntoVenta,
        Long numero,
        String numeroFormateado,
        LocalDate fecha,
        BigDecimal total,
        BigDecimal neto,
        BigDecimal iva,
        int docTipo,
        long docNro,
        String condicionIvaReceptor,
        String receptorNombre,
        String cae,
        LocalDate caeVencimiento,
        String estado,
        int intentos,
        Instant proximoIntento,
        String ultimoError,
        String observaciones,
        String asociado,
        String ambiente,
        String qrUrl,
        Instant creado,
        Emisor emisor) {

    /** The shop as it has to appear on every receipt. */
    public record Emisor(String razonSocial, long cuit, String domicilio, String condicionIva,
                         String ingresosBrutos, String inicioActividades) {}

    public static ComprobanteResponse from(Comprobante c, ArcaConfig config) {
        CondicionIvaReceptor condicion = CondicionIvaReceptor.deCodigo(c.getCondicionIvaReceptor());
        return new ComprobanteResponse(
                c.getIdComprobante(), c.getPedido().getIdPedido(), c.getTipo().name(), c.getTipo().getLetra(),
                c.getTipo().etiqueta(), c.getCbteTipo(), c.getPuntoVenta(), c.getNumero(), c.numeroFormateado(),
                c.getFecha(), c.getImporteTotal(), c.getImporteNeto(), c.getImporteIva(), c.getDocTipo(), c.getDocNro(),
                condicion.getEtiqueta(), c.getReceptorNombre(), c.getCae(), c.getCaeVencimiento(), c.getEstado().name(),
                c.getIntentos(), c.getProximoIntento(), c.getUltimoError(), c.getObservaciones(),
                c.getAsociado() != null ? c.getAsociado().getTipo().etiqueta() + " " + c.getAsociado().numeroFormateado() : null,
                c.getAmbiente(), qrUrl(c, config.getCuit()), c.getCreatedAt(),
                new Emisor(config.getRazonSocial(), config.getCuit(), config.getDomicilio(),
                        "IVA Responsable Inscripto", config.getIngresosBrutos(), config.getInicioActividades()));
    }

    /** ARCA's QR (RG 4291): https://www.afip.gob.ar/fe/qr/?p= + base64 of the receipt's JSON. Only with a CAE. */
    static String qrUrl(Comprobante c, long cuit) {
        if (c.getCae() == null || c.getNumero() == null || c.getFecha() == null) return null;
        String json = "{\"ver\":1,\"fecha\":\"" + c.getFecha() + "\",\"cuit\":" + cuit
                + ",\"ptoVta\":" + c.getPuntoVenta() + ",\"tipoCmp\":" + c.getCbteTipo() + ",\"nroCmp\":" + c.getNumero()
                + ",\"importe\":" + c.getImporteTotal().toPlainString() + ",\"moneda\":\"PES\",\"ctz\":1"
                + ",\"tipoDocRec\":" + c.getDocTipo() + ",\"nroDocRec\":" + c.getDocNro()
                + ",\"tipoCodAut\":\"E\",\"codAut\":" + c.getCae() + "}";
        return "https://www.afip.gob.ar/fe/qr/?p=" + Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
