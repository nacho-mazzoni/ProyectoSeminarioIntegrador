#!/usr/bin/env bash
# Corre un escenario de carga con k6 (en Docker) dentro de la red del entorno E2E (docker-compose.e2e.yml).
# Uso:   ./pruebas-carga/correr.sh catalogo | pedidos-concurrentes | hora-pico | estres
# Antes: cd heladeria-web && npm run e2e:stack
# Nunca contra producción: crean pedidos, abren y cierran la caja y cambian el stock.
set -euo pipefail

escenario="${1:-}"
case "$escenario" in
  catalogo|pedidos-concurrentes|hora-pico|estres) ;;
  *) echo "Uso: $0 catalogo | pedidos-concurrentes | hora-pico | estres" >&2; exit 2 ;;
esac

dir="$(cd "$(dirname "$0")" && (pwd -W 2>/dev/null || pwd))"
mkdir -p "$dir/resultados"

if ! docker network inspect rumba-e2e_default >/dev/null 2>&1; then
  echo "No está levantado el entorno E2E: cd heladeria-web && npm run e2e:stack" >&2
  exit 1
fi

# MSYS_NO_PATHCONV: en Git Bash (Windows) evita que /scripts se convierta en una ruta de Windows.
MSYS_NO_PATHCONV=1 docker run --rm \
  --network rumba-e2e_default \
  -v "$dir:/scripts" \
  -e API_URL=http://backend:8080/api \
  -e WEB_URL=http://frontend:3000 \
  "${K6_IMAGE:-grafana/k6:latest}" run \
  --summary-export "/scripts/resultados/$escenario.json" \
  "/scripts/$escenario.js"
