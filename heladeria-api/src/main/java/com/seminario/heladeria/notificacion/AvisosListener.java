package com.seminario.heladeria.notificacion;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Listens to order events only after the commit (an order whose transaction failed never alerts)
 * and hands them to a small pool of its own, so the checkout never waits for Telegram.
 *
 * <p>Same effect as {@code @Async}, without {@code @EnableAsync} and an extra {@code Executor}
 * bean, which would switch off Spring Boot's default task executor.</p>
 */
@Slf4j
@Component
public class AvisosListener {

    private final NotificacionService notificacionService;
    private final AvisoClienteService avisoClienteService;
    private final ExecutorService executor;

    public AvisosListener(NotificacionService notificacionService, AvisoClienteService avisoClienteService) {
        this.notificacionService = notificacionService;
        this.avisoClienteService = avisoClienteService;
        AtomicInteger n = new AtomicInteger();
        this.executor = new ThreadPoolExecutor(2, 2, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(500), r -> {
            Thread t = new Thread(r, "avisos-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEstadoCambiado(PedidoEstadoCambiadoEvent evento) {
        ejecutar(() -> notificacionService.estadoCambiado(evento), evento);
        // Separate task: a slow e-mail server never delays the staff alerts (and vice versa).
        ejecutar(() -> avisoClienteService.estadoCambiado(evento), evento);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPedidoTomado(PedidoTomadoEvent evento) {
        ejecutar(() -> notificacionService.pedidoTomado(evento), evento);
        ejecutar(() -> avisoClienteService.pedidoTomado(evento), evento);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferenciaAvisada(TransferenciaAvisadaEvent evento) {
        ejecutar(() -> notificacionService.transferenciaAvisada(evento.idPedido()), evento);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferenciaNoVista(TransferenciaNoVistaEvent evento) {
        ejecutar(() -> notificacionService.transferenciaRevisada(evento.idPedido()), evento);
        ejecutar(() -> avisoClienteService.transferenciaNoVista(evento.idPedido()), evento);
    }

    private void ejecutar(Runnable tarea, Object evento) {
        try {
            executor.execute(() -> {
                try {
                    tarea.run();
                } catch (RuntimeException e) {
                    log.error("Error procesando el aviso {}", evento, e);
                }
            });
        } catch (RuntimeException e) {
            log.error("Cola de avisos llena o cerrada, se descarta {}", evento, e);
        }
    }

    /**
     * Waits until no alert task is queued or running (at most {@code maxMs}). Used by the
     * integration tests so the next test's TRUNCATE does not race a task of the previous one.
     */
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
    void cerrar() throws InterruptedException {
        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);
    }
}
