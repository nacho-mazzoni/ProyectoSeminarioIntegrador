# Rumba Habana — Tienda online, mostrador y gestión

Sistema completo para **Rumba Habana**, una heladería artesanal: tienda online, venta en mostrador, caja, stock de
sabores, avisos de pedidos, facturación electrónica (ARCA) y fichaje del personal. Versión **1.0.0**.

> **Para usarlo solo hace falta Docker** (con Docker Compose). No hay que instalar Java, Node ni PostgreSQL.

| Si buscás… | Está en |
|---|---|
| Cómo se usa, sin tecnicismos (cliente, cajero, administrador) | [`docs/guia-de-uso.md`](docs/guia-de-uso.md) |
| Publicarlo en Internet | [`deploy/README.md`](deploy/README.md) |
| Qué falta configurar antes de publicar | [`pendientes_configuracion.md`](pendientes_configuracion.md) |
| Resultados de velocidad y seguridad de esta versión | [`docs/auditoria-release-1.0.md`](docs/auditoria-release-1.0.md) |
| Plan de pruebas | [`plan_pruebas.md`](plan_pruebas.md) |
| Prueba de aceptación con el catálogo real | [`uat/README.md`](uat/README.md) |
| Quién puede hacer qué | [`docs/matriz-permisos.md`](docs/matriz-permisos.md) |
| Reglas para tocar el código, por módulo | [`AGENTS.md`](AGENTS.md) y [`docs/agentes/`](docs/agentes) |

## Qué hace

| Módulo | Resumen |
|---|---|
| **Tienda** (`/`) | Menú, sabores, armado de potes y cucuruchos, carrito, retiro o envío por zona, promociones |
| **Pagos web** | Transferencia (la confirma una persona, con la caja abierta) o efectivo al recibir, solo en delivery |
| **Seguimiento** (`/orders`) | Estado en vivo y avisos por email, notificación del navegador y WhatsApp |
| **Mostrador** (`/admin/mostrador`) | Venta rápida con teclado: efectivo, débito, crédito y transferencia |
| **Caja** (`/admin/caja`) | Apertura, retiros y cierre con arqueo; un solo turno abierto a la vez |
| **Pedidos** (`/admin/pedidos`) | Cola con sonido hasta que alguien toma el pedido; también por Telegram |
| **Stock** | Envases y gramos por sabor, producción, ajustes y mermas; un sabor agotado se apaga solo |
| **Facturas** (`/admin/facturas`) | Factura A/B y nota de crédito con ARCA, solo cuando una persona lo decide |
| **Personal** (`/admin/personal`) | Horas trabajadas, correcciones con motivo y exportación a CSV |
| **Dashboard** (`/admin`) | Ingresos, pedidos y rankings, por canal |

## Arquitectura

```text
 Navegador ──► Next.js 16 (tienda y panel)
     │
     └──────► Spring Boot 3.5 / Java 21 (API REST + avisos en vivo) ──► PostgreSQL 18
                    │
                    └──► Mercado Pago · ARCA · email · Telegram · push · WhatsApp (todos opcionales)
```

En producción se suma **Caddy** adelante: pone el HTTPS y reparte `/api/*` a la API y el resto a la tienda.

| Capa | Tecnologías |
|---|---|
| Web | Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS 4, shadcn/ui, TanStack Query |
| API | Spring Boot 3.5, Java 21, Spring Security (JWT), Spring Data JPA / Hibernate, Flyway |
| Datos | PostgreSQL 18 |
| Pruebas | JUnit 5, Mockito, Vitest, Playwright, k6 |
| Infraestructura | Docker Compose, Caddy (producción), Mailpit y pgAdmin (desarrollo) |

## Puesta en marcha

```bash
git clone <URL-del-repositorio> rumba && cd rumba
cp .env.example .env       # completar POSTGRES_PASSWORD, PGADMIN_DEFAULT_PASSWORD y JWT_SECRET
docker compose up -d --build
```

La primera vez tarda varios minutos. Después:

| Servicio | Dirección |
|---|---|
| Tienda y panel | <http://localhost:3000> |
| API | <http://localhost:8080/api> |
| Mails de prueba (Mailpit) | <http://localhost:8025> |
| pgAdmin | <http://localhost:5050> (servidor `postgres`, puerto `5432`) |

**Usuarios de demo** (solo en desarrollo; producción arranca vacía):

| Rol | Email | Contraseña |
|---|---|---|
| Administrador | `admin@heladeria.com` | `admin123` |
| Cliente | `cliente@test.com` | `password123` |

El cajero se crea desde **Usuarios**. Los administradores no se crean desde el panel: en producción, con
`deploy/crear-admin.sh`.

### Comandos habituales

```bash
docker compose ps                         # estado
docker compose logs -f backend            # registros
docker compose up -d --build backend      # reconstruir un servicio después de cambiar código
docker compose down                       # apagar (conserva los datos)
docker compose down -v                    # apagar y BORRAR la base
```

### Desarrollo sin Docker

Con Java 21, Maven y Node 22; la base puede seguir en Docker (`docker compose up -d postgres`).

```bash
cd heladeria-api && mvn spring-boot:run                 # API en :8080 (necesita JWT_SECRET)
cd heladeria-web && npm ci && npm run dev               # web en :3000
```

## Variables de entorno

Van en `.env` (fuera del repo). La lista completa y comentada está en [`.env.example`](.env.example) y, para
producción, en [`deploy/env.prod.example`](deploy/env.prod.example). Lo que queda vacío simplemente no se usa.

| Grupo | Variables | Sin configurar |
|---|---|---|
| Base (obligatorias) | `POSTGRES_*`, `PGADMIN_*`, `JWT_SECRET` (`openssl rand -hex 32`) | No arranca |
| Mercado Pago (apagado) | `PAGOS_MERCADO_PAGO_ONLINE`, `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET`, `MP_PREFERENCE_TTL_MINUTES` | No se puede pagar con Mercado Pago |
| Transferencia web | `TRANSFERENCIA_ALIAS` o `_CBU`, `_TITULAR` y `WHATSAPP_NUMERO_LOCAL` | La tienda no la ofrece |
| Avisos al local | `TELEGRAM_*`, `PUBLIC_WEB_URL` | Avisa solo en pantalla |
| Avisos al cliente | `MAIL_*`, `VAPID_*`, `WHATSAPP_*` | Ese canal queda apagado |
| Facturación | `ARCA_*` y los archivos en `secretos/arca/` | Las facturas esperan en "pendiente" |

> Sin la **cuenta de transferencia** y el WhatsApp del local, la web solo vende delivery en efectivo.

## Base de datos

Flyway aplica el esquema al arrancar la API (`heladeria-api/src/main/resources/db/migration/`). Una migración aplicada
**nunca se edita**: cada cambio es un `V<n>__descripcion.sql` nuevo. Los datos de demo (`db/seed/`) solo se cargan en
desarrollo y pruebas. Si las tablas no coinciden con el código, la API no arranca.

| Perfil | Uso |
|---|---|
| `local` | API en la PC, base en `localhost:5432` |
| `docker` | `docker-compose.yml` (desarrollo) |
| `e2e` | Pruebas. Nunca junto con `prod` |
| `prod` | `docker-compose.prod.yml` |

## Pruebas

```bash
cd heladeria-api && mvn test              # servidor (necesita la base vacía heladeria_test)
cd heladeria-web && npm test && npm run lint

# De punta a punta, en un entorno aparte con base nueva (tienda :3100, API :8180)
cd heladeria-web
npx playwright install chromium           # solo la primera vez
npm run e2e:stack && npm run e2e
cd ..

# Con ese mismo entorno levantado
node pruebas-carga/latencia.mjs           # cada acción en menos de 500 ms
node pruebas-seguridad/ataques.mjs        # intentos de ataque
./pruebas-carga/correr.sh hora-pico       # carga: catalogo | pedidos-concurrentes | hora-pico | estres

cd heladeria-web && npm run e2e:down      # apagar
```

**Nunca contra producción:** venden, abren la caja y crean cuentas.

En cada push y pull request a `develop` y `main`, GitHub Actions corre las pruebas del servidor, las de la web (con lint y tipos) y las
de punta a punta (`.github/workflows/ci.yml`). Si algo falla, el reporte queda adjunto a la ejecución por 7 días.

## Estructura

```text
├── heladeria-api/          API (Spring Boot): controller → service → repository
├── heladeria-web/          Web (Next.js): src/app (pantallas), components, services, lib; e2e/
├── deploy/                 Publicación: Caddy, copias de seguridad, crear administrador
├── docs/                   Guía de uso, permisos, auditoría y detalle por módulo
├── pruebas-carga/          k6, medición de latencia y datos de volumen
├── pruebas-seguridad/      Intentos de ataque automatizados
├── uat/                    Prueba de aceptación con el catálogo real
└── docker-compose*.yml     Desarrollo, e2e, uat y prod
```

Diagramas: `DER SI.drawio.svg` (editar solo en draw.io), `Diagrama de Clase.png`, `DCU.png`.

## Problemas frecuentes

| Problema | Solución |
|---|---|
| `Could not resolve placeholder 'JWT_SECRET'` o `WeakKeyException` | Falta la clave o tiene menos de 32 bytes: `openssl rand -hex 32` |
| Puerto ocupado (3000, 5432, 8080…) | Cerrar el programa que lo usa o cambiar el puerto en `docker-compose.yml` |
| Cambié código y no se ve | Las imágenes no leen la carpeta: `docker compose up -d --build <servicio>` |
| La web no encuentra la API | `NEXT_PUBLIC_API_URL` se fija al compilar: reconstruir `frontend` |
| La tienda dice que hay muchos pedidos sin pagar | Cada cliente puede tener 5 a la vez: pagarlos o cancelarlos (`app.pedidos.max-sin-pagar`) |
| "Demasiados intentos" al entrar | Esperar un minuto (5 por cuenta y 30 por conexión) |
