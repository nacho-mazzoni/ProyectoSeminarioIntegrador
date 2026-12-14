# AGENTS.md — Proyecto Seminario Integrador (UTN)

## ¿Qué es este proyecto?

Sistema completo de e-commerce para **Rumba Habana**, una heladería artesanal premium.

```
ProyectoSeminarioIntegrador/
├── DER SI.drawio.svg          # Diagrama Entidad-Relación (editar solo en draw.io)
├── docker-compose.yml         # Orquestación: postgres + api + web
├── plan_backoffice_y_marca.md # Plan por fases del rediseño del backoffice y la marca (ejecutado)
├── plan_avisos_pedidos.md     # Plan de avisos de pedidos online: pantalla + Telegram (ejecutado)
├── plan_avisos_cliente.md     # Plan de avisos al cliente: en vivo, email, WhatsApp manual y push (ejecutado)
├── heladeria-api/             # Backend Spring Boot 3 + JWT + PostgreSQL
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/                   # Java 21, Spring Boot, JPA, Security
├── heladeria-web/             # Frontend Next.js 16 (App Router)
│   ├── .dockerignore
│   ├── .env                   # NEXT_PUBLIC_API_URL=http://localhost:8080/api
│   ├── Dockerfile
│   ├── next.config.ts
│   ├── package.json
│   ├── public/assets/         # hero.webp + productos/*.webp
│   ├── public/brand/          # logos, isotipo y poses de Rumbín (generados desde ../Marca)
│   ├── scripts/procesar-marca.mjs  # regenera public/brand, icon.png y brand-assets.generated.ts
│   ├── scripts/generar-vapid.mjs   # npm run vapid: claves de las notificaciones push
│   ├── public/sw.js           # service worker (solo notificaciones push)
│   └── src/
│       ├── app/               # 11 rutas (App Router)
│       ├── components/        # ui/ (shadcn), layout/, productos/, cart/, etc.
│       ├── context/           # auth-context, cart-context
│       ├── hooks/
│       ├── lib/               # types, utils, cart-utils, product-images
│       └── services/          # api.ts (cliente HTTP con JWT Bearer)
└── AGENTS.md
```

---

## Cómo correr

### Opción 1: Docker (producción)
```bash
docker compose up -d --build
# Frontend: http://localhost:3000
# API:      http://localhost:8080
# Mailpit:  http://localhost:8025 (mails de prueba a clientes)
```
Las imágenes son de **producción** (Next.js `standalone` y el `.jar` de Spring Boot), sin montar código desde Windows:
cada cambio de código requiere `docker compose up -d --build <servicio>`. `NEXT_PUBLIC_API_URL` se fija en el build
(`args` del servicio `frontend`). Para desarrollar con recarga en caliente usá la Opción 2.

### Opción 2: Desarrollo (más rápido)
```bash
# Terminal 1 - API
cd heladeria-api
mvn spring-boot:run

# Terminal 2 - Frontend
cd heladeria-web
npm install
npm run dev
```

### Producción (un VPS)
Guía paso a paso: `deploy/README.md`. `docker-compose.prod.yml` (postgres + backend perfil `prod` + frontend +
**Caddy** con HTTPS automático; solo Caddy publica puertos) y un `.env` en el servidor copiado de
`deploy/env.prod.example` (`DOMINIO` arma `NEXT_PUBLIC_API_URL`, CORS, `PUBLIC_WEB_URL` y el webhook de MP).
- Mismo dominio para todo: `https://DOMINIO/api/*` → API, el resto → Next.js.
- `TZ=America/Argentina/Buenos_Aires` en la API: "hoy" (caja, ventas del día, dashboard) usa
  `ZoneId.systemDefault()`; en UTC las ventas después de las 21 h caerían en el día siguiente.
- `server.forward-headers-strategy: native` (perfil `prod`): la IP real del cliente para el límite de login.
- Administradores: **solo** con `deploy/crear-admin.sh` (`AdminInicialRunner`, se activa con
  `ADMIN_INICIAL_EMAIL`, crea el admin y termina; el panel rechaza el rol Administrador). La base de producción
  arranca vacía (sin `db/seed`).
- `deploy/backup.sh` (cron diario, `pg_dump -Fc` verificado, `BACKUP_REMOTO` con rclone), `deploy/restaurar.sh`,
  `deploy/actualizar.sh` (pull + backup + build + up). Los `.sh` van con LF (`.gitattributes`).

---

## Identidad visual — Rumba Habana (Manual de Marca v1.0)

El manual y las imágenes originales viven **fuera del repo**, en `../Marca/` (carpeta hermana de este proyecto).
`npm run brand` (en `heladeria-web/`) los procesa: recorta las poses con fondo transparente, hace las expresiones
circulares, escribe `public/brand/*.webp`, `src/app/icon.png`, `src/app/apple-icon.png` y
`src/lib/brand-assets.generated.ts` (tamaños reales; **no editar a mano**). Necesita `sharp` (devDependency).

| Rol | Color | HEX |
|---|---|---|
| Chocolate (texto, logotipo, botones) | `--chocolate` | #573522 |
| Crema (fondo principal) | `--crema` | #EBDCC2 |
| Crema clara (tarjetas, derivado) | `--crema-claro` | #F6EFE0 |
| Caramelo (acentos, bandas, trama Toldo) | `--caramelo` | #BD8B5A |
| Dorado (ornamentos, "pendiente") | `--dorado` | #D4B77E |
| Pistacho (frescura: "nuevo", "disponible", "cuadra") | `--pistacho` | #C8D48F |
| Terracota (**solo** errores, cancelaciones, borrados y "no cuadra") | `--terracota` | #9C4429 |

- **Texto:** solo chocolate o crema (nunca caramelo/dorado/pistacho como color de párrafo). Todos los pares de texto
  usados cumplen AA (≥ 4,5:1). El terracota se oscureció de #A3492F a #9C4429 para llegar a 4,5:1 sobre la crema.
- **Tipografías:** Playfair Display (títulos de la tienda), **DM Sans** (texto y toda la UI del backoffice),
  **Yellowtail** (`font-script`, solo logotipo y énfasis de ≥ 14 pt, nunca párrafos). Cargadas en `layout.tsx`.
- **Rumbín** (la mascota): `components/brand/Rumbin.tsx` (poses y expresiones, no se recolorea ni se estira) y
  `components/brand/Logo.tsx` (horizontal/vertical/isotipo/texto, `sobreOscuro`). Aparece en el hero, estados vacíos
  de la tienda (`EmptyState rumbin="…"`), confirmación de pedido, 404 y login.
- **Trama "Toldo"** (`.toldo`, rayas caramelo/crema): recurso de sección (banda sobre el footer).
- **Estilo:** cálido, premium, minimalista, artesanal. Sin neones, sin degradés ni sombras sobre el logo.

---

## Cambios de la primera sesión (11 jul 2026, histórico)

> Referencia histórica: la paleta y las tipografías de esa sesión fueron reemplazadas por las del Manual de Marca (ver arriba).

### 1. Rebrand completo de "Heladería Rumba" → "Rumba Habana"
- `globals.css`: paleta de colores completa, tipografía, sombras
- `layout.tsx`: Google Fonts (Playfair Display + Montserrat), metadata
- `Navbar.tsx`: nombre, aria-label
- `Footer.tsx`: fondo marrón (#4A2E1F) con texto crema
- `AuthShell.tsx`, `register/page.tsx`, `cart-context.tsx`
- `Hero.tsx`: texto actualizado

### 2. Límite de sabores en producto
- `products/[productId]/page.tsx`: `toggleSabor` valida `maxSabores`, deshabilita botones al llegar al límite, `handleAdd` rechaza si excede o si `requiereSabores` y no hay selección
- `ProductCard.tsx`: quick-add deshabilitado si el producto requiere sabores

### 3. Delivery con dirección inline + verificación de zona
- `checkout/page.tsx`: las direcciones muestran zona + costo de envío, botón "Agregar dirección" con diálogo inline, validación de zona de cobertura (deshabilita confirmar si no hay zona válida)

### 4. Limitación de sabores
- `toggleSabor` en product detail rechaza selección si ya se alcanzó `maxSabores`
- Botones no seleccionados se muestran deshabilitados (`opacity-50 cursor-not-allowed`)
- `handleAdd` valida antes de agregar al carrito

### 5. Infraestructura
- Se creó `.env` con `NEXT_PUBLIC_API_URL`
- Se detuvo el container Docker `web` para usar `npm run dev`

---

## Rendimiento y diseño (rediseño del frontend)

- **Velocidad:** `services/api.ts` aplica timeout de 15 s a todo `fetch` (`http()`); `QueryClient` con `staleTime` de 5 min y sin refetch al enfocar la ventana (el mostrador sí refresca stock cada 30 s). Imágenes en WebP (`public/assets/**/*.webp`, ~100 KB c/u). `loading.tsx` en las rutas principales. Prefetch del detalle al pasar el mouse por `ProductCard`. Optimistic updates en disponibilidad de productos y activación de usuarios. `Button` acepta `loading` (spinner + deshabilitado).
- **Auth:** si hay token y usuario en `localStorage`, `isReady` es `true` de inmediato y el token se verifica en segundo plano (evita la cascada `/auth/me` → consultas).
- **Sistema de diseño** (`globals.css`): escala `text-display` > `text-headline` > `text-title`, `eyebrow` (+ `eyebrow-rule`), ritmo vertical `section`, animaciones `animate-fade-up` (+ `stagger` con `--delay`), `animate-fade-in`, `animate-pop`, y tokens de movimiento (`--ease-out-expo`, `--duration-*`). Todo respeta `prefers-reduced-motion`. Usar estas clases en vez de tamaños sueltos.
- **Mostrador:** `/` enfoca el buscador, `Enter` dentro del buscador agrega el primer resultado, `Enter` cobra, `Esc` cancela la venta.

---

## Backoffice "modo operativo"

- `app/admin/layout.tsx` pone `data-surface="backoffice"` en `<body>`: radios compactos, DM Sans en todo, sin animaciones
  de entrada y números tabulares (`[data-surface="backoffice"]` en `globals.css`). Hay que usarlo también en diálogos
  y paneles, que se montan fuera del layout, por eso va en el `body`.
- Admin: barra lateral colapsable (240/64 px, estado en `localStorage`), cabecera compacta y paleta de comandos
  (`Ctrl/⌘ K`: navega y busca pedidos → `/admin/pedidos?q=`). Cajero: `CajeroBar` sin barra lateral.
  Los enlaces por rol salen de `components/admin/nav.ts`.
- Componentes comunes: `admin/DataTable` (búsqueda, orden, paginación, encabezado fijo), `admin/EditableMonto`
  (precio editable en la fila: clic, Enter guarda, Esc cancela), `shared/StatusBadge` (tonos `ok/pendiente/curso/error/
  neutro` con la paleta de marca; el color nunca va solo, siempre con texto).
- Seguridad: las rutas se protegen en `SecurityConfig` (los `@PreAuthorize` de los controladores **no** están
  activos porque no hay `@EnableMethodSecurity`: no confiar en ellos).

---

## Venta en mostrador (fase 1)

- `pedido.canal` = `ONLINE` | `MOSTRADOR`; `pedido.id_cliente` es NULL en ventas a consumidor final; `pedido.id_vendedor` = quién cobró (V7).
- `pago.monto_recibido` guarda lo entregado en efectivo; el vuelto se calcula (`monto_recibido - monto`).
- Medios de pago: `efectivo`, `mercado_pago` (solo online), `debito`, `credito`, `transferencia` (mostrador; débito/crédito se cobran en el posnet).
- **Sin gustos en el mostrador:** el cajero solo indica el producto y, en cucuruchos/vasitos, la cantidad de **bochas**
  (`detalle_pedido.cantidad_bochas`, V9; el precio sale de las bochas). Mandar `idsSabor` desde el mostrador se rechaza.
  Los gustos se cargan **después** (ver "Gustos del mostrador").
- `ArmadoPedido` concentra las reglas de armado (detalles, precios, sabores/bochas, stock) para ambos canales: no duplicarlas.
- `POST /api/mostrador/ventas` (CAJERO, ADMINISTRADOR): la venta nace `ENTREGADO` con pago `aprobado` y **exige un turno de caja abierto** (queda en `pedido.id_turno`). `GET /api/mostrador/ventas/resumen?fecha=&idTurno=` alimenta `/admin/caja`.
- Reportes y dashboard aceptan `?canal=ONLINE|MOSTRADOR` (sin parámetro = todos).
- El cajero entra a `/admin/mostrador` al iniciar sesión (`staffHome()` en `lib/utils.ts`).
- POS (`/admin/mostrador`): sin scroll de página; categorías con `F1–F8`, `/` busca, `1–9` cantidad de la última línea, `+`/`−`, `Backspace` quita, `Ctrl+Z` deshace, `Enter` cobra, `Esc` cancela; en el cobro `F1–F4` eligen el medio. Si no hay turno abierto muestra la apertura de caja.
- Fuera de esta fase: cobro con QR de Mercado Pago en el mostrador.

---

## Stock de sabores (fase 3)

- `sabor.stock_gramos` reemplaza a `stock_baldes`; `gramos_por_balde` (5000 por defecto) reemplaza a `cap_balde`; `stock_minimo_gramos` dispara la alerta del dashboard (`saboresBajoMinimo` en `/admin/dashboard/stats`).
- `producto.gramos_por_unidad` (potes, se reparte entre los sabores elegidos) o `gramos_por_bocha` (cucuruchos/vasitos), nunca ambos. Palitos y postres: ambos NULL, solo usan `stock_envases`. Un producto con `max_bochas` exige `gramos_por_bocha`.
- `StockService` es el único que mueve stock de ventas: descuento atómico y un `movimiento_stock` por producto y por sabor (`VENTA`, cantidad negativa). `reponerPedido` repone exactamente lo que dicen esos movimientos y es idempotente (`CANCELACION`).
- Al llegar a 0 el sabor queda `disponible=false` con `agotado_auto=true` (misma sentencia SQL que el descuento). Producción o cancelación lo reactivan **solo si `agotado_auto`**; uno apagado a mano sigue apagado.
- El stock de un sabor solo cambia por movimientos: `POST /api/admin/sabores/{id}/produccion` (baldes con decimales), `.../ajustes` (AJUSTE con signo / MERMA, motivo obligatorio) y `GET .../movimientos`. El PUT de sabores ya no recibe stock.
- Pedidos anteriores a V8 (sin movimientos `VENTA`) solo reponen envases al cancelarse.
- `stock_baldes` y `cap_balde` se eliminaron en **V11**.
- Datos de demo: `db/seed/V8_1__stock_sabores_demo.sql` (gramos de los potes, mínimos, cucurucho y vasito).
- **Producción:** tras migrar, cargar `gramos_por_unidad` en los potes existentes (queda NULL y hasta entonces no descuentan sabores).

---

## Gustos del mostrador (fase 1B)

- `detalle_pedido.gustos_estado`: `NO_APLICA` | `PENDIENTE` | `REGISTRADO` | `OMITIDO` (V10). Una línea del mostrador nace
  `PENDIENTE` si el producto consume sabores; el stock de sabores **no se descuenta en la venta**.
- `GET /api/mostrador/gustos-pendientes`, `POST /api/mostrador/detalles/{id}/gustos` (`[{idSabor, bochas}]`) y
  `POST .../omitir-gustos` (motivo obligatorio, no mueve stock). Registrar es atómico e idempotente (UPDATE condicional
  `cerrarGustos`) y descuenta con `StockService.descontarGustos` (movimiento `VENTA`, motivo "Gustos del mostrador").
- Cancelar un pedido repone exactamente lo registrado y omite los pendientes (`StockService.reponerPedido`).
- UI: botón **Gustos** del POS (`GustosSheet`) con contador; aviso discreto en el cobro y el cierre si hay pendientes viejos.
- Los rankings de sabores solo cuentan gustos ya cargados (`detalle_pedido_sabor.bochas`).

---

## Turnos de caja y arqueo (fase 5B)

- Tablas `turno_caja` y `retiro_caja` (V12). **Un solo turno abierto** (índice único parcial). Las ventas del mostrador se
  guardan con `pedido.id_turno`; la venta toma el turno con un lock `FOR SHARE` y el cierre con `FOR UPDATE`, así una venta
  no cae en un turno ya contado.
- Esperado = `fondo_inicial + ventas en efectivo del turno − retiros`. Débito, crédito y transferencia se informan aparte.
  Si `diferencia ≠ 0` las notas son obligatorias (también lo exige un CHECK de la base).
- Endpoints (`/api/caja`): `GET turno-actual` (204 si está cerrada), `POST turnos {fondoInicial}`,
  `POST turno-actual/retiros {monto, motivo}`, `POST turno-actual/cierre {efectivoContado, notas}`; solo ADMINISTRADOR:
  `GET turnos?desde&hasta` y `GET turnos/{id}`.
- **Los importes los tipea siempre la persona**: el campo de apertura/cierre arranca vacío; el último fondo es solo un
  atajo "Usar $X" que hay que tocar (`localStorage`, nunca autocompleta; el servidor tampoco deduce nada).
- UI en `/admin/caja`: efectivo esperado, totales por medio, retiros, cierre con contador (importe directo o por billete),
  diferencia en pistacho (cuadra) / terracota (no cuadra), comprobante 80 mm (`ComprobanteCierre`) e historial del admin.

---

## Pedidos online

- `/admin/pedidos`: vista **Cola** (columnas Por cobrar → Pagados → En preparación → Listos/en camino → Entregados hoy,
  botón de avance en la tarjeta, refresco cada 30 s, sonido opcional de pedido nuevo) y vista **Lista** (todos los canales,
  con búsqueda y `?q=`). El detalle se abre en un panel lateral (`PedidoPanel`) con avance, confirmar pago y cancelar con motivo.
- Las transiciones válidas son las del servidor (`AdminService.validarTransicion`); `lib/pedidos-utils.ts` las replica.

---

## Avisos de pedidos (pantalla + Telegram)

- **Cuándo avisa:** pedido online en efectivo al crearse; Mercado Pago recién cuando se aprueba el pago (uno que nunca
  se paga no avisa). El mostrador nunca avisa. Reglas en `AvisoPedidoService.esPedidoNuevo/esPendiente`
  (`lib/pedidos-utils.ts → puedeTomar` las replica). Pedidos de más de 12 h no suenan (`app.avisos.ventana-horas`).
- **Todo cambio de estado pasa por `EstadoPedidoRegistro`** (escribe `historial_estado` y publica
  `PedidoEstadoCambiadoEvent`): no crear `HistorialEstado` a mano. `AvisosListener` escucha `AFTER_COMMIT` y delega a un
  pool propio (mismo efecto que `@Async`, sin `@EnableAsync` ni un bean `Executor` que apagaría el de Spring Boot).
- **`NotificacionService`** es el único que reparte a los canales (`CanalAviso`: `PantallaNotificador` por SSE,
  `TelegramNotificador`; WhatsApp a futuro). Cada aviso se reserva en `notificacion_enviada` (V13, única por
  `id_pedido, canal, tipo` con tipo `NUEVO | ESCALADO | CERRADO`) antes de mandarse: un webhook repetido no avisa dos veces.
  Un canal que falla queda `FALLIDO` y nunca afecta al pedido.
- **SSE** `GET /api/notificaciones/stream` (ADMINISTRADOR, CAJERO): eventos `conectado`, `pedido-nuevo`, `pedido-estado`,
  `pedido-tomado`, `aviso-cerrado` y latido cada 20 s. El front lo lee con `fetch` (`escucharAvisos` en `services/api.ts`,
  fuera del timeout de 15 s) y al (re)conectar vuelve a pedir `GET /api/notificaciones/pendientes`; además consulta cada
  30 s como respaldo. Los emisores viven en memoria (`SseHub`): alcanza con una sola instancia de la API.
  El despacho `ASYNC` está permitido en `SecurityConfig` (el pedido original ya se autorizó).
- **Tomar:** `POST /api/admin/pedidos/{id}/tomar` guarda `pedido.id_tomado_por/tomado_en` (V13, UPDATE condicional: gana
  uno solo; otro recibe "Ya lo tomó X"). Un pedido `PAGADO` pasa a `EN_PREPARACION` con el operador en el historial; uno en
  efectivo sigue "por cobrar". Apaga el aviso en todas las pantallas y edita el mensaje de Telegram ("✅ Tomado por …").
- **UI:** `AvisosProvider` + `AvisoPedidos` en `app/admin/layout.tsx`: banda fija (dorado/caramelo, con texto) con
  **Ver** (abre `PedidoPanel`) y **Tomar**, pitido cada 15 s hasta que alguien lo toma (`lib/sonido.ts`, se desbloquea con
  el primer clic o tecla; interruptor en la banda y en `/admin/pedidos`, clave `rumba-habana-sonido-pedidos`), contador
  en "Pedidos" y en el título ("(2) Rumba Habana"). La banda no toma el foco ni escucha teclas, y publica su alto en
  `--alto-aviso` para que el POS siga sin scroll.
- **Telegram** (`notificacion/telegram/`, `RestClient`, sin dependencias): mensaje al grupo con número, retiro o delivery
  (zona y dirección), ítems con sabores y adicionales, total, medio de pago, hora y link opcional (`PUBLIC_WEB_URL`).
  Reintentos 1 s → 2 s → 4 s ante red/429/5xx; el token nunca se loguea. Si en 2 min nadie lo tomó, el bot responde
  "⚠ Pedido #123 sin atender" (`TelegramEscalamientoJob`). Botón **Tomar** por *long polling* (`TelegramPolling`,
  `getUpdates`): solo desde `TELEGRAM_CHAT_ID` y de usuarios vinculados en `TELEGRAM_USUARIOS`
  (`idTelegram:email` de staff activo; a quien no está vinculado el bot le muestra su id).
- **Variables de entorno** (en `.env`/`docker-compose`, nunca en el repo): `TELEGRAM_BOT_TOKEN`, `TELEGRAM_CHAT_ID`,
  `TELEGRAM_USUARIOS` (opcional: vacío = Telegram solo avisa), `PUBLIC_WEB_URL` (opcional). Sin token o chat el canal no
  hace nada. Puesta en marcha: bot con @BotFather, grupo "Rumba – Pedidos" con el bot y los celulares, `chat_id` del grupo
  y, en Android, sonido propio y prioridad alta para el grupo.

---

## Avisos al cliente (en vivo, email, WhatsApp, push)

Plan: `plan_avisos_cliente.md`. Nada tiene costo salvo el WhatsApp automático, que es opcional y viene apagado.

- **"Aceptado"** = lo tomaron (`/tomar`, panel o Telegram) o pasó a `EN_PREPARACION`, lo primero que pase.
  `PedidoResponse.aceptadoEn` lo calcula; al cliente se le ocultan `tomadoPor`/`tomadoEn`/`vendedor` (`paraCliente()`).
- **Qué se avisa:** `ACEPTADO`, `LISTO` (retiro), `EN_CAMINO` (delivery) y `CANCELADO` (con motivo; no si canceló el
  propio cliente). Ni el pedido recibido ni el entregado. El mostrador nunca avisa.
- **`AvisoClienteService`** (lo llama `AvisosListener` en su pool, después del commit) reparte a los `CanalCliente`:
  `EmailNotificador`, `PushNotificador`, `WhatsAppNotificador`. Cada aviso se reserva en `notificacion_enviada`
  (`id_pedido, canal, tipo`): tomar + pasar a preparación = **un solo** mail. Un canal que falla queda `FALLIDO`.
- **En vivo:** `GET /api/pedidos/stream` (SSE, solo el cliente dueño; `SseHub` agrupa por cliente) con
  `pedido-estado {idPedido, estado, tipo}`. `/orders` lo escucha (`useMisPedidosEnVivo`), muestra la línea de tiempo
  (`OrderTimeline`) y la tarjeta "¿Cómo te avisamos?"; además consulta cada 30 s mientras haya un pedido en curso.
- **Email:** `spring-boot-starter-mail`. Sin `MAIL_HOST` no hace nada. En Docker va a **Mailpit**
  (`http://localhost:8025`, no sale nada). Producción: Gmail con contraseña de aplicación (ver `.env.example`). El
  cliente lo apaga en `/account` (`cliente.acepta_avisos_email`).
- **WhatsApp del cliente:** `cliente.telefono_whatsapp` (E.164) lo normaliza `TelefonoWhatsapp` desde registro,
  `/account` y checkout (se pide ahí si no lo tiene). Números ilegibles se rechazan.
- **WhatsApp manual (gratis):** en `PedidoPanel` y `/admin/pedidos/[id]`, sección "Avisos al cliente": lista lo que
  salió y el botón "Avisar por WhatsApp" abre `wa.me` con el texto según el estado y registra
  `POST /api/admin/pedidos/{id}/avisos/whatsapp {tipo}` (canal `WHATSAPP_MANUAL`, con el operador).
  `GET /api/admin/pedidos/{id}/avisos` devuelve el WhatsApp del cliente y los avisos.
- **Push:** claves `VAPID_PUBLIC_KEY`/`VAPID_PRIVATE_KEY` (`npm run vapid`); el cliente lo activa desde `/orders`
  (`public/sw.js`). Solo funciona con HTTPS o `http://localhost`. `POST /api/clientes/push-suscripciones` y `…/baja`;
  solo se aceptan endpoints de FCM, Mozilla, Apple y Windows. Una suscripción vencida (404/410) se borra.
- **WhatsApp automático (opcional):** Cloud API de Meta con `WHATSAPP_TOKEN` y `WHATSAPP_PHONE_NUMBER_ID` y
  plantillas aprobadas; solo a clientes con `acepta_whatsapp`. `WHATSAPP_NUMERO_LOCAL` muestra el botón "Seguí tu
  pedido por WhatsApp" en `/orders` (gratis, con o sin Cloud API).
- `GET /api/avisos/config` (público): `pushClavePublica`, `whatsappLocal`, `whatsappAutomatico`.
- **Variables** (en `.env`, nunca en el repo): `MAIL_*`, `VAPID_*`, `WHATSAPP_*`.

---

## Base de datos (Flyway)

- El esquema vive en `heladeria-api/src/main/resources/db/migration/` y lo aplica Flyway al arrancar la API.
- Migraciones: V1 esquema · V2 roles · V3 triggers · V4 estado/disponibilidad · V5 seguimiento de pago · V6 operador/historial · V7 venta mostrador · V8 stock de sabores · **V9 bochas** · **V10 gustos posventa** · **V11 baja de `stock_baldes`/`cap_balde`** · **V12 turnos de caja** · **V13 avisos de pedidos** · **V14 avisos al cliente**.
- Datos de demo: `db/seed/V1_1__datos_demo.sql`, solo en perfiles `local` y `docker`.
- **Nunca editar una migración aplicada**: cada cambio es un `V<n>__descripcion.sql` nuevo.
  Única excepción (14 dic 2026, aprobada): a V1 se le quitó `detalle_pedido.cantidad_bochas` (la agrega V9); con ella
  una base vacía no migraba. Desarrollo arranca en 1.1 (no aplica V1) y `heladeria_test` se recreó.
- Hibernate usa `ddl-auto: validate` (si entidad y tabla no coinciden, la API no arranca).
- Bases previas a Flyway se registran como versión 1.1 (`baseline-on-migrate`) sin tocar datos.
- Tests: base vacía `heladeria_test`; Flyway crea el esquema y `test-seed.sql` carga los datos.

---

## Decisiones técnicas clave

- **API base:** `http://localhost:8080/api` (configurable via `NEXT_PUBLIC_API_URL`)
- **Auth:** JWT en localStorage, validado con `GET /auth/me`
- **Cart:** persistido en localStorage bajo key `rumba-habana-cart`
- **Precios:** formateados en ARS con `formatPrice()` en `cart-utils.ts`
- **Imágenes de productos:** mapeo por keywords en `product-images.ts`
- **Componentes UI:** shadcn/ui (46 componentes copiados a `components/ui/`)
- **Estado:** TanStack Query (React Query) para datos del servidor
- **i18n:** solo español (Argentina)

---

## Assets visuales

Resueltos con el Manual de Marca: logos, isotipo, favicon (`src/app/icon.png`), Rumbín y expresiones salen de
`../Marca/` vía `npm run brand`. Siguen pendientes las fotos propias de producto (`public/assets/productos/*.webp`).

---

## Rutas del frontend

| Ruta | Página |
|---|---|
| `/` | Home (Hero, categorías, destacados) |
| `/catalog` | Catálogo con búsqueda y filtros |
| `/products/[productId]` | Detalle de producto (sabores, adicionales) |
| `/cart` | Carrito de compras |
| `/checkout` | Checkout (entrega, dirección, pago) |
| `/login` | Inicio de sesión |
| `/register` | Registro |
| `/account` | Perfil + edición de datos, cambio de contraseña, eliminar cuenta |
| `/addresses` | CRUD de direcciones |
| `/orders` | Historial de pedidos con cancelación y detalle |
| `/admin` | Dashboard (filtro por canal: online / mostrador) |
| `/admin/mostrador` | Venta en mostrador (POS): ticket, cobro, vuelto, ticket 80 mm |
| `/admin/caja` | Turno de caja: apertura, efectivo esperado, retiros, cierre con arqueo e historial (admin) |
| `/admin/productos` | CRUD de productos |
| `/admin/productos/new` | Crear producto |
| `/admin/productos/[id]/edit` | Editar producto |
| `/admin/pedidos` | Cola de pedidos online (kanban) y lista con búsqueda |
| `/admin/pedidos/[id]` | Detalle y cambio de estado |
| `/admin/sabores` | CRUD de sabores |
| `/admin/adicionales` | CRUD de adicionales |
| `/admin/categorias` | CRUD de categorías |
| `/admin/zonas` | CRUD de zonas de envío |
| `/admin/usuarios` | Gestión de usuarios |

---

## Reglas para opencode

- **No editar** `DER SI.drawio.svg` con editor de texto
- **Idioma:** español para textos de UI, inglés para código
- **Estilo:** Tailwind CSS v4 con `@theme inline`, componentes shadcn/ui
- **Colores:** usar siempre variables CSS (`var(--color-primary)`, `bg-card`, `text-muted-foreground`, `bg-pistacho`, etc.)
- **No forzar Docker** para frontend en desarrollo — `npm run dev` es más rápido
- **Paleta Rumba Habana** (ver arriba) estrictamente: sin azules, sin neones; el verde y el rojo solo como pistacho y terracota
- **Tipografía:** Playfair Display para títulos de la tienda; DM Sans para el cuerpo y todo el backoffice; Yellowtail solo para logotipo/énfasis
- **Backoffice:** densidad y velocidad por sobre lo decorativo (tablas, atajos de teclado, un clic para lo habitual)
- **Tienda:** voseo ("Armá tu pote"), frases cortas y el sabor como protagonista
