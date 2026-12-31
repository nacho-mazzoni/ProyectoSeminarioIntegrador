# Facturación, pagos online y fichaje — detalle para agentes

> Movido sin cambios desde `AGENTS.md` (18 dic 2026). Las reglas que valen siempre siguen en `AGENTS.md`
> ("Reglas por módulo"); acá está el detalle que hace falta para tocar este módulo.

## Facturación electrónica (ARCA)

Plan: `plan_facturacion_y_fichaje.md`. La heladería es **responsable inscripta** (Factura B a consumidor final, A a
empresas). Falta la Parte 5: certificado y punto de venta de producción.

- **Nada se factura solo:** `pedido.facturacion` (V15) = `PENDIENTE | SOLICITADA | EMITIDA | SIN_FACTURA`, con
  `id_facturacion_por`/`facturacion_en`. NULL = pedido anterior a la facturación (nunca se factura desde el sistema).
- **Mostrador:** `VentaMostradorRequest.facturar` es obligatorio; el cobro del POS no tiene opción marcada
  ("Factura" `F` / "Sin factura" `N`) y Enter no confirma hasta elegir.
- **Online y "facturar después":** `POST /api/admin/pedidos/{id}/facturacion {facturar}` (`FacturacionService`): solo
  pagados y no cancelados; `PENDIENTE → SOLICITADA | SIN_FACTURA`, `SIN_FACTURA → SOLICITADA`. Una factura pedida no
  vuelve atrás (se corrige con nota de crédito). UPDATE condicional (`PedidoRepository.decidirFacturacion`).
- "Sin factura" no oculta nada: la venta cuenta igual en caja, reportes y stock. El cliente no ve la decisión.
- UI: `FacturacionPanel` (en `PedidoPanel`, `/admin/pedidos/[id]` y compacto en "Últimas ventas"), columna "Factura"
  en `/admin/caja`. Reglas en `lib/facturacion-utils.ts` (replican las del servidor).
- **Emisión** (`facturacion/`, V16 `comprobante` + `arca_ticket_acceso`): `SOLICITADA` crea un comprobante
  `PENDIENTE` y, después del commit, `EmisorComprobantes` lo emite en un solo hilo: reserva el número (`ENVIANDO`),
  pide el CAE (`WsfeClient`, token de `WsaaClient` guardado en la base) y queda `AUTORIZADO` (el pedido pasa a
  `EMITIDA`). Ante una respuesta incierta consulta `FECompConsultar` antes de reintentar: nunca dos facturas por venta
  ni números salteados. `FacturacionJob` reintenta (1 → 5 → 30 → 60 min). ARCA caída **no frena la venta**.
- **Receptor** (`ReceptorFactura`): vacío = consumidor final (B). DNI/CUIT opcional; RI o monotributo → A con CUIT
  válido y razón social; desde `ARCA_TOPE_CONSUMIDOR_FINAL` el consumidor final se identifica. Importes con IVA 21 %
  incluido (`ImportesIva`).
- **Cancelar** un pedido con factura autorizada emite la nota de crédito; con la factura sin CAE, la anula.
- **Imprimir lo decide el cajero:** el POS muestra el estado de la factura tras cobrar y el botón **Imprimir factura**
  (`I`); una venta facturada no imprime el ticket común sola. `FacturaDocumento` (80 mm y A4) + `useImprimirFactura`
  (QR de ARCA con `qrcode`, "sin validez fiscal" en homologación).
- `/admin/facturas` (admin): estado de la conexión, pendientes, rechazadas (corregir receptor y reintentar) y
  reimpresión. El cliente ve "Ver factura" en `/orders` (`/orders/[id]/factura`, A4/PDF); `paraCliente()` solo deja
  ver `facturacion = EMITIDA`.
- Endpoints: `GET /api/admin/pedidos/{id}/comprobantes`, `GET /api/pedidos/{id}/comprobantes` (cliente dueño, solo
  autorizados), `GET /api/admin/facturas?estado&desde&hasta`, `GET /api/admin/facturas/estado`,
  `POST /api/admin/facturas/{id}/reintentar`.
- **Variables** (`.env`, nunca en el repo): `ARCA_AMBIENTE` (homologacion/produccion), `ARCA_CUIT`,
  `ARCA_PUNTO_VENTA`, `ARCA_CERTIFICADO`/`ARCA_CLAVE_PRIVADA` (rutas en `/arca`, archivos en `secretos/arca/`),
  `ARCA_RAZON_SOCIAL`, `ARCA_DOMICILIO`, `ARCA_INGRESOS_BRUTOS`, `ARCA_INICIO_ACTIVIDADES`,
  `ARCA_TOPE_CONSUMIDOR_FINAL`. Sin configurar, las facturas esperan en `PENDIENTE`.

---

## Pagos online

- **Medios de la web** (regla en `PedidoService.crear`, replicada en `app/checkout/page.tsx`): retiro, solo **transferencia**;
  delivery, **transferencia o efectivo**. Efectivo y transferencia sin resolver cuentan para `app.pedidos.max-sin-pagar`.
- **Mercado Pago apagado** (cobra comisión): `app.pagos.mercado-pago-online=false`. Siguen el gateway, el webhook y
  `PagoExpiracionJob` para los pedidos que ya lo usaron. Para volver a ofrecerlo: prender la variable, cargar `MP_*`,
  sumar la opción en el checkout y redirigir a `initPoint`. No hay simulador: se prueba con mocks (`PagoVencidoIntegrationTest`).
- **Efectivo en delivery:** el pedido suena al crearse y **Tomar** lo pasa a `EN_PREPARACION` sin pagar (nunca pasa por
  `PAGADO`). `CobroEntregaService` lo cobra al pasar a `ENTREGADO`: exige la caja abierta, aprueba el pago y suma al
  efectivo esperado del turno. Si nadie paga en la puerta, el local puede cancelarlo aunque esté `EN_CAMINO`.
- **Pop up de transferencia** (`TransferenciaDialog`): al confirmar muestra total, alias y "Ya transferí". Cerrarlo no pierde
  nada: *Mis pedidos* tiene los mismos datos.
- **Carrito:** con transferencia se vacía al tocar "Ya transferí" (en el pop up o en *Mis pedidos*) o si el local la confirma
  antes; si el pedido se cancela, se conserva. Con efectivo se vacía al registrar el pedido. `useLiquidarCarrito` saca solo
  lo comprado y una sola vez; `quitarComprados` escribe `localStorage` **en el momento**, antes de marcar la compra como
  terminada: si se deja para un efecto, cambiar de página justo ahí deja el carrito lleno.
- **Pedido repetido:** con el carrito todavía cargado, confirmar exactamente lo mismo reabre el pedido pendiente en vez de
  crear otro (`solicitud` en `lib/ultimo-pedido.ts`).
- **Transferencia:** `DatosTransferencia` (`TRANSFERENCIA_ALIAS|CBU|TITULAR` + `WHATSAPP_NUMERO_LOCAL`); si falta la
  cuenta o el WhatsApp, `GET /api/pedidos/transferencia` da 204 y la tienda no la ofrece. El pedido queda `PENDIENTE`,
  con el stock reservado y sin vencimiento; el cliente ve los datos y el botón para mandar el comprobante
  (`TransferenciaPendiente`). No se puede tomar hasta confirmarla.
- **"Ya transferí"** (`TransferenciaService.avisar` / `noVista`): el cliente avisa, al local le suena y le llega a
  Telegram, y una persona confirma, responde "Todavía no la veo" o cancela. Detalle en `pedidos-avisos.md`.
  **Una transferencia nunca se cancela ni se confirma sola:** el cliente puede haber pagado sin que nadie lo haya visto.
- **Confirmar** es pasar el pedido a `PAGADO` (`TransferenciaService`): exige la caja abierta, aprueba el pago y pone
  `pedido.id_turno`, así suma a "Transferencia" del turno y no al efectivo esperado. `PagoService.bloquear` evita que
  se confirme y se cancele a la vez. Las de días anteriores siguen en la cola hasta terminar (`findAdminPedidos`).
- **Pago rechazado por Mercado Pago:** el pago queda `rechazado` y el pedido sigue `PENDIENTE`, con el stock reservado. El
  cliente puede reintentar con el mismo link (`initPoint`) o transferir; `PagoExpiracionJob` lo cancela a los 35 min.
- **Mercado Pago que terminó en transferencia:** el mismo `TransferenciaService` confirma un pedido de Mercado Pago sin pagar
  (botón "Pagó por transferencia"): el pago pasa a `transferencia` y entra en el turno. Si después llega un pago aprobado
  de Mercado Pago, queda un error en el log: el cliente pagó dos veces y hay que devolverle uno.
- Cancelar un pedido con la transferencia ya confirmada no devuelve la plata ni la resta de la caja: se arregla a mano.
- El mostrador sigue con efectivo, débito, crédito y transferencia.

---

## Fichaje del personal

- `jornada` (V17): entrada y salida con la hora del servidor; una abierta por persona (índice único parcial).
  Solo cajeros y administradores fichan.
- **Abrir la caja empieza la jornada** de quien la abre (`TurnoCajaService.abrir` → `entradaSiFalta`; si ya estaba en turno conserva
  su hora) y **cerrar sesión la termina** (`logout` → `POST /api/jornadas/salida-al-cerrar-sesion`). Cerrar la caja no termina la
  jornada, y cerrar sesión no cierra la caja (exige contar el efectivo). Una sesión vencida o una pestaña cerrada no terminan nada.
- `/api/jornadas/actual|entrada|salida|mias` (cajero y admin); `/api/admin/jornadas` (admin): listado, `PUT {id}`
  corrige con motivo (guarda las horas marcadas), `POST` carga a mano. Sin superposiciones ni horas futuras; más de
  14 h queda **a revisar** (`app.jornadas.horas-revision`).
- UI: `JornadaBoton` en `CajeroBar` y `AdminHeader` (terminar pide confirmación); `/admin/personal` con horas por
  persona, corrección, carga manual y CSV (`lib/jornadas-utils.ts`). Las horas cuentan el día en que empezó la jornada.
