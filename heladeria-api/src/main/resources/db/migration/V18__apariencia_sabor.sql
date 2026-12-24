-- Como se ve cada sabor en la tienda, elegido desde el panel. color NULL = automatico, segun el nombre.
ALTER TABLE public.sabor
    ADD COLUMN color     varchar(7),
    ADD COLUMN con_chips boolean NOT NULL DEFAULT false,
    ADD COLUMN con_vetas boolean NOT NULL DEFAULT false,
    ADD COLUMN con_fruta boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT sabor_color_check CHECK (color ~ '^#[0-9A-F]{6}$');
