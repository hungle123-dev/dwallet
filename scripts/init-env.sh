#!/usr/bin/env bash
# Tạo .env từ .env.example, điền secret ngẫu nhiên vào các biến còn trống.
# Đã có .env thì chỉ điền những secret còn thiếu hoặc còn trống, không đổi gì khác.
set -euo pipefail
cd "$(dirname "$0")/.."

umask 077

# Gán riêng ở chỗ gọi, để openssl lỗi thì script dừng thay vì ghi secret rỗng.
new_secret() {
    openssl rand -hex 32
}

if [[ ! -e .env ]]; then
    while IFS= read -r line; do
        if [[ "$line" =~ ^[A-Z_]+=$ ]]; then
            secret="$(new_secret)"
            line+="$secret"
        fi
        echo "$line"
    done < .env.example > .env
    echo "Created .env"
    exit
fi

added=()
for name in $(sed -nE 's/^([A-Z_]+)=$/\1/p' .env.example); do
    grep -qE "^$name=." .env && continue
    secret="$(new_secret)"
    if grep -qE "^$name=$" .env; then
        sed -i "s/^$name=$/$name=$secret/" .env
    else
        # Dòng cuối có thể chưa xuống dòng.
        [[ -z "$(tail -c 1 .env)" ]] || echo >> .env
        echo "$name=$secret" >> .env
    fi
    added+=("$name")
done
if (( ${#added[@]} == 0 )); then
    echo ".env already has every secret, nothing changed"
else
    echo "Added to .env: ${added[*]}"
fi
