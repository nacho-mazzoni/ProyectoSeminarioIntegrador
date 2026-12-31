package com.seminario.heladeria.mcp;

import java.net.URI;
import java.util.Map;
import java.util.Set;

/**
 * Where the API is and which accounts to use. This server is a local experiment, so it refuses to
 * start against anything that is not this computer, and only writes to the disposable E2E database.
 */
public record Configuracion(URI api, Cuenta admin, Cuenta cliente, boolean escritura) {

    /** API port of docker-compose.e2e.yml: in-memory database with demo data, nothing real. */
    static final int PUERTO_E2E = 8180;
    private static final Set<String> HOSTS_LOCALES = Set.of("localhost", "127.0.0.1", "[::1]");

    public record Cuenta(String email, String password) {
        /** Never prints the password. */
        @Override
        public String toString() {
            return "Cuenta[" + email + "]";
        }
    }

    public static Configuracion desdeEntorno(Map<String, String> env) {
        URI api = URI.create(valor(env, "RUMBA_API_URL", "http://localhost:" + PUERTO_E2E));
        if (!"http".equals(api.getScheme()) || api.getHost() == null || !HOSTS_LOCALES.contains(api.getHost())
                || api.getUserInfo() != null) {
            throw new IllegalArgumentException(
                    "RUMBA_API_URL tiene que ser una API de esta máquina (http://localhost:PUERTO)");
        }
        if (api.getPath() != null && !api.getPath().isEmpty() && !api.getPath().equals("/")) {
            throw new IllegalArgumentException("RUMBA_API_URL va sin ruta (http://localhost:PUERTO)");
        }
        boolean e2e = api.getPort() == PUERTO_E2E;
        boolean escritura = "true".equalsIgnoreCase(valor(env, "RUMBA_MCP_ESCRITURA", "false"));
        if (escritura && !e2e) {
            throw new IllegalArgumentException(
                    "RUMBA_MCP_ESCRITURA solo se permite contra el entorno E2E (puerto " + PUERTO_E2E + ")");
        }
        // The demo accounts of db/seed are public; any other environment has to name its own.
        Cuenta admin = cuenta(env, "ADMIN", e2e ? new Cuenta("admin@heladeria.com", "admin123") : null);
        Cuenta cliente = escritura
                ? cuenta(env, "CLIENTE", new Cuenta("cliente@test.com", "password123")) : null;
        return new Configuracion(api, admin, cliente, escritura);
    }

    private static Cuenta cuenta(Map<String, String> env, String rol, Cuenta demo) {
        String email = valor(env, "RUMBA_MCP_" + rol + "_EMAIL", null);
        String password = valor(env, "RUMBA_MCP_" + rol + "_PASSWORD", null);
        if (email != null && password != null) {
            return new Cuenta(email, password);
        }
        if (demo == null || email != null || password != null) {
            throw new IllegalArgumentException(
                    "Faltan RUMBA_MCP_" + rol + "_EMAIL y RUMBA_MCP_" + rol + "_PASSWORD");
        }
        return demo;
    }

    private static String valor(Map<String, String> env, String nombre, String porDefecto) {
        String valor = env.get(nombre);
        return valor == null || valor.isBlank() ? porDefecto : valor.trim();
    }
}
