package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoPedidoResponse;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.service.PagoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The only place that hands order alerts out to the channels ({@link CanalAviso}: screens,
 * Telegram and, later, WhatsApp). Same idea as {@code ArmadoPedido} and {@code StockService}.
 *
 * <p>Each alert is claimed in {@code notificacion_enviada} before it is sent, so a repeated
 * Mercado Pago webhook or two racing events never send it twice. A failing channel is logged
 * and recorded as FALLIDO; it never affects the order nor the other channels.</p>
 */
@Slf4j
@Service
public class NotificacionService {

    public static final String EVENTO_ESTADO = "pedido-estado";
    public static final String EVENTO_TOMADO = "pedido-tomado";

    private final List<CanalAviso> canales;
    private final NotificacionEnviadaRepository repository;
    private final AvisoPedidoService avisoPedidoService;
    private final SseHub hub;

    public NotificacionService(List<CanalAviso> canales,
                               NotificacionEnviadaRepository repository,
                               AvisoPedidoService avisoPedidoService,
                               SseHub hub) {
        this.canales = canales;
        this.repository = repository;
        this.avisoPedidoService = avisoPedidoService;
        this.hub = hub;
    }

    /** Called after the commit of every state change (see {@link AvisosListener}). */
    public void estadoCambiado(PedidoEstadoCambiadoEvent e) {
        if (e.canal() != CanalVenta.ONLINE) {
            return; // counter sales never alert
        }
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idPedido", e.idPedido());
        datos.put("anterior", e.anterior() == null ? null : e.anterior().name());
        datos.put("estado", e.nuevo().name());
        hub.enviar(EVENTO_ESTADO, datos);

        Optional<AvisoPedidoResponse> aviso = avisoPedidoService.cargar(e.idPedido());
        if (aviso.isEmpty()) {
            return;
        }
        if (e.anterior() == EstadoPedido.PENDIENTE && PagoService.TRANSFERENCIA.equals(aviso.get().metodoPago())) {
            cerrarTransferencia(aviso.get()); // confirmed or cancelled: nothing left to check
        }
        if (AvisoPedidoService.esPedidoNuevo(e.anterior(), e.nuevo(), aviso.get().metodoPago())) {
            avisarNuevo(aviso.get());
        } else if (!aviso.get().pendiente()) {
            cerrar(aviso.get());
        }
    }

    /** Called after the commit of "take order". */
    public void pedidoTomado(PedidoTomadoEvent e) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idPedido", e.idPedido());
        datos.put("tomadoPor", e.tomadoPor());
        hub.enviar(EVENTO_TOMADO, datos);
        avisoPedidoService.cargar(e.idPedido()).ifPresent(this::cerrar);
    }

    /** Called after the commit of "Ya transferí": rings on the screens and Telegram until somebody checks it. */
    public void transferenciaAvisada(Long idPedido) {
        Optional<AvisoPedidoResponse> aviso = avisoPedidoService.cargar(idPedido);
        if (aviso.isEmpty() || aviso.get().transferenciaAvisadaEn() == null) {
            return; // checked before we got here
        }
        for (CanalAviso canal : canales) {
            if (!canal.activo() || !reservar(idPedido, canal, TipoNotificacion.TRANSF_AVISADA)) {
                continue;
            }
            try {
                String idMensaje = canal.transferenciaAvisada(aviso.get());
                marcar(idPedido, canal, TipoNotificacion.TRANSF_AVISADA, NotificacionEnviada.ENVIADO, idMensaje);
            } catch (Exception ex) {
                log.error("No se pudo avisar la transferencia del pedido {} por {}", idPedido, canal.canal(), ex);
                marcar(idPedido, canal, TipoNotificacion.TRANSF_AVISADA, NotificacionEnviada.FALLIDO, null);
            }
        }
    }

    /** Called after the commit of "not in the account yet". */
    public void transferenciaRevisada(Long idPedido) {
        avisoPedidoService.cargar(idPedido).ifPresent(this::cerrarTransferencia);
    }

    private void cerrarTransferencia(AvisoPedidoResponse aviso) {
        for (CanalAviso canal : canales) {
            if (!canal.activo()) continue;
            Optional<NotificacionEnviada> avisada = repository.buscar(
                    aviso.idPedido(), canal.canal().name(), TipoNotificacion.TRANSF_AVISADA.name());
            if (avisada.isEmpty() || !NotificacionEnviada.ENVIADO.equals(avisada.get().getEstado())
                    || !reservar(aviso.idPedido(), canal, TipoNotificacion.TRANSF_CERRADA)) {
                continue;
            }
            try {
                canal.transferenciaRevisada(aviso, avisada.get());
                marcar(aviso.idPedido(), canal, TipoNotificacion.TRANSF_CERRADA, NotificacionEnviada.ENVIADO, null);
            } catch (Exception ex) {
                log.error("No se pudo cerrar el aviso de transferencia del pedido {} en {}", aviso.idPedido(), canal.canal(), ex);
                marcar(aviso.idPedido(), canal, TipoNotificacion.TRANSF_CERRADA, NotificacionEnviada.FALLIDO, null);
            }
        }
    }

    /** Sends the "new order" alert through every configured channel, once per channel. */
    public void avisarNuevo(AvisoPedidoResponse aviso) {
        if (!aviso.pendiente()) {
            return; // taken or moved on before we got here
        }
        for (CanalAviso canal : canales) {
            if (!canal.activo() || !reservar(aviso.idPedido(), canal, TipoNotificacion.NUEVO)) {
                continue;
            }
            try {
                String idMensaje = canal.pedidoNuevo(aviso);
                marcar(aviso.idPedido(), canal, TipoNotificacion.NUEVO, NotificacionEnviada.ENVIADO, idMensaje);
                log.info("Aviso de pedido nuevo {} enviado por {}", aviso.idPedido(), canal.canal());
            } catch (Exception ex) {
                log.error("No se pudo avisar el pedido {} por {}", aviso.idPedido(), canal.canal(), ex);
                marcar(aviso.idPedido(), canal, TipoNotificacion.NUEVO, NotificacionEnviada.FALLIDO, null);
            }
        }
    }

    /** Turns the alert off in the channels that sent it (once per channel). */
    public void cerrar(AvisoPedidoResponse aviso) {
        for (CanalAviso canal : canales) {
            if (!canal.activo()) continue;
            Optional<NotificacionEnviada> nuevo = repository.buscar(
                    aviso.idPedido(), canal.canal().name(), TipoNotificacion.NUEVO.name());
            if (nuevo.isEmpty() || !NotificacionEnviada.ENVIADO.equals(nuevo.get().getEstado())) {
                continue;
            }
            if (!reservar(aviso.idPedido(), canal, TipoNotificacion.CERRADO)) {
                continue;
            }
            try {
                canal.avisoCerrado(aviso, nuevo.get());
                marcar(aviso.idPedido(), canal, TipoNotificacion.CERRADO, NotificacionEnviada.ENVIADO, null);
            } catch (Exception ex) {
                log.error("No se pudo cerrar el aviso del pedido {} en {}", aviso.idPedido(), canal.canal(), ex);
                marcar(aviso.idPedido(), canal, TipoNotificacion.CERRADO, NotificacionEnviada.FALLIDO, null);
            }
        }
    }

    private boolean reservar(Long idPedido, CanalAviso canal, TipoNotificacion tipo) {
        return repository.reservar(idPedido, canal.canal().name(), tipo.name()) > 0;
    }

    private void marcar(Long idPedido, CanalAviso canal, TipoNotificacion tipo, String estado, String idMensaje) {
        try {
            repository.marcar(idPedido, canal.canal().name(), tipo.name(), estado, idMensaje);
        } catch (RuntimeException ex) {
            log.error("No se pudo registrar el aviso {} {} del pedido {}", canal.canal(), tipo, idPedido, ex);
        }
    }
}
