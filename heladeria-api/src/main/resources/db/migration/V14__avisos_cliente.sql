-- Avisos al cliente (plan_avisos_cliente.md): seguimiento en vivo, email, WhatsApp manual,
-- notificaciones push y, opcional, WhatsApp automatico con la Cloud API.
--   * notificacion_enviada suma los canales del cliente y sus tipos de aviso. La clave unica
--     (id_pedido, canal, tipo) sigue haciendo que cada aviso salga una sola vez.
--       canal: EMAIL | PUSH | WHATSAPP (Cloud API, automatico) | WHATSAPP_MANUAL (lo manda el staff)
--       tipo:  ACEPTADO | LISTO | EN_CAMINO | CANCELADO
--     id_usuario: quien mando un aviso manual (WhatsApp desde el panel).
--   * cliente: WhatsApp normalizado (E.164) y las preferencias de avisos.
--   * push_suscripcion: suscripciones Web Push del navegador de cada cliente.

ALTER TABLE public.notificacion_enviada DROP CONSTRAINT notificacion_enviada_canal_check;
ALTER TABLE public.notificacion_enviada ADD CONSTRAINT notificacion_enviada_canal_check
    CHECK (canal IN ('PANTALLA', 'TELEGRAM', 'WHATSAPP', 'EMAIL', 'PUSH', 'WHATSAPP_MANUAL'));

ALTER TABLE public.notificacion_enviada DROP CONSTRAINT notificacion_enviada_tipo_check;
ALTER TABLE public.notificacion_enviada ADD CONSTRAINT notificacion_enviada_tipo_check
    CHECK (tipo IN ('NUEVO', 'ESCALADO', 'CERRADO', 'ACEPTADO', 'LISTO', 'EN_CAMINO', 'CANCELADO'));

ALTER TABLE public.notificacion_enviada
    ADD COLUMN id_usuario bigint REFERENCES public.usuario(id_usuario) ON DELETE SET NULL;

ALTER TABLE public.cliente ADD COLUMN telefono_whatsapp varchar(20);
ALTER TABLE public.cliente ADD CONSTRAINT cliente_telefono_whatsapp_check
    CHECK (telefono_whatsapp IS NULL OR telefono_whatsapp ~ '^\+[1-9][0-9]{7,14}$');
ALTER TABLE public.cliente ADD COLUMN acepta_avisos_email boolean NOT NULL DEFAULT true;
-- WhatsApp automatico: solo con consentimiento explicito (casilla en /account y en el checkout).
ALTER TABLE public.cliente ADD COLUMN acepta_whatsapp boolean NOT NULL DEFAULT false;
ALTER TABLE public.cliente ADD COLUMN acepta_whatsapp_en timestamp with time zone;

CREATE TABLE public.push_suscripcion (
    id_suscripcion  bigserial PRIMARY KEY,
    id_cliente      bigint       NOT NULL REFERENCES public.cliente(id_usuario) ON DELETE CASCADE,
    endpoint        text         NOT NULL,
    p256dh          varchar(200) NOT NULL,
    auth            varchar(100) NOT NULL,
    creada_en       timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT uq_push_suscripcion_endpoint UNIQUE (endpoint)
);
CREATE INDEX idx_push_suscripcion_cliente ON public.push_suscripcion (id_cliente);
