package com.seminario.heladeria.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** A browser's PushSubscription.toJSON(): {endpoint, keys: {p256dh, auth}}. */
public class PushSuscripcionRequest {

    @NotBlank(message = "Falta el endpoint de la suscripción")
    private String endpoint;

    @Valid @NotNull(message = "Faltan las claves de la suscripción")
    private Claves keys;

    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
    public Claves getKeys() { return keys; }
    public void setKeys(Claves keys) { this.keys = keys; }

    public static class Claves {
        @NotBlank(message = "Falta la clave p256dh")
        private String p256dh;
        @NotBlank(message = "Falta la clave auth")
        private String auth;

        public String getP256dh() { return p256dh; }
        public void setP256dh(String p256dh) { this.p256dh = p256dh; }
        public String getAuth() { return auth; }
        public void setAuth(String auth) { this.auth = auth; }
    }
}
