# Plan — Avisos al cliente (pedido aceptado y cambios de estado)

> Estado: **ejecutado** (12 dic 2026: las 5 fases implementadas; ver "Cómo quedó" al final). Sigue a `plan_avisos_pedidos.md` (avisos al staff, ya ejecutado) y
> reemplaza su "Feature futura — WhatsApp al cliente".
>
> Objetivo: que el cliente se entere, **sin costo para la heladería**, de que su pedido online fue aceptado y de
> cada paso importante (listo para retirar, en camino, cancelado).

## Decisiones tomadas

| Tema | Decisión |
|---|---|
| Costo | **Cero.** Nada que cobre por mensaje. |
| Automático | Seguimiento en vivo en `/orders` + **email** en los pasos clave. |
| WhatsApp | **Manual, un clic:** botón "Avisar por WhatsApp" en el panel del pedido (link `wa.me` con el texto ya armado). Lo manda el staff desde el WhatsApp del local. |
| WhatsApp automático (Cloud API de Meta) | **Descartado por ahora:** trámite con Meta, número dedicado, plantillas aprobadas y posible costo por mensaje. Queda como Fase 5 opcional. |
| Notificación push al celular | **Más adelante (Fase 4):** es gratis pero exige HTTPS, o sea, el sitio desplegado con dominio. |
| Librerías no oficiales de WhatsApp (whatsapp-web.js, Baileys) | **Nunca:** violan los términos y el número puede quedar bloqueado. |

### Qué es "aceptado"
Lo **primero** que pase de:
- alguien **toma** el pedido (`pedido.tomado_en`, botón "Tomar" del panel o de Telegram), o
- el pedido pasa a `EN_PREPARACION`.

Sirve para los dos medios de pago: uno en efectivo sigue "por cobrar" al tomarse, pero para el cliente ya está aceptado.

### Qué se avisa al cliente

| Momento | Pantalla `/orders` | Email | WhatsApp manual (texto sugerido) |
|---|---|---|---|
| Pedido recibido (`PENDIENTE` / `PAGADO`) | Sí | No (ya lo ve al confirmar) | — |
| **Aceptado** | Sí | **Sí** | "¡Hola! Aceptamos tu pedido #123 y ya lo estamos preparando 🍦" |
| Listo para retirar | Sí | **Sí** | "Tu pedido #123 está listo para retirar" |
| En camino | Sí | **Sí** | "Tu pedido #123 ya está en camino" |
| Entregado | Sí | No (ruido) | — |
| Cancelado / rechazado | Sí, con motivo | **Sí**, con motivo | "Tuvimos que cancelar tu pedido #123: <motivo>" |

El mostrador nunca avisa al cliente (no hay cliente: `pedido.id_cliente` es NULL).

---

## Fase 1 — Seguimiento en vivo en "Mis pedidos" (sin datos nuevos)

**API**
- Generalizar `SseHub` para tener emisores **por destinatario**: el grupo "staff" (lo que hay hoy) y uno por
  `id_cliente`. Un cliente solo recibe eventos de **sus** pedidos.
- `GET /api/pedidos/stream` (rol `CLIENTE`, en `SecurityConfig` junto a `/api/pedidos/**`): eventos `conectado`,
  `pedido-estado {idPedido, estado, aceptado, motivo?}` y latido cada 20 s. Mismo patrón que
  `/api/notificaciones/stream` (despacho `ASYNC` ya permitido).
- Un `AvisoClienteService` nuevo escucha `PedidoEstadoCambiadoEvent` y `PedidoTomadoEvent` en el mismo pool de
  `AvisosListener` (después del commit) y publica al emisor del cliente.
- `PedidoResponse` del cliente: agregar `aceptadoEn` (el primero de `tomado_en` y el paso a `EN_PREPARACION`)
  y el motivo de cancelación (sale de `historial_estado.notas`). **No** exponer quién lo tomó.

**Web**
- `escucharMisPedidos` en `services/api.ts` (con `fetch`, como `escucharAvisos`, fuera del timeout de 15 s).
  Ante un evento invalida la consulta de pedidos; si se corta, reconecta y vuelve a pedir la lista.
- Respaldo: `refetchInterval` de 30 s **solo** mientras haya un pedido activo (no entregado ni cancelado).
- `/orders`: línea de tiempo del pedido con voseo ("Recibimos tu pedido" → "¡Aceptado! Lo estamos preparando" →
  "Listo para retirar" / "En camino" → "Entregado"), estado actual en pistacho y la cancelación en terracota con
  su motivo. Toast al cambiar el estado y "(1) Rumba Habana" en el título si la pestaña no está enfocada.
- La confirmación del pedido (`checkout` → éxito) lleva directo al seguimiento.

## Fase 2 — Email al cliente

**Infraestructura (gratis)**
- `spring-boot-starter-mail`. Variables `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`
  en `.env`/`docker-compose` (nunca en el repo). **Sin `MAIL_HOST` el canal no hace nada** (como Telegram).
- **Desarrollo:** contenedor **Mailpit** en `docker-compose` (atrapa los mails en `http://localhost:8025`, no
  sale nada a Internet). Así se prueba sin mandar mails de verdad.
- **Producción:** SMTP de una cuenta Gmail del local con *contraseña de aplicación* (≈ 500 mails/día, de sobra)
  o el plan gratis de un servicio de envío (p. ej. Brevo, ≈ 300/día) si después hay dominio propio.

**Base (V14)**
- `notificacion_enviada`: el CHECK de `canal` suma `EMAIL`; el de `tipo` suma `ACEPTADO`, `LISTO`, `EN_CAMINO`,
  `CANCELADO` (tipos del cliente). La clave única `(id_pedido, canal, tipo)` ya hace que **cada aviso salga una
  sola vez**, aunque se repita el evento.
- `notificacion_enviada.id_usuario` (NULL): quién mandó un aviso manual (Fase 3).
- `cliente.acepta_avisos_email boolean NOT NULL DEFAULT true`: casilla en `/account` para dejar de recibirlos.

**API**
- Interfaz `CanalCliente` (separada de `CanalAviso`, que es del staff): `canal()`, `activo()`,
  `enviar(AvisoClienteResponse, TipoNotificacion)`. Implementación `EmailNotificador`.
- `AvisoClienteService` reserva en `notificacion_enviada` antes de enviar (igual que `NotificacionService`);
  si el envío falla queda `FALLIDO` y **nunca** afecta al pedido. Reintentos 1 s → 2 s → 4 s ante errores de red.
- Plantilla HTML simple con la marca (fondo crema, texto chocolate, logo, sin degradés) + versión de texto
  plano. Contenido: número de pedido, estado con voseo, ítems y total, retiro o dirección de envío, link a
  `PUBLIC_WEB_URL/orders`. El motivo de cancelación va escapado.

## Fase 3 — WhatsApp manual desde el panel (un clic)

**Datos del cliente**
- `cliente.telefono_whatsapp varchar(20)` (V14) en formato E.164 (`+5493512345678`). Se normaliza en la API al
  guardar (registro, `/account` y checkout): acepta `351 234-5678`, `0351 15 234 5678`, `+54 9 351…` y
  rechaza lo que no se pueda interpretar con un mensaje claro. El `telefono` actual (texto libre) no se toca;
  los clientes existentes quedan con `telefono_whatsapp` NULL hasta que lo carguen.
- Checkout: si el cliente no tiene WhatsApp cargado, campo opcional "Tu WhatsApp para avisarte" (con voseo).

**Panel**
- `PedidoPanel`: botón **"Avisar por WhatsApp"** con el texto sugerido según el estado (tabla de arriba). Abre
  `https://wa.me/<numero>?text=<texto>` en una pestaña nueva (WhatsApp Web o la app de escritorio).
- Al tocarlo se registra `POST /api/admin/pedidos/{id}/avisos/whatsapp {tipo}` (canal `WHATSAPP_MANUAL`, con el
  operador; `WHATSAPP` queda para el automático) y el panel muestra "Avisado por WhatsApp 14:32 · cajero". Si ya se avisó, el botón lo dice pero deja
  repetir (por si el cliente no lo vio).
- Sin teléfono válido: botón deshabilitado con el motivo ("El cliente no cargó su WhatsApp").

## Fase 4 — Notificación push (cuando el sitio tenga HTTPS)

Gratis y funciona con el celular bloqueado (Android; en iPhone solo si el sitio se instala como app).
- Claves VAPID en variables de entorno, *service worker* en `public/`, tabla `push_suscripcion` y canal
  `PushNotificador` (implementa `CanalCliente`). El cliente activa los avisos desde `/orders` (el navegador pide
  permiso; nunca se pide al entrar al sitio).
- Bloqueado hasta el despliegue: con `http://192.168.x.x` el navegador no permite push.

## Fase 5 (opcional) — WhatsApp automático con la Cloud API

Solo si más adelante se acepta el trámite. La forma de no pagar: que **el cliente escriba primero** (botón
"Seguí tu pedido por WhatsApp" después del checkout, que abre el chat con el número del local); eso abre una
ventana de 24 h en la que los mensajes del negocio han sido gratis. Verificar los precios vigentes de Meta antes
de decidir. Requiere cuenta de Meta Business, número dedicado y plantillas aprobadas; se enchufa como otro
`CanalCliente`.

---

## Pruebas

- **Unitarias:** "aceptado" se avisa una sola vez (tomar + pasar a preparación = un solo email); el mostrador
  nunca avisa; sin `MAIL_HOST` no se manda nada ni se rompe el pedido; un cliente con `acepta_avisos_email=false`
  no recibe mails; normalización de teléfonos (casos válidos e inválidos de Argentina).
- **Integración:** un cliente conectado a `/api/pedidos/stream` recibe solo eventos de sus pedidos; otro cliente
  no los ve; staff o sin token → 401/403. El email llega a Mailpit con el contenido correcto.
- **Manual:** pedido en efectivo → "Tomar" en el panel → `/orders` cambia solo y llega el mail; cancelar con
  motivo → el cliente lo ve; botón de WhatsApp abre el chat con el texto correcto.

## Orden de trabajo

1. Fase 1 (en vivo) → Fase 2 (email) → Fase 3 (WhatsApp manual). Con eso el cliente queda cubierto sin costo.
2. Fase 4 al desplegar con HTTPS.
3. Actualizar `AGENTS.md` con una sección "Avisos al cliente" (V14, endpoints, variables de entorno, Mailpit).

---

## Cómo quedó (12 dic 2026)

- **V14** (`V14__avisos_cliente.sql`): `notificacion_enviada` suma canales `EMAIL`, `PUSH`, `WHATSAPP_MANUAL`, tipos
  `ACEPTADO`, `LISTO`, `EN_CAMINO`, `CANCELADO` y `id_usuario` (quién mandó el manual); `cliente` suma
  `telefono_whatsapp` (E.164, con CHECK), `acepta_avisos_email`, `acepta_whatsapp`, `acepta_whatsapp_en`; tabla
  `push_suscripcion`.
- **Diferencias con el plan:**
  - El WhatsApp manual usa el canal `WHATSAPP_MANUAL` (no `WHATSAPP`), para no chocar con el automático en la
    clave única `(id_pedido, canal, tipo)`.
  - El teléfono no se reemplazó: `cliente.telefono` guarda lo que escribió la persona y `telefono_whatsapp` la
    versión normalizada (`TelefonoWhatsapp`); un número que no se puede leer se rechaza con un mensaje claro.
  - Una cancelación **hecha por el propio cliente** no le avisa (ya lo sabe).
  - La fase 4 (push) y la 5 (WhatsApp automático) quedaron implementadas pero **apagadas** hasta configurarlas:
    push necesita HTTPS (o `http://localhost`) y claves VAPID; WhatsApp automático, la cuenta de Meta y las
    plantillas `pedido_aceptado`, `pedido_listo`, `pedido_en_camino`, `pedido_cancelado` (es_AR; `{{1}}` = número
    de pedido, `{{2}}` = motivo en la de cancelado). La casilla de consentimiento solo aparece cuando está activo.
  - El push está hecho sin librerías (RFC 8291 + VAPID RFC 8292, `WebPush.java`, probado con el vector del RFC) y
    solo acepta endpoints de los servicios de push conocidos (FCM, Mozilla, Apple, Windows).
- **Verificado de punta a punta en Docker:** pedido en efectivo → "Tomar" → un solo mail "¡Aceptamos tu pedido!"
  en Mailpit y `/orders` cambia solo; "listo para retirar" → mail; cancelación con motivo → mail con el motivo y
  la tarjeta en terracota; botón de WhatsApp en el panel registra "Avisado por WhatsApp HH:MM · admin".
