#!/bin/bash
# Gets the first Let's Encrypt certificate for $DOMAIN. Run once, after DNS points at this server and
# ports 80/443 are open. Renewal is then automatic (certbot service).
set -euo pipefail
cd "$(dirname "$0")/.."
set -a; . ./.env; set +a
: "${DOMAIN:?}"; : "${ACME_EMAIL:?set ACME_EMAIL in .env}"
docker compose up -d web
docker compose run --rm --entrypoint certbot certbot certonly --webroot -w /var/www/certbot \
    -d "$DOMAIN" --email "$ACME_EMAIL" --agree-tos --no-eff-email --non-interactive ${STAGING:+--staging}
docker compose restart web
echo "Certificate installed. Check: https://$DOMAIN"
