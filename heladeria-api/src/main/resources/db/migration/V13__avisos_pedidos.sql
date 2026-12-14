-- Avisos de pedidos online (plan_avisos_pedidos.md).
--   * notificacion_enviada: un registro por pedido, canal y tipo de aviso. La clave unica hace
--     idempotente el aviso (un webhook de Mercado Pago repetido no manda dos mensajes) y guarda el
--     id del mensaje externo (Telegram) para editarlo despues ("Tomado por ...").
--       canal: PANTALLA (backoffice por SSE) | TELEGRAM | WHATSAPP (feature futura)
--       tipo:  NUEVO (pedido listo para preparar) | ESCALADO (nadie lo tomo a tiempo) | CERRADO (se tomo o avanzo)
--       estado: PENDIENTE (reservado, enviando) | ENVIADO | FALLIDO | OMITIDO (canal sin configurar)
--   * pedido.id_tomado_por / tomado_en: quien se hizo cargo de un pedido online. Apaga el aviso en
--     todas las pantallas y en Telegram.

CREATE TABLE public.notificacion_enviada (
    id_notificacion     bigserial PRIMARY KEY,
    id_pedido           bigint       NOT NULL REFERENCES public.pedido(id_pedido) ON DELETE CASCADE,
    canal               varchar(20)  NOT NULL,
    tipo                varchar(20)  NOT NULL,
    id_mensaje_externo  varchar(100),
    estado              varchar(20)  NOT NULL DEFAULT 'PENDIENTE',
    fecha               timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT notificacion_enviada_canal_check CHECK (canal IN ('PANTALLA', 'TELEGRAM', 'WHATSAPP')),
    CONSTRAINT notificacion_enviada_tipo_check CHECK (tipo IN ('NUEVO', 'ESCALADO', 'CERRADO')),
    CONSTRAINT notificacion_enviada_estado_check CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO', 'OMITIDO')),
    CONSTRAINT uq_notificacion_pedido_canal_tipo UNIQUE (id_pedido, canal, tipo)
);
CREATE INDEX idx_notificacion_canal_tipo_fecha ON public.notificacion_enviada (canal, tipo, fecha);

ALTER TABLE public.pedido ADD COLUMN id_tomado_por bigint REFERENCES public.usuario(id_usuario);
ALTER TABLE public.pedido ADD COLUMN tomado_en timestamp with time zone;
ALTER TABLE public.pedido ADD CONSTRAINT pedido_tomado_completo_check
    CHECK ((id_tomado_por IS NULL) = (tomado_en IS NULL));
