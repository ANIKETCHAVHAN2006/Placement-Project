#!/bin/bash
# Restores a backup. Usage: scripts/restore.sh <backup.tar.age> <backup-key.txt>
# The site is stopped while restoring, then started again.
set -euo pipefail
[ $# -eq 2 ] || { echo "usage: $0 <backup.tar.age> <backup-key.txt>"; exit 1; }
cd "$(dirname "$0")/.."
FILE="$(realpath "$1")"; KEY="$(realpath "$2")"
read -r -p "This REPLACES all current data with $(basename "$FILE"). Type RESTORE to continue: " ok
[ "$ok" = "RESTORE" ] || exit 1
docker compose stop web backend
docker compose --profile tools run --rm -T --entrypoint /usr/local/bin/restore.sh \
    -v "$FILE:/restore/backup.tar.age:ro" -v "$KEY:/restore/key.txt:ro" backup /restore/backup.tar.age /restore/key.txt
docker compose up -d backend web
