#!/bin/bash
# Makes one encrypted backup now. Run daily by systemd/placehub-backup.timer.
set -euo pipefail
cd "$(dirname "$0")/.."
docker compose --profile tools run --rm -T backup
