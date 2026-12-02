package com.seminario.heladeria.service;

import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.seminario.heladeria.entity.HistorialEstado;
import com.seminario.heladeria.entity.Pago;
import com.seminario.heladeria.entity.Pedido;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.HistorialEstadoRepository;
import com.seminario.heladeria.repository.PagoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

@Slf4j
@Service
public class PagoService {

    public static final String MERCADO_PAGO = "mercado_pago";

    private final PagoRepository pagoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final MercadoPagoGateway mercadoPagoGateway;
    private final String notificationUrl;
    private final int preferenceTtlMinutes;

    public PagoService(PagoRepository pagoRepository,
                       HistorialEstadoRepository historialEstadoRepository,
                       MercadoPagoGateway mercadoPagoGateway,
                       @Value("${mercadopago.notification-url:}") String notificationUrl,
                       @Value("${mercadopago.preference-ttl-minutes:30}") int preferenceTtlMinutes) {
        this.pagoRepository = pagoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.mercadoPagoGateway = mercadoPagoGateway;
        this.notificationUrl = notificationUrl;
        this.preferenceTtlMinutes = preferenceTtlMinutes;
    }

    public int getPreferenceTtlMinutes() {
        return preferenceTtlMinutes;
    }

    @Transactional
    public Pago crearPagoEfectivo(Pedido pedido) {
        return crearPago(pedido, "efectivo");
    }

    @Transactional
    public Pago crearPagoConMP(Pedido pedido) {
        return crearPago(pedido, MERCADO_PAGO);
    }

    private Pago crearPago(Pedido pedido, String metodo) {
        Pago pago = new Pago();
        pago.setMonto(pedido.getTotal());
        pago.setFechaPago(Instant.now());
        pago.setMetodoPago(metodo);
        pago.setEstadoPago("pendiente");
        pago.setPedido(pedido);
        return pagoRepository.save(pago);
    }

    /**
     * Creates the Mercado Pago checkout preference. Throws a {@link BusinessRuleException}
     * on failure so the surrounding transaction (order + stock) is rolled back.
     */
    public String crearPreferenciaMP(Pedido pedido) {
        try {
            OffsetDateTime expiracion = OffsetDateTime.now().plusMinutes(preferenceTtlMinutes);
            return mercadoPagoGateway.crearPreferencia(
                    pedido.getIdPedido(), pedido.getTotal(), notificationUrl, expiracion);
        } catch (MPException | MPApiException e) {
            log.error("Error al crear preferencia de pago en Mercado Pago para pedido {}", pedido.getIdPedido(), e);
            throw new BusinessRuleException("No se pudo iniciar el pago con Mercado Pago. Intentá de nuevo en unos minutos.");
        }
    }

    /**
     * Processes a Mercado Pago payment notification. The payment data is always read from
     * the Mercado Pago API, never from the notification body.
     */
    @Transactional
    public void procesarNotificacionMP(Long paymentId) throws MPException, MPApiException {
        MercadoPagoGateway.PagoMP pagoMP = mercadoPagoGateway.obtenerPago(paymentId);

        if (pagoMP.externalReference() == null || pagoMP.externalReference().isBlank()) {
            log.warn("Pago MP {} sin external_reference, se ignora", paymentId);
            return;
        }

        Long idPedido;
        try {
            idPedido = Long.parseLong(pagoMP.externalReference());
        } catch (NumberFormatException e) {
            log.warn("Pago MP {} con external_reference inválida: {}", paymentId, pagoMP.externalReference());
            return;
        }

        Pago pago = pagoRepository.findByPedidoIdPedido(idPedido).orElse(null);
        if (pago == null) {
            log.warn("Pago MP {} referencia al pedido {} que no tiene pago registrado", paymentId, idPedido);
            return;
        }
        if (!MERCADO_PAGO.equals(pago.getMetodoPago())) {
            log.warn("Pago MP {} referencia al pedido {} que no es de Mercado Pago", paymentId, idPedido);
            return;
        }
        if ("aprobado".equals(pago.getEstadoPago())) {
            log.info("Pago del pedido {} ya estaba aprobado, notificación repetida ignorada", idPedido);
            return;
        }

        String status = pagoMP.status() == null ? "" : pagoMP.status();
        switch (status) {
            case "approved" -> aprobar(pago, pagoMP, paymentId);
            case "rejected", "cancelled" -> {
                // The buyer can retry within the same preference; the expiration job
                // cancels the order (and restores stock) if it is never approved.
                pago.setEstadoPago("rechazado");
                pagoRepository.save(pago);
            }
            case "pending", "in_process", "authorized" -> {
                pago.setEstadoPago("en_proceso");
                pagoRepository.save(pago);
            }
            default -> log.warn("Estado de pago MP no manejado para pedido {}: {}", idPedido, status);
        }
    }

    private void aprobar(Pago pago, MercadoPagoGateway.PagoMP pagoMP, Long paymentId) {
        Pedido pedido = pago.getPedido();

        if (pagoMP.transactionAmount() == null || pedido.getTotal().compareTo(pagoMP.transactionAmount()) != 0) {
            log.error("Monto de pago MP {} ({}) no coincide con el total del pedido {} ({}). No se aprueba.",
                    paymentId, pagoMP.transactionAmount(), pedido.getIdPedido(), pedido.getTotal());
            return;
        }

        pago.setEstadoPago("aprobado");
        pago.setFechaPago(Instant.now());
        pagoRepository.save(pago);

        String ultimoEstado = getUltimoEstado(pedido.getIdPedido());
        if ("CANCELADO".equals(ultimoEstado)) {
            log.error("Pago MP {} aprobado para el pedido {} que ya estaba CANCELADO: requiere reembolso manual",
                    paymentId, pedido.getIdPedido());
            return;
        }

        HistorialEstado historial = new HistorialEstado();
        historial.setFechaHora(Instant.now());
        historial.setEstado("PAGADO");
        historial.setNotas("Pago aprobado via Mercado Pago (pago #" + paymentId + ")");
        historial.setPedido(pedido);
        historialEstadoRepository.save(historial);
    }

    private String getUltimoEstado(Long idPedido) {
        return historialEstadoRepository
                .findByPedidoIdPedidoOrderByFechaHoraAsc(idPedido)
                .stream()
                .reduce((first, second) -> second)
                .map(HistorialEstado::getEstado)
                .orElse("PENDIENTE");
    }

    public Pago findById(Long idPago) {
        return pagoRepository.findById(idPago)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado: " + idPago));
    }

    @Transactional
    public void actualizarMonto(Pedido pedido) {
        pagoRepository.findByPedidoIdPedido(pedido.getIdPedido()).ifPresent(pago -> {
            pago.setMonto(pedido.getTotal());
            pagoRepository.save(pago);
        });
    }

    @Transactional
    public void marcarCancelado(Pago pago) {
        pago.setEstadoPago("cancelado");
        pagoRepository.save(pago);
    }

    @Transactional(readOnly = true)
    public List<Pago> findPagosMPVencidos(Instant limite) {
        return pagoRepository.findByMetodoPagoAndEstadoPagoInAndCreatedAtBefore(
                MERCADO_PAGO, List.of("pendiente", "rechazado"), limite);
    }

    public String getEstadoPago(Long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido)
                .map(Pago::getEstadoPago)
                .orElse(null);
    }

    public String getMetodoPago(Long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido)
                .map(Pago::getMetodoPago)
                .orElse(null);
    }
}
