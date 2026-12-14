# Plan — Avisos de pedidos online (cajero + celular por Telegram)

> Estado: **ejecutado** (7 dic 2026): fases 1 a 4 completas (incluido el botón "Tomar" de Telegram) y `AGENTS.md`
> actualizado (sección "Avisos de pedidos"). Planificado el 5 dic 2026.
>
> Diferencias con lo planificado:
> - En vez de `@Async` se usa un pool propio en `AvisosListener` (mismo efecto: después del commit y sin frenar el
>   checkout); `@EnableAsync` con un bean `Executor` apagaba el executor por defecto de Spring Boot.
> - "Tomar" se guarda en `pedido.id_tomado_por / tomado_en` (V13). Un pedido pagado además pasa a "en preparación"
>   (queda en `HistorialEstado` con el operador); uno en efectivo sigue "por cobrar".
> - El link al panel va en el texto del mensaje de Telegram (los botones con URL no aceptan IPs locales).
> - Falta solo lo que no es código: crear el bot y el grupo y cargar las variables de entorno.
> Objetivo: que al entrar un pedido online se entere el cajero en su pantalla y, si no hay nadie en el
> mostrador, los trabajadores de la habitación de atrás en un celular Android.

## Decisiones tomadas

| Tema | Decisión |
|---|---|
| Celular de atrás | Android |
| Entorno | Por ahora todo local (sin dominio ni HTTPS) |
| Canal para el celular | **Telegram** (bot + grupo del staff) |
| WhatsApp al cliente | **Feature aparte**; en esta se deja preparada la base (evento por cambio de estado y registro de envíos) |

### Alternativa descartada: Web Push (PWA)
Funciona con el celular bloqueado y queda más integrada, pero el service worker exige HTTPS (con `npm run dev`
el celular entra por `http://192.168.x.x:3000`, que no es contexto seguro) y obliga a montar un túnel o un deploy
con certificado. Telegram solo necesita que la API **salga** a `api.telegram.org`, así que funciona en local.

---

## Situación actual

- `/admin/pedidos` consulta los pedidos cada 30 s y avisa con un mensaje en pantalla y un pitido opcional
  (`SONIDO_KEY`). **Solo funciona si esa página está abierta**; el cajero pasa el turno en `/admin/mostrador`.
- No hay ningún canal hacia un celular.

## ¿Cuándo cuenta como "pedido nuevo"?

- **Pago en efectivo:** cuando se crea el pedido (`PedidoService`).
- **Mercado Pago:** cuando llega la confirmación de pago aprobado (`PagoWebhookController` → `PagoService`).
  Un pedido de Mercado Pago que nunca se paga no avisa.
- Las ventas del mostrador nunca avisan.

---

## Fase 1 — Backend: evento y canal en tiempo real (SSE)

1. **`PedidoEstadoCambiadoEvent`** en *cada* cambio de estado (id del pedido, estado anterior, estado nuevo,
   canal, operador, hora). El "pedido nuevo" es el caso de un pedido online que queda listo para preparar.
   Se escucha con `@TransactionalEventListener(AFTER_COMMIT)` + `@Async`: nunca se avisa de un pedido cuya
   transacción falló y el checkout no espera a los avisos.
2. **`NotificacionService`**: único punto que reparte el aviso a los canales (pantallas por SSE, Telegram y,
   más adelante, WhatsApp). Canales enchufables; mismo criterio que `ArmadoPedido` y `StockService`.
3. **SSE** — `GET /api/notificaciones/stream` con `SseEmitter` (sin dependencias nuevas):
   - Protegido en `SecurityConfig` para `ADMINISTRADOR` y `CAJERO` (los `@PreAuthorize` no están activos).
   - Latido cada ~20 s para mantener la conexión y limpiar clientes caídos.
   - `EventSource` no manda el header `Authorization`: el front lee el stream con `fetch`, **fuera** del
     timeout de 15 s de `http()` en `services/api.ts`.
   - Al reconectar, el front vuelve a pedir la lista de pedidos para no perder lo que llegó mientras tanto.
   - Limitación: los emisores viven en memoria; alcanza con una sola instancia de la API (el `docker-compose`
     actual). Para varias instancias haría falta Redis o `LISTEN/NOTIFY` de Postgres.
4. **Tabla `notificacion_enviada` (V13)**: `id_pedido`, `canal`, `tipo`, `id_mensaje_externo`, `estado`, `fecha`,
   con clave única (`id_pedido`, `canal`, `tipo`). Sirve para:
   - que un webhook de Mercado Pago repetido no mande dos avisos (idempotencia);
   - poder editar el mensaje de Telegram después ("✅ Tomado por …");
   - reutilizarla en la feature de WhatsApp.

## Fase 2 — Aviso en la pantalla del cajero

1. Componente global **`AvisoPedidos`** montado en `app/admin/layout.tsx` (y con `CajeroBar`): funciona en el
   mostrador, la caja y cualquier pantalla del backoffice.
2. Al llegar un pedido:
   - **Banda fija arriba** con el resumen ("Pedido #123 · Delivery · 3 ítems · $12.500") y los botones
     **Ver** (abre `PedidoPanel`) y **Tomar**.
   - **Sonido que se repite** cada ~15 s hasta que alguien toma el pedido o pasa a "en preparación".
   - Contador en "Pedidos" del menú lateral y en el título de la pestaña ("(2) Rumba Habana").
3. **No interrumpir el POS:** el aviso no toma el foco ni captura `Enter`, `Esc`, `/` ni `F1–F8`.
4. **Audio:** el navegador exige una interacción previa; el sonido se desbloquea con el primer clic o tecla
   después del login. Se mantiene el interruptor de sonido actual.
5. La consulta cada 30 s queda como respaldo si el SSE se cae.
6. Estilo: paleta de marca (caramelo/dorado para el aviso, nunca solo color: siempre con texto), DM Sans.

## Fase 3 — Telegram para el celular de atrás

1. **Puesta en marcha (sin código):**
   - Crear el bot con @BotFather y guardar el token.
   - Crear el grupo "Rumba – Pedidos", sumar al bot y a los celulares de los trabajadores, obtener el `chat_id`.
   - En Android, darle al grupo un sonido propio y prioridad alta.
2. **Configuración:** `TELEGRAM_BOT_TOKEN` y `TELEGRAM_CHAT_ID` como variables de entorno (en `docker-compose`,
   **nunca en el repo**). Si están vacías, el canal no hace nada (tests y entornos sin configurar no se afectan).
3. **`TelegramNotificador`** (`RestClient` de Spring, sin dependencias nuevas), canal de `NotificacionService`.
   Mensaje: número de pedido, retiro o delivery (con zona), ítems con sabores y adicionales, total, medio de
   pago y hora. Link opcional al panel usando una URL configurable (`PUBLIC_WEB_URL`, p. ej. la IP de la red local).
4. **Fallas:** reintentos con espera creciente y registro en el log. Si Telegram falla, el pedido nunca falla.
5. **Escalamiento:** si en 2 minutos nadie tomó el pedido, el bot responde al mensaje original con
   "⚠ Pedido #123 sin atender" (usando `SchedulingConfig`).

## Fase 4 — "Tomar" el pedido (web y Telegram)

- **Web:** `POST /api/admin/pedidos/{id}/tomar`. Queda en `HistorialEstado` con el operador (V6) y, si conviene,
  pasa el pedido a "en preparación" respetando `AdminService.validarTransicion` (replicado en
  `lib/pedidos-utils.ts`). El SSE manda `pedido-tomado` y se apaga el aviso en todas las pantallas.
- **Telegram (opcional):** el mensaje trae un botón **"Tomar"**. Sin HTTPS no hay webhook, así que la API
  consulta a Telegram por *long polling* (`getUpdates`).
  - Seguridad: solo se aceptan toques del `chat_id` configurado y de usuarios de Telegram vinculados a un
    usuario del staff (tabla chica o configuración).
  - Al tomarlo, el mensaje se edita a "✅ Tomado por <nombre>".
- Versión mínima si se quiere empezar simple: Telegram solo avisa y el pedido se toma desde la web.

## Pruebas

- **Unitarias:** el evento se publica solo para pedidos online y solo después del commit; Mercado Pago pendiente
  no avisa y aprobado sí, una sola vez aunque el webhook se repita; el canal Telegram no hace nada sin token;
  reintentos ante error.
- **Integración:** un cliente SSE autenticado recibe el evento; sin token o con rol CLIENTE → 401/403.
- **Manual:** el POS con una venta a medio cargar recibe un pedido sin que se rompan los atajos; el celular
  bloqueado recibe el mensaje de Telegram; "Tomar" desde la web edita el mensaje de Telegram.

## Orden de trabajo

1. Fase 1 → 2 → 3 (con esto quedan resueltos el cajero y el celular).
2. Fase 4.
3. Actualizar `AGENTS.md` con una sección "Avisos de pedidos" (V13, endpoints, variables de entorno).

---

## Feature futura — WhatsApp al cliente + seguimiento en vivo

Avisar al cliente por WhatsApp cuando el pedido se acepta y en cada cambio de estado. Se deja para otra
feature porque:

| Motivo | Detalle |
|---|---|
| Otro destinatario | Es comunicación con el cliente: consentimiento, qué estados se avisan, horarios, textos con voseo y marca. |
| Trámite con Meta | Solo con la **WhatsApp Cloud API** oficial: cuenta de Meta Business, número dedicado (no puede estar en la app) y **plantillas aprobadas** para los mensajes que inicia el negocio. |
| Costo | Meta cobra por mensaje de "utilidad" fuera de la ventana de 24 h; requiere un medio de pago cargado. |
| Datos | `cliente.telefono` hoy es **opcional y de texto libre**: hay que normalizarlo a E.164 (`+549…`) y pedir consentimiento. |

Para una demo del seminario alcanza el **número de prueba** de la Cloud API (hasta 5 destinatarios verificados,
sin costo); funciona en local porque la API solo sale hacia Meta.

**No usar** librerías no oficiales (whatsapp-web.js, Baileys): violan los términos de WhatsApp y el número puede
quedar bloqueado.

### Esbozo
1. Migración: `cliente.telefono_e164`, `cliente.acepta_whatsapp` y su fecha. Validación y normalización en el
   registro, `/account` y el checkout, con casilla de consentimiento.
2. Plantillas en Meta, una por estado: en preparación, listo para retirar, en camino, entregado, cancelado (con motivo).
3. `WhatsAppNotificador` escuchando `PedidoEstadoCambiadoEvent`, solo para pedidos online de clientes que
   aceptaron; registra los envíos en `notificacion_enviada`.
4. Opcional: webhook de Meta para estados de entrega/lectura (este sí requiere HTTPS público).
5. Complemento sin Meta: `/orders` actualizado en vivo con el mismo SSE de la Fase 1, abierto al cliente solo
   para sus propios pedidos.
