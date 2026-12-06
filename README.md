<img src="docs/brand/dadap-icon.svg" width="72" alt="다답 아이콘: 근거 줄과 확인 표시가 있는 답변 말풍선">

# 다답 (Dadap)

**여러 스토어의 구매 전·후 문의를 받아, 정책·법령·주문 날짜를 근거로 AI가 초안을 쓰고 상담원이 확정해 답하는 문의 시스템입니다.**

> 네이버·각 브랜드와 무관한 학습용 프로젝트입니다. 주문은 가상 데이터입니다.

## 흐름

```text
1막 고객    내 주문(구매 후) 또는 상품 목록(구매 전)에서 문의 ─▶ 개인정보 가림          01~03
2막 상담원  문의함 ─▶ 초안 + 근거(정책·법령·주문 날짜) ─▶ 고쳐서 확정 ─▶ 고객에게 공개   04~10
3막 운영    Grafana로 지연·오류·초안 성공률 확인                                        11
```

| 01 내 주문에서 문의 | 03 전화번호는 저장 전에 가림 | 04 스토어 5곳의 문의가 한곳에 |
| --- | --- | --- |
| ![01](demo/screenshots/01-orders.png) | ![03](demo/screenshots/03-masked.png) | ![04](demo/screenshots/04-inbox.png) |
| 받은 상품을 고르면 스토어·모델·주문번호·수령일이 자동으로 붙습니다 (F1·F8) | 본문의 전화번호·이메일 등은 DB·로그·LLM에 원문이 남지 않습니다 (F2) | 구매 전·후 표시와 함께 검토할 문의가 모입니다 |

| 05 주문 날짜로 기한을 짚은 초안 | 08 확정 전에는 고객에게 안 보임 | 11 운영 지표 |
| --- | --- | --- |
| ![05](demo/screenshots/05-conflict.png) | ![08](demo/screenshots/08-hidden.png) | ![11](demo/screenshots/11-ops.png) |
| 수령 후 10일 → 7일·14일 정책을 둘 다 근거로 보여 주고 기한 안/밖을 짚습니다 (F3·F4) | 상담원이 고쳐 확정해야 답변이 나갑니다. 동시에 확정하면 1명만 성공합니다 (F6·F9) | p95 지연·오류율·포화도와 초안 성공률을 한 화면에서 봅니다 (O3·O4) |

11장면 전체는 [demo/screenshots](demo/screenshots)에 있고, `./demo/shots.sh` 한 번으로 다시 찍습니다.

## 구조

```text
React ─ nginx ─▶ Spring Boot ─▶ Oracle 23ai (업무 테이블 + VECTOR)
                    │    └────▶ OpenAI (초안 gpt-6-luna · 임베딩 text-embedding-3-small)
                    ▼
          Prometheus ─▶ Grafana (지표 + 5xx 경보)

backend/src/main/java/com/dadap
  inquiry/    문의 접수·마스킹·초안·확정 (핵심 흐름)
  order/      가상 주문, 본인 주문 조회
  store/      스토어·상품·정책 (knowledge/stores 문서를 시작할 때 동기화)
  ai/         근거 찾기(SQL 정책 + 벡터 법령), LLM 호출, 근거 번호 검증
  knowledge/  법령·분쟁해결기준 문서 벡터 등록
  security/   로그인·역할 (고객 / 상담원 / 관리자)
  common/     요청 번호, 오류 응답
frontend/     고객 화면(/orders /products /inquiries) · 상담원 화면(/admin)
knowledge/    정책·법령 원문 (출처·확인일 포함)
monitoring/   Prometheus · Grafana 설정
demo/         시연 DB 전환 · 예시 문의 · 촬영 · E2E 스크립트
e2e/          Playwright
```

## 실행

```bash
cp .env.example .env            # OPENAI_API_KEY 입력 (키 없이 보려면 SPRING_PROFILES_ACTIVE=fake-ai)
docker compose up -d --build    # 화면 http://localhost:3000 · Grafana http://127.0.0.1:3011 (admin / admin)
./demo/start.sh                 # 빈 시연용 DB + customer1 예시 문의 6건 (실제 LLM 6회)
./demo/stop.sh                  # 원래 데이터로 복귀
```

계정은 `customer1` `customer2` / `agent1` / `admin1`, 비밀번호 `pass1234`입니다. customer2는 일부러 비워 두어 남의 문의가 안 보이는 것을 확인할 수 있습니다. 장애 대응 순서는 [runbook.md](runbook.md)에 있습니다.

## 요구사항과 검증

| ID | 요구사항 | 확인 |
| --- | --- | --- |
| F1·F8 | 구매 전은 상품, 구매 후는 본인 주문에서 문의 (남의 주문은 404) | `InquiryApiTest`, `OrderInquiryTest` |
| F2 | 저장·로그·LLM 전에 개인정보 마스킹 | `RegexMaskerTest`, `InquiryApiTest.noPiiAnywhere` |
| F3·F3-1 | 접수 때 LLM 1회 자동 초안 (20초 제한, 재시도 없음), 상담원이 다시 만들기 | `OpenAiCallTest`, `AdminInquiryApiTest` |
| F4 | 없는 근거 번호 삭제, 근거 펼치기, 출처·확인일 | `OpenAiServiceTest` |
| F5 | LLM이 실패해도 문의 저장 | `InquiryApiTest` |
| F6·F7 | 확정 전 숨김, 본인 문의만 | `InquiryApiTest` |
| F9 | 동시 확정은 1명만 (20명 동시: 성공 12~17건 → 1건) | `ConfirmConcurrencyTest` |
| F10 | 목록 N+1 없음 (상품 4개: SQL 5번 → 2번) | `QueryCountTest` |
| O1~O6 | 한 번에 실행, 자동 재시작, 지표·KPI, 요청 번호, 5xx 경보 | `KpiTest`, `RequestIdTest`, 장애 주입 (DB 정지 → 101초에 경보) |

| 테스트 | 개수 | 실행 |
| --- | --- | --- |
| 서버 (JUnit · Testcontainers Oracle) | 123 | `cd backend && ./gradlew test` |
| 화면 (Vitest) | 42 | `cd frontend && npm test` |
| 전체 흐름 (Playwright, 실제 LLM) | 8 | `./demo/e2e.sh` |

## 근거 자료

원격에는 공공 자료만 있습니다. 법령·분쟁해결기준·표준약관(`knowledge/01~03`, 저작권법 제7조)은 파일마다 출처와 가져온 날짜를 적었습니다. 스토어 20곳의 상품·상담 정책(`knowledge/stores/`)과 가상 자료는 로컬에만 둡니다. 같은 형식으로 `knowledge/stores/`에 문서를 두면 시작할 때 표 한 행을 한 조각으로 Oracle에 넣습니다. 형식은 [테스트용 예시](backend/src/test/resources/knowledge/stores)를 보면 됩니다.

## 일부러 단순하게 둔 것

| 지금 | 한계 | 다음 단계 |
| --- | --- | --- |
| AI 초안을 요청 안에서 동기로 만듦 (접수 4~7초) | 접수가 몰리면 요청 스레드가 묶임 | 큐로 분리, 전후 측정 |
| 고객 화면 30초 폴링 | 헛요청, 늦은 알림 | SSE + 서버 간 알림 |
| 시드 계정 4개 (메모리) | 회원가입 없음 | DB 사용자 테이블 |
| 상담원이 모든 스토어를 봄 | 스토어 간 정보 노출 | 스토어별 권한 + 열람 기록 |
