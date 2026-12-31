package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.PagoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** A web order in cash is charged when it is delivered: that money joins the open cash shift. */
@Slf4j
@Service
public class CobroEntregaService {

    private final PagoRepository pagoRepository;
    private final TurnoCajaService turnoCajaService;

    public CobroEntregaService(PagoRepository pagoRepository, TurnoCajaService turnoCajaService) {
        this.pagoRepository = pagoRepository;
        this.turnoCajaService = turnoCajaService;
    }

    /**
     * Does nothing for an order that is already paid. The caller already locked the payment; with the till closed the
     * order is not delivered, or the cash would be missing from every shift.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void cobrarSiEsEfectivo(Pedido pedido) {
        Pago pago = pagoRepository.findForUpdateByPedidoIdPedido(pedido.getIdPedido()).orElse(null);
        if (pago == null || !PagoService.EFECTIVO.equals(pago.getMetodoPago()) || !"pendiente".equals(pago.getEstadoPago())) {
            return;
        }
        pedido.setTurno(turnoCajaService.turnoAbierto("Abrí la caja antes de entregar: el efectivo se suma al turno"));
        pago.setEstadoPago("aprobado");
        pago.setFechaPago(Instant.now());
        pago.setMontoRecibido(pago.getMonto());
        pagoRepository.save(pago);
        log.info("Efectivo del pedido {} (${}) cobrado al entregar", pedido.getIdPedido(), pago.getMonto());
    }
}
