package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.CambioEstadoRequest;
import com.seminario.heladeria.dto.request.SaborRequest;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Official order flow (spec):
 * retiro:   PENDIENTE -> PAGADO -> EN_PREPARACION -> LISTO_PARA_RETIRO -> ENTREGADO
 * delivery: PENDIENTE -> PAGADO -> EN_PREPARACION -> EN_CAMINO -> ENTREGADO
 * rejected: PENDIENTE -> RECHAZADO (terminal)
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class AdminServiceTest {

    @Autowired private EntityManager entityManager;
    @Autowired private Validator validator;

    @Autowired
    private AdminService adminService;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private ProductoRepository productoRepository;

    private PedidoResponse cambiar(long idPedido, String estado) {
        return cambiar(idPedido, estado, null);
    }

    private PedidoResponse cambiar(long idPedido, String estado, String motivo) {
        CambioEstadoRequest req = new CambioEstadoRequest();
        req.setEstado(estado);
        req.setMotivo(motivo);
        return adminService.cambiarEstadoPedido(idPedido, req, null);
    }

    private static String ultimoEstado(PedidoResponse r) {
        return r.getHistorial().get(r.getHistorial().size() - 1).getEstado();
    }

    @Test
    void cambiarEstado_flujoDeliveryCompleto() {
        // Pedido 1 en test-seed es 'delivery' y está PENDIENTE
        assertThatThrownBy(() -> cambiar(1L, "EN_PREPARACION"))
                .as("no se prepara un pedido sin pagar")
                .isInstanceOf(BusinessRuleException.class);

        assertThat(ultimoEstado(cambiar(1L, "PAGADO"))).isEqualTo("PAGADO");
        assertThat(ultimoEstado(cambiar(1L, "EN_PREPARACION"))).isEqualTo("EN_PREPARACION");

        assertThatThrownBy(() -> cambiar(1L, "LISTO_PARA_RETIRO"))
                .as("un delivery no pasa por retiro")
                .isInstanceOf(BusinessRuleException.class);

        assertThat(ultimoEstado(cambiar(1L, "EN_CAMINO"))).isEqualTo("EN_CAMINO");

        assertThatThrownBy(() -> cambiar(1L, "CANCELADO", "ya salió"))
                .as("en camino no se cancela")
                .isInstanceOf(BusinessRuleException.class);

        assertThat(ultimoEstado(cambiar(1L, "ENTREGADO"))).isEqualTo("ENTREGADO");

        assertThatThrownBy(() -> cambiar(1L, "EN_CAMINO"))
                .as("ENTREGADO es terminal")
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cambiarEstado_flujoRetiroCompleto() {
        Pedido p = pedidoRepository.findById(1L).orElseThrow();
        p.setMetodoEntrega("retiro");
        pedidoRepository.save(p);

        cambiar(1L, "PAGADO");
        cambiar(1L, "EN_PREPARACION");

        assertThatThrownBy(() -> cambiar(1L, "EN_CAMINO"))
                .as("un retiro no sale en camino")
                .isInstanceOf(BusinessRuleException.class);

        assertThat(ultimoEstado(cambiar(1L, "LISTO_PARA_RETIRO"))).isEqualTo("LISTO_PARA_RETIRO");

        assertThatThrownBy(() -> cambiar(1L, "CANCELADO", "no vino"))
                .as("listo para retirar no se cancela")
                .isInstanceOf(BusinessRuleException.class);

        assertThat(ultimoEstado(cambiar(1L, "ENTREGADO"))).isEqualTo("ENTREGADO");
    }

    @Test
    void cambiarEstado_cancelarExigeMotivoYLoGuarda() {
        cambiar(1L, "PAGADO");
        cambiar(1L, "EN_PREPARACION");

        assertThatThrownBy(() -> cambiar(1L, "CANCELADO", " "))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("motivo");

        PedidoResponse response = cambiar(1L, "CANCELADO", "Sin stock de cucuruchos");

        var ultimo = response.getHistorial().get(response.getHistorial().size() - 1);
        assertThat(ultimo.getEstado()).isEqualTo("CANCELADO");
        assertThat(ultimo.getNotas()).isEqualTo("Sin stock de cucuruchos");
    }

    @Test
    void cambiarEstado_rechazadoReponeStock() {
        // Pedido 1: 2 x producto 1 (test-seed)
        int stockAntes = productoRepository.findById(1L).orElseThrow().getStockEnvases();

        assertThat(ultimoEstado(cambiar(1L, "RECHAZADO"))).isEqualTo("RECHAZADO");

        int stockDespues = productoRepository.findById(1L).orElseThrow().getStockEnvases();
        assertThat(stockDespues).isEqualTo(stockAntes + 2);

        assertThatThrownBy(() -> cambiar(1L, "PAGADO"))
                .as("RECHAZADO es terminal")
                .isInstanceOf(BusinessRuleException.class);
    }

    // --- Sabores (el stock no se edita acá) ---------------------------------------------------

    private static SaborRequest saborRequest(String nombre, boolean disponible) {
        SaborRequest r = new SaborRequest();
        r.setNombre(nombre);
        r.setGramosPorBalde(4000);
        r.setStockMinimoGramos(8000);
        r.setDisponible(disponible);
        return r;
    }

    @Test
    void crearSabor_naceSinStockYApagadoPorElSistema() {
        var r = adminService.crearSabor(saborRequest("Menta", true));

        assertThat(r.getStockGramos()).isZero();
        assertThat(r.getGramosPorBalde()).isEqualTo(4000);
        assertThat(r.getStockMinimoGramos()).isEqualTo(8000);
        assertThat(r.getDisponible()).isFalse();
        assertThat(r.getAgotadoAuto()).isTrue();
    }

    @Test
    void actualizarSabor_noTocaElStock() {
        var r = adminService.actualizarSabor(1L, saborRequest("Chocolate Amargo", true));

        assertThat(r.getNombre()).isEqualTo("Chocolate Amargo");
        assertThat(r.getGramosPorBalde()).isEqualTo(4000);
        assertThat(r.getStockGramos()).isEqualTo(50_000);
        assertThat(r.getStockBaldes()).isEqualByComparingTo("12.50");
    }

    @Test
    void actualizarSabor_editarElNombreDeUnoAgotadoNoPierdeSuMarcaAutomatica() {
        var r = adminService.actualizarSabor(4L, saborRequest("Dulce de Leche Granizado", false));

        assertThat(r.getDisponible()).isFalse();
        assertThat(r.getAgotadoAuto()).isTrue();
    }

    @Test
    void actualizarSabor_noSePuedeHabilitarUnoSinStock() {
        assertThatThrownBy(() -> adminService.actualizarSabor(4L, saborRequest("Dulce de Leche", true)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cargá producción");
    }

    @Test
    void actualizarSabor_apagarloAManoLimpiaLaMarcaAutomatica() {
        var r = adminService.actualizarSabor(1L, saborRequest("Chocolate", false));

        assertThat(r.getDisponible()).isFalse();
        assertThat(r.getAgotadoAuto()).isFalse();
    }

    @Test
    void sabor_laAparienciaSeGuardaYSePuedeVolverAAutomatica() {
        SaborRequest conColor = saborRequest("Uva", true);
        conColor.setColor("#6b3fa0");
        conColor.setConFruta(true);
        var creado = adminService.crearSabor(conColor);

        assertThat(creado.getColor()).isEqualTo("#6B3FA0");
        assertThat(creado.getConFruta()).isTrue();
        assertThat(creado.getConChips()).isFalse();
        assertThat(creado.getConVetas()).isFalse();

        // El flush valida la fila contra el CHECK de la base.
        entityManager.flush();

        var automatico = adminService.actualizarSabor(creado.getIdSabor(), saborRequest("Uva", false));
        assertThat(automatico.getColor()).isNull();
        assertThat(automatico.getConFruta()).isFalse();
    }

    @Test
    void saborRequest_rechazaUnColorQueNoEsHexadecimal() {
        SaborRequest r = saborRequest("Uva", true);
        for (String malo : new String[] {"", "rojo", "#FFF", "#12345G", "#6B3FA0;"}) {
            r.setColor(malo);
            assertThat(validator.validate(r)).as(malo).extracting(v -> v.getPropertyPath().toString()).containsExactly("color");
        }
        r.setColor("#6B3FA0");
        assertThat(validator.validate(r)).isEmpty();
    }

    @Test
    void dashboardStats_alertaDeSaboresBajoMinimo() {
        var stats = adminService.getDashboardStats(null);

        // Seed: solo Frutilla (25000 g < mínimo 30000 g) está bajo su mínimo
        assertThat(stats.getSaboresBajoMinimo()).hasSize(1);
        var alerta = stats.getSaboresBajoMinimo().get(0);
        assertThat(alerta.nombre()).isEqualTo("Frutilla");
        assertThat(alerta.stockGramos()).isEqualTo(25_000);
        assertThat(alerta.stockMinimoGramos()).isEqualTo(30_000);
    }
}
