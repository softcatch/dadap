#!/bin/sh
# 시연 환경을 초기화하고 순서대로 화면을 찍는다(실제 LLM 3회). 실패해도 원래 데이터로 돌아간다.
set -e
DEMO=$(cd "$(dirname "$0")" && pwd)
trap "$DEMO/stop.sh" EXIT
NO_SEED=1 "$DEMO/start.sh"
cd "$DEMO/../e2e" && npx playwright test -c demo.config.ts
