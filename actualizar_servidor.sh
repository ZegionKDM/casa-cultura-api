#!/usr/bin/env bash
set -euo pipefail

echo "=================================================================="
echo "  SIGEC - Actualizacion segura en servidor Ubuntu (sin borrar BD)"
echo "=================================================================="

# 1. Verificar dependencias y archivos obligatorios
if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] Docker no esta instalado o no se encuentra en PATH."
  exit 1
fi

if ! docker compose version >/dev/null 2>&1; then
  echo "[ERROR] El plugin 'docker compose' no esta disponible."
  exit 1
fi

if [[ ! -f ".env" ]]; then
  echo "[ERROR] No se encontro '.env' en $(pwd)."
  echo "        Ejecuta este script desde la carpeta actual de produccion (casa-cultura-api)."
  exit 1
fi

chmod 600 .env

# 2. Validar sintaxis de docker-compose.yml antes de tocar contenedores
echo "[1/4] Validando configuracion de Docker Compose..."
docker compose config --quiet
echo "      Configuracion valida."

# 3. Respaldo automatico de PostgreSQL antes de reconstruir/migrar
BACKUP_DIR="backups"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
BACKUP_FILE="${BACKUP_DIR}/sigec_backup_${TIMESTAMP}.sql"
mkdir -p "$BACKUP_DIR"

echo "[2/4] Generando respaldo automatico de PostgreSQL antes de actualizar..."
if ! docker ps --format '{{.Names}}' | grep -qx 'sigec_db'; then
  echo "      El contenedor 'sigec_db' no esta corriendo; iniciandolo para respaldar..."
  docker compose up -d sigec_db
fi

READY=0
for _ in $(seq 1 30); do
  if docker exec sigec_db sh -c 'pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB"' >/dev/null 2>&1; then
    READY=1
    break
  fi
  sleep 2
done

if [[ "$READY" -ne 1 ]]; then
  echo "[ERROR] PostgreSQL (sigec_db) no respondio a tiempo. Actualizacion cancelada para proteger los datos."
  exit 1
fi

if docker exec sigec_db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > "$BACKUP_FILE"; then
  if [[ ! -s "$BACKUP_FILE" ]]; then
    rm -f "$BACKUP_FILE"
    echo "[ERROR] El respaldo generado quedo vacio. Actualizacion cancelada."
    exit 1
  fi
  chmod 600 "$BACKUP_FILE"
  BACKUP_SIZE="$(du -h "$BACKUP_FILE" | awk '{print $1}')"
  echo "      [OK] Respaldo guardado en: ${BACKUP_FILE} (${BACKUP_SIZE})"
else
  rm -f "$BACKUP_FILE"
  echo "[ERROR] Fallo pg_dump. Actualizacion cancelada sin modificar los contenedores."
  exit 1
fi

# 4. Reconstruir y levantar contenedores SIN borrar volumenes (NUNCA usar docker compose down -v)
echo "[3/4] Reconstruyendo y levantando contenedores (docker compose up -d --build)..."
docker compose up -d --build

# 5. Mostrar estado final
echo "[4/4] Esperando unos segundos y verificando estado de los servicios..."
sleep 8
echo ""
echo "--- Estado final de los contenedores ---"
docker compose ps
echo ""

FRONTEND_PORT="$(grep -E '^FRONTEND_PORT=' .env | tail -n 1 | cut -d '=' -f2- | tr -d '\r' | xargs || true)"
FRONTEND_PORT="${FRONTEND_PORT:-3002}"
SERVER_IP="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
SERVER_IP="${SERVER_IP:-localhost}"

echo "=================================================================="
echo "  Actualizacion completada sin eliminar datos ni archivos."
echo "  Respaldo BD     : ${BACKUP_FILE}"
echo "  URL de acceso   : http://${SERVER_IP}:${FRONTEND_PORT}"
echo "  Ver logs        : docker compose logs -f --tail=80 sigec_backend"
echo "=================================================================="
