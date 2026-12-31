package com.seminario.heladeria.mcp;

import com.sun.net.httpserver.HttpServer;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Starts the real server as a child process and talks MCP to it, with a fake API behind. */
class ServidorStdioTest {

    private static final String PEDIDO = """
            {"idPedido":7,"total":9000,"canal":"ONLINE","cliente":"Ana Secreta","direccion":"Calle Privada 123",
             "initPoint":"https://pago.example/x","tomadoPor":"Beto Cajero",
             "detalles":[{"producto":"Pote 1 Kg","cantidad":1,"sabores":["Chocolate"],"adicionales":[]}],
             "historial":[{"idHist":1,"fechaHora":"2026-12-01T12:05:00Z","estado":"PAGADO","notas":"Llamar a Ana Secreta"},
                          {"idHist":2,"fechaHora":"2026-12-01T12:00:00Z","estado":"PENDIENTE"}]}""";

    private static final Map<String, String> RESPUESTAS = new ConcurrentHashMap<>();
    private static final List<String> PEDIDAS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger LOGINS = new AtomicInteger();
    private static volatile String tokenValido;
    private static HttpServer api;
    private static McpSyncClient mcp;

    @BeforeAll
    static void levantar() throws Exception {
        api = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        api.createContext("/", ex -> {
            String ruta = ex.getRequestURI().getPath();
            PEDIDAS.add(ex.getRequestMethod() + " " + ex.getRequestURI());
            ex.getRequestBody().readAllBytes();
            int estado = 200;
            String cuerpo;
            if (ruta.equals("/api/auth/login")) {
                tokenValido = "t" + LOGINS.incrementAndGet();
                cuerpo = "{\"token\":\"" + tokenValido + "\"}";
            } else if (!("Bearer " + tokenValido).equals(ex.getRequestHeaders().getFirst("Authorization"))) {
                estado = 401;
                cuerpo = "{\"message\":\"Sesión vencida\"}";
            } else {
                cuerpo = RESPUESTAS.get(ruta);
                if (cuerpo == null) {
                    estado = 404;
                    cuerpo = "{\"message\":\"Pedido no encontrado\"}";
                }
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(estado, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        api.start();

        ServerParameters servidor = ServerParameters.builder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString())
                .args("-cp", System.getProperty("java.class.path"), Main.class.getName())
                .addEnvVar("RUMBA_API_URL", url())
                .addEnvVar("RUMBA_MCP_ADMIN_EMAIL", "admin@test.com")
                .addEnvVar("RUMBA_MCP_ADMIN_PASSWORD", "clave")
                .build();
        mcp = McpClient.sync(new StdioClientTransport(servidor, McpJsonDefaults.getMapper())).build();
        mcp.initialize();
    }

    @AfterAll
    static void bajar() {
        if (mcp != null) {
            mcp.closeGracefully();
        }
        api.stop(0);
    }

    @BeforeEach
    void limpiar() {
        RESPUESTAS.clear();
        PEDIDAS.clear();
    }

    @Test
    void soloOfreceHerramientasDeLectura() {
        List<Tool> tools = mcp.listTools().tools();
        assertEquals(8, tools.size());
        assertTrue(tools.stream().allMatch(t -> t.annotations().readOnlyHint()));
    }

    @Test
    void elPedidoLlegaSinDatosPersonales() {
        RESPUESTAS.put("/api/admin/pedidos/7", PEDIDO);
        RESPUESTAS.put("/api/admin/pedidos", "[" + PEDIDO + "]");
        String detalle = ok("ver_pedido", Map.of("id_pedido", 7));
        RESPUESTAS.put("/api/admin/reportes/pedidos", "{\"pedidos\":[" + PEDIDO + "],\"totalElements\":31}");
        String lista = ok("pedidos_de_hoy", Map.of());
        String entregados = ok("pedidos_entregados", Map.of("desde", "2026-12-01", "hasta", "2026-12-31"));
        assertTrue(entregados.contains("\"total\":31"));
        assertTrue(detalle.contains("Chocolate"));
        for (String salida : List.of(detalle, lista, entregados)) {
            // The current status is the newest entry, whatever the order of the history.
            assertTrue(salida.contains("\"estado\":\"PAGADO\""));
            for (String privado : List.of("Ana", "Privada", "pago.example", "Beto")) {
                assertFalse(salida.contains(privado), privado);
            }
        }
    }

    @Test
    void buscaSinAcentosYOcultaLosInactivos() {
        RESPUESTAS.put("/api/admin/productos", """
                [{"idProducto":1,"nombre":"Bombón helado","precioBase":1500.00,"activo":true,"categoria":{"nombre":"Palitos"}},
                 {"idProducto":2,"nombre":"Bombón caro","precioBase":9000.00,"activo":true,"categoria":{"nombre":"Palitos"}},
                 {"idProducto":3,"nombre":"Bombón viejo","precioBase":10.00,"activo":false,"categoria":{"nombre":"Palitos"}}]""");
        String salida = ok("buscar_productos", Map.of("texto", "BOMBON", "precio_max", 2000));
        assertTrue(salida.contains("Bombón helado"));
        assertFalse(salida.contains("caro"));
        assertFalse(salida.contains("viejo"));
    }

    @Test
    void lasFechasSonDiasCompletosDeArgentina() {
        RESPUESTAS.put("/api/admin/reportes/ingresos", "{\"totalIngresos\":10}");
        ok("resumen_ventas", Map.of("desde", "2026-12-01", "hasta", "2026-12-01"));
        String consulta = PEDIDAS.getLast();
        assertTrue(consulta.contains("desde=2026-12-01T03%3A00%3A00Z"), consulta);
        assertTrue(consulta.contains("hasta=2026-12-02T02%3A59%3A59.999Z"), consulta);
        assertTrue(llamar("resumen_ventas", Map.of("desde", "2026-02-31", "hasta", "2026-03-01")).isError());
    }

    @Test
    void renuevaLaSesionVencida() {
        RESPUESTAS.put("/api/admin/sabores", "[{\"idSabor\":1,\"nombre\":\"Menta\"}]");
        ok("listar_sabores", Map.of());
        int antes = LOGINS.get();
        tokenValido = "otro";
        assertTrue(ok("listar_sabores", Map.of()).contains("Menta"));
        assertEquals(antes + 1, LOGINS.get());
    }

    @Test
    void losErroresLleganComoTextoYLosArgumentosSeValidan() {
        CallToolResult inexistente = llamar("ver_pedido", Map.of("id_pedido", 99));
        assertTrue(inexistente.isError());
        assertTrue(texto(inexistente).contains("Pedido no encontrado"));

        PEDIDAS.clear();
        assertTrue(llamar("ver_pedido", Map.of("id_pedido", "7/../../usuarios")).isError());
        assertTrue(PEDIDAS.isEmpty());
    }

    @Test
    void crearPedidoSoloExisteConEscritura() {
        ApiClient cliente = new ApiClient(URI.create(url()), new Configuracion.Cuenta("a", "b"));
        List<SyncToolSpecification> tools = new Herramientas(cliente, cliente).todas();
        assertEquals("crear_pedido_demo", tools.getLast().tool().name());
        assertFalse(tools.getLast().tool().annotations().readOnlyHint());

        RESPUESTAS.put("/api/pedidos", PEDIDO);
        CallToolResult resultado = tools.getLast().callHandler().apply(null, CallToolRequest.builder("crear_pedido_demo")
                .arguments(Map.of("productos", List.of(Map.of("id_producto", 1, "cantidad", 1)))).build());
        assertFalse(resultado.isError());
        assertEquals("POST /api/pedidos", PEDIDAS.getLast());
        assertFalse(texto(resultado).contains("Ana"));
    }

    private static String url() {
        return "http://127.0.0.1:" + api.getAddress().getPort();
    }

    private static CallToolResult llamar(String herramienta, Map<String, Object> args) {
        return mcp.callTool(CallToolRequest.builder(herramienta).arguments(args).build());
    }

    private static String ok(String herramienta, Map<String, Object> args) {
        CallToolResult resultado = llamar(herramienta, args);
        assertFalse(resultado.isError(), () -> texto(resultado));
        return texto(resultado);
    }

    private static String texto(CallToolResult resultado) {
        return ((TextContent) resultado.content().getFirst()).text();
    }
}
