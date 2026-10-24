#!/usr/bin/env bash
# Compila los cinco proyectos en orden (plan v2, 8.3). Uso: ./scripts/build-all.sh
#   1. Instala club-commons en el .m2 local, con sus tests.
#   2. Empaqueta el Gateway y los tres servicios; cada JAR lleva commons adentro.
# Después: docker compose up --build -d
set -euo pipefail

# La raíz del repo es la carpeta padre de scripts/, desde donde sea que se ejecute
cd "$(dirname "$0")/.."

if [ ! -f club-commons/pom.xml ]; then
  echo "ERROR: falta club-commons/pom.xml; sin commons ningún servicio compila." >&2
  exit 1
fi

echo "==> club-commons: clean install"
# Se entra a cada proyecto porque mvnw busca su carpeta .mvn desde donde se ejecuta
(cd club-commons && ./mvnw clean install)

for p in api-gateway ms-socios ms-equipamiento ms-observaciones; do
  # Fase 1: los proyectos se van creando de a uno
  if [ ! -f "$p/pom.xml" ]; then
    echo "AVISO: $p todavía no tiene pom.xml; se saltea." >&2
    continue
  fi
  echo "==> $p: clean package -DskipTests"
  (cd "$p" && ./mvnw clean package -DskipTests)
done

echo "Listo. Siguiente paso: docker compose up --build -d"
