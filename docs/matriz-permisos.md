# Matriz de permisos

| Módulo / acción | Visitante | Cliente | Cajero | Administrador |
|---|:-:|:-:|:-:|:-:|
| Ver menú, sabores y precios | Sí | Sí | Sí | Sí |
| Carrito, compra, direcciones y "Mis pedidos" | No | Sí | No | No |
| Cancelar un pedido propio | No | Sí | No | No |
| Avisar que ya transfirió (solo un pedido propio) | No | Sí | No | No |
| Mostrador, gustos y venta | No | No | Sí | Sí |
| Abrir caja, retiros y cierre | No | No | Sí | Sí |
| Historial de cajas cerradas | No | No | No | Sí |
| Tomar, avanzar y cancelar pedidos; confirmar transferencias o avisar que no llegaron | No | No | Sí | Sí |
| Decidir si una venta se factura | No | No | Sí | Sí |
| Bandeja de facturas y reintentos | No | No | No | Sí |
| Marcar entrada y salida propias | No | No | Sí | Sí |
| Ver y corregir horas de todos | No | No | No | Sí |
| Productos y promociones | No | No | Sí (*) | Sí |
| Sabores, stock, adicionales, categorías y zonas | No | No | No | Sí |
| Usuarios (cajeros y clientes) | No | No | No | Sí |
| Crear administradores | No | No | No | No: `deploy/crear-admin.sh` |
| Dashboard y reportes | No | No | No | Sí |

(*) La API se lo permite, pero el menú del cajero solo muestra Mostrador, Caja y Pedidos.

La autorización que vale es la del servidor (`SecurityConfig`); el menú por rol y `AdminGate` solo acomodan la pantalla.
Nadie puede cambiar su propio rol ni desactivarse. Cambiar una contraseña cierra las sesiones abiertas de esa cuenta.
