-- Usuarios de demo: mismas contraseñas con el costo de bcrypt que usa la aplicación (10, estaban en 12).
-- Solo si nadie las cambió.
UPDATE public.usuario SET clave = '$2a$10$3.JptdItW2inFkumMYm4j.9cBYV3s9gp3vvnawS/MZcweTg5ipeb.'
 WHERE email = 'admin@heladeria.com' AND clave = '$2a$12$C4SEEWTx7zNjjMDsp.wZKuXzTJHJqcreTK.PAg9ONHpmI6nNQJQVK';
UPDATE public.usuario SET clave = '$2a$10$yyV9xmSwWA4cFrD/Lnhzvu9H7raEQHW42I6x/PP6NLZsOSYBimWO.'
 WHERE email = 'cliente@test.com' AND clave = '$2a$12$U.TCGKZeKfFyhRtChxNtqO7BFM83skj6oejDU6.FKzGOA33taM2Pe';
