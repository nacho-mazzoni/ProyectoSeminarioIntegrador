-- El stock de envases nunca puede quedar negativo, tampoco por un UPDATE hecho fuera de la aplicación
-- (sabor.stock_gramos ya tenía su control desde V8).
ALTER TABLE public.producto
    ADD CONSTRAINT producto_stock_envases_check CHECK (stock_envases >= 0);
