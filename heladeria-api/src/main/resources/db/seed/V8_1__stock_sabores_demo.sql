-- Datos de demo para el stock de sabores por peso (solo perfiles local y docker).

-- Potes: el helado del pote se reparte entre los sabores elegidos.
UPDATE public.producto SET gramos_por_unidad = 500  WHERE nombre = 'Pote 1/2 Kg';
UPDATE public.producto SET gramos_por_unidad = 1000 WHERE nombre = 'Pote 1 Kg';

-- Stock minimo de alerta: medio balde.
UPDATE public.sabor SET stock_minimo_gramos = 2500;

-- Cucurucho y vasito: cada bocha descuenta ~220 g de su sabor.
INSERT INTO public.categoria (nombre, requiere_sabores)
SELECT 'Cucurucho y Vasito', true
 WHERE NOT EXISTS (SELECT 1 FROM public.categoria WHERE nombre = 'Cucurucho y Vasito');

INSERT INTO public.producto (nombre, stock_envases, precio_base, max_sabores, max_bochas, precio_por_bocha,
                             gramos_por_bocha, id_categoria)
SELECT v.nombre, 100, v.precio_base, 3, 3, v.precio_por_bocha, 220,
       (SELECT id_categoria FROM public.categoria WHERE nombre = 'Cucurucho y Vasito')
  FROM (VALUES ('Cucurucho', 2200.00, 1800.00),
               ('Vasito',    2000.00, 1700.00)) AS v(nombre, precio_base, precio_por_bocha)
 WHERE NOT EXISTS (SELECT 1 FROM public.producto p WHERE p.nombre = v.nombre);

INSERT INTO public.producto_sabor (id_producto, id_sabor)
SELECT p.id_producto, s.id_sabor
  FROM public.producto p
  CROSS JOIN public.sabor s
 WHERE p.nombre IN ('Cucurucho', 'Vasito')
   AND s.id_sabor IN (1, 2, 3, 4, 6)
ON CONFLICT DO NOTHING;
