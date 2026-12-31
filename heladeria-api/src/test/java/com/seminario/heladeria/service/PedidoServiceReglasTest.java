package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Pure unit tests (Mockito, no database) for order pricing and validation rules.
 */
@ExtendWith(MockitoExtension.class)
class PedidoServiceReglasTest {

    @Mock private PedidoRepository pedidoRepository;
    @Mock private DetallePedidoRepository detallePedidoRepository;
    @Mock private ProductoRepository productoRepository;
    @Mock private SaborRepository saborRepository;
    @Mock private AdicionalRepository adicionalRepository;
    @Mock private PromocionRepository promocionRepository;
    @Mock private DireccionService direccionService;
    @Mock private HistorialEstadoRepository historialEstadoRepository;
    @Mock private org.springframework.context.ApplicationEventPublisher publisher;
    @Mock private PagoService pagoService;
    @Mock private StockService stockService;
    @Mock private TiendaOnlineService tiendaOnline;

    private PedidoService pedidoService;

    private Cliente cliente;
    private Producto producto;

    @BeforeEach
    void setUp() {
        armarServicio("ALIAS.DE.PRUEBA");

        cliente = new Cliente();
        cliente.setIdUsuario(1L);

        Categoria categoria = new Categoria();
        categoria.setRequiereSabores(false);

        producto = new Producto();
        producto.setIdProducto(10L);
        producto.setNombre("Cucurucho");
        producto.setPrecioBase(new BigDecimal("1000.00"));
        producto.setStockEnvases(5);
        producto.setMaxSabores(3);
        producto.setCategoria(categoria);
    }

    private void armarServicio(String alias) {
        // Real ArmadoPedido (the rules under test) over mocked repositories.
        ArmadoPedido armadoPedido = new ArmadoPedido(productoRepository, saborRepository, adicionalRepository,
                promocionRepository, detallePedidoRepository, stockService);
        pedidoService = new PedidoService(pedidoRepository, detallePedidoRepository, direccionService,
                historialEstadoRepository, pagoService, stockService, armadoPedido,
                new EstadoPedidoRegistro(historialEstadoRepository, publisher),
                new DatosTransferencia(alias, "", "", "+12025550123"), tiendaOnline);
    }

    @Test
    void transferenciaSinCuentaConfigurada_seRechaza() {
        armarServicio("");
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("retiro");
        request.setMetodoPago("transferencia");
        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("no está disponible");
        verifyNoInteractions(stockService);
    }

    // ---- pricing ---------------------------------------------------------

    @Test
    void precioUnitario_sumaAdicionalesYBochasExtra() {
        producto.setMaxBochas(3);
        producto.setPrecioPorBocha(new BigDecimal("300.00"));

        BigDecimal precio = ArmadoPedido.calcularPrecioUnitario(producto, 3, new BigDecimal("150.00"));

        // 1000 base + 2 extra scoops * 300 + 150 add-ons
        assertThat(precio).isEqualByComparingTo("1750.00");
    }

    @Test
    void total_aplicaDescuentoRedondeadoYEnvio() {
        Promocion promo = new Promocion();
        promo.setPorcDesc(new BigDecimal("15"));
        ZonaEnvio zona = new ZonaEnvio();
        zona.setCostoEnvio(new BigDecimal("500.00"));
        Direccion direccion = new Direccion();
        direccion.setZonaEnvio(zona);

        BigDecimal total = ArmadoPedido.calcularTotal(new BigDecimal("1333.33"), promo, "delivery", direccion);

        // 1333.33 - 200.00 (15%, HALF_UP) + 500
        assertThat(total).isEqualByComparingTo("1633.33");
        assertThat(total.scale()).isEqualTo(2);
    }

    @Test
    void crear_cobraAdicionalesYDescuentaStock() {
        producto.setGramosPorUnidad(500); // a pote
        Adicional salsa = new Adicional();
        salsa.setIdAdicional(7L);
        salsa.setNombre("Salsa");
        salsa.setPrecioExtra(new BigDecimal("200.00"));
        salsa.setDisponible(true);

        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));
        when(adicionalRepository.findById(7L)).thenReturn(Optional.of(salsa));

        PedidoRequest request = request("retiro", null, detalle(10L, 2, List.of(), List.of(7L)));

        Pedido pedido = pedidoService.crear(cliente, request);

        // (1000 + 200) * 2
        assertThat(pedido.getTotal()).isEqualByComparingTo("2400.00");
        assertThat(pedido.getNumeroSeguimiento()).startsWith("RH-");
        verify(stockService).descontar(any(), eq(request.getDetalles()));
        verify(pagoService).crearPagoTransferencia(pedido);
    }

    // ---- validations -----------------------------------------------------

    @Test
    void crear_conDireccionDeOtroCliente_falla() {
        Cliente otro = new Cliente();
        otro.setIdUsuario(99L);
        Direccion ajena = new Direccion();
        ajena.setCliente(otro);
        when(direccionService.findById(5L)).thenReturn(ajena);

        PedidoRequest request = request("delivery", 5L, detalle(10L, 1, List.of(), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no pertenece");
        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void crear_deliverySinDireccion_falla() {
        PedidoRequest request = request("delivery", null, detalle(10L, 1, List.of(), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("dirección");
    }

    @Test
    void crear_retiroConDireccion_falla() {
        PedidoRequest request = request("retiro", 5L, detalle(10L, 1, List.of(), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("retiro");
    }

    @Test
    void crear_metodoDePagoInvalido_falla() {
        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(), List.of()));
        request.setMetodoPago("bitcoin");

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("pago");
    }

    @Test
    void crear_retiroEnEfectivo_falla() {
        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(), List.of()));
        request.setMetodoPago("efectivo");

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("se pagan por transferencia");
        verify(pagoService, never()).crearPagoEfectivo(any());
    }

    @Test
    void crear_deliveryEnEfectivo_seAceptaSinTransferenciaConfigurada() {
        armarServicio("");
        Direccion propia = new Direccion();
        propia.setCliente(cliente);
        ZonaEnvio zona = new ZonaEnvio();
        zona.setCostoEnvio(new BigDecimal("500"));
        propia.setZonaEnvio(zona);
        when(direccionService.findById(5L)).thenReturn(propia);
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));
        PedidoRequest request = request("delivery", 5L, detalle(10L, 1, List.of(), List.of()));
        request.setMetodoPago("efectivo");

        Pedido pedido = pedidoService.crear(cliente, request);

        verify(pagoService).crearPagoEfectivo(pedido);
    }

    @Test
    void crear_conMercadoPagoApagado_falla() {
        for (String entrega : List.of("retiro", "delivery")) {
            PedidoRequest request = request(entrega, null, detalle(10L, 1, List.of(), List.of()));
            request.setMetodoPago("mercado_pago");
            assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("elegí transferencia");
        }
        verify(pagoService, never()).crearPagoConMP(any());
    }

    @Test
    void crear_conPromocionVencida_falla() {
        when(promocionRepository.findVigenteByCodigo(eq("VIEJA"), any(Instant.class))).thenReturn(Optional.empty());

        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(), List.of()));
        request.setCodigoPromocion(" vieja ");

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("vigencia");
    }

    @Test
    void crear_productoInactivo_falla() {
        producto.setActivo(false);
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));

        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no está disponible");
        verify(stockService, never()).descontar(any(), any());
    }

    @Test
    void crear_conSaborNoDisponible_falla() {
        producto.getCategoria().setRequiereSabores(true);
        Sabor agotado = new Sabor();
        agotado.setIdSabor(3L);
        agotado.setNombre("Dulce de leche");
        agotado.setDisponible(false);

        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));
        when(saborRepository.findById(3L)).thenReturn(Optional.of(agotado));

        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(3L), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no está disponible");
    }

    @Test
    void crear_saboresRepetidosOExcesoDeSabores_falla() {
        producto.getCategoria().setRequiereSabores(true);
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));

        PedidoRequest repetidos = request("retiro", null, detalle(10L, 1, List.of(1L, 1L), List.of()));
        assertThatThrownBy(() -> pedidoService.crear(cliente, repetidos))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("repetidos");

        PedidoRequest demasiados = request("retiro", null, detalle(10L, 1, List.of(1L, 2L, 3L, 4L), List.of()));
        assertThatThrownBy(() -> pedidoService.crear(cliente, demasiados))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Máximo 3 sabores");
    }

    @Test
    void crear_saboresEnProductoQueNoLosAdmite_falla() {
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));

        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(1L), List.of()));

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no admite sabores");
    }

    @Test
    void crear_errorDeMercadoPago_seRelanzaParaRevertirTodo() {
        pedidoService.setMercadoPagoOnline(true);
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));
        when(pagoService.crearPagoConMP(any())).thenThrow(new BusinessRuleException("No se pudo iniciar el pago"));

        PedidoRequest request = request("retiro", null, detalle(10L, 1, List.of(), List.of()));
        request.setMetodoPago("mercado_pago");

        assertThatThrownBy(() -> pedidoService.crear(cliente, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("No se pudo iniciar el pago");
    }

    // ---- helpers ---------------------------------------------------------

    private static PedidoRequest request(String entrega, Long idDireccion, PedidoRequest.DetalleRequest... detalles) {
        PedidoRequest r = new PedidoRequest();
        r.setMetodoEntrega(entrega);
        r.setIdDireccion(idDireccion);
        r.setMetodoPago("transferencia");
        r.setDetalles(List.of(detalles));
        return r;
    }

    private static PedidoRequest.DetalleRequest detalle(Long idProducto, int cantidad,
                                                        List<Long> sabores, List<Long> adicionales) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(sabores);
        d.setIdsAdicional(adicionales);
        return d;
    }
}
