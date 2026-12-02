#!/usr/bin/env bash
# Prerequisites: Docker/Compose v2, Bash, Python 3.9+. --browser also needs
# the e2e npm dependencies and an installed Playwright Chromium.
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
if [[ $# -gt 1 || (${1:-} != "" && ${1:-} != "--browser") ]]; then
  echo "Usage: bash scripts/smoke.sh [--browser]" >&2
  exit 2
fi
python_bin=${PYTHON:-python3}
docker compose version
docker info --format 'Docker Engine {{.ServerVersion}}'
project="wattscope-smoke-$("$python_bin" -c 'import secrets; print(secrets.token_hex(8))')"
volume="${project}_pgdata"
prior_volumes=$(docker volume ls -q --filter "name=^${volume}$")
prior_containers=$(docker ps -aq --filter "label=com.docker.compose.project=$project")
if [[ -n $prior_volumes || -n $prior_containers ]]; then
  echo "The randomly named test project already exists. Run the smoke test again." >&2
  exit 1
fi
# Ignore real deployment credentials and use an unused loopback port.
POSTGRES_PASSWORD=$("$python_bin" -c 'import secrets; print(secrets.token_hex(32))')
WATTSCOPE_PORT=$("$python_bin" -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1]); s.close()')
export POSTGRES_PASSWORD WATTSCOPE_PORT
url="http://127.0.0.1:$WATTSCOPE_PORT"
compose=(docker compose -p "$project" -f compose.yaml --env-file /dev/null)
cleanup() {
  status=$?
  trap - EXIT
  set +e
  if [[ $status -ne 0 ]]; then
    mkdir -p .smoke-results
    "${compose[@]}" logs --no-color --tail 150 2>&1 | "$python_bin" -c \
      'import os, sys; print(sys.stdin.read().replace(os.environ["POSTGRES_PASSWORD"], "[redacted]"), end="")' \
      | tee ".smoke-results/${project}.log" >&2
  fi
  "${compose[@]}" down --rmi local || status=1
  if docker volume inspect "$volume" >/dev/null 2>&1; then
    owner=$(docker volume inspect -f '{{index .Labels "com.docker.compose.project"}}/{{index .Labels "com.docker.compose.volume"}}' "$volume")
    if [[ $owner == "$project/pgdata" ]]; then
      docker volume rm "$volume" || status=1
    else
      echo "Unexpected volume ownership, leaving $volume in place." >&2
      status=1
    fi
  fi
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

"${compose[@]}" up -d --build --wait --wait-timeout 180
[[ $("${compose[@]}" port app 8080) == "127.0.0.1:$WATTSCOPE_PORT" ]]
db_id=$("${compose[@]}" ps -q db)
[[ -n $db_id ]]
db_ports=$(docker port "$db_id")
[[ -z $db_ports ]]
"$python_bin" scripts/smoke_http.py prepare "$url"

# The same project name and credentials must reopen the original named volume.
"${compose[@]}" down
"${compose[@]}" up -d --wait --wait-timeout 180
"$python_bin" scripts/smoke_http.py verify "$url"
if [[ ${1:-} == "--browser" ]]; then
  (cd e2e && BASE_URL="$url" npm test)
fi
"${compose[@]}" stop db
"$python_bin" scripts/smoke_http.py unavailable "$url"
echo "Clean initialization, persistence after restart and database outage checks passed."
