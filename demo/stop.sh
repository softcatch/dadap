#!/bin/sh
# 원래 데이터로 돌아간다.
set -e
cd "$(dirname "$0")/.."
DB_USER=dadap DB_PASSWORD=dadap docker compose up -d --wait
