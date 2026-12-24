# Auditoría de la versión 1.0.0

24 de diciembre de 2026, rama `release/1.0.0`. Todo se midió en una PC de desarrollo con Docker, sobre el entorno E2E
(base descartable). No reemplaza una medición en el servidor de producción.

## Resultado

| Prueba | Antes | Después |
|---|---|---|
| Acciones en menos de 500 ms (93 acciones de la API y las pantallas) | 8 lentas, la peor 1.513 ms | **0 lentas, la peor 272 ms** |
| Intentos de ataque (101) | 20 fallas | **0 fallas** |
| Pruebas del servidor | — | **452, 0 fallas** (1 salteada; 13 son nuevas, de esta auditoría) |
| Pruebas de la web | — | **82, 0 fallas** |
| Recorridos de punta a punta en el navegador (14) | — | **todos pasan** |
| Dependencias de la web con fallas conocidas | 7 | 1 (`zod`, ver abajo) |

Ninguna de las 20 fallas permitía ver pedidos o datos personales de otro cliente ni pagar de menos. La más delicada era
que una sesión robada seguía sirviendo después de cambiar la contraseña.

## 1. Velocidad

Se midió con un volumen de temporada (`pruebas-carga/volumen.sql`): 25.000 pedidos en 180 días, 250 en el día, 3.000
clientes y 360 turnos de caja.

| Acción | Antes (máx.) | Después (máx.) |
|---|---|---|
| Usuarios | 1.513 ms | 71 ms |
| Pedidos del día | 1.205 ms | 240 ms |
| Reporte del dashboard | 1.029 ms | 245 ms |
| Mis pedidos (cliente con 60) | 898 ms | 201 ms |
| Inicio de sesión | 717 ms | 142 ms |
| Estadísticas del dashboard | 691 ms | 205 ms |

Qué se cambió:
- Las listas de pedidos y de usuarios hacían varias consultas por fila; ahora hacen un número fijo.
- Los reportes ordenaban todo el historial en cada consulta; ahora leen solo las entregas (índices de la migración V19).
- Las respuestas de datos viajan comprimidas.
- Las contraseñas de demo tenían un costo de cifrado mayor que las reales.
- Al publicar, `deploy/calentar.js` visita las pantallas: la primera visita después de reiniciar tardaba unos 520 ms.

**No incluye** la espera de Mercado Pago real, que depende de ellos. Bajo una ráfaga de 60 pedidos simultáneos por el
mismo producto, cada uno espera su turno (hasta 2,5 s): es lo que evita vender de más.

## 2. Seguridad

Se probó entrar sin permiso, falsificar sesiones, ver y cancelar pedidos ajenos, inventar precios, comprar más que el
stock, subirse de rol, inyectar SQL, mandar datos rotos o gigantes, adivinar contraseñas y usar la API desde otro sitio.

| Se encontró | Se corrigió |
|---|---|
| Cambiar la contraseña no cerraba una sesión robada | Cierra todas las demás |
| Una sesión inválida provocaba un error interno | Se rechaza y pide ingresar de nuevo |
| Un administrador podía sacarse su propio rol, y el panel podía crear otros administradores | Ya no |
| Se podía probar una misma clave contra muchas cuentas | Límite por conexión |
| El tiempo de respuesta revelaba qué correos tenían cuenta | Tarda lo mismo |
| Una cantidad de 1,5 se tomaba como 1, y cantidades enormes daban error interno | Se rechazan |
| Datos rotos o demasiado largos daban error interno | Respuesta clara, sin detalles internos |
| La contraseña nueva podía ser débil | Mismas reglas que al registrarse |
| La tienda se podía incrustar en otro sitio | Bloqueado, y la página solo se conecta con su API |
| Un cliente podía reservar stock con pedidos sin pagar, sin límite | Hasta 5 pedidos sin pagar a la vez |
| Editar un usuario sin escribir contraseña daba error | Conserva la que tenía |

También se actualizaron Spring Boot (3.4.4 → 3.5.16) y Next.js (16.2.10 → 16.5.3).

## 3. Riesgos que quedan

| Riesgo | Qué hacer |
|---|---|
| Nunca se hizo un cobro real con Mercado Pago | Una compra chica aprobada y una rechazada antes de abrir |
| Sin `MP_WEBHOOK_SECRET` no se valida la firma de los avisos de pago (igual se consulta cada pago a Mercado Pago) | Configurarlo antes de publicar |
| Un pago que llega para un pedido ya cancelado o rechazado queda registrado, pero no se devuelve solo | Revisarlo y devolverlo a mano |
| ARCA no emite hasta tener certificado y punto de venta | Las facturas esperan en "pendiente" |
| Un pedido por transferencia sin pagar reserva stock y no vence | Cancelar desde Pedidos los que no se paguen |
| No se midió en el servidor de producción | Correr la latencia y la hora pico en un entorno igual, sin tocar la base real |
| `zod` 3 tiene un aviso de seguridad (consumo de memoria) | Solo valida formularios en el navegador de quien los usa; pasar a la versión 4 más adelante |
| Las pruebas no corren solas con cada cambio | Sumar integración continua |

## Cómo repetirla

```bash
cd heladeria-web && npm run e2e:stack && cd ..
docker exec -i rumba-e2e-postgres-1 psql -v ON_ERROR_STOP=1 -q -U e2e heladeria < pruebas-carga/volumen.sql
docker compose -f docker-compose.e2e.yml exec -T frontend node - < deploy/calentar.js
node pruebas-carga/latencia.mjs
node pruebas-seguridad/ataques.mjs      # al final: bloquea la conexión por un minuto
```
