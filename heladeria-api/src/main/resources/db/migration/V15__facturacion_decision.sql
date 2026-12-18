-- Facturacion, parte 1 (plan_facturacion_y_fichaje.md): la decision de facturar cada venta.
-- Ninguna venta se factura sola: la persona que cobra (o que atiende un pedido online) elige.
--   pedido.facturacion:
--     PENDIENTE    nadie decidio todavia (pedidos online, hasta que alguien del staff elige)
--     SOLICITADA   se eligio facturar; falta emitir el comprobante en ARCA (parte 2)
--     EMITIDA      el comprobante ya tiene CAE (lo pone la parte 2)
--     SIN_FACTURA  se eligio no facturar; la venta queda registrada igual (caja, reportes, stock)
--                  y se puede facturar despues (pasa a SOLICITADA)
--     NULL         pedido anterior a la facturacion electronica: no se factura desde el sistema
--   pedido.id_facturacion_por / facturacion_en: quien tomo la ultima decision y cuando.

ALTER TABLE public.pedido ADD COLUMN facturacion varchar(20);
ALTER TABLE public.pedido ADD COLUMN id_facturacion_por bigint REFERENCES public.usuario(id_usuario);
ALTER TABLE public.pedido ADD COLUMN facturacion_en timestamp with time zone;

ALTER TABLE public.pedido ADD CONSTRAINT pedido_facturacion_check
    CHECK (facturacion IN ('PENDIENTE', 'SOLICITADA', 'EMITIDA', 'SIN_FACTURA'));

-- Toda decision tomada lleva quien y cuando.
ALTER TABLE public.pedido ADD CONSTRAINT pedido_facturacion_decidida_check
    CHECK (facturacion IS NULL OR facturacion = 'PENDIENTE'
           OR (id_facturacion_por IS NOT NULL AND facturacion_en IS NOT NULL));

-- Lo que falta resolver (decidir o emitir) se busca seguido; el resto no.
CREATE INDEX idx_pedido_facturacion_abierta ON public.pedido (facturacion)
    WHERE facturacion IN ('PENDIENTE', 'SOLICITADA');
