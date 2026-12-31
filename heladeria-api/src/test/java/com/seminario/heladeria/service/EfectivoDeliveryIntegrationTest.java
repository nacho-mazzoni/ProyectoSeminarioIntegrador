package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.dto.response.TurnoCajaResponse;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.ClienteRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CP-35 (plan_pruebas.md): a web delivery in cash is prepared unpaid and joins the till when it is delivered. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class EfectivoDeliveryIntegrationTest {

    private static final long PALITO = 3L; // $800; Zona Norte costs $500

    @Autowired private PedidoService pedidoService;
    @Autowired private AdminService adminService;
    @Autowired private TurnoCajaService turnoService;
    @Autowired private ClienteRepository clienteRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private EntityManager entityManager;

    private Usuario cajero;
    private long id;

    @BeforeEach
    void pedir() {
        cajero = usuarioRepository.findById(1L).orElseThrow();
        turnoService.abrir(new BigDecimal("1000"), cajero);
        id = nuevoPedido();
    }

    private long nuevoPedido() {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(PALITO);
        d.setCantidad(1);
        d.setIdsSabor(List.of(1L));
        PedidoRequest request = new PedidoRequest();
        request.setMetodoEntrega("delivery");
        request.setIdDireccion(1L);
        request.setMetodoPago("efectivo");
        request.setDetalles(List.of(d));
        long nuevo = pedidoService.crear(clienteRepository.findById(2L).orElseThrow(), request).getIdPedido();
        entityManager.flush();
        return nuevo;
    }

    private PedidoResponse pasarA(String estado) {
        CambioEstadoRequest request = new CambioEstadoRequest();
        request.setEstado(estado);
        request.setMotivo("CANCELADO".equals(estado) ? "No había nadie" : null);
        PedidoResponse r = adminService.cambiarEstadoPedido(id, request, cajero);
        entityManager.flush();
        return r;
    }

    private static String estado(PedidoResponse p) {
        return p.getHistorial().get(p.getHistorial().size() - 1).getEstado();
    }

    private TurnoCajaResponse turno() {
        return turnoService.actual().orElseThrow();
    }

    private int stock() {
        return productoRepository.findById(PALITO).orElseThrow().getStockEnvases();
    }

    @Test
    void sePreparaSinPagar_yElEfectivoEntraALaCajaAlEntregar() {
        assertThatThrownBy(() -> pasarA("PAGADO")).as("todavía nadie cobró").isInstanceOf(BusinessRuleException.class);

        assertThat(estado(adminService.tomarPedido(id, cajero))).isEqualTo("EN_PREPARACION");
        assertThat(pasarA("EN_CAMINO").getEstadoPago()).isEqualTo("pendiente");
        assertThat(turno().efectivoEsperado()).isEqualByComparingTo("1000");

        PedidoResponse entregado = pasarA("ENTREGADO");

        assertThat(entregado.getEstadoPago()).isEqualTo("aprobado");
        assertThat(turno().ventasEfectivo()).isEqualByComparingTo("1300");
        assertThat(turno().efectivoEsperado()).isEqualByComparingTo("2300");
    }

    @Test
    void conLaCajaCerrada_noSeEntrega_yElEfectivoVaAlTurnoSiguiente() {
        pasarA("EN_PREPARACION");
        pasarA("EN_CAMINO");
        turnoService.cerrar(new BigDecimal("1000"), null, cajero);
        entityManager.flush();

        assertThatThrownBy(() -> pasarA("ENTREGADO")).hasMessageContaining("Abrí la caja antes de entregar");

        turnoService.abrir(BigDecimal.ZERO, cajero);
        pasarA("ENTREGADO");
        assertThat(turno().efectivoEsperado()).isEqualByComparingTo("1300");
    }

    @Test
    void siNadiePagaEnLaPuerta_elLocalLoCancela_yElStockVuelve() {
        int stock = stock();
        pasarA("EN_PREPARACION");
        pasarA("EN_CAMINO");
        assertThatThrownBy(() -> pedidoService.cancelar(pedidoService.findById(id)))
                .as("el cliente no puede cancelar lo que ya salió").isInstanceOf(BusinessRuleException.class);

        PedidoResponse cancelado = pasarA("CANCELADO");

        assertThat(cancelado.getEstadoPago()).isEqualTo("cancelado");
        assertThat(stock()).isEqualTo(stock + 1);
        assertThat(turno().efectivoEsperado()).isEqualByComparingTo("1000");
    }

    @Test
    void losPedidosSinTomarTienenTope() {
        for (int i = 1; i < 5; i++) nuevoPedido();
        assertThatThrownBy(this::nuevoPedido).hasMessageContaining("5 pedidos sin confirmar");
        adminService.tomarPedido(id, cajero);
        entityManager.flush();
        assertThat(nuevoPedido()).isPositive();
    }
}
