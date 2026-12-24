-- Volumen de una temporada para medir tiempos de respuesta. SOLO para el entorno E2E (base descartable).
-- 3.000 clientes, 25.000 ventas en 180 días (250 de hoy), 60 pedidos de cliente@test.com, 360 turnos de caja.
BEGIN;
INSERT INTO usuario (email, clave, activo, id_rol)
SELECT 'carga' || n || '@example.com', 'sin-clave', true, (SELECT id_rol FROM rol WHERE nombre_rol ILIKE 'cliente')
FROM generate_series(1, 3000) n;
INSERT INTO cliente (id_usuario) SELECT id_usuario FROM usuario WHERE email LIKE 'carga%@example.com';

INSERT INTO sabor (nombre, stock_gramos, gramos_por_balde, stock_minimo_gramos, disponible)
SELECT 'Sabor carga ' || n, 900000, 5000, 2500, true FROM generate_series(1, 45) n;
INSERT INTO producto (nombre, stock_envases, precio_base, max_sabores, id_categoria, gramos_por_unidad)
SELECT 'Pote carga ' || n, 100000, 5000 + n * 100, 4, (SELECT id_categoria FROM producto WHERE nombre = 'Pote 1 Kg'), 1000
FROM generate_series(1, 30) n;
INSERT INTO producto_sabor SELECT p.id_producto, s.id_sabor FROM producto p CROSS JOIN sabor s
WHERE p.nombre LIKE 'Pote carga%' AND s.nombre LIKE 'Sabor carga%';

INSERT INTO turno_caja (id_usuario_apertura, fecha_apertura, fondo_inicial, id_usuario_cierre, fecha_cierre,
                        efectivo_esperado, efectivo_contado, diferencia)
SELECT 1, now() - (n * interval '12 hours') - interval '1 day', 10000, 1, now() - (n * interval '12 hours') - interval '14 hours', 10000, 10000, 0
FROM generate_series(1, 360) n;

CREATE TEMP TABLE carga AS
SELECT nextval('pedido_id_pedido_seq') AS id, n, n % 5 < 3 AS mostrador,
       CASE WHEN n <= 250 THEN greatest(date_trunc('day', now()), now() - n * interval '1 minute')
            ELSE now() - ((n - 250) * interval '10.45 minutes') - interval '1 day' END AS fecha,
       (ARRAY(SELECT id_usuario FROM usuario WHERE email LIKE 'carga%' ORDER BY id_usuario))[1 + n % 3000] AS cliente
FROM generate_series(1, 25000) n;
UPDATE carga SET cliente = (SELECT id_usuario FROM usuario WHERE email = 'cliente@test.com')
WHERE n IN (SELECT n FROM carga WHERE NOT mostrador ORDER BY n DESC LIMIT 60);

INSERT INTO pedido (id_pedido, fecha, total, metodo_entrega, id_cliente, numero_seguimiento, canal, id_vendedor, id_turno,
                    facturacion, id_facturacion_por, facturacion_en)
SELECT id, fecha, 12000, 'retiro', CASE WHEN mostrador THEN NULL ELSE cliente END, 'CARGA-' || id,
       CASE WHEN mostrador THEN 'MOSTRADOR' ELSE 'ONLINE' END, CASE WHEN mostrador THEN 1 END,
       CASE WHEN mostrador THEN (SELECT min(id_turno) FROM turno_caja) + n % 360 END, 'SIN_FACTURA', 1, fecha
FROM carga;
INSERT INTO pago (monto, fecha_pago, metodo_pago, estado_pago, id_pedido, monto_recibido)
SELECT 12000, fecha, CASE WHEN mostrador THEN (ARRAY['efectivo','debito','credito'])[1 + n % 3] ELSE 'mercado_pago' END,
       'aprobado', id, CASE WHEN mostrador THEN 12000 END FROM carga;
INSERT INTO historial_estado (fecha_hora, estado, id_pedido, id_usuario)
SELECT c.fecha + e.paso * interval '5 minutes', e.estado, c.id, 1
FROM carga c JOIN (VALUES (0,'PENDIENTE'),(1,'PAGADO'),(2,'EN_PREPARACION'),(3,'LISTO_PARA_RETIRO'),(4,'ENTREGADO')) e(paso, estado)
  ON NOT c.mostrador OR e.estado = 'ENTREGADO';
INSERT INTO detalle_pedido (cantidad, precio_unit_hist, id_pedido, id_producto)
SELECT 1, 6000, c.id, (SELECT min(id_producto) FROM producto WHERE nombre LIKE 'Pote carga%') + (c.n * k) % 30
FROM carga c CROSS JOIN generate_series(1, 2) k;
INSERT INTO detalle_pedido_sabor (id_detalle, id_sabor)
SELECT d.id_detalle, (SELECT min(id_sabor) FROM sabor WHERE nombre LIKE 'Sabor carga%') + (d.id_detalle * 7 + k) % 45
FROM detalle_pedido d JOIN carga c ON c.id = d.id_pedido CROSS JOIN generate_series(0, 2) k;
INSERT INTO movimiento_stock (tipo, id_sabor, cantidad, id_pedido, fecha)
SELECT 'VENTA', s.id_sabor, -333, d.id_pedido, c.fecha
FROM detalle_pedido_sabor s JOIN detalle_pedido d USING (id_detalle) JOIN carga c ON c.id = d.id_pedido;
COMMIT;
ANALYZE;
