#!/usr/bin/env bash
set -euo pipefail

credit_reference="${1:-}"
if [[ ! "$credit_reference" =~ ^CR-[0-9a-fA-F-]{36}$ ]]; then
  echo "Usage: $0 CR-<uuid>" >&2
  exit 2
fi

event_payload="$(docker compose exec -T postgres psql -U ebank -d ebank_credit -Atc \
  "SELECT payload FROM outbox_event WHERE reference = '$credit_reference' AND type = 'DECIDED' AND published_at IS NOT NULL ORDER BY occurred_at DESC LIMIT 1")"
if [[ -z "$event_payload" ]]; then
  echo "No published decision event found for $credit_reference" >&2
  exit 1
fi

printf '%s:%s\n' "$credit_reference" "$event_payload" |
  docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
    --bootstrap-server kafka:19092 --topic credit.events \
    --property parse.key=true --property key.separator=:
