package com.seminario.heladeria.facturacion;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * ARCA settings (environment variables, never in the repo). Without CUIT, point of sale,
 * certificate or key the integration does nothing: receipts wait as PENDIENTE.
 * "homologacion" is ARCA's test environment: its receipts have no fiscal validity.
 */
@Component
public class ArcaConfig {

    public static final String HOMOLOGACION = "HOMOLOGACION";
    public static final String PRODUCCION = "PRODUCCION";

    private final String ambiente;
    private final long cuit;
    private final int puntoVenta;
    private final String certificado;
    private final String clavePrivada;
    private final String wsaaUrl;
    private final String wsfeUrl;
    private final String razonSocial;
    private final String domicilio;
    private final String ingresosBrutos;
    private final String inicioActividades;
    private final BigDecimal topeConsumidorFinal;

    public ArcaConfig(@Value("${app.arca.ambiente:homologacion}") String ambiente,
                      @Value("${app.arca.cuit:}") String cuit,
                      @Value("${app.arca.punto-venta:0}") int puntoVenta,
                      @Value("${app.arca.certificado:}") String certificado,
                      @Value("${app.arca.clave-privada:}") String clavePrivada,
                      @Value("${app.arca.wsaa-url:}") String wsaaUrl,
                      @Value("${app.arca.wsfe-url:}") String wsfeUrl,
                      @Value("${app.arca.razon-social:}") String razonSocial,
                      @Value("${app.arca.domicilio:}") String domicilio,
                      @Value("${app.arca.ingresos-brutos:}") String ingresosBrutos,
                      @Value("${app.arca.inicio-actividades:}") String inicioActividades,
                      @Value("${app.arca.tope-consumidor-final:10000000}") BigDecimal topeConsumidorFinal) {
        boolean produccion = "produccion".equals(ambiente == null ? "" : ambiente.trim().toLowerCase(Locale.ROOT));
        this.ambiente = produccion ? PRODUCCION : HOMOLOGACION;
        String digitos = cuit == null ? "" : cuit.replaceAll("\\D", "");
        this.cuit = digitos.isEmpty() ? 0 : Long.parseLong(digitos);
        this.puntoVenta = puntoVenta;
        this.certificado = certificado == null ? "" : certificado.trim();
        this.clavePrivada = clavePrivada == null ? "" : clavePrivada.trim();
        this.wsaaUrl = !blank(wsaaUrl) ? wsaaUrl.trim() : produccion
                ? "https://wsaa.afip.gov.ar/ws/services/LoginCms"
                : "https://wsaahomo.afip.gov.ar/ws/services/LoginCms";
        this.wsfeUrl = !blank(wsfeUrl) ? wsfeUrl.trim() : produccion
                ? "https://servicios1.afip.gov.ar/wsfev1/service.asmx"
                : "https://wswhomo.afip.gov.ar/wsfev1/service.asmx";
        this.razonSocial = razonSocial == null ? "" : razonSocial.trim();
        this.domicilio = domicilio == null ? "" : domicilio.trim();
        this.ingresosBrutos = ingresosBrutos == null ? "" : ingresosBrutos.trim();
        this.inicioActividades = inicioActividades == null ? "" : inicioActividades.trim();
        this.topeConsumidorFinal = topeConsumidorFinal;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Everything needed to talk to ARCA is set (the files are checked when they are read). */
    public boolean configurado() {
        return cuit > 0 && puntoVenta > 0 && !certificado.isEmpty() && !clavePrivada.isEmpty();
    }

    /** Why it is not configured, for the back office (never shows a path's content). */
    public String faltante() {
        if (cuit <= 0) return "Falta ARCA_CUIT";
        if (puntoVenta <= 0) return "Falta ARCA_PUNTO_VENTA";
        if (certificado.isEmpty()) return "Falta ARCA_CERTIFICADO";
        if (clavePrivada.isEmpty()) return "Falta ARCA_CLAVE_PRIVADA";
        return null;
    }

    /** A setting may hold the PEM itself or a path to the file. */
    static String leerPem(String valor) {
        if (valor.contains("-----BEGIN")) return valor;
        try {
            return Files.readString(Path.of(valor));
        } catch (Exception e) {
            throw new ArcaException("No se pudo leer el archivo del certificado o de la clave de ARCA", false, e);
        }
    }

    public String getAmbiente() { return ambiente; }
    public boolean esProduccion() { return PRODUCCION.equals(ambiente); }
    public long getCuit() { return cuit; }
    public int getPuntoVenta() { return puntoVenta; }
    String getCertificado() { return certificado; }
    String getClavePrivada() { return clavePrivada; }
    public String getWsaaUrl() { return wsaaUrl; }
    public String getWsfeUrl() { return wsfeUrl; }
    public String getRazonSocial() { return razonSocial; }
    public String getDomicilio() { return domicilio; }
    public String getIngresosBrutos() { return ingresosBrutos; }
    public String getInicioActividades() { return inicioActividades; }
    public BigDecimal getTopeConsumidorFinal() { return topeConsumidorFinal; }
}
