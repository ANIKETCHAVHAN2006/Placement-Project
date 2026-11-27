#!/bin/bash
# Restores a backup made by backup.sh. Needs the PRIVATE age key (never stored on the server).
# Usage (from deploy/): scripts/restore.sh /path/to/placehub_YYYY-MM-DD_HHMM.tar.age /path/to/backup-key.txt
set -euo pipefail
FILE="$1"; KEY="$2"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT
age -d -i "$KEY" "$FILE" | tar -C "$WORK" -xf -
cd "$WORK"
echo "[restore] checking file integrity"
while read -r name sum; do
    [ -f "$name" ] || continue
    echo "$sum  $name" | sha256sum -c - >/dev/null || { echo "checksum mismatch: $name"; exit 1; }
done < <(tail -n +2 MANIFEST.txt)
head -1 MANIFEST.txt
echo "[restore] loading database"
gunzip -c database.sql.gz | MYSQL_PWD="$DB_PASSWORD" mysql -h db -u "${DB_USER:-placehub}" "${DB_NAME:-placehub}"
echo "[restore] restoring documents"
rm -rf /data/storage/* 2>/dev/null || true
tar -C /data -xzf storage.tar.gz
echo "[restore] done. Restart the backend: docker compose restart backend"
