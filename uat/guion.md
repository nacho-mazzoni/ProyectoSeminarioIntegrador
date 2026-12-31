# Guion de aceptación

Una persona de la heladería hace cada paso y anota **OK** o **Falla** con lo que vio (y una captura). Antes de cada ronda:
`node uat/uat.mjs volver`. Severidades: `plan_pruebas.md`, sección 9.

Fecha: ____ · Probó: ____ · Versión (commit): ____

Primero el cajero hace **J1** (abrir la caja): la tienda online solo recibe pedidos con la caja abierta.

## Cliente
| # | Qué hacer | Tiene que pasar | Resultado |
|---|---|---|---|
| C1 | Recorrer Inicio, Menú y Sabores | Están todos los productos y sabores, con los nombres y precios correctos | |
| C2 | Crear una cuenta nueva | Entra a la tienda, **no** al panel | |
| C3 | Armar un pote con el máximo de sabores | No deja elegir uno más; el precio no cambia | |
| C4 | Armar un cucurucho con bochas extra y un adicional | El total es el mismo que cobrarían en el local | |
| C5 | Pedir con envío, en efectivo y con un código de promoción | Suma el costo de la zona y descuenta bien | |
| C6 | Pedir para retirar | Solo ofrece transferencia. La ventana muestra el total y el alias; al tocar "Ya transferí" avisa al local y el carrito queda vacío | |
| C7 | Pedir para retirar, cerrar la ventana y volver a confirmar lo mismo | Reabre el mismo pedido: no se crea otro | |
| C8 | Tocar "Ya transferí" en ese pedido, desde "Mis pedidos" | Están el total, la cuenta y el WhatsApp con el número de pedido; al tocarlo, suena en el mostrador y el carrito queda vacío | |
| C9 | Repetir C3 y C6 con la ventana angosta (celular) | Se puede comprar sin problemas | |

## Cajero
| # | Qué hacer | Tiene que pasar | Resultado |
|---|---|---|---|
| J1 | Abrir la caja con un fondo | Empieza el turno de quien la abre, queda habilitado para vender y arriba dice "Web abierta" | |
| J2 | Vender en efectivo, sin factura | El vuelto es correcto | |
| J3 | Vender con débito, crédito y transferencia | Cada venta aparece con su medio de pago | |
| J4 | Cargar los gustos de una venta | Baja el stock de esos sabores | |
| J5 | Desde el aviso de C8: "Todavía no la veo", que el cliente avise de nuevo, y confirmarla | El cliente ve que todavía no llegó y el aviso vuelve a sonar; al confirmarla, pasa a pagado y suma a "Transferencia" en Caja | |
| J6 | Confirmar la transferencia de C6, prepararlo y entregarlo. Entregar también el envío de C5 (suma el efectivo a la caja) | El cliente ve cada estado; llega el mail a la bandeja de prueba | |
| J7 | Registrar un retiro y cerrar la caja contando el efectivo | La diferencia es la real; si no cuadra, pide una nota | |
| J8 | Con la caja cerrada, intentar comprar desde la web | Dice "Ahora estamos cerrados" y no deja pedir; al abrir la caja, vuelve a dejar | |

## Administrador
| # | Qué hacer | Tiene que pasar | Resultado |
|---|---|---|---|
| A1 | Cambiar un precio y pausar un producto | Se ve en la tienda | |
| A2 | Crear un sabor con color y agregados, y cargar producción | Aparece en la tienda como en la vista previa | |
| A3 | Registrar una merma | Baja el stock y queda en el historial | |
| A4 | Cancelar un pedido pagado | Vuelve el stock y queda el motivo | |
| A5 | Revisar ventas, caja y dashboard del día | Coinciden con lo vendido en esta ronda | |
| A6 | Ver las horas en Personal y corregir una jornada | Pide motivo y guarda la corrección | |

## Resultado
Se acepta si no queda ninguna falla crítica ni alta. Firma: ____

