package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Who gets alerted and how many times (Mockito, no database): only online orders, cash when
 * placed, Mercado Pago only when approved, once per channel, and a failing channel never stops
 * the others.
 */
@ExtendWith(MockitoExtension.class)
class NotificacionServiceTest {

    @Mock private NotificacionEnviadaRepository repository;
    @Mock private AvisoPedidoService avisoPedidoService;
    @Mock private SseHub hub;
    @Mock private CanalAviso pantalla;
    @Mock private CanalAviso telegram;

    private NotificacionService service;

    @BeforeEach
    void setUp() {
        lenient().when(pantalla.canal()).thenReturn(CanalNotificacion.PANTALLA);
        lenient().when(telegram.canal()).thenReturn(CanalNotificacion.TELEGRAM);
        lenient().when(pantalla.activo()).thenReturn(true);
        lenient().when(telegram.activo()).thenReturn(true);
        service = new NotificacionService(List.of(pantalla, telegram), repository, avisoPedidoService, hub);
    }

    private static AvisoPedidoResponse aviso(String metodoPago, String estado, boolean pendiente) {
        return new AvisoPedidoResponse(7L, "RH-1", Instant.now(), "retiro", null, null, "c@test.com", 1,
                List.of("1 × Palito"), new BigDecimal("800"), metodoPago, "pendiente", estado, "ONLINE", null, pendiente, null);
    }

    private static PedidoEstadoCambiadoEvent evento(CanalVenta canal, EstadoPedido anterior, EstadoPedido nuevo) {
        return new PedidoEstadoCambiadoEvent(7L, canal, anterior, nuevo, null, null, Instant.now());
    }

    @Test
    void ventaDeMostrador_nuncaAvisa() {
        service.estadoCambiado(evento(CanalVenta.MOSTRADOR, null, EstadoPedido.ENTREGADO));

        verifyNoInteractions(avisoPedidoService, repository, pantalla, telegram, hub);
    }

    @Test
    void pedidoEnEfectivo_avisaAlCrearseEnTodosLosCanales() throws Exception {
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("efectivo", "PENDIENTE", true)));
        when(repository.reservar(eq(7L), anyString(), eq("NUEVO"))).thenReturn(1);
        when(telegram.pedidoNuevo(any())).thenReturn("555");

        service.estadoCambiado(evento(CanalVenta.ONLINE, null, EstadoPedido.PENDIENTE));

        verify(pantalla).pedidoNuevo(any());
        verify(telegram).pedidoNuevo(any());
        verify(repository).marcar(7L, "TELEGRAM", "NUEVO", NotificacionEnviada.ENVIADO, "555");
        verify(hub).enviar(eq(NotificacionService.EVENTO_ESTADO), any());
    }

    @Test
    void mercadoPagoPendiente_noAvisa() throws Exception {
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("mercado_pago", "PENDIENTE", false)));

        service.estadoCambiado(evento(CanalVenta.ONLINE, null, EstadoPedido.PENDIENTE));

        verify(pantalla, never()).pedidoNuevo(any());
        verify(telegram, never()).pedidoNuevo(any());
        verify(repository, never()).reservar(anyLong(), anyString(), eq("NUEVO"));
    }

    @Test
    void mercadoPagoAprobado_avisaUnaSolaVezAunqueElWebhookSeRepita() throws Exception {
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("mercado_pago", "PAGADO", true)));
        // First time the alert is claimed, after that it already exists.
        when(repository.reservar(eq(7L), anyString(), eq("NUEVO"))).thenReturn(1, 1, 0, 0);

        service.estadoCambiado(evento(CanalVenta.ONLINE, EstadoPedido.PENDIENTE, EstadoPedido.PAGADO));
        service.estadoCambiado(evento(CanalVenta.ONLINE, EstadoPedido.PENDIENTE, EstadoPedido.PAGADO));

        verify(pantalla, times(1)).pedidoNuevo(any());
        verify(telegram, times(1)).pedidoNuevo(any());
    }

    @Test
    void canalSinConfigurar_seSaltaSinRegistrarNada() throws Exception {
        when(telegram.activo()).thenReturn(false);
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("efectivo", "PENDIENTE", true)));
        when(repository.reservar(7L, "PANTALLA", "NUEVO")).thenReturn(1);

        service.estadoCambiado(evento(CanalVenta.ONLINE, null, EstadoPedido.PENDIENTE));

        verify(pantalla).pedidoNuevo(any());
        verify(telegram, never()).pedidoNuevo(any());
        verify(repository, never()).reservar(7L, "TELEGRAM", "NUEVO");
    }

    @Test
    void canalQueFalla_quedaFallidoYNoFrenaAlResto() throws Exception {
        CanalAviso tercero = mock(CanalAviso.class);
        when(tercero.canal()).thenReturn(CanalNotificacion.WHATSAPP);
        when(tercero.activo()).thenReturn(true);
        service = new NotificacionService(List.of(pantalla, telegram, tercero), repository, avisoPedidoService, hub);
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("efectivo", "PENDIENTE", true)));
        when(repository.reservar(eq(7L), anyString(), eq("NUEVO"))).thenReturn(1);
        when(telegram.pedidoNuevo(any())).thenThrow(new IllegalStateException("Telegram caído"));

        service.estadoCambiado(evento(CanalVenta.ONLINE, null, EstadoPedido.PENDIENTE));

        verify(repository).marcar(7L, "TELEGRAM", "NUEVO", NotificacionEnviada.FALLIDO, null);
        verify(tercero).pedidoNuevo(any());
    }

    @Test
    void alAvanzar_seCierraElAvisoSoloEnLosCanalesQueLoEnviaron() throws Exception {
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(aviso("efectivo", "CANCELADO", false)));
        NotificacionEnviada enviado = new NotificacionEnviada();
        enviado.setEstado(NotificacionEnviada.ENVIADO);
        enviado.setIdMensajeExterno("555");
        NotificacionEnviada fallido = new NotificacionEnviada();
        fallido.setEstado(NotificacionEnviada.FALLIDO);
        when(repository.buscar(7L, "PANTALLA", "NUEVO")).thenReturn(Optional.of(fallido));
        when(repository.buscar(7L, "TELEGRAM", "NUEVO")).thenReturn(Optional.of(enviado));
        when(repository.reservar(7L, "TELEGRAM", "CERRADO")).thenReturn(1);

        service.estadoCambiado(evento(CanalVenta.ONLINE, EstadoPedido.PENDIENTE, EstadoPedido.CANCELADO));

        verify(telegram).avisoCerrado(any(), eq(enviado));
        verify(pantalla, never()).avisoCerrado(any(), any());
    }

    @Test
    void pedidoTomado_avisaALasPantallasYCierraUnaSolaVez() throws Exception {
        AvisoPedidoResponse tomado = new AvisoPedidoResponse(7L, "RH-1", Instant.now(), "retiro", null, null, null, 1,
                List.of(), BigDecimal.ONE, "efectivo", "pendiente", "PENDIENTE", "ONLINE", "cajero@rumba.com", false, null);
        when(avisoPedidoService.cargar(7L)).thenReturn(Optional.of(tomado));
        NotificacionEnviada enviado = new NotificacionEnviada();
        enviado.setEstado(NotificacionEnviada.ENVIADO);
        when(repository.buscar(eq(7L), anyString(), eq("NUEVO"))).thenReturn(Optional.of(enviado));
        when(repository.reservar(eq(7L), anyString(), eq("CERRADO"))).thenReturn(1, 1, 0, 0);

        service.pedidoTomado(new PedidoTomadoEvent(7L, 3L, "cajero", Instant.now()));
        service.pedidoTomado(new PedidoTomadoEvent(7L, 3L, "cajero", Instant.now()));

        verify(hub, times(2)).enviar(eq(NotificacionService.EVENTO_TOMADO), any());
        verify(telegram, times(1)).avisoCerrado(any(), any());
        verify(pantalla, times(1)).avisoCerrado(any(), any());
    }

    @Test
    void reglas_pedidoNuevoYPendiente() {
        assertThat(AvisoPedidoService.esPedidoNuevo(null, EstadoPedido.PENDIENTE, "efectivo")).isTrue();
        assertThat(AvisoPedidoService.esPedidoNuevo(null, EstadoPedido.PENDIENTE, "mercado_pago")).isFalse();
        assertThat(AvisoPedidoService.esPedidoNuevo(EstadoPedido.PENDIENTE, EstadoPedido.PAGADO, "mercado_pago")).isTrue();
        assertThat(AvisoPedidoService.esPedidoNuevo(null, EstadoPedido.PENDIENTE, "transferencia")).isFalse();
        assertThat(AvisoPedidoService.esPedidoNuevo(EstadoPedido.PENDIENTE, EstadoPedido.PAGADO, "transferencia")).isTrue();
        // A cash order confirmed by hand was already alerted when it was placed.
        assertThat(AvisoPedidoService.esPedidoNuevo(EstadoPedido.PENDIENTE, EstadoPedido.PAGADO, "efectivo")).isFalse();
        assertThat(AvisoPedidoService.esPedidoNuevo(EstadoPedido.PENDIENTE, EstadoPedido.RECHAZADO, "mercado_pago")).isFalse();

        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "PENDIENTE", "efectivo", false)).isTrue();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "PENDIENTE", "mercado_pago", false)).isFalse();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "PENDIENTE", "transferencia", false)).isFalse();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "PAGADO", "mercado_pago", false)).isTrue();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "PAGADO", "mercado_pago", true)).isFalse();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.ONLINE, "EN_PREPARACION", "efectivo", false)).isFalse();
        assertThat(AvisoPedidoService.esPendiente(CanalVenta.MOSTRADOR, "PAGADO", "efectivo", false)).isFalse();
    }
}
