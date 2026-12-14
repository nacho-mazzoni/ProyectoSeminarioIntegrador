#!/usr/bin/env bash
# Restaura la base de producción desde una copia de deploy/backup.sh. REEMPLAZA todos los datos.
# Uso:  ./deploy/restaurar.sh ~/backups-rumba/rumba_20270105_040000.dump
#
# Antes de pisar nada hace una copia de lo que hay ahora. Para la API mientras restaura y la
# vuelve a levantar al terminar. Si algo falla en el medio, la base queda como estaba
# (todo va en una sola transacción).
set -euo pipefail
cd "$(dirname "$0")/.."

dc() { docker compose -f docker-compose.prod.yml "$@"; }

archivo="${1:-}"
if [[ -z "$archivo" || ! -f "$archivo" ]]; then
  echo "Uso: $0 <archivo .dump>" >&2
  exit 1
fi

dc up -d --wait postgres
if ! dc exec -T postgres pg_restore --list < "$archivo" > /dev/null; then
  echo "ERROR: $archivo no es una copia válida." >&2
  exit 1
fi

echo "Esto REEMPLAZA todos los datos de producción por los de:"
echo "  $archivo"
read -rp "Escribí RESTAURAR para seguir: " confirmacion
[[ "$confirmacion" == "RESTAURAR" ]] || { echo "Cancelado."; exit 1; }

echo "Copia de seguridad de lo que hay ahora..."
./deploy/backup.sh

echo "Deteniendo la API..."
dc stop backend

echo "Restaurando..."
dc exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --single-transaction' < "$archivo"

echo "Levantando la API..."
dc up -d backend
echo "Restauración terminada."
