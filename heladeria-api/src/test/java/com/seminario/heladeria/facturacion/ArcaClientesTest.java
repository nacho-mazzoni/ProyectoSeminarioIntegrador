package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.ArcaTicketAcceso;
import com.seminario.heladeria.repository.ArcaTicketAccesoRepository;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** WSAA and WSFEv1 against a mock server: the XML that goes out and how answers are read. */
class ArcaClientesTest {

    private static final MediaType XML = MediaType.TEXT_XML;
    private static final Instant AHORA = Instant.parse("2026-12-14T15:00:00Z");

    private ArcaTestUtil.Credencial credencial;
    private ArcaConfig config;
    private MockRestServiceServer server;
    private Soap soap;
    private ArcaTicketAccesoRepository repo;

    @BeforeEach
    void setUp() throws Exception {
        credencial = ArcaTestUtil.credencial();
        config = ArcaTestUtil.config(credencial.certificadoPem(), credencial.clavePem());
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        soap = new Soap(builder.build());
        repo = mock(ArcaTicketAccesoRepository.class);
        when(repo.findById(any())).thenReturn(Optional.empty());
    }

    private WsaaClient wsaa() {
        return new WsaaClient(config, repo, soap, Clock.fixed(AHORA, ZoneId.of("America/Argentina/Buenos_Aires")));
    }

    private static String loginOk() {
        String ticket = """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <loginTicketResponse version="1.0"><header><source>CN=wsaahomo</source>
                <expirationTime>2026-12-15T00:00:00.000-03:00</expirationTime></header>
                <credentials><token>TOKEN-123</token><sign>SIGN-456</sign></credentials></loginTicketResponse>""";
        String escapado = ticket.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\"><soapenv:Body>"
                + "<loginCmsResponse xmlns=\"http://wsaa.view.sua.dvadac.desein.afip.gov\"><loginCmsReturn>"
                + escapado + "</loginCmsReturn></loginCmsResponse></soapenv:Body></soapenv:Envelope>";
    }

    private static String wsfe(String cuerpo) {
        return "<soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>" + cuerpo
                + "</soap:Body></soap:Envelope>";
    }

    @Test
    void firmaCms_llevaElContenidoYVerificaConElCertificado() throws Exception {
        byte[] tra = WsaaClient.loginTicketRequest(AHORA).getBytes(StandardCharsets.UTF_8);
        String firmado = CmsFirmador.firmar(tra, credencial.certificadoPem(), credencial.clavePem());

        CMSSignedData cms = new CMSSignedData(Base64.getDecoder().decode(firmado));
        assertThat((byte[]) cms.getSignedContent().getContent()).isEqualTo(tra);
        SignerInformation firmante = cms.getSignerInfos().getSigners().iterator().next();
        X509CertificateHolder cert = (X509CertificateHolder) cms.getCertificates().getMatches(null).iterator().next();
        assertThat(firmante.verify(new JcaSimpleSignerInfoVerifierBuilder().build(cert))).isTrue();
        assertThat(new String(tra, StandardCharsets.UTF_8)).contains("<service>wsfe</service>")
                .contains("<generationTime>2026-12-14T11:50:00-03:00</generationTime>");
    }

    @Test
    void claveConContrasenaOIlegible_daUnErrorClaroSinMostrarLaClave() {
        assertThatThrownBy(() -> CmsFirmador.firmar(new byte[]{1}, credencial.certificadoPem(), "SECRETO-XYZ-123"))
                .isInstanceOf(ArcaException.class)
                .hasMessageNotContaining("SECRETO-XYZ-123");
    }

    @Test
    void wsaa_pideElTicketLoGuardaYLoReusa() {
        server.expect(requestTo("https://wsaa.test/LoginCms"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<wsaa:in0>")))
                .andRespond(withSuccess(loginOk(), XML));
        WsaaClient cliente = wsaa();

        WsaaClient.Credenciales c = cliente.credenciales();
        assertThat(c.token()).isEqualTo("TOKEN-123");
        assertThat(c.sign()).isEqualTo("SIGN-456");
        verify(repo).save(any(ArcaTicketAcceso.class));
        // Second call: from memory, no request.
        assertThat(cliente.credenciales()).isSameAs(c);
        server.verify();
    }

    @Test
    void wsaa_usaElTicketGuardadoSiSigueVigente() {
        when(repo.findById(any())).thenReturn(Optional.of(new ArcaTicketAcceso("wsfe", "HOMOLOGACION",
                "GUARDADO", "FIRMA", AHORA.plusSeconds(3 * 3600))));
        assertThat(wsaa().credenciales().token()).isEqualTo("GUARDADO");
        server.verify();
    }

    @Test
    void wsaa_faultDeArca_esUnErrorLegible() {
        server.expect(requestTo("https://wsaa.test/LoginCms")).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(XML).body("<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                        + "<soapenv:Body><soapenv:Fault><faultcode>ns1:coe.alreadyAuthenticated</faultcode>"
                        + "<faultstring>El CEE ya posee un TA valido para el acceso al WSN solicitado</faultstring>"
                        + "</soapenv:Fault></soapenv:Body></soapenv:Envelope>"));
        assertThatThrownBy(() -> wsaa().credenciales())
                .isInstanceOf(ArcaException.class)
                .hasMessageContaining("ya posee un TA valido");
    }

    private WsfeClient wsfeCliente() {
        WsaaClient wsaa = mock(WsaaClient.class);
        when(wsaa.credenciales()).thenReturn(new WsaaClient.Credenciales("TOK", "SIG", AHORA.plusSeconds(3600)));
        return new WsfeClient(config, wsaa, soap);
    }

    @Test
    void wsfe_ultimoAutorizado() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andExpect(header("SOAPAction", "\"http://ar.gov.afip.dif.FEV1/FECompUltimoAutorizado\""))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<ar:Cuit>20123456786</ar:Cuit></ar:Auth><ar:PtoVta>3</ar:PtoVta><ar:CbteTipo>6</ar:CbteTipo>")))
                .andRespond(withSuccess(wsfe("<FECompUltimoAutorizadoResponse xmlns=\"http://ar.gov.afip.dif.FEV1/\">"
                        + "<FECompUltimoAutorizadoResult><PtoVta>3</PtoVta><CbteTipo>6</CbteTipo><CbteNro>41</CbteNro>"
                        + "</FECompUltimoAutorizadoResult></FECompUltimoAutorizadoResponse>"), XML));
        assertThat(wsfeCliente().ultimoAutorizado(3, 6)).isEqualTo(41);
    }

    private static WsfeClient.SolicitudCae solicitud(WsfeClient.Asociado asociado) {
        ImportesIva imp = ImportesIva.deTotal(new BigDecimal("1000"));
        return new WsfeClient.SolicitudCae(asociado == null ? 6 : 8, 3, 42, LocalDate.of(2026, 12, 14), 99, 0, 5,
                imp.total(), imp.neto(), imp.iva(), asociado);
    }

    @Test
    void wsfe_solicitarCae_mandaLosImportesEnOrdenYLeeElCae() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andExpect(header("SOAPAction", "\"http://ar.gov.afip.dif.FEV1/FECAESolicitar\""))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<ar:CbteDesde>42</ar:CbteDesde><ar:CbteHasta>42</ar:CbteHasta><ar:CbteFch>20261214</ar:CbteFch>"
                                + "<ar:ImpTotal>1000.00</ar:ImpTotal><ar:ImpTotConc>0.00</ar:ImpTotConc>"
                                + "<ar:ImpNeto>826.45</ar:ImpNeto><ar:ImpOpEx>0.00</ar:ImpOpEx><ar:ImpTrib>0.00</ar:ImpTrib>"
                                + "<ar:ImpIVA>173.55</ar:ImpIVA><ar:MonId>PES</ar:MonId><ar:MonCotiz>1</ar:MonCotiz>"
                                + "<ar:CondicionIVAReceptorId>5</ar:CondicionIVAReceptorId>"
                                + "<ar:Iva><ar:AlicIva><ar:Id>5</ar:Id><ar:BaseImp>826.45</ar:BaseImp><ar:Importe>173.55</ar:Importe>")))
                .andRespond(withSuccess(wsfe("<FECAESolicitarResponse xmlns=\"http://ar.gov.afip.dif.FEV1/\"><FECAESolicitarResult>"
                        + "<FeCabResp><Resultado>A</Resultado></FeCabResp><FeDetResp><FECAEDetResponse><Resultado>A</Resultado>"
                        + "<CAE>76123456789012</CAE><CAEFchVto>20261224</CAEFchVto></FECAEDetResponse></FeDetResp>"
                        + "</FECAESolicitarResult></FECAESolicitarResponse>"), XML));

        WsfeClient.ResultadoCae r = wsfeCliente().solicitarCae(solicitud(null));
        assertThat(r.aprobado()).isTrue();
        assertThat(r.cae()).isEqualTo("76123456789012");
        assertThat(r.caeVencimiento()).isEqualTo(LocalDate.of(2026, 12, 24));
    }

    @Test
    void wsfe_notaDeCredito_llevaLaFacturaAsociada() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<ar:CbtesAsoc><ar:CbteAsoc><ar:Tipo>6</ar:Tipo><ar:PtoVta>3</ar:PtoVta><ar:Nro>41</ar:Nro>"
                                + "<ar:Cuit>20123456786</ar:Cuit><ar:CbteFch>20261213</ar:CbteFch></ar:CbteAsoc></ar:CbtesAsoc>")))
                .andRespond(withSuccess(wsfe("<FECAESolicitarResponse><FECAESolicitarResult><FeDetResp><FECAEDetResponse>"
                        + "<Resultado>A</Resultado><CAE>1</CAE><CAEFchVto>20261224</CAEFchVto></FECAEDetResponse></FeDetResp>"
                        + "</FECAESolicitarResult></FECAESolicitarResponse>"), XML));
        wsfeCliente().solicitarCae(solicitud(new WsfeClient.Asociado(6, 3, 41, 20123456786L, LocalDate.of(2026, 12, 13))));
        server.verify();
    }

    @Test
    void wsfe_rechazo_vuelveComoResultadoConElDetalle() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andRespond(withSuccess(wsfe("<FECAESolicitarResponse><FECAESolicitarResult><FeCabResp><Resultado>R</Resultado>"
                        + "</FeCabResp><FeDetResp><FECAEDetResponse><Resultado>R</Resultado><CAE/><CAEFchVto/>"
                        + "<Observaciones><Obs><Code>10015</Code><Msg>DocNro invalido</Msg></Obs></Observaciones>"
                        + "</FECAEDetResponse></FeDetResp></FECAESolicitarResult></FECAESolicitarResponse>"), XML));
        WsfeClient.ResultadoCae r = wsfeCliente().solicitarCae(solicitud(null));
        assertThat(r.aprobado()).isFalse();
        assertThat(r.detalle()).contains("10015").contains("DocNro invalido");
    }

    @Test
    void wsfe_consultar_sinResultadosEsVacio() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andRespond(withSuccess(wsfe("<FECompConsultarResponse><FECompConsultarResult><Errors><Err><Code>602</Code>"
                        + "<Msg>Sin Resultados</Msg></Err></Errors></FECompConsultarResult></FECompConsultarResponse>"), XML));
        assertThat(wsfeCliente().consultar(6, 3, 42)).isEmpty();
    }

    @Test
    void wsfe_consultar_autorizadoDevuelveElCae() {
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andRespond(withSuccess(wsfe("<FECompConsultarResponse><FECompConsultarResult><ResultGet><Resultado>A</Resultado>"
                        + "<CodAutorizacion>76000000000001</CodAutorizacion><FchVto>20261224</FchVto></ResultGet>"
                        + "</FECompConsultarResult></FECompConsultarResponse>"), XML));
        assertThat(wsfeCliente().consultar(6, 3, 42)).hasValueSatisfying(r -> assertThat(r.cae()).isEqualTo("76000000000001"));
    }

    @Test
    void wsfe_ticketVencido_loDescartaParaPedirOtro() {
        WsaaClient wsaa = mock(WsaaClient.class);
        when(wsaa.credenciales()).thenReturn(new WsaaClient.Credenciales("TOK", "SIG", AHORA));
        server.expect(requestTo("https://wsfe.test/service.asmx"))
                .andRespond(withSuccess(wsfe("<FECompUltimoAutorizadoResponse><FECompUltimoAutorizadoResult><Errors><Err>"
                        + "<Code>600</Code><Msg>ValidacionDeToken: No validaron las fechas del token</Msg></Err></Errors>"
                        + "</FECompUltimoAutorizadoResult></FECompUltimoAutorizadoResponse>"), XML));
        assertThatThrownBy(() -> new WsfeClient(config, wsaa, soap).ultimoAutorizado(3, 6)).isInstanceOf(ArcaException.class);
        verify(wsaa).invalidar();
    }

    @Test
    void sinConexion_noEsIncierto_unTimeoutSi() {
        server.expect(requestTo("https://wsfe.test/service.asmx")).andRespond(req -> {
            throw new java.net.SocketTimeoutException("Read timed out");
        });
        assertThatThrownBy(() -> wsfeCliente().ultimoAutorizado(3, 6))
                .isInstanceOfSatisfying(ArcaException.class, e -> assertThat(e.isIncierto()).isTrue());
    }
}
