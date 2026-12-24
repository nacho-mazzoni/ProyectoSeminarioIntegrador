package com.seminario.heladeria.security;

import org.springframework.beans.factory.annotation.Autowired;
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
 * In-memory limiter for failed logins per (IP, email) and per IP (one password tried on many accounts),
 * and for new accounts per IP. Good enough for a single
 * API instance; with several instances this should move to a shared store (e.g. Redis).
 */
@Component
public class LoginRateLimiter {

    private static final int MAX_KEYS = 10_000;
    /** Not valid e-mails, so they never collide with a real key. */
    private static final String POR_IP = "*";
    private static final String REGISTROS = "+";

    private final int maxIntentos;
    private final Duration ventana;
    private final int maxIntentosPorIp;
    private final int maxRegistrosPorIp;
    private final Map<String, Deque<Instant>> fallos = new ConcurrentHashMap<>();

    /** The IP limits are generous: a whole shop or mobile network can share one address. */
    @Autowired
    public LoginRateLimiter(@Value("${app.login.max-intentos:5}") int maxIntentos,
                            @Value("${app.login.ventana-segundos:60}") long ventanaSegundos,
                            @Value("${app.login.max-intentos-ip:30}") int maxIntentosPorIp,
                            @Value("${app.login.max-registros-ip:20}") int maxRegistrosPorIp) {
        this.maxIntentos = maxIntentos;
        this.ventana = Duration.ofSeconds(ventanaSegundos);
        this.maxIntentosPorIp = maxIntentosPorIp;
        this.maxRegistrosPorIp = maxRegistrosPorIp;
    }

    public LoginRateLimiter(int maxIntentos, long ventanaSegundos) {
        this(maxIntentos, ventanaSegundos, 30, 20);
    }

    public boolean estaBloqueado(String ip, String email) {
        return alcanzo(clave(ip, email), maxIntentos) || alcanzo(clave(ip, POR_IP), maxIntentosPorIp);
    }

    public boolean registroBloqueado(String ip) {
        return alcanzo(clave(ip, REGISTROS), maxRegistrosPorIp);
    }

    public void contarRegistro(String ip) {
        anotar(clave(ip, REGISTROS));
    }

    private boolean alcanzo(String clave, int maximo) {
        Deque<Instant> intentos = fallos.get(clave);
        if (intentos == null) return false;
        synchronized (intentos) {
            purgar(intentos, Instant.now());
            return intentos.size() >= maximo;
        }
    }

    public void registrarFallo(String ip, String email) {
        anotar(clave(ip, email));
        anotar(clave(ip, POR_IP));
    }

    private void anotar(String clave) {
        if (fallos.size() > MAX_KEYS) {
            limpiar();
        }
        Deque<Instant> intentos = fallos.computeIfAbsent(clave, k -> new ArrayDeque<>());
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
