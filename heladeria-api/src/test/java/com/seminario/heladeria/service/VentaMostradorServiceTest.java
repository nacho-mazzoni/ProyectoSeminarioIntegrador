package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Counter sales (Mockito, no database): they reuse the online order rules (ArmadoPedido),
 * are born ENTREGADO with an approved payment and compute the change for cash.
 */
@ExtendWith(MockitoExtension.class)
class VentaMostradorServiceTest {

    @Mock private PedidoRepository pedidoRepository;
    @Mock private HistorialEstadoRepository historialEstadoRepository;
    @Mock private org.springframework.context.ApplicationEventPublisher publisher;
    @Mock private PagoRepository pagoRepository;
    @Mock private ProductoRepository productoRepository;
    @Mock private SaborRepository saborRepository;
    @Mock private AdicionalRepository adicionalRepository;
    @Mock private PromocionRepository promocionRepository;
    @Mock private DetallePedidoRepository detallePedidoRepository;
    @Mock private StockService stockService;
    @Mock private PedidoService pedidoService;
    @Mock private TurnoCajaService turnoCajaService;
    @Mock private com.seminario.heladeria.facturacion.FacturacionService facturacionService;

    private VentaMostradorService service;
    private Usuario cajero;
    private Producto cucurucho;
    private Sabor chocolate;
    private Sabor vainilla;

    @BeforeEach
    void setUp() {
        ArmadoPedido armadoPedido = new ArmadoPedido(productoRepository, saborRepository, adicionalRepository,
                promocionRepository, detallePedidoRepository, stockService);
        EstadoPedidoRegistro registro = new EstadoPedidoRegistro(historialEstadoRepository, publisher);
        PagoService pagoService = new PagoService(pagoRepository, historialEstadoRepository, null, stockService,
                registro, "", "", 30);
        service = new VentaMostradorService(pedidoRepository, registro, armadoPedido,
                pagoService, pedidoService, turnoCajaService, facturacionService);
        lenient().when(turnoCajaService.turnoAbiertoParaVenta()).thenReturn(new TurnoCaja());

        Rol rol = new Rol();
        rol.setNombreRol("Cajero");
        cajero = new Usuario();
        cajero.setIdUsuario(7L);
        cajero.setEmail("cajero@rumba.com");
        cajero.setRol(rol);

        Categoria helados = new Categoria();
        helados.setRequiereSabores(true);

        chocolate = sabor(1L, "Chocolate");
        vainilla = sabor(2L, "Vainilla");

        cucurucho = new Producto();
        cucurucho.setIdProducto(10L);
        cucurucho.setNombre("Cucurucho");
        cucurucho.setPrecioBase(new BigDecimal("1000.00"));
        cucurucho.setPrecioPorBocha(new BigDecimal("400.00"));
        cucurucho.setMaxSabores(3);
        cucurucho.setMaxBochas(2);
        cucurucho.setStockEnvases(10);
        cucurucho.setCategoria(helados);
        cucurucho.setSabores(Set.of(chocolate, vainilla));
    }

    @Test
    void ventaEnEfectivo_quedaEntregadaConPagoAprobadoYVuelto() {
        stubPersistencia();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        VentaMostradorRequest request = venta("efectivo", "5000", detalleBochas(10L, 2, 2));

        Pedido pedido = service.registrarVenta(request, cajero);

        // (1000 base + 1 extra scoop * 400) * 2
        assertThat(pedido.getTotal()).isEqualByComparingTo("2800.00");
        assertThat(pedido.getCanal()).isEqualTo(CanalVenta.MOSTRADOR);
        assertThat(pedido.getCliente()).isNull();
        assertThat(pedido.getVendedor()).isSameAs(cajero);
        assertThat(pedido.getMetodoEntrega()).isEqualTo("retiro");
        verify(stockService).descontar(any(), eq(request.getDetalles()));
        ArgumentCaptor<DetallePedido> linea = ArgumentCaptor.forClass(DetallePedido.class);
        verify(detallePedidoRepository).save(linea.capture());
        assertThat(linea.getValue().getCantidadBochas()).isEqualTo(2);
        assertThat(linea.getValue().getSabores()).isEmpty();

        ArgumentCaptor<HistorialEstado> historial = ArgumentCaptor.forClass(HistorialEstado.class);
        verify(historialEstadoRepository).save(historial.capture());
        assertThat(historial.getValue().getEstado()).isEqualTo("ENTREGADO");
        assertThat(historial.getValue().getOperador()).isSameAs(cajero);

        Pago pago = pagoGuardado();
        assertThat(pago.getMetodoPago()).isEqualTo("efectivo");
        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        assertThat(pago.getMonto()).isEqualByComparingTo("2800.00");
        assertThat(pago.getMontoRecibido()).isEqualByComparingTo("5000.00");

        PedidoResponse response = PedidoResponse.from(pedido);
        response.setPago(pago);
        assertThat(response.getVuelto()).isEqualByComparingTo("2200.00");
        assertThat(response.getCliente()).isNull();
        assertThat(response.getVendedor()).isEqualTo("cajero@rumba.com");
        assertThat(response.getCanal()).isEqualTo("MOSTRADOR");
    }

    @Test
    void sinTurnoAbierto_laVentaSeRechazaYNoSeGuardaNada() {
        when(turnoCajaService.turnoAbiertoParaVenta())
                .thenThrow(new BusinessRuleException("Abrí la caja antes de registrar ventas"));

        assertThatThrownBy(() -> service.registrarVenta(venta("debito", null, detalleBochas(10L, 1, 1)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Abrí la caja");
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void laVentaQuedaAsociadaAlTurnoAbierto() {
        stubPersistencia();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));
        TurnoCaja turno = new TurnoCaja();
        when(turnoCajaService.turnoAbiertoParaVenta()).thenReturn(turno);

        Pedido pedido = service.registrarVenta(venta("debito", null, detalleBochas(10L, 1, 1)), cajero);

        assertThat(pedido.getTurno()).isSameAs(turno);
    }

    @Test
    void ventaConDebito_registraElTotalComoRecibidoSinVuelto() {
        stubPersistencia();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        Pedido pedido = service.registrarVenta(venta(" DEBITO ", null, detalleBochas(10L, 1, 1)), cajero);

        Pago pago = pagoGuardado();
        assertThat(pago.getMetodoPago()).isEqualTo("debito");
        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        assertThat(pago.getMontoRecibido()).isEqualByComparingTo(pedido.getTotal());
    }

    @Test
    void efectivoInsuficiente_falla() {
        stubPedidoGuardado();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", "500", detalleBochas(10L, 1, 1)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no alcanza");
        verify(pagoRepository, never()).save(any());
    }

    @Test
    void efectivoSinMontoRecibido_fallaAntesDeTocarLaBase() {
        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", null, detalle(10L, 1, 1L)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("monto recibido");
        verifyNoInteractions(pedidoRepository, stockService);
    }

    @Test
    void mercadoPagoNoSeAceptaEnElMostrador() {
        assertThatThrownBy(() -> service.registrarVenta(venta("mercado_pago", null, detalle(10L, 1, 1L)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Medio de pago");
        verifyNoInteractions(pedidoRepository);
    }

    @Test
    void respetaElMaximoDeBochas() {
        stubPedidoGuardado();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        // maxBochas = 2: three scoops are rejected
        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", "9000", detalleBochas(10L, 1, 3)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Máximo 2 bochas");
        verify(stockService, never()).descontar(any(), any());
    }

    @Test
    void conBochaUnicaNoSumaPrecioPorBocha() {
        stubPersistencia();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        Pedido pedido = service.registrarVenta(venta("efectivo", "1000", detalleBochas(10L, 1, 1)), cajero);

        assertThat(pedido.getTotal()).isEqualByComparingTo("1000.00");
    }

    @Test
    void sinCantidadDeBochas_seRechazaUnCucurucho() {
        stubPedidoGuardado();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", "9000", detalle(10L, 1)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cuántas bochas");
        verify(stockService, never()).descontar(any(), any());
    }

    @Test
    void enElMostradorNoSeAdmitenGustos() {
        stubPedidoGuardado();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));

        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", "9000", detalle(10L, 1, 1L)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("gustos se cargan después");
        verify(stockService, never()).descontar(any(), any());
    }

    @Test
    void productoSinBochasSeVendeSinDatosExtra() {
        stubPersistencia();
        Producto pote = new Producto();
        pote.setIdProducto(11L);
        pote.setNombre("Pote 1 Kg");
        pote.setPrecioBase(new BigDecimal("12000.00"));
        pote.setMaxSabores(4);
        pote.setStockEnvases(5);
        Categoria potes = new Categoria();
        potes.setRequiereSabores(true);
        pote.setCategoria(potes);
        when(productoRepository.findById(11L)).thenReturn(Optional.of(pote));

        Pedido pedido = service.registrarVenta(venta("efectivo", "12000", detalle(11L, 1)), cajero);

        assertThat(pedido.getTotal()).isEqualByComparingTo("12000.00");
        ArgumentCaptor<DetallePedido> linea = ArgumentCaptor.forClass(DetallePedido.class);
        verify(detallePedidoRepository).save(linea.capture());
        assertThat(linea.getValue().getCantidadBochas()).isNull();
    }

    @Test
    void sinStock_seRelanzaParaRevertirLaVenta() {
        stubPedidoGuardado();
        when(productoRepository.findById(10L)).thenReturn(Optional.of(cucurucho));
        doThrow(new BusinessRuleException("Stock insuficiente para: Cucurucho")).when(stockService).descontar(any(), any());

        assertThatThrownBy(() -> service.registrarVenta(venta("efectivo", "5000", detalleBochas(10L, 1, 1)), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Stock insuficiente");
        verify(pagoRepository, never()).save(any());
    }

    @Test
    void respuestaDePedidoOnlineConservaElCliente() {
        Usuario usuario = new Usuario();
        usuario.setEmail("cliente@test.com");
        Cliente cliente = new Cliente();
        cliente.setIdUsuario(2L);
        cliente.setUsuario(usuario);
        Pedido pedido = new Pedido();
        pedido.setCliente(cliente);

        PedidoResponse response = PedidoResponse.from(pedido);

        assertThat(response.getCliente()).isEqualTo("cliente@test.com");
        assertThat(response.getCanal()).isEqualTo("ONLINE");
        assertThat(response.getVendedor()).isNull();
        assertThat(response.getVuelto()).isNull();
        assertThat(pedido.perteneceA(2L)).isTrue();
        assertThat(new Pedido().perteneceA(2L)).isFalse();
    }

    // ---- helpers ---------------------------------------------------------

    private void stubPedidoGuardado() {
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private void stubPersistencia() {
        stubPedidoGuardado();
        when(pagoRepository.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Pago pagoGuardado() {
        ArgumentCaptor<Pago> captor = ArgumentCaptor.forClass(Pago.class);
        verify(pagoRepository).save(captor.capture());
        return captor.getValue();
    }

    private static Sabor sabor(Long id, String nombre) {
        Sabor s = new Sabor();
        s.setIdSabor(id);
        s.setNombre(nombre);
        s.setDisponible(true);
        return s;
    }

    private static VentaMostradorRequest venta(String metodo, String recibido, PedidoRequest.DetalleRequest... detalles) {
        VentaMostradorRequest r = new VentaMostradorRequest();
        r.setMetodoPago(metodo);
        r.setFacturar(false);
        r.setMontoRecibido(recibido == null ? null : new BigDecimal(recibido));
        r.setDetalles(List.of(detalles));
        return r;
    }

    private static PedidoRequest.DetalleRequest detalleBochas(Long idProducto, int cantidad, int bochas) {
        PedidoRequest.DetalleRequest d = detalle(idProducto, cantidad);
        d.setCantidadBochas(bochas);
        return d;
    }

    private static PedidoRequest.DetalleRequest detalle(Long idProducto, int cantidad, Long... sabores) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(List.of(sabores));
        d.setIdsAdicional(List.of());
        return d;
    }
}
