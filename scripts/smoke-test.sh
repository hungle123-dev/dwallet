#!/usr/bin/env bash
# Kiểm cả hệ thống đang chạy trong Docker Compose, đi qua gateway bằng token thật của alice.
set -euo pipefail
cd "$(dirname "$0")/.."

source .env
BASE_URL="http://localhost:$GATEWAY_PORT"
BODY="$(mktemp)"

cleanup() {
    rm -f "$BODY"
    docker compose --profile apps up -d --wait user-service &>/dev/null
}
trap cleanup EXIT

# expect <các status chấp nhận, cách nhau bằng dấu |> <method> <path> <đoạn phải có trong body> [token]
expect() {
    local expected="$1" method="$2" path="$3" fragment="$4" token="${5:-}" status
    status="$(curl -s -o "$BODY" -w '%{http_code}' -X "$method" ${token:+-H "Authorization: Bearer $token"} "$BASE_URL$path")"
    if [[ "|$expected|" != *"|$status|"* ]] || ! grep -qF "$fragment" "$BODY"; then
        echo "FAILED  $method $path: expected $expected with '$fragment' but got $status: $(cat "$BODY")" >&2
        exit 1
    fi
    echo "OK      $method $path -> $status"
}

alice="$(scripts/get-token.sh alice)"
service="$(scripts/get-token.sh --service)"

expect 401 GET /api/v1/users/me '"code":"UNAUTHENTICATED"'

# Chạy lại trên dữ liệu cũ thì alice đã có hồ sơ.
expect '404|200' GET /api/v1/users/me '' "$alice"
expect '201|200' POST /api/v1/users/me/onboarding '"kycStatus":"NONE"' "$alice"
expect 200 POST /api/v1/users/me/onboarding '"email":"alice@dwallet.local"' "$alice"
expect 200 GET /api/v1/users/me '"phoneNumber":"+84900000001"' "$alice"

# Ví được mở qua Kafka, phải có trong 5 giây sau onboarding.
for _ in {1..10}; do
    [[ "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $alice" "$BASE_URL/api/v1/wallets/me")" == 200 ]] && break
    sleep 0.5
done
expect 200 GET /api/v1/wallets/me '"status":"ACTIVE"' "$alice"
expect 200 GET /api/v1/wallets/me/statement '"items"' "$alice"

expect 404 POST /internal/postings '"code":"RESOURCE_NOT_FOUND"' "$service"

docker compose --profile apps stop user-service &>/dev/null
expect 503 GET /api/v1/users/me '"code":"DEPENDENCY_UNAVAILABLE"' "$alice"

echo "PASSED"
