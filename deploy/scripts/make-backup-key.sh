#!/bin/bash
# Creates the backup key pair. Best run on a trusted computer, not the server.
#   backup-key.txt   PRIVATE key. Print it and keep copies on two USB drives in the T&P office safe.
#                    It is needed to restore and must NOT stay on the server.
#   age1...          PUBLIC key (printed below). Put it in BACKUP_AGE_RECIPIENTS in the server's .env.
# Needs age (https://github.com/FiloSottile/age/releases, Windows/Mac/Linux) or Docker with the backup image built.
set -euo pipefail
OUT="${1:-backup-key.txt}"
[ -e "$OUT" ] && { echo "$OUT already exists"; exit 1; }
umask 077
if command -v age-keygen >/dev/null; then
    age-keygen -o "$OUT" 2>/dev/null
else
    docker run --rm --entrypoint age-keygen placehub/backup:latest > "$OUT" 2>/dev/null
fi
echo "Private key saved to $OUT. Move it off this machine."
echo "Public key for .env:  BACKUP_AGE_RECIPIENTS=$(grep -o 'age1[0-9a-z]*' "$OUT")"
