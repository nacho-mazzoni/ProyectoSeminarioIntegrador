package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.AdicionalRequest;
import com.seminario.heladeria.dto.request.CategoriaRequest;
import com.seminario.heladeria.dto.request.ProductoRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@Sql("/test-seed.sql")
class ProductoServiceTest {

    @Autowired
    private ProductoService productoService;

    @Test
    void findAllProductoResponses_shouldReturnAllProducts() {
        var result = productoService.findAllProductoResponses(null, null, null, null);

        assertThat(result).hasSize(5);
    }

    @Test
    void findProductoResponseById_shouldReturnProduct() {
        var result = productoService.findProductoResponseById(1L);

        assertThat(result.getNombre()).isEqualTo("Pote 1/2 Kg");
        assertThat(result.getCategoria().getNombre()).isEqualTo("Helado Pote");
    }

    @Test
    void findProductoResponseById_shouldThrowWhenNotFound() {
        assertThatThrownBy(() -> productoService.findProductoResponseById(999L))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Producto no encontrado");
    }

    @Test
    void crearProducto_shouldCreateProduct() {
        ProductoRequest request = new ProductoRequest();
        request.setNombre("Nuevo Producto");
        request.setStockEnvases(10);
        request.setPrecioBase(new BigDecimal("3000.00"));
        request.setMaxSabores(2);
        request.setIdCategoria(1L);

        var result = productoService.crearProducto(request);

        assertThat(result.getIdProducto()).isNotNull();
        assertThat(result.getNombre()).isEqualTo("Nuevo Producto");
    }

    private static ProductoRequest requestPote() {
        ProductoRequest request = new ProductoRequest();
        request.setNombre("Pote 2 Kg");
        request.setStockEnvases(10);
        request.setStockEnvasesAnterior(10); // ignored when creating
        request.setPrecioBase(new BigDecimal("8000.00"));
        request.setMaxSabores(4);
        request.setIdCategoria(1L);
        return request;
    }

    @Test
    void crearProducto_potePorPeso_guardaGramosPorUnidad() {
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(2000);

        var result = productoService.crearProducto(request);

        assertThat(result.getGramosPorUnidad()).isEqualTo(2000);
        assertThat(result.getGramosPorBocha()).isNull();
    }

    @Test
    void crearProducto_porBocha_guardaGramosPorBocha() {
        ProductoRequest request = requestPote();
        request.setNombre("Cucurucho");
        request.setMaxSabores(3);
        request.setMaxBochas(3);
        request.setPrecioPorBocha(new BigDecimal("1800.00"));
        request.setGramosPorBocha(220);

        var result = productoService.crearProducto(request);

        assertThat(result.getGramosPorBocha()).isEqualTo(220);
        assertThat(result.getGramosPorUnidad()).isNull();
    }

    @Test
    void crearProducto_conPesoYBocha_falla() {
        ProductoRequest request = requestPote();
        request.setMaxBochas(3);
        request.setGramosPorUnidad(1000);
        request.setGramosPorBocha(220);

        assertThatThrownBy(() -> productoService.crearProducto(request))
                .hasMessageContaining("no ambos");
    }

    @Test
    void crearProducto_conBochasSinGramosPorBocha_falla() {
        ProductoRequest request = requestPote();
        request.setMaxBochas(3);

        assertThatThrownBy(() -> productoService.crearProducto(request))
                .hasMessageContaining("gramos descuenta cada bocha");
    }

    @Test
    void crearProducto_gramosPorBochaSinMaxBochas_falla() {
        ProductoRequest request = requestPote();
        request.setGramosPorBocha(220);

        assertThatThrownBy(() -> productoService.crearProducto(request))
                .hasMessageContaining("máximo de bochas");
    }

    @Test
    void actualizarProducto_shouldUpdateProduct() {
        ProductoRequest request = new ProductoRequest();
        request.setNombre("Producto Actualizado");
        request.setStockEnvases(20);
        request.setStockEnvasesAnterior(10);
        request.setPrecioBase(new BigDecimal("5000.00"));
        request.setMaxSabores(1); // Helado Palito requires flavours
        request.setIdCategoria(2L);

        var result = productoService.actualizarProducto(1L, request);

        assertThat(result.getNombre()).isEqualTo("Producto Actualizado");
        assertThat(result.getStockEnvases()).isEqualTo(20);
        assertThat(result.getCategoria().getNombre()).isEqualTo("Helado Palito");
    }

    @Test
    void actualizarProducto_sinTocarElStock_loDejaComoEsta() {
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(500);
        request.setStockEnvases(null);
        assertThat(productoService.actualizarProducto(1L, request).getStockEnvases()).isEqualTo(10);

        // The same number the person was looking at: they did not change it.
        request.setStockEnvases(50);
        request.setStockEnvasesAnterior(50);
        assertThat(productoService.actualizarProducto(1L, request).getStockEnvases()).isEqualTo(10);
    }

    @Test
    void actualizarProducto_siElStockCambioMientrasTanto_avisaYNoGuardaNada() {
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(500);
        request.setStockEnvases(30);
        request.setStockEnvasesAnterior(12); // there were 12 on screen; now there are 10
        assertThatThrownBy(() -> productoService.actualizarProducto(1L, request))
                .hasMessageContaining("había 12 y ahora hay 10");

        request.setStockEnvasesAnterior(null);
        assertThatThrownBy(() -> productoService.actualizarProducto(1L, request)).hasMessageContaining("stockEnvasesAnterior");
    }

    private Long crearPote() {
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(2000);
        return productoService.crearProducto(request).getIdProducto();
    }

    private static ProductoRequest requestCucurucho() {
        ProductoRequest request = requestPote();
        request.setNombre("Cucurucho");
        request.setMaxSabores(3);
        request.setMaxBochas(3);
        request.setPrecioPorBocha(new BigDecimal("500.00"));
        request.setGramosPorBocha(220);
        return request;
    }

    @Test
    void actualizarProducto_cambiarElContenido_falla() {
        Long id = crearPote();
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(1500);

        assertThatThrownBy(() -> productoService.actualizarProducto(id, request))
                .hasMessageContaining("contenido del producto no se puede modificar");
    }

    @Test
    void actualizarProducto_sinMandarElContenido_loConserva() {
        Long id = crearPote();
        ProductoRequest request = requestPote();
        request.setPrecioBase(new BigDecimal("9000.00"));

        var result = productoService.actualizarProducto(id, request);

        assertThat(result.getPrecioBase()).isEqualByComparingTo("9000.00");
        assertThat(result.getGramosPorUnidad()).isEqualTo(2000);
    }

    @Test
    void actualizarProducto_sinContenidoCargado_permiteCompletarlo() {
        Long id = productoService.crearProducto(requestPote()).getIdProducto();
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(250);

        assertThat(productoService.actualizarProducto(id, request).getGramosPorUnidad()).isEqualTo(250);
    }

    @Test
    void actualizarProducto_porBocha_soloCambiaElPrecioExtra() {
        Long id = productoService.crearProducto(requestCucurucho()).getIdProducto();
        ProductoRequest precio = requestCucurucho();
        precio.setPrecioPorBocha(new BigDecimal("800.00"));

        var result = productoService.actualizarProducto(id, precio);

        assertThat(result.getPrecioPorBocha()).isEqualByComparingTo("800.00");
        assertThat(result.getGramosPorBocha()).isEqualTo(220);

        ProductoRequest gramos = requestCucurucho();
        gramos.setGramosPorBocha(100);
        assertThatThrownBy(() -> productoService.actualizarProducto(id, gramos)).hasMessageContaining("no se puede modificar");

        ProductoRequest bochas = requestCucurucho();
        bochas.setMaxBochas(5);
        assertThatThrownBy(() -> productoService.actualizarProducto(id, bochas)).hasMessageContaining("no se puede modificar");
    }

    @Test
    void pote_conPrecioPorBocha_falla() {
        ProductoRequest request = requestPote();
        request.setGramosPorUnidad(2000);
        request.setPrecioPorBocha(new BigDecimal("500.00"));

        assertThatThrownBy(() -> productoService.crearProducto(request)).hasMessageContaining("precio por bocha");
        Long id = crearPote();
        assertThatThrownBy(() -> productoService.actualizarProducto(id, request)).hasMessageContaining("precio por bocha");
    }

    @Test
    void eliminarProducto_shouldDeleteProduct() {
        productoService.eliminarProducto(5L);

        assertThatThrownBy(() -> productoService.findProductoResponseById(5L))
                .isInstanceOf(RuntimeException.class)
                 .hasMessageContaining("Producto no disponible");
    }

    @Test
    void findAllCategoriaResponses_shouldReturnAll() {
        var result = productoService.findAllCategoriaResponses();

        assertThat(result).hasSize(3);
    }

    @Test
    void crearCategoria_shouldCreate() {
        CategoriaRequest request = new CategoriaRequest();
        request.setNombre("Nueva Cat");
        request.setRequiereSabores(false);

        var result = productoService.crearCategoria(request);

        assertThat(result.getIdCategoria()).isNotNull();
        assertThat(result.getNombre()).isEqualTo("Nueva Cat");
    }

    @Test
    void findSaborResponsesDisponibles_shouldReturnOnlyAvailable() {
        var result = productoService.findSaborResponsesDisponibles();

        assertThat(result).isNotEmpty();
        assertThat(result).allMatch(s -> s.getDisponible() != null && s.getDisponible());
    }

    @Test
    void findAdicionalResponsesDisponibles_shouldReturnOnlyAvailable() {
        var result = productoService.findAdicionalResponsesDisponibles();

        assertThat(result).isNotEmpty();
        assertThat(result).allMatch(a -> a.getDisponible() != null && a.getDisponible());
    }

    @Test
    void crearAdicional_shouldCreate() {
        AdicionalRequest request = new AdicionalRequest();
        request.setNombre("Nuevo Adicional");
        request.setPrecioExtra(new BigDecimal("300.00"));
        request.setDisponible(true);

        var result = productoService.crearAdicional(request);

        assertThat(result.getIdAdicional()).isNotNull();
        assertThat(result.getNombre()).isEqualTo("Nuevo Adicional");
    }
}
