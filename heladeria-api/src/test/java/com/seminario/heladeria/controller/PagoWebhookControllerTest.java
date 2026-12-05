package com.seminario.heladeria.controller;

import com.seminario.heladeria.security.MercadoPagoSignatureValidator;
import com.seminario.heladeria.service.PagoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests (Mockito, no Spring context, no database) for the Mercado Pago webhook.
 */
@ExtendWith(MockitoExtension.class)
class PagoWebhookControllerTest {

    @Mock private PagoService pagoService;
    @Mock private MercadoPagoSignatureValidator signatureValidator;

    @InjectMocks
    private PagoWebhookController controller;

    private static Map<String, Object> webhookBody(String id) {
        return Map.of("type", "payment", "action", "payment.updated", "data", Map.of("id", id));
    }

    @Test
    void firmaInvalida_devuelve401YNoProcesa() throws Exception {
        when(signatureValidator.isEnabled()).thenReturn(true);
        when(signatureValidator.esValida(any(), any(), eq("123"))).thenReturn(false);

        var res = controller.recibirNotificacion(null, null, null, null, "ts=1,v1=bad", "req", webhookBody("123"));

        assertThat(res.getStatusCode().value()).isEqualTo(401);
        verify(pagoService, never()).procesarNotificacionMP(any());
    }

    @Test
    void notificacionValida_consultaElPago() throws Exception {
        when(signatureValidator.isEnabled()).thenReturn(true);
        when(signatureValidator.esValida(any(), any(), eq("123"))).thenReturn(true);

        var res = controller.recibirNotificacion("123", "payment", null, null, "ts=1,v1=ok", "req", webhookBody("123"));

        assertThat(res.getStatusCode().value()).isEqualTo(200);
        verify(pagoService).procesarNotificacionMP(123L);
    }

    @Test
    void bodyFalsificadoConStatus_noApruebaNada() throws Exception {
        // The old webhook trusted these fields; now only data.id is used and the payment is fetched from MP.
        when(signatureValidator.isEnabled()).thenReturn(false);
        Map<String, Object> body = Map.of("type", "payment", "status", "approved",
                "external_reference", "42", "data", Map.of("id", "555"));

        controller.recibirNotificacion(null, null, null, null, null, null, body);

        verify(pagoService).procesarNotificacionMP(555L);
        verifyNoMoreInteractions(pagoService);
    }

    @Test
    void otroTipoDeNotificacion_seIgnora() throws Exception {
        var res = controller.recibirNotificacion(null, null, "merchant_order", "9", null, null, null);

        assertThat(res.getStatusCode().value()).isEqualTo(200);
        verifyNoInteractions(pagoService);
    }

    @Test
    void errorConsultandoMP_devuelve500ParaReintento() throws Exception {
        when(signatureValidator.isEnabled()).thenReturn(false);
        doThrow(new RuntimeException("MP caido")).when(pagoService).procesarNotificacionMP(123L);

        var res = controller.recibirNotificacion(null, null, null, null, null, null, webhookBody("123"));

        assertThat(res.getStatusCode().value()).isEqualTo(500);
    }
}
