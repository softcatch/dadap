# 다답 (Dadap)

**많은 문의에 다 답한다.** 여러 스토어의 구매 전·후 문의를 받아, 스토어 정책·법령과 고객의 주문 날짜를 근거로 AI가 답변 초안을 쓰고, 상담원이 확정해 답하는 문의 시스템입니다.

| 고객 — 내 주문에서 문의 | 상담원 — 주문 날짜로 짚은 초안과 근거 | 운영 — 지표 |
| --- | --- | --- |
| ![주문](demo/screenshots/01-orders.png) | ![초안](demo/screenshots/05-conflict.png) | ![지표](demo/screenshots/11-ops.png) |

> 네이버·각 브랜드와 무관한 학습용 프로젝트입니다.

## 흐름

```text
고객 ─┬─ 구매 전: 상품 목록에서 문의      ─▶ 스토어·모델 자동 입력 ─▶ 마스킹
       └─ 구매 후: 내 주문에서 문의 (본인 것만) ─▶ + 주문번호·수령 후 경과일
  └─ 근거 찾기 ─┬─ SQL    이 상품·스토어 공통·네이버 공통 정책 전부 (공식몰 조건 제외)
                └─ 벡터   법령·분쟁해결기준 상위 4건 (실패하면 정책만)
  └─ LLM 1회 ─┬─ 성공 → 검토 대기 (초안 + 근거 + 출처 + 확인일)
              └─ 실패 → 직접 작성 대기 (문의는 반드시 저장)
상담원: 고쳐서 확정 ─▶ 고객에게 공개
        동시에 확정하면 1명만 성공 (@Version 낙관적 락), 나머지는 409
```

## 구조

```text
React ─ nginx ─▶ Spring Boot ─▶ Oracle 23ai (업무 테이블 + VECTOR)
                    │    └────▶ OpenAI (초안 gpt-6-luna, 임베딩 text-embedding-3-small)
                    ▼
          Prometheus ─▶ Grafana (지표 11칸 + 5xx 경보)
```

## 실행

```bash
cp .env.example .env            # OPENAI_API_KEY 입력 (키 없이 시연하려면 SPRING_PROFILES_ACTIVE=fake-ai)
docker compose up -d --build    # 화면 http://localhost:3000 · Grafana http://127.0.0.1:3011 (admin / admin)
```

- 시드 계정: `customer1` `customer2` / `agent1` / `admin1`, 비밀번호 `pass1234`. 고객마다 가상 주문 2~3건이 처음 시작할 때 들어갑니다(날짜는 그날 기준).
- 시연 준비: `./demo/start.sh` — 빈 시연용 DB로 띄우고 예시 문의(customer1에게 구매 전 2건·구매 후 4건, 실제 LLM 6회. customer2는 비워 둠)까지 넣습니다. 끝나면 `./demo/stop.sh`로 원래 데이터로 돌아갑니다. 예시 문의만 다시 넣으려면 `python3 demo/seed.py`(겹치지 않음).
- 상품명은 확인한 네이버 상품 화면이 있으면 그 화면으로 연결됩니다.
- 시작할 때 `knowledge/`의 바뀐 문서만 다시 등록합니다. 스토어 문서가 하나라도 잘못되면 이전 내용을 유지합니다.
- `monitoring/grafana`의 경보를 바꾸면 `docker compose restart grafana`로 반영합니다. 장애 대응은 [runbook.md](runbook.md).

## 요구사항과 검증

| ID | 요구사항 | 확인 |
| --- | --- | --- |
| F1 | 스토어·모델 자동 입력 | `InquiryApiTest` |
| F2 | 저장·LLM·로그 마스킹 | `RegexMaskerTest`, `InquiryApiTest.noPiiAnywhere` |
| F3 | RAG, LLM 1회·재시도 0회·시간 제한 | `PolicySeedTest`, `OpenAiCallTest` |
| F4 | 근거 번호 검증, 근거 펼치기, 출처·확인일 | `OpenAiServiceTest` |
| F5 | LLM이 실패해도 저장 | `InquiryApiTest`, `OpenAiCallTest` |
| F6·F7 | 확정 전 숨김, 본인 문의만 | `InquiryApiTest` |
| F8 | 구매 전·후 문의, 본인 주문만, 경과일을 초안 근거로 | `OrderInquiryTest`, `OpenAiCallTest` |
| F9 | 동시 확정 1명만 · 다시 만들기가 확정을 덮지 않음 | `ConfirmConcurrencyTest` (20명 동시: 전 200이 12~17건 → 후 1건) |
| F10 | 목록 N+1 없음 (상품 4개: SQL 5번 → 2번) | `QueryCountTest` |
| O1·O2 | 한 번에 실행, 상태 확인·재시작 | 앱 강제 종료 → 자동 재시작, DB 정지 → 70초에 unhealthy |
| O3·O4 | 지표 4종, KPI 3개 | Grafana, `KpiTest` |
| O5 | 요청 번호 추적 | `RequestIdTest` |
| D1 | 시연 순서 11장면 재현 | `demo/shots.sh` |
| O6 | 5xx 경보 | DB를 멈춰 확인: 101초에 발생, 복구 61초 뒤 해제 |

## 테스트

| 범위 | 도구 | 개수 | 실행 |
| --- | --- | --- | --- |
| 서버 | JUnit 5 · MockMvc · Testcontainers(Oracle Free) | 123 | `cd backend && ./gradlew test` |
| 화면 | Vitest · Testing Library | 42 | `cd frontend && npm test` |
| 실행 중인 스택 전체 흐름 | Playwright | 8 | `./demo/e2e.sh` (시연용 DB 계정에서 실행 후 원래 데이터로 복귀) |

E2E만 실제 OpenAI를 호출합니다(실행 1회당 문의 1건). 서버 테스트는 외부 API를 부르지 않습니다.

## 지식창고 문서

| 문서 | 출처 |
| --- | --- |
| 전자상거래법 청약철회·환급 조문 발췌 | 국가법령정보센터 |
| 소비자분쟁해결기준 (일반기준, 인터넷쇼핑몰업·의복류·전자제품) | 공정거래위원회 고시, 소비자기본법 시행령 |
| 전자상거래(인터넷사이버몰) 표준약관 발췌 | 공정거래위원회 |
| 다답몰 운영정책 | **가상**. 실제 스토어 답변에 섞이지 않게 검색에서 제외 |

법령과 고시는 저작권법 제7조에 따라 보호받지 않는 저작물입니다. 각 파일 머리말에 출처 URL과 가져온 날짜를 적었습니다. `knowledge/sample-inquiries.md`에는 시연용 가상 문의 30건이 있습니다.

[스토어별 상품과 상담 정책](knowledge/stores/README.md)에 20개 스토어·브랜드의 모델 200개와 출처가 있습니다. 표 한 행(글은 한 문단)을 한 조각으로 Oracle `POLICY`에 넣습니다.

## 일부러 단순하게 둔 것 (다음 단계)

| 지금 | 한계 | 다음 단계 |
| --- | --- | --- |
| AI 처리를 요청 안에서 동기로 실행 (접수 응답 약 4~7초) | 동시 접수가 늘면 요청 스레드가 묶임 | 큐 기반 비동기 처리, 전후 수치 측정 |
| 고객 화면 30초 폴링 | 헛요청, 감지 지연 | 측정 후 SSE 푸시 + 서버 간 알림 |
| 시드 계정 4개 (메모리) | 회원가입 없음 | DB 사용자 테이블 |
| 상담원이 모든 스토어를 봄 | 스토어 간 정보 노출 | 스토어별 접근권한 + 열람 기록 |
