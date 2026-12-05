-- Baja de las columnas obsoletas de sabor (reemplazadas en V8 por stock_gramos y gramos_por_balde).
-- La aplicacion no las lee ni las escribe desde V8.

ALTER TABLE public.sabor
    DROP COLUMN stock_baldes,
    DROP COLUMN cap_balde;
