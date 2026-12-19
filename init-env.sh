#!/bin/sh
# .env.example을 바탕으로 비밀값을 무작위로 채운 .env를 만든다. 이미 있으면 덮어쓰지 않는다.
set -eu
cd "$(dirname "$0")"

if [ -e .env ]; then
    echo ".env가 이미 있어서 그대로 둡니다. 새로 만들려면 먼저 지워 주세요."
    exit 1
fi

umask 077
while IFS= read -r line; do
    case "$line" in
        *=__GENERATE__) echo "${line%%=*}=$(openssl rand -hex 32)" ;;
        *) echo "$line" ;;
    esac
done < .env.example > .env
echo ".env를 만들었습니다."
