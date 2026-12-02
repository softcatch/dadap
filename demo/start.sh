#!/bin/sh
# 시연용 DB 계정(dadap_demo)만 새로 만들고 앱을 그 계정으로 띄운 뒤 예시 문의 6건을 넣는다(실제 LLM 6회).
# 원래 데이터(dadap)는 건드리지 않는다. NO_SEED=1이면 예시 문의를 넣지 않는다(E2E·촬영은 빈 화면에서 시작해야 한다).
set -e
cd "$(dirname "$0")/.."
docker compose up -d --wait oracle
docker compose stop backend
docker compose exec -T oracle sqlplus -s -l "system/${ORACLE_PASSWORD:-oracle}@localhost/FREEPDB1" <<'SQL'
whenever sqlerror exit failure
begin
  execute immediate 'drop user dadap_demo cascade';
exception when others then if sqlcode != -1918 then raise; end if;   -- 처음이면 없다
end;
/
create user dadap_demo identified by dadap_demo default tablespace users quota unlimited on users;
grant db_developer_role to dadap_demo;
SQL
DB_USER=dadap_demo DB_PASSWORD=dadap_demo docker compose up -d --build --wait
[ "${NO_SEED:-0}" = 1 ] || python3 demo/seed.py   # 위에서 저장소 루트로 cd 했다
echo "시연 준비 완료: http://localhost:3000  ·  끝나면 demo/stop.sh"
