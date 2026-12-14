package com.seminario.heladeria.notificacion.cliente;

import com.seminario.heladeria.entity.PushSuscripcion;
import com.seminario.heladeria.exception.BusinessRuleException;
import com.seminario.heladeria.repository.PushSuscripcionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Browsers of a customer that accepted push notifications. The API sends requests to the
 * subscription endpoint, so only the browsers' push services are accepted (no arbitrary URLs).
 */
@Service
public class PushSuscripcionService {

    /** Push services of Chrome/Edge/Android, Firefox, Safari and Windows. */
    private static final List<String> SERVICIOS = List.of(
            "fcm.googleapis.com", "android.googleapis.com",
            ".push.services.mozilla.com",
            "web.push.apple.com", ".push.apple.com",
            ".notify.windows.com");

    private final PushSuscripcionRepository repository;

    public PushSuscripcionService(PushSuscripcionRepository repository) {
        this.repository = repository;
    }

    /** Saves (or moves to this customer) the subscription of a browser. */
    @Transactional
    public void suscribir(Long idCliente, String endpoint, String p256dh, String auth) {
        if (!endpointPermitido(endpoint)) {
            throw new BusinessRuleException("Este navegador no es compatible con los avisos");
        }
        if (!WebPush.claveDeNavegadorValida(p256dh, auth)) {
            throw new BusinessRuleException("La suscripción del navegador no es válida");
        }
        PushSuscripcion s = repository.findByEndpoint(endpoint).orElseGet(PushSuscripcion::new);
        s.setIdCliente(idCliente); // the same browser may now belong to another account
        s.setEndpoint(endpoint);
        s.setP256dh(p256dh);
        s.setAuth(auth);
        repository.save(s);
    }

    @Transactional
    public void desuscribir(Long idCliente, String endpoint) {
        if (endpoint != null) repository.borrarDelCliente(endpoint, idCliente);
    }

    static boolean endpointPermitido(String endpoint) {
        if (endpoint == null || endpoint.length() > 2000) return false;
        try {
            URI uri = URI.create(endpoint);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                return false;
            }
            if (uri.getPort() != -1 && uri.getPort() != 443) return false;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return SERVICIOS.stream().anyMatch(s -> s.startsWith(".") ? host.endsWith(s) : host.equals(s));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
