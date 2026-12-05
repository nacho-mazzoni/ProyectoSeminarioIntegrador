package com.seminario.heladeria.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory limiter for failed login attempts per (IP, email). Good enough for a single
 * API instance; with several instances this should move to a shared store (e.g. Redis).
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_KEYS = 10_000;

    private final int maxIntentos;
    private final Duration ventana;
    private final Map<String, Deque<Instant>> fallos = new ConcurrentHashMap<>();

    public LoginRateLimiter(@Value("${app.login.max-intentos:5}") int maxIntentos,
                            @Value("${app.login.ventana-segundos:60}") long ventanaSegundos) {
        this.maxIntentos = maxIntentos;
        this.ventana = Duration.ofSeconds(ventanaSegundos);
    }

    public boolean estaBloqueado(String ip, String email) {
        Deque<Instant> intentos = fallos.get(clave(ip, email));
        if (intentos == null) return false;
        synchronized (intentos) {
            purgar(intentos, Instant.now());
            return intentos.size() >= maxIntentos;
        }
    }

    public void registrarFallo(String ip, String email) {
        if (fallos.size() > MAX_KEYS) {
            limpiar();
        }
        Deque<Instant> intentos = fallos.computeIfAbsent(clave(ip, email), k -> new ArrayDeque<>());
        synchronized (intentos) {
            Instant ahora = Instant.now();
            purgar(intentos, ahora);
            intentos.addLast(ahora);
        }
    }

    public void reiniciar(String ip, String email) {
        fallos.remove(clave(ip, email));
    }

    public long getVentanaSegundos() {
        return ventana.toSeconds();
    }

    private void purgar(Deque<Instant> intentos, Instant ahora) {
        Instant limite = ahora.minus(ventana);
        while (!intentos.isEmpty() && intentos.peekFirst().isBefore(limite)) {
            intentos.pollFirst();
        }
    }

    private void limpiar() {
        Instant ahora = Instant.now();
        fallos.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                purgar(e.getValue(), ahora);
                return e.getValue().isEmpty();
            }
        });
    }

    private static String clave(String ip, String email) {
        return (ip == null ? "" : ip) + "|" + (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
    }
}
