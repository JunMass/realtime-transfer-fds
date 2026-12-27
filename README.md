# Realtime Transfer FDS

[![CI](https://github.com/JunMass/realtime-transfer-fds/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JunMass/realtime-transfer-fds/actions/workflows/ci.yml)

Kafka 기반 비동기 계좌 이체와 규칙 기반 이상거래 탐지(FDS)를 구현한 Spring Boot 백엔드입니다. 같은 요청이 다시 오거나, 이체가 동시에 몰리거나, 이체 뒤 탐지·알림이 실패해도 **잔액과 처리 상태를 끝까지 설명할 수 있는 구조**를 목표로 했습니다.

> 학습용 개인 프로젝트이며 모든 데이터는 합성 데이터입니다. 실제 금융 서비스가 아닙니다.

<p align="center">
  <img src="docs/images/stage15/02-transfer-completed.png" width="720" alt="웹 데모 화면: 계좌 1에서 계좌 2로 1,000원 이체가 완료되고 FDS 평가까지 끝난 상태">
</p>

[포트폴리오 PDF (7쪽)](output/pdf/Realtime_Transfer_FDS_Portfolio.pdf) · [데모 화면 더 보기](docs/STAGE_15_MANUAL_TEST.md#화면-캡처) — 정상 이체, 같은 요청 재전송, 잔액 부족, FDS 경고, 모바일 화면

## 핵심 내용

- **중복과 동시 이체에도 잔액은 한 번만 바뀝니다.** requestId를 확인하고, 두 계좌를 ID 순서로 잠근 뒤 다시 확인합니다. 출금·입금·거래 저장은 하나의 DB 트랜잭션이고, `request_id UNIQUE`가 마지막 방어선입니다.
- **접수와 완료를 구분합니다.** API는 Kafka 발행이 확인되면 `202 Accepted`를 돌려줍니다. 처리 결과는 requestId로 조회하며, 이체 상태와 FDS 상태를 따로 보여 줍니다.
- **실패를 숨기지 않습니다.** 오류를 분류해 일시적인 오류만 제한된 횟수로 재시도합니다. 업무 실패와 잘못된 메시지는 감사 기록과 DLT로 남깁니다. 커밋 결과가 불확실하면 DB를 다시 확인한 뒤에만 처리를 마칩니다.
- **FDS는 이체와 별도 상태로 관리합니다.** Redis Lua 스크립트로 시간 구간별 이체 빈도·금액 합계·서로 다른 수취인 수를 원자적으로 집계하고, 판단 근거를 JSONB로 저장합니다. 매 평가에서 PostgreSQL의 완료 거래 ID와 대조합니다. 누락이 있으면 해당 구간을 DB에서 다시 집계하고, 확인 한도를 넘으면 이력 부족으로 남깁니다.

## 처리 흐름

```mermaid
flowchart LR
  UI["웹 데모 / API 클라이언트"] --> API["Spring MVC · 인증"]
  API --> K["Kafka transfer-command"]
  K --> C["Consumer"]
  C --> DB["PostgreSQL: 이체 트랜잭션"]
  DB --> E["커밋 후 내부 이벤트"]
  E --> F["FDS · Redis 집계"]
  F --> A["PostgreSQL: 평가 상태 · 경고"]
  A --> N["알림 Worker (선택 활성화)"]
  N --> S["Slack"]
  C --> D["실패 기록 · DLT"]
```

하나의 Spring Boot 애플리케이션 안에서 역할을 나눴습니다. 커밋 후 이벤트는 프로세스 내부 Spring 이벤트이고 Outbox는 구현하지 않았습니다. 대신 이체 행의 FDS 상태(`PENDING`)가 DB에 남아 있어, 서버가 중간에 멈춰도 복구 스케줄러(설정으로 활성화)가 다시 평가합니다. 허용 지연(기본 5분)을 넘긴 거래는 평가하지 않고 실패로 닫습니다. 자세한 경계는 [아키텍처와 처리 경계](docs/ARCHITECTURE.md)에 있습니다.

## 대표 설계 사례

| 문제 | 선택 | 설명 |
|---|---|---|
| 같은 요청의 재전달, 교차 계좌 동시 이체 | requestId 확인 + 순서 있는 DB 잠금 + 단일 트랜잭션 | [사례 1](docs/PORTFOLIO_CASES.md#사례-1-중복-요청과-잔액-정합성) |
| 이체는 성공했는데 Redis/FDS가 실패 | 이체와 FDS 상태 분리 + 커밋 후 처리 + 복구 스캔 | [사례 2](docs/PORTFOLIO_CASES.md#사례-2-이체-성공과-fds-실패의-분리) |
| 잔액 부족, 전송 결과 불명, 반복 실패 | 오류 분류 + 제한된 재시도 + 감사 기록/DLT + 불명 상태 보존 | [사례 3](docs/PORTFOLIO_CASES.md#사례-3-실패를-숨기지-않는-메시지-처리) |
| 보안 패치 이미지로 기존 데이터 서버 교체 | 격리 사본 검증 + 백업/복귀 준비 + 원본 최소 확인 | [사례 4](docs/PORTFOLIO_CASES.md#사례-4-기존-데이터를-보존하는-배포) |
| 새 계좌의 첫 거래가 "이력 부족"으로 실패 | PostgreSQL 완료 거래와 대조 + 별도 상태 `DATABASE_VERIFIED` | [사례 5](docs/PORTFOLIO_CASES.md#사례-5-짧은-관측-이력의-db-대조-확인) |

## 검증

| 항목 | 결과 | 기준 |
|---|---|---|
| 자동 테스트 | 91개 클래스, 851개 테스트 모두 통과. PostgreSQL·Kafka·Redis는 Testcontainers의 실제 컨테이너로 검증 | 2026-12-18, 캐시 없는 로컬 `clean build` ([기록](docs/PROGRESS.md#15단계-단계-종료-검증--2026-12-18)) |
| CI | PR과 main push마다 빌드·테스트, 데모 JavaScript 테스트, 컨테이너 이미지 빌드와 Grype HIGH/CRITICAL 검사. 입력이 같으면 Gradle 캐시 결과를 씁니다. 매주 일요일 19:00(KST)에는 캐시 없이 전체 테스트와 이미지 검사를 다시 실행합니다 | [GitHub Actions](https://github.com/JunMass/realtime-transfer-fds/actions/workflows/ci.yml) |
| 부하·장애 | 200건 × 12회 = 2,400건 처리, 계좌별 잔액 대조 통과 | 2026-10-02, Boot 4 이관 전 측정 ([기록](docs/STAGE_12_ACCEPTANCE.md)). 운영 최대 처리량이 아님 |
| 웹 시나리오 | 로컬 웹 → Kafka → DB 시나리오 11개 항목 통과. Claude가 내장 브라우저로 실행 | 2026-12-18 ([결과](docs/STAGE_15_MANUAL_TEST.md)) |
| 배포 | 단일 EC2/SSM 데모에서 배포·백업·복원 검증 | 2026-10 ([기록](docs/DEPLOYMENT_ACCEPTANCE.md)). 2026-12-18 AWS 계정 정지로 지금은 접속 불가 |

서로 다른 날짜와 범위의 결과이므로 테스트 수를 합산하지 않습니다.

## 직접 실행하기

### 한 줄 실행 (Docker만 필요)

2026-12-19 추가. 이 PC에서 기동, 이체, FDS 경고, 재시작 뒤 데이터 유지까지 확인했습니다.

```powershell
docker compose -f compose.quickstart.yml up -d --wait
```

앱·PostgreSQL·Redis·Kafka를 띄우고 토픽을 만든 뒤, 이체·FDS 처리를 켠 앱이 준비되면 끝납니다. 첫 실행은 이미지 빌드 때문에 몇 분 걸립니다. 끝나면 OPERATOR 토큰을 클립보드에 복사하고(화면에는 출력되지 않습니다) [로컬 데모 화면](http://127.0.0.1:8080/demo/index.html)에서 연결합니다.

```powershell
docker compose -f compose.quickstart.yml run --rm --no-deps --entrypoint cat credentials /credentials/operator.token | Set-Clipboard
```

토큰과 DB 비밀번호는 처음 실행할 때 무작위로 만들어집니다. 개발용 데이터와 분리된 `fds-quickstart` 프로젝트에서 돌고, 호스트에는 `127.0.0.1:8080`만 엽니다. 구성, 끄기, 초기화는 [빠른 시작 안내](docs/QUICKSTART.md)에 있습니다.

### 개발 환경으로 실행 (Java 21)

코드를 고치며 돌릴 때 쓰는 방법입니다. Windows PowerShell, Docker Desktop, Java 21이 필요합니다. 저장소 루트에서 실행합니다.

```powershell
Copy-Item .env.example .env
docker compose up -d --wait
.\scripts\Initialize-KafkaTopics.ps1
.\scripts\Start-LocalDemo.ps1 -CreateCredentials -PrepareOnly
```

마지막 명령은 처음 한 번 데모 토큰(READER, OPERATOR)을 저장소 옆 폴더에 만듭니다. 그다음 [가이드 1-4절](docs/LOCAL_DEMO_TEST_GUIDE.md#1-4-로컬-이체fds-활성-서버-실행)의 명령으로 이체·FDS 처리를 켠 서버를 실행하고, `http://127.0.0.1:8080/demo/index.html`에서 OPERATOR 토큰으로 연결합니다. 정상 이체부터 FDS 경고까지의 전체 순서는 [로컬 웹 데모 테스트 가이드](docs/LOCAL_DEMO_TEST_GUIDE.md)에 있습니다.

토큰과 비밀번호는 Git이나 화면 캡처에 넣지 않습니다. API 계약은 [API 명세](docs/API_SPEC.md)를 참고하세요.

## 기술 스택

Java 21 · Spring Boot 4.0.8 (MVC, Security, Data JPA) · PostgreSQL 16 + Flyway · Apache Kafka · Redis 7 (Lua) · Testcontainers · Gradle 8.14.6 · Docker · GitHub Actions + Grype · Nginx · AWS EC2/SSM/S3 (배포 검증 당시)

## 보장하지 않는 것

- DB·Kafka·Redis·Slack을 하나의 트랜잭션으로 묶지 않았습니다. exactly-once 처리나 중복 없는 Slack 전달을 보장하지 않습니다.
- 인증은 READER/OPERATOR 두 역할의 데모 토큰입니다. 고객별 계좌 소유권 검증은 범위 밖입니다.
- 단일 서버·단일 브로커 데모 구성입니다. 고가용성이나 운영 수준의 처리량을 주장하지 않습니다.

단계를 마친 뒤 2026-12-19에 더한 개선에도 한계가 있습니다.

- **정산 리스너 자동 재시작:** 원인을 모르는 오류로 멈추면 정해진 간격(기본 30초·2분·10분)으로 세 번까지만 다시 켭니다. 실패한 파티션이 다시 진행해야 재시작 횟수가 초기화됩니다. 한도를 소진하면 멈춘 채 운영자 확인을 기다립니다. 외부 알림이나 메트릭은 없습니다. ([결정](docs/DECISIONS.md#알-수-없는-오류로-멈춘-정산-리스너를-몇-번만-자동으로-다시-켠다--2026-12-19))
- **처리 기록 키의 Kafka TopicId:** 토픽을 다시 만들어도 새 메시지를 건너뛰지 않습니다. 다만 앱이 도는 중에 리밸런스 없이 토픽이 다시 만들어지는 경우는 일부만 막습니다. 사라진 Kafka 데이터 속 처리 전 메시지도 되살리지 못합니다. ([결정](docs/DECISIONS.md#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19))
- **FDS 조회 인덱스:** 효과(이력 대조 85 ms → 0.2 ms 등)는 이전 ID 전용 조회를 합성 데이터 200만 건에서 한 번 잰 값입니다. 현재 집계 보완 쿼리의 성능은 다시 측정해야 합니다. 이체 쓰기 비용과 실제 운영 분포에서의 성능은 재지 않았습니다. ([결정](docs/DECISIONS.md#fds-이력-대조와-복구-조회의-인덱스를-쿼리-모양에-맞춘다--2026-12-19))

## 진행 이력

1~15단계 로드맵으로 진행해 2026-12-18에 모두 마쳤습니다. 단계마다 설계 이유, 예상 면접 질문, 검증 결과를 `docs/STAGE_N_REVIEW.md`로 정리했고, 날짜별 작업 기록은 [PROGRESS](docs/PROGRESS.md)에 있습니다. AWS 계정이 정지돼 EC2 데모는 볼 수 없으며 로컬 실행으로만 확인할 수 있습니다.

## 문서 안내

먼저 볼 문서:

1. [대표 설계 사례](docs/PORTFOLIO_CASES.md): 문제, 선택, 코드, 검증 근거
2. [아키텍처와 처리 경계](docs/ARCHITECTURE.md): 트랜잭션 경계, 복구, 실행 환경
3. [15단계 복습](docs/STAGE_15_REVIEW.md): 전체 설명과 예상 면접 질문

<details>
<summary>전체 문서 목록</summary>

- 설계: [전체 개요](docs/PROJECT_OVERVIEW.md) · [설계 결정](docs/DECISIONS.md) · [FDS 집계](docs/FDS_AGGREGATION.md) · [FDS 복구](docs/FDS_RECOVERY.md) · [API 명세](docs/API_SPEC.md)
- 시연: [한 줄 실행](docs/QUICKSTART.md) · [로컬 웹 데모 테스트 가이드](docs/LOCAL_DEMO_TEST_GUIDE.md) · [화면 사용법](docs/DEMO_UI.md) · [웹 시나리오 결과](docs/STAGE_15_MANUAL_TEST.md)
- 단계별 복습: [1단계](docs/STAGE_1_REVIEW.md)부터 [15단계](docs/STAGE_15_REVIEW.md)까지 각 `STAGE_N_REVIEW.md`
- 배포(2026-12-18 AWS 계정 정지 전 기록): [EC2 안내](docs/EC2_DEPLOYMENT.md) · [14단계 운영 기준](docs/STAGE_14_OPERATIONS.md) · [이미지 점검 기록](docs/STAGE_14_IMAGE_SCAN.md)
- 작업 기록: [진행 기록](docs/PROGRESS.md) · [인수인계](docs/CLAUDE_HANDOFF.md) · [정리 전 README(2026-10-26)](docs/README_HISTORY.md)

</details>
