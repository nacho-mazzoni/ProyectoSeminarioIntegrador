-- Usuario (administrador o cajero) que registro cada cambio de estado del pedido.
-- Origen: infra/postgres/migrations/V3__operador_historial.sql (main), adaptado a Flyway.

ALTER TABLE public.historial_estado ADD COLUMN id_usuario bigint;

ALTER TABLE public.historial_estado
    ADD CONSTRAINT fk_historial_estado_usuario
    FOREIGN KEY (id_usuario) REFERENCES public.usuario(id_usuario);
