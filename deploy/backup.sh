#!/usr/bin/env bash
# Copia de seguridad de la base de producción (formato custom de pg_dump, comprimido).
# Uso:  ./deploy/backup.sh            (lo corre cron todos los días, ver deploy/README.md)
#
# Variables opcionales (en el entorno, no en .env):
#   BACKUP_DIR     carpeta local de las copias          (por defecto ~/backups-rumba)
#   BACKUP_DIAS    días que se guardan en el servidor    (por defecto 14)
#   BACKUP_REMOTO  destino de rclone fuera del servidor  (p. ej. r2:rumba-backups). Vacío = solo local.
set -euo pipefail
cd "$(dirname "$0")/.."

dc() { docker compose -f docker-compose.prod.yml "$@"; }

dir="${BACKUP_DIR:-$HOME/backups-rumba}"
dias="${BACKUP_DIAS:-14}"
mkdir -p "$dir"
chmod 700 "$dir"

archivo="$dir/rumba_$(date +%Y%m%d_%H%M%S).dump"
parcial="$archivo.parcial"
trap 'rm -f "$parcial"' EXIT

# Las credenciales las toma el contenedor de su propio entorno (no se leen del .env acá).
dc exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --format=custom --compress=9' > "$parcial"

# Una copia que no se puede leer no sirve: se verifica antes de darla por buena.
if ! dc exec -T postgres pg_restore --list < "$parcial" > /dev/null; then
  echo "ERROR: la copia salió dañada, no se guardó." >&2
  exit 1
fi
mv "$parcial" "$archivo"
chmod 600 "$archivo"
echo "Copia guardada: $archivo ($(du -h "$archivo" | cut -f1))"

if [[ -n "${BACKUP_REMOTO:-}" ]]; then
  rclone copy "$archivo" "$BACKUP_REMOTO"
  echo "Copia subida a $BACKUP_REMOTO"
fi

find "$dir" -name 'rumba_*.dump' -type f -mtime "+$dias" -delete
