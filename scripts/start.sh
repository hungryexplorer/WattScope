#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")/.."

if ! docker compose version >/dev/null 2>&1; then
  echo "Install Docker Engine with Compose v2 or start Docker Desktop, then run this command again." >&2
  exit 1
fi

if [[ ! -f .env ]]; then
  umask 077
  temp_env=$(mktemp .env.XXXXXXXX)
  trap 'rm -f -- "$temp_env"' EXIT
  password=$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')
  [[ ${#password} -eq 64 ]] || { echo "Could not generate the database password." >&2; exit 1; }
  printf 'POSTGRES_PASSWORD=%s\nWATTSCOPE_PORT=8080\n' "$password" > "$temp_env"
  # Publish complete credentials once, including when two launches race.
  ln -- "$temp_env" .env 2>/dev/null || [[ -f .env ]]
fi

if ! docker compose up -d --build --wait --wait-timeout 180; then
  echo "Check docker compose ps -a and docker compose logs --tail 80. If the port is busy, change WATTSCOPE_PORT in .env." >&2
  exit 1
fi
address=$(docker compose port app 8080)
printf 'WattScope is ready at http://%s\n' "$address"
