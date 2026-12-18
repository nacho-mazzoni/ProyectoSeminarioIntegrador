package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.request.ReceptorRequest;
import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.ComprobanteResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.ComprobanteRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.TurnoCajaService;
import com.seminario.heladeria.service.VentaMostradorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Issuing receipts end to end against PostgreSQL with ARCA mocked: a counter sale gets its CAE
 * after the commit, an unsure answer never invoices twice, a rejection can be retried with other
 * customer data and a cancelled order gets a credit note. Not {@code @Transactional}: receipts
 * are issued only after a real commit.
 */
@SpringBootTest
@ActiveProfiles("test")
@Sql("/test-seed.sql")
@TestPropertySource(properties = {
        "app.arca.cuit=20123456786", "app.arca.punto-venta=3",
        "app.arca.certificado=no-se-usa", "app.arca.clave-privada=no-se-usa"})
class EmisorComprobantesIntegrationTest {

    @MockitoBean private WsfeClient wsfe;

    @Autowired private VentaMostradorService ventaService;
    @Autowired private TurnoCajaService turnoCajaService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ComprobanteRepository comprobanteRepository;
    @Autowired private PedidoRepository pedidoRepository;
    @Autowired private EmisorComprobantes emisor;
    @Autowired private FacturacionService facturacionService;
    @Autowired private JdbcTemplate jdbc;

    private Usuario cajero;

    @BeforeEach
    void setUp() {
        cajero = usuarioRepository.findById(1L).orElseThrow();
        turnoCajaService.abrir(BigDecimal.ZERO, cajero);
    }

    @AfterEach
    void esperar() throws InterruptedException {
        // The next test's TRUNCATE must not race an issue of this one.
        assertThat(emisor.esperarQueTermine(5000)).isTrue();
    }

    private static WsfeClient.ResultadoCae aprobado(String cae) {
        return new WsfeClient.ResultadoCae(true, cae, LocalDate.now().plusDays(10), List.of(), List.of());
    }

    /** Product 3 "Palito de Crema" ($800), charged by debit card, invoiced. */
    private Pedido venderFacturado(ReceptorRequest receptor) throws InterruptedException {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(3L);
        d.setCantidad(1);
        VentaMostradorRequest r = new VentaMostradorRequest();
        r.setMetodoPago("debito");
        r.setFacturar(true);
        r.setReceptor(receptor);
        r.setDetalles(List.of(d));
        Pedido pedido = ventaService.registrarVenta(r, cajero);
        assertThat(emisor.esperarQueTermine(5000)).isTrue();
        return pedido;
    }

    private Comprobante factura(Pedido p) {
        return comprobanteRepository.findFactura(p.getIdPedido()).orElseThrow();
    }

    @Test
    void ventaFacturada_obtieneElCaeDespuesDelCommit() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenReturn(41L);
        when(wsfe.solicitarCae(any())).thenReturn(aprobado("76123456789012"));

        Pedido pedido = venderFacturado(null);

        Comprobante c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.AUTORIZADO);
        assertThat(c.getTipo()).isEqualTo(TipoComprobante.FACTURA_B);
        assertThat(c.numeroFormateado()).isEqualTo("0003-00000042");
        assertThat(c.getImporteTotal()).isEqualByComparingTo("800.00");
        assertThat(c.getImporteNeto().add(c.getImporteIva())).isEqualByComparingTo("800.00");
        assertThat(pedidoRepository.findById(pedido.getIdPedido()).orElseThrow().getFacturacion())
                .isEqualTo(FacturacionEstado.EMITIDA);

        ComprobanteResponse r = facturacionService.comprobantes(pedido.getIdPedido()).get(0);
        String json = new String(Base64.getDecoder().decode(r.qrUrl().substring(r.qrUrl().indexOf("p=") + 2)), StandardCharsets.UTF_8);
        assertThat(json).contains("\"cuit\":20123456786").contains("\"nroCmp\":42").contains("\"codAut\":76123456789012")
                .contains("\"tipoCmp\":6").contains("\"importe\":800.00");
    }

    @Test
    void respuestaIncierta_seConsultaAntesDeReintentar_nuncaFacturaDosVeces() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenReturn(41L);
        when(wsfe.solicitarCae(any())).thenThrow(new ArcaException("ARCA no respondió a tiempo", true));

        Pedido pedido = venderFacturado(null);
        Comprobante c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.ENVIANDO);
        assertThat(c.getNumero()).isEqualTo(42L);

        // ARCA did authorize it: the retry only looks it up.
        when(wsfe.consultar(6, 3, 42L)).thenReturn(Optional.of(aprobado("76000000000042")));
        emisor.emitir(c.getIdComprobante());

        c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.AUTORIZADO);
        assertThat(c.getCae()).isEqualTo("76000000000042");
        verify(wsfe, times(1)).solicitarCae(any());
    }

    @Test
    void respuestaIncierta_queArcaNoTiene_pideOtroNumero() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenReturn(41L);
        when(wsfe.solicitarCae(any()))
                .thenThrow(new ArcaException("ARCA no respondió a tiempo", true))
                .thenReturn(aprobado("76000000000099"));
        Pedido pedido = venderFacturado(null);

        when(wsfe.consultar(6, 3, 42L)).thenReturn(Optional.empty());
        emisor.emitir(factura(pedido).getIdComprobante());

        Comprobante c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.AUTORIZADO);
        assertThat(c.getNumero()).isEqualTo(42L);
        assertThat(c.getIntentos()).isEqualTo(2);
    }

    @Test
    void sinConexion_quedaPendienteSinNumero() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenThrow(new ArcaException("No se pudo conectar con ARCA", false));
        Pedido pedido = venderFacturado(null);
        Comprobante c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.PENDIENTE);
        assertThat(c.getNumero()).isNull();
        assertThat(c.getUltimoError()).contains("conectar");
        assertThat(c.getProximoIntento()).isAfter(java.time.Instant.now());
        // The sale itself is untouched.
        assertThat(jdbc.queryForObject("SELECT estado_pago FROM pago WHERE id_pedido = ?", String.class, pedido.getIdPedido()))
                .isEqualTo("aprobado");
    }

    @Test
    void rechazo_liberaElNumeroYSeReintentaConOtroReceptor() throws Exception {
        when(wsfe.ultimoAutorizado(anyInt(), anyInt())).thenReturn(41L);
        when(wsfe.solicitarCae(any())).thenReturn(new WsfeClient.ResultadoCae(false, null, null,
                List.of(new WsfeClient.Mensaje("10015", "DocNro invalido")), List.of()));
        Pedido pedido = venderFacturado(null);
        Comprobante c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.RECHAZADO);
        assertThat(c.getNumero()).isNull();
        assertThat(c.getUltimoError()).contains("DocNro invalido");

        // Retried as an "A" invoice for a registered business.
        when(wsfe.solicitarCae(any())).thenReturn(aprobado("76000000000001"));
        ReceptorRequest empresa = new ReceptorRequest();
        empresa.setCondicionIva("RESPONSABLE_INSCRIPTO");
        empresa.setDocTipo("CUIT");
        empresa.setDocNumero("30712345671");
        empresa.setNombre("Kiosco SA");
        facturacionService.reintentar(c.getIdComprobante(), empresa);
        assertThat(emisor.esperarQueTermine(5000)).isTrue();

        c = factura(pedido);
        assertThat(c.getEstado()).isEqualTo(ComprobanteEstado.AUTORIZADO);
        assertThat(c.getTipo()).isEqualTo(TipoComprobante.FACTURA_A);
        assertThat(c.getDocNro()).isEqualTo(30712345671L);
        verify(wsfe).ultimoAutorizado(3, 1);
    }

    @Test
    void pedidoCancelado_conFacturaAutorizada_emiteNotaDeCredito() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenReturn(41L);
        when(wsfe.ultimoAutorizado(3, 8)).thenReturn(7L);
        when(wsfe.solicitarCae(any())).thenReturn(aprobado("76000000000042"));
        Pedido pedido = venderFacturado(null);

        jdbc.update("INSERT INTO historial_estado (fecha_hora, estado, notas, id_pedido) VALUES (now(), 'CANCELADO', 'test', ?)",
                pedido.getIdPedido());
        emisor.pedidoCancelado(pedido.getIdPedido());
        assertThat(emisor.esperarQueTermine(5000)).isTrue();

        Comprobante nc = comprobanteRepository.findNotaCredito(pedido.getIdPedido()).orElseThrow();
        assertThat(nc.getTipo()).isEqualTo(TipoComprobante.NOTA_CREDITO_B);
        assertThat(nc.getEstado()).isEqualTo(ComprobanteEstado.AUTORIZADO);
        assertThat(nc.numeroFormateado()).isEqualTo("0003-00000008");
        verify(wsfe).solicitarCae(argThat(s -> s.cbteTipo() == 8 && s.asociado() != null
                && s.asociado().numero() == 42 && s.asociado().cbteTipo() == 6));

        // Cancelling again never issues a second credit note.
        emisor.pedidoCancelado(pedido.getIdPedido());
        assertThat(emisor.esperarQueTermine(5000)).isTrue();
        assertThat(comprobanteRepository.findByPedidoIdPedidoOrderByIdComprobanteAsc(pedido.getIdPedido())).hasSize(2);
    }

    @Test
    void pedidoCancelado_antesDeEmitir_anulaLaFactura() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenThrow(new ArcaException("No se pudo conectar con ARCA", false));
        Pedido pedido = venderFacturado(null);
        emisor.pedidoCancelado(pedido.getIdPedido());
        assertThat(emisor.esperarQueTermine(5000)).isTrue();
        assertThat(factura(pedido).getEstado()).isEqualTo(ComprobanteEstado.ANULADO);
        assertThat(comprobanteRepository.findNotaCredito(pedido.getIdPedido())).isEmpty();
    }

    @Test
    void esquema_unNumeroSeUsaUnaSolaVez() throws Exception {
        when(wsfe.ultimoAutorizado(3, 6)).thenReturn(41L);
        when(wsfe.solicitarCae(any())).thenReturn(aprobado("76000000000042"));
        venderFacturado(null);
        // ARCA (mocked) says "last = 41" again: the unique index refuses a second 42 before asking for a CAE.
        Pedido segunda = venderFacturado(null);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM comprobante WHERE numero = 42", Long.class)).isEqualTo(1);
        assertThat(factura(segunda).getEstado()).isEqualTo(ComprobanteEstado.PENDIENTE);
        verify(wsfe, times(1)).solicitarCae(any());
    }
}
