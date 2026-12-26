#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
run_dir="$root/.run"

for service in ebank-chatbot notification-service credit-service gateway ebank-service customer-service discovery-service; do
  pid_file="$run_dir/$service.pid"
  [[ -f "$pid_file" ]] || continue
  pid="$(cat "$pid_file")"
  if kill -0 "$pid" 2>/dev/null; then
    kill "$pid"
    echo "Stopped $service (PID $pid)"
  fi
  rm -f "$pid_file"
done
