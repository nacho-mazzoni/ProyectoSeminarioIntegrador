package com.seminario.heladeria.facturacion;

import com.seminario.heladeria.entity.*;
import com.seminario.heladeria.repository.ComprobanteRepository;
import com.seminario.heladeria.repository.PedidoRepository;
import com.seminario.heladeria.service.PedidoService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Issues receipts with ARCA, one at a time on a thread of its own (numbers are correlative per
 * point of sale and type, so two receipts are never numbered at once). Never invoices twice:
 *
 * <ol>
 *   <li>The next number (last authorized + 1) is saved as ENVIANDO <em>before</em> asking for the CAE.</li>
 *   <li>If ARCA does not answer for sure (timeout, dropped connection), the receipt stays ENVIANDO
 *       with its number; the next attempt first asks ARCA whether it authorized that number.</li>
 *   <li>A rejection frees the number (RECHAZADO); the staff can retry with other customer data.</li>
 * </ol>
 *
 * A failure never touches the sale: the receipt waits and the job retries it (1, 5, 30, 60 min).
 */
@Slf4j
@Component
public class EmisorComprobantes {

    /** ARCA code: the number is not the next one (someone else used the point of sale). */
    private static final String NO_CORRELATIVO = "10016";
    private static final List<Duration> ESPERAS = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofMinutes(60));

    private final ComprobanteRepository comprobanteRepository;
    private final PedidoRepository pedidoRepository;
    private final PedidoService pedidoService;
    private final WsfeClient wsfe;
    private final ArcaConfig config;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ExecutorService executor;
    private final Set<Long> enCola = ConcurrentHashMap.newKeySet();

    public EmisorComprobantes(ComprobanteRepository comprobanteRepository, PedidoRepository pedidoRepository,
                              PedidoService pedidoService, WsfeClient wsfe, ArcaConfig config,
                              PlatformTransactionManager transactionManager) {
        this.comprobanteRepository = comprobanteRepository;
        this.pedidoRepository = pedidoRepository;
        this.pedidoService = pedidoService;
        this.wsfe = wsfe;
        this.config = config;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = Clock.systemDefaultZone();
        this.executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1000), r -> {
            Thread t = new Thread(r, "arca-emisor");
            t.setDaemon(true);
            return t;
        });
    }

    /** Queues a receipt (ignored if it is already queued). */
    public void encolar(Long idComprobante) {
        if (!enCola.add(idComprobante)) return;
        ejecutar(() -> {
            enCola.remove(idComprobante);
            emitir(idComprobante);
        });
    }

    /** Runs a task on the issuing thread (also used for cancellations, so they never race an issue). */
    void ejecutar(Runnable tarea) {
        try {
            executor.execute(() -> {
                try {
                    tarea.run();
                } catch (RuntimeException e) {
                    log.error("ARCA: error inesperado en el emisor", e);
                }
            });
        } catch (RuntimeException e) {
            log.error("ARCA: cola del emisor llena o cerrada", e);
        }
    }

    private record Datos(Long id, Long idPedido, TipoComprobante tipo, int puntoVenta, Long numeroEnviado,
                         int docTipo, long docNro, int condicionIva, ImportesIva importes,
                         WsfeClient.Asociado asociado) {}

    /** Issues one receipt now, on the calling thread. Public for tests and the retry button's flow. */
    public void emitir(Long idComprobante) {
        Datos d = tx.execute(s -> preparar(idComprobante));
        if (d == null) return;
        // A number that may already be authorized at ARCA: never reused without asking first.
        Long numeroEnRiesgo = d.numeroEnviado();
        try {
            if (numeroEnRiesgo != null) {
                Optional<WsfeClient.ResultadoCae> previo = wsfe.consultar(d.tipo().getCodigo(), d.puntoVenta(), numeroEnRiesgo);
                if (previo.isPresent()) {
                    log.info("ARCA: el comprobante {} ya estaba autorizado (intento anterior sin respuesta)", d.id());
                    tx.executeWithoutResult(s -> autorizar(d.id(), previo.get()));
                    return;
                }
                numeroEnRiesgo = null;
            }
            long numero = wsfe.ultimoAutorizado(d.puntoVenta(), d.tipo().getCodigo()) + 1;
            LocalDate fecha = LocalDate.now(clock);
            tx.executeWithoutResult(s -> reservar(d.id(), numero, fecha));
            numeroEnRiesgo = numero;
            WsfeClient.ResultadoCae r = wsfe.solicitarCae(new WsfeClient.SolicitudCae(
                    d.tipo().getCodigo(), d.puntoVenta(), numero, fecha, d.docTipo(), d.docNro(), d.condicionIva(),
                    d.importes().total(), d.importes().neto(), d.importes().iva(), d.asociado()));
            if (r.aprobado()) {
                tx.executeWithoutResult(s -> autorizar(d.id(), r));
            } else {
                tx.executeWithoutResult(s -> rechazar(d.id(), r));
            }
        } catch (ArcaException e) {
            boolean conservar = numeroEnRiesgo != null
                    && (e.isIncierto() || numeroEnRiesgo.equals(d.numeroEnviado()));
            Long numero = conservar ? numeroEnRiesgo : null;
            log.warn("ARCA: no se pudo emitir el comprobante {}: {}", d.id(), e.getMessage());
            tx.executeWithoutResult(s -> fallo(d.id(), e.getMessage(), numero));
        } catch (RuntimeException e) {
            log.error("ARCA: error inesperado emitiendo el comprobante {}", d.id(), e);
            Long numero = numeroEnRiesgo;
            tx.executeWithoutResult(s -> fallo(d.id(), "Error inesperado al emitir", numero));
        }
    }

    private Datos preparar(Long id) {
        Comprobante c = comprobanteRepository.findById(id).orElse(null);
        if (c == null || (c.getEstado() != ComprobanteEstado.PENDIENTE && c.getEstado() != ComprobanteEstado.ENVIANDO)) {
            return null;
        }
        if (!config.configurado()) {
            c.setUltimoError("ARCA sin configurar (" + config.faltante() + "): se emite cuando esté configurada");
            c.setProximoIntento(clock.instant().plus(Duration.ofMinutes(15)));
            return null;
        }
        if (!config.getAmbiente().equals(c.getAmbiente()) || config.getPuntoVenta() != c.getPuntoVenta()) {
            if (c.getEstado() == ComprobanteEstado.ENVIANDO) {
                c.setUltimoError("Quedó enviándose en otro ambiente o punto de venta: revisar a mano");
                c.setProximoIntento(clock.instant().plus(Duration.ofHours(1)));
                return null;
            }
            // Created before ARCA was set up (or moved to production): it goes to the current one.
            c.setAmbiente(config.getAmbiente());
            c.setPuntoVenta(config.getPuntoVenta());
        }
        WsfeClient.Asociado asociado = null;
        if (c.getTipo().esNotaCredito()) {
            Comprobante f = c.getAsociado();
            if (f.getEstado() != ComprobanteEstado.AUTORIZADO) return null;
            asociado = new WsfeClient.Asociado(f.getCbteTipo(), f.getPuntoVenta(), f.getNumero(), config.getCuit(), f.getFecha());
        }
        ImportesIva importes = new ImportesIva(c.getImporteTotal(), c.getImporteNeto(), c.getImporteIva());
        return new Datos(c.getIdComprobante(), c.getPedido().getIdPedido(), c.getTipo(), c.getPuntoVenta(),
                c.getEstado() == ComprobanteEstado.ENVIANDO ? c.getNumero() : null,
                c.getDocTipo(), c.getDocNro(), c.getCondicionIvaReceptor(), importes, asociado);
    }

    private void reservar(Long id, long numero, LocalDate fecha) {
        Comprobante c = comprobanteRepository.findById(id).orElseThrow();
        c.setEstado(ComprobanteEstado.ENVIANDO);
        c.setNumero(numero);
        c.setFecha(fecha);
        // If the process dies while waiting for ARCA, the job looks at it again soon.
        c.setProximoIntento(clock.instant().plus(Duration.ofMinutes(2)));
        comprobanteRepository.saveAndFlush(c);
    }

    private void autorizar(Long id, WsfeClient.ResultadoCae r) {
        Comprobante c = comprobanteRepository.findById(id).orElseThrow();
        c.setEstado(ComprobanteEstado.AUTORIZADO);
        c.setIntentos(c.getIntentos() + 1);
        c.setCae(r.cae());
        c.setCaeVencimiento(r.caeVencimiento());
        c.setUltimoError(null);
        c.setObservaciones(r.observaciones().isEmpty() ? null
                : String.join(" · ", r.observaciones().stream().map(WsfeClient.Mensaje::toString).toList()));
        comprobanteRepository.saveAndFlush(c);
        Long idPedido = c.getPedido().getIdPedido();
        log.info("ARCA: {} {} autorizada, CAE {} (pedido {})", c.getTipo().etiqueta(), c.numeroFormateado(), c.getCae(), idPedido);
        if (c.getTipo().esNotaCredito()) return;

        pedidoRepository.marcarFacturaEmitida(idPedido);
        // Cancelled while it was being issued: it is cancelled with a credit note right away.
        if (pedidoService.estadoActual(idPedido) == EstadoPedido.CANCELADO) {
            crearNotaCredito(c).ifPresent(nc -> encolarDespuesDelCommit(nc.getIdComprobante()));
        }
    }

    private void rechazar(Long id, WsfeClient.ResultadoCae r) {
        Comprobante c = comprobanteRepository.findById(id).orElseThrow();
        boolean noCorrelativo = r.errores().stream().anyMatch(m -> NO_CORRELATIVO.equals(m.codigo()));
        c.setNumero(null);
        c.setFecha(null);
        c.setIntentos(c.getIntentos() + 1);
        c.setProximoIntento(clock.instant());
        c.setUltimoError(r.detalle());
        // A number taken by someone else is retried with the next one; any other rejection waits for a person.
        c.setEstado(noCorrelativo ? ComprobanteEstado.PENDIENTE : ComprobanteEstado.RECHAZADO);
        comprobanteRepository.saveAndFlush(c);
        log.warn("ARCA: comprobante {} rechazado: {}", id, r.detalle());
    }

    private void fallo(Long id, String error, Long numeroEnRiesgo) {
        Comprobante c = comprobanteRepository.findById(id).orElseThrow();
        c.setUltimoError(error);
        c.setIntentos(c.getIntentos() + 1);
        if (numeroEnRiesgo != null) {
            c.setEstado(ComprobanteEstado.ENVIANDO);
            c.setNumero(numeroEnRiesgo);
        } else {
            c.setEstado(ComprobanteEstado.PENDIENTE);
            c.setNumero(null);
            c.setFecha(null);
        }
        c.setProximoIntento(clock.instant().plus(espera(c.getIntentos())));
        comprobanteRepository.saveAndFlush(c);
    }

    /**
     * The credit note that cancels an authorized invoice (same amounts, same customer). Returns
     * empty when the order already has one. Runs inside the caller's transaction.
     */
    Optional<Comprobante> crearNotaCredito(Comprobante factura) {
        Long idPedido = factura.getPedido().getIdPedido();
        if (comprobanteRepository.findNotaCredito(idPedido).isPresent()) return Optional.empty();
        Comprobante nc = new Comprobante();
        nc.setPedido(factura.getPedido());
        nc.setTipo(factura.getTipo().notaCredito());
        nc.setAsociado(factura);
        nc.setAmbiente(factura.getAmbiente());
        nc.setPuntoVenta(factura.getPuntoVenta());
        nc.setImporteTotal(factura.getImporteTotal());
        nc.setImporteNeto(factura.getImporteNeto());
        nc.setImporteIva(factura.getImporteIva());
        nc.setDocTipo(factura.getDocTipo());
        nc.setDocNro(factura.getDocNro());
        nc.setCondicionIvaReceptor(factura.getCondicionIvaReceptor());
        nc.setReceptorNombre(factura.getReceptorNombre());
        log.info("ARCA: nota de crédito para el pedido {} (factura {})", idPedido, factura.numeroFormateado());
        return Optional.of(comprobanteRepository.saveAndFlush(nc));
    }

    /**
     * An order was cancelled: an invoice that never reached ARCA is voided, an authorized one gets
     * a credit note. One being sent is left alone: {@link #autorizar} checks the order when ARCA answers.
     */
    public void pedidoCancelado(Long idPedido) {
        ejecutar(() -> {
            Long idNotaCredito = tx.execute(s -> {
                Comprobante factura = comprobanteRepository.findFactura(idPedido).orElse(null);
                if (factura == null) return null;
                switch (factura.getEstado()) {
                    case PENDIENTE, RECHAZADO -> {
                        factura.setEstado(ComprobanteEstado.ANULADO);
                        factura.setNumero(null);
                        factura.setUltimoError("Pedido cancelado antes de emitir la factura");
                        comprobanteRepository.saveAndFlush(factura);
                        return null;
                    }
                    case AUTORIZADO -> {
                        return crearNotaCredito(factura).map(Comprobante::getIdComprobante).orElse(null);
                    }
                    default -> {
                        return null;
                    }
                }
            });
            if (idNotaCredito != null) emitir(idNotaCredito);
        });
    }

    /** Inside {@link #emitir}'s transactions we are already on the issuing thread: just queue it. */
    private void encolarDespuesDelCommit(Long id) {
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        encolar(id);
                    }
                });
    }

    static Duration espera(int intentos) {
        return ESPERAS.get(Math.min(Math.max(intentos, 1), ESPERAS.size()) - 1);
    }

    /** Waits until the issuing thread is idle (at most {@code maxMs}). For tests. */
    public boolean esperarQueTermine(long maxMs) throws InterruptedException {
        ThreadPoolExecutor pool = (ThreadPoolExecutor) executor;
        long limite = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < limite) {
            if (pool.getQueue().isEmpty() && pool.getActiveCount() == 0) return true;
            Thread.sleep(20);
        }
        return false;
    }

    @PreDestroy
    void cerrar() {
        executor.shutdown();
    }
}
