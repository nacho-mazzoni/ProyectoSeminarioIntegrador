package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.notificacion.CanalCliente;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Customer alerts by e-mail (SMTP). Free: Mailpit in development, a Gmail account with an app
 * password (or a free sending plan) in production. Without {@code MAIL_HOST} it does nothing.
 * Network errors are retried 1 s → 2 s; the customer can turn these e-mails off in /account.
 */
@Slf4j
@Component
public class EmailNotificador implements CanalCliente {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String remitente;
    private final String urlPedidos;
    private final int reintentos;
    private final long esperaInicialMs;

    public EmailNotificador(ObjectProvider<JavaMailSender> mailSender,
                            @Value("${spring.mail.host:}") String host,
                            @Value("${app.avisos-cliente.mail-from:Rumba Habana <avisos@rumbahabana.local>}") String remitente,
                            @Value("${app.public-web-url:}") String publicWebUrl,
                            @Value("${app.avisos-cliente.reintentos:3}") int reintentos,
                            @Value("${app.avisos-cliente.espera-inicial-ms:1000}") long esperaInicialMs) {
        this.mailSender = mailSender;
        this.host = host == null ? "" : host.trim();
        this.remitente = remitente;
        this.urlPedidos = publicWebUrl == null || publicWebUrl.isBlank()
                ? null : publicWebUrl.trim().replaceAll("/+$", "") + "/orders";
        this.reintentos = Math.max(1, reintentos);
        this.esperaInicialMs = esperaInicialMs;
    }

    @Override
    public CanalNotificacion canal() {
        return CanalNotificacion.EMAIL;
    }

    @Override
    public boolean activo() {
        return !host.isEmpty() && mailSender.getIfAvailable() != null;
    }

    @Override
    public boolean aplica(AvisoClienteResponse aviso) {
        return aviso.aceptaAvisosEmail() && aviso.email() != null && !aviso.email().isBlank();
    }

    @Override
    public String enviar(AvisoClienteResponse aviso, TipoNotificacion tipo) throws Exception {
        JavaMailSender sender = mailSender.getObject();
        EmailPlantilla.Email email = EmailPlantilla.armar(aviso, tipo, urlPedidos);
        MimeMessage mensaje = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
        helper.setFrom(remitente);
        helper.setTo(aviso.email());
        helper.setSubject(email.asunto());
        helper.setText(email.texto(), email.html());

        long espera = esperaInicialMs;
        for (int intento = 1; ; intento++) {
            try {
                sender.send(mensaje);
                return mensaje.getMessageID();
            } catch (MailSendException e) {
                if (intento >= reintentos) throw e;
                log.warn("Email del pedido {}: intento {} fallido, reintento en {} ms ({})",
                        aviso.idPedido(), intento, espera, e.getMessage());
                esperar(espera);
                espera *= 2;
            }
        }
    }

    /** Overridable in tests. */
    protected void esperar(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }
}
