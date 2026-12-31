package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.notificacion.AvisoPedidoService;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * If nobody took an order {@code app.avisos.escalar-minutos} (2) after its Telegram alert, the bot
 * replies to that message with "⚠ Pedido #123 sin atender". Once per order (notificacion_enviada).
 * Same for a transfer nobody checked {@code app.avisos.escalar-transferencia-minutos} (5) after the customer sent it.
 * Runs with the other jobs of {@code SchedulingConfig}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramEscalamientoJob {

    private final TelegramNotificador telegram;
    private final NotificacionEnviadaRepository repository;
    private final AvisoPedidoService avisoPedidoService;
    private final Duration demora;
    private final Duration demoraTransferencia;

    public TelegramEscalamientoJob(TelegramNotificador telegram,
                                   NotificacionEnviadaRepository repository,
                                   AvisoPedidoService avisoPedidoService,
                                   @Value("${app.avisos.escalar-minutos:2}") long escalarMinutos,
                                   @Value("${app.avisos.escalar-transferencia-minutos:5}") long transferenciaMinutos) {
        this.telegram = telegram;
        this.repository = repository;
        this.avisoPedidoService = avisoPedidoService;
        this.demora = Duration.ofMinutes(escalarMinutos);
        this.demoraTransferencia = Duration.ofMinutes(transferenciaMinutos);
    }

    @Scheduled(fixedDelayString = "${app.avisos.escalar-check-ms:30000}", initialDelay = 30_000)
    public void escalar() {
        if (!telegram.activo()) return;
        Instant ahora = Instant.now();
        Instant desde = ahora.minus(avisoPedidoService.getVentana());
        String canal = CanalNotificacion.TELEGRAM.name();
        escalar(repository.findParaEscalar(canal, ahora.minus(demora), desde),
                TipoNotificacion.ESCALADO, AvisoPedidoResponse::pendiente);
        escalar(repository.findTransferenciasParaEscalar(canal, ahora.minus(demoraTransferencia), desde),
                TipoNotificacion.TRANSF_ESCALADA, a -> a.transferenciaAvisadaEn() != null);
    }

    private void escalar(List<NotificacionEnviada> avisos, TipoNotificacion tipo, Predicate<AvisoPedidoResponse> sigueEsperando) {
        String canal = CanalNotificacion.TELEGRAM.name();
        for (NotificacionEnviada n : avisos) {
            Optional<AvisoPedidoResponse> aviso = avisoPedidoService.cargar(n.getIdPedido());
            if (aviso.isEmpty() || !sigueEsperando.test(aviso.get())) continue;
            if (repository.reservar(n.getIdPedido(), canal, tipo.name()) == 0) continue;
            String estado = NotificacionEnviada.ENVIADO;
            try {
                telegram.escalar(aviso.get(), n.getIdMensajeExterno());
                log.info("Pedido {}: aviso {} en Telegram", n.getIdPedido(), tipo);
            } catch (RuntimeException e) {
                estado = NotificacionEnviada.FALLIDO;
                log.error("No se pudo escalar el aviso del pedido {}", n.getIdPedido(), e);
            }
            repository.marcar(n.getIdPedido(), canal, tipo.name(), estado, null);
        }
    }
}
