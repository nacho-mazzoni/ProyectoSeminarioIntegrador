# AGENTS.md — Proyecto Seminario Integrador (UTN)

## ¿Qué es este proyecto?

Sistema completo de e-commerce para **Rumba Habana**, una heladería artesanal premium: tienda online, backoffice,
mostrador (POS), caja, facturación ARCA y fichaje. `heladeria-api/` (Spring Boot 3, Java 21, PostgreSQL, Flyway) y
`heladeria-web/` (Next.js 16, App Router, shadcn/ui, TanStack Query).

- `DER SI.drawio.svg`: diagrama entidad-relación, **editar solo en draw.io**.
- `secretos/arca/`: certificado y clave de ARCA, fuera del repo (montado en `/arca`).
- `heladeria-web/public/brand/`, `src/app/icon.png` y `src/lib/brand-assets.generated.ts` los genera `npm run brand`.
- Guía de uso no técnica: `docs/guia-de-uso.md`. Auditoría de la versión 1.0: `docs/auditoria-release-1.0.md`.
- Planes por fase en `plan_*.md` (el de pruebas: `plan_pruebas.md`); detalle por módulo en `docs/agentes/`
  (ver "Reglas por módulo").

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
- Fechas y horas en zona de Buenos Aires: `HeladeriaApplication` fija esa zona aunque el servidor esté en UTC, los
  reportes la llevan escrita en el SQL (`ZonaHoraria`) y el panel la usa en `lib/fechas.ts`. Los contenedores
  llevan además `TZ=America/Argentina/Buenos_Aires`.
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
- **Vitrina del inicio:** los 14 sabores disponibles más pedidos (`GET /api/sabores/mas-pedidos`), 2 filas de 7 en escritorio; sin ventas van por nombre.
- **Colores de sabores** (`sabor.color` elegido en el panel o, si es NULL, `--sabor-*` por nombre en `lib/sabor-color.ts`): solo para representar un sabor (vitrina, `/sabores`, tarjetas), nunca en la interfaz.
- **Nombres de categorías en la tienda:** `lib/tipos-helado.ts` las renombra y agrupa (Individuales / Para compartir) solo en el front; el panel y la base conservan los originales. Se reconocen por palabras del nombre.
- **Sabores** (`/sabores`): mosaico continuo desde 768 px (`SaboresMosaico`) y lista de nombres por categoría en el celular (`SaboresLista`). Las imágenes son texturas generadas con `npm run sabores` y se registran en `lib/sabor-images.ts` (ahí se cambian por fotos reales); un sabor sin imagen usa la textura neutra teñida con su color. Desde el panel se elige color y agregados (vetas, fruta, chips); si hay algo elegido, manda sobre el nombre y la imagen (`SaborFondo`).
- **Trama "Toldo"** (`.toldo`, rayas caramelo/crema): recurso de sección (banda sobre el footer).
- **Estilo:** cálido, premium, minimalista, artesanal. Sin neones, sin degradés ni sombras sobre el logo.
- Faltan las fotos propias de producto (`public/assets/productos/*.webp`).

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
- **Pantallas:** el personal usa tablet y los clientes, celular. Los controles de `components/ui` crecen a 40–44 px con
  `pointer-coarse:` (no fijar alturas menores a mano) y los `<kbd>` se ocultan al tacto. En el celular `DataTable`
  muestra cada fila como tarjeta: la primera columna es el título. Lo cuida `e2e/responsive.spec.ts`.
- Seguridad: las rutas se protegen en `SecurityConfig` (los `@PreAuthorize` de los controladores **no** están
  activos porque no hay `@EnableMethodSecurity`: no confiar en ellos).

---

## Reglas por módulo

El detalle de cada módulo vive aparte: **leé su archivo antes de tocar ese módulo**. Lo de abajo vale siempre.

| Módulo | Archivo |
|---|---|
| Venta en mostrador (POS), stock de sabores, gustos posventa, turnos de caja y arqueo | `docs/agentes/mostrador-caja-stock.md` |
| Pedidos online, avisos al staff (pantalla + Telegram) y al cliente (en vivo, email, push, WhatsApp) | `docs/agentes/pedidos-avisos.md` |
| Facturación electrónica ARCA, pagos online (Mercado Pago), fichaje del personal | `docs/agentes/facturacion-pagos-fichaje.md` |

- `ArmadoPedido` concentra las reglas de armado (detalles, precios, sabores/bochas, stock) de ambos canales: no duplicarlas.
- **La tienda online abre y cierra con la caja** (`TiendaOnlineService`, lo dispara `TurnoCajaService`); durante el turno
  se puede pausar a mano. Cerrada, `PedidoService.crear` rechaza pedidos web. Toda prueba o script que compre en la web
  necesita la caja abierta.
- **Reportes:** se cuentan todos los pedidos realizados (por fecha del pedido), separados en entregados y cancelados;
  la plata cuenta solo lo entregado, por fecha de entrega.
- **El día va de la apertura al cierre de la caja** (`DiaDeCaja`), aunque pase la medianoche, y lleva la fecha en que abrió;
  varios turnos abiertos en una misma fecha son un solo día. Nunca cortar por fecha calendario.
- **Un pago rechazado no cancela el pedido:** sigue `PENDIENTE` con el stock reservado hasta que paga, el cajero confirma
  una transferencia o vence solo.
- `Producto` y `Sabor` llevan `@DynamicUpdate`: sin eso, editar un nombre pisa el stock que acaba de bajar una venta.
- Editar un producto solo toca el stock si se manda `stockEnvases` con `stockEnvasesAnterior` (el que veía la persona); si
  cambió entremedio, no se guarda nada y se avisa.
- `StockService` es el único que mueve stock; el stock de un sabor solo cambia por movimientos.
- **Una transferencia web nunca se cancela ni se confirma sola:** el cliente avisa con "Ya transferí", el sistema insiste y decide
  una persona mirando la cuenta.
- **Todo cambio de estado de un pedido pasa por `EstadoPedidoRegistro`**: no crear `HistorialEstado` a mano.
- `NotificacionService` (staff) y `AvisoClienteService` (cliente) son los únicos que reparten avisos; un canal que
  falla nunca afecta al pedido.
- **`heladeria-mcp/` (servidor MCP) es un experimento local y nunca se despliega:** habla por `stdio`, solo acepta una
  API de `localhost` y solo escribe en el entorno E2E. No sumarlo a ningún compose ni a `deploy/`. Entra por la API
  REST, nunca directo a la base, y no devuelve datos personales. Detalle: `heladeria-mcp/README.md`.
- Las reglas del servidor mandan (`AdminService.validarTransicion`, facturación, caja); los `lib/*-utils.ts` del front
  las replican: si cambia una, cambian las dos.
- **Los importes de caja los tipea siempre la persona:** nada se autocompleta, ni en el front ni en el servidor.
- **Nada se factura solo:** facturar o no lo decide siempre una persona; una factura pedida no vuelve atrás.
- La web cobra con **Mercado Pago o transferencia** (esta la confirma una persona, con la caja abierta); el mostrador, con efectivo, débito, crédito y transferencia.
- Tokens, claves y certificados (`MP_*`, `TELEGRAM_*`, `MAIL_*`, `VAPID_*`, `WHATSAPP_*`, `ARCA_*`) van en `.env`,
  nunca en el repo ni en los logs.

---

## Velocidad y seguridad (reglas de la auditoría 1.0)

- **Toda acción responde en menos de 500 ms** con un volumen de temporada: `pruebas-carga/latencia.mjs`.
- **Listas de pedidos:** `PedidoService.buildResponses(lista)`, nunca `buildResponse` en un bucle (una consulta por fila).
- **Nada externo dentro de una transacción nueva:** el webhook consulta a Mercado Pago antes de abrirla
  (`PagoService.procesarNotificacionMP` → `aplicarPagoMP`). Crear un pedido todavía llama a Mercado Pago adentro, con
  tiempo máximo (`MPConfig`).
- **Sesiones:** el token lleva `usuario.version_sesion`; cambiar la contraseña la sube y cierra las demás sesiones.
- **Límites:** login 5 por cuenta y 30 por IP por minuto, 20 cuentas nuevas por IP por minuto (`LoginRateLimiter`),
  5 pedidos web sin pagar por cliente (`app.pedidos.max-sin-pagar`), 100 líneas y 1.000 unidades por pedido
  (`ArmadoPedido`), 10 avisos en vivo por cliente (`SseHub`).
- **Todo DTO nuevo** lleva `@Size`/`@Max` acordes a la columna. Un pedido mal formado responde 4xx, nunca 500
  (`GlobalExceptionHandler`), y sin detalles internos.
- **El panel no da el rol Administrador**, ni al crear ni al editar.
- **CSP** en `next.config.ts` (solo en producción): si la web tiene que conectarse a otro dominio, se agrega ahí.

---

## Pruebas

Plan completo: `plan_pruebas.md` (niveles, casos por módulo con su prueba, verificación manual y criterios de entrega).

- Backend: `mvn test` (JUnit, Mockito, MockMvc, `@DataJpaTest` e integración contra `heladeria_test`).
- Frontend: `npm test` (Vitest, solo `src/lib/*.test.ts`; excluye `e2e/`).
- **E2E (Playwright, `heladeria-web/e2e/`):** `npm run e2e:stack` (levanta `docker-compose.e2e.yml`, proyecto
  `rumba-e2e`, base nueva con los datos de demo), `npm run e2e`, `npm run e2e:report`, `npm run e2e:down`.
  Nunca contra producción: venden y abren/cierran la caja.
- **Mercado Pago simulado** en el perfil `e2e` (`MercadoPagoGatewaySimulado`, nunca junto con `prod`): el link de pago
  vuelve a `/orders?pago-simulado=<pedido>` y la prueba llama al webhook real con el id de pago `N` (aprobado) o `-N`
  (rechazado).
- **UAT (`uat/README.md`):** `node uat/uat.mjs levantar|cargar|guardar|volver|bajar` (`docker-compose.uat.yml`, proyecto
  `rumba-uat`, tienda en `:3200`): base propia que persiste, sin `db/seed`, con el catálogo real cargado por la API desde
  `uat/datos/*.csv` (fuera del repo). Pago simulado a mano (perfil `e2e`). Guion: `uat/guion.md`. Si cambian las
  validaciones de `ProductoService`, revisar `uat/planillas.mjs` (`node --test uat/planillas.test.mjs`).
- Las E2E usan los datos de demo (`admin@heladeria.com`, `cliente@test.com`, Pote 1/2 Kg, Palito de Crema,
  Chocolate/Vainilla/Frutilla): si cambia `db/seed`, revisar `e2e/`. Las sesiones quedan en `e2e/.auth/` (fuera del repo).
- Selectores por rol y texto visible (`getByRole`/`getByLabel`): cambiar un texto de botón puede romper una E2E.
- **Carga y estrés (k6, `pruebas-carga/`):** `./pruebas-carga/correr.sh catalogo|pedidos-concurrentes|hora-pico|estres`
  con el entorno E2E levantado. k6 corre en Docker dentro de la red `rumba-e2e_default`; cada escenario repone el
  stock que tocó y cierra la caja si la abrió. Resultados de referencia en `plan_pruebas.md` (sección 5).
- **ACID del stock:** `StockAcidTest` (atomicidad, consistencia, aislamiento, contra `heladeria_test`) y
  `node pruebas-acid/durabilidad.mjs` (mata PostgreSQL en plena venta; crea y borra su propio contenedor).
- **Latencia y ataques** (con el entorno E2E levantado): cargar `pruebas-carga/volumen.sql` (comando en su encabezado),
  `node pruebas-carga/latencia.mjs` y, al final, `node pruebas-seguridad/ataques.mjs` (bloquea la IP por un minuto).
- La API pública responde 404 a un producto sin stock: para leer stock en una prueba, usar `/api/admin/productos`.

---

## Base de datos (Flyway)

- El esquema vive en `heladeria-api/src/main/resources/db/migration/` y lo aplica Flyway al arrancar la API.
- Migraciones: V1 esquema · V2 roles · V3 triggers · V4 estado/disponibilidad · V5 seguimiento de pago · V6 operador/historial · V7 venta mostrador · V8 stock de sabores · **V9 bochas** · **V10 gustos posventa** · **V11 baja de `stock_baldes`/`cap_balde`** · **V12 turnos de caja** · **V13 avisos de pedidos** · **V14 avisos al cliente** · **V15 decisión de facturar** · **V16 comprobantes ARCA** · **V17 jornadas** · **V18 apariencia de sabores** · **V19 índice del último estado y `usuario.version_sesion`** · **V20 tienda online abierta/cerrada** · **V21 stock de envases nunca negativo** · **V22 aviso de transferencia**.
- Datos de demo: `db/seed/` (V1_1, V8_1 y V18_1), solo en perfiles `local`, `docker` y `e2e`.
- **Nunca editar una migración aplicada**: cada cambio es un `V<n>__descripcion.sql` nuevo.
  Única excepción (14 dic 2026, aprobada): a V1 se le quitó `detalle_pedido.cantidad_bochas` (la agrega V9); con ella
  una base vacía no migraba. Desarrollo arranca en 1.1 (no aplica V1) y `heladeria_test` se recreó.
- Hibernate usa `ddl-auto: validate` (si entidad y tabla no coinciden, la API no arranca).
- Bases previas a Flyway se registran como versión 1.1 (`baseline-on-migrate`) sin tocar datos.
- **Los ids cambian entre bases:** en una base nueva el rol 2 es Cajero, no Cliente. Los roles se buscan siempre por nombre.
- Tests: base vacía `heladeria_test`; Flyway crea el esquema y `test-seed.sql` carga los datos.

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
