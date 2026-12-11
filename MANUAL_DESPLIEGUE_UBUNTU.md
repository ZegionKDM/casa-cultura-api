# Manual de Despliegue — SIGEC Casa de la Cultura de Tlaxiaco (Ubuntu Server + Docker)

Este paquete (`sigec-tlaxiaco-usb.zip`) contiene todo lo necesario para desplegar **SIGEC** en Ubuntu Server sin interferir con contenedores existentes en los puertos `3000`, `3001`, `5432` ni `8080`.

- **Puerto publicado en el servidor:** únicamente `3002` (Nginx / Frontend PWA).
- **Red interna de Docker:** `sigec_db` (PostgreSQL 16) y `sigec_backend` (Spring Boot) NO exponen puertos al host.
- **Asistente IA:** el backend se conecta al Ollama local del servidor en `http://host.docker.internal:11434` usando el modelo `gemma4:e2b`.

---

## 1. Conectar la memoria USB y copiar el paquete

Conecta la memoria USB al servidor Ubuntu y ejecuta:

```bash
# 1. Identificar la particion de la memoria USB (ej. /dev/sdb1)
lsblk -f

# 2. Montar la USB (reemplaza sdb1 por la particion detectada)
sudo mkdir -p /mnt/usb
sudo mount /dev/sdb1 /mnt/usb

# 3. Crear carpeta de destino y copiar el paquete
mkdir -p ~/sigec-tlaxiaco
cp /mnt/usb/sigec-tlaxiaco-usb.zip ~/sigec-tlaxiaco/

# 4. Desmontar la USB de forma segura
sudo umount /mnt/usb
```

> Si `unzip` no está instalado en Ubuntu Server, instálalo primero con:
> ```bash
> sudo apt update && sudo apt install -y unzip
> ```

---

## 2. Descomprimir y desplegar automáticamente

```bash
cd ~/sigec-tlaxiaco

# Descomprimir el paquete (incluye .env, docker-compose.yml y deploy-ubuntu.sh)
unzip -o sigec-tlaxiaco-usb.zip

# Dar permisos de ejecucion al script de despliegue
chmod +x deploy-ubuntu.sh

# Ejecutar el despliegue
./deploy-ubuntu.sh
```

El script automáticamente:
1. Verifica `docker`, `docker compose` y `.env`.
2. Protege `.env` con `chmod 600 .env`.
3. Valida `docker-compose.yml` (`docker compose config --quiet`).
4. Compila y levanta los contenedores (`sigec_db`, `sigec_backend`, `sigec_frontend`).
5. Comprueba la conexión del backend con Ollama (`http://host.docker.internal:11434`) y muestra la URL final.

---

## 3. Verificar acceso en el navegador

Abre desde cualquier equipo en la red local:

```text
http://<IP-DEL-SERVIDOR>:3002
```

- Inicia sesión con las credenciales de `INITIAL_ADMIN_USER` e `INITIAL_ADMIN_PASSWORD` definidas en `.env`.
- En el **primer inicio de sesión**, el sistema solicitará cambiar obligatoriamente la contraseña del Super Administrador.
- Si el servidor usa firewall `ufw`, permite el puerto `3002`:
  ```bash
  sudo ufw allow 3002/tcp
  ```

### Nota sobre Ollama local (si el backend no llega al puerto `11434`)
Si Ollama solo escucha en `127.0.0.1`, habilita escucha en todas las interfaces (`0.0.0.0:11434`):

```bash
sudo systemctl edit ollama
```
Agrega:
```ini
[Service]
Environment="OLLAMA_HOST=0.0.0.0:11434"
```
Reinicia Ollama y permite la subred de Docker en `ufw` (si está activo):
```bash
sudo systemctl daemon-reload && sudo systemctl restart ollama
sudo ufw allow from 172.16.0.0/12 to any port 11434 proto tcp
```

---

## 4. Comandos útiles de operación

Ejecutar siempre dentro de `~/sigec-tlaxiaco`:

```bash
# Ver estado de los contenedores
docker compose ps

# Ver logs en tiempo real (todos o solo backend)
docker compose logs -f
docker compose logs -f sigec_backend

# Reiniciar los contenedores
docker compose restart

# Detener el proyecto (conserva la base de datos y archivos subidos)
docker compose down

# Volver a iniciar el proyecto
docker compose up -d
```

### Respaldo (backup) de la base de datos PostgreSQL

```bash
# Generar respaldo comprimido con fecha y hora
set -a && source .env && set +a
docker exec sigec_db pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" | gzip > "backup_sigec_$(date +%Y%m%d_%H%M%S).sql.gz"
```

### Restaurar un respaldo (si llegara a requerirse)

```bash
set -a && source .env && set +a
gunzip -c backup_sigec_YYYYMMDD_HHMMSS.sql.gz | docker exec -i sigec_db psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"
```
