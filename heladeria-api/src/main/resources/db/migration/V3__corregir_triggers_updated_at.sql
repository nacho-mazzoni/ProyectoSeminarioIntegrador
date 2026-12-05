-- Estas tres tablas tenian el trigger generico trigger_set_updated_at() pero NO tienen columna
-- updated_at, asi que cualquier UPDATE fallaba con: record "new" has no field "updated_at".
-- Ejemplos: cambiar la cantidad de un item del carrito o corregir estados del historial.
DROP TRIGGER IF EXISTS trg_carrito_item_updated_at ON public.carrito_item;
DROP TRIGGER IF EXISTS trg_detalle_pedido_updated_at ON public.detalle_pedido;
DROP TRIGGER IF EXISTS trg_historial_estado_updated_at ON public.historial_estado;
