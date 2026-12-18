package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.request.RegistroGustosRequest;
import com.seminario.heladeria.dto.request.VentaMostradorRequest;
import com.seminario.heladeria.dto.response.GustoPendienteResponse;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Flavours of counter sales against PostgreSQL: the sale takes only packaging, the flavours are
 * registered afterwards (that is when the buckets go down), once, and a cancellation gives it back.
 *
 * <p>Seed: product 5 is turned into a cone (max 2 scoops, 220 g each); product 2 is a 1 kg pot;
 * product 3 does not consume flavours. Chocolate (1) 50 000 g, Vainilla (2) 40 000 g.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class GustosMostradorIntegrationTest {

    @Autowired private TurnoCajaService turnoCajaService;
    @Autowired private VentaMostradorService ventaService;
    @Autowired private GustosMostradorService gustosService;
    @Autowired private StockService stockService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private SaborRepository saborRepository;
    @Autowired private DetallePedidoRepository detallePedidoRepository;
    @Autowired private MovimientoStockRepository movimientoRepository;
    @Autowired private EntityManager entityManager;

    private Usuario cajero;

    @BeforeEach
    void setUp() {
        cajero = usuarioRepository.findById(1L).orElseThrow();
        turnoCajaService.abrir(BigDecimal.ZERO, cajero);
        Producto cucurucho = productoRepository.findById(5L).orElseThrow();
        cucurucho.setMaxBochas(2);
        cucurucho.setGramosPorBocha(220);
        cucurucho.setPrecioPorBocha(new BigDecimal("400.00"));
        productoRepository.saveAndFlush(cucurucho);
    }

    private Pedido vender(long idProducto, int cantidad, Integer bochas) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setCantidadBochas(bochas);
        VentaMostradorRequest request = new VentaMostradorRequest();
        request.setMetodoPago("debito");
        request.setFacturar(false);
        request.setDetalles(List.of(d));
        return ventaService.registrarVenta(request, cajero);
    }

    private DetallePedido linea(Pedido pedido) {
        return detallePedidoRepository.findByPedidoIdPedido(pedido.getIdPedido()).get(0);
    }

    private static RegistroGustosRequest gustos(long... idYBochas) {
        List<RegistroGustosRequest.Gusto> lista = new ArrayList<>();
        for (int i = 0; i < idYBochas.length; i += 2) {
            RegistroGustosRequest.Gusto g = new RegistroGustosRequest.Gusto();
            g.setIdSabor(idYBochas[i]);
            g.setBochas((int) idYBochas[i + 1]);
            lista.add(g);
        }
        RegistroGustosRequest r = new RegistroGustosRequest();
        r.setGustos(lista);
        return r;
    }

    private int gramos(long idSabor) {
        entityManager.flush();
        entityManager.clear();
        return saborRepository.findById(idSabor).orElseThrow().getStockGramos();
    }

    @Test
    void laVenta_noDescuentaSaboresYQuedaPendiente() {
        Pedido pedido = vender(5, 2, 2);

        assertThat(pedido.getTotal()).isEqualByComparingTo("7200.00"); // (3200 + 400) * 2
        DetallePedido linea = linea(pedido);
        assertThat(linea.getGustosEstado()).isEqualTo(GustosEstado.PENDIENTE);
        assertThat(linea.getCantidadBochas()).isEqualTo(2);
        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThat(productoRepository.findById(5L).orElseThrow().getStockEnvases()).isEqualTo(6);

        List<GustoPendienteResponse> pendientes = gustosService.pendientes();
        assertThat(pendientes).hasSize(1);
        assertThat(pendientes.get(0).getTipoConsumo()).isEqualTo("BOCHA");
        assertThat(pendientes.get(0).getBochasTotales()).isEqualTo(4);
        assertThat(pendientes.get(0).getNumeroSeguimiento()).isEqualTo(pedido.getNumeroSeguimiento());
    }

    @Test
    void registrar_descuentaLosGramosDeCadaGustoYCierraLaLinea() {
        Pedido pedido = vender(5, 2, 2);
        Long idDetalle = linea(pedido).getIdDetalle();

        PedidoResponse respuesta = gustosService.registrar(idDetalle, gustos(1, 3, 2, 1), cajero);

        assertThat(gramos(1L)).isEqualTo(50_000 - 3 * 220);
        assertThat(gramos(2L)).isEqualTo(40_000 - 220);
        assertThat(respuesta.getDetalles().get(0).getGustosEstado()).isEqualTo("REGISTRADO");
        assertThat(respuesta.getDetalles().get(0).getSabores()).containsExactlyInAnyOrder("Chocolate", "Vainilla");
        assertThat(gustosService.pendientes()).isEmpty();
        assertThat(movimientoRepository.findByPedidoIdPedidoAndTipo(pedido.getIdPedido(), TipoMovimiento.VENTA))
                .filteredOn(m -> m.getSabor() != null)
                .extracting(MovimientoStock::getCantidad)
                .containsExactlyInAnyOrder(-660, -220);
    }

    @Test
    void registrar_exigeRepartirExactamenteLasBochasVendidas() {
        Long idDetalle = linea(vender(5, 2, 2)).getIdDetalle();

        assertThatThrownBy(() -> gustosService.registrar(idDetalle, gustos(1, 3), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exactamente 4 bochas");
        assertThatThrownBy(() -> gustosService.registrar(idDetalle, gustos(1, 4, 2, 1), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exactamente 4 bochas");
        assertThat(gramos(1L)).isEqualTo(50_000);
    }

    @Test
    void registrar_unaSolaVez() {
        Long idDetalle = linea(vender(5, 1, 2)).getIdDetalle();
        gustosService.registrar(idDetalle, gustos(1, 2), cajero);

        assertThatThrownBy(() -> gustosService.registrar(idDetalle, gustos(2, 2), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ya fueron registrados");
        assertThat(gramos(2L)).isEqualTo(40_000);
    }

    @Test
    void registrar_sinStockDeUnGusto_noDejaNadaAMedias() {
        saborRepository.findById(2L).map(s -> { s.setStockGramos(100); return saborRepository.saveAndFlush(s); });
        Long idDetalle = linea(vender(5, 1, 2)).getIdDetalle();

        assertThatThrownBy(() -> gustosService.registrar(idDetalle, gustos(1, 1, 2, 1), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Stock insuficiente");
    }

    @Test
    void registrar_noAceptaGustosFueraDelProducto() {
        Long idDetalle = linea(vender(2, 1, null)).getIdDetalle(); // pote 1 kg: no admite el sabor 5

        assertThatThrownBy(() -> gustosService.registrar(idDetalle, gustos(5, 1), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no está disponible");
    }

    @Test
    void pote_repartePesoEnProporcionALasPartes() {
        Pedido pedido = vender(2, 1, null);
        Long idDetalle = linea(pedido).getIdDetalle();
        assertThat(gustosService.pendientes().get(0).getTipoConsumo()).isEqualTo("PESO");

        gustosService.registrar(idDetalle, gustos(1, 2, 2, 1), cajero);

        // 1000 g in shares 2:1 -> 666 + 333, the remaining gram goes to the first flavour
        assertThat(gramos(1L)).isEqualTo(50_000 - 667);
        assertThat(gramos(2L)).isEqualTo(40_000 - 333);
    }

    @Test
    void omitir_cierraLaLineaSinMoverStockYPideMotivo() {
        Pedido pedido = vender(5, 1, 1);
        Long idDetalle = linea(pedido).getIdDetalle();

        assertThatThrownBy(() -> gustosService.omitir(idDetalle, "  ", cajero))
                .isInstanceOf(BusinessRuleException.class);
        gustosService.omitir(idDetalle, "Se regaló", cajero);

        assertThat(gustosService.pendientes()).isEmpty();
        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThatThrownBy(() -> gustosService.omitir(idDetalle, "otra vez", cajero))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void productoSinSabores_noTieneGustosPendientes() {
        Pedido pedido = vender(3, 1, null); // palito: solo envases

        assertThat(linea(pedido).getGustosEstado()).isEqualTo(GustosEstado.NO_APLICA);
        assertThat(gustosService.pendientes()).isEmpty();
        assertThatThrownBy(() -> gustosService.registrar(linea(pedido).getIdDetalle(), gustos(1, 1), cajero))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no lleva gustos");
    }

    @Test
    void cancelar_reponeExactamenteLoRegistrado() {
        Pedido pedido = vender(5, 1, 2);
        gustosService.registrar(linea(pedido).getIdDetalle(), gustos(1, 1, 2, 1), cajero);
        assertThat(gramos(1L)).isEqualTo(50_000 - 220);

        stockService.reponerPedido(pedido.getIdPedido(), cajero);

        assertThat(gramos(1L)).isEqualTo(50_000);
        assertThat(gramos(2L)).isEqualTo(40_000);
        assertThat(productoRepository.findById(5L).orElseThrow().getStockEnvases()).isEqualTo(8);
    }

    @Test
    void cancelar_unaVentaConGustosPendientes_losOmite() {
        Pedido pedido = vender(5, 1, 2);

        stockService.reponerPedido(pedido.getIdPedido(), cajero);
        entityManager.flush();
        entityManager.clear();

        assertThat(gustosService.pendientes()).isEmpty();
        assertThat(detallePedidoRepository.findByPedidoIdPedido(pedido.getIdPedido()).get(0).getGustosEstado())
                .isEqualTo(GustosEstado.OMITIDO);
    }
}
