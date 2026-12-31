# Guía de uso — Rumba Habana

Tres recorridos, en lenguaje simple: el cliente que compra, el cajero que atiende y el administrador que maneja el
negocio. Sirven para aprender el sistema y como guion para mostrarlo.

---

## 1. El cliente

| Paso | Qué hace | Qué pasa y por qué |
|---|---|---|
| 1. Mira | Entra a la tienda y recorre **Menú** y **Sabores** | No necesita cuenta. Solo ve lo que hay: lo agotado no se puede pedir |
| 2. Se registra | **Crear cuenta** con su email, o **Ingresar** | Hace falta para comprar, así sabe a quién avisarle |
| 3. Arma | Elige un pote y toca los sabores | Un contador (por ejemplo, 2/2) muestra cuántos lleva. Al llegar al máximo no deja sumar otro |
| 4. Junta | **Agregar al carrito** y después **Finalizar pedido** | El carrito queda guardado aunque cierre la página |
| 5. Elige la entrega | **Retiro en local** o envío a su dirección | El costo del envío depende de la zona y se suma antes de pagar |
| 6. Paga | **Mercado Pago** o **Transferencia bancaria** | Ver abajo |
| 7. Sigue el pedido | **Mis pedidos** | Ve cada paso en vivo y puede activar avisos por email o en el celular |

**Con Mercado Pago** el pago se confirma solo. Tiene 30 minutos para pagar: si no lo hace, el pedido se cancela y los
productos vuelven a estar disponibles.

**Con transferencia** ve los datos de la cuenta. Cuando transfiere toca **Ya transferí** y al local le llega el aviso;
también puede mandar el comprobante por WhatsApp. El local empieza a prepararlo cuando una persona confirma que la plata
llegó. Si todavía no la ven, se le avisa y puede volver a avisar: el pedido nunca se cancela solo.

**Si se arrepiente**, puede cancelar desde *Mis pedidos* mientras no pagó o mientras lo están preparando; apenas pagó, tiene
que hablar con el local. Cancelar no devuelve la plata sola: la devolución la hace una persona.

---

## 2. El cajero

### Al empezar
1. Inicia sesión y toca **Empezar turno**: marca su hora de entrada.
2. En **Mostrador**, cuenta el efectivo que hay, lo escribe y toca **Abrir caja**. El sistema nunca completa un importe
   por su cuenta: siempre lo escribe la persona que contó.
   Al abrir la caja se abre también la tienda online: arriba dice **Web abierta**.

### Vender en el mostrador
1. Toca los productos (o los busca por nombre). En cucuruchos y vasitos indica cuántas bochas.
2. Toca **Cobrar** y elige efectivo, débito, crédito o transferencia. En efectivo, escribe con cuánto pagan y el sistema
   dice el vuelto.
3. Elige **Factura** o **Sin factura**. Es obligatorio decidir, y queda registrado quién lo decidió.
4. **Confirmar cobro**. Después, cuando haya un momento, carga los sabores que se sirvieron desde **Gustos**: así el
   stock de cada sabor es el real.

### Atender pedidos de la web
1. Cuando entra un pedido suena un aviso, y sigue sonando hasta que alguien lo toma.
2. **Tomar y preparar** → **Listo para retirar** (o en camino) → **Entregar**. En cada paso, el cliente se entera solo.
3. Si pagó por transferencia: cuando el cliente avisa que transfirió, suena **Revisar transferencia** y llega un mensaje a
   Telegram. Toca **Revisar**, mira la cuenta del banco y elige:
   - **Confirmar transferencia** y **Sí, llegó**. La caja tiene que estar abierta, porque esa plata se suma al turno.
   - **Todavía no la veo**: el aviso se apaga y el cliente se entera. El pedido sigue esperando.
   - **Cancelar**, si corresponde.

   El aviso del cliente no prueba que haya pagado: siempre hay que mirar la cuenta.

   Si Mercado Pago le rechazó el pago, el pedido queda esperando unos 35 minutos y después se cancela solo. Si en ese
   tiempo manda el comprobante de una transferencia, abre el pedido y toca **Pagó por transferencia**.

**Si hay demasiado trabajo:** tocando **Web abierta** (arriba) → **Cerrar tienda** se frenan los pedidos de la web sin
cerrar la caja. Se reanudan igual, con **Abrir tienda**.

### Al terminar
1. Si durante el día sacó efectivo (por ejemplo, para un proveedor), lo anotó en **Caja → Retiro**, con el motivo.
2. **Cerrar caja**: cuenta el efectivo y lo escribe. Si **Cuadra**, cierra. Si falta o sobra, tiene que explicar por qué.
   Al cerrar la caja se cierra también la tienda online, hasta que se vuelva a abrir: los clientes ven el menú, pero no
   pueden pedir. Los pedidos que ya estaban hechos siguen: conviene revisarlos antes de irse.
3. **Terminar turno**: marca su hora de salida.

---

## 3. El administrador

Puede hacer todo lo del cajero y además:

| Quiere… | Va a… | Qué tiene que saber |
|---|---|---|
| Ver cómo va el negocio | **Dashboard** | Ventas, lo más vendido y sabores por acabarse. El día empieza cuando se abre la caja y termina cuando se cierra, aunque pase la medianoche. Los ingresos cuentan pedidos entregados; "Pedidos realizados" cuenta todos y separa entregados y cancelados |
| Cambiar un precio o pausar un producto | **Productos** | El precio se cambia tocándolo en la lista. Los pedidos ya hechos conservan el suyo. Si cambias el stock y justo se vendió uno, el sistema avisa y no guarda: revisa el número y vuelve a guardar |
| Cargar helado producido | **Sabores** → producción | Se carga en baldes. Un sabor agotado se apaga solo y vuelve al cargar producción |
| Anotar una pérdida | **Sabores** → merma | Pide el motivo y queda en el historial |
| Crear un sabor | **Sabores** | Elige color, vetas, fruta o chips, con vista previa de la tienda |
| Definir envíos | **Zonas de envío** | Cada zona tiene su costo |
| Hacer un descuento | **Promociones** | Un código con porcentaje y fechas |
| Sumar un cajero | **Usuarios** | Le pone una contraseña temporal. Los administradores no se crean desde acá, por seguridad |
| Controlar la caja | **Caja** | Ve los cierres anteriores, con diferencias y explicaciones |
| Controlar las horas | **Personal** | Puede corregir un olvido, siempre con motivo, y bajar la planilla |
| Revisar facturas | **Facturas** | Muestra las emitidas, las que esperan a ARCA y las rechazadas para corregir |

**Una rutina sugerida:** a la mañana, cargar la producción y mirar los sabores por acabarse; a la noche, revisar el cierre
de caja y las facturas pendientes; una vez por semana, las horas del personal y lo más vendido.

---

## 4. Guion para mostrarlo (unos 15 minutos)

Dos ventanas: una como cliente (mejor con el tamaño de un celular) y otra como administrador o cajero.

1. **Local:** Empezar turno y abrir la caja con $10.000.
2. **Cliente:** recorrer Sabores, armar un pote e intentar sumar un sabor de más.
3. **Cliente:** pagar con Mercado Pago. En la demo aparece una pantalla de prueba para aprobar el pago: no se cobra nada.
4. **Local:** suena el aviso. Tomar y preparar, con la ventana del cliente a la vista: cambia sola.
5. **Local:** venta en efectivo en el mostrador, con vuelto. Mostrar que obliga a elegir si se factura.
6. **Local:** cambiar un precio y mostrarlo en la tienda.
7. **Local:** cerrar la caja escribiendo $100 de menos: pide explicación. Corregir y cerrar.
8. **Administrador:** terminar en el Dashboard.

**Conviene decirle al cliente** que en la demo el pago con Mercado Pago es simulado y que las facturas quedan pendientes
hasta conectar el certificado de ARCA.
