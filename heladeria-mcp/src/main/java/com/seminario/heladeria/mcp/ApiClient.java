package com.seminario.heladeria.mcp;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Calls the REST API as one account, like any other client: every business rule and permission stays
 * on the server. Logs in on first use and once more if the session expired.
 */
public class ApiClient {

    private static final Duration ESPERA = Duration.ofSeconds(15);

    private final URI base;
    private final Configuracion.Cuenta cuenta;
    private final JsonMapper json = JsonMapper.builder().build();
    // No proxy and no redirects: requests (and the password) never leave this computer.
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .proxy(HttpClient.Builder.NO_PROXY)
            .build();
    private String token;

    public ApiClient(URI base, Configuracion.Cuenta cuenta) {
        this.base = base;
        this.cuenta = cuenta;
    }

    /** Null values are left out of the query. */
    public JsonNode get(String ruta, Map<String, ?> parametros) {
        String query = parametros.entrySet().stream()
                .filter(p -> p.getValue() != null)
                .map(p -> p.getKey() + "=" + URLEncoder.encode(p.getValue().toString(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return autenticado("GET", query.isEmpty() ? ruta : ruta + "?" + query, null);
    }

    public JsonNode get(String ruta) {
        return get(ruta, Map.of());
    }

    public JsonNode post(String ruta, Object cuerpo) {
        return autenticado("POST", ruta, cuerpo);
    }

    private synchronized JsonNode autenticado(String metodo, String ruta, Object cuerpo) {
        boolean sesionPrevia = token != null;
        if (!sesionPrevia) {
            iniciarSesion();
        }
        HttpResponse<String> respuesta = enviar(metodo, ruta, cuerpo, token);
        // A 401 is rejected before the request does anything, so repeating a POST is safe.
        if (respuesta.statusCode() == 401 && sesionPrevia) {
            iniciarSesion();
            respuesta = enviar(metodo, ruta, cuerpo, token);
        }
        return leer(respuesta);
    }

    private void iniciarSesion() {
        token = null;
        JsonNode sesion = leer(enviar("POST", "/api/auth/login",
                Map.of("email", cuenta.email(), "password", cuenta.password()), null));
        token = sesion.path("token").asString("");
        if (token.isEmpty()) {
            token = null;
            throw new ApiException("La API no devolvió una sesión");
        }
    }

    private HttpResponse<String> enviar(String metodo, String ruta, Object cuerpo, String sesion) {
        HttpRequest.Builder pedido = HttpRequest.newBuilder(base.resolve(ruta))
                .timeout(ESPERA)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(cuerpo)));
        if (sesion != null) {
            pedido.header("Authorization", "Bearer " + sesion);
        }
        try {
            return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ApiException("La API no responde en " + base
                    + ". Levantala con: docker compose -f docker-compose.e2e.yml up -d postgres backend");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException("Consulta interrumpida");
        }
    }

    private JsonNode leer(HttpResponse<String> respuesta) {
        JsonNode cuerpo;
        try {
            cuerpo = json.readTree(respuesta.body().isBlank() ? "{}" : respuesta.body());
        } catch (JacksonException e) {
            throw new ApiException("La API respondió algo que no es JSON (HTTP " + respuesta.statusCode() + ")");
        }
        if (respuesta.statusCode() / 100 != 2) {
            String mensaje = cuerpo.path("message").asString("");
            throw new ApiException((mensaje.isEmpty() ? "La API rechazó la consulta" : mensaje)
                    + " (HTTP " + respuesta.statusCode() + ")");
        }
        return cuerpo;
    }
}
