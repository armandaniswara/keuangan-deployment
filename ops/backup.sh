#!/usr/bin/env bash
set -euo pipefail
umask 077
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
mkdir -p backups
dest="backups/keuangan-$(date -u +%Y%m%dT%H%M%SZ).dump.age"
tmp=$(mktemp backups/.backup-XXXXXXXX)
trap 'rm -f "$tmp"' EXIT
docker compose -p keuangan --env-file .env --env-file active.env -f compose.prod.yml \
  exec -T postgres pg_dump -U keuangan -d keuangan -Fc | age -R recipients.txt > "$tmp"
test -s "$tmp"
mv "$tmp" "$dest"
