#!/bin/sh
# E2E를 시연용 DB 계정(dadap_demo)에서 돌린다. 원래 데이터(dadap)에 테스트 문의가 쌓이지 않는다.
set -e
DEMO=$(cd "$(dirname "$0")" && pwd)
trap "$DEMO/stop.sh" EXIT
NO_SEED=1 "$DEMO/start.sh"
cd "$DEMO/../e2e" && npx playwright test "$@"
