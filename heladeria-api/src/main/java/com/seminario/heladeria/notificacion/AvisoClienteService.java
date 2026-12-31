package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.dto.response.AvisoClienteResponse;
import com.seminario.heladeria.dto.response.AvisosClienteResponse;
import com.seminario.heladeria.entity.CanalNotificacion;
import com.seminario.heladeria.entity.CanalVenta;
import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.NotificacionEnviada;
import com.seminario.heladeria.entity.TipoNotificacion;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.UsuarioRepository;
import com.seminario.heladeria.service.PedidoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Keeps the customer up to date with their online order (plan_avisos_cliente.md): live on
 * /orders through SSE, and by e-mail, Web Push and (optionally) WhatsApp at the key steps.
 *
 * <p>"Accepted" is the first of: somebody takes the order, or it moves to EN_PREPARACION. Each
 * alert is claimed in {@code notificacion_enviada} before it is sent (unique per order, channel and
 * type), so taking an order and then preparing it sends a single "accepted" e-mail. A failing
 * channel is recorded as FALLIDO and never affects the order. Counter sales never alert.</p>
 */
@Slf4j
@Service
public class AvisoClienteService {

    public static final String EVENTO_ESTADO = "pedido-estado";

    private final List<CanalCliente> canales;
    private final NotificacionEnviadaRepository repository;
    private final AvisoPedidoService avisoPedidoService;
    private final SseHub hub;
    private final UsuarioRepository usuarioRepository;

    /** Channels whose rows belong to the customer (the staff ones are PANTALLA and TELEGRAM). */
    private static final Set<String> CANALES_DEL_CLIENTE = Set.of(
            CanalNotificacion.EMAIL.name(), CanalNotificacion.PUSH.name(),
            CanalNotificacion.WHATSAPP.name(), CanalNotificacion.WHATSAPP_MANUAL.name());

    public AvisoClienteService(List<CanalCliente> canales,
                               NotificacionEnviadaRepository repository,
                               AvisoPedidoService avisoPedidoService,
                               SseHub hub,
                               UsuarioRepository usuarioRepository) {
        this.canales = canales;
        this.repository = repository;
        this.avisoPedidoService = avisoPedidoService;
        this.hub = hub;
        this.usuarioRepository = usuarioRepository;
    }

    /**
     * Which customer alert a state change triggers, or null when it does not deserve one (a new
     * or paid order the customer just placed, a delivered one, or a cancellation they made).
     */
    public static TipoNotificacion tipoPara(EstadoPedido nuevo, String motivo) {
        if (nuevo == null) return null;
        return switch (nuevo) {
            case EN_PREPARACION -> TipoNotificacion.ACEPTADO;
            case LISTO_PARA_RETIRO -> TipoNotificacion.LISTO;
            case EN_CAMINO -> TipoNotificacion.EN_CAMINO;
            case CANCELADO, RECHAZADO ->
                    PedidoService.MOTIVO_CANCELADO_POR_CLIENTE.equals(motivo) ? null : TipoNotificacion.CANCELADO;
            default -> null;
        };
    }

    /** Called after the commit of every state change (see {@link AvisosListener}). */
    public void estadoCambiado(PedidoEstadoCambiadoEvent e) {
        if (e.canal() != CanalVenta.ONLINE) {
            return; // counter sales have no customer to tell
        }
        Optional<AvisoClienteResponse> aviso = avisoPedidoService.cargarParaCliente(e.idPedido());
        if (aviso.isEmpty()) return;
        TipoNotificacion tipo = tipoPara(e.nuevo(), aviso.get().motivo());
        enVivo(aviso.get(), tipo);
        if (tipo != null) {
            avisar(aviso.get(), tipo);
        }
    }

    /** Called after the commit of "take order": for the customer that is the order being accepted. */
    public void pedidoTomado(PedidoTomadoEvent e) {
        avisoPedidoService.cargarParaCliente(e.idPedido()).ifPresent(aviso -> {
            enVivo(aviso, TipoNotificacion.ACEPTADO);
            avisar(aviso, TipoNotificacion.ACEPTADO);
        });
    }

    /** Called after the commit of "not in the account yet": the customer checks it and may insist. */
    public void transferenciaNoVista(Long idPedido) {
        avisoPedidoService.cargarParaCliente(idPedido).ifPresent(aviso -> {
            enVivo(aviso, TipoNotificacion.TRANSF_NO_VISTA);
            avisar(aviso, TipoNotificacion.TRANSF_NO_VISTA);
        });
    }

    /** Sends the alert through every configured channel that can reach this customer, once per channel. */
    public void avisar(AvisoClienteResponse aviso, TipoNotificacion tipo) {
        for (CanalCliente canal : canales) {
            if (!canal.activo() || !canal.aplica(aviso)) continue;
            // The Cloud API only sends templates approved by Meta, and there is none for this one.
            if (tipo == TipoNotificacion.TRANSF_NO_VISTA && canal.canal() == CanalNotificacion.WHATSAPP) continue;
            if (repository.reservar(aviso.idPedido(), canal.canal().name(), tipo.name()) == 0) continue;
            try {
                String idMensaje = canal.enviar(aviso, tipo);
                marcar(aviso, canal, tipo, NotificacionEnviada.ENVIADO, idMensaje);
                log.info("Aviso al cliente {} del pedido {} enviado por {}", tipo, aviso.idPedido(), canal.canal());
            } catch (Exception ex) {
                log.error("No se pudo avisar {} del pedido {} por {}", tipo, aviso.idPedido(), canal.canal(), ex);
                marcar(aviso, canal, tipo, NotificacionEnviada.FALLIDO, null);
            }
        }
    }

    /** How to reach the customer of an order and which customer alerts already went out (order panel). */
    public AvisosClienteResponse avisosDelPedido(Long idPedido) {
        AvisoClienteResponse aviso = avisoPedidoService.cargarParaCliente(idPedido)
                .orElseThrow(() -> new ResourceNotFoundException("El pedido no es online o no tiene cliente"));
        List<NotificacionEnviada> filas = repository.findByIdPedidoOrderByFechaAsc(idPedido).stream()
                .filter(n -> CANALES_DEL_CLIENTE.contains(n.getCanal().name()))
                .toList();
        Map<Long, String> operadores = usuarioRepository.findAllById(filas.stream()
                        .map(NotificacionEnviada::getIdUsuario).filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Usuario::getIdUsuario, Usuario::getEmail));
        return new AvisosClienteResponse(
                aviso.telefonoWhatsapp(), aviso.aceptaAvisosEmail(), aviso.aceptaWhatsapp(),
                filas.stream().map(n -> new AvisosClienteResponse.Aviso(
                        n.getCanal().name(), n.getTipo().name(), n.getEstado(), n.getFecha(),
                        n.getIdUsuario() == null ? null : operadores.get(n.getIdUsuario()))).toList());
    }

    /**
     * Records that {@code operador} opened WhatsApp to tell the customer (the message itself goes
     * from the shop's WhatsApp, through a wa.me link: it costs nothing and needs no Meta account).
     */
    public AvisosClienteResponse registrarWhatsappManual(Long idPedido, String tipo, Usuario operador) {
        TipoNotificacion t;
        try {
            t = TipoNotificacion.valueOf(tipo == null ? "" : tipo.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Aviso desconocido: " + tipo);
        }
        if (!TipoNotificacion.DEL_CLIENTE.contains(t)) {
            throw new BusinessRuleException("Aviso desconocido: " + tipo);
        }
        AvisoClienteResponse aviso = avisoPedidoService.cargarParaCliente(idPedido)
                .orElseThrow(() -> new ResourceNotFoundException("El pedido no es online o no tiene cliente"));
        if (aviso.telefonoWhatsapp() == null) {
            throw new BusinessRuleException("El cliente no cargó su WhatsApp");
        }
        repository.registrarWhatsappManual(idPedido, t.name(), operador == null ? null : operador.getIdUsuario());
        return avisosDelPedido(idPedido);
    }

    /** Tells the customer's open /orders tabs that the order changed (they reload it). */
    private void enVivo(AvisoClienteResponse aviso, TipoNotificacion tipo) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("idPedido", aviso.idPedido());
        datos.put("estado", aviso.estado());
        datos.put("tipo", tipo == null ? null : tipo.name());
        try {
            hub.enviarACliente(aviso.idCliente(), EVENTO_ESTADO, datos);
        } catch (RuntimeException ex) {
            log.warn("No se pudo avisar en vivo el pedido {}", aviso.idPedido(), ex);
        }
    }

    private void marcar(AvisoClienteResponse aviso, CanalCliente canal, TipoNotificacion tipo,
                        String estado, String idMensaje) {
        try {
            repository.marcar(aviso.idPedido(), canal.canal().name(), tipo.name(), estado, idMensaje);
        } catch (RuntimeException ex) {
            log.error("No se pudo registrar el aviso {} {} del pedido {}", canal.canal(), tipo, aviso.idPedido(), ex);
        }
    }
}
