#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
run_dir="$root/.run"
mkdir -p "$run_dir"

if [[ -f "$root/.env" ]]; then
  set -a
  # shellcheck disable=SC1091
  source "$root/.env"
  set +a
fi

java_bin="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! command -v "$java_bin" >/dev/null 2>&1; then
  echo "Java 21 is required. Set JAVA_HOME to a JDK 21 installation." >&2
  exit 1
fi

start() {
  local service="$1"
  local jar="$root/backend/$service/target/$service-1.0.0.jar"
  local pid_file="$run_dir/$service.pid"
  local max_heap="256m"
  if [[ "$service" == "ebank-chatbot" ]]; then max_heap="384m"; fi
  if [[ ! -f "$jar" ]]; then
    echo "Missing $jar. Run: mvn -f backend/pom.xml package" >&2
    exit 1
  fi
  if [[ -f "$pid_file" ]] && kill -0 "$(cat "$pid_file")" 2>/dev/null; then
    echo "$service already running (PID $(cat "$pid_file"))"
    return
  fi
  setsid nohup "$java_bin" -Xms64m -Xmx"$max_heap" -jar "$jar" > "$run_dir/$service.log" 2>&1 < /dev/null &
  echo "$!" > "$pid_file"
  echo "Started $service (PID $!)"
}

wait_for() {
  local service="$1" url="$2" expected="$3" code
  for _ in {1..60}; do
    code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 2 "$url" || true)"
    if [[ "$code" == "$expected" ]]; then
      echo "$service ready"
      return
    fi
    if ! kill -0 "$(cat "$run_dir/$service.pid")" 2>/dev/null; then
      tail -40 "$run_dir/$service.log" >&2
      echo "$service stopped before becoming ready" >&2
      exit 1
    fi
    sleep 2
  done
  tail -40 "$run_dir/$service.log" >&2
  echo "$service did not become ready" >&2
  exit 1
}

start discovery-service
wait_for discovery-service http://localhost:8761 200

for service in customer-service ebank-service gateway credit-service notification-service; do
  start "$service"
done
wait_for customer-service http://localhost:8056/actuator/health 200
wait_for ebank-service http://localhost:8057/actuator/health 200
wait_for credit-service http://localhost:8059/credit-requests 401
wait_for notification-service http://localhost:8060/notifications/mine 401
wait_for gateway http://localhost:9999/credit-requests 401

start ebank-chatbot
wait_for ebank-chatbot http://localhost:8058/actuator/health 200
echo "Backend ready. Logs: $run_dir"
