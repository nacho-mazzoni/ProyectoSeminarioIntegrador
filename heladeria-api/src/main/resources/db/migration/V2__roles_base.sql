-- Roles requeridos por la aplicacion (tambien en produccion).
-- Idempotente: en bases que ya los tienen no hace nada.

INSERT INTO public.rol (nombre_rol)
SELECT r.nombre
FROM (VALUES ('Administrador'), ('Cliente'), ('Cajero')) AS r(nombre)
WHERE NOT EXISTS (SELECT 1 FROM public.rol WHERE nombre_rol = r.nombre);
