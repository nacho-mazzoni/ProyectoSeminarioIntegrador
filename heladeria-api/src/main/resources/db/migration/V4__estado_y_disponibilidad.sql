-- Estados oficiales de pedido y baja logica de productos.
-- Origen: infra/postgres/migrations/V1__estado_y_disponibilidad.sql (main), adaptado a Flyway.

ALTER TABLE public.producto
    ADD COLUMN IF NOT EXISTS activo boolean DEFAULT true NOT NULL;

-- Historial con estados del flujo anterior -> estados oficiales, para que el CHECK no falle
-- en bases existentes:
--   CONFIRMADO          -> PAGADO
--   LISTO_PARA_RETIRAR  -> LISTO_PARA_RETIRO
--   LISTO_PARA_ENVIO    -> EN_PREPARACION   (el flujo nuevo pasa de preparacion a EN_CAMINO)
--   FINALIZADO          -> ENTREGADO
UPDATE public.historial_estado SET estado = 'PAGADO'            WHERE estado = 'CONFIRMADO';
UPDATE public.historial_estado SET estado = 'LISTO_PARA_RETIRO' WHERE estado = 'LISTO_PARA_RETIRAR';
UPDATE public.historial_estado SET estado = 'EN_PREPARACION'    WHERE estado = 'LISTO_PARA_ENVIO';
UPDATE public.historial_estado SET estado = 'ENTREGADO'         WHERE estado = 'FINALIZADO';

ALTER TABLE public.historial_estado
    ADD CONSTRAINT historial_estado_estado_check
    CHECK (estado IN ('PENDIENTE', 'PAGADO', 'RECHAZADO', 'EN_PREPARACION',
                      'LISTO_PARA_RETIRO', 'EN_CAMINO', 'ENTREGADO', 'CANCELADO'));
