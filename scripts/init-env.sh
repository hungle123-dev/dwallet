#!/usr/bin/env bash
# Tạo .env từ .env.example, điền secret ngẫu nhiên vào các biến còn trống.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -e .env ]]; then
    echo ".env already exists, nothing changed" >&2
    exit 1
fi

umask 077
while IFS= read -r line; do
    if [[ "$line" =~ ^[A-Z_]+=$ ]]; then
        line+="$(openssl rand -hex 16)"
    fi
    echo "$line"
done < .env.example > .env
echo "Created .env"
