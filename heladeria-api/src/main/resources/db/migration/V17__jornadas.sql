-- Fichaje del personal (parte 4): cada persona marca cuando empieza y cuando termina su jornada.
-- Independiente del turno de caja. La hora la pone siempre el servidor; solo un administrador
-- corrige, con motivo, y se guardan los valores originales.

CREATE TABLE public.jornada (
    id_jornada        bigserial PRIMARY KEY,
    id_usuario        bigint NOT NULL REFERENCES public.usuario(id_usuario),
    entrada           timestamp with time zone NOT NULL,
    salida            timestamp with time zone,
    -- Correccion o carga manual de un administrador.
    id_editada_por    bigint REFERENCES public.usuario(id_usuario),
    editada_en        timestamp with time zone,
    motivo_edicion    varchar(300),
    -- Lo que marco la persona antes de la primera correccion (NULL si nunca se corrigio o si se cargo a mano).
    entrada_original  timestamp with time zone,
    salida_original   timestamp with time zone,
    manual            boolean NOT NULL DEFAULT false,
    created_at        timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT jornada_salida_check CHECK (salida IS NULL OR salida > entrada),
    -- Toda edicion dice quien, cuando y por que.
    CONSTRAINT jornada_edicion_check CHECK (
        (id_editada_por IS NULL AND editada_en IS NULL AND motivo_edicion IS NULL)
        OR (id_editada_por IS NOT NULL AND editada_en IS NOT NULL
            AND motivo_edicion IS NOT NULL AND length(btrim(motivo_edicion)) > 0)),
    CONSTRAINT jornada_manual_check CHECK (NOT manual OR id_editada_por IS NOT NULL)
);

-- A lo sumo una jornada abierta por persona.
CREATE UNIQUE INDEX uq_jornada_abierta ON public.jornada (id_usuario) WHERE salida IS NULL;
CREATE INDEX idx_jornada_entrada ON public.jornada (entrada DESC);
CREATE INDEX idx_jornada_usuario_entrada ON public.jornada (id_usuario, entrada DESC);
