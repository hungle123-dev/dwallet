#!/usr/bin/env bash
# Kiểm cả hệ thống đang chạy trong Docker Compose, đi qua gateway bằng token thật của alice và bob.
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

# expect <các status chấp nhận, cách nhau bằng dấu |> <method> <path> <đoạn phải có trong body> [token] [json] [header]
expect() {
    local expected="$1" method="$2" path="$3" fragment="$4" token="${5:-}" json="${6:-}" header="${7:-}" status
    status="$(curl -s -o "$BODY" -w '%{http_code}' -X "$method" ${token:+-H "Authorization: Bearer $token"} \
        ${json:+-H 'Content-Type: application/json' -d "$json"} ${header:+-H "$header"} "$BASE_URL$path")"
    if [[ "|$expected|" != *"|$status|"* ]] || { [[ -n "$fragment" ]] && ! grep -qF "$fragment" "$BODY"; }; then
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
expect '201|200' POST /api/v1/users/me/onboarding '"kycStatus":' "$alice"
expect 200 POST /api/v1/users/me/onboarding '"email":"alice@dwallet.local"' "$alice"
expect 200 GET /api/v1/users/me '"phoneNumber":"+84900000001"' "$alice"

# Ví được mở qua Kafka, phải có trong 5 giây sau onboarding.
for _ in {1..10}; do
    [[ "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $alice" "$BASE_URL/api/v1/wallets/me")" == 200 ]] && break
    sleep 0.5
done
expect 200 GET /api/v1/wallets/me '"status":"ACTIVE"' "$alice"
expect 200 GET /api/v1/wallets/me/statement '"items"' "$alice"

# Chuyển tiền: bob cần có hồ sơ và ví, alice cần có tiền và PIN.
bob="$(scripts/get-token.sh bob)"
expect '201|200' POST /api/v1/users/me/onboarding '"phoneNumber":"+84900000002"' "$bob"
for _ in {1..10}; do
    [[ "$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $bob" "$BASE_URL/api/v1/wallets/me")" == 200 ]] && break
    sleep 0.5
done
expect 204 PUT /api/v1/users/me/pin '' "$alice" '{"pin":"281947","currentPin":"281947"}'

# KYC được duyệt sau 10 giây. Chạy lại trên dữ liệu cũ thì đã được duyệt từ trước.
expect '202|409' POST /api/v1/users/me/kyc '' "$alice" \
    '{"fullName":"Alice Nguyen","idNumber":"001099000001","faceSample":"face-of-alice"}'
expect '202|409' POST /api/v1/users/me/kyc '' "$bob" \
    '{"fullName":"Bob Tran","idNumber":"001099000002","faceSample":"face-of-bob"}'
for token in "$alice" "$bob"; do
    for _ in {1..20}; do
        curl -s -H "Authorization: Bearer $token" "$BASE_URL/api/v1/users/me" | grep -qF '"kycStatus":"VERIFIED"' && break
        sleep 1
    done
    expect 200 GET /api/v1/users/me '"kycStatus":"VERIFIED"' "$token"
done
scripts/topup.sh alice 500000 >/dev/null

balance() {
    curl -sS --fail-with-body -H "Authorization: Bearer $1" "$BASE_URL/api/v1/wallets/me" |
        sed -E 's/.*"amount":([0-9]+).*/\1/'
}
new_key() {
    openssl rand -hex 16 | sed -E 's/(.{8})(.{4})(.{4})(.{4})(.{12})/\1-\2-\3-\4-\5/'
}

alice_before="$(balance "$alice")"
bob_before="$(balance "$bob")"

key="$(new_key)"
transfer='{"recipientPhone":"+84900000002","amount":{"amount":150000,"currency":"VND"},"pin":"281947"}'
expect 200 POST /api/v1/transfers '"status":"COMPLETED"' "$alice" "$transfer" "Idempotency-Key: $key"
# Gửi lại cùng key không trừ tiền lần nữa.
expect 200 POST /api/v1/transfers '"status":"COMPLETED"' "$alice" "$transfer" "Idempotency-Key: $key"

if (( $(balance "$alice") != alice_before - 150000 || $(balance "$bob") != bob_before + 150000 )); then
    echo "FAILED  balances are wrong after the transfer" >&2
    exit 1
fi
echo "OK      150000 moved from alice to bob exactly once"

# Cùng giao dịch đó ở hai phía: danh sách, chi tiết và sao kê.
id="$(sed -E 's/.*"transactionId":"([^"]+)".*/\1/' "$BODY")"
expect 200 GET '/api/v1/transactions?limit=1' "\"transactionId\":\"$id\",\"type\":\"TRANSFER\",\"direction\":\"OUT\"" "$alice"
expect 200 GET '/api/v1/transactions?limit=1' "\"transactionId\":\"$id\",\"type\":\"TRANSFER\",\"direction\":\"IN\"" "$bob"
expect 200 GET "/api/v1/transactions/$id" '"history"' "$bob"
expect 200 GET '/api/v1/wallets/me/statement?limit=1' "\"transactionReferenceId\":\"$id\"" "$alice"
expect 200 GET '/api/v1/wallets/me/statement?limit=1' "\"transactionReferenceId\":\"$id\"" "$bob"

# Cả hai bên nhận email trong 30 giây. Lệnh chuyển đã gửi hai lần nhưng mỗi người chỉ có một email.
emails() {
    curl -sS --fail-with-body "http://localhost:${MAILPIT_PORT:-8025}/api/v1/search?query=%22$id%22" |
        sed -E 's/.*"messages_count":([0-9]+).*/\1/'
}
for _ in {1..30}; do
    [[ "$(emails)" == 2 ]] && break
    sleep 1
done
sleep 2
if [[ "$(emails)" != 2 ]]; then
    echo "FAILED  expected 2 emails about transaction $id but got $(emails)" >&2
    exit 1
fi
echo "OK      alice and bob each got one email"

# Trên 10 triệu phải kèm mã xác thực khuôn mặt, mỗi mã dùng được một lần. Chuyển nhiều hơn số dư nên tiền không đi.
too_much="$(( $(balance "$alice") + 1 ))"
(( too_much > 10000000 )) || too_much=10000001
large() {
    echo "{\"recipientPhone\":\"+84900000002\",\"amount\":{\"amount\":$too_much,\"currency\":\"VND\"},\"pin\":\"281947\"$1}"
}
if (( too_much <= 20000000 )); then
    expect 422 POST /api/v1/transfers '"code":"FACE_CHECK_REQUIRED"' "$alice" "$(large '')" "Idempotency-Key: $(new_key)"
    expect 201 POST /api/v1/users/me/face-checks '"faceCheckToken"' "$alice" '{"faceSample":"face-of-alice"}'
    face="$(sed -E 's/.*"faceCheckToken":"([^"]+)".*/\1/' "$BODY")"
    face=",\"faceCheckToken\":\"$face\""
    expect 422 POST /api/v1/transfers '"code":"INSUFFICIENT_FUNDS"' "$alice" "$(large "$face")" "Idempotency-Key: $(new_key)"
    expect 422 POST /api/v1/transfers '"code":"INVALID_FACE_CHECK"' "$alice" "$(large "$face")" "Idempotency-Key: $(new_key)"
fi

# Thu tiền: mở phiên qua payment-service, trả tiền ở cổng thanh toán giả lập, kết quả về bằng webhook qua gateway.
simulator() {
    BASE_URL="http://localhost:${SIMULATOR_PORT:-8090}" expect "$@"
}
reference="$(new_key)"
simulator 401 POST /api/v1/checkout-sessions '' '' \
    "{\"reference\":\"$reference\",\"amount\":{\"amount\":500000,\"currency\":\"VND\"}}"
# /internal chỉ gọi được từ trong mạng Docker. Token đưa qua stdin để không nằm trên dòng lệnh của máy host.
checkout="$(docker compose --profile apps exec -T payment-service sh -c '
    read -r token
    wget -qO- --header "Authorization: Bearer $token" --header "Content-Type: application/json" \
        --post-data "$1" http://127.0.0.1:8084/internal/payments' sh \
    "{\"transactionId\":\"$reference\",\"amount\":{\"amount\":500000,\"currency\":\"VND\"}}" <<< "$service" |
    sed -E 's/.*"checkoutUrl":"[^"]*(\/checkout\/[^"]+)".*/\1/')"
simulator 200 GET "$checkout" '500.000'
simulator 302 POST "$checkout/pay" ''
payment_status() {
    docker compose exec -T postgres psql -U postgres -d payment_db -tAc \
        "SELECT status FROM payments WHERE transaction_id = '$reference'"
}
for _ in {1..10}; do
    [[ "$(payment_status)" == SUCCEEDED ]] && break
    sleep 1
done
if [[ "$(payment_status)" != SUCCEEDED ]]; then
    echo "FAILED  payment $reference is $(payment_status) after it was paid" >&2
    exit 1
fi
echo "OK      payment $reference was confirmed by webhook"
expect 401 POST /api/v1/payments/webhooks/simulator '"code":"UNAUTHENTICATED"' '' '{}' 'X-Signature: t=1,v1=0'

expect 404 POST /internal/postings '"code":"RESOURCE_NOT_FOUND"' "$service"

docker compose --profile apps stop user-service &>/dev/null
expect 503 GET /api/v1/users/me '"code":"DEPENDENCY_UNAVAILABLE"' "$alice"

echo "PASSED"
