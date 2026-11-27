#!/bin/bash
# Makes one encrypted backup: database dump + uploaded documents, encrypted to the age public key(s) in
# BACKUP_AGE_RECIPIENTS. The server only holds the PUBLIC key, so a stolen server or backup disk cannot be read.
# The private key stays offline with the Training & Placement Officer (see DEPLOY.md, "Backups").
set -euo pipefail
: "${BACKUP_AGE_RECIPIENTS:?BACKUP_AGE_RECIPIENTS (age public key, age1...) is not set}"
: "${DB_PASSWORD:?}"
KEEP_DAYS="${BACKUP_KEEP_DAYS:-30}"
KEEP_MONTHS="${BACKUP_KEEP_MONTHS:-12}"
STAMP="$(date +%Y-%m-%d_%H%M)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
umask 077

RECIPIENTS=()
for r in ${BACKUP_AGE_RECIPIENTS//,/ }; do RECIPIENTS+=(-r "$r"); done

echo "[backup] dumping database"
MYSQL_PWD="$DB_PASSWORD" mysqldump -h db -u "${DB_USER:-placehub}" --single-transaction --quick --routines \
    --triggers --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 "${DB_NAME:-placehub}" \
    | gzip -6 > "$WORK/database.sql.gz"

echo "[backup] packing documents"
tar -C /data -czf "$WORK/storage.tar.gz" storage

cat > "$WORK/MANIFEST.txt" <<INFO
PlaceHub backup ${STAMP}
database.sql.gz  $(sha256sum "$WORK/database.sql.gz" | cut -d' ' -f1)
storage.tar.gz   $(sha256sum "$WORK/storage.tar.gz" | cut -d' ' -f1)
INFO

OUT="/backups/daily/placehub_${STAMP}.tar.age"
mkdir -p /backups/daily /backups/monthly
# Folders readable (not the files: those stay 600 and are encrypted anyway) so the portal can check
# that last night's backup exists.
chmod 755 /backups /backups/daily /backups/monthly
tar -C "$WORK" -cf - MANIFEST.txt database.sql.gz storage.tar.gz | age "${RECIPIENTS[@]}" -o "$OUT.part"
mv "$OUT.part" "$OUT"
echo "[backup] wrote $OUT ($(du -h "$OUT" | cut -f1))"

# First backup of each month is kept for KEEP_MONTHS months; dailies for KEEP_DAYS days.
MONTHLY="/backups/monthly/placehub_$(date +%Y-%m).tar.age"
[ -e "$MONTHLY" ] || cp "$OUT" "$MONTHLY"
find /backups/daily -name 'placehub_*.tar.age' -mtime +"$KEEP_DAYS" -delete
find /backups/monthly -name 'placehub_*.tar.age' -mtime +"$((KEEP_MONTHS * 31))" -delete
find /backups -name '*.part' -mmin +120 -delete
echo "[backup] done"
