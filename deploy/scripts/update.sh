#!/bin/bash
# Installs a new version: takes a backup first, rebuilds the images, restarts with a few seconds' downtime.
set -euo pipefail
cd "$(dirname "$0")/.."
# Settings added by newer versions
if ! grep -q '^CODE_RUNNER_TOKEN=.' .env; then
  sed -i '/^CODE_RUNNER_TOKEN=/d' .env
  echo "CODE_RUNNER_TOKEN=$(openssl rand -base64 48 | tr -d '\n/+=' | cut -c1-40)" >> .env
  echo "Added CODE_RUNNER_TOKEN to .env (coding practice)."
fi
./scripts/backup.sh
docker compose build --pull
docker compose up -d
docker image prune -f >/dev/null
docker compose ps
