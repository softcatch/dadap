# 5xx 경보 대응

경보: Grafana(http://127.0.0.1:3011) → Alerting → `5xx 비율 5% 초과` (1분 이상)

1. **살아 있나** — `docker compose ps`에서 healthy가 아닌 컨테이너를 찾는다. Grafana "살아 있는 서버 수"와 비교한다.
2. **어디가 찼나** — Grafana에서 경보 시각의 DB 커넥션(대기 > 0) · 요청 스레드(200 근처) · CPU를 본다. 가장 먼저 찬 것이 원인 후보다.
3. **무슨 오류인가** — `docker compose logs --since 10m backend | grep -E 'ERROR| 5[0-9]{2} '`에서 요청 번호를 찾고, 그 번호로 다시 검색해 한 요청의 로그만 모은다.
4. **되살린다** — DB면 `docker compose restart oracle`, 앱이면 `docker compose restart backend`. LLM 장애는 5xx가 아니라 초안 실패로 나타나며 문의는 저장되므로 재시작하지 않는다.
5. **기록한다** — 시작·복구 시각, 원인, 다시 막을 방법을 RCA로 남긴다. 경보가 풀린 것을 확인하고 끝낸다.
