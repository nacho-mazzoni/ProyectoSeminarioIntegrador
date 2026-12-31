# Pedidos online y avisos — detalle para agentes

> Movido sin cambios desde `AGENTS.md` (18 dic 2026). Las reglas que valen siempre siguen en `AGENTS.md`
> ("Reglas por módulo"); acá está el detalle que hace falta para tocar este módulo.

## Pedidos online

- `/admin/pedidos`: vista **Cola** (columnas Por cobrar → Para preparar → En preparación → Listos/en camino → Entregados hoy,
  botón de avance en la tarjeta, refresco cada 30 s, sonido opcional de pedido nuevo) y vista **Lista** (todos los canales,
  con búsqueda y `?q=`). El detalle se abre en un panel lateral (`PedidoPanel`) con avance, confirmar pago y cancelar con motivo.
- Las transiciones válidas son las del servidor (`AdminService.validarTransicion`); `lib/pedidos-utils.ts` las replica.

---

## Tienda online abierta o cerrada

- `tienda_online_cambio` (V20): una fila por cambio (quién y cuándo); la última es el estado y sin filas está cerrada
  (una base nueva no toma pedidos hasta la primera apertura de caja).
- `TurnoCajaService.abrir/cerrar` la abre y la cierra en la misma transacción: si el cierre no cuadra y se rechaza, la
  tienda sigue abierta. En un cambio de cajero queda cerrada entre un turno y el otro.
- `GET /api/tienda/estado` (público, no dice quién) y `PUT /api/tienda/estado {abierta}` (ADMINISTRADOR, CAJERO): pausa o
  reanuda durante el turno; con la caja cerrada no se puede abrir.
- Cerrada solo frena `PedidoService.crear`. Un pedido creado antes todavía se puede pagar, y avisa como siempre.
- UI: `TiendaOnlineBoton` ("Web abierta / Web cerrada") en `CajeroBar` y `AdminHeader`; `TiendaCerradaAviso` en toda la
  tienda y el checkout deshabilitado (`useTiendaOnline`, se consulta cada minuto).

---

## Avisos de pedidos (pantalla + Telegram)

- **Cuándo avisa:** delivery en efectivo al crearse (se cobra al entregar); Mercado Pago recién cuando se aprueba el pago y transferencia cuando alguien la confirma (uno que nunca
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

### Transferencias a revisar ("Ya transferí")

- `POST /api/pedidos/{id}/transferencia-avisada` (dueño del pedido) marca `pago.transferencia_avisada_en` (V22) y publica
  `TransferenciaAvisadaEvent`: evento SSE `transferencia-avisada` y mensaje de Telegram con el importe y el link al panel.
  Repetirlo mientras nadie revisó no vuelve a avisar. No prueba el pago: el pedido sigue sin pagar.
- Suena cada 15 s en pantalla hasta que alguien la revisa, sin la ventana de 12 h (una avisada de noche sigue al otro
  día). Telegram insiste una vez a los 5 min (`app.avisos.escalar-transferencia-minutos`).
- La banda ofrece **Revisar**, no Tomar, y Telegram no lleva botón: confirmar suma plata a la caja y exige mirar la cuenta.
- `POST /api/admin/pedidos/{id}/transferencia-no-vista`: apaga el aviso y le cuenta al cliente (en vivo, email y push;
  WhatsApp automático no, porque no hay plantilla aprobada). El cliente puede avisar de nuevo y todo vuelve a sonar.
- Confirmar o cancelar también cierra el aviso y edita el mensaje de Telegram; recién al confirmar sale "Pedido nuevo".
- Tipos en `notificacion_enviada`: `TRANSF_AVISADA | TRANSF_ESCALADA | TRANSF_CERRADA` (local) y `TRANSF_NO_VISTA` (cliente).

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
