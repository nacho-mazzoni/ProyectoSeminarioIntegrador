package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.entity.TipoNotificacion;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailNotificadorTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);

    private EmailNotificador notificador(String host) {
        @SuppressWarnings("unchecked")
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(sender);
        when(provider.getIfAvailable()).thenReturn(sender);
        return new EmailNotificador(provider, host, "Rumba Habana <avisos@test.com>", "http://localhost:3000/", 3, 0) {
            @Override
            protected void esperar(long ms) { /* no waiting in tests */ }
        };
    }

    @Test
    void sinHost_apagado() {
        assertThat(notificador("").activo()).isFalse();
        assertThat(notificador("mailpit").activo()).isTrue();
    }

    @Test
    void respetaLaPreferenciaDelCliente() {
        var conAvisos = EmailPlantillaTest.aviso("retiro", "EN_PREPARACION", null);
        var sinAvisos = new com.seminario.heladeria.dto.response.AvisoClienteResponse(
                conAvisos.idPedido(), conAvisos.numeroSeguimiento(), conAvisos.fecha(), conAvisos.metodoEntrega(),
                null, null, conAvisos.items(), conAvisos.total(), conAvisos.metodoPago(), conAvisos.estado(), null,
                2L, "c@test.com", null, false, false);
        assertThat(notificador("mailpit").aplica(conAvisos)).isTrue();
        assertThat(notificador("mailpit").aplica(sinAvisos)).isFalse();
    }

    @Test
    void armaElMailYReintentaAnteErroresDeRed() throws Exception {
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("connection refused")).doNothing().when(sender).send(any(MimeMessage.class));

        notificador("mailpit").enviar(EmailPlantillaTest.aviso("retiro", "EN_PREPARACION", null), TipoNotificacion.ACEPTADO);

        var captor = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender, times(2)).send(captor.capture());
        MimeMessage enviado = captor.getValue();
        assertThat(enviado.getSubject()).isEqualTo("¡Aceptamos tu pedido #123!");
        assertThat(enviado.getAllRecipients()[0].toString()).isEqualTo("cliente@test.com");
        assertThat(enviado.getFrom()[0].toString()).contains("avisos@test.com");
    }

    @Test
    void seRindeDespuesDeLosReintentos() {
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException("connection refused")).when(sender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> notificador("mailpit").enviar(
                EmailPlantillaTest.aviso("retiro", "EN_PREPARACION", null), TipoNotificacion.ACEPTADO))
                .isInstanceOf(MailSendException.class);
        verify(sender, times(3)).send(any(MimeMessage.class));
    }
}
