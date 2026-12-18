package com.seminario.heladeria.facturacion;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * ARCA's electronic invoice service (WSFEv1): last authorized number, CAE request and lookup of
 * an issued receipt. Only "productos" (concept 1), pesos and one VAT rate.
 */
@Component
public class WsfeClient {

    static final String NS = "http://ar.gov.afip.dif.FEV1/";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.BASIC_ISO_DATE;
    /** ARCA codes: the access ticket is not valid any more. */
    private static final List<String> ERRORES_TICKET = List.of("600", "601");
    /** ARCA code of FECompConsultar: no receipt with that number. */
    static final String SIN_RESULTADOS = "602";

    /** ARCA VAT rate codes: 5 = 21 %. */
    public static final int ALICUOTA_21 = 5;

    /** One message of ARCA (error, observation). */
    public record Mensaje(String codigo, String texto) {
        @Override
        public String toString() { return codigo + ": " + texto; }
    }

    /** What is sent to ask for a CAE. */
    public record SolicitudCae(int cbteTipo, int puntoVenta, long numero, LocalDate fecha, int docTipo, long docNro,
                               int condicionIvaReceptor, BigDecimal total, BigDecimal neto, BigDecimal iva,
                               Asociado asociado) {}

    /** The invoice a credit note refers to. */
    public record Asociado(int cbteTipo, int puntoVenta, long numero, long cuit, LocalDate fecha) {}

    /** ARCA's answer. {@code aprobado} only with a CAE. */
    public record ResultadoCae(boolean aprobado, String cae, LocalDate caeVencimiento,
                               List<Mensaje> errores, List<Mensaje> observaciones) {
        public String detalle() {
            List<Mensaje> todos = new ArrayList<>(errores);
            todos.addAll(observaciones);
            return todos.isEmpty() ? "ARCA rechazó el comprobante sin detalle" : String.join(" · ", todos.stream().map(Mensaje::toString).toList());
        }
    }

    private final ArcaConfig config;
    private final WsaaClient wsaa;
    private final Soap soap;

    @Autowired
    public WsfeClient(ArcaConfig config, WsaaClient wsaa, RestClient.Builder builder) {
        this(config, wsaa, new Soap(builder));
    }

    WsfeClient(ArcaConfig config, WsaaClient wsaa, Soap soap) {
        this.config = config;
        this.wsaa = wsaa;
        this.soap = soap;
    }

    /** Last number ARCA authorized for that point of sale and type (0 if none). */
    public long ultimoAutorizado(int puntoVenta, int cbteTipo) {
        Document doc = llamar("FECompUltimoAutorizado",
                "<ar:PtoVta>" + puntoVenta + "</ar:PtoVta><ar:CbteTipo>" + cbteTipo + "</ar:CbteTipo>");
        List<Mensaje> errores = mensajes(doc, "Errors", "Err");
        if (!errores.isEmpty()) {
            throw new ArcaException("ARCA no informó el último número: " + errores, false);
        }
        String nro = Soap.texto(doc, "CbteNro");
        if (nro == null) throw new ArcaException("ARCA no informó el último número", false);
        return Long.parseLong(nro);
    }

    /** Asks for the CAE of one receipt. A rejection comes back as a result, not an exception. */
    public ResultadoCae solicitarCae(SolicitudCae s) {
        StringBuilder det = new StringBuilder()
                .append("<ar:Concepto>1</ar:Concepto>")
                .append("<ar:DocTipo>").append(s.docTipo()).append("</ar:DocTipo>")
                .append("<ar:DocNro>").append(s.docNro()).append("</ar:DocNro>")
                .append("<ar:CbteDesde>").append(s.numero()).append("</ar:CbteDesde>")
                .append("<ar:CbteHasta>").append(s.numero()).append("</ar:CbteHasta>")
                .append("<ar:CbteFch>").append(s.fecha().format(FECHA)).append("</ar:CbteFch>")
                .append("<ar:ImpTotal>").append(importe(s.total())).append("</ar:ImpTotal>")
                .append("<ar:ImpTotConc>0.00</ar:ImpTotConc>")
                .append("<ar:ImpNeto>").append(importe(s.neto())).append("</ar:ImpNeto>")
                .append("<ar:ImpOpEx>0.00</ar:ImpOpEx>")
                .append("<ar:ImpTrib>0.00</ar:ImpTrib>")
                .append("<ar:ImpIVA>").append(importe(s.iva())).append("</ar:ImpIVA>")
                .append("<ar:MonId>PES</ar:MonId>")
                .append("<ar:MonCotiz>1</ar:MonCotiz>")
                .append("<ar:CondicionIVAReceptorId>").append(s.condicionIvaReceptor()).append("</ar:CondicionIVAReceptorId>");
        if (s.asociado() != null) {
            Asociado a = s.asociado();
            det.append("<ar:CbtesAsoc><ar:CbteAsoc>")
                    .append("<ar:Tipo>").append(a.cbteTipo()).append("</ar:Tipo>")
                    .append("<ar:PtoVta>").append(a.puntoVenta()).append("</ar:PtoVta>")
                    .append("<ar:Nro>").append(a.numero()).append("</ar:Nro>")
                    .append("<ar:Cuit>").append(a.cuit()).append("</ar:Cuit>")
                    .append("<ar:CbteFch>").append(a.fecha().format(FECHA)).append("</ar:CbteFch>")
                    .append("</ar:CbteAsoc></ar:CbtesAsoc>");
        }
        det.append("<ar:Iva><ar:AlicIva><ar:Id>").append(ALICUOTA_21).append("</ar:Id>")
                .append("<ar:BaseImp>").append(importe(s.neto())).append("</ar:BaseImp>")
                .append("<ar:Importe>").append(importe(s.iva())).append("</ar:Importe>")
                .append("</ar:AlicIva></ar:Iva>");

        String cuerpo = "<ar:FeCAEReq><ar:FeCabReq><ar:CantReg>1</ar:CantReg>"
                + "<ar:PtoVta>" + s.puntoVenta() + "</ar:PtoVta><ar:CbteTipo>" + s.cbteTipo() + "</ar:CbteTipo>"
                + "</ar:FeCabReq><ar:FeDetReq><ar:FECAEDetRequest>" + det + "</ar:FECAEDetRequest></ar:FeDetReq></ar:FeCAEReq>";
        Document doc = llamar("FECAESolicitar", cuerpo);

        List<Mensaje> errores = mensajes(doc, "Errors", "Err");
        List<Mensaje> observaciones = mensajes(doc, "Observaciones", "Obs");
        Element detalle = Soap.elemento(doc, "FECAEDetResponse");
        String resultado = detalle != null ? Soap.texto(detalle, "Resultado") : null;
        String cae = detalle != null ? Soap.texto(detalle, "CAE") : null;
        String vto = detalle != null ? Soap.texto(detalle, "CAEFchVto") : null;
        boolean aprobado = "A".equals(resultado) && cae != null && !cae.isBlank() && vto != null && !vto.isBlank();
        return new ResultadoCae(aprobado, aprobado ? cae : null, aprobado ? LocalDate.parse(vto, FECHA) : null,
                errores, observaciones);
    }

    /** Looks up an issued receipt: present only if ARCA authorized it (it has a CAE). */
    public Optional<ResultadoCae> consultar(int cbteTipo, int puntoVenta, long numero) {
        Document doc = llamar("FECompConsultar", "<ar:FeCompConsReq><ar:CbteTipo>" + cbteTipo + "</ar:CbteTipo>"
                + "<ar:CbteNro>" + numero + "</ar:CbteNro><ar:PtoVta>" + puntoVenta + "</ar:PtoVta></ar:FeCompConsReq>");
        List<Mensaje> errores = mensajes(doc, "Errors", "Err");
        if (errores.stream().anyMatch(m -> SIN_RESULTADOS.equals(m.codigo()))) return Optional.empty();
        if (!errores.isEmpty()) throw new ArcaException("ARCA no pudo consultar el comprobante: " + errores, false);
        Element r = Soap.elemento(doc, "ResultGet");
        String cae = r != null ? Soap.texto(r, "CodAutorizacion") : null;
        String vto = r != null ? Soap.texto(r, "FchVto") : null;
        if (cae == null || cae.isBlank() || !"A".equals(Soap.texto(r, "Resultado"))) return Optional.empty();
        return Optional.of(new ResultadoCae(true, cae, vto == null || vto.isBlank() ? null : LocalDate.parse(vto, FECHA),
                List.of(), mensajes(doc, "Observaciones", "Obs")));
    }

    private Document llamar(String metodo, String cuerpo) {
        WsaaClient.Credenciales c = wsaa.credenciales();
        String envelope = "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:ar=\"" + NS + "\">"
                + "<soapenv:Header/><soapenv:Body><ar:" + metodo + ">"
                + "<ar:Auth><ar:Token>" + Soap.escapar(c.token()) + "</ar:Token><ar:Sign>" + Soap.escapar(c.sign())
                + "</ar:Sign><ar:Cuit>" + config.getCuit() + "</ar:Cuit></ar:Auth>"
                + cuerpo + "</ar:" + metodo + "></soapenv:Body></soapenv:Envelope>";
        Document doc = Soap.parsear(soap.llamar(config.getWsfeUrl(), NS + metodo, envelope));
        String fault = Soap.fault(doc);
        if (fault != null) throw new ArcaException("ARCA respondió con un error: " + fault, false);
        if (mensajes(doc, "Errors", "Err").stream().anyMatch(m -> ERRORES_TICKET.contains(m.codigo()))) {
            wsaa.invalidar();
            throw new ArcaException("El acceso a ARCA venció; se pide uno nuevo en el próximo intento", false);
        }
        return doc;
    }

    private static List<Mensaje> mensajes(Document doc, String contenedor, String item) {
        List<Mensaje> lista = new ArrayList<>();
        for (Element c : Soap.elementos(doc, contenedor)) {
            for (Element m : Soap.elementos(c, item)) {
                lista.add(new Mensaje(Soap.texto(m, "Code"), Soap.texto(m, "Msg")));
            }
        }
        return lista;
    }

    static String importe(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
