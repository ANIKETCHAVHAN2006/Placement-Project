#!/bin/sh
# Fresh secrets on every start: the demo database is in memory too, so nothing outlives a restart anyway.
[ -n "$APP_JWT_SECRET" ] || APP_JWT_SECRET=$(head -c 48 /dev/urandom | base64 | tr -d '\n/+=')
[ -n "$APP_STORAGE_KEY" ] || APP_STORAGE_KEY=$(head -c 32 /dev/urandom | base64 | tr -d '\n')
export APP_JWT_SECRET APP_STORAGE_KEY
exec java $JAVA_OPTS -jar /app/app.jar
