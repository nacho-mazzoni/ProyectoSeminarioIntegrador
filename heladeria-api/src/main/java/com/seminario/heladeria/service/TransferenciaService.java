package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.notificacion.TransferenciaAvisadaEvent;
import com.seminario.heladeria.notificacion.TransferenciaNoVistaEvent;
import com.seminario.heladeria.repository.NotificacionEnviadaRepository;
import com.seminario.heladeria.repository.PagoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * A person confirms that the transfer of a web order arrived: it is paid and joins the open cash shift. Also for an
 * order that started with Mercado Pago and was never paid there: the customer sent a transfer instead.
 */
@Slf4j
@Service
public class TransferenciaService {

    private final PagoRepository pagoRepository;
    private final TurnoCajaService turnoCajaService;
    private final EstadoPedidoRegistro estadoPedidoRegistro;
    private final NotificacionEnviadaRepository notificacionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TransferenciaService(PagoRepository pagoRepository,
                                TurnoCajaService turnoCajaService,
                                EstadoPedidoRegistro estadoPedidoRegistro,
                                NotificacionEnviadaRepository notificacionRepository,
                                ApplicationEventPublisher eventPublisher) {
        this.pagoRepository = pagoRepository;
        this.turnoCajaService = turnoCajaService;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
        this.notificacionRepository = notificacionRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * The customer says the transfer was sent: the shop is alerted until somebody checks the account. It proves
     * nothing, so the order stays unpaid. Saying it again while nobody checked does not alert twice.
     */
    @Transactional
    public void avisar(Long idPedido) {
        Pago pago = pendiente(idPedido);
        if (pago.getTransferenciaAvisadaEn() != null) {
            return;
        }
        pago.setTransferenciaAvisadaEn(Instant.now());
        pago.setTransferenciaNoVistaEn(null);
        pagoRepository.save(pago);
        notificacionRepository.olvidarTransferencia(idPedido);
        eventPublisher.publishEvent(new TransferenciaAvisadaEvent(idPedido));
        log.info("El cliente avisó la transferencia del pedido {}", idPedido);
    }

    /** Somebody looked and it is not in the account yet: turns the alert off and tells the customer. */
    @Transactional
    public void noVista(Long idPedido, Usuario operador) {
        Pago pago = pendiente(idPedido);
        if (pago.getTransferenciaAvisadaEn() == null) {
            throw new BusinessRuleException("No hay un aviso de transferencia para revisar en este pedido");
        }
        pago.setTransferenciaAvisadaEn(null);
        pago.setTransferenciaNoVistaEn(Instant.now());
        pagoRepository.save(pago);
        eventPublisher.publishEvent(new TransferenciaNoVistaEvent(idPedido));
        log.info("{} buscó la transferencia del pedido {} y todavía no está",
                operador == null ? "?" : operador.getEmail(), idPedido);
    }

    /** Locks the payment (same lock as confirming or cancelling) and checks it still waits for a transfer. */
    private Pago pendiente(Long idPedido) {
        Pago pago = pagoRepository.findForUpdateByPedidoIdPedido(idPedido)
                .orElseThrow(() -> new BusinessRuleException("El pedido no tiene un pago registrado"));
        if (!PagoService.TRANSFERENCIA.equals(pago.getMetodoPago())) {
            throw new BusinessRuleException("Este pedido no se paga por transferencia");
        }
        if ("aprobado".equals(pago.getEstadoPago())) {
            throw new BusinessRuleException("La transferencia ya está confirmada");
        }
        if (!"pendiente".equals(pago.getEstadoPago())) {
            throw new BusinessRuleException("Este pedido ya no espera una transferencia");
        }
        return pago;
    }

    /**
     * The caller already locked the payment and checked that the order is PENDIENTE. Payment, shift and state change
     * together: with the till closed nothing is confirmed.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void confirmar(Pedido pedido, Usuario operador) {
        Pago pago = pagoRepository.findForUpdateByPedidoIdPedido(pedido.getIdPedido())
                .orElseThrow(() -> new BusinessRuleException("El pedido no tiene un pago registrado"));
        boolean eraMercadoPago = PagoService.MERCADO_PAGO.equals(pago.getMetodoPago());
        if (!"pendiente".equals(pago.getEstadoPago())
                && !(eraMercadoPago && List.of("rechazado", "en_proceso").contains(pago.getEstadoPago()))) {
            throw new BusinessRuleException("La transferencia ya no está pendiente");
        }
        pedido.setTurno(turnoCajaService.turnoAbierto("Abrí la caja antes de confirmar la transferencia"));
        pago.setMetodoPago(PagoService.TRANSFERENCIA);
        pago.setEstadoPago("aprobado");
        pago.setFechaPago(Instant.now());
        pago.setMontoRecibido(pago.getMonto());
        pagoRepository.save(pago);
        estadoPedidoRegistro.registrar(pedido, EstadoPedido.PENDIENTE, EstadoPedido.PAGADO,
                eraMercadoPago ? "Transferencia confirmada (iba a pagar con Mercado Pago)" : "Transferencia confirmada", operador);
        log.info("Transferencia del pedido {} (${}) confirmada por {}", pedido.getIdPedido(), pago.getMonto(),
                operador == null ? "?" : operador.getEmail());
    }
}
