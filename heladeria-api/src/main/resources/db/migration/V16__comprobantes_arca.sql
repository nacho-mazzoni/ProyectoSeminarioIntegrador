-- Facturacion, parte 2 (plan_facturacion_y_fichaje.md): comprobantes electronicos de ARCA.
--   * comprobante: una factura (A/B) por pedido y, si se cancela un pedido facturado, una nota de
--     credito (A/B) asociada. Nunca se borra un comprobante autorizado.
--       estado: PENDIENTE  (a emitir; tambien si ARCA no responde: se reintenta)
--               ENVIANDO   (numero reservado y pedido a ARCA sin respuesta segura: antes de reintentar
--                           se consulta si ARCA lo autorizo, asi nunca se factura dos veces)
--               AUTORIZADO (tiene CAE)
--               RECHAZADO  (ARCA lo rechazo; se puede reintentar con otros datos del receptor)
--               ANULADO    (el pedido se cancelo antes de emitirlo: nunca llego a ARCA)
--     cbte_tipo es el codigo de ARCA: 1 Factura A, 6 Factura B, 3 Nota de credito A, 8 Nota de credito B.
--     doc_tipo: 80 CUIT, 96 DNI, 99 consumidor final sin identificar.
--     condicion_iva_receptor (codigo de ARCA): 1 IVA Resp. Inscripto, 4 Exento, 5 Consumidor final, 6 Monotributo.
--   * arca_ticket_acceso: el ticket del WSAA (token y sign, ~12 h). Se guarda en la base porque ARCA
--     rechaza pedir otro mientras el anterior siga vigente (por ejemplo, despues de reiniciar la API).

CREATE TABLE public.comprobante (
    id_comprobante          bigserial PRIMARY KEY,
    id_pedido               bigint        NOT NULL REFERENCES public.pedido(id_pedido),
    tipo                    varchar(20)   NOT NULL,
    cbte_tipo               integer       NOT NULL,
    punto_venta             integer       NOT NULL,
    numero                  bigint,
    fecha                   date,
    ambiente                varchar(15)   NOT NULL,
    importe_total           numeric(12,2) NOT NULL,
    importe_neto            numeric(12,2) NOT NULL,
    importe_iva             numeric(12,2) NOT NULL,
    doc_tipo                integer       NOT NULL,
    doc_nro                 bigint        NOT NULL DEFAULT 0,
    condicion_iva_receptor  integer       NOT NULL,
    receptor_nombre         varchar(150),
    cae                     varchar(14),
    cae_vencimiento         date,
    estado                  varchar(15)   NOT NULL DEFAULT 'PENDIENTE',
    intentos                integer       NOT NULL DEFAULT 0,
    proximo_intento         timestamp with time zone NOT NULL DEFAULT now(),
    ultimo_error            varchar(1000),
    observaciones           varchar(1000),
    id_comprobante_asociado bigint REFERENCES public.comprobante(id_comprobante),
    id_solicitado_por       bigint REFERENCES public.usuario(id_usuario),
    created_at              timestamp with time zone NOT NULL DEFAULT now(),
    updated_at              timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT comprobante_tipo_check CHECK (tipo IN ('FACTURA_A', 'FACTURA_B', 'NOTA_CREDITO_A', 'NOTA_CREDITO_B')),
    CONSTRAINT comprobante_cbte_tipo_check CHECK (cbte_tipo IN (1, 3, 6, 8)),
    CONSTRAINT comprobante_estado_check CHECK (estado IN ('PENDIENTE', 'ENVIANDO', 'AUTORIZADO', 'RECHAZADO', 'ANULADO')),
    CONSTRAINT comprobante_ambiente_check CHECK (ambiente IN ('HOMOLOGACION', 'PRODUCCION')),
    CONSTRAINT comprobante_doc_tipo_check CHECK (doc_tipo IN (80, 96, 99)),
    CONSTRAINT comprobante_importes_check CHECK (importe_total > 0 AND importe_neto + importe_iva = importe_total),
    CONSTRAINT comprobante_autorizado_check CHECK (estado <> 'AUTORIZADO'
        OR (cae IS NOT NULL AND cae_vencimiento IS NOT NULL AND numero IS NOT NULL AND fecha IS NOT NULL)),
    CONSTRAINT comprobante_nc_asociada_check CHECK ((tipo LIKE 'NOTA_CREDITO%') = (id_comprobante_asociado IS NOT NULL))
);

-- Un numero de ARCA se usa una sola vez por ambiente, punto de venta y tipo.
CREATE UNIQUE INDEX uq_comprobante_numero ON public.comprobante (ambiente, punto_venta, cbte_tipo, numero)
    WHERE numero IS NOT NULL;
-- Una sola factura y una sola nota de credito por pedido (reintentar reusa la misma fila).
CREATE UNIQUE INDEX uq_comprobante_factura_pedido ON public.comprobante (id_pedido)
    WHERE tipo LIKE 'FACTURA%';
CREATE UNIQUE INDEX uq_comprobante_nc_pedido ON public.comprobante (id_pedido)
    WHERE tipo LIKE 'NOTA_CREDITO%';
CREATE INDEX idx_comprobante_a_emitir ON public.comprobante (proximo_intento)
    WHERE estado IN ('PENDIENTE', 'ENVIANDO');
CREATE INDEX idx_comprobante_estado_fecha ON public.comprobante (estado, created_at);

CREATE TABLE public.arca_ticket_acceso (
    servicio    varchar(30)  NOT NULL,
    ambiente    varchar(15)  NOT NULL,
    token       text         NOT NULL,
    sign        text         NOT NULL,
    vence       timestamp with time zone NOT NULL,
    PRIMARY KEY (servicio, ambiente)
);
