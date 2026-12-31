package com.seminario.heladeria.service;

import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.exceptions.MPException;
import com.seminario.heladeria.entity.EstadoPedido;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
public class PagoService {

    public static final String MERCADO_PAGO = "mercado_pago";
    public static final String EFECTIVO = "efectivo";
    /** Counter payments charged on the card terminal (posnet) or by bank transfer. */
    public static final String DEBITO = "debito";
    public static final String CREDITO = "credito";
    public static final String TRANSFERENCIA = "transferencia";
    public static final Set<String> METODOS_MOSTRADOR = Set.of(EFECTIVO, DEBITO, CREDITO, TRANSFERENCIA);

    private final PagoRepository pagoRepository;
    private final HistorialEstadoRepository historialEstadoRepository;
    private final MercadoPagoGateway mercadoPagoGateway;
    private final EstadoPedidoRegistro estadoPedidoRegistro;
    private final String notificationUrl;
    private final String accessToken;
    private final int preferenceTtlMinutes;
    /** This bean through its proxy, so calls to its own @Transactional methods open the transaction. */
    private PagoService self = this;

    public PagoService(PagoRepository pagoRepository,
                       HistorialEstadoRepository historialEstadoRepository,
                       MercadoPagoGateway mercadoPagoGateway,
                       EstadoPedidoRegistro estadoPedidoRegistro,
                       @Value("${mercadopago.notification-url:}") String notificationUrl,
                       @Value("${mercadopago.access-token:}") String accessToken,
                       @Value("${mercadopago.preference-ttl-minutes:30}") int preferenceTtlMinutes) {
        this.pagoRepository = pagoRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.mercadoPagoGateway = mercadoPagoGateway;
        this.estadoPedidoRegistro = estadoPedidoRegistro;
        this.notificationUrl = notificationUrl;
        this.accessToken = accessToken;
        this.preferenceTtlMinutes = preferenceTtlMinutes;
    }

    @org.springframework.beans.factory.annotation.Autowired
    void setSelf(@org.springframework.context.annotation.Lazy PagoService self) {
        this.self = self;
    }

    public int getPreferenceTtlMinutes() {
        return preferenceTtlMinutes;
    }

    // ---------------------------------------------------------------------
    // Creation
    // ---------------------------------------------------------------------

    @Transactional
    public Pago crearPagoEfectivo(Pedido pedido) {
        return pagoRepository.findByPedidoIdPedido(pedido.getIdPedido())
                .orElseGet(() -> pagoRepository.save(nuevoPago(pedido, EFECTIVO)));
    }

    /** Web order paid by transfer: stays "pendiente" until a person confirms it ({@link TransferenciaService}). */
    @Transactional
    public Pago crearPagoTransferencia(Pedido pedido) {
        return pagoRepository.save(nuevoPago(pedido, TRANSFERENCIA));
    }

    /**
     * Creates the payment record and the Mercado Pago checkout preference (its link is stored
     * in {@code init_point}). If Mercado Pago fails a {@link BusinessRuleException} is thrown,
     * so the surrounding order transaction (order, stock, payment) rolls back.
     */
    @Transactional
    public Pago crearPagoConMP(Pedido pedido) {
        var existente = pagoRepository.findByPedidoIdPedido(pedido.getIdPedido());
        if (existente.isPresent()) {
            return existente.get();
        }
        if (accessToken == null || accessToken.isBlank()) {
            throw new BusinessRuleException("El pago con Mercado Pago no está disponible en este momento");
        }
        Pago pago = pagoRepository.saveAndFlush(nuevoPago(pedido, MERCADO_PAGO));
        pago.setInitPoint(crearPreferenciaMP(pedido));
        return pagoRepository.save(pago);
    }

    /**
     * Records a payment already collected at the counter (cash, card on the posnet or
     * transfer): it is approved on creation. For cash {@code montoRecibido} must cover the
     * total; for the other methods the exact total is charged, so it is stored as received.
     */
    @Transactional
    public Pago registrarPagoMostrador(Pedido pedido, String metodo, BigDecimal montoRecibido) {
        if (!METODOS_MOSTRADOR.contains(metodo)) {
            throw new BusinessRuleException("Medio de pago inválido para el mostrador");
        }
        BigDecimal recibido = pedido.getTotal();
        if (EFECTIVO.equals(metodo)) {
            if (montoRecibido == null) {
                throw new BusinessRuleException("Ingresá el monto recibido en efectivo");
            }
            if (montoRecibido.compareTo(pedido.getTotal()) < 0) {
                throw new BusinessRuleException("El monto recibido no alcanza para cubrir el total");
            }
            recibido = montoRecibido.setScale(2, RoundingMode.HALF_UP);
        }
        Pago pago = nuevoPago(pedido, metodo);
        pago.setEstadoPago("aprobado");
        pago.setMontoRecibido(recibido);
        return pagoRepository.save(pago);
    }

    private Pago nuevoPago(Pedido pedido, String metodo) {
        Pago pago = new Pago();
        pago.setMonto(pedido.getTotal());
        pago.setFechaPago(Instant.now());
        pago.setMetodoPago(metodo);
        pago.setEstadoPago("pendiente");
        pago.setPedido(pedido);
        return pago;
    }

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

    // ---------------------------------------------------------------------
    // Mercado Pago notifications
    // ---------------------------------------------------------------------

    /**
     * Processes a Mercado Pago payment notification. Status, reference and amount are always
     * read from the Mercado Pago API, never from the notification body.
     *
     * <p>PENDIENTE -> PAGADO when approved. A rejected payment leaves the order PENDIENTE with its stock held: the
     * customer may try again or send a transfer, and {@code PagoExpiracionJob} cancels it if nobody pays in time.
     * Repeated notifications are ignored.</p>
     */
    public void procesarNotificacionMP(Long paymentId) throws MPException, MPApiException {
        // Outside the transaction: a slow Mercado Pago must not keep a database connection busy.
        MercadoPagoGateway.PagoMP pagoMP = mercadoPagoGateway.obtenerPago(paymentId);
        self.aplicarPagoMP(paymentId, pagoMP);
    }

    /** Second half of {@link #procesarNotificacionMP}: public only so that its transaction applies. */
    @Transactional
    public void aplicarPagoMP(Long paymentId, MercadoPagoGateway.PagoMP pagoMP) {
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

        Pago pago = pagoRepository.findForUpdateByPedidoIdPedido(idPedido).orElse(null);
        if (pago == null) {
            log.warn("Pago MP {} referencia al pedido {} que no tiene pago registrado", paymentId, idPedido);
            return;
        }
        if (!MERCADO_PAGO.equals(pago.getMetodoPago())) {
            if ("approved".equals(pagoMP.status())) {
                // The staff had already confirmed a transfer for it: the customer paid twice.
                log.error("Pago MP {} aprobado para el pedido {}, que se cobró por otro medio: requiere revisión/reembolso manual",
                        paymentId, idPedido);
            } else {
                log.warn("Pago MP {} referencia al pedido {} que no es de Mercado Pago", paymentId, idPedido);
            }
            return;
        }
        if ("aprobado".equals(pago.getEstadoPago())) {
            log.info("Pago del pedido {} ya estaba aprobado, notificación repetida ignorada", idPedido);
            return;
        }

        String status = pagoMP.status() == null ? "" : pagoMP.status();
        switch (status) {
            case "approved" -> aprobar(pago, pagoMP, paymentId);
            case "rejected", "cancelled" -> rechazar(pago);
            case "pending", "in_process", "authorized" -> {
                if ("pendiente".equals(pago.getEstadoPago()) || "rechazado".equals(pago.getEstadoPago())) {
                    pago.setEstadoPago("en_proceso");
                    pagoRepository.save(pago);
                }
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
        if (!EstadoPedido.PENDIENTE.name().equals(ultimoEstado)) {
            // E.g. the order was cancelled/expired or a previous attempt was rejected, but the
            // buyer still completed the payment: money was taken, a person has to sort it out.
            log.error("Pago MP {} aprobado para el pedido {} en estado {}: requiere revisión/reembolso manual",
                    paymentId, pedido.getIdPedido(), ultimoEstado);
            return;
        }

        registrarEstado(pedido, EstadoPedido.PAGADO, "Pago aprobado via Mercado Pago (pago #" + paymentId + ")");
    }

    /** Only the payment: the order waits for another attempt, a transfer or its expiration. */
    private void rechazar(Pago pago) {
        if (!"pendiente".equals(pago.getEstadoPago()) && !"en_proceso".equals(pago.getEstadoPago())) {
            return;
        }
        pago.setEstadoPago("rechazado");
        pagoRepository.save(pago);
    }

    /** Only called from PENDIENTE (the caller checks it first). */
    private void registrarEstado(Pedido pedido, EstadoPedido estado, String notas) {
        estadoPedidoRegistro.registrar(pedido, EstadoPedido.PENDIENTE, estado, notas, null);
    }

    private String getUltimoEstado(Long idPedido) {
        return historialEstadoRepository
                .findByPedidoIdPedidoOrderByFechaHoraAsc(idPedido)
                .stream()
                .reduce((first, second) -> second)
                .map(HistorialEstado::getEstado)
                .orElse(EstadoPedido.PENDIENTE.name());
    }

    // ---------------------------------------------------------------------
    // Expiration and queries
    // ---------------------------------------------------------------------

    public Pago findById(Long idPago) {
        return pagoRepository.findById(idPago)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado: " + idPago));
    }

    @Transactional
    public void marcarCancelado(Pago pago) {
        pago.setEstadoPago("cancelado");
        pagoRepository.save(pago);
    }

    /**
     * Locks the payment until the transaction ends, so confirming a transfer and cancelling or rejecting its order
     * never happen at the same time. Must run before reading the order's state.
     */
    @Transactional
    public void bloquear(Long idPedido) {
        pagoRepository.findForUpdateByPedidoIdPedido(idPedido);
    }

    /** Web order in cash whose money has not been collected yet (it is charged on delivery). */
    public boolean esEfectivoSinCobrar(Long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido)
                .filter(p -> EFECTIVO.equals(p.getMetodoPago()) && "pendiente".equals(p.getEstadoPago()))
                .isPresent();
    }

    /** The order ended without the transfer or the cash arriving: its payment is closed too. */
    @Transactional
    public void cerrarPagoPendiente(Long idPedido, String estadoPago) {
        pagoRepository.findByPedidoIdPedido(idPedido)
                .filter(p -> !MERCADO_PAGO.equals(p.getMetodoPago()) && "pendiente".equals(p.getEstadoPago()))
                .ifPresent(p -> {
                    p.setEstadoPago(estadoPago);
                    pagoRepository.save(p);
                });
    }

    /** Mercado Pago payments still unpaid (or rejected) after the preference expired. */
    @Transactional(readOnly = true)
    public List<Pago> findPagosMPVencidos(Instant limite) {
        return pagoRepository.findByMetodoPagoAndEstadoPagoInAndCreatedAtBefore(
                MERCADO_PAGO, List.of("pendiente", "rechazado"), limite);
    }

    public Optional<Pago> findByPedido(Long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido);
    }

    /** Payments of many orders in one query. */
    public List<Pago> findByPedidos(List<Long> idsPedido) {
        return pagoRepository.findByPedidoIdPedidoIn(idsPedido);
    }

    public String getInitPoint(Long idPedido) {
        return pagoRepository.findByPedidoIdPedido(idPedido).map(Pago::getInitPoint).orElse(null);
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
