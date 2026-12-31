package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.NotificacionEnviada;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Telegram channel: off without configuration, retries what is worth retrying, "Tomar" button. */
@ExtendWith(MockitoExtension.class)
class TelegramNotificadorTest {

    @Mock private TelegramClient client;

    private TelegramNotificador notificador(String chatId, String usuarios) {
        return new TelegramNotificador(client, chatId, "http://192.168.0.10:3000/", 3, 0, true, usuarios);
    }

    private static AvisoPedidoResponse aviso() {
        return new AvisoPedidoResponse(123L, "RH-ABC", Instant.parse("2026-12-07T00:30:00Z"), "delivery", "Zona Norte",
                "Av. Siempre Viva 123", "c@test.com", 3,
                List.of("2 × Pote 1/2 Kg (Chocolate, Vainilla) + Cremora", "1 × Palito <Limón>"),
                new BigDecimal("12500.00"), "efectivo", "pendiente", "PENDIENTE", "ONLINE", null, true, null);
    }

    @Test
    void sinTokenOSinChat_elCanalNoHaceNada() {
        when(client.configurado()).thenReturn(false);
        assertThat(notificador("-100123", "").activo()).isFalse();

        when(client.configurado()).thenReturn(true);
        assertThat(notificador("", "").activo()).isFalse();
        assertThat(notificador("-100123", "").activo()).isTrue();
    }

    @Test
    void reintentaErroresDeRedYDevuelveElIdDelMensaje() {
        when(client.enviarMensaje(anyString(), anyString(), any(), any()))
                .thenThrow(new TelegramException("timeout", 0, true, 0))
                .thenThrow(new TelegramException("502", 502, true, 0))
                .thenReturn(77L);

        String id = notificador("-100123", "").pedidoNuevo(aviso());

        assertThat(id).isEqualTo("77");
        verify(client, times(3)).enviarMensaje(eq("-100123"), anyString(), isNull(), isNull());
    }

    @Test
    void noReintentaUnErrorDeConfiguracionYLoPropaga() {
        when(client.enviarMensaje(anyString(), anyString(), any(), any()))
                .thenThrow(new TelegramException("chat not found", 400, false, 0));

        assertThatThrownBy(() -> notificador("-100123", "").pedidoNuevo(aviso()))
                .isInstanceOf(TelegramException.class);
        verify(client, times(1)).enviarMensaje(anyString(), anyString(), any(), any());
    }

    @Test
    void seRindeDespuesDelUltimoIntento() {
        when(client.enviarMensaje(anyString(), anyString(), any(), any()))
                .thenThrow(new TelegramException("timeout", 0, true, 0));

        assertThatThrownBy(() -> notificador("-100123", "").pedidoNuevo(aviso()))
                .isInstanceOf(TelegramException.class);
        verify(client, times(3)).enviarMensaje(anyString(), anyString(), any(), any());
    }

    @Test
    void conUsuariosVinculados_elMensajeTraeElBotonTomar() {
        when(client.configurado()).thenReturn(true);
        when(client.enviarMensaje(anyString(), anyString(), any(), any())).thenReturn(1L);
        TelegramNotificador t = notificador("-100123", "111:Cajero@Rumba.com, mal, 222:admin@rumba.com");

        t.pedidoNuevo(aviso());

        assertThat(t.tomarHabilitado()).isTrue();
        assertThat(t.emailDe(111L)).isEqualTo("cajero@rumba.com");
        assertThat(t.emailDe(333L)).isNull();
        verify(client).enviarMensaje(eq("-100123"), anyString(),
                eq(Map.of("inline_keyboard", List.of(List.of(Map.of("text", "🙋 Tomar pedido", "callback_data", "tomar:123"))))),
                isNull());
    }

    @Test
    void alCerrar_editaElMensajeOriginal() {
        NotificacionEnviada nuevo = new NotificacionEnviada();
        nuevo.setIdMensajeExterno("77");
        AvisoPedidoResponse a = aviso();
        AvisoPedidoResponse tomado = new AvisoPedidoResponse(a.idPedido(), a.numeroSeguimiento(), a.fecha(), a.metodoEntrega(),
                a.zona(), a.direccion(), a.cliente(), a.cantidadItems(), a.items(), a.total(), a.metodoPago(), a.estadoPago(),
                a.estado(), a.canal(), "cajero@rumba.com", false, null);

        notificador("-100123", "").avisoCerrado(tomado, nuevo);

        verify(client).editarMensaje(eq("-100123"), eq(77L), contains("Tomado por cajero"));
    }

    @Test
    void escalar_respondeAlMensajeOriginal() {
        notificador("-100123", "").escalar(aviso(), "77");

        verify(client).enviarMensaje(eq("-100123"), contains("Pedido #123 sin atender"), isNull(), eq(77L));
    }

    @Test
    void mensaje_conDatosDelPedidoYTextoEscapado() {
        String texto = TelegramMensajes.nuevo(aviso(), "http://192.168.0.10:3000/");

        assertThat(texto)
                .contains("Pedido nuevo #123")
                .contains("Delivery</b> · Zona Norte")
                .contains("Av. Siempre Viva 123")
                .contains("2 × Pote 1/2 Kg (Chocolate, Vainilla) + Cremora")
                .contains("Palito &lt;Limón&gt;")
                .contains("$12.500")
                .contains("Efectivo, <b>a cobrar</b>")
                .contains("21:30") // 00:30 UTC in Buenos Aires
                .contains("http://192.168.0.10:3000/admin/pedidos?q=RH-ABC");
    }
}
