package com.seminario.heladeria.service;

import com.seminario.heladeria.dto.request.PedidoRequest;
import com.seminario.heladeria.entity.Producto;
import com.seminario.heladeria.entity.Sabor;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.DetallePedidoRepository;
import com.seminario.heladeria.repository.ProductoRepository;
import com.seminario.heladeria.repository.SaborRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests (Mockito, no database) for atomic stock movements.
 */
@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock private ProductoRepository productoRepository;
    @Mock private SaborRepository saborRepository;
    @Mock private DetallePedidoRepository detallePedidoRepository;
    @Mock private EntityManager entityManager;

    @InjectMocks
    private StockService stockService;

    private static PedidoRequest.DetalleRequest detalle(long idProducto, int cantidad, List<Long> sabores) {
        PedidoRequest.DetalleRequest d = new PedidoRequest.DetalleRequest();
        d.setIdProducto(idProducto);
        d.setCantidad(cantidad);
        d.setIdsSabor(sabores);
        return d;
    }

    @Test
    void descontar_agrupaCantidadesPorProductoYSabor() {
        when(productoRepository.descontarStock(eq(10L), eq(8), any())).thenReturn(1);
        when(saborRepository.descontarBaldes(eq(1L), eq(8), any())).thenReturn(1);
        when(saborRepository.descontarBaldes(eq(2L), eq(5), any())).thenReturn(1);

        // 3 + 5 of the same product; flavour 1 in both lines, flavour 2 only in the second
        stockService.descontar(List.of(detalle(10L, 3, List.of(1L)), detalle(10L, 5, List.of(1L, 2L))));

        verify(productoRepository).descontarStock(eq(10L), eq(8), any());
        verify(saborRepository).descontarBaldes(eq(1L), eq(8), any());
        verify(saborRepository).descontarBaldes(eq(2L), eq(5), any());
    }

    @Test
    void descontar_sinStockDeProducto_falla() {
        Producto pote = new Producto();
        pote.setNombre("Pote 1 Kg");
        when(productoRepository.descontarStock(eq(2L), eq(100), any())).thenReturn(0);
        when(productoRepository.findById(2L)).thenReturn(Optional.of(pote));

        assertThatThrownBy(() -> stockService.descontar(List.of(detalle(2L, 100, List.of()))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Stock insuficiente para: Pote 1 Kg");
        verifyNoInteractions(saborRepository);
    }

    @Test
    void descontar_sinStockDeSabor_falla() {
        Sabor limon = new Sabor();
        limon.setNombre("Limón");
        when(productoRepository.descontarStock(eq(10L), eq(1), any())).thenReturn(1);
        when(saborRepository.descontarBaldes(eq(6L), eq(1), any())).thenReturn(0);
        when(saborRepository.findById(6L)).thenReturn(Optional.of(limon));

        assertThatThrownBy(() -> stockService.descontar(List.of(detalle(10L, 1, List.of(6L)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Stock insuficiente para el sabor: Limón");
    }
}
