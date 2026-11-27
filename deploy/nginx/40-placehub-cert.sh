#!/bin/sh
# Runs inside the nginx container at start-up (docker-entrypoint.d).
# Picks the certificate nginx should use, in this order:
#   1. Let's Encrypt (deploy/certs/live/$DOMAIN, written by the certbot service)
#   2. The college's own certificate (deploy/certs/college/fullchain.pem + privkey.pem)
#   3. A temporary self-signed certificate, so nginx can start and answer the Let's Encrypt challenge.
# Also reloads nginx every 6 hours so renewed certificates are picked up without downtime.
set -eu
: "${DOMAIN:?DOMAIN is not set}"
ACTIVE=/etc/nginx/active-cert
LE=/etc/letsencrypt/live/$DOMAIN
OWN=/etc/letsencrypt/college
mkdir -p "$ACTIVE"
if [ -s "$LE/fullchain.pem" ] && [ -s "$LE/privkey.pem" ]; then
    ln -sf "$LE/fullchain.pem" "$ACTIVE/fullchain.pem"; ln -sf "$LE/privkey.pem" "$ACTIVE/privkey.pem"
    echo "placehub: using Let's Encrypt certificate for $DOMAIN"
elif [ -s "$OWN/fullchain.pem" ] && [ -s "$OWN/privkey.pem" ]; then
    ln -sf "$OWN/fullchain.pem" "$ACTIVE/fullchain.pem"; ln -sf "$OWN/privkey.pem" "$ACTIVE/privkey.pem"
    echo "placehub: using the college's own certificate"
else
    SELF=/etc/nginx/selfsigned
    if [ ! -s "$SELF/fullchain.pem" ]; then
        mkdir -p "$SELF"
        openssl req -x509 -nodes -newkey rsa:2048 -days 30 -subj "/CN=$DOMAIN" \
            -addext "subjectAltName=DNS:$DOMAIN" \
            -keyout "$SELF/privkey.pem" -out "$SELF/fullchain.pem" 2>/dev/null
    fi
    ln -sf "$SELF/fullchain.pem" "$ACTIVE/fullchain.pem"; ln -sf "$SELF/privkey.pem" "$ACTIVE/privkey.pem"
    echo "placehub: WARNING no real certificate yet, using a temporary self-signed one (run deploy/scripts/get-certificate.sh)"
fi
( while sleep 21600; do nginx -s reload 2>/dev/null || true; done ) &
