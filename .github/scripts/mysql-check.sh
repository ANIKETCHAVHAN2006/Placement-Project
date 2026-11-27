#!/bin/bash
# Starts the built backend against a real MySQL 8.4, lets Flyway apply every database version and loads the full
# demo data, then checks the health endpoint. Fails if anything in that path breaks (a bad migration, an entity
# that doesn't match the tables, a MySQL-only SQL problem).
# Usage: mysql-check.sh <jar> <jdbc-url> <user> <password>
set -euo pipefail
JAR="$1"; URL="$2"; USER="$3"; PASS="$4"
LOG="$(mktemp)"
java -jar "$JAR" --spring.profiles.active=mysql \
  --spring.datasource.url="$URL" --spring.datasource.username="$USER" --spring.datasource.password="$PASS" \
  --server.port=18080 --app.storage.documents-dir=/tmp/ci-storage/docs --app.storage.logos-dir=/tmp/ci-storage/logos \
  --app.monitor.initial-delay-ms=3600000 > "$LOG" 2>&1 &
PID=$!
trap 'kill $PID 2>/dev/null || true' EXIT
for _ in $(seq 1 90); do
  if grep -q "Demo data ready" "$LOG"; then break; fi
  if grep -qE "APPLICATION FAILED TO START|Application run failed" "$LOG" || ! kill -0 $PID 2>/dev/null; then
    echo "::error::The backend failed to start on MySQL"; grep -vE "^\s+at " "$LOG" | tail -60; exit 1
  fi
  sleep 2
done
grep -q "Demo data ready" "$LOG" || { echo "::error::Timed out waiting for the backend"; tail -60 "$LOG"; exit 1; }
grep -E "Successfully applied|Schema .* is up to date" "$LOG" | sed 's/.*: //' || true
STATUS="$(curl -s http://127.0.0.1:18080/api/public/health)"
echo "health: $STATUS"
[ "$STATUS" = '{"status":"UP"}' ] || { echo "::error::Health check failed"; exit 1; }
echo "MySQL check passed"
