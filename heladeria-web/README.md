# heladeria-web

Tienda y panel de Rumba Habana: Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS 4, shadcn/ui y TanStack Query.
La visión general está en el [README principal](../README.md); las reglas de diseño, en [AGENTS.md](../AGENTS.md).

```bash
npm ci
npm run dev        # http://localhost:3000, con la API en NEXT_PUBLIC_API_URL (.env.local)
```

| Comando | Para qué |
|---|---|
| `npm run build` | Compilación de producción |
| `npm run lint` · `npm test` | ESLint · Vitest (`src/lib/*.test.ts`) |
| `npm run e2e:stack` · `e2e` · `e2e:report` · `e2e:down` | Pruebas de punta a punta con Playwright |
| `npm run brand` · `npm run sabores` | Regenera las imágenes de marca y las texturas de sabores |
| `npm run vapid` | Genera las claves de las notificaciones push |

| Carpeta | Contenido |
|---|---|
| `src/app` | Pantallas: tienda en la raíz, panel en `admin/` |
| `src/components` | Componentes (`ui/` es shadcn; `brand/`, el logo y Rumbín) |
| `src/services/api.ts` | Único acceso a la API (sesión, tiempo máximo, avisos en vivo) |
| `src/lib` | Reglas que replican las del servidor, con sus pruebas |

La política de seguridad del navegador (CSP) está en `next.config.ts` y solo se aplica en producción.
