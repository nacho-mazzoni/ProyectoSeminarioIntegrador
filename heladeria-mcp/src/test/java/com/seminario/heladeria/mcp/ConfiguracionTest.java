package com.seminario.heladeria.mcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfiguracionTest {

    @Test
    void porDefectoUsaE2eYSoloLectura() {
        Configuracion config = Configuracion.desdeEntorno(Map.of());
        assertEquals(8180, config.api().getPort());
        assertFalse(config.escritura());
        assertNull(config.cliente());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://rumbahabana.com.ar", "http://192.168.0.10:8080", "http://localhost.evil.com:8180",
            "http://localhost@evil.com:8180", "http://user@localhost:8180", "https://localhost:8180",
            "http://localhost:8180/api", "file:///etc/passwd"})
    void rechazaTodoLoQueNoSeaEstaMaquina(String url) {
        assertThrows(IllegalArgumentException.class,
                () -> Configuracion.desdeEntorno(Map.of("RUMBA_API_URL", url)));
    }

    @Test
    void escribirSoloSePermiteEnE2e() {
        assertTrue(Configuracion.desdeEntorno(Map.of("RUMBA_MCP_ESCRITURA", "true")).escritura());
        assertThrows(IllegalArgumentException.class, () -> Configuracion.desdeEntorno(Map.of(
                "RUMBA_MCP_ESCRITURA", "true", "RUMBA_API_URL", "http://localhost:8080",
                "RUMBA_MCP_ADMIN_EMAIL", "a@a.com", "RUMBA_MCP_ADMIN_PASSWORD", "x")));
    }

    @Test
    void fueraDeE2eLasCuentasDeDemoNoSeUsan() {
        assertThrows(IllegalArgumentException.class,
                () -> Configuracion.desdeEntorno(Map.of("RUMBA_API_URL", "http://localhost:8080")));
    }

    @Test
    void laClaveNoSeImprime() {
        assertFalse(Configuracion.desdeEntorno(Map.of()).toString().contains("admin123"));
    }
}
