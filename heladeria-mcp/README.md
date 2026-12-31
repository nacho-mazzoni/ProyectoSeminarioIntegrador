# Servidor MCP de Rumba Habana (experimental)

Permite que un agente (Claude Code, por ejemplo) consulte la heladería con herramientas MCP: catálogo, stock, ventas y
pedidos. Es un experimento **local**: no forma parte de la aplicación y nunca se despliega.

```
Agente ──stdio──> heladeria-mcp ──HTTP (localhost)──> heladeria-api ──> PostgreSQL
```

## Probarlo

Desde la raíz del repo, con Docker encendido:

```bash
docker compose -f docker-compose.e2e.yml up -d --build postgres backend   # API de demo en :8180
mvn -f heladeria-mcp/pom.xml package                                      # genera target/heladeria-mcp.jar
claude                                                                    # toma .mcp.json; aprobá "rumba-habana"
```

Preguntas para empezar: "¿qué sabores hay que reponer?", "¿qué pedidos hay hoy?", "armame algo para 4 personas".

## Herramientas

| Herramienta | Qué devuelve |
|---|---|
| `buscar_productos` | Productos a la venta, precio, stock y cuántos sabores admiten |
| `listar_sabores` | Sabores, stock en gramos y cuáles están bajo el mínimo |
| `ver_opciones_de_compra` | Tienda abierta o cerrada, adicionales y zonas de envío |
| `resumen_ventas` | Ingresos entre dos fechas, con detalle por día |
| `estado_del_negocio` | Ingresos del mes, pedidos por estado, más vendidos |
| `pedidos_de_hoy` | Pedidos del día |
| `pedidos_entregados` | Pedidos entregados entre dos fechas |
| `ver_pedido` | Productos, sabores e historial de un pedido |
| `crear_pedido_demo` | Crea un pedido de prueba. **Apagada por defecto** |

## Decisiones de seguridad

- **Sin puertos:** se comunica por `stdio`; lo inicia el programa del agente.
- **Solo esta máquina:** no arranca si `RUMBA_API_URL` no es `http://localhost:PUERTO`. No sigue redirecciones ni usa proxy.
  Un túnel SSH a otro servidor se vería como `localhost`: no apuntarlo a uno.
- **Solo lectura por defecto:** para ofrecer `crear_pedido_demo` hace falta `RUMBA_MCP_ESCRITURA=true`, y solo se acepta
  contra el puerto del entorno E2E (8180), cuya base es descartable.
- **Las reglas siguen en la API:** usa la API REST con una cuenta común; precios, stock y permisos los valida el servidor.
- **Mínimos datos:** nombre y dirección del cliente, notas y links de pago no llegan al agente.

## Variables

| Variable | Por defecto |
|---|---|
| `RUMBA_API_URL` | `http://localhost:8180` |
| `RUMBA_MCP_ADMIN_EMAIL` / `RUMBA_MCP_ADMIN_PASSWORD` | Cuenta de demo en `:8180`; obligatorias en otro puerto |
| `RUMBA_MCP_ESCRITURA` | `false` |
| `RUMBA_MCP_CLIENTE_EMAIL` / `RUMBA_MCP_CLIENTE_PASSWORD` | Cuenta de demo (solo con escritura) |

Para crear pedidos, la caja tiene que estar abierta (la tienda online abre con ella).

## Pruebas

`mvn test`: levanta el servidor como proceso hijo y le habla MCP con una API simulada. No necesita Docker.
