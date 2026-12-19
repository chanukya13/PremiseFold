#!/usr/bin/env bash
# Start or check the private PremiseFold workspace in a Linux Codespace.
set +x
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
action=${1:-start}
if (( $# > 1 )) || [[ ! "$action" =~ ^(start|--gemini|status|stop)$ ]]; then
  echo 'Usage: bash scripts/website.sh [--gemini|status|stop]' >&2
  exit 2
fi

fail() { echo "$1" >&2; exit 1; }
umask 077
state="${XDG_CACHE_HOME:-$HOME/.cache}/premisefold"
mkdir -p "$state"
# Serialize concurrent invocations. Detached servers must not inherit this lock.
exec 9>"$state/website.lock"
flock -w 5 9 || fail 'Another startup is in progress. Wait for it to finish.'
site=http://127.0.0.1:5173
port=${API_PORT:-${PORT:-8081}}
vite="$PWD/frontend/node_modules/vite/bin/vite.js"

# A saved PID can be recycled. Only manage our own detached process groups in this checkout.
managed() {
  local name=$1 dir="$PWD" marker=-Dpremisefold.launcher=website
  if [[ "$name" == vite ]]; then dir="$PWD/frontend"; marker="$vite"; fi
  [[ -f "$state/$name.pid" ]] && read -r pid < "$state/$name.pid" &&
    [[ "$pid" =~ ^[1-9][0-9]*$ && "$pid" != 1 && -r /proc/$pid/cmdline ]] &&
    [[ "$(readlink "/proc/$pid/cwd")" == "$dir" ]] &&
    [[ "$(ps -o pgid= -p "$pid" | tr -d ' ')" == "$pid" ]] &&
    grep -Fxzq -- "$marker" "/proc/$pid/cmdline"
}
if [[ "$action" == stop ]]; then
  for name in vite spring; do
    if managed "$name"; then
      kill -TERM -- "-$pid"
      for _ in {1..100}; do
        if ! managed "$name"; then break; fi
        sleep 0.1
      done
      if managed "$name"; then fail "$name is still shutting down. Check $state/$name.log"; fi
      rm -f "$state/$name.pid"
      echo "Stopped background $name."
    fi
  done
  echo 'Existing foreground servers and PostgreSQL are unchanged.'
  exit 0
fi

[[ "$port" =~ ^[1-9][0-9]{0,4}$ ]] && (( port <= 65535 && port != 5173 )) ||
  fail 'Choose a valid API_PORT different from 5173.'
api="http://127.0.0.1:$port"
get() { curl --noproxy '*' -fs --max-time 3 "$1"; }
web_up() { get "$site/history" | grep -Fq '<title>PremiseFold'; }
spring_up() { get "$1/api/v1/health" | grep -Fq '"PremiseFold"'; }
busy() { (exec 3<>"/dev/tcp/127.0.0.1/$1") 2>/dev/null; }
check_url() {
  curl --noproxy '*' -s --max-time 10 -o /dev/null -w '%{http_code}' "$site/api/v1/$1" || true
}

vite_failure() {
  local log="$state/vite.log"
  if grep -Eiq 'requires Node.js|crypto.hash is not a function|unsupported node' "$log"; then
    fail "Vite needs a supported Node version. Run nvm install 24, then start again."
  elif grep -Eiq 'cannot find native binding|cannot find module|cannot find package|ERR_MODULE_NOT_FOUND' "$log"; then
    fail 'Frontend dependencies are incomplete. Run npm --prefix frontend ci --include=dev --include=optional and start again.'
  fi
  fail "Vite did not start. Check $log"
}

if ! web_up; then
  if managed vite || busy 5173; then
    fail "Port 5173 is occupied but /history did not return PremiseFold. Check the Vite terminal or $state/vite.log"
  fi
  command -v node >/dev/null || fail 'Node is missing. Run nvm install 24 and start again.'
  if [[ ! -f "$vite" ]]; then
    [[ "$action" != status ]] || fail 'Vite is missing. Run bash scripts/website.sh --gemini to install the frontend and start it.'
    command -v npm >/dev/null || fail 'npm is missing. Run nvm install 24 and start again.'
    echo 'Installing the locked frontend dependencies, including Vite…'
    npm --prefix frontend ci --include=dev --include=optional --ignore-scripts --no-audit --no-fund ||
      fail 'Frontend installation failed. Check the first npm error above.'
    [[ -f "$vite" ]] || fail 'Vite is still missing after npm ci. Check the frontend lockfile.'
  fi
  [[ "$action" != status ]] || fail 'Nothing is listening on port 5173. Run bash scripts/website.sh --gemini from this folder.'
  # Keep backend credentials out of the frontend environment.
  (
    cd frontend
    exec env -i HOME="$HOME" PATH="$PATH" CI=true API_PORT="$port" \
      CODESPACE_NAME="${CODESPACE_NAME:-}" \
      GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN="${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-}" \
      nohup setsid node "$vite" --strictPort
  ) 9>&- </dev/null >"$state/vite.log" 2>&1 &
  pid=$!
  echo "$pid" > "$state/vite.pid"
  for _ in {1..80}; do
    kill -0 "$pid" 2>/dev/null || vite_failure
    if web_up; then break; fi
    sleep 0.25
  done
  web_up || vite_failure
fi
echo "Website is running on $site/"
if ! managed vite; then echo 'Reusing the existing frontend. Keep its terminal open.'; fi

if ! spring_up "$site"; then
  [[ "$action" != status ]] || fail 'Spring Boot is unreachable through the website.'
  if ! spring_up "$api"; then
    if ! managed spring; then
      if busy "$port"; then fail "Port $port is busy. Check the existing server before restarting."; fi
      flags=(--background)
      if [[ "$action" == --gemini ]]; then flags+=(--gemini); fi
      PORT="$port" bash scripts/start-local.sh "${flags[@]}" 9>&-
      sleep 1
    fi
    echo 'Waiting for Spring Boot to finish starting…'
    for _ in {1..120}; do
      if spring_up "$api"; then break; fi
      managed spring || fail "Spring Boot exited. Check $state/spring.log"
      sleep 1
    done
    spring_up "$api" || fail "Spring Boot is still unavailable. Check $state/spring.log"
  fi
  spring_up "$site" || fail "Spring Boot responds on $port. Restart Vite with API_PORT=$port."
fi
if ! managed spring; then echo 'Reusing the existing backend. Keep its terminal open.'; fi

# Exercise a real history query through the proxy. Never print saved ideas or generate a report.
history='validation/history?size=1'
code=$(check_url "$history")
if [[ "$code" == 503 && "$action" != status ]]; then
  echo 'History is unavailable. Checking the existing PostgreSQL service.'
  PORT="$port" bash scripts/start-local.sh --database-only 9>&-
  for _ in {1..5}; do
    code=$(check_url "$history")
    if [[ "$code" != 503 ]]; then break; fi
    sleep 1
  done
fi
[[ "$code" == 200 ]] || fail "History returned HTTP $code. Check docker compose ps premisefold-db and the Spring log."
[[ "$(check_url validation/example)" == 200 ]] || fail 'The sample validation did not load. Check the running backend version.'
ready=$(get "$site/api/v1/health/ready") ||
  fail 'Readiness check failed. If an older Spring Boot is running, stop it in its terminal and rerun this command.'
echo 'Spring Boot, PostgreSQL, history and sample scoring are ready.'
case "$ready" in
  *'"CONFIGURED"'*) echo 'Gemini configured. No request was sent.' ;;
  *'"DISABLED"'*) echo 'New Gemini reports are off. To enable them, stop the backend and restart with --gemini.' ;;
  *) echo 'Check the private Gemini configuration before generating a report.' ;;
esac
if [[ -n "${CODESPACE_NAME:-}" ]]; then
  echo "Open https://${CODESPACE_NAME}-5173.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}/"
  echo 'In Codespaces, choose Ports → 5173 → Open in Browser. Keep visibility Private.'
else
  echo "Open $site/"
fi
