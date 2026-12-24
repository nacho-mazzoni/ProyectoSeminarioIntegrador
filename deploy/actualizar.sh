#!/usr/bin/env bash
# Publica la última versión de la rama main en el servidor.
# Uso:  ./deploy/actualizar.sh
#
# Copia de la base antes de las migraciones nuevas, compilación de las imágenes (la app sigue
# andando mientras tanto) y reinicio solo de lo que cambió.
set -euo pipefail
cd "$(dirname "$0")/.."

dc() { docker compose -f docker-compose.prod.yml "$@"; }

git pull --ff-only

echo "Copia de seguridad antes de actualizar..."
./deploy/backup.sh

echo "Compilando..."
dc build

echo "Reiniciando..."
dc up -d --wait --wait-timeout 180

echo "Preparando las pantallas..."
dc exec -T frontend node - < deploy/calentar.js || true

docker image prune -f > /dev/null
dc ps
echo "Actualización terminada."
