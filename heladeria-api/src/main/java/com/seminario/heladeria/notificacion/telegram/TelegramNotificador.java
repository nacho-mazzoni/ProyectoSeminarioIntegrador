package com.seminario.heladeria.notificacion.telegram;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.notificacion.CanalAviso;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Telegram channel for the phone in the back room: a message to the staff group per new order,
 * edited when somebody takes it, and a reply if nobody does in time.
 *
 * <p>Without {@code TELEGRAM_BOT_TOKEN} and {@code TELEGRAM_CHAT_ID} it does nothing (tests and
 * unconfigured environments are not affected). Failures are retried with a growing wait and
 * logged; a Telegram failure never makes an order fail.</p>
 */
@Slf4j
@Component
@Order(2)
public class TelegramNotificador implements CanalAviso {

    private final TelegramClient client;
    private final String chatId;
    private final String urlPanel;
    private final int intentos;
    private final long esperaInicialMs;
    private final boolean polling;
    /** Telegram user id -> staff e-mail: who may press "Tomar". */
    private final Map<Long, String> usuarios;

    @Autowired
    public TelegramNotificador(TelegramClient client,
                               @Value("${app.telegram.chat-id:}") String chatId,
                               @Value("${app.public-web-url:}") String urlPanel,
                               @Value("${app.telegram.reintentos:3}") int intentos,
                               @Value("${app.telegram.espera-inicial-ms:1000}") long esperaInicialMs,
                               @Value("${app.telegram.polling:true}") boolean polling,
                               @Value("${app.telegram.usuarios:}") String usuarios) {
        this.client = client;
        this.chatId = chatId == null ? "" : chatId.trim();
        this.urlPanel = urlPanel;
        this.intentos = Math.max(1, intentos);
        this.esperaInicialMs = Math.max(0, esperaInicialMs);
        this.polling = polling;
        this.usuarios = parsearUsuarios(usuarios);
    }

    @Override
    public CanalNotificacion canal() {
        return CanalNotificacion.TELEGRAM;
    }

    @Override
    public boolean activo() {
        return client.configurado() && !chatId.isEmpty();
    }

    /** The "Tomar" button is offered only when somebody can use it (linked staff and polling on). */
    public boolean tomarHabilitado() {
        return activo() && polling && !usuarios.isEmpty();
    }

    public String getChatId() {
        return chatId;
    }

    /** Staff e-mail linked to a Telegram user, or null. */
    public String emailDe(long idUsuarioTelegram) {
        return usuarios.get(idUsuarioTelegram);
    }

    @Override
    public String pedidoNuevo(AvisoPedidoResponse aviso) {
        Object teclado = tomarHabilitado()
                ? Map.of("inline_keyboard", List.of(List.of(
                        Map.of("text", "🙋 Tomar pedido", "callback_data", "tomar:" + aviso.idPedido()))))
                : null;
        String texto = TelegramMensajes.nuevo(aviso, urlPanel);
        long idMensaje = conReintentos("aviso del pedido " + aviso.idPedido(),
                () -> client.enviarMensaje(chatId, texto, teclado, null));
        return String.valueOf(idMensaje);
    }

    @Override
    public void avisoCerrado(AvisoPedidoResponse aviso, NotificacionEnviada nuevo) {
        if (nuevo.getIdMensajeExterno() == null) return;
        long idMensaje = Long.parseLong(nuevo.getIdMensajeExterno());
        String texto = TelegramMensajes.nuevo(aviso, urlPanel) + "\n\n" + TelegramMensajes.cierre(aviso, Instant.now());
        conReintentos("cierre del pedido " + aviso.idPedido(), () -> {
            client.editarMensaje(chatId, idMensaje, texto);
            return null;
        });
    }

    @Override
    public String transferenciaAvisada(AvisoPedidoResponse aviso) {
        String texto = TelegramMensajes.transferencia(aviso, urlPanel);
        return String.valueOf(conReintentos("aviso de transferencia del pedido " + aviso.idPedido(),
                () -> client.enviarMensaje(chatId, texto, null, null)));
    }

    @Override
    public void transferenciaRevisada(AvisoPedidoResponse aviso, NotificacionEnviada avisada) {
        if (avisada.getIdMensajeExterno() == null) return;
        long idMensaje = Long.parseLong(avisada.getIdMensajeExterno());
        String texto = TelegramMensajes.transferencia(aviso, urlPanel) + "\n\n"
                + TelegramMensajes.cierreTransferencia(aviso, Instant.now());
        conReintentos("cierre de la transferencia del pedido " + aviso.idPedido(), () -> {
            client.editarMensaje(chatId, idMensaje, texto);
            return null;
        });
    }

    /** Replies to the original message: "⚠ Pedido #123 sin atender", or that nobody checked its transfer. */
    public void escalar(AvisoPedidoResponse aviso, String idMensajeOriginal) {
        Long responderA = idMensajeOriginal == null ? null : Long.valueOf(idMensajeOriginal);
        String texto = aviso.transferenciaAvisadaEn() != null
                ? TelegramMensajes.transferenciaEscalada(aviso, Instant.now())
                : TelegramMensajes.escalado(aviso, Instant.now());
        conReintentos("escalamiento del pedido " + aviso.idPedido(),
                () -> client.enviarMensaje(chatId, texto, null, responderA));
    }

    /** Retries network errors, 429 and 5xx, waiting 1 s, 2 s, 4 s... (or what Telegram asks for). */
    <T> T conReintentos(String que, Supplier<T> llamada) {
        long espera = esperaInicialMs;
        for (int intento = 1; ; intento++) {
            try {
                return llamada.get();
            } catch (TelegramException e) {
                if (!e.isReintentable() || intento >= intentos) {
                    log.error("Telegram: falló el {} (intento {}/{}): {}", que, intento, intentos, e.getMessage());
                    throw e;
                }
                long esperar = e.getEsperarSegundos() > 0 ? Math.min(e.getEsperarSegundos() * 1000L, 30_000L) : espera;
                log.warn("Telegram: falló el {} (intento {}/{}), reintento en {} ms: {}",
                        que, intento, intentos, esperar, e.getMessage());
                dormir(esperar);
                espera *= 2;
            }
        }
    }

    private static void dormir(long ms) {
        if (ms <= 0) return;
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new TelegramException("Reintento interrumpido", 0, false, 0);
        }
    }

    /** "123456789:cajero@rumba.com, 987654321:admin@rumba.com" -> {123456789=cajero@rumba.com, ...}. */
    static Map<Long, String> parsearUsuarios(String valor) {
        if (valor == null || valor.isBlank()) return Collections.emptyMap();
        Map<Long, String> out = new HashMap<>();
        for (String par : valor.split(",")) {
            String[] partes = par.trim().split(":", 2);
            if (partes.length != 2) {
                log.warn("TELEGRAM_USUARIOS: entrada ignorada '{}' (formato idTelegram:email)", par.trim());
                continue;
            }
            try {
                out.put(Long.parseLong(partes[0].trim()), partes[1].trim().toLowerCase(Locale.ROOT));
            } catch (NumberFormatException e) {
                log.warn("TELEGRAM_USUARIOS: id de Telegram inválido '{}'", partes[0].trim());
            }
        }
        return Collections.unmodifiableMap(out);
    }
}
