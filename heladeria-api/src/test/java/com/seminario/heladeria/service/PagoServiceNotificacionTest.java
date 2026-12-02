package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PagoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests (Mockito, no database) for Mercado Pago notification processing.
 */
@ExtendWith(MockitoExtension.class)
class PagoServiceNotificacionTest {

    @Mock private PagoRepository pagoRepository;
    @Mock private HistorialEstadoRepository historialEstadoRepository;
    @Mock private MercadoPagoGateway gateway;

    private PagoService pagoService;
    private Pago pago;

    @BeforeEach
    void setUp() {
        pagoService = new PagoService(pagoRepository, historialEstadoRepository, gateway, "", 30);

        Pedido pedido = new Pedido();
        pedido.setIdPedido(42L);
        pedido.setTotal(new BigDecimal("2500.00"));

        pago = new Pago();
        pago.setPedido(pedido);
        pago.setMetodoPago(PagoService.MERCADO_PAGO);
        pago.setEstadoPago("pendiente");
        pago.setMonto(pedido.getTotal());
    }

    @Test
    void aprobado_conMontoCorrecto_marcaPagadoYAgregaHistorial() throws Exception {
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("approved", "42", new BigDecimal("2500")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));
        when(historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(42L)).thenReturn(List.of());

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        ArgumentCaptor<HistorialEstado> captor = ArgumentCaptor.forClass(HistorialEstado.class);
        verify(historialEstadoRepository).save(captor.capture());
        assertThat(captor.getValue().getEstado()).isEqualTo("PAGADO");
    }

    @Test
    void aprobado_conMontoDistinto_noSeAprueba() throws Exception {
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("approved", "42", new BigDecimal("10")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("pendiente");
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void notificacionRepetida_esIdempotente() throws Exception {
        pago.setEstadoPago("aprobado");
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("approved", "42", new BigDecimal("2500")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));

        pagoService.procesarNotificacionMP(1L);

        verify(pagoRepository, never()).save(any());
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void rechazado_noCambiaEstadoDelPedido() throws Exception {
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("rejected", "42", new BigDecimal("2500")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("rechazado");
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void aprobado_paraPedidoCancelado_noReabreElPedido() throws Exception {
        HistorialEstado cancelado = new HistorialEstado();
        cancelado.setEstado("CANCELADO");
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("approved", "42", new BigDecimal("2500")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));
        when(historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(42L)).thenReturn(List.of(cancelado));

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void pagoDeOtroMetodo_seIgnora() throws Exception {
        pago.setMetodoPago("efectivo");
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP("approved", "42", new BigDecimal("2500")));
        when(pagoRepository.findByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("pendiente");
        verify(pagoRepository, never()).save(any());
    }
}
