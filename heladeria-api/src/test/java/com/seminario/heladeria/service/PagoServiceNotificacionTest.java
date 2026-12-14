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
    @Mock private StockService stockService;
    @Mock private org.springframework.context.ApplicationEventPublisher publisher;

    private PagoService pagoService;
    private Pago pago;

    @BeforeEach
    void setUp() {
        pagoService = new PagoService(pagoRepository, historialEstadoRepository, gateway, stockService,
                new EstadoPedidoRegistro(historialEstadoRepository, publisher), "", "TEST-token", 30);

        Pedido pedido = new Pedido();
        pedido.setIdPedido(42L);
        pedido.setTotal(new BigDecimal("2500.00"));

        pago = new Pago();
        pago.setPedido(pedido);
        pago.setMetodoPago(PagoService.MERCADO_PAGO);
        pago.setEstadoPago("pendiente");
        pago.setMonto(pedido.getTotal());
    }

    private void notificacion(String status, String monto) throws Exception {
        when(gateway.obtenerPago(1L)).thenReturn(new MercadoPagoGateway.PagoMP(status, "42", new BigDecimal(monto)));
        when(pagoRepository.findForUpdateByPedidoIdPedido(42L)).thenReturn(Optional.of(pago));
    }

    private void estadoActual(String estado) {
        HistorialEstado h = new HistorialEstado();
        h.setEstado(estado);
        when(historialEstadoRepository.findByPedidoIdPedidoOrderByFechaHoraAsc(42L)).thenReturn(List.of(h));
    }

    @Test
    void aprobado_conMontoCorrecto_marcaPagado() throws Exception {
        notificacion("approved", "2500");
        estadoActual("PENDIENTE");

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        ArgumentCaptor<HistorialEstado> captor = ArgumentCaptor.forClass(HistorialEstado.class);
        verify(historialEstadoRepository).save(captor.capture());
        assertThat(captor.getValue().getEstado()).isEqualTo("PAGADO");
    }

    @Test
    void aprobado_conMontoDistinto_noSeAprueba() throws Exception {
        notificacion("approved", "10");

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("pendiente");
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void notificacionRepetida_esIdempotente() throws Exception {
        pago.setEstadoPago("aprobado");
        notificacion("approved", "2500");

        pagoService.procesarNotificacionMP(1L);

        verify(pagoRepository, never()).save(any());
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void rechazado_pasaARechazadoYReponeStock() throws Exception {
        notificacion("rejected", "2500");
        estadoActual("PENDIENTE");

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("rechazado");
        verify(stockService).reponerPedido(42L);
        ArgumentCaptor<HistorialEstado> captor = ArgumentCaptor.forClass(HistorialEstado.class);
        verify(historialEstadoRepository).save(captor.capture());
        assertThat(captor.getValue().getEstado()).isEqualTo("RECHAZADO");
    }

    @Test
    void rechazadoRepetido_noReponeStockDosVeces() throws Exception {
        pago.setEstadoPago("rechazado");
        notificacion("rejected", "2500");

        pagoService.procesarNotificacionMP(1L);

        verifyNoInteractions(stockService);
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void aprobado_paraPedidoCancelado_noReabreElPedido() throws Exception {
        notificacion("approved", "2500");
        estadoActual("CANCELADO");

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("aprobado");
        verify(historialEstadoRepository, never()).save(any());
    }

    @Test
    void pagoDeOtroMetodo_seIgnora() throws Exception {
        pago.setMetodoPago("efectivo");
        notificacion("approved", "2500");

        pagoService.procesarNotificacionMP(1L);

        assertThat(pago.getEstadoPago()).isEqualTo("pendiente");
        verify(pagoRepository, never()).save(any());
    }
}
