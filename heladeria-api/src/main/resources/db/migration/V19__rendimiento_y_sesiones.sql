-- 1) Último estado de cada pedido: lo piden el panel, los reportes y el inicio (sabores más pedidos).
--    Con este índice sale sin leer ni ordenar todo el historial. Reemplaza al de id_pedido solo.
CREATE INDEX idx_historial_ultimo_estado
    ON public.historial_estado USING btree (id_pedido, fecha_hora DESC, id_hist DESC) INCLUDE (estado);
DROP INDEX IF EXISTS public.idx_historial_pedido;

-- Entregas: ENTREGADO es un estado final, los reportes leen directo esa fila (una por pedido).
CREATE INDEX idx_historial_entregado
    ON public.historial_estado USING btree (fecha_hora) INCLUDE (id_pedido) WHERE estado = 'ENTREGADO';

-- 2) Cambiar la contraseña cierra las sesiones abiertas: cada token lleva la versión con la que se emitió.
ALTER TABLE public.usuario ADD COLUMN version_sesion integer NOT NULL DEFAULT 0;
