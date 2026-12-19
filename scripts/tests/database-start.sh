#!/usr/bin/env bash
# Exercise the launcher in isolation without using the developer's .env or Docker daemon.
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
mkdir "$tmp/scripts"
cp "$(dirname "$0")/../start-local.sh" "$tmp/scripts/"
cd "$tmp"
cat > docker <<'MOCK'
#!/usr/bin/env bash
set -eu
echo "$*" >> calls
case "$*" in
  'compose up -d --wait premisefold-db')
    if [[ "$scenario" == healthy ]]; then exit 0; fi
    if [[ "$scenario" == unrelated ]]; then echo 'port is already allocated' >&2; exit 1; fi
    echo 'OCI runtime create failed: runc create failed: container with given ID already exists' >&2
    exit 1 ;;
  'compose ps --all --quiet premisefold-db')
    if [[ "$scenario" == multiple ]]; then echo abcdefabcdef; fi
    echo 0123456789ab ;;
  'container inspect --format '*)
    case "$scenario" in
      running) echo 'running premisefold premisefold_premisefold_pg17' ;;
      wrong-volume) echo 'exited premisefold another_volume' ;;
      no-mount) echo 'created premisefold' ;;
      created) echo 'created premisefold premisefold_premisefold_pg17' ;;
      *) echo 'exited premisefold premisefold_premisefold_pg17' ;;
    esac ;;
  'volume inspect premisefold_premisefold_pg17') [[ "$scenario" != missing ]] ;;
  'ps --quiet --filter volume=premisefold_premisefold_pg17')
    if [[ "$scenario" == in-use ]]; then echo abcdefabcdef; fi ;;
  'compose up -d --no-deps --force-recreate --wait premisefold-db') [[ "$scenario" != retry-failed ]] ;;
  *) exit 99 ;;
esac
MOCK
chmod +x docker
export PATH="$tmp:$PATH" DB_PASSWORD=test PORT=8081

check() {
  local rc=0
  : > calls
  scenario="$1" bash scripts/start-local.sh --database-only >output 2>&1 || rc=$?
  if [[ "$rc" != "$2" || "$(grep -c -- '--force-recreate' calls)" != "$3" ]]; then
    echo "Failed case $1"
    cat output calls
    exit 1
  fi
}
check healthy 0 0
check created 0 1
check exited 0 1
check retry-failed 1 1
for reason in unrelated multiple running wrong-volume no-mount missing in-use; do
  check "$reason" 1 0
done
echo 'Database startup checks passed.'
