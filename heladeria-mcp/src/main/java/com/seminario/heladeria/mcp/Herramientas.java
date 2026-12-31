package com.seminario.heladeria.mcp;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * The tools an agent sees. Each one picks the fields it returns: customer names, addresses and
 * payment links never reach the agent, and short answers keep its context small.
 */
public class Herramientas {

    private static final Comparator<JsonNode> MAS_NUEVO = Comparator
            .comparing((JsonNode h) -> Instant.parse(h.path("fechaHora").asString()))
            .thenComparing(h -> h.path("idHist").asLong(0));
    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final List<String> ESTADOS = List.of("PENDIENTE", "PAGADO", "RECHAZADO", "EN_PREPARACION",
            "LISTO_PARA_RETIRO", "EN_CAMINO", "ENTREGADO", "CANCELADO");
    private static final int PEDIDOS_POR_DEFECTO = 20;
    private static final int PEDIDOS_MAXIMO = 50;

    private static final Map<String, Object> CANAL = Map.of("type", "string", "enum", List.of("ONLINE", "MOSTRADOR"),
            "description", "Canal de venta. Sin valor: todos");

    private static final Map<String, Object> LIMITE = Map.of("type", "integer", "minimum", 1,
            "maximum", PEDIDOS_MAXIMO, "description", "Cuántos traer (por defecto " + PEDIDOS_POR_DEFECTO + ")");
    private static final String SOLO_ENTREGADOS =
            "Cuenta solo pedidos entregados, por fecha de entrega (ambas fechas incluidas; el día va de la apertura al cierre de la caja).";

    private final JsonMapper json = JsonMapper.builder().build();
    private final ApiClient admin;
    /** Null when the server is read-only. */
    private final ApiClient cliente;

    public Herramientas(ApiClient admin, ApiClient cliente) {
        this.admin = admin;
        this.cliente = cliente;
    }

    public List<SyncToolSpecification> todas() {
        List<SyncToolSpecification> tools = new ArrayList<>(List.of(
                lectura("buscar_productos",
                        "Productos a la venta con id, precio, stock y cuántos sabores o bochas admiten. "
                                + "Usala para conocer el catálogo o conseguir ids de producto.",
                        esquema(Map.of(
                                "texto", texto("Parte del nombre o de la categoría, sin importar acentos"),
                                "precio_max", Map.of("type", "number", "minimum", 0,
                                        "description", "Precio base máximo, en pesos")), List.of()),
                        this::buscarProductos),
                lectura("listar_sabores",
                        "Todos los sabores con id, disponibilidad y stock en gramos; indica cuáles están bajo el mínimo.",
                        esquema(Map.of("solo_bajo_minimo", Map.of("type", "boolean",
                                "description", "true: solo los que hay que reponer")), List.of()),
                        this::listarSabores),
                lectura("ver_opciones_de_compra",
                        "Si la tienda online está abierta, los adicionales con id y precio, y las zonas de envío con su costo.",
                        esquema(Map.of(), List.of()), a -> opcionesDeCompra()),
                lectura("resumen_ventas",
                        "Ingresos y pedidos entre dos fechas, con detalle por día (ambas fechas incluidas). Cada día va de la "
                                + "apertura al cierre de la caja, aunque pase la medianoche. "
                                + "totalIngresos, cantidadVentas y promedio cuentan lo entregado, por fecha de entrega. cantidadPedidos cuenta "
                                + "todos los pedidos realizados, por fecha del pedido, separados en entregados y cancelados (el resto sigue en curso).",
                        rangoDeFechas(Map.of()),
                        this::resumenVentas),
                lectura("estado_del_negocio",
                        "Panorama actual: ingresos del mes, pedidos por estado, productos más vendidos y sabores bajo el mínimo. "
                                + "ingresosMes cuenta solo pedidos entregados; totalPedidos, todos los realizados.",
                        esquema(Map.of("canal", CANAL), List.of()), this::estadoDelNegocio),
                lectura("pedidos_de_hoy",
                        "Pedidos creados hoy y transferencias web de días anteriores que siguen abiertas, el más nuevo "
                                + "primero y sin datos personales. Para otros días usá pedidos_entregados; para los ítems, ver_pedido.",
                        esquema(Map.of(
                                "estado", Map.of("type", "string", "enum", ESTADOS, "description", "Estado actual"),
                                "canal", CANAL, "limite", LIMITE), List.of()),
                        this::pedidosDeHoy),
                lectura("pedidos_entregados",
                        "Pedidos entregados entre dos fechas, sin datos personales. " + SOLO_ENTREGADOS,
                        rangoDeFechas(Map.of("limite", LIMITE)), this::pedidosEntregados),
                lectura("ver_pedido",
                        "Un pedido con sus productos, sabores, adicionales e historial de estados, sin datos personales del cliente.",
                        esquema(Map.of("id_pedido", id("Id del pedido (de pedidos_de_hoy o pedidos_entregados)")), List.of("id_pedido")),
                        this::verPedido)));
        if (cliente != null) {
            tools.add(crearPedidoDemo());
        }
        return tools;
    }

    // --- Tools ---

    private JsonNode buscarProductos(Map<String, Object> args) {
        String texto = sinAcentos((String) args.getOrDefault("texto", ""));
        BigDecimal maximo = args.get("precio_max") == null ? null : new BigDecimal(args.get("precio_max").toString());
        ArrayNode salida = json.createArrayNode();
        for (JsonNode p : admin.get("/api/admin/productos")) {
            String categoria = p.path("categoria").path("nombre").asString("");
            boolean coincide = sinAcentos(p.path("nombre").asString("") + " " + categoria).contains(texto);
            if (p.path("activo").asBoolean(false) && coincide
                    && (maximo == null || p.path("precioBase").decimalValue().compareTo(maximo) <= 0)) {
                salida.add(campos(p, "idProducto", "nombre", "precioBase", "stockEnvases", "maxSabores",
                        "maxBochas", "precioPorBocha").put("categoria", categoria));
            }
        }
        return salida;
    }

    private JsonNode listarSabores(Map<String, Object> args) {
        boolean soloBajoMinimo = Boolean.TRUE.equals(args.get("solo_bajo_minimo"));
        ArrayNode salida = json.createArrayNode();
        for (JsonNode s : admin.get("/api/admin/sabores")) {
            if (!soloBajoMinimo || s.path("bajoMinimo").asBoolean(false)) {
                salida.add(campos(s, "idSabor", "nombre", "disponible", "stockGramos", "stockMinimoGramos", "bajoMinimo"));
            }
        }
        return salida;
    }

    private JsonNode opcionesDeCompra() {
        ObjectNode salida = json.createObjectNode();
        salida.set("tiendaAbierta", admin.get("/api/tienda/estado").path("abierta"));
        ArrayNode adicionales = salida.putArray("adicionales");
        admin.get("/api/adicionales").forEach(a -> adicionales.add(campos(a, "idAdicional", "nombre", "precioExtra")));
        ArrayNode zonas = salida.putArray("zonasEnvio");
        admin.get("/api/zonas-envio").forEach(z -> zonas.add(campos(z, "nombreZona", "costoEnvio")));
        return salida;
    }

    private JsonNode resumenVentas(Map<String, Object> args) {
        return campos(admin.get("/api/admin/reportes/ingresos", filtrosDeFecha(args)),
                "apertura", "cierre", "totalIngresos", "cantidadVentas", "promedio", "cantidadPedidos", "pedidosEntregados", "pedidosCancelados", "porDia");
    }

    private JsonNode pedidosEntregados(Map<String, Object> args) {
        Map<String, Object> filtros = filtrosDeFecha(args);
        filtros.put("size", limite(args));
        JsonNode pagina = admin.get("/api/admin/reportes/pedidos", filtros);
        return listaDePedidos(pagina.path("pedidos"), pagina.path("totalElements").asLong(0), limite(args));
    }

    private static Map<String, Object> filtrosDeFecha(Map<String, Object> args) {
        LocalDate desde = leerFecha(args, "desde");
        LocalDate hasta = leerFecha(args, "hasta");
        if (hasta.isBefore(desde)) {
            throw new ApiException("\"hasta\" no puede ser anterior a \"desde\"");
        }
        Map<String, Object> filtros = new HashMap<>();
        filtros.put("desde", desde.atStartOfDay(ZONA).toInstant());
        filtros.put("hasta", hasta.plusDays(1).atStartOfDay(ZONA).toInstant().minusMillis(1));
        filtros.put("canal", args.get("canal"));
        return filtros;
    }

    private JsonNode estadoDelNegocio(Map<String, Object> args) {
        Map<String, Object> filtros = new HashMap<>();
        filtros.put("canal", args.get("canal"));
        JsonNode stats = admin.get("/api/admin/dashboard/stats", filtros);
        return campos(stats, "ingresosMes", "totalPedidos", "pedidosEntregados", "pedidosCancelados", "pedidosPorEstado",
                "productosMasVendidos", "saboresBajoMinimo");
    }

    private JsonNode pedidosDeHoy(Map<String, Object> args) {
        Map<String, Object> filtros = new HashMap<>();
        filtros.put("estado", args.get("estado"));
        filtros.put("canal", args.get("canal"));
        JsonNode pedidos = admin.get("/api/admin/pedidos", filtros);
        return listaDePedidos(pedidos, pedidos.size(), limite(args));
    }

    private static int limite(Map<String, Object> args) {
        return args.get("limite") instanceof Number n
                ? Math.clamp(n.intValue(), 1, PEDIDOS_MAXIMO) : PEDIDOS_POR_DEFECTO;
    }

    private JsonNode listaDePedidos(JsonNode pedidos, long total, int limite) {
        ObjectNode salida = json.createObjectNode().put("total", total);
        ArrayNode lista = salida.putArray("pedidos");
        for (int i = 0; i < Math.min(limite, pedidos.size()); i++) {
            lista.add(resumenPedido(pedidos.get(i)));
        }
        return salida;
    }

    private JsonNode verPedido(Map<String, Object> args) {
        return detallePedido(admin.get("/api/admin/pedidos/" + ((Number) args.get("id_pedido")).longValue()));
    }

    /**
     * Pickup and bank transfer are fixed on purpose: no address is needed, nothing is charged and no
     * outside service is called. A person confirms the payment in the panel.
     */
    private SyncToolSpecification crearPedidoDemo() {
        Map<String, Object> ids = Map.of("type", "array", "items", Map.of("type", "integer"), "maxItems", 50);
        Map<String, Object> linea = Map.of("type", "object", "additionalProperties", false,
                "required", List.of("id_producto", "cantidad"),
                "properties", Map.of(
                        "id_producto", id("Id del producto (de buscar_productos)"),
                        "cantidad", Map.of("type", "integer", "minimum", 1, "maximum", 1000),
                        "ids_sabor", ids,
                        "ids_adicional", ids));
        Map<String, Object> esquema = esquema(Map.of("productos", Map.of("type", "array", "minItems", 1,
                "maxItems", 100, "items", linea)), List.of("productos"));
        return herramienta("crear_pedido_demo",
                "Crea un pedido de prueba en la base de demostración, con retiro en el local y pago por transferencia "
                        + "pendiente. Descuenta stock. Usala solo cuando la persona ya vio y aprobó productos, sabores y "
                        + "cantidades. La tienda tiene que estar abierta.",
                esquema, false, args -> {
                    List<Map<String, Object>> detalles = new ArrayList<>();
                    for (Object item : (List<?>) args.get("productos")) {
                        Map<?, ?> p = (Map<?, ?>) item;
                        Map<String, Object> detalle = new HashMap<>();
                        detalle.put("idProducto", p.get("id_producto"));
                        detalle.put("cantidad", p.get("cantidad"));
                        detalle.put("idsSabor", p.get("ids_sabor"));
                        detalle.put("idsAdicional", p.get("ids_adicional"));
                        detalles.add(detalle);
                    }
                    return detallePedido(cliente.post("/api/pedidos", Map.of(
                            "metodoEntrega", "retiro", "metodoPago", "transferencia", "detalles", detalles)));
                });
    }

    // --- Answers ---

    private ObjectNode resumenPedido(JsonNode pedido) {
        ObjectNode salida = campos(pedido, "idPedido", "fecha", "canal", "metodoEntrega", "metodoPago", "estadoPago", "total");
        JsonNode ultimo = null;
        for (JsonNode h : pedido.path("historial")) {
            // Same rule as the server: the newest date and, on a tie, the highest id.
            if (ultimo == null || MAS_NUEVO.compare(h, ultimo) > 0) {
                ultimo = h;
            }
        }
        if (ultimo != null) {
            salida.set("estado", ultimo.path("estado"));
        }
        return salida;
    }

    private ObjectNode detallePedido(JsonNode pedido) {
        ObjectNode salida = resumenPedido(pedido);
        ArrayNode productos = salida.putArray("productos");
        pedido.path("detalles").forEach(d -> productos.add(
                campos(d, "producto", "cantidad", "precioUnitHist", "cantidadBochas", "sabores", "adicionales")));
        ArrayNode historial = salida.putArray("historial");
        // Without "notas": staff write them freely and they may name a customer.
        pedido.path("historial").forEach(h -> historial.add(campos(h, "fechaHora", "estado")));
        return salida;
    }

    /** Copies only the named fields, leaving out the empty ones. */
    private ObjectNode campos(JsonNode origen, String... nombres) {
        ObjectNode salida = json.createObjectNode();
        for (String nombre : nombres) {
            JsonNode valor = origen.path(nombre);
            if (!valor.isMissingNode() && !valor.isNull()) {
                salida.set(nombre, valor);
            }
        }
        return salida;
    }

    // --- Definitions ---

    private SyncToolSpecification lectura(String nombre, String descripcion, Map<String, Object> esquema,
                                          Function<Map<String, Object>, JsonNode> accion) {
        return herramienta(nombre, descripcion, esquema, true, accion);
    }

    private SyncToolSpecification herramienta(String nombre, String descripcion, Map<String, Object> esquema,
                                              boolean soloLectura, Function<Map<String, Object>, JsonNode> accion) {
        Tool tool = Tool.builder(nombre, esquema)
                .description(descripcion)
                .annotations(ToolAnnotations.builder()
                        .readOnlyHint(soloLectura).destructiveHint(false)
                        .idempotentHint(soloLectura).openWorldHint(false).build())
                .build();
        return SyncToolSpecification.builder().tool(tool).callHandler((exchange, request) -> {
            try {
                Map<String, Object> args = request.arguments() == null ? Map.of() : request.arguments();
                return CallToolResult.builder()
                        .addTextContent(json.writeValueAsString(accion.apply(args))).isError(false).build();
            } catch (ApiException e) {
                return CallToolResult.builder().addTextContent(e.getMessage()).isError(true).build();
            }
        }).build();
    }

    private static Map<String, Object> esquema(Map<String, Object> propiedades, List<String> obligatorias) {
        return Map.of("type", "object", "properties", propiedades, "required", obligatorias,
                "additionalProperties", false);
    }

    private static Map<String, Object> rangoDeFechas(Map<String, Object> otras) {
        Map<String, Object> propiedades = new HashMap<>(otras);
        propiedades.put("desde", fecha("Primer día"));
        propiedades.put("hasta", fecha("Último día"));
        propiedades.put("canal", CANAL);
        return esquema(propiedades, List.of("desde", "hasta"));
    }

    private static Map<String, Object> texto(String descripcion) {
        return Map.of("type", "string", "maxLength", 100, "description", descripcion);
    }

    private static Map<String, Object> fecha(String descripcion) {
        return Map.of("type", "string", "pattern", "^\\d{4}-\\d{2}-\\d{2}$", "description", descripcion + " (AAAA-MM-DD)");
    }

    private static Map<String, Object> id(String descripcion) {
        return Map.of("type", "integer", "minimum", 1, "description", descripcion);
    }

    private static LocalDate leerFecha(Map<String, Object> args, String nombre) {
        try {
            return LocalDate.parse((String) args.get(nombre));
        } catch (DateTimeException e) {
            throw new ApiException("\"" + nombre + "\" no es una fecha válida (AAAA-MM-DD)");
        }
    }

    private static String sinAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
