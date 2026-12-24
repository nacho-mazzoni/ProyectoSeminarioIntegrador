package com.seminario.heladeria.notificacion;

import com.seminario.heladeria.exception.TooManyRequestsException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Open Server-Sent Events connections: the back-office screens (one shared group) and the
 * customers following their orders (one group per customer, so nobody sees another customer's
 * orders). A heartbeat every ~20 s keeps proxies from closing them and drops dead clients.
 *
 * <p>Limitation: emitters live in memory, which is enough for a single API instance (the current
 * docker-compose). Several instances would need Redis or Postgres LISTEN/NOTIFY.</p>
 */
@Slf4j
@Component
public class SseHub {

    /** Open tabs per customer; the page keeps polling without a stream. */
    static final int MAX_POR_CLIENTE = 10;

    private final Set<SseEmitter> emisores = ConcurrentHashMap.newKeySet();
    /** Customer id -> that customer's open tabs. */
    private final Map<Long, Set<SseEmitter>> clientes = new ConcurrentHashMap<>();
    private final long timeoutMs;
    private final ScheduledExecutorService latidos;

    public SseHub(@Value("${app.avisos.sse-timeout-minutos:30}") long timeoutMinutos,
                  @Value("${app.avisos.sse-latido-segundos:20}") long latidoSegundos) {
        this.timeoutMs = TimeUnit.MINUTES.toMillis(timeoutMinutos);
        this.latidos = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sse-latido");
            t.setDaemon(true);
            return t;
        });
        latidos.scheduleAtFixedRate(this::latido, latidoSegundos, latidoSegundos, TimeUnit.SECONDS);
    }

    /** A new connection. It is closed after the timeout and the browser reconnects (re-checking the token). */
    public SseEmitter suscribir() {
        SseEmitter emitter = new SseEmitter(timeoutMs);
        emisores.add(emitter);
        Runnable quitar = () -> emisores.remove(emitter);
        return conectar(emitter, quitar);
    }

    /** A customer following their own orders (/orders). Only receives {@link #enviarACliente} events. */
    public SseEmitter suscribirCliente(Long idCliente) {
        SseEmitter emitter = new SseEmitter(timeoutMs);
        if (clientesConectados(idCliente) >= MAX_POR_CLIENTE) {
            throw new TooManyRequestsException("Hay demasiadas pestañas abiertas con tus pedidos");
        }
        // Adding and removing go through compute*: atomic per customer, so an emitter never lands
        // in a group that was just dropped for being empty.
        clientes.compute(idCliente, (k, grupo) -> {
            Set<SseEmitter> g = grupo != null ? grupo : ConcurrentHashMap.newKeySet();
            g.add(emitter);
            return g;
        });
        Runnable quitar = () -> clientes.computeIfPresent(idCliente, (k, grupo) -> {
            grupo.remove(emitter);
            return grupo.isEmpty() ? null : grupo;
        });
        return conectar(emitter, quitar);
    }

    private SseEmitter conectar(SseEmitter emitter, Runnable quitar) {
        emitter.onCompletion(quitar);
        emitter.onTimeout(() -> {
            quitar.run();
            emitter.complete();
        });
        emitter.onError(e -> quitar.run());
        try {
            // Lets the client know the stream is live (and flushes the headers through proxies).
            emitter.send(SseEmitter.event().name("conectado").data("ok"));
        } catch (IOException | IllegalStateException e) {
            quitar.run();
        }
        return emitter;
    }

    /** Sends a named event with a JSON body to every connected screen. */
    public void enviar(String evento, Object datos) {
        for (SseEmitter emitter : emisores) {
            try {
                emitter.send(SseEmitter.event().name(evento).data(datos, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                descartar(emitter);
            }
        }
    }

    /** Sends a named event with a JSON body to the open tabs of one customer (if any). */
    public void enviarACliente(Long idCliente, String evento, Object datos) {
        Set<SseEmitter> grupo = clientes.get(idCliente);
        if (grupo == null) return;
        for (SseEmitter emitter : grupo) {
            try {
                emitter.send(SseEmitter.event().name(evento).data(datos, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                descartar(emitter);
            }
        }
    }

    public int conectados() {
        return emisores.size();
    }

    public int clientesConectados(Long idCliente) {
        Set<SseEmitter> grupo = clientes.get(idCliente);
        return grupo == null ? 0 : grupo.size();
    }

    private void latido() {
        latido(emisores);
        clientes.values().forEach(this::latido);
    }

    private void latido(Set<SseEmitter> grupo) {
        for (SseEmitter emitter : grupo) {
            try {
                emitter.send(SseEmitter.event().comment("latido"));
            } catch (IOException | IllegalStateException e) {
                descartar(emitter);
            } catch (RuntimeException e) {
                log.debug("Latido SSE fallido", e);
                descartar(emitter);
            }
        }
    }

    private void descartar(SseEmitter emitter) {
        emisores.remove(emitter);
        clientes.forEach((id, g) -> {
            if (g.contains(emitter)) {
                clientes.computeIfPresent(id, (k, grupo) -> {
                    grupo.remove(emitter);
                    return grupo.isEmpty() ? null : grupo;
                });
            }
        });
        try {
            emitter.complete();
        } catch (RuntimeException ignored) {
            // already closed
        }
    }

    @PreDestroy
    void cerrar() {
        latidos.shutdownNow();
        emisores.forEach(this::descartar);
        clientes.values().forEach(g -> g.forEach(this::descartar));
    }
}
