# Plan — Backoffice operativo, mostrador sin gustos y aplicación del Manual de Marca

Fecha: 5 dic 2026 · Estado: **decisiones D1–D4 confirmadas, sin ejecutar**

Fuentes relevadas:
- `../Marca/Rumba-Habana-Manual-de-marca.pdf` (27 págs., v1.0), `../Marca/Rumbín — Brief de ilustración…md`, imágenes de `../Marca/`.
- Código actual: `app/admin/**`, `components/admin/**`, `components/mostrador/**`, `ArmadoPedido`, `StockService`, `VentaMostradorService`.

---

## Diagnóstico

### 1. El backoffice usa la estética de la tienda
El panel (`/admin/**`) hereda todo del front de clientes: Playfair en títulos, tarjetas redondeadas con mucho aire,
animaciones `fade-up`, CRUDs en tarjetas o diálogos. Sirve para vender; no sirve para operar rápido:
- Poca información por pantalla, mucho scroll, acciones escondidas en diálogos.
- El cajero ve el mismo layout que el administrador (sidebar fija de 256 px) aunque solo usa 3 pantallas.
- Pedidos online: lista + página de detalle para cambiar un estado (dos clics y una navegación por pedido).
- Sin atajos globales, sin búsqueda rápida entre secciones, sin densidad configurable.

### 2. El mostrador pide gustos que el cliente todavía no eligió
Hoy `ProductPad` → `SaboresDialog` obliga a elegir sabores (`necesitaElegirSabores`), y el backend lo exige:
`ArmadoPedido.validarSabores` rechaza un producto de categoría `requiereSabores` sin sabores y uno con `max_bochas`
sin al menos una bocha. En el local el orden real es: **se cobra el tipo de helado → se entrega el ticket → el
cliente elige los gustos frente a la vitrina**.

Consecuencias de quitar los gustos en mostrador:
- **Precio:** el cucurucho/vasito se calcula con `precio_base + precio_por_bocha × (bochas − 1)`, y hoy la
  cantidad de bochas sale de la cantidad de sabores. Hay que pasar la cantidad de bochas explícita.
- **Stock de sabores:** `StockService` descuenta gramos repartidos entre los sabores elegidos. Sin sabores, una venta
  de mostrador **no puede** descontar gramos de un sabor concreto (ver decisión D1).
- **Reportes:** "sabores más vendidos" pasa a reflejar solo ventas online.

### 3. El front no sigue el Manual de Marca
| Tema | Hoy | Manual |
|---|---|---|
| Chocolate (línea, texto, botones) | `#4A2E1F` | `#573522` |
| Crema (fondo principal) | `#F2E8D6` / `#FBF7F2` | `#EBDCC2` |
| Acentos | Arena `#D8C3A5`, `#C9B295` | Caramelo `#BD8B5A`, Dorado `#D4B77E`, Pistacho `#C8D48F` |
| Proporción de uso | — | Crema 42 · Chocolate 26 · Caramelo 14 · Dorado 10 · Pistacho 8 % |
| Texto de interfaz | Montserrat | **DM Sans** (Light–Bold) |
| Títulos | Playfair Display | Playfair Display (se mantiene; itálica para frases destacadas) |
| Acento script | — | **Yellowtail**, solo logotipo y palabras sueltas ≥ 14 pt, nunca párrafos |
| Logo | Ícono `IceCream` de lucide + texto | Isotipo (rostro de Rumbín) a la izquierda + "Rumba Habana" script + descriptor "HELADERÍA ARTESANAL" en DM Sans SemiBold espaciada |
| Mascota | No aparece | Rumbín en hero, estados vacíos ("¡tu carrito está con hambre!") y confirmación de compra |
| "Nuevo / disponible" | — | Pistacho |
| Botones | Chocolate | Chocolate o caramelo |

Reglas a respetar: texto de lectura siempre chocolate o crema; caramelo/dorado/pistacho solo como fondo o acento;
"crema sobre pistacho" prohibido; caramelo sobre crema solo en títulos grandes; contraste mínimo AA; logo con área de
respeto X (ancho de los anteojos) y mínimos de 140 px (horizontal) / 48 px (isotipo); sin sombras, biseles ni
efectos sobre el logo; nada de neón ni degradados.

> Nota: AGENTS.md dice "sin verdes". El manual incorpora el pistacho `#C8D48F` como color de marca: hay que
> actualizar esa regla (es el único verde permitido).

### 4. Imágenes disponibles en `../Marca/`
| Archivo | Uso en la web | Trabajo previo |
|---|---|---|
| `Isotipo.png` (1,5 MB, fondo transparente) | Logo, favicon, avatar, sidebar del backoffice, ticket | Recortar, exportar WebP/PNG 512, 192, 48 + `favicon.ico`; idealmente SVG (manual: "vectorizar", aún pendiente) |
| `cuerpo entero.png` (3 MB) | Hero del home | WebP ~100 KB, ancho máx. 1200 px |
| `outline ilustration.png` (1 MB) | Estados vacíos, confirmación de compra, 404 | WebP; versión línea crema para fondos chocolate |
| `Rumbin Poses.jpeg` (lámina) | Poses sueltas: saludando (login), presentando (promos), pensando (búsqueda sin resultados), festejando (compra OK) | Recortar cada pose; son JPEG con fondo de color, no transparentes |
| `Rumbin Expresiones.jpeg` | Expresiones para toasts/estados (alegre, sorpresa, goloso…) | Recortar |
| `Rumbin Vistas.jpeg` | Referencia, no se usa en la web | — |

Faltan las poses 4, 8 y 9 (disfrutando, scooter, asomándose): el manual las tiene como pendientes. La de scooter
sería ideal para delivery y la de "asomándose" para bordes de la web; quedan como mejora cuando estén ilustradas.

---

## Decisiones confirmadas

- **D1 — Gustos y stock de sabores en el mostrador.** La venta y el ticket **no llevan gustos**: solo el tipo de
  helado (y las bochas, que definen el precio). La venta descuenta únicamente envases. Después de armar el helado, el
  cajero entra a una pantalla de **registro de gustos** (Fase 1B), elige los gustos y la cantidad de cada uno, y
  recién ahí se descuentan los gramos de los baldes. El registro puede quedar pendiente un rato y completarse al final
  del turno.
- **D2 — Cierre de caja con arqueo: entra en el plan (Fase 5B).** Apertura con fondo inicial y cierre con conteo del
  efectivo y diferencia. Ambos importes **se tipean siempre**, aunque sean los mismos todos los días: el campo arranca
  vacío y el último valor solo se ofrece como atajo ("Usar $X"), nunca se asume solo.
- **D3 — Tipografía del backoffice.** DM Sans en todo el panel (incluso títulos); Playfair solo en el logo/encabezado.
- **D4 — Color de error/destructivo.** Se agrega un rojo terracota apagado `#A3492F` (sobre crema `#EBDCC2` da ≈ 4,8:1,
  pasa AA para texto). Se usa solo para errores, cancelaciones y borrados; se documenta en AGENTS.md como excepción
  funcional a la paleta del manual.

**Supuesto adoptado (se cambia si querés):** el mostrador exige un turno de caja abierto para registrar ventas.

---

## Fase 1 — Mostrador sin gustos (backend + frontend mínimo)

Objetivo: el cajero cobra "Cucurucho 2 bochas" o "Pote 1 kg" sin elegir sabores; el ticket dice qué servir.

Backend
1. Migración `V9__venta_sin_sabores.sql`: `detalle_pedido.cantidad_bochas SMALLINT NULL` (CHECK > 0). Así el precio
   y el ticket quedan reproducibles sin sabores. (El borrado de `stock_baldes`/`cap_balde` previsto para V9 pasa a V11; V10 es de la Fase 1B y V12 de la 5B.)
2. `PedidoRequest.DetalleRequest`: agregar `cantidadBochas` (opcional).
3. `ArmadoPedido`: recibir el canal (o un `ReglasCanal`) y separar la validación:
   - `ONLINE`: sin cambios (exige sabores como hoy).
   - `MOSTRADOR`: **rechaza** `idsSabor` no vacío; si el producto tiene `max_bochas`, exige
     `1 ≤ cantidadBochas ≤ max_bochas`; potes sin dato extra.
   - `calcularPrecioUnitario` usa `cantidadBochas` cuando no hay sabores (la misma fórmula; mantener en sincronía
     con `cart-utils.ts`).
4. `StockService.descontar`: líneas sin sabores descuentan solo envases (ya no falla). `reponerPedido` no cambia
   (repone lo que dicen los movimientos).
5. La venta de mostrador **no toca gramos de sabores**: eso pasa en la Fase 1B. Dejar el cambio de
   `StockService.descontar` listo para ignorar los sabores cuando la línea no los trae.
6. `PedidoResponse`/ticket: exponer `cantidadBochas` y `maxSabores` del producto para imprimir
   "Pote 1 kg · hasta 4 gustos" / "Cucurucho · 2 bochas".
7. Tests: `ArmadoPedido` (mostrador sin sabores OK, mostrador con sabores rechazado, bochas fuera de rango, precio
   por bocha), `VentaMostradorService` de integración, stock de envases y cancelación.

Frontend
8. `mostrador-utils.ts`: `necesitaElegirSabores` → `necesitaElegirBochas`; `toVentaRequest` envía `cantidadBochas`.
9. Reemplazar `SaboresDialog` en el mostrador por selección de bochas directa (botones 1·2·3 en la propia tarjeta o un
   popover chico) y adicionales opcionales. El flujo online no cambia.
10. `TicketImprimible`: línea grande con el tipo de helado y "hasta N gustos" / "N bochas", número de ticket visible
    para llamar al cliente en vitrina.
11. Dashboard: en "sabores más vendidos", el mostrador cuenta solo cuando ya se cargaron los gustos (Fase 1B); avisar cuántas líneas quedan pendientes.

Entregable: PR `feature/mostrador-sin-gustos`. Criterio: vender cucurucho de 2 bochas y pote de 1 kg sin sabores,
precio correcto, ticket legible, stock de envases descontado, cancelación repone.

---

## Fase 1B — Registro de gustos y descuento de baldes (D1)

Objetivo: después de armar el helado, el cajero indica qué gustos y cuántas bochas de cada uno se usaron, y recién
ahí baja el stock de los baldes. Es rápido, opcional en el momento y nunca bloquea una venta.

Backend
1. Migración `V10__gustos_posventa.sql`:
   - `detalle_pedido_sabor.bochas SMALLINT NOT NULL DEFAULT 1` (hoy un sabor se repite como máximo una vez por línea,
     y acá hace falta "2 bochas de dulce de leche"). Cambiar también la entidad y el `ArmadoPedido` online.
   - `detalle_pedido.gustos_estado VARCHAR(12) NOT NULL DEFAULT 'NO_APLICA'` con `NO_APLICA | PENDIENTE | REGISTRADO |
     OMITIDO`. Una línea de mostrador nace `PENDIENTE` si su producto consume sabores (`gramos_por_bocha` o
     `gramos_por_unidad`); el resto, `NO_APLICA`. Los pedidos existentes quedan `NO_APLICA`.
2. `StockService.descontarGustos(detalle, gustos, usuario)`: mismo descuento atómico por sabor que la venta online
   (`descontarGramos`, `agotado_auto`, un `movimiento_stock` `VENTA` por sabor ligado al pedido). Es idempotente: una
   línea `REGISTRADO` rechaza un segundo registro.
3. Reglas de validación:
   - Por bocha: la suma de bochas de los gustos debe ser **exactamente** `cantidad × cantidadBochas` de la línea.
   - Pote: de 1 a `max_sabores` gustos por unidad; los gramos se reparten en partes iguales salvo que se indiquen.
   - Sabores disponibles y permitidos para el producto (misma regla que online).
   - Stock insuficiente en un sabor → error claro con el nombre; no se registra nada (todo o nada).
4. Endpoints (CAJERO, ADMINISTRADOR):
   - `GET /api/mostrador/gustos-pendientes` (líneas `PENDIENTE`, de la más vieja a la más nueva).
   - `POST /api/mostrador/detalles/{id}/gustos` con `[{idSabor, bochas}]` (o gramos para potes).
   - `POST /api/mostrador/detalles/{id}/omitir-gustos` con motivo obligatorio (olvido, regalo, etc.): queda `OMITIDO`
     y se ve en reportes; no mueve stock.
5. Cancelación de un pedido: `reponerPedido` ya repone según los movimientos; una línea `PENDIENTE` pasa a `OMITIDO`.
6. Tests: registro correcto, suma de bochas inválida, sabor sin stock (rollback), idempotencia, cancelación con y sin
   gustos registrados, permisos.

Frontend
7. Pantalla "Gustos" dentro del mostrador (panel lateral o ruta `/admin/mostrador/gustos`) con contador de pendientes
   en la barra superior.
8. Por línea pendiente: baldes como tiles táctiles con +/− de bochas, contador "faltan N bochas", sabores sin stock
   deshabilitados, atajo "mismo gusto ×N", botón "Registrar" (Enter) y "Omitir…". Procesa las líneas una tras otra.
9. Un cucurucho de 2 bochas con `cantidad = 3` se carga como 6 bochas en total, sin repetir pantallas.
10. El ticket impreso sigue sin gustos; en la vitrina el cliente elige y el cajero registra lo que sirvió.

Entregable: PR `feature/registro-de-gustos`. Criterio: vender 2 cucuruchos de 2 bochas, registrar 4 bochas repartidas
entre 3 sabores y ver los gramos descontados en `/admin/sabores` (historial); cancelar repone exacto.

---

## Fase 2 — Fundamentos de marca (tokens, tipografías, logo, assets)

Va antes que los rediseños para que backoffice y tienda se construyan sobre los tokens definitivos.

1. Pipeline de imágenes (script en `heladeria-web/scripts/`, con `sharp`, hoy instalado solo como dependencia de Next: sumarlo como `devDependency`): de `../Marca/` a
   `public/brand/` en WebP + PNG transparentes; recortes de poses y expresiones; favicon e íconos (`icon.png`,
   `apple-icon.png`). No se copian los originales pesados al repo.
2. `globals.css`: nueva paleta del manual como tokens (`--chocolate`, `--crema`, `--caramelo`, `--dorado`,
   `--pistacho`) y remapeo de los semánticos (`--primary`, `--background`, `--card`, `--muted`, `--border`,
   `--accent`, `--success` = pistacho, `--destructive` = terracota apagado `#A3492F` (D4, confirmado)). Verificar contraste AA de cada par usado.
3. `layout.tsx`: Montserrat → DM Sans; sumar Yellowtail (solo clase `font-script`).
4. Componente `<Logo variant="horizontal|isotipo|solo-texto|negativo" />` respetando área de respeto y mínimos;
   reemplaza el ícono `IceCream` en Navbar, Footer, AuthShell y sidebar.
5. Componente `<Rumbin pose="…" />` (Next `Image`, `alt` descriptivo, tamaños fijos para evitar layout shift).
6. Actualizar AGENTS.md (paleta, tipografías, reglas del pistacho y del terracota, carpeta de marca, assets ya no pendientes).

Entregable: PR `feature/manual-de-marca-base`. Criterio: ningún HEX suelto fuera de `globals.css`
(`grep '#[0-9A-Fa-f]{6}' src` solo en tokens), Lighthouse de accesibilidad sin regresión.

---

## Fase 3 — Shell del backoffice "modo operativo"

Un lenguaje visual propio para el equipo: misma marca, otra densidad.

1. Layout del panel con `data-surface="backoffice"`: DM Sans, radios chicos (6 px), sin `fade-up`/`stagger`,
   escala de texto compacta (14 px base, tablas 13 px), números tabulares (`tabular-nums`), fondo crema plano y
   superficies blancas cálidas con borde fino.
2. Sidebar colapsable a íconos (64 px) con tooltip; recuerda el estado. Isotipo arriba.
3. **Modo cajero**: el rol CAJERO entra a un layout de pantalla completa sin sidebar (barra superior con Mostrador ·
   Caja · Pedidos, usuario, hora, cerrar sesión).
4. Barra de comandos `Ctrl+K` para saltar a cualquier sección o buscar pedido por número.
5. Componente `DataTable` compartido (shadcn `table` + TanStack): orden por columna, filtro, paginación, encabezado
   fijo, acciones en la fila, edición inline donde aplique, estados vacíos y de carga en la tabla.
6. Indicadores de estado (badges) con la paleta: pistacho = ok/disponible, dorado = pendiente, caramelo = en curso,
   terracota = error/cancelado.

Entregable: PR `feature/backoffice-shell`.

---

## Fase 4 — Mostrador (POS) rediseñado

Pensado para pantalla táctil y teclado, cero navegación durante una venta.

1. Layout fijo de 3 zonas sin scroll de página: categorías (pestañas grandes) · grilla de productos (tiles grandes
   con precio y stock, bochas 1·2·3 en el tile) · ticket a la derecha con total enorme.
2. Agregar en 1 toque; mantener presionado o `+/-` para cantidad; deshacer última línea (`Ctrl+Z`).
3. Atajos: `/` buscar, `F1–F8` categorías, `Enter` cobrar, `Esc` cancelar, números para cantidad.
4. Cobro: medio de pago en botones grandes; efectivo con montos rápidos (exacto, $5.000, $10.000, $20.000) y vuelto
   en grande; `Enter` confirma.
5. Tras cobrar: ticket impreso automáticamente (configurable) y vuelta inmediata a venta nueva; panel de "últimas
   ventas" con reimprimir.
6. Acceso directo a "Gustos" (Fase 1B) con el contador de líneas pendientes siempre visible; al cobrar, si hay pendientes viejos, un aviso discreto (no bloquea la venta).

Entregable: PR `feature/pos-mostrador`. Criterio: una venta de 2 productos en efectivo en ≤ 5 interacciones.

---

## Fase 5 — Resto del panel administrador

1. **Pedidos online**: vista de cola/kanban por estado (Pendiente → En preparación → En camino → Entregado) con botón
   de avance en la tarjeta, refresco automático cada 30 s, aviso sonoro opcional de pedido nuevo, detalle en panel
   lateral en vez de otra página.
2. **Sabores**: tabla con barra de stock en gramos/baldes, badge bajo mínimo, producción/ajuste desde la
   fila, filtro "bajo mínimo".
3. **Productos, adicionales, categorías, zonas, promociones, usuarios**: pasar a `DataTable` con edición inline del
   precio y del toggle de disponibilidad; formularios en panel lateral (`Sheet`), no páginas aparte.
4. **Dashboard**: KPIs del día arriba (ventas, ticket promedio, pedidos pendientes, sabores bajo mínimo), gráfico
   con la paleta, filtro de canal visible.
5. **Caja**: totales por medio de pago grandes, lista de ventas con reimpresión; apertura y cierre en la Fase 5B.

Entregable: PR `feature/backoffice-paginas` (puede partirse en 2).

---

## Fase 5B — Turnos y cierre de caja con arqueo (D2)

Objetivo: saber cuánta plata tiene que haber en la caja y detectar diferencias.

Backend
1. Migración `V12__turno_caja.sql`:
   - `turno_caja(id, id_usuario_apertura, fecha_apertura, fondo_inicial, id_usuario_cierre, fecha_cierre,
     efectivo_esperado, efectivo_contado, diferencia, notas)`.
   - Índice único parcial: un solo turno abierto a la vez (`WHERE fecha_cierre IS NULL`).
   - `pedido.id_turno` (NULL en pedidos online y anteriores a la migración).
   - `retiro_caja(id, id_turno, monto, motivo, id_usuario, fecha)`: retiros de efectivo durante el turno.
2. Endpoints (CAJERO, ADMINISTRADOR): abrir turno (`fondoInicial`), turno actual, registrar retiro, cerrar turno
   (`efectivoContado`, notas), historial de turnos (solo ADMINISTRADOR ve todos).
3. Cálculo: `esperado = fondo_inicial + ventas en efectivo del turno − retiros`. `diferencia = contado − esperado`;
   si es distinta de cero, las notas son obligatorias. Débito, crédito y transferencia se informan aparte, sin arqueo.
4. `VentaMostradorService` exige turno abierto y lo asocia a la venta. `GET /mostrador/ventas/resumen` pasa a poder
   filtrar por turno.
5. Los importes de apertura y de cierre llegan **siempre desde la pantalla**; el servidor no los completa ni los
   deduce de turnos anteriores.
6. Tests: un solo turno abierto, venta sin turno rechazada, cálculo del esperado con retiros, diferencia con y sin
   notas, cierre doble rechazado.

Frontend
7. Pantalla de apertura: campo "Efectivo en caja" **vacío** y enfocado; atajo "Usar $X" (último fondo) que hay que
   tocar, nunca autocompletado; Enter abre el turno.
8. Cierre: contador de efectivo con desglose opcional por billete (tipear cantidades suma sola) o importe directo;
   muestra esperado, contado y diferencia con color (pistacho = cuadra, terracota = no cuadra); aviso si quedan
   gustos pendientes (Fase 1B) con acceso directo, sin bloquear.
9. Retiros de efectivo desde `/admin/caja` con motivo.
10. Comprobante de cierre imprimible (80 mm, como el ticket) e historial de turnos con filtros para el administrador.

Entregable: PR `feature/turnos-de-caja`. Criterio: abrir con $20.000 tipeados, vender $15.000 en efectivo y $8.000
con débito, retirar $5.000 y cerrar contando $30.000 → esperado $30.000, diferencia $0.

---

## Fase 6 — Tienda online según el manual

1. Navbar: logo horizontal, fondo crema, botones chocolate/caramelo, "Carrito (n)" como en la pág. 25 del manual.
2. Hero: "El helado más rico, con *ritmo de rumba*" (itálica/script en la palabra destacada), Rumbín de cuerpo
   entero, CTA "Armá tu pote".
3. Tarjetas de producto/sabor: foto real del producto, badge pistacho "Nuevo"/"Disponible".
4. Rumbín en estados vacíos (carrito: "¡tu carrito está con hambre!"), confirmación de compra, 404 y login.
5. Microcopy con el tono del manual: vos, frases cortas, el sabor como protagonista ("¿Te animás a una bocha?").
6. Footer chocolate con isotipo outline crema; trama "Toldo" (rayas caramelo/crema) como recurso de sección.
7. Revisar contraste AA en toda la tienda y `prefers-reduced-motion`.

Entregable: PR `feature/tienda-manual-de-marca`.

---

## Fase 7 — Cierre

1. Pruebas manuales por rol (cliente, cajero, administrador) en `npm run dev` y en Docker.
2. Tests backend en verde (`mvn test`), `npm run lint` y `npm run build` sin errores.
3. AGENTS.md: rutas nuevas, endpoints de gustos y de turnos de caja, reglas de mostrador sin gustos, sistema visual del
   backoffice, cómo regenerar las imágenes de marca.
4. Recorrido completo del día con cada rol: abrir caja → ventas → cargar gustos → retiros → cierre con arqueo.

---

## Orden y dependencias

```
Fase 1 (mostrador sin gustos) ─> Fase 1B (registro de gustos) ──────────┐
Fase 2 (base de marca) ─┬─> Fase 3 (shell backoffice) ─> Fase 4 (POS) ──┼─> Fase 5 (admin) ─> Fase 5B (caja) ─┐
                        └─> Fase 6 (tienda)                             │                                      │
                                                                        └──────────────> Fase 7 (cierre) <────┘
```
Las fases 1/1B y 2 son independientes y pueden ir en paralelo. La 4 usa la 1B (pantalla de gustos) y la 5B usa
la 4 (el cobro necesita el turno abierto). La 6 solo depende de la 2.
