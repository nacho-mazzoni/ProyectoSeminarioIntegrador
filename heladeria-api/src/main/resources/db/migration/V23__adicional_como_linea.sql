-- Un adicional es una linea propia del pedido, con su cantidad ("1 kilo y 4 vasitos"): deja de colgar de un producto.
--   * Cada linea es de un producto o de un adicional, nunca de los dos.
--   * detalle_pedido_adicional queda para los pedidos anteriores.
ALTER TABLE public.detalle_pedido ALTER COLUMN id_producto DROP NOT NULL;
ALTER TABLE public.detalle_pedido ADD COLUMN id_adicional bigint;
ALTER TABLE public.detalle_pedido
    ADD CONSTRAINT fk_detalle_adicional FOREIGN KEY (id_adicional) REFERENCES public.adicional(id_adicional);
ALTER TABLE public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_producto_o_adicional_check CHECK (num_nonnulls(id_producto, id_adicional) = 1);
