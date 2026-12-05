-- Turnos de caja con arqueo (fase 5B).
--   * turno_caja: apertura con el efectivo inicial y cierre con el efectivo contado. Un solo turno
--     abierto a la vez (indice unico parcial). Los importes los tipea siempre la persona en pantalla.
--   * retiro_caja: salidas de efectivo durante el turno (pago a proveedores, resguardo, etc.).
--   * pedido.id_turno: turno en el que se cobro una venta de mostrador (NULL en online y anteriores).

CREATE TABLE public.turno_caja (
    id_turno             bigserial PRIMARY KEY,
    id_usuario_apertura  bigint        NOT NULL REFERENCES public.usuario(id_usuario),
    fecha_apertura       timestamp with time zone NOT NULL DEFAULT now(),
    fondo_inicial        numeric(12,2) NOT NULL,
    id_usuario_cierre    bigint        REFERENCES public.usuario(id_usuario),
    fecha_cierre         timestamp with time zone,
    efectivo_esperado    numeric(12,2),
    efectivo_contado     numeric(12,2),
    diferencia           numeric(12,2),
    notas                varchar(500),
    CONSTRAINT turno_caja_fondo_check CHECK (fondo_inicial >= 0),
    CONSTRAINT turno_caja_contado_check CHECK (efectivo_contado IS NULL OR efectivo_contado >= 0),
    -- Un turno cerrado trae todos los datos del cierre; uno abierto, ninguno.
    CONSTRAINT turno_caja_cierre_completo_check CHECK (
        (fecha_cierre IS NULL AND id_usuario_cierre IS NULL AND efectivo_esperado IS NULL
            AND efectivo_contado IS NULL AND diferencia IS NULL)
        OR
        (fecha_cierre IS NOT NULL AND id_usuario_cierre IS NOT NULL AND efectivo_esperado IS NOT NULL
            AND efectivo_contado IS NOT NULL AND diferencia IS NOT NULL)),
    -- Si no cuadra, la explicacion es obligatoria.
    CONSTRAINT turno_caja_diferencia_notas_check CHECK (
        diferencia IS NULL OR diferencia = 0 OR (notas IS NOT NULL AND length(btrim(notas)) > 0))
);

-- A lo sumo un turno abierto.
CREATE UNIQUE INDEX uq_turno_caja_abierto ON public.turno_caja ((true)) WHERE fecha_cierre IS NULL;
CREATE INDEX idx_turno_caja_apertura ON public.turno_caja (fecha_apertura DESC);

CREATE TABLE public.retiro_caja (
    id_retiro   bigserial PRIMARY KEY,
    id_turno    bigint        NOT NULL REFERENCES public.turno_caja(id_turno),
    monto       numeric(12,2) NOT NULL,
    motivo      varchar(200)  NOT NULL,
    id_usuario  bigint        NOT NULL REFERENCES public.usuario(id_usuario),
    fecha       timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT retiro_caja_monto_check CHECK (monto > 0),
    CONSTRAINT retiro_caja_motivo_check CHECK (length(btrim(motivo)) > 0)
);
CREATE INDEX idx_retiro_caja_turno ON public.retiro_caja (id_turno);

ALTER TABLE public.pedido ADD COLUMN id_turno bigint REFERENCES public.turno_caja(id_turno);
CREATE INDEX idx_pedido_turno ON public.pedido (id_turno);
