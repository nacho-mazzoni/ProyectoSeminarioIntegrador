-- Registro de gustos despues de la venta en mostrador.
--   * En el mostrador se cobra el tipo de helado y el cliente elige los gustos despues; el cajero los
--     registra cuando arma el helado y recien ahi se descuentan los gramos de los baldes.
--   * detalle_pedido_sabor.bochas: cuantas bochas (o partes, en los potes) lleva cada gusto de la linea.
--   * detalle_pedido.gustos_estado: NO_APLICA (la linea no consume sabores o ya trae los gustos, como en
--     los pedidos online), PENDIENTE (falta registrarlos), REGISTRADO u OMITIDO (sin descontar, con motivo).

ALTER TABLE public.detalle_pedido_sabor
    ADD COLUMN bochas integer DEFAULT 1 NOT NULL;

ALTER TABLE public.detalle_pedido_sabor
    ADD CONSTRAINT detalle_pedido_sabor_bochas_check CHECK (bochas > 0);

ALTER TABLE public.detalle_pedido
    ADD COLUMN gustos_estado varchar(12) DEFAULT 'NO_APLICA' NOT NULL,
    ADD COLUMN gustos_nota   text,
    ADD COLUMN gustos_fecha  timestamp with time zone;

ALTER TABLE public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_gustos_estado_check
    CHECK (gustos_estado IN ('NO_APLICA', 'PENDIENTE', 'REGISTRADO', 'OMITIDO'));

-- Omitir exige motivo.
ALTER TABLE public.detalle_pedido
    ADD CONSTRAINT detalle_pedido_gustos_omitido_nota_check
    CHECK (gustos_estado <> 'OMITIDO' OR (gustos_nota IS NOT NULL AND btrim(gustos_nota) <> ''));

-- Cola de pendientes del mostrador.
CREATE INDEX idx_detalle_gustos_pendientes ON public.detalle_pedido USING btree (id_detalle)
    WHERE gustos_estado = 'PENDIENTE';
