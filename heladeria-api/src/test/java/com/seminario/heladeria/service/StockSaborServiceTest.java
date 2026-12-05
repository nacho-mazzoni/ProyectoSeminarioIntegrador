package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.AjusteStockRequest;
import com.seminario.heladeria.dto.request.ProduccionRequest;
import com.seminario.heladeria.dto.response.MovimientoStockResponse;
import com.seminario.heladeria.dto.response.PaginaResponse;
import com.seminario.heladeria.dto.response.SaborResponse;
import com.seminario.heladeria.entity.TipoMovimiento;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.SaborRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Producción, ajustes, mermas e historial. Seed: Frutilla (3) 25000 g con mínimo 30000 g;
 * Dulce de Leche (4) agotado por el sistema; "No Disponible" (5) apagado a mano; balde = 5000 g.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class StockSaborServiceTest {

    private static final long FRUTILLA = 3L;
    private static final long DULCE_DE_LECHE = 4L;
    private static final long APAGADO_A_MANO = 5L;

    @Autowired private StockSaborService stockSaborService;
    @Autowired private SaborRepository saborRepository;
    @Autowired private UsuarioRepository usuarioRepository;

    private Usuario admin;

    @BeforeEach
    void setUp() {
        admin = usuarioRepository.findById(1L).orElseThrow();
    }

    private static ProduccionRequest produccion(String baldes) {
        return new ProduccionRequest(new BigDecimal(baldes), null);
    }

    // --- producción -----------------------------------------------------------------------------

    @Test
    void produccion_convierteBaldesDecimalesAGramosYRegistraElMovimiento() {
        SaborResponse r = stockSaborService.cargarProduccion(FRUTILLA, produccion("1.5"), admin);

        assertThat(r.getStockGramos()).isEqualTo(32_500);
        assertThat(r.getBajoMinimo()).isFalse();

        MovimientoStockResponse m = stockSaborService.historial(FRUTILLA, 0, 10).contenido().get(0);
        assertThat(m.tipo()).isEqualTo(TipoMovimiento.PRODUCCION);
        assertThat(m.gramos()).isEqualTo(7_500);
        assertThat(m.usuario()).isEqualTo(admin.getEmail());
    }

    @Test
    void produccion_reactivaUnSaborAgotadoPorElSistema() {
        SaborResponse r = stockSaborService.cargarProduccion(DULCE_DE_LECHE, produccion("2"), admin);

        assertThat(r.getStockGramos()).isEqualTo(10_000);
        assertThat(r.getDisponible()).isTrue();
        assertThat(r.getAgotadoAuto()).isFalse();
    }

    @Test
    void produccion_noReactivaUnSaborApagadoAMano() {
        SaborResponse r = stockSaborService.cargarProduccion(APAGADO_A_MANO, produccion("1"), admin);

        assertThat(r.getStockGramos()).isEqualTo(55_000);
        assertThat(r.getDisponible()).isFalse();
    }

    @Test
    void produccion_saborInexistente_falla() {
        assertThatThrownBy(() -> stockSaborService.cargarProduccion(999L, produccion("1"), admin))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // --- ajustes y mermas -----------------------------------------------------------------------

    @Test
    void merma_restaStockYRegistraMotivo() {
        SaborResponse r = stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.MERMA, 1_000, "Balde derramado"), admin);

        assertThat(r.getStockGramos()).isEqualTo(24_000);
        MovimientoStockResponse m = stockSaborService.historial(FRUTILLA, 0, 10).contenido().get(0);
        assertThat(m.tipo()).isEqualTo(TipoMovimiento.MERMA);
        assertThat(m.gramos()).isEqualTo(-1_000);
        assertThat(m.motivo()).isEqualTo("Balde derramado");
    }

    @Test
    void ajuste_conSigno_sumaORestaStock() {
        stockSaborService.registrarAjuste(FRUTILLA, new AjusteStockRequest(TipoMovimiento.AJUSTE, 500, "Conteo"), admin);
        SaborResponse r = stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.AJUSTE, -2_000, "Conteo"), admin);

        assertThat(r.getStockGramos()).isEqualTo(23_500);
    }

    @Test
    void ajuste_sinMotivo_falla() {
        assertThatThrownBy(() -> stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.MERMA, 100, "  "), admin))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("El motivo es obligatorio");
    }

    @Test
    void ajuste_conTipoInvalidoOCantidadInvalida_falla() {
        assertThatThrownBy(() -> stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.VENTA, 100, "x"), admin))
                .hasMessage("El tipo debe ser AJUSTE o MERMA");
        assertThatThrownBy(() -> stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.MERMA, -100, "x"), admin))
                .hasMessage("La merma debe ser una cantidad positiva");
        assertThatThrownBy(() -> stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.AJUSTE, 0, "x"), admin))
                .hasMessage("El ajuste no puede ser cero");
    }

    @Test
    void merma_mayorAlStock_fallaYNoCambiaNada() {
        assertThatThrownBy(() -> stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.MERMA, 25_001, "Pérdida"), admin))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("No hay stock suficiente");

        assertThat(saborRepository.findById(FRUTILLA).orElseThrow().getStockGramos()).isEqualTo(25_000);
        assertThat(stockSaborService.historial(FRUTILLA, 0, 10).total()).isZero();
    }

    @Test
    void merma_queDejaElStockEnCero_apagaElSaborAutomaticamente() {
        SaborResponse r = stockSaborService.registrarAjuste(FRUTILLA,
                new AjusteStockRequest(TipoMovimiento.MERMA, 25_000, "Vencido"), admin);

        assertThat(r.getStockGramos()).isZero();
        assertThat(r.getDisponible()).isFalse();
        assertThat(r.getAgotadoAuto()).isTrue();
    }

    // --- historial ------------------------------------------------------------------------------

    @Test
    void historial_vieneDelMasNuevoAlMasViejoYPagina() {
        stockSaborService.cargarProduccion(FRUTILLA, produccion("1"), admin);
        stockSaborService.registrarAjuste(FRUTILLA, new AjusteStockRequest(TipoMovimiento.MERMA, 100, "a"), admin);
        stockSaborService.registrarAjuste(FRUTILLA, new AjusteStockRequest(TipoMovimiento.AJUSTE, 50, "b"), admin);

        PaginaResponse<MovimientoStockResponse> pagina = stockSaborService.historial(FRUTILLA, 0, 2);

        assertThat(pagina.total()).isEqualTo(3);
        assertThat(pagina.totalPaginas()).isEqualTo(2);
        assertThat(pagina.contenido()).extracting(MovimientoStockResponse::tipo)
                .containsExactly(TipoMovimiento.AJUSTE, TipoMovimiento.MERMA);
        assertThat(stockSaborService.historial(FRUTILLA, 1, 2).contenido()).extracting(MovimientoStockResponse::tipo)
                .containsExactly(TipoMovimiento.PRODUCCION);
    }

    @Test
    void historial_saborInexistente_falla() {
        assertThatThrownBy(() -> stockSaborService.historial(999L, 0, 10))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
