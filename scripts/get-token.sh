#!/usr/bin/env bash
# In access token để thử API. Ví dụ:
#   scripts/get-token.sh alice      token của user mẫu (alice, bob, admin)
#   scripts/get-token.sh --service  token của transaction-service
set -euo pipefail
cd "$(dirname "$0")/.."

name="${1:?Usage: $0 alice|bob|admin|--service}"
source .env

if [[ "$name" == "--service" ]]; then
    form="grant_type=client_credentials&client_id=transaction-service&client_secret=$TRANSACTION_SERVICE_CLIENT_SECRET"
else
    form="grant_type=password&client_id=dwallet-dev&username=$name@dwallet.local&password=$DEMO_USER_PASSWORD"
fi

curl -sS --fail-with-body --data @- \
    "http://localhost:$KEYCLOAK_PORT/realms/dwallet/protocol/openid-connect/token" <<< "$form" |
    sed -E 's/.*"access_token":"([^"]+)".*/\1/'
