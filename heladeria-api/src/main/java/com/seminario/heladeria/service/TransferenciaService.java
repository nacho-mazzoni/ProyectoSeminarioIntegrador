package com.seminario.heladeria.service;

import com.seminario.heladeria.entity.EstadoPedido;
import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.entity.Usuario;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.PagoRepository;
import lombok.extern.slf4j.Slf4j;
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

    public TransferenciaService(PagoRepository pagoRepository,
                                TurnoCajaService turnoCajaService,
                                EstadoPedidoRegistro estadoPedidoRegistro) {
        this.pagoRepository = pagoRepository;
        this.turnoCajaService = turnoCajaService;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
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
