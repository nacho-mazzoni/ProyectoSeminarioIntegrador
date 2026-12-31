-- "Ya transferi": el cliente avisa que mando la transferencia y el local recibe el aviso (pantalla y Telegram).
-- Nada se cancela ni se confirma solo: siempre decide una persona mirando la cuenta.
--   * pago.transferencia_avisada_en: el cliente dice que ya transfirio. Se borra si el local todavia no la ve.
--   * pago.transferencia_no_vista_en: el local la busco y no estaba. Se borra cuando el cliente vuelve a avisar.
--   * notificacion_enviada.tipo: TRANSF_AVISADA | TRANSF_ESCALADA (nadie la reviso) | TRANSF_CERRADA (se reviso)
--     para el local, y TRANSF_NO_VISTA para el cliente.
ALTER TABLE public.pago ADD COLUMN transferencia_avisada_en timestamp with time zone;
ALTER TABLE public.pago ADD COLUMN transferencia_no_vista_en timestamp with time zone;

CREATE INDEX idx_pago_transferencia_a_revisar ON public.pago (transferencia_avisada_en)
    WHERE transferencia_avisada_en IS NOT NULL AND estado_pago = 'pendiente';

ALTER TABLE public.notificacion_enviada DROP CONSTRAINT notificacion_enviada_tipo_check;
ALTER TABLE public.notificacion_enviada ADD CONSTRAINT notificacion_enviada_tipo_check
    CHECK (tipo IN ('NUEVO', 'ESCALADO', 'CERRADO', 'ACEPTADO', 'LISTO', 'EN_CAMINO', 'CANCELADO',
                    'TRANSF_AVISADA', 'TRANSF_ESCALADA', 'TRANSF_CERRADA', 'TRANSF_NO_VISTA'));
