package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.PedidoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AvisoClienteServiceTest {

    private final NotificacionEnviadaRepository repo = mock(NotificacionEnviadaRepository.class);
    private final AvisoPedidoService avisoPedidoService = mock(AvisoPedidoService.class);
    private final SseHub hub = mock(SseHub.class);
    private final CanalCliente email = mock(CanalCliente.class);
    private final CanalCliente push = mock(CanalCliente.class);
    private AvisoClienteService service;

    private static AvisoClienteResponse aviso(String estado, String motivo) {
        return new AvisoClienteResponse(10L, "RH-1", Instant.now(), "retiro", null, null, List.of("1 × Palito"),
                BigDecimal.TEN, "efectivo", estado, motivo, 2L, "c@test.com", null, true, false);
    }

    private static PedidoEstadoCambiadoEvent evento(EstadoPedido anterior, EstadoPedido nuevo, CanalVenta canal) {
        return new PedidoEstadoCambiadoEvent(10L, canal, anterior, nuevo, null, null, Instant.now());
    }

    @BeforeEach
    void setUp() {
        when(email.canal()).thenReturn(CanalNotificacion.EMAIL);
        when(push.canal()).thenReturn(CanalNotificacion.PUSH);
        when(email.activo()).thenReturn(true);
        when(push.activo()).thenReturn(true);
        when(email.aplica(any())).thenReturn(true);
        when(push.aplica(any())).thenReturn(true);
        when(repo.reservar(anyLong(), anyString(), anyString())).thenReturn(1);
        service = new AvisoClienteService(List.of(email, push), repo, avisoPedidoService, hub, mock(UsuarioRepository.class));
    }

    @Test
    void tipoPara_soloLosPasosQueImportan() {
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.PENDIENTE, null)).isNull();
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.PAGADO, null)).isNull();
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.EN_PREPARACION, null)).isEqualTo(TipoNotificacion.ACEPTADO);
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.LISTO_PARA_RETIRO, null)).isEqualTo(TipoNotificacion.LISTO);
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.EN_CAMINO, null)).isEqualTo(TipoNotificacion.EN_CAMINO);
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.ENTREGADO, null)).isNull();
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.CANCELADO, "Sin stock")).isEqualTo(TipoNotificacion.CANCELADO);
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.RECHAZADO, null)).isEqualTo(TipoNotificacion.CANCELADO);
        // The customer cancelled it: no e-mail about their own action.
        assertThat(AvisoClienteService.tipoPara(EstadoPedido.CANCELADO, PedidoService.MOTIVO_CANCELADO_POR_CLIENTE)).isNull();
    }

    @Test
    void mostrador_nuncaAvisa() throws Exception {
        service.estadoCambiado(evento(EstadoPedido.PAGADO, EstadoPedido.EN_PREPARACION, CanalVenta.MOSTRADOR));
        verifyNoInteractions(avisoPedidoService, hub);
        verify(email, never()).enviar(any(), any());
    }

    @Test
    void enPreparacion_avisaPorCadaCanal_yEnVivo() throws Exception {
        when(avisoPedidoService.cargarParaCliente(10L)).thenReturn(Optional.of(aviso("EN_PREPARACION", null)));

        service.estadoCambiado(evento(EstadoPedido.PAGADO, EstadoPedido.EN_PREPARACION, CanalVenta.ONLINE));

        verify(email).enviar(any(), eq(TipoNotificacion.ACEPTADO));
        verify(push).enviar(any(), eq(TipoNotificacion.ACEPTADO));
        verify(repo).marcar(eq(10L), eq("EMAIL"), eq("ACEPTADO"), eq(NotificacionEnviada.ENVIADO), any());
        verify(hub).enviarACliente(eq(2L), eq(AvisoClienteService.EVENTO_ESTADO), any());
    }

    @Test
    void pagado_soloEnVivo() throws Exception {
        when(avisoPedidoService.cargarParaCliente(10L)).thenReturn(Optional.of(aviso("PAGADO", null)));

        service.estadoCambiado(evento(EstadoPedido.PENDIENTE, EstadoPedido.PAGADO, CanalVenta.ONLINE));

        verify(hub).enviarACliente(eq(2L), anyString(), any());
        verify(email, never()).enviar(any(), any());
    }

    @Test
    void yaReservado_noSeMandaDeNuevo() throws Exception {
        when(avisoPedidoService.cargarParaCliente(10L)).thenReturn(Optional.of(aviso("EN_PREPARACION", null)));
        when(repo.reservar(anyLong(), anyString(), anyString())).thenReturn(1, 1, 0, 0);

        service.pedidoTomado(new PedidoTomadoEvent(10L, 1L, "cajero", Instant.now()));
        service.estadoCambiado(evento(EstadoPedido.PAGADO, EstadoPedido.EN_PREPARACION, CanalVenta.ONLINE));

        verify(email, times(1)).enviar(any(), eq(TipoNotificacion.ACEPTADO));
        verify(push, times(1)).enviar(any(), eq(TipoNotificacion.ACEPTADO));
    }

    @Test
    void canalApagado_oQueNoAplica_noReservaNada() throws Exception {
        when(email.activo()).thenReturn(false);
        when(push.aplica(any())).thenReturn(false);

        service.avisar(aviso("LISTO_PARA_RETIRO", null), TipoNotificacion.LISTO);

        verify(repo, never()).reservar(anyLong(), anyString(), anyString());
        verify(email, never()).enviar(any(), any());
        verify(push, never()).enviar(any(), any());
    }

    @Test
    void unCanalQueFalla_quedaFallido_yNoFrenaAlOtro() throws Exception {
        when(email.enviar(any(), any())).thenThrow(new RuntimeException("SMTP caído"));

        service.avisar(aviso("LISTO_PARA_RETIRO", null), TipoNotificacion.LISTO);

        verify(repo).marcar(eq(10L), eq("EMAIL"), eq("LISTO"), eq(NotificacionEnviada.FALLIDO), isNull());
        verify(push).enviar(any(), eq(TipoNotificacion.LISTO));
        verify(repo).marcar(eq(10L), eq("PUSH"), eq("LISTO"), eq(NotificacionEnviada.ENVIADO), any());
    }

    @Test
    void canceladoPorElCliente_soloEnVivo() throws Exception {
        when(avisoPedidoService.cargarParaCliente(10L))
                .thenReturn(Optional.of(aviso("CANCELADO", PedidoService.MOTIVO_CANCELADO_POR_CLIENTE)));

        service.estadoCambiado(evento(EstadoPedido.PENDIENTE, EstadoPedido.CANCELADO, CanalVenta.ONLINE));

        verify(hub).enviarACliente(eq(2L), anyString(), any());
        verify(email, never()).enviar(any(), any());
    }
}
