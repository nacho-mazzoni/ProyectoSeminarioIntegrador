# Plan de pruebas — Rumba Habana

> Estado: **vigente** (24 dic 2026, versión 1.0.0; resultados en `docs/auditoria-release-1.0.md`). Pruebas unitarias y de integración del backend y del frontend en marcha;
> pruebas de punta a punta (E2E) con Playwright y pruebas de carga y estrés con k6 agregadas en esta versión.
> Falta la integración continua (sección 10).

## 1. Objetivo y alcance

Asegurar que la tienda online, el backoffice y el mostrador de Rumba Habana funcionan como se espera antes de cada
entrega, con foco en lo que cuesta plata o confianza si falla: **cobros, stock, caja, facturación y permisos**.

| Dentro del alcance | Fuera del alcance (por ahora) |
|---|---|
| API Spring Boot (`heladeria-api`): reglas de negocio, persistencia, seguridad, integraciones simuladas | Carga sobre la infraestructura real de producción (se mide en local; ver 5.5) |
| Web Next.js (`heladeria-web`): lógica de `lib/` y recorridos completos en el navegador | Pagos reales con Mercado Pago (está apagado) |
| Migraciones Flyway sobre una base vacía | ARCA en producción (Parte 5 del plan de facturación) |
| Recorridos de cliente, cajero y administrador | Compatibilidad con Safari/Firefox (solo Chromium) |
| Revisión manual de lo que no se puede automatizar (impresión, sonido, celular) | Pruebas de usabilidad con usuarios reales |
| Carga y estrés de la API y la tienda (k6) | |

## 2. Niveles de prueba

La base es ancha (muchas pruebas rápidas de reglas) y la punta angosta (pocos recorridos E2E, los críticos).

| Nivel | Herramienta | Qué prueba | Dónde | Cantidad (24 dic 2026) |
|---|---|---|---|---|
| Unitarias backend | JUnit 5 + Mockito | Servicios aislados: reglas de pedidos, stock, caja, avisos, receptor de factura, JWT | `heladeria-api/src/test/.../service`, `security`, `notificacion` | ~190 casos |
| Repositorio | `@DataJpaTest` + PostgreSQL | Consultas, UPDATE condicionales, restricciones de la base | `.../repository` (16 clases) | 51 casos |
| Controladores | MockMvc | Códigos HTTP, validaciones, permisos por rol | `.../controller` (9 clases) | 38 casos |
| Integración backend | `@SpringBootTest` + `heladeria_test` | Flujos con base real: venta de mostrador, turnos, gustos, avisos, emisión ARCA simulada, concurrencia de stock | `*IntegrationTest`, `StockConcurrenciaTest` (21 clases) | incluidas arriba |
| Unitarias frontend | Vitest | Reglas replicadas en el cliente: carrito, caja, cola, facturación, fichaje, stock | `heladeria-web/src/lib/*.test.ts` (16 archivos) | 82 casos |
| **Punta a punta** | **Playwright** (Chromium) | Recorridos reales en el navegador contra la app completa en Docker | `heladeria-web/e2e/` | 14 casos |
| **Carga y estrés** | **k6** (en Docker) | Tiempos de respuesta, sobreventa bajo concurrencia, hora pico y punto de saturación | `pruebas-carga/` | 4 escenarios |
| **Latencia** | Node (`latencia.mjs`) | 93 acciones en menos de 500 ms con volumen de temporada | `pruebas-carga/` | 93 acciones |
| **Seguridad** | Node (`ataques.mjs`) + JUnit (`AtaquesIntegrationTest`) | Lo que intentaría un usuario malicioso | `pruebas-seguridad/` | 101 intentos |
| Manuales | Lista de verificación (sección 8) | Impresión 80 mm, sonido, push, Telegram, ARCA homologación, celular | este documento | 14 ítems |

Total automatizado: **452 casos de backend (1 salteado) + 82 de frontend + 14 E2E + 4 escenarios de carga + 93 acciones medidas + 101 ataques**.

## 3. Entornos

| Entorno | Para qué | Base de datos | Cómo se levanta |
|---|---|---|---|
| Tests del backend | Unitarias, repositorio e integración | `heladeria_test` (vacía; Flyway arma el esquema y `test-seed.sql` carga los datos) | `mvn test` en `heladeria-api` |
| Tests del frontend | Vitest | — | `npm test` en `heladeria-web` |
| **E2E** | Playwright | Postgres en memoria del proyecto Docker `rumba-e2e`: **arranca de cero en cada `e2e:stack`** con los datos de demo | `docker-compose.e2e.yml` (tienda `:3100`, API `:8180`) |
| Desarrollo | Pruebas exploratorias | `heladeria` de Docker (dev) | `docker compose up -d` u Opción 2 de `AGENTS.md` |
| Producción | — (nunca se prueba ahí) | — | `deploy/README.md` |

El entorno E2E es independiente del de desarrollo: usa otros puertos, otro proyecto de Docker y su base se borra al
recrearse. Se puede tener los dos levantados a la vez.

## 4. Pruebas de punta a punta (Playwright)

### 4.1 Cómo correrlas

```bash
cd heladeria-web
npx playwright install chromium   # solo la primera vez
npm run e2e:stack                 # construye y levanta el entorno con la base limpia (tarda unos minutos)
npm run e2e                       # corre las pruebas
npm run e2e:report                # informe HTML con capturas, video y traza de las que fallaron
npm run e2e:down                  # apaga el entorno
```

`E2E_BASE_URL` y `E2E_API_URL` apuntan las pruebas a otro despliegue. **Nunca a producción:** venden, abren y cierran
la caja.

### 4.2 Diseño

- `e2e/auth.setup.ts` inicia sesión por la pantalla de login una vez por rol y guarda la sesión (`e2e/.auth/`,
  fuera del repo). El resto de las pruebas arranca ya logueado.
- Un solo *worker*: los recorridos comparten la base (caja abierta, stock, cola de pedidos), igual que en el local.
- Las pruebas que dejan estado lo dejan como lo encontraron (la caja termina cerrada, el turno terminado) y se
  defienden si una corrida anterior quedó a medias (`cerrarCajaSiEstaAbierta`).
- Selectores por rol y texto visible (`getByRole`, `getByLabel`), los mismos que usa un lector de pantalla: si una
  prueba no encuentra un botón, probablemente tampoco lo encuentre una persona.
- Cada falla deja captura, video y traza (`trace: retain-on-failure`).

### 4.3 Pagos en las pruebas

La web cobra por transferencia, y en efectivo si es delivery: ninguno necesita simular nada. La cuenta del entorno E2E es
`ALIAS.DE.PRUEBA`. Mercado Pago está apagado y sin simulador; su código se prueba con mocks (CP-04, CP-10, CP-28).

### 4.4 Casos E2E

| ID | Caso | Rol | Archivo | Resultado esperado |
|---|---|---|---|---|
| CP-E2E-01 | El catálogo muestra los productos | Visitante | `tienda-publica.spec.ts` | Se ven "Pote 1/2 Kg" y "Palito de Crema" |
| CP-E2E-02 | Sin sesión el detalle invita a iniciar sesión | Visitante | `tienda-publica.spec.ts` | Sabores visibles, sin botón "Agregar al carrito" |
| CP-E2E-03 | Ruta inexistente | Visitante | `tienda-publica.spec.ts` | HTTP 404 y "Esta página se derritió" |
| CP-E2E-04 | Contraseña incorrecta | Visitante | `acceso.spec.ts` | Mensaje de error, sigue en `/login`, sin token guardado |
| CP-E2E-05 | El cliente no entra al backoffice | Cliente | `acceso.spec.ts` | "Sin permisos" |
| CP-E2E-06 | La API rechaza al cliente en rutas del staff | Cliente | `acceso.spec.ts` | 403 en pedidos admin, caja, gustos y jornadas; 401/403 sin token |
| CP-E2E-07 | El administrador no compra en la tienda | Admin | `acceso.spec.ts` | El carrito lo manda al panel |
| CP-E2E-08 | **Compra online completa**: pote con 2 sabores (el 3.º queda bloqueado), retiro solo por transferencia, pop up con total y alias, "Ya transferí", en la cola: Tomar y preparar → Listo para retirar → Entregar | Cliente + Admin | `compra-online.spec.ts` | Envase descontado, carrito vacío aunque se cambie de página enseguida, historial `PENDIENTE → PAGADO → EN_PREPARACION → LISTO_PARA_RETIRO → ENTREGADO` |
| CP-E2E-09 | Cerrar el pop up sin avisar (celular) | Cliente | `compra-online.spec.ts` | Confirmar lo mismo reabre el pedido, no crea otro; "Ya transferí" desde Mis pedidos vacía el carrito |
| CP-E2E-10 | Sin caja abierta el mostrador pide abrirla | Admin | `mostrador-caja.spec.ts` | "Abrir caja" deshabilitado hasta tipear el fondo; después aparece el POS |
| CP-E2E-11 | Venta en efectivo con vuelto | Admin | `mostrador-caja.spec.ts` | Vuelto $200 sobre $1.000; sin elegir "Factura" o "Sin factura" no confirma; envase descontado |
| CP-E2E-12 | Retiro y cierre de caja | Admin | `mostrador-caja.spec.ts` | Esperado = fondo + ventas − retiro; un conteo mal pide explicación y no deja cerrar; el correcto "Cuadra" y cierra |
| CP-E2E-13 | Fichaje: empezar y terminar turno | Admin | `fichaje.spec.ts` | Terminar pide confirmación; "Seguir trabajando" no cierra |
| CP-E2E-23 | La caja y la sesión marcan el turno | Admin | `fichaje.spec.ts` | Abrir la caja empieza el turno; cerrar sesión lo termina y la caja sigue abierta |
| CP-E2E-14 | Pago por transferencia en la web | Cliente + Admin | `transferencia-online.spec.ts` | Pop up y datos para transferir; con la caja cerrada no se confirma; con la caja abierta suma a "Transferencia" |
| CP-E2E-15 | La tienda online abre y cierra con la caja | Cliente + Admin | `tienda-cerrada.spec.ts` | Cerrar la caja: aviso, checkout deshabilitado y la API rechaza el pedido; no se abre sin caja; al abrir la caja se puede pedir; pausa durante el turno |
| CP-E2E-18 | Delivery en efectivo | Cliente + Admin | `compra-online.spec.ts` | Se prepara sin pagar; al "Entregar y cobrar" el total entra al efectivo esperado |
| CP-E2E-21 | Un pote y cuatro adicionales | Cliente | `compra-online.spec.ts` | Los adicionales van en su línea; sumar otro pote no los multiplica; al quitar el pote se van; un palito no los ofrece; total y pedido correctos; entra en 360 px |
| CP-E2E-22 | Adicionales en el mostrador | Admin | `mostrador-caja.spec.ts` | Desde "Extras y cantidad" y desde su botón suman a la misma línea; el total coincide; con solo un palito están deshabilitados |
| CP-E2E-20 | Medios no permitidos | API | `compra-online.spec.ts` | Retiro en efectivo y Mercado Pago responden 400 |
| CP-E2E-19 | Editar un producto con la pantalla desactualizada | Admin | `productos-stock.spec.ts` | Cambiar el precio no toca el stock; cambiar el stock avisa que hubo una venta y no guarda |
| CP-E2E-16 | El panel entra en tablet (horizontal y vertical) y celular | Admin | `responsive.spec.ts` | Siete pantallas del panel sin desborde a lo ancho en 1180, 768 y 360 px |
| CP-E2E-17 | La tienda entra en el celular | Cliente | `responsive.spec.ts` | Sin desborde en 360 px; en el carrito el subtotal va arriba del botón |

## 5. Pruebas de carga y estrés (k6)

### 5.1 Cómo correrlas

```bash
cd heladeria-web && npm run e2e:stack && cd ..   # el mismo entorno aislado de las E2E
./pruebas-carga/correr.sh catalogo               # o: pedidos-concurrentes | hora-pico | estres
```

`correr.sh` usa k6 en Docker (`grafana/k6`, no hace falta instalarlo) **dentro de la red del entorno E2E**: la carga
nunca sale de la máquina ni toca la base de desarrollo. El resumen queda en `pruebas-carga/resultados/<escenario>.json`
(fuera del repo). Cada escenario repone el stock que tocó y cierra la caja si la abrió. **Nunca contra producción.**

### 5.2 Escenarios

| ID | Escenario | Archivo | Carga | Criterios de aceptación (umbrales de k6) |
|---|---|---|---|---|
| CP-CARGA-01 | **Carga** del catálogo: clientes mirando la tienda | `catalogo.js` | Sube a 50 usuarios simultáneos, 1 min sostenido | p95 `GET /productos` < 500 ms, detalle < 300 ms, páginas < 1 s; errores < 1 % |
| CP-CARGA-02 | **Concurrencia**: ráfaga de pedidos sobre poco stock | `pedidos-concurrentes.js` | 60 pedidos a la vez sobre las últimas 20 unidades | Exactamente 20 aceptados y 40 rechazados, **0 respuestas 5xx**, stock final 0 (sin sobreventa ni negativos) |
| CP-CARGA-03 | **Hora pico**: tienda, pedidos online pagados y mostrador a la vez | `hora-pico.js` | 30 navegando + 2 pedidos/s (con su transferencia confirmada) + 1 venta de mostrador/s, 3 min | p95 navegación < 500 ms, pedido < 1 s, confirmación < 1 s, venta < 800 ms; errores < 1 %; ninguna llegada sin atender |
| CP-CARGA-04 | **Estrés**: subir hasta que se degrade | `estres.js` | 80 % navegación y 20 % pedidos, de 10 a 400 iteraciones/s en 5 min | Se corta solo si p95 > 3 s o errores > 5 %; el resultado es el punto de saturación |

### 5.3 Resultados (24 dic 2026, notebook de desarrollo con todo en Docker)

| Escenario | Resultado |
|---|---|
| CP-CARGA-01 | ✅ 12.246 peticiones, 0 errores; p95 `GET /productos` 13 ms, detalle 10 ms, páginas 10 ms |
| CP-CARGA-02 | ✅ 20 aceptados, 40 rechazados por falta de stock, 0 errores 5xx, stock final 0; p95 del pedido 0,9 s (2,5 s con la API recién prendida): los pedidos esperan su turno sobre la misma fila, es lo que evita la sobreventa |
| CP-CARGA-03 | ✅ 11.775 peticiones con 30 personas navegando, pedidos pagados y ventas de mostrador a la vez, 0 errores; p95 pedido 54 ms, venta 40 ms, webhook 18 ms, navegación 6 ms |
| CP-CARGA-04 | ✅ 135.611 peticiones, 0 fallas, p95 total 0,8 s. **Se satura en el último tramo (200 → 400 iteraciones/s)**: alguna respuesta llega a 4,7 s y k6 no pudo lanzar 3.070 iteraciones. Se vuelve lento, no devuelve errores |

### 5.4 Latencia y seguridad

Con el entorno E2E recién levantado:

```bash
docker exec -i rumba-e2e-postgres-1 psql -v ON_ERROR_STOP=1 -q -U e2e heladeria < pruebas-carga/volumen.sql
docker compose -f docker-compose.e2e.yml exec -T frontend node - < deploy/calentar.js
node pruebas-carga/latencia.mjs       # falla si una acción pasa de 500 ms (LIMITE_MS)
node pruebas-seguridad/ataques.mjs    # al final: bloquea la conexión por un minuto
```

`latencia.mjs` mide a una persona por vez; la simultaneidad la cubre k6. Correr de a una: compiten por la misma máquina.

### 5.5 Cómo leerlos

- La heladería real espera, como mucho, decenas de pedidos por hora: la hora pico probada (2 pedidos por segundo)
  ya es más de 100 veces eso. El margen es amplio.
- Los números son de una notebook con la base, la API y la web en Docker a la vez. El VPS de producción tiene otros
  recursos: **repetir CP-CARGA-03 y CP-CARGA-04 en un entorno igual al de producción** antes de una campaña grande
  (nunca sobre la base de producción).
- Si una versión nueva empeora un p95 más de un 50 % frente a esta tabla, se investiga antes de entregar.

## 6. Casos de prueba por módulo (todos los niveles)

Trazabilidad entre lo que el sistema tiene que hacer y la prueba que lo cubre. **Auto** = automatizada; **Manual** =
sección 8.

| ID | Módulo | Requisito / regla | Nivel | Prueba |
|---|---|---|---|---|
| CP-01 | Autenticación | Login con JWT; credenciales inválidas rechazadas | Unit + Ctrl + E2E | `AuthServiceTest`, `AuthControllerTest`, `JwtTokenProviderTest`, CP-E2E-04 |
| CP-02 | Autenticación | Límite de intentos de login por IP y email | Unit | `SeguridadUnitTest` |
| CP-03 | Seguridad | Permisos por rol en la API (cliente / cajero / admin) | Ctrl + E2E | `AdminUsuariosControllerTest`, `PedidoControllerTest`, CP-E2E-05/06/07 |
| CP-04 | Seguridad | El webhook de Mercado Pago valida la firma HMAC | Unit | `MercadoPagoWebhookSignatureTest`, `PagoWebhookControllerTest` |
| CP-05 | Seguridad | Admin inicial solo por script; el panel no crea administradores | Unit | `AdminInicialServiceTest`, `AdminUsuariosControllerTest` |
| CP-06 | Catálogo | Productos, categorías, sabores y zonas públicos | Ctrl + Repo + E2E | `ProductoControllerTest`, `ZonaEnvioControllerTest`, `ProductoRepositoryTest`, CP-E2E-01/02 |
| CP-07 | Carrito | Ítems con sabores; adicionales en su propia línea; límite de sabores | Unit + Front + E2E | `CarritoServiceTest`, `CarritoControllerTest`, `cart-utils.test.ts`, CP-E2E-08/21 |
| CP-08 | Pedidos online | Armado, precios, promociones y validaciones (`ArmadoPedido`) | Unit | `PedidoServiceTest`, `PedidoServiceReglasTest` |
| CP-09 | Pedidos online | Retiro solo por transferencia; efectivo solo en delivery; Mercado Pago apagado; sin cuenta configurada no hay transferencia | Unit + E2E | `PedidoServiceReglasTest`, `DatosTransferenciaTest`, CP-E2E-20 |
| CP-35 | Pagos | **Efectivo en delivery:** se prepara sin pagar; entregar exige la caja abierta y suma al efectivo esperado; si nadie paga, el local lo cancela en camino y el stock vuelve; tope de pedidos sin confirmar | Integ + Front + E2E | `EfectivoDeliveryIntegrationTest`, `pedidos-utils.test.ts`, CP-E2E-18 |
| CP-10 | Pagos | Aprobado → `PAGADO`; rechazado → el pedido espera, y vence solo o se confirma por transferencia; monto distinto no aprueba; notificación repetida ignorada | Unit + E2E | `PagoServiceNotificacionTest`, `PagoVencidoIntegrationTest` |
| CP-28 | Pagos | **Pedido que nunca se paga:** a los 35 min (30 del link de Mercado Pago + 5 de margen) se cancela solo y devuelve envases y gramos; dentro del plazo no se toca; uno pagado nunca se cancela; correrlo dos veces no repone dos veces; un pago que llega después de cancelado queda registrado para reembolso y no revive el pedido | Integ | `PagoVencidoIntegrationTest` |
| CP-29 | Pagos | **Transferencia web:** no pasa por Mercado Pago; no se toma sin confirmar; confirmar exige la caja abierta y suma al turno una sola vez, sin tocar el efectivo esperado; cancelar repone el stock; la de ayer sigue en la cola | Integ + Front + E2E | `TransferenciaIntegrationTest`, `pedidos-utils.test.ts`, CP-E2E-14 |
| CP-32 | Pedidos | **Tienda online:** abre y cierra con la caja y no se abre sin ella; cerrada no entran pedidos ni se toca el stock; la pausan el admin y el cajero, no el cliente; queda quién lo hizo | Integ + E2E | `TiendaOnlineIntegrationTest`, CP-E2E-15 |
| CP-34 | Pagos | **"Ya transferí":** avisa una sola vez por Telegram y en pantalla sin darlo por pagado; insiste a los 5 min; confirmar, cancelar o "todavía no la veo" cierran el aviso; el cliente puede insistir; la de ayer sigue esperando; cada uno solo lo suyo | Integ + Front + E2E | `AvisoTransferenciaIntegrationTest`, `avisos-cliente.test.ts`, `transferencia-online.spec.ts` |
| CP-11 | Estados | Transiciones válidas del pedido (servidor y cliente) | Unit + Front | `EstadoPedidoTest`, `AdminServiceTest`, `pedidos-utils.test.ts` |
| CP-12 | Cola de pedidos | Tomar (gana uno solo), avanzar, entregar | Integ + E2E | `AvisosIntegrationTest`, CP-E2E-08 |
| CP-13 | Stock | Descuento atómico, sin sobreventa con ventas simultáneas | Unit + Integ + Carga | `StockServiceTest`, `StockServiceIntegrationTest`, `StockConcurrenciaTest`, CP-CARGA-02 |
| CP-14 | Stock | Sabor a 0 se apaga solo y se reactiva solo si fue automático; producción, ajustes y mermas | Unit + Integ | `StockSaborServiceTest`, `StockServiceIntegrationTest`, `stock-utils.test.ts` |
| CP-15 | Stock | Cancelar repone exactamente lo descontado (idempotente) | Integ | `StockServiceIntegrationTest`, `GustosMostradorIntegrationTest` |
| CP-33 | Stock | **ACID:** una venta que falla o pierde la conexión no deja nada; la base rechaza stock negativo; stock = inicial + movimientos; sin lecturas sucias, bloqueos cruzados ni ediciones que pisen ventas; lo confirmado sobrevive a la caída de PostgreSQL | Integ + Script | `StockAcidTest`, `pruebas-acid/durabilidad.mjs` |
| CP-16 | Mostrador | Venta con turno abierto, vuelto, medios de pago, sin gustos en la venta | Unit + Integ + Front + E2E | `VentaMostradorServiceTest`, `VentaMostradorIntegrationTest`, `mostrador-utils.test.ts`, CP-E2E-10/11 |
| CP-17 | Gustos | Registrar u omitir gustos después de la venta, una sola vez | Integ + Front | `GustosMostradorIntegrationTest`, `gustos-utils.test.ts` |
| CP-18 | Caja | Un solo turno abierto; esperado = fondo + efectivo − retiros; diferencia exige notas | Integ + Front + E2E | `TurnoCajaIntegrationTest`, `caja-utils.test.ts`, CP-E2E-12 |
| CP-19 | Avisos al staff | Pantalla (SSE) y Telegram: un aviso por pedido, escalamiento, Tomar desde Telegram | Unit + Integ | `NotificacionServiceTest`, `AvisosIntegrationTest`, `Telegram*Test`, `avisos-utils.test.ts` |
| CP-20 | Avisos al cliente | Email, push y WhatsApp: qué se avisa, un solo mail por "aceptado", canal caído no frena | Unit + Integ | `AvisoClienteServiceTest`, `AvisosClienteIntegrationTest`, `EmailNotificadorTest`, `EmailPlantillaTest`, `WebPushTest`, `WhatsAppNotificadorTest`, `TelefonoWhatsappTest`, `avisos-cliente.test.ts` |
| CP-21 | Facturación | Decidir facturar: solo pagados; `PENDIENTE → SOLICITADA / SIN_FACTURA`; no vuelve atrás | Integ + Front + E2E | `FacturacionIntegrationTest`, `facturacion-utils.test.ts`, CP-E2E-11 |
| CP-22 | Facturación | Emisión ARCA: número reservado, consulta ante respuesta incierta, sin duplicados ni saltos, nota de crédito al cancelar | Integ | `EmisorComprobantesIntegrationTest`, `ArcaClientesTest` |
| CP-23 | Facturación | Receptor: B a consumidor final, A con CUIT válido, tope para identificarse; IVA incluido | Unit + Front | `ReceptorFacturaTest`, `factura-utils.test.ts` |
| CP-24 | Fichaje | Entrada/salida, una jornada abierta, sin superposiciones, "a revisar" > 14 h, correcciones con motivo | Integ + Front + E2E | `JornadaIntegrationTest`, `jornadas-utils.test.ts`, CP-E2E-13 |
| CP-25 | Clientes | Perfil, direcciones con zona, baja de cuenta | Unit + Ctrl | `ClienteServiceTest`, `ClienteControllerTest`, `DireccionServiceTest`, `DireccionControllerTest` |
| CP-26 | Reportes | Ventas por canal, rankings (solo gustos cargados), dashboard; se cuentan todos los pedidos, con entregados y cancelados aparte; el día va de la apertura al cierre de la caja | Unit + Integ + Front | `ReporteServiceTest`, `ReporteZonaHorariaIntegrationTest`, `fechas.test.ts` |
| CP-27 | Base de datos | Las migraciones corren desde una base vacía y coinciden con las entidades | Integ | `HeladeriaApplicationTests` (Flyway + `ddl-auto: validate`) |
| CP-31 | Seguridad | Sesiones, permisos, límites y datos mal formados: un ataque nunca da un error interno ni un acceso | Integ + Script | `AtaquesIntegrationTest`, `ataques.mjs` |
| CP-30 | Rendimiento | Tiempos de respuesta en carga normal y en hora pico; degradación sin errores al saturarse | Carga + Script | CP-CARGA-01/03/04, `latencia.mjs` |

## 7. Datos de prueba

- **Backend:** `heladeria-api/src/test/resources/test-seed.sql` sobre `heladeria_test`. Cada test de integración
  limpia o crea lo suyo.
- **E2E:** los datos de demo (`db/seed/V1_1__datos_demo.sql` y `V8_1__stock_sabores_demo.sql`): `admin@heladeria.com` /
  `admin123`, `cliente@test.com` / `password123`, Pote 1/2 Kg (2 sabores), Palito de Crema ($800), sabores Chocolate,
  Vainilla y Frutilla. **Si se cambian esos datos, hay que revisar las pruebas E2E.**
- Nunca datos reales de clientes ni la base de producción.

## 8. Verificación manual antes de cada entrega

Lo que una máquina no puede juzgar (papel, sonido, celular, servicios externos). Se hace sobre el entorno de
desarrollo o el de E2E.

| ID | Qué verificar | Cómo | Esperado |
|---|---|---|---|
| M-01 | Transferencia real | Comprar para retirar, transferir al alias del pop up y tocar "Ya transferí" | El alias es el de la heladería, llega el Telegram y la plata entra a la cuenta |
| M-02 | Ticket de 80 mm | Imprimir una venta del mostrador | Entra en el ancho, sin cortes, "no válido como factura" |
| M-03 | Factura impresa (80 mm y A4) | Venta con factura en homologación | CAE, vencimiento, QR legible y "sin validez fiscal" |
| M-04 | Comprobante de cierre de caja | Cerrar un turno e imprimir | Fondo, ventas por medio, retiros y diferencia correctos |
| M-05 | Sonido de pedido nuevo | Pedido online con el backoffice abierto | Pitido cada 15 s hasta que alguien lo toma |
| M-06 | Telegram | Pedido online con el bot configurado | Mensaje al grupo, "Tomar" funciona, "⚠ sin atender" a los 2 min |
| M-07 | Mail al cliente | Pasar un pedido a "En preparación" | Llega un solo mail a Mailpit (`:8025`) |
| M-08 | Push en el celular | Activar avisos en `/orders` y avanzar el pedido | Llega la notificación |
| M-09 | WhatsApp manual | "Avisar por WhatsApp" en el panel del pedido | Abre `wa.me` con el texto del estado |
| M-10 | Atajos del POS | `F1–F8`, `/`, `1–9`, `+`/`−`, `Ctrl+Z`, `Enter`, `Esc`, `F`/`N` | Hacen lo que dice `AGENTS.md` |
| M-11 | Tienda en el celular | Recorrer compra completa en un teléfono | Sin desbordes, botones alcanzables con el pulgar |
| M-12 | Marca y accesibilidad | Revisar colores, tipografías y contraste | Paleta del manual, texto AA, el color nunca solo |
| M-13 | ARCA homologación | Factura B y A, nota de crédito | CAE de homologación, numeración correlativa |
| M-14 | Copia de seguridad | `deploy/backup.sh` y `deploy/restaurar.sh` en una base de prueba | El backup se restaura completo |

## 9. Criterios de entrada y de salida

**Para empezar a probar una entrega:** el backend compila, la web compila (`npm run build`) y las migraciones nuevas
corren sobre una base vacía.

**Para dar una entrega por buena:**

1. `mvn test`: todo en verde.
2. `npm test` y `npm run lint`: todo en verde.
3. `npm run e2e`: los 14 casos en verde sobre un entorno recién levantado.
4. Si la entrega toca pedidos, stock, caja o consultas: `pedidos-concurrentes` y `hora-pico` en verde (sección 5).
5. Antes de publicar una versión: `latencia.mjs` sin acciones lentas y `ataques.mjs` sin fallas.
6. Lista manual (sección 8) revisada para lo que tocó la entrega; M-01 a M-04 siempre antes de producción.
7. Ningún defecto abierto de severidad **crítica** o **alta**.

| Severidad | Ejemplos | ¿Bloquea la entrega? |
|---|---|---|
| Crítica | Cobro mal calculado, stock negativo, factura duplicada, acceso sin permiso | Sí |
| Alta | Un recorrido principal no se puede completar | Sí |
| Media | Funciona con un rodeo, mensaje confuso | No, se agenda |
| Baja | Detalle visual | No |

## 10. Riesgos y pendientes

| Riesgo / hueco | Impacto | Qué hacer |
|---|---|---|
| La integración continua (`.github/workflows/ci.yml`) corre en cada push y pull request a `develop` y `main`, pero no es obligatoria para mezclar | Se puede mezclar a `main` con pruebas en rojo | Exigir los tres trabajos con la protección de rama de GitHub (Settings → Branches) |
| No hay medición de cobertura | No se sabe qué código no prueba nadie | JaCoCo en el backend y `vitest --coverage` en la web |
| Las pantallas React no tienen pruebas de componentes | Un cambio visual rompe una interacción | Las E2E cubren los recorridos críticos; sumar Testing Library si crece el equipo |
| Las E2E dependen de los datos de demo | Cambiar el seed rompe pruebas | Revisar `e2e/` al tocar `db/seed` |
| Mercado Pago (apagado) y ARCA reales no se prueban automáticamente | Un cambio del proveedor pasa desapercibido | M-13, y un pago real antes de encender Mercado Pago, antes de cada salida a producción |
| La carga se midió en una notebook, no en el VPS | El límite real de producción puede ser otro | Repetir CP-CARGA-03/04 en un entorno igual al de producción antes de una campaña |

## 11. Registro de defectos

Cada defecto se anota (issue de GitHub o planilla del equipo) con: **pasos para reproducirlo, resultado esperado,
resultado obtenido, severidad, entorno y captura**. Si lo encontró una prueba E2E, alcanza con adjuntar la traza
(`npm run e2e:report`). Al corregirlo, se agrega la prueba que lo habría detectado.
