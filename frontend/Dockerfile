# PlaceHub web server: builds the React app and serves it with nginx (HTTPS, security headers, /api proxy).
# The nginx configuration is mounted from deploy/nginx by deploy/docker-compose.yml.
FROM node:20-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
# The certificate script is mounted from deploy/nginx at /opt/placehub/40-placehub-cert.sh. It is run through
# this wrapper so it works even if it was copied from Windows (no executable bit, CRLF line endings).
RUN apk add --no-cache openssl \
 && rm -f /etc/nginx/conf.d/default.conf \
 && printf '#!/bin/sh\nif [ -f /opt/placehub/40-placehub-cert.sh ]; then tr -d "\\r" < /opt/placehub/40-placehub-cert.sh | sh; fi\n' \
      > /docker-entrypoint.d/40-placehub-cert.sh \
 && chmod +x /docker-entrypoint.d/40-placehub-cert.sh
COPY --from=build /src/dist /usr/share/nginx/html
