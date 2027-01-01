#!/usr/bin/env bash
# Isolated end-to-end check. A normal demo can keep using port 6219.
set -euo pipefail
cd "$(dirname "$0")/.."
export CHECK_PORT="${CHECK_PORT:-6419}"
export SLA_PORT="$CHECK_PORT"
name="edx-check-$$"
if [[ -n "$(docker compose ls -aq --filter "name=^$name$")" ]];then
  echo "An earlier project uses the same test name." >&2
  exit 2
fi
python3 scripts/keys.py
python3 -m unittest discover -s scripts -p 'test_*.py'
npm run lint
function finish_queue_check(){
  docker compose -p "$name" down --timeout 5 --rmi local
}
trap finish_queue_check EXIT
trap 'exit 130' INT TERM HUP
docker compose -p "$name" --progress=plain build
docker compose -p "$name" up -d --no-build
python3 scripts/wait.py "$CHECK_PORT"
docker compose -p "$name" exec -T sla cat /app/resolved.json | python3 scripts/dependencies.py | diff -u results/resolved-maven.json -
npm run e2e
