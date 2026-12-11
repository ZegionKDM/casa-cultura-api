#!/usr/bin/env bash
set -euo pipefail

echo "=================================================================="
echo "  SIGEC - Casa de la Cultura de Tlaxiaco | Despliegue en Ubuntu"
echo "=================================================================="

# 1. Verificar dependencias y archivos obligatorios
if ! command -v docker >/dev/null 2>&1; then
  echo "[ERROR] Docker no esta instalado o no se encuentra en PATH."
  echo "        Instala Docker Engine antes de continuar."
  exit 1
fi

if ! docker compose version >/dev/null 2>&1; then
  echo "[ERROR] El plugin 'docker compose' no esta disponible."
  echo "        Instala docker-compose-plugin antes de continuar."
  exit 1
fi

if [[ ! -f ".env" ]]; then
  echo "[ERROR] No se encontro el archivo '.env' en $(pwd)."
  echo "        Copia '.env.example' a '.env' y configura las credenciales."
  exit 1
fi

# 2. Proteger permisos del archivo .env
echo "[1/5] Protegiendo permisos de .env (chmod 600)..."
chmod 600 .env

# Leer puerto del frontend desde .env (por defecto 3002)
FRONTEND_PORT="$(grep -E '^FRONTEND_PORT=' .env | tail -n 1 | cut -d '=' -f2- | tr -d '\r' | xargs || true)"
FRONTEND_PORT="${FRONTEND_PORT:-3002}"

# 3. Validar sintaxis de docker-compose.yml
echo "[2/5] Validando configuracion de Docker Compose..."
docker compose config --quiet
echo "      Configuracion valida."

# 4. Construir y levantar contenedores
echo "[3/5] Construyendo e iniciando contenedores (sigec_db, sigec_backend, sigec_frontend)..."
docker compose up -d --build

# 5. Esperar arranque inicial y verificar estado
echo "[4/5] Esperando unos segundos a que inicien los servicios..."
sleep 10

echo ""
echo "--- Estado de los contenedores ---"
docker compose ps
echo ""

# Probar conectividad desde sigec_backend hacia Ollama en el host
echo "[5/5] Probando conexion desde sigec_backend hacia Ollama (http://host.docker.internal:11434)..."
if OLLAMA_RESP="$(docker exec sigec_backend curl -s --max-time 5 http://host.docker.internal:11434 2>/dev/null)"; then
  if [[ -n "$OLLAMA_RESP" ]]; then
    echo "      [OK] Ollama respondio: $OLLAMA_RESP"
  else
    echo "      [AVISO] Se establecio conexion pero Ollama no devolvio cuerpo."
  fi
else
  echo "      [AVISO] No se pudo conectar a Ollama en host.docker.internal:11434."
  echo "              Verifica que Ollama escuche en 0.0.0.0:11434 (OLLAMA_HOST=0.0.0.0:11434)"
  echo "              y que el firewall (ufw) permita trafico desde la red de Docker al puerto 11434."
fi

# Detectar IP local del servidor
SERVER_IP="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
SERVER_IP="${SERVER_IP:-localhost}"

echo ""
echo "=================================================================="
echo "  Despliegue completado."
echo "  IP del servidor : ${SERVER_IP}"
echo "  URL de acceso   : http://${SERVER_IP}:${FRONTEND_PORT}"
echo "  Nota            : El backend (8080) y PostgreSQL (5432) corren"
echo "                    unicamente dentro de la red interna de Docker."
echo "=================================================================="
