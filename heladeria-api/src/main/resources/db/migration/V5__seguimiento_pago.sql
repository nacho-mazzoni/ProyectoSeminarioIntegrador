-- Numero de seguimiento del pedido y link de pago de Mercado Pago.
-- Origen: infra/postgres/migrations/V2__seguimiento_pago.sql (main), adaptado a Flyway.

ALTER TABLE public.pedido ADD COLUMN numero_seguimiento varchar(40);

UPDATE public.pedido
SET numero_seguimiento = 'RH-' || to_char(COALESCE(fecha, now()), 'YYYYMMDD') || '-' || lpad(id_pedido::text, 4, '0')
WHERE numero_seguimiento IS NULL;

ALTER TABLE public.pedido ALTER COLUMN numero_seguimiento SET NOT NULL;

ALTER TABLE public.pedido
    ADD CONSTRAINT pedido_numero_seguimiento_key UNIQUE (numero_seguimiento);

ALTER TABLE public.pago ADD COLUMN init_point varchar(500);
