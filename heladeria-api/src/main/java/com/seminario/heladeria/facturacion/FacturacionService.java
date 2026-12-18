package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.dto.request.ReceptorRequest;
import com.seminario.heladeria.dto.response.ComprobanteResponse;
import com.seminario.heladeria.dto.response.FacturacionEstadoResponse;
import com.seminario.heladeria.dto.response.PedidoResponse;
import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.exception.ResourceNotFoundException;
import com.seminario.heladeria.repository.ComprobanteRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.service.PagoService;
import com.seminario.heladeria.service.PedidoService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * The invoicing decision of each order and its receipts. Nothing is invoiced on its own: a staff
 * member chooses "invoice" or "no invoice". A sale without an invoice is still recorded like any
 * other (cash, reports, stock) and can be invoiced later; once invoicing was requested it cannot
 * be undone (a wrong invoice is fixed with a credit note, never by hiding it).
 *
 * <pre>
 *   PENDIENTE   → SOLICITADA | SIN_FACTURA
 *   SIN_FACTURA → SOLICITADA            (invoiced later, e.g. the customer comes back for it)
 *   SOLICITADA  → EMITIDA               (ARCA authorized the invoice: {@link EmisorComprobantes})
 * </pre>
 */
@Slf4j
@Service
public class FacturacionService {

    private final PedidoRepository pedidoRepository;
    private final PedidoService pedidoService;
    private final PagoService pagoService;
    private final ComprobanteRepository comprobanteRepository;
    private final ArcaConfig config;
    private final ApplicationEventPublisher publisher;

    public FacturacionService(PedidoRepository pedidoRepository, PedidoService pedidoService, PagoService pagoService,
                              ComprobanteRepository comprobanteRepository, ArcaConfig config,
                              ApplicationEventPublisher publisher) {
        this.pedidoRepository = pedidoRepository;
        this.pedidoService = pedidoService;
        this.pagoService = pagoService;
        this.comprobanteRepository = comprobanteRepository;
        this.config = config;
        this.publisher = publisher;
    }

    /** Where a decision can come from, per decision. */
    static List<FacturacionEstado> origenesPermitidos(boolean facturar) {
        return facturar
                ? List.of(FacturacionEstado.PENDIENTE, FacturacionEstado.SIN_FACTURA)
                : List.of(FacturacionEstado.PENDIENTE);
    }

    /** Validates the customer of an invoice for this amount (throws with a message for the screen). */
    public ReceptorFactura receptor(ReceptorRequest request, java.math.BigDecimal total) {
        return ReceptorFactura.de(request, total, config.getTopeConsumidorFinal());
    }

    /**
     * Creates the invoice of an order (inside the caller's transaction) and issues it with ARCA
     * after the commit. The type (A/B) follows the customer's VAT condition.
     */
    public Comprobante solicitarFactura(Pedido pedido, ReceptorFactura receptor, Usuario operador) {
        if (comprobanteRepository.findFactura(pedido.getIdPedido()).isPresent()) {
            throw new BusinessRuleException("El pedido ya tiene una factura");
        }
        ImportesIva importes = ImportesIva.deTotal(pedido.getTotal());
        Comprobante c = new Comprobante();
        c.setPedido(pedido);
        c.setTipo(receptor.condicion().factura());
        c.setAmbiente(config.getAmbiente());
        c.setPuntoVenta(config.getPuntoVenta());
        aplicar(c, receptor);
        c.setImporteTotal(importes.total());
        c.setImporteNeto(importes.neto());
        c.setImporteIva(importes.iva());
        c.setSolicitadoPor(operador);
        c = comprobanteRepository.save(c);
        publisher.publishEvent(new FacturaSolicitadaEvent(c.getIdComprobante()));
        return c;
    }

    private static void aplicar(Comprobante c, ReceptorFactura receptor) {
        c.setDocTipo(receptor.docTipo());
        c.setDocNro(receptor.docNro());
        c.setCondicionIvaReceptor(receptor.condicion().getCodigo());
        c.setReceptorNombre(receptor.nombre());
    }

    /**
     * Records a staff member's decision on an existing order; "invoice" also creates the invoice.
     * Repeating the same decision is a no-op (double click); two people deciding at once: the
     * first one wins.
     */
    @Transactional
    public PedidoResponse decidir(Long idPedido, boolean facturar, ReceptorRequest receptorRequest, Usuario operador) {
        if (operador == null) {
            throw new BusinessRuleException("No se pudo identificar a quién decide la facturación");
        }
        Pedido pedido = pedidoService.findById(idPedido);
        FacturacionEstado actual = pedido.getFacturacion();
        FacturacionEstado nuevo = facturar ? FacturacionEstado.SOLICITADA : FacturacionEstado.SIN_FACTURA;

        if (actual == null) {
            throw new BusinessRuleException("Este pedido es anterior a la facturación electrónica");
        }
        if (actual == nuevo) {
            return pedidoService.buildResponse(pedido);
        }
        List<FacturacionEstado> origenes = origenesPermitidos(facturar);
        if (!origenes.contains(actual)) {
            throw new BusinessRuleException(motivoRechazo(actual));
        }
        String estadoPago = pagoService.findByPedido(idPedido).map(Pago::getEstadoPago).orElse(null);
        if (!"aprobado".equals(estadoPago)) {
            throw new BusinessRuleException("El pedido todavía no está pagado");
        }
        EstadoPedido estado = pedidoService.estadoActual(idPedido);
        if (estado == EstadoPedido.CANCELADO || estado == EstadoPedido.RECHAZADO) {
            throw new BusinessRuleException("El pedido está " + estado.name().toLowerCase());
        }
        ReceptorFactura receptor = facturar ? receptor(receptorRequest, pedido.getTotal()) : null;

        Instant ahora = Instant.now();
        int filas = pedidoRepository.decidirFacturacion(idPedido, nuevo.name(),
                origenes.stream().map(Enum::name).toList(), operador.getIdUsuario(), ahora);
        if (filas == 0) {
            // Somebody else decided between the check and the update.
            throw new BusinessRuleException("Otra persona ya decidió la facturación de este pedido");
        }
        pedido.decidirFacturacion(nuevo, operador, ahora);
        if (facturar) {
            solicitarFactura(pedido, receptor, operador);
        }
        log.info("Pedido {}: facturación {} → {} por {}", idPedido, actual, nuevo, operador.getEmail());
        return pedidoService.buildResponse(pedido);
    }

    private static String motivoRechazo(FacturacionEstado actual) {
        return switch (actual) {
            case SOLICITADA -> "La factura ya se pidió: no se puede pasar a sin factura";
            case EMITIDA -> "El pedido ya está facturado";
            default -> "No se puede cambiar la facturación de este pedido";
        };
    }

    /** Receipts of an order, oldest first (staff). */
    @Transactional(readOnly = true)
    public List<ComprobanteResponse> comprobantes(Long idPedido) {
        pedidoService.findById(idPedido);
        return comprobanteRepository.findByPedidoIdPedidoOrderByIdComprobanteAsc(idPedido).stream()
                .map(c -> ComprobanteResponse.from(c, config)).toList();
    }

    /** Authorized receipts of an order of this customer (what the customer can download). */
    @Transactional(readOnly = true)
    public List<ComprobanteResponse> comprobantesDelCliente(Long idPedido, Long idUsuario) {
        Pedido pedido = pedidoService.findById(idPedido);
        if (!pedido.perteneceA(idUsuario)) {
            throw new ResourceNotFoundException("Pedido no encontrado");
        }
        return comprobanteRepository.findByPedidoIdPedidoOrderByIdComprobanteAsc(idPedido).stream()
                .filter(c -> c.getEstado() == ComprobanteEstado.AUTORIZADO)
                .map(c -> ComprobanteResponse.from(c, config)).toList();
    }

    /** The tray: receipts by state (null = all) between two days (inclusive), newest first. */
    @Transactional(readOnly = true)
    public List<ComprobanteResponse> buscar(ComprobanteEstado estado, LocalDate desde, LocalDate hasta) {
        ZoneId zona = ZoneId.systemDefault();
        LocalDate hoy = LocalDate.now(zona);
        LocalDate d = desde != null ? desde : hoy.minusDays(30);
        LocalDate h = hasta != null ? hasta : hoy;
        return comprobanteRepository.buscar(estado, d.atStartOfDay(zona).toInstant(),
                        h.plusDays(1).atStartOfDay(zona).toInstant()).stream()
                .map(c -> ComprobanteResponse.from(c, config)).toList();
    }

    @Transactional(readOnly = true)
    public FacturacionEstadoResponse estado() {
        long porResolver = comprobanteRepository.countByEstadoIn(
                List.of(ComprobanteEstado.PENDIENTE, ComprobanteEstado.ENVIANDO, ComprobanteEstado.RECHAZADO));
        return new FacturacionEstadoResponse(config.configurado(), config.faltante(), config.getAmbiente(),
                config.getPuntoVenta(), porResolver);
    }

    /**
     * Retries a pending or rejected receipt now. A rejected invoice can change its customer (and
     * with it its letter); a receipt being sent is only looked up, never re-sent blindly.
     */
    @Transactional
    public ComprobanteResponse reintentar(Long idComprobante, ReceptorRequest receptorRequest) {
        Comprobante c = comprobanteRepository.findById(idComprobante)
                .orElseThrow(() -> new ResourceNotFoundException("Comprobante no encontrado"));
        switch (c.getEstado()) {
            case AUTORIZADO -> throw new BusinessRuleException("El comprobante ya está autorizado");
            case ANULADO -> throw new BusinessRuleException("El comprobante está anulado: el pedido se canceló");
            case RECHAZADO -> {
                if (receptorRequest != null && !c.getTipo().esNotaCredito()) {
                    ReceptorFactura receptor = receptor(receptorRequest, c.getImporteTotal());
                    aplicar(c, receptor);
                    c.setTipo(receptor.condicion().factura());
                }
                c.setEstado(ComprobanteEstado.PENDIENTE);
            }
            default -> { }
        }
        c.setProximoIntento(Instant.now());
        publisher.publishEvent(new FacturaSolicitadaEvent(c.getIdComprobante()));
        return ComprobanteResponse.from(c, config);
    }
}
