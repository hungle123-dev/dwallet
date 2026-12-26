#!/usr/bin/env bash
# Nạp tiền vào ví ở máy dev, vì luồng nạp thật chưa có. Ví dụ: scripts/topup.sh alice 500000
set -euo pipefail
cd "$(dirname "$0")/.."

usage="Usage: $0 alice|bob|admin <amount>"
name="${1:?$usage}"
amount="${2:?$usage}"
source .env

token="$(scripts/get-token.sh "$name")"
owner="$(curl -sS --fail-with-body -H "Authorization: Bearer $token" "http://localhost:$GATEWAY_PORT/api/v1/users/me" |
    sed -E 's/.*"id":"([^"]+)".*/\1/')"
reference="$(openssl rand -hex 16 | sed -E 's/(.{8})(.{4})(.{4})(.{4})(.{12})/\1-\2-\3-\4-\5/')"

body="{\"referenceId\":\"$reference\",\"postingType\":\"TOPUP_CREDIT\",\"ownerId\":\"$owner\",\"amount\":{\"amount\":$amount,\"currency\":\"VND\"}}"

# /internal chỉ gọi được từ trong mạng Docker. Token đưa qua stdin để không nằm trên dòng lệnh.
scripts/get-token.sh --service | docker compose --profile apps exec -T wallet-service sh -c '
    read -r token
    wget -qO- --header "Authorization: Bearer $token" --header "Content-Type: application/json" \
        --post-data "$1" http://127.0.0.1:8082/internal/postings' sh "$body" >/dev/null
echo "Added $amount VND to the wallet of $name"
