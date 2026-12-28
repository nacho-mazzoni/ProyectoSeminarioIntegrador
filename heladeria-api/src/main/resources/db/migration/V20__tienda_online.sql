-- Tienda online abierta o cerrada: se abre y se cierra con la caja, y se puede pausar a mano durante el turno.
-- Una fila por cambio: la ultima manda y queda registrado quien y cuando. Sin filas, esta cerrada.
CREATE TABLE public.tienda_online_cambio (
    id_cambio   bigserial PRIMARY KEY,
    abierta     boolean NOT NULL,
    id_usuario  bigint NOT NULL REFERENCES public.usuario(id_usuario),
    fecha       timestamp with time zone NOT NULL DEFAULT now()
);

-- Si se actualiza con la caja abierta, la tienda sigue recibiendo pedidos.
INSERT INTO public.tienda_online_cambio (abierta, id_usuario)
SELECT true, id_usuario_apertura FROM public.turno_caja WHERE fecha_cierre IS NULL;
