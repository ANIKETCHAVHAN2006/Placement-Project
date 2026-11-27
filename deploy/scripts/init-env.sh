#!/bin/bash
# Creates deploy/.env from .env.example with fresh random secrets. Refuses to overwrite an existing .env.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -e .env ] && { echo ".env already exists; edit it by hand."; exit 1; }
rnd() { openssl rand -base64 "$1" | tr -d '\n/+=' | cut -c1-"$2"; }
umask 077
sed -e "s|^DB_PASSWORD=.*|DB_PASSWORD=$(rnd 32 32)|" \
    -e "s|^DB_ROOT_PASSWORD=.*|DB_ROOT_PASSWORD=$(rnd 32 32)|" \
    -e "s|^APP_JWT_SECRET=.*|APP_JWT_SECRET=$(rnd 64 64)|" \
    -e "s|^CODE_RUNNER_TOKEN=.*|CODE_RUNNER_TOKEN=$(rnd 48 40)|" \
    -e "s|^APP_STORAGE_KEY=.*|APP_STORAGE_KEY=$(openssl rand -base64 32)|" \
    -e "s|^APP_BOOTSTRAP_ADMIN_PASSWORD=.*|APP_BOOTSTRAP_ADMIN_PASSWORD=$(rnd 24 16)|" \
    .env.example > .env
echo "Created .env with new secrets (readable only by you)."
echo "Still to fill in: SMTP_PASSWORD, APP_ERP_BASE_URL + APP_ERP_API_KEY, BACKUP_AGE_RECIPIENTS, and GOOGLE_CLIENT_ID if you use Google sign-in."
echo "First admin password: $(grep ^APP_BOOTSTRAP_ADMIN_PASSWORD= .env | cut -d= -f2)"
echo "IMPORTANT: copy APP_STORAGE_KEY somewhere safe offline. Without it uploaded documents cannot be decrypted."
