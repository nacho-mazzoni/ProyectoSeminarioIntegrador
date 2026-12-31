# Mostrador, stock y caja — detalle para agentes

> Movido sin cambios desde `AGENTS.md` (18 dic 2026). Las reglas que valen siempre siguen en `AGENTS.md`
> ("Reglas por módulo"); acá está el detalle que hace falta para tocar este módulo.

## Venta en mostrador (fase 1)

- `pedido.canal` = `ONLINE` | `MOSTRADOR`; `pedido.id_cliente` es NULL en ventas a consumidor final; `pedido.id_vendedor` = quién cobró (V7).
- `pago.monto_recibido` guarda lo entregado en efectivo; el vuelto se calcula (`monto_recibido - monto`).
- Medios de pago: `efectivo`, `mercado_pago` (solo online), `debito`, `credito`, `transferencia` (mostrador; débito/crédito se cobran en el posnet).
- **Sin gustos en el mostrador:** el cajero solo indica el producto y, en cucuruchos/vasitos, la cantidad de **bochas**
  (`detalle_pedido.cantidad_bochas`, V9; el precio sale de las bochas). Mandar `idsSabor` desde el mostrador se rechaza.
  Los gustos se cargan **después** (ver "Gustos del mostrador").
- `ArmadoPedido` concentra las reglas de armado (detalles, precios, sabores/bochas, stock) para ambos canales: no duplicarlas.
- **Adicionales:** línea aparte (`{idAdicional, cantidad}`, V23), desde su botón o "Extras y cantidad".
  Solo si el pedido tiene un pote, cucurucho o vasito (`ArmadoPedido.admiteAdicionales`, replicada en `cart-utils.ts`): al quitar
  el último, se van con él. No llevan stock ni gustos y no entran en "más vendidos". `idsAdicional` dentro de un producto (uno por unidad) se sigue
  aceptando por compatibilidad y así se ven los pedidos viejos; la web ya no lo manda.
- `POST /api/mostrador/ventas` (CAJERO, ADMINISTRADOR): la venta nace `ENTREGADO` con pago `aprobado` y **exige un turno de caja abierto** (queda en `pedido.id_turno`). `GET /api/mostrador/ventas/resumen?fecha=&idTurno=` alimenta `/admin/caja`.
- Reportes y dashboard aceptan `?canal=ONLINE|MOSTRADOR` (sin parámetro = todos). `/reportes/ingresos`: `cantidadVentas` (entregadas,
  por fecha de entrega) y `cantidadPedidos` = todos los realizados, con `pedidosEntregados` y `pedidosCancelados`.
- El cajero entra a `/admin/mostrador` al iniciar sesión (`staffHome()` en `lib/utils.ts`).
- POS (`/admin/mostrador`): sin scroll de página; categorías con `F1–F8`, `/` busca, `1–9` cantidad de la última línea, `+`/`−`, `Backspace` quita, `Ctrl+Z` deshace, `Enter` cobra, `Esc` cancela; en el cobro `F1–F4` eligen el medio. Si no hay turno abierto muestra la apertura de caja.
- POS por tamaño: desde 768 px, productos y ticket lado a lado sin scroll de página (el alto descuenta la barra del rol);
  en el celular, barra fija con total y **Cobrar**, y el ticket se abre en un panel inferior.
- Fuera de esta fase: cobro con QR de Mercado Pago en el mostrador.

---

## Stock de sabores (fase 3)

- `sabor.stock_gramos` reemplaza a `stock_baldes`; `gramos_por_balde` (5000 por defecto) reemplaza a `cap_balde`; `stock_minimo_gramos` dispara la alerta del dashboard (`saboresBajoMinimo` en `/admin/dashboard/stats`).
- `producto.gramos_por_unidad` (potes, se reparte entre los sabores elegidos) o `gramos_por_bocha` (cucuruchos/vasitos), nunca ambos. Palitos y postres: ambos NULL, solo usan `stock_envases`. Un producto con `max_bochas` exige `gramos_por_bocha`.
- **El contenido de un producto es fijo:** `gramos_por_unidad`, `gramos_por_bocha` y `max_bochas` se cargan al crearlo y el PUT rechaza cambiarlos (`ProductoService.conservarConsumo`); solo se puede completar uno que nunca los tuvo. `precio_por_bocha` sí se edita, y solo existe en productos por bocha (un pote no cobra extra por sabor).
- `StockService` es el único que mueve stock de ventas: descuento atómico y un `movimiento_stock` por producto y por sabor (`VENTA`, cantidad negativa). `reponerPedido` repone exactamente lo que dicen esos movimientos y es idempotente (`CANCELACION`).
- Al llegar a 0 el sabor queda `disponible=false` con `agotado_auto=true` (misma sentencia SQL que el descuento). Producción o cancelación lo reactivan **solo si `agotado_auto`**; uno apagado a mano sigue apagado.
- El stock de un sabor solo cambia por movimientos: `POST /api/admin/sabores/{id}/produccion` (baldes con decimales), `.../ajustes` (AJUSTE con signo / MERMA, motivo obligatorio) y `GET .../movimientos`. El PUT de sabores ya no recibe stock.
- Pedidos anteriores a V8 (sin movimientos `VENTA`) solo reponen envases al cancelarse.
- Apariencia en la tienda (V18): `sabor.color` (#RRGGBB, NULL = automático por nombre), `con_chips`, `con_vetas` y `con_fruta`, editables en el alta y la edición del sabor. El PUT los reemplaza: lo que no se manda vuelve a automático.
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
