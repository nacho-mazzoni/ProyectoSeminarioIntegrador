# AGENTS.md — Proyecto Seminario Integrador (UTN)

## ¿Qué es este proyecto?

Sistema completo de e-commerce para **Rumba Habana**, una heladería artesanal premium.

```
ProyectoSeminarioIntegrador/
├── DER SI.drawio.svg          # Diagrama Entidad-Relación (editar solo en draw.io)
├── docker-compose.yml         # Orquestación: postgres + api + web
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
│   ├── public/assets/         # hero.jpg + productos/*.jpg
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

---

## Identidad visual — Rumba Habana

| Rol | Color | HEX |
|---|---|---|
| Primary | Marrón Chocolate | #4A2E1F |
| Secondary | Arena | #D8C3A5 |
| Background | Beige Claro | #F2E8D6 |
| Card/Surface | Crema | #FBF7F2 |
| Texto secundario | Marrón Medio | #6F5443 |
| Bordes | Arena Oscura | #C9B295 |

- **Títulos:** Playfair Display (serif)
- **Texto:** Montserrat (sans-serif)
- **Estilo:** cálido, premium, minimalista, artesanal

Tipografía cargada desde Google Fonts en `layout.tsx`.

---

## Cambios realizados en la sesión actual (11 jul 2026)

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

## Venta en mostrador (fase 1)

- `pedido.canal` = `ONLINE` | `MOSTRADOR`; `pedido.id_cliente` es NULL en ventas a consumidor final; `pedido.id_vendedor` = quién cobró (V7).
- `pago.monto_recibido` guarda lo entregado en efectivo; el vuelto se calcula (`monto_recibido - monto`).
- Medios de pago: `efectivo`, `mercado_pago` (solo online), `debito`, `credito`, `transferencia` (mostrador; débito/crédito se cobran en el posnet).
- `ArmadoPedido` concentra las reglas de armado (detalles, precios, sabores/bochas, stock) para ambos canales: no duplicarlas.
- `POST /api/mostrador/ventas` (CAJERO, ADMINISTRADOR): la venta nace `ENTREGADO` con pago `aprobado`. `GET /api/mostrador/ventas/resumen?fecha=` alimenta `/admin/caja`.
- Reportes y dashboard aceptan `?canal=ONLINE|MOSTRADOR` (sin parámetro = todos).
- El cajero entra a `/admin/mostrador` al iniciar sesión (`staffHome()` en `lib/utils.ts`).
- Fuera de esta fase: cobro con QR de Mercado Pago en el mostrador.

---

## Stock de sabores (fase 3)

- `sabor.stock_gramos` reemplaza a `stock_baldes`; `gramos_por_balde` (5000 por defecto) reemplaza a `cap_balde`; `stock_minimo_gramos` dispara la alerta del dashboard (`saboresBajoMinimo` en `/admin/dashboard/stats`).
- `producto.gramos_por_unidad` (potes, se reparte entre los sabores elegidos) o `gramos_por_bocha` (cucuruchos/vasitos), nunca ambos. Palitos y postres: ambos NULL, solo usan `stock_envases`. Un producto con `max_bochas` exige `gramos_por_bocha`.
- `StockService` es el único que mueve stock de ventas: descuento atómico y un `movimiento_stock` por producto y por sabor (`VENTA`, cantidad negativa). `reponerPedido` repone exactamente lo que dicen esos movimientos y es idempotente (`CANCELACION`).
- Al llegar a 0 el sabor queda `disponible=false` con `agotado_auto=true` (misma sentencia SQL que el descuento). Producción o cancelación lo reactivan **solo si `agotado_auto`**; uno apagado a mano sigue apagado.
- El stock de un sabor solo cambia por movimientos: `POST /api/admin/sabores/{id}/produccion` (baldes con decimales), `.../ajustes` (AJUSTE con signo / MERMA, motivo obligatorio) y `GET .../movimientos`. El PUT de sabores ya no recibe stock.
- Pedidos anteriores a V8 (sin movimientos `VENTA`) solo reponen envases al cancelarse.
- `stock_baldes` y `cap_balde` siguen en la tabla (obsoletas, la app no las usa): borrarlas en una migración posterior (V9) cuando todo esté probado.
- Datos de demo: `db/seed/V8_1__stock_sabores_demo.sql` (gramos de los potes, mínimos, cucurucho y vasito).
- **Producción:** tras migrar, cargar `gramos_por_unidad` en los potes existentes (queda NULL y hasta entonces no descuentan sabores).

---

## Base de datos (Flyway)

- El esquema vive en `heladeria-api/src/main/resources/db/migration/` y lo aplica Flyway al arrancar la API.
- Datos de demo: `db/seed/V1_1__datos_demo.sql`, solo en perfiles `local` y `docker`.
- **Nunca editar una migración aplicada**: cada cambio es un `V<n>__descripcion.sql` nuevo.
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

## Assets visuales pendientes

Ver prompts en el historial de la sesión. Hacen falta:
- `public/logo.svg` — logo vectorial con texto "Rumba Habana"
- `public/favicon.ico` — ícono de pestaña
- `public/assets/hero.jpg` — imagen principal del home
- `public/assets/products/*.jpg` — imágenes por producto
- `public/assets/empty-cart.svg` — ilustración para estado vacío
- Íconos de categorías (reemplazar emojis actuales)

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
| `/admin/caja` | Ventas del mostrador del día por medio de pago |
| `/admin/productos` | CRUD de productos |
| `/admin/productos/new` | Crear producto |
| `/admin/productos/[id]/edit` | Editar producto |
| `/admin/pedidos` | Gestión de pedidos |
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
- **Colores:** usar siempre variables CSS (`var(--color-primary)`, `bg-card`, `text-muted-foreground`, etc.)
- **No forzar Docker** para frontend en desarrollo — `npm run dev` es más rápido
- **Paleta Rumba Habana** debe mantenerse estrictamente (sin azules, verdes, rojos, neones)
- **Tipografía:** Playfair Display para títulos, Montserrat para cuerpo
