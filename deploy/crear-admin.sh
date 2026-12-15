#!/usr/bin/env bash
# Crea un usuario administrador en la base de producción (el panel no permite crear administradores).
# Uso, en el servidor y desde la carpeta del repo:  ./deploy/crear-admin.sh
#
# Pide email y contraseña por teclado: la contraseña no queda en el disco ni en el historial.
# En una base vacía también crea el esquema (Flyway corre antes). Se puede usar más adelante
# para sumar otro administrador.
set -euo pipefail
cd "$(dirname "$0")/.."

dc() { docker compose -f docker-compose.prod.yml "$@"; }

read -rp "Email del administrador: " ADMIN_INICIAL_EMAIL
read -rsp "Contraseña (mínimo 8 caracteres, letras y números): " clave; echo
read -rsp "Repetí la contraseña: " repetida; echo
if [[ "$clave" != "$repetida" ]]; then
  echo "Las contraseñas no coinciden." >&2
  exit 1
fi
export ADMIN_INICIAL_EMAIL
export ADMIN_INICIAL_PASSWORD="$clave"
unset clave repetida

echo "Levantando la base..."
dc up -d --wait postgres

echo "Creando el administrador (la primera vez compila la API y tarda unos minutos)..."
# Modo de una sola vez: sin servidor web, sin tareas programadas y sin leer Telegram (así no le
# disputa los botones a la API que está corriendo). Termina solo.
if dc run --rm --no-deps \
    -e ADMIN_INICIAL_EMAIL -e ADMIN_INICIAL_PASSWORD \
    backend \
    --spring.main.web-application-type=none \
    --app.jobs.enabled=false \
    --app.telegram.polling=false \
    --logging.level.root=WARN \
    --logging.level.com.seminario.heladeria.config.AdminInicialRunner=INFO; then
  echo "Listo: ya podés iniciar sesión con $ADMIN_INICIAL_EMAIL."
else
  echo "No se creó el administrador (el motivo está arriba)." >&2
  exit 1
fi
