-- Venta en mostrador sin gustos.
--   * En el mostrador se cobra el tipo de helado antes de que el cliente elija los gustos, asi que la
--     cantidad de bochas (que define el precio de cucuruchos y vasitos) ya no puede salir de la
--     cantidad de sabores: se guarda en la propia linea.
--   * NULL en las lineas de productos que no se venden por bocha y en los pedidos anteriores.

ALTER TABLE public.detalle_pedido
    ADD COLUMN cantidad_bochas integer;

ALTER TABLE public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_cantidad_bochas_check CHECK (cantidad_bochas IS NULL OR cantidad_bochas > 0);

-- Pedidos existentes de productos por bocha: una bocha por sabor elegido.
UPDATE public.detalle_pedido d
   SET cantidad_bochas = s.total
  FROM (SELECT id_detalle, count(*)::integer AS total FROM public.detalle_pedido_sabor GROUP BY id_detalle) s,
       public.producto p
 WHERE s.id_detalle = d.id_detalle
   AND p.id_producto = d.id_producto
   AND p.max_bochas IS NOT NULL;
