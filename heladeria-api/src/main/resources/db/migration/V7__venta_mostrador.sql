-- Venta en mostrador (fase 1).
--   * pedido.canal distingue las ventas online de las del mostrador (todo lo existente es ONLINE).
--   * pedido.id_cliente admite NULL: el mostrador vende a consumidores finales sin cuenta.
--   * pedido.id_vendedor guarda quien cobro la venta en el mostrador.
--   * pago.monto_recibido guarda lo que entrego el cliente, para calcular el vuelto.
--   * pago.metodo_pago suma debito, credito y transferencia (cobros del mostrador).

ALTER TABLE public.pedido
    ADD COLUMN canal varchar(20) DEFAULT 'ONLINE' NOT NULL;

ALTER TABLE public.pedido
    ADD CONSTRAINT pedido_canal_check CHECK (canal IN ('ONLINE', 'MOSTRADOR'));

ALTER TABLE public.pedido ALTER COLUMN id_cliente DROP NOT NULL;

ALTER TABLE public.pedido ADD COLUMN id_vendedor bigint;

ALTER TABLE public.pedido
    ADD CONSTRAINT fk_pedido_vendedor
    FOREIGN KEY (id_vendedor) REFERENCES public.usuario(id_usuario);

-- Un pedido online siempre tiene cliente; una venta de mostrador siempre tiene vendedor.
ALTER TABLE public.pedido
    ADD CONSTRAINT pedido_online_con_cliente_check CHECK (canal <> 'ONLINE' OR id_cliente IS NOT NULL);

ALTER TABLE public.pedido
    ADD CONSTRAINT pedido_mostrador_con_vendedor_check CHECK (canal <> 'MOSTRADOR' OR id_vendedor IS NOT NULL);

CREATE INDEX idx_pedido_canal_fecha ON public.pedido USING btree (canal, fecha);
CREATE INDEX idx_pedido_vendedor ON public.pedido USING btree (id_vendedor);

ALTER TABLE public.pago ADD COLUMN monto_recibido numeric(10,2);

ALTER TABLE public.pago
    ADD CONSTRAINT pago_monto_recibido_check CHECK (monto_recibido IS NULL OR monto_recibido >= monto);

-- Valores que ya usa la aplicacion + los nuevos del mostrador.
ALTER TABLE public.pago
    ADD CONSTRAINT pago_metodo_pago_check
    CHECK (metodo_pago IN ('efectivo', 'mercado_pago', 'debito', 'credito', 'transferencia'));
