#!/usr/bin/env bash
# Install as a root-owned forced command via a narrowly scoped sudo rule.
set -euo pipefail
umask 077
# Never let SSH input select an arbitrary directory for a privileged Compose run.
install_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
IFS= read -r app_dir
[[ "$app_dir" == "$install_dir" ]] || { echo "VPS_APP_DIR does not match this installation" >&2; exit 1; }
cd -- "$app_dir"
exec 9>.release.lock
flock -n 9
read -r app
read -r front
read -r pg
read -r redis
read -r compose_hash
registry=ghcr.io/armandaniswara/keuangan-deployment
[[ "$app" == "$registry/app@"* && "$front" == "$registry/frontend@"* ]]
[[ "$pg" == postgres@* && "$redis" == redis@* ]]
for image in "$app" "$front" "$pg" "$redis"; do
  [[ "$image" =~ ^[a-z0-9./-]+@sha256:[a-f0-9]{64}$ ]]
done
[[ "$compose_hash" == "$(sha256sum compose.prod.yml | cut -d' ' -f1)" ]]
printf 'APP_IMAGE=%s\nFRONTEND_IMAGE=%s\nPOSTGRES_IMAGE=%s\nREDIS_IMAGE=%s\n' \
  "$app" "$front" "$pg" "$redis" > candidate.env
stack=(docker compose -p keuangan --env-file .env --env-file candidate.env -f compose.prod.yml)
"${stack[@]}" config --quiet
"${stack[@]}" pull
if [[ -s active.env ]]; then
  bash ops/backup.sh
  cp active.env previous.env
else
  # Require explicit local approval even on a new host. Existing volumes need a verified backup.
  test -f first-release-approved
  rm first-release-approved
fi
"${stack[@]}" up --no-build -d --wait --wait-timeout 180 </dev/null
curl -fsS --max-time 10 http://127.0.0.1:5173/login >/dev/null
curl -fsS --max-time 10 http://127.0.0.1:5173/api/v1/auth/google/config | jq -e 'has("clientId")'
mv candidate.env active.env
