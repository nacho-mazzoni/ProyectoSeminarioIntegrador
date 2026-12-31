# Frontend: identidad visual, diseño y backoffice — detalle para agentes

> Movido sin cambios desde `AGENTS.md` (31 dic 2026). Las reglas que valen siempre siguen en `AGENTS.md`.

## Identidad visual — Rumba Habana (Manual de Marca v1.0)

El manual y las imágenes originales viven **fuera del repo**, en `../Marca/` (carpeta hermana de este proyecto).
`npm run brand` (en `heladeria-web/`) los procesa: recorta las poses con fondo transparente, hace las expresiones
circulares, escribe `public/brand/*.webp`, `src/app/icon.png`, `src/app/apple-icon.png` y
`src/lib/brand-assets.generated.ts` (tamaños reales; **no editar a mano**). Necesita `sharp` (devDependency).

| Rol | Color | HEX |
|---|---|---|
| Chocolate (texto, logotipo, botones) | `--chocolate` | #573522 |
| Crema (fondo principal) | `--crema` | #EBDCC2 |
| Crema clara (tarjetas, derivado) | `--crema-claro` | #F6EFE0 |
| Caramelo (acentos, bandas, trama Toldo) | `--caramelo` | #BD8B5A |
| Dorado (ornamentos, "pendiente") | `--dorado` | #D4B77E |
| Pistacho (frescura: "nuevo", "disponible", "cuadra") | `--pistacho` | #C8D48F |
| Terracota (**solo** errores, cancelaciones, borrados y "no cuadra") | `--terracota` | #9C4429 |

- **Texto:** solo chocolate o crema (nunca caramelo/dorado/pistacho como color de párrafo). Todos los pares de texto
  usados cumplen AA (≥ 4,5:1). El terracota se oscureció de #A3492F a #9C4429 para llegar a 4,5:1 sobre la crema.
- **Tipografías:** Playfair Display (títulos de la tienda), **DM Sans** (texto y toda la UI del backoffice),
  **Yellowtail** (`font-script`, solo logotipo y énfasis de ≥ 14 pt, nunca párrafos). Cargadas en `layout.tsx`.
- **Rumbín** (la mascota): `components/brand/Rumbin.tsx` (poses y expresiones, no se recolorea ni se estira) y
  `components/brand/Logo.tsx` (horizontal/vertical/isotipo/texto, `sobreOscuro`). Aparece en el hero, estados vacíos
  de la tienda (`EmptyState rumbin="…"`), confirmación de pedido, 404 y login.
- **Vitrina del inicio:** los 14 sabores disponibles más pedidos (`GET /api/sabores/mas-pedidos`), 2 filas de 7 en escritorio; sin ventas van por nombre.
- **Colores de sabores** (`sabor.color` elegido en el panel o, si es NULL, `--sabor-*` por nombre en `lib/sabor-color.ts`): solo para representar un sabor (vitrina, `/sabores`, tarjetas), nunca en la interfaz.
- **Nombres de categorías en la tienda:** `lib/tipos-helado.ts` las renombra y agrupa (Individuales / Para compartir) solo en el front; el panel y la base conservan los originales. Se reconocen por palabras del nombre.
- **Sabores** (`/sabores`): mosaico continuo desde 768 px (`SaboresMosaico`) y lista de nombres por categoría en el celular (`SaboresLista`). Las imágenes son texturas generadas con `npm run sabores` y se registran en `lib/sabor-images.ts` (ahí se cambian por fotos reales); un sabor sin imagen usa la textura neutra teñida con su color. Desde el panel se elige color y agregados (vetas, fruta, chips); si hay algo elegido, manda sobre el nombre y la imagen (`SaborFondo`).
- **Trama "Toldo"** (`.toldo`, rayas caramelo/crema): recurso de sección (banda sobre el footer).
- **Estilo:** cálido, premium, minimalista, artesanal. Sin neones, sin degradés ni sombras sobre el logo.
- Faltan las fotos propias de producto (`public/assets/productos/*.webp`).

---

## Rendimiento y diseño (rediseño del frontend)

- **Velocidad:** `services/api.ts` aplica timeout de 15 s a todo `fetch` (`http()`); `QueryClient` con `staleTime` de 5 min y sin refetch al enfocar la ventana (el mostrador sí refresca stock cada 30 s). Imágenes en WebP (`public/assets/**/*.webp`, ~100 KB c/u). `loading.tsx` en las rutas principales. Prefetch del detalle al pasar el mouse por `ProductCard`. Optimistic updates en disponibilidad de productos y activación de usuarios. `Button` acepta `loading` (spinner + deshabilitado).
- **Auth:** si hay token y usuario en `localStorage`, `isReady` es `true` de inmediato y el token se verifica en segundo plano (evita la cascada `/auth/me` → consultas).
- **Sistema de diseño** (`globals.css`): escala `text-display` > `text-headline` > `text-title`, `eyebrow` (+ `eyebrow-rule`), ritmo vertical `section`, animaciones `animate-fade-up` (+ `stagger` con `--delay`), `animate-fade-in`, `animate-pop`, y tokens de movimiento (`--ease-out-expo`, `--duration-*`). Todo respeta `prefers-reduced-motion`. Usar estas clases en vez de tamaños sueltos.
- **Mostrador:** `/` enfoca el buscador, `Enter` dentro del buscador agrega el primer resultado, `Enter` cobra, `Esc` cancela la venta.

---

## Backoffice "modo operativo"

- `app/admin/layout.tsx` pone `data-surface="backoffice"` en `<body>`: radios compactos, DM Sans en todo, sin animaciones
  de entrada y números tabulares (`[data-surface="backoffice"]` en `globals.css`). Hay que usarlo también en diálogos
  y paneles, que se montan fuera del layout, por eso va en el `body`.
- Admin: barra lateral colapsable (240/64 px, estado en `localStorage`), cabecera compacta y paleta de comandos
  (`Ctrl/⌘ K`: navega y busca pedidos → `/admin/pedidos?q=`). Cajero: `CajeroBar` sin barra lateral.
  Los enlaces por rol salen de `components/admin/nav.ts`.
- Componentes comunes: `admin/DataTable` (búsqueda, orden, paginación, encabezado fijo), `admin/EditableMonto`
  (precio editable en la fila: clic, Enter guarda, Esc cancela), `shared/StatusBadge` (tonos `ok/pendiente/curso/error/
  neutro` con la paleta de marca; el color nunca va solo, siempre con texto).
- **Pantallas:** el personal usa tablet y los clientes, celular. Los controles de `components/ui` crecen a 40–44 px con
  `pointer-coarse:` (no fijar alturas menores a mano) y los `<kbd>` se ocultan al tacto. En el celular `DataTable`
  muestra cada fila como tarjeta: la primera columna es el título. Lo cuida `e2e/responsive.spec.ts`.
- Seguridad: las rutas se protegen en `SecurityConfig` (los `@PreAuthorize` de los controladores **no** están
  activos porque no hay `@EnableMethodSecurity`: no confiar en ellos).
