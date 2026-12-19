#!/usr/bin/env bash
# Run from a trusted checkout with the private Bash assignments in the project .env.
set +x
set -eo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."

fail() {
  printf '%s\n' "$1" >&2
  exit 1
}

mode=foreground
case "${1:-}" in
  --database-only|--background) mode=$1; shift ;;
esac
if (( $# > 1 )) || [[ -n "${1:-}" && "$1" != --gemini ]] || [[ "$mode" == --database-only && $# != 0 ]]; then
  fail 'Usage: bash scripts/start-local.sh [--background] [--gemini] or bash scripts/start-local.sh --database-only'
fi

# Keep the requested port and existing shell secrets if .env contains blank defaults.
requested_port=${PORT:-}
previous_password=${DB_PASSWORD:-}
previous_key=${GEMINI_API_KEY:-}
if [[ -f .env ]]; then
  set -a
  source ./.env
  set +a
fi
export DB_PASSWORD="${DB_PASSWORD:-$previous_password}"
# Match the frontend proxy when neither the shell nor the local .env chose a port.
export PORT="${requested_port:-${PORT:-8081}}"
export GEMINI_ENABLED=false
[[ "$DB_PASSWORD" =~ [^[:space:]] ]] ||
  fail 'Missing DB_PASSWORD. Restore the original private .env or set the existing database password in this shell. No database changes made.'
if [[ ! "$PORT" =~ ^[1-9][0-9]{0,4}$ ]] || (( PORT > 65535 )); then
  fail 'Invalid HTTP port.'
fi
if [[ "$mode" != --database-only ]] && (exec 3<>"/dev/tcp/127.0.0.1/$PORT") 2>/dev/null; then
  fail "Port $PORT is busy. Check the running terminal before starting another server."
fi

start_database() {
  local output id info status project volume users
  if output=$(docker compose up -d --wait premisefold-db 2>&1); then
    printf '%s\n' "$output"
    return 0
  fi
  printf '%s\n' "$output" >&2
  # A resumed Codespace can have stale runtime state for a stopped container.
  # Other Docker errors, including unhealthy databases, must not trigger a replacement.
  [[ "$output" == *'runc create failed: container with given ID already exists'* ]] || return 1
  id=$(docker compose ps --all --quiet premisefold-db) || return 1
  [[ "$id" =~ ^[0-9a-f]{12,64}$ ]] || return 1
  info=$(docker container inspect --format \
    '{{.State.Status}} {{index .Config.Labels "com.docker.compose.project"}} {{range .Mounts}}{{if and (eq .Type "volume") (eq .Destination "/var/lib/postgresql/data")}}{{.Name}}{{end}}{{end}}' \
    "$id") || return 1
  read -r status project volume <<< "$info"
  [[ "$status" == created || "$status" == exited ]] || return 1
  [[ -n "$project" && "$volume" == "${project}_premisefold_pg17" ]] || return 1
  docker volume inspect "$volume" >/dev/null || return 1
  users=$(docker ps --quiet --filter "volume=$volume") || return 1
  [[ -z "$users" ]] || return 1

  echo "Docker ID conflict. Recreating the stopped database container with its existing volume $volume."
  docker compose up -d --no-deps --force-recreate --wait premisefold-db
}

echo "Database password loaded. Checking PostgreSQL."
start_database || fail 'PostgreSQL failed to start. In this terminal run docker compose ps -a premisefold-db. Keep the existing volume and password.'
if [[ "$mode" == --database-only ]]; then exit 0; fi

if [[ "${1:-}" == --gemini ]]; then
  GEMINI_API_KEY="${previous_key:-${GEMINI_API_KEY:-}}"
  if [[ -z "$GEMINI_API_KEY" && -t 0 ]]; then
    prompt='Enter the Gemini key to start Spring Boot (input hidden): '
    if [[ "$mode" == --background ]]; then
      prompt='Enter the Gemini key (hidden), or press Enter to use scoring and saved reports: '
    fi
    read -rs -p "$prompt" GEMINI_API_KEY
    echo
  fi
  if [[ "$GEMINI_API_KEY" =~ [^[:space:]] ]]; then
    export GEMINI_API_KEY GEMINI_ENABLED=true
  elif [[ "$mode" == --background ]]; then
    echo 'No Gemini key provided. Scoring and saved reports will still work.'
  else
    fail 'Missing Gemini key. Omit --gemini to use scoring only.'
  fi
fi

echo "Starting PremiseFold on port $PORT. Gemini enabled = $GEMINI_ENABLED"
if [[ "$mode" == --background ]]; then
  umask 077
  state="${XDG_CACHE_HOME:-$HOME/.cache}/premisefold"
  mkdir -p "$state"
  nohup setsid mvn -B -Dpremisefold.launcher=website spring-boot:run \
    </dev/null >"$state/spring.log" 2>&1 &
  echo "$!" > "$state/spring.pid"
  exit 0
fi
echo "Wait for Started PremiseFoldApplication before opening the website."
exec mvn spring-boot:run
