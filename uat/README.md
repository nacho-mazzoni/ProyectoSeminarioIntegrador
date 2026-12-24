# Pruebas de aceptación (UAT) en esta PC

Entorno para que la heladería pruebe el sistema con **su catálogo real**, sin cobros ni facturas de verdad. Está
separado de desarrollo y de las E2E: tiene su propia base, que se conserva al apagarlo.

| | |
|---|---|
| Tienda y panel | http://localhost:3200 |
| Mails que recibiría el cliente | http://localhost:8026 |
| Administrador | `admin@heladeria.com` / `admin123` |
| Cajero | `cajero@heladeria.com` / `cajero123` |
| Cliente | `cliente@test.com` / `password123` |

## Primera vez

Con Docker Desktop abierto, desde la raíz del repo:

```bash
node uat/uat.mjs levantar     # construye, levanta y crea los usuarios (unos minutos)
#   ...copiar uat/plantillas a uat/datos y completar con los datos reales...
node uat/uat.mjs cargar       # valida las planillas y carga el catálogo
node uat/uat.mjs guardar      # guarda el punto de partida ("inicial")
```

Después: `volver` deja la base como en el punto de partida (antes guarda la actual como `antes-de-volver`), `bajar`
apaga sin perder datos y `levantar` también sirve para actualizar a la última versión del código.
Las copias quedan en `backups/uat/`. Para borrar todo: `docker compose -f docker-compose.uat.yml down -v`.

## Planillas

Un CSV por hoja, con estos nombres. `uat/datos/` no se sube al repo. Excel (`Guardar como → CSV`) y Google Sheets sirven
los dos. Los precios se pueden escribir `12500`, `12.500` o `$ 12.500,50`.

| Archivo | Columnas (**obligatorias** en negrita) |
|---|---|
| `categorias.csv` | **nombre**, elige_sabores (si/no) |
| `sabores.csv` | **nombre**, gramos_balde (5000 si está vacío), stock_baldes, minimo_baldes (alerta), color (`#RRGGBB`; vacío = automático), vetas, fruta, chips (si/no) |
| `productos.csv` | **nombre**, **categoria**, **precio**, **stock** (unidades o envases), max_sabores, gramos_pote (potes), max_bochas + gramos_bocha + precio_bocha_extra (cucuruchos y vasitos), sabores (separados por `\|`; vacío = todos) |
| `adicionales.csv` | **nombre**, **precio** |
| `zonas.csv` | **nombre**, **costo** |
| `promociones.csv` | **codigo**, **descuento** (%), descripcion, desde, hasta (`31/01/2027`) |

- Si hay un error, muestra **todos** con archivo y línea, y no carga nada.
- Se puede repetir: lo que ya existe se actualiza **por nombre**, incluidos los colores elegidos en el panel. No borra nada
  y no cambia el stock de lo ya cargado (para eso, el panel).
- Los gramos y las bochas de un producto ya cargado no se pueden cambiar. Para corregirlos: `volver` a una copia anterior.
- La tienda reconoce la categoría por palabras del nombre: "pote", "palito", "cucurucho", "vasito", "postre".

## Qué es distinto de producción

- **Mercado Pago:** en su lugar aparece una pantalla para aprobar o rechazar el pago. Falta probar aparte el pago real (M-01).
- **ARCA:** solo homologación. Sin certificado, las facturas quedan pendientes.
- **Telegram y WhatsApp:** apagados, para no avisar al grupo real.
- **Solo se abre desde esta PC.** Para probar desde un celular hace falta otro entorno (VPS).

El recorrido de prueba está en [guion.md](guion.md).
