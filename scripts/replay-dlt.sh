#!/usr/bin/env bash
# Gửi lại message từ dead letter topic về topic gốc, sau khi đã sửa nguyên nhân. Ví dụ:
#   scripts/replay-dlt.sh transaction.events.v1.notification-service.dlt transaction.events.v1
# Message hỏng, không cần gửi lại thì ghi offset của nó ở cuối để bỏ qua:
#   scripts/replay-dlt.sh transaction.events.v1.notification-service.dlt transaction.events.v1 12 15
# Chạy lại thì chỉ gửi những message mới vào DLT sau lần trước. Quá 7 ngày không chạy thì Kafka quên mốc này và
# script gửi lại từ đầu; bên nhận chống xử lý trùng nên không sao.
set -euo pipefail
cd "$(dirname "$0")/.."

if (( $# < 2 )); then
    echo "Usage: $0 <dlt-topic> <target-topic> [offset to skip]..." >&2
    exit 1
fi
if [[ "$1" != "$2".*dlt ]]; then
    echo "$1 is not a dead letter topic of $2" >&2
    exit 1
fi

# Chỉ chép key và nội dung. Header của lần xử lý cũ (số lần đã thử, giờ hẹn) phải bỏ, nếu không retry topic sẽ đếm tiếp.
docker compose exec -T kafka bash -s -- "$@" <<'REPLAY'
set -euo pipefail
dlt="$1"
target="$2"
shift 2
skip="$*"
group=replay-dlt
server=(--bootstrap-server localhost:29092)
cd /opt/kafka/bin

offset() {
    ./kafka-get-offsets.sh "${server[@]}" --topic "$dlt" --time "$1" </dev/null | cut -d: -f3
}
for topic in "$dlt" "$target"; do
    if ! ./kafka-topics.sh "${server[@]}" --describe --topic "$topic" </dev/null &>/dev/null; then
        echo "Topic $topic does not exist" >&2
        exit 1
    fi
done

# DLT chỉ có một partition.
start="$(offset earliest)"
end="$(offset latest)"
done="$({ ./kafka-consumer-groups.sh "${server[@]}" --group "$group" --describe --offsets </dev/null 2>/dev/null || true; } |
    awk -v topic="$dlt" '$2 == topic && $4 ~ /^[0-9]+$/ { print $4 }')"
if [[ -n "$done" ]] && (( done > start )); then
    start="$done"
fi
count=$(( end - start ))
if (( count == 0 )); then
    echo "Nothing to replay in $dlt"
    exit 0
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
if ! ./kafka-console-consumer.sh "${server[@]}" --topic "$dlt" --partition 0 --offset "$start" \
    --max-messages "$count" --timeout-ms 20000 --formatter-property print.offset=true \
    --formatter-property print.key=true --formatter-property key.separator=$'\t' \
    </dev/null >"$work/read" 2>"$work/errors"; then
    cat "$work/errors" >&2
    exit 1
fi

# Mỗi dòng là "Offset:<số> <key> <nội dung>". Công cụ của Kafka gửi theo từng dòng nên không gửi được message có xuống dòng.
awk -v skip="$skip" -v count="$count" '
    BEGIN { split(skip, list, " "); for (i in list) skipped[list[i]] = 1 }
    /^Offset:[0-9]+\t/ {
        offset = substr($0, 8, index($0, "\t") - 8)
        seen++
        header = 1
    }
    offset in skipped { next }
    !header || /\r/ {
        print "Message at offset " offset " has a line break and cannot be replayed; add " offset \
            " to the command to skip it. Nothing was sent" > "/dev/stderr"
        failed = 1
        exit 1
    }
    { print substr($0, index($0, "\t") + 1); header = 0 }
    END {
        if (!failed && seen != count) {
            print "Read " seen + 0 " of " count " message(s). Nothing was sent" > "/dev/stderr"
            exit 1
        }
    }' "$work/read" >"$work/send"

sent="$(wc -l <"$work/send")"
if (( sent > 0 )); then
    ./kafka-console-producer.sh "${server[@]}" --topic "$target" --sync --command-property acks=all \
        --reader-property parse.key=true --reader-property key.separator=$'\t' <"$work/send"
fi

# Ghi nhận sau khi đã gửi xong: hỏng giữa chừng thì lần sau gửi lại từ đầu.
./kafka-consumer-groups.sh "${server[@]}" --group "$group" --topic "$dlt:0" --reset-offsets --to-offset "$end" \
    --execute </dev/null >/dev/null
echo "Replayed $sent message(s) from $dlt to $target, skipped $(( count - sent ))"
REPLAY
