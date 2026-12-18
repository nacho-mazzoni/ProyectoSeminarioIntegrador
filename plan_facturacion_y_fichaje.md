# Plan — Facturación ARCA, pagos web sin efectivo y fichaje del personal

> Estado: **Partes 1 a 4 ejecutadas** (14 dic 2026). Parte 5 (producción) pendiente: necesita el certificado y el
> punto de venta reales de ARCA.

## Decisiones tomadas (14 dic 2026)

| Tema | Decisión |
|---|---|
| Condición fiscal | **Responsable inscripto:** Factura **B** a consumidor final, **A** a otra empresa responsable inscripta (con CUIT). |
| Pagos desde la web | **Solo Mercado Pago** (incluye transferencia y dinero en cuenta). Se quita el efectivo contra entrega. No hay transferencia directa a CBU/alias. |
| Pagos en el mostrador | Efectivo, débito, crédito y transferencia (ya existen, `F1–F4`). |
| Facturar o no | **Lo decide siempre una persona:** el cajero al cobrar en el mostrador; alguien del staff en los pedidos online. Nada se factura solo ni por defecto. |
| "Sin factura" | Existe. La venta queda registrada igual (caja, reportes, stock) y se puede facturar después. Nada la oculta. Falta confirmar con el cliente cómo quiere manejar las ventas chicas (en Argentina toda venta lleva comprobante). |
| Imprimir la factura | Lo confirma siempre el cajero (Parte 2). |

## Parte 1 — Decisión de facturar (ejecutada)

- **V15:** `pedido.facturacion` (`PENDIENTE | SOLICITADA | EMITIDA | SIN_FACTURA`, NULL = anterior a la
  facturación), `id_facturacion_por`, `facturacion_en`. Un CHECK obliga a guardar quién y cuándo en toda decisión.
- **Mostrador:** `POST /api/mostrador/ventas` exige `facturar` (true/false); sin él la venta no se registra.
  En el cobro, "Factura" (`F`) o "Sin factura" (`N`), sin opción marcada: Enter no confirma hasta elegir.
- **Online y "facturar después":** `POST /api/admin/pedidos/{id}/facturacion {facturar}` (ADMINISTRADOR, CAJERO).
  Solo pedidos pagados y no cancelados. `PENDIENTE → SOLICITADA | SIN_FACTURA`, `SIN_FACTURA → SOLICITADA`; una factura
  pedida no vuelve a "sin factura". UPDATE condicional: si dos personas deciden a la vez, gana una.
- **UI:** sección "Factura" en `PedidoPanel` y `/admin/pedidos/[id]` (`FacturacionPanel`), botón "Facturar" en
  "Últimas ventas" del POS y columna "Factura" en las ventas del turno (`/admin/caja`).
- El cliente no ve la decisión (`paraCliente()`); verá la factura cuando exista (Parte 2).
- El ticket de 80 mm sigue diciendo "Comprobante no válido como factura".

## Parte 2 — Integración con ARCA (ejecutada)

- **V16:** tabla `comprobante` (pedido, tipo `FACTURA_A | FACTURA_B | NOTA_CREDITO_A | NOTA_CREDITO_B`, código ARCA,
  punto de venta, número, fecha, ambiente, total/neto/IVA 21 %, documento y condición de IVA del receptor, CAE y
  vencimiento, estado `PENDIENTE | ENVIANDO | AUTORIZADO | RECHAZADO | ANULADO`, intentos, último error) y
  `arca_ticket_acceso` (token y sign de WSAA). Índices únicos: un número por (ambiente, punto de venta, tipo), una
  factura y una nota de crédito por pedido. CHECKs: neto + IVA = total, un autorizado tiene CAE, vencimiento y número.
- **Paquete `facturacion/`:** `WsaaClient` (TRA firmado con CMS/BouncyCastle; el ticket se guarda en la base porque
  ARCA no da otro mientras el anterior sigue vigente), `WsfeClient` (`FECompUltimoAutorizado`, `FECAESolicitar`,
  `FECompConsultar`), `Soap` (SOAP con `RestClient`, XML sin DTD/XXE), `ArcaConfig` (`app.arca.*`).
- **Emisión (`EmisorComprobantes`):** después del commit y en un solo hilo. Reserva el número (`ENVIANDO`) antes de
  pedir el CAE; si la respuesta es incierta (timeout), antes de reintentar consulta a ARCA si ese número ya se
  autorizó, así nunca hay dos facturas para una venta ni números salteados. Reintentos 1 → 5 → 30 → 60 min
  (`FacturacionJob`). Error 10016 (número no correlativo) vuelve a numerar; otros rechazos quedan `RECHAZADO`.
- **Receptor:** vacío = consumidor final (Factura B, doc 99). DNI o CUIT opcional en el cobro; responsable
  inscripto o monotributo → Factura A con CUIT (dígito verificador) y razón social. Desde
  `ARCA_TOPE_CONSUMIDOR_FINAL` hay que identificar al consumidor final.
- **Cancelar un pedido facturado** emite la nota de crédito; uno con la factura aún sin CAE la anula sin emitir.
- **Impresión, siempre a mano:** tras cobrar con factura, el POS muestra "Emitiendo…" y luego **Imprimir factura**
  (`I`); el ticket común ya no se imprime solo en una venta facturada. 80 mm (`FacturaDocumento` + `useImprimirFactura`)
  con CAE, vencimiento y QR de ARCA; "sin validez fiscal" en homologación. Reimpresión desde "Últimas ventas", el
  panel del pedido y la bandeja.
- **Bandeja `/admin/facturas`** (administrador): estado de la conexión, filtros, reintentar y corregir el receptor de
  una rechazada.
- **Cliente:** ve "Ver factura" en `/orders` cuando está emitida y la imprime o guarda como PDF (`/orders/[id]/factura`).
- **Configuración:** `ARCA_*` en `.env`, certificado y clave en `secretos/arca/` (montado en `/arca`, fuera del repo).
  Sin configurar, las facturas quedan pendientes y se emiten cuando esté.

## Parte 3 — Pagos: web solo Mercado Pago (ejecutada)

- El checkout ya no ofrece efectivo: Mercado Pago (tarjeta, transferencia o dinero en cuenta) es el único medio.
- La API rechaza un pedido online en efectivo ("Desde la web solo se paga con Mercado Pago"); se puede volver a
  habilitar con `app.pagos.efectivo-online=true` (los tests lo usan para los pedidos de prueba).
- Los pedidos en efectivo ya abiertos terminan como están. En la cola, la columna "Esperando pago" solo aparece
  si hay pedidos sin pagar.

## Parte 4 — Fichaje del personal (ejecutada)

- **V17:** tabla `jornada` (usuario, entrada, salida, quién corrigió, cuándo y por qué, horas originales, `manual`).
  Una sola abierta por persona (índice único parcial). Independiente del turno de caja.
- `/api/jornadas` (cajero y administrador): `GET actual` (204 si no empezó), `POST entrada`, `POST salida`,
  `GET mias`. La hora la pone siempre el servidor (Buenos Aires).
- `/api/admin/jornadas` (administrador): listado por fechas y persona, `PUT {id}` corrige con motivo (guarda lo
  marcado la primera vez), `POST` carga a mano una jornada no marcada. Sin superposiciones, sin horas futuras,
  menos de 24 h. Más de 14 h (o abierta tanto tiempo) queda **a revisar** (`app.jornadas.horas-revision`).
- **UI:** "Empezar turno" / "En turno · 2 h 15 min" en `CajeroBar` y `AdminHeader` (terminar pide confirmación).
  `/admin/personal`: horas por persona (semana, quincena, mes, mes anterior o fechas), jornadas, corrección,
  carga manual y CSV (`;`, para Excel). Las horas cuentan en el día en que empezó la jornada.

## Parte 5 — Producción

- Certificado y punto de venta de producción en ARCA, variables en el `.env` del servidor y prueba con una venta real.
