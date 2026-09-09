# 프로젝트 개요

## 1. 프로젝트 목적

Realtime Transfer FDS는 Kafka 기반 비동기 이체 처리와 규칙 기반 이상거래 탐지(FDS)를 하나의 Spring Boot 애플리케이션에서 구현하는 학습용 백엔드 프로젝트다.

단순 CRUD 예제가 아니라 실제 백엔드 시스템에서 중요한 다음 문제를 단계적으로 학습하고 설명할 수 있는 포트폴리오를 만드는 것이 목적이다.

- 비동기 메시지 처리와 at-least-once 전달
- 중복 메시지에 대한 멱등성
- 계좌 이체의 원자성과 데이터 정합성
- 동시 요청 충돌과 비관적 잠금
- DB commit과 Kafka offset commit의 순서
- 트랜잭션 이후 후속 처리와 장애 복구
- Redis Sliding Window 기반 실시간 이상거래 탐지
- 감사 가능한 처리 이력과 운영 관측성
- 테스트, 컨테이너 실행, CI/CD와 단일 EC2 배포

특정 금융기관의 운영 시스템을 그대로 재현하는 것이 아니라, 공개 포트폴리오 범위에서 위 설계 문제를 실행 가능한 코드와 문서로 보여주는 프로젝트다.

## 2. 최종 시스템 요약

최종적으로 클라이언트의 이체 요청을 Kafka 명령으로 발행하고, Settlement Consumer가 PostgreSQL 트랜잭션 안에서 출금과 입금을 처리한다. DB commit이 성공한 뒤 Spring 인프로세스 이벤트로 FDS를 실행하며, Redis Sliding Window 집계 결과가 기준을 넘으면 FraudAlert를 저장하고 Slack으로 알린다.

```mermaid
flowchart LR
    Client["Client"] -->|"POST /api/transfers"| API["Transfer API"]
    API -->|"TransferCommand"| Kafka["Kafka: transfer-command"]
    Kafka --> Settlement["Settlement Consumer"]
    Settlement -->|"transaction + pessimistic lock"| PostgreSQL[("PostgreSQL")]
    Settlement -->|"TransferCompletedEvent"| AfterCommit["AFTER_COMMIT Listener"]
    AfterCommit --> FDS["Fraud Detection"]
    FDS -->|"Sliding Window"| Redis[("Redis")]
    FDS -->|"FraudAlert / FDS status"| PostgreSQL
    FDS --> Slack["Slack Webhook"]
    KafkaUI["Kafka UI"] --> Kafka
```

Settlement와 FDS는 현재 하나의 Spring Boot 애플리케이션 안에 존재하도록 설계한다. 따라서 두 모듈 사이에는 두 번째 Kafka topic을 만들지 않고 Spring 이벤트를 사용한다.

## 3. 주요 처리 흐름

### 3.1 이체 요청

```text
1. Client가 requestId, 출금 계좌, 입금 계좌, 금액을 전송한다.
2. API가 요청 형식과 기본 조건을 검증한다.
3. API가 transfer-command topic에 TransferCommand를 발행한다.
4. Kafka 발행 성공 후 202 Accepted를 반환한다.
5. 초기 버전에서는 API가 AccountTransfer를 DB에 먼저 저장하지 않는다.
```

API의 DB 저장과 Kafka 발행을 동시에 수행하면 dual-write 문제가 생기므로, 초기 버전의 거래 기록은 Settlement Consumer가 명령을 처리할 때 생성한다. API가 Kafka에 발행한 직후 클라이언트가 응답을 받지 못하는 문제는 현재 구조의 한계로 문서화하고, Transactional Outbox는 향후 확장으로 남긴다.

### 3.2 Settlement

```text
1. Kafka에서 TransferCommand를 수신한다.
2. requestId로 이미 완료된 요청인지 확인한다.
3. 중복 완료 요청이면 잔액을 변경하지 않고 성공으로 처리한다.
4. 두 계좌 ID를 오름차순으로 정렬한다.
5. 정렬된 순서로 비관적 쓰기 잠금을 획득한다.
6. 금액과 잔액을 검증한다.
7. 출금과 입금을 하나의 PostgreSQL 트랜잭션으로 반영한다.
8. AccountTransfer를 COMPLETED, FDS 상태를 PENDING으로 저장한다.
9. 트랜잭션 안에서 TransferCompletedEvent를 발행한다.
10. DB commit 후 AFTER_COMMIT listener가 FDS를 실행한다.
11. Kafka listener가 정상 반환된 뒤 offset을 acknowledge한다.
```

출금과 입금은 같은 PostgreSQL 데이터베이스에 있으므로 Redis 분산 락이 아니라 DB 트랜잭션과 비관적 잠금으로 원자성과 동시성을 제어한다.

### 3.3 FDS

Settlement와 FDS는 같은 JVM 안에 있으므로 DB commit 이후 다음 방식으로 연결한다.

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
```

FDS는 Redis에서 Sliding Window를 집계하고, 탐지된 규칙별로 FraudAlert를 PostgreSQL에 저장한다. Redis 또는 Slack 장애가 이미 완료된 계좌 이체를 rollback시키면 안 되므로 FDS와 알림은 이체 트랜잭션 밖에서 처리한다.

`AFTER_COMMIT` listener는 기본적으로 발행 스레드에서 실행되므로 후속 처리 예외를 그대로 전파하면 이미 commit된 Settlement를 Kafka 처리 실패로 오인할 수 있다. Listener는 별도 Bean인 `TransferPostCommitService`에 위임하고 후속 처리 예외를 경계에서 격리한다. 현재 서비스는 `REQUIRES_NEW` 읽기 전용 트랜잭션으로 commit된 거래를 재조회해 이벤트와 일치하는지 확인하며, 향후 FraudAlert와 FDS 상태처럼 commit 이후 필요한 DB 쓰기도 Settlement와 분리된 새 트랜잭션에서 실행한다.

Spring 인프로세스 이벤트는 내구성 있는 메시지가 아니다. DB commit 직후 JVM이 종료되면 FDS가 실행되지 않을 수 있으므로 AccountTransfer에 FDS 상태와 처리 시각을 저장하고 보정 스케줄러가 `PENDING`, `FAILED`뿐 아니라 처리 제한 시간을 넘긴 `PROCESSING` 거래도 다시 회수한다.

## 4. 핵심 도메인

### Account

- 계좌번호와 잔액을 관리한다.
- 계좌번호는 UNIQUE다.
- 잔액은 `BigDecimal`을 사용하고 0 이상이어야 한다.
- 이체 시 Repository의 비관적 쓰기 잠금으로 조회한다.

### AccountTransfer

- 비즈니스 요청 식별자인 `requestId`를 UNIQUE로 관리한다.
- 출금 계좌, 입금 계좌, 금액, 이체 상태와 FDS 처리 상태를 저장한다.
- 이체 상태는 초기에는 `REQUESTED`, `COMPLETED`, `FAILED`만 사용한다.
- FDS 상태는 `PENDING`, `PROCESSING`, `COMPLETED`, `FAILED`를 사용한다.

### FraudAlert

- 탐지된 거래, 계좌, 규칙 코드, 위험 점수와 판단 근거를 저장한다.
- 같은 거래와 같은 규칙의 중복 알림을 막기 위해 `(transfer_id, rule_code)` UNIQUE 제약을 사용한다.
- FraudAlert 저장 트랜잭션과 Slack 전송 경계를 분리하고, 전송 결과는 `notificationStatus`에 기록한다.

### AuditLog

- Kafka 처리 성공·실패·재시도·DLT 이력을 감사 가능하게 저장한다.
- 전체 계좌번호, 인증정보, 비밀번호, Webhook URL 같은 민감정보는 기록하지 않는다.

## 5. Kafka 설계

Kafka는 외부 비동기 명령 수신 경계에만 사용한다.

```text
transfer-command
transfer-command-dlt
```

Kafka 메시지는 중복 전달될 수 있는 at-least-once 방식으로 가정한다. Consumer 처리 순서는 DB commit이 offset commit보다 먼저다.

```text
Kafka 수신
→ DB transaction
→ DB commit
→ listener 정상 반환 및 offset acknowledge
```

DB commit 후 offset commit 전에 장애가 발생하면 같은 메시지가 재전달된다. 이를 Kafka exactly-once라고 표현하지 않고, `requestId` UNIQUE 제약과 중복 조회로 계좌 잔액 변경이 한 번만 발생하도록 만든다.

재시도 가능한 일시 장애는 제한된 backoff로 재시도하고, 검증 실패·잔액 부족 같은 비즈니스 오류는 불필요하게 재시도하지 않는다. 최대 재시도 횟수를 넘긴 메시지는 DLT로 이동해 requestId와 오류 원인을 추적한다.

## 6. 데이터 정합성과 동시성

### 원자성

출금과 입금이 같은 PostgreSQL에 있으므로 하나의 로컬 DB 트랜잭션으로 처리한다. 두 잔액 변경은 모두 성공하거나 모두 rollback되어야 한다.

### 비관적 잠금

동시에 같은 계좌를 변경하는 요청의 lost update를 막기 위해 `PESSIMISTIC_WRITE`를 사용한다. 두 계좌를 항상 작은 ID부터 잠가 교착상태 가능성을 줄인다.

### 멱등성

- Kafka 중복 명령: `account_transfer.request_id` UNIQUE
- Redis 중복 집계: `requestId` 또는 `transferId`를 member로 사용
- FraudAlert 중복 저장: `(transfer_id, rule_code)` UNIQUE

DB 제약조건과 애플리케이션 검증을 함께 사용하며, 애플리케이션의 사전 조회만으로 동시 중복 요청을 막을 수 있다고 가정하지 않는다.

## 7. Redis FDS 규칙

Redis는 계좌 잠금이 아니라 FDS Sliding Window 집계에만 사용한다. Sorted Set을 우선 사용하며 오래된 데이터를 제거하고 TTL을 설정한다.

초기 규칙은 다음 세 가지다. 기준값은 코드에 하드코딩하지 않고 설정으로 관리한다.

| Rule code | 기본 규칙 |
| --- | --- |
| `HIGH_FREQUENCY` | 최근 5분 동안 이체 5건 이상 |
| `HIGH_AMOUNT_SUM` | 최근 10분 동안 누적 이체 금액 5,000,000원 이상 |
| `MANY_DISTINCT_RECIPIENTS` | 최근 10분 동안 서로 다른 수취 계좌 4개 이상 |

같은 거래를 다시 처리해도 횟수, 금액, 수취인 수와 FraudAlert가 중복 증가하지 않도록 멱등성을 보장한다.

## 8. 장애 복구 원칙

- Redis 장애는 완료된 계좌 이체를 rollback시키지 않는다.
- Slack 장애는 FraudAlert 저장을 rollback시키지 않는다.
- FDS 실패는 AccountTransfer의 FDS 상태와 실패 원인으로 기록한다.
- 보정 스케줄러는 `COMPLETED` 거래 중 FDS 상태가 `PENDING`·`FAILED`이거나 processing timeout을 넘긴 `PROCESSING`이고 최대 시도 횟수 미만인 건을 재처리한다.
- Listener와 스케줄러가 같은 거래를 동시에 처리하지 않도록 조건부 상태 전이로 원자적으로 선점하고, 처리 시작 시각·다음 시도 시각·시도 횟수를 기록한다.
- 최대 시도 횟수를 넘긴 건은 운영자가 조회할 수 있어야 한다.
- 현재 단일 애플리케이션 인스턴스를 전제로 하며 분산 스케줄러 락은 향후 과제로 남긴다.

## 9. 기술 스택

- Java 21
- Spring Boot 3.5.16
- Gradle 8.10.2
- Spring Web, Validation, Data JPA, Kafka, Data Redis, Actuator
- PostgreSQL, Flyway
- Redis
- Kafka KRaft, Kafka UI
- JUnit 5, Testcontainers
- Docker, Docker Compose
- GitHub Actions
- Nginx, AWS EC2 단일 인스턴스

현재 단계에서 사용하지 않는 의존성과 코드는 미리 추가하지 않는다. Kubernetes, Elasticsearch, Spark, Flink, 서비스 메시와 초기 마이크로서비스 분리는 현재 범위에 포함하지 않는다.

## 10. 단계별 로드맵

| 단계 | 내용 | 상태 |
| --- | --- | --- |
| 1 | Spring Boot, Java 21, Gradle, 프로필, Actuator | 완료 |
| 2 | PostgreSQL, Redis, Kafka KRaft, Kafka UI Compose | 완료 |
| 3 | Flyway, 핵심 Entity, Repository, JPA 테스트 | 완료 |
| 4 | Account 생성·조회 API | 완료 |
| 5 | TransferCommand Producer·Consumer, manual ack | 완료 |
| 6 | Settlement, 멱등성, 잠금, 계좌 이체 | 완료 |
| 준비 | 6단계 안정화, Spring Boot 3.5.16 업그레이드, 최소 GitHub Actions build/test | 완료 |
| 7 | 버전 있는 TransferCompletedEvent와 AFTER_COMMIT 트랜잭션·예외 경계 | 완료 |
| 8 | Kafka Retry·DLT, AuditLog, Topic 프로비저닝과 Consumer 활성화 | 예정 |
| 9 | Redis Sliding Window FDS, 멱등 집계와 FraudAlert | 예정 |
| 10 | FDS 원자적 선점·고착 복구·수동 재처리와 이체 결과 조회 | 예정 |
| 11 | 영속 상태 기반 Slack 알림과 실패 격리 | 예정 |
| 12 | MDC·구조화 로그·Micrometer·Prometheus/Grafana, 보안과 성능·장애 검증 | 예정 |
| 13 | Dockerfile, 이미지·의존성 검사와 GitHub Actions 이미지 파이프라인 | 예정 |
| 14 | Nginx·EC2 배포, secret·rollback·backup/restore | 예정 |
| 15 | 상세 README, Mermaid, ADR·Runbook·성능 결과와 데모 자료 | 예정 |

세부 진행 상태와 실제 검증 결과는 [PROGRESS.md](PROGRESS.md)에서 관리한다.

## 11. 현재 구현 상태

현재는 1단계 기반 구성부터 7단계 거래 완료 이벤트 경계까지 완료했다. Account API, Kafka 이체 요청 경계, 멱등한 계좌 이체 트랜잭션, 실패 rollback과 실제 PostgreSQL 동시성을 검증했으며, 완료 이벤트 발행과 `AFTER_COMMIT` 실행, 새 트랜잭션의 commit 결과 검증과 예외 격리 경계까지 구성했다. 후속 처리 실패가 발생하는 실제 Kafka Consumer 통합 테스트와 전체 회귀 빌드도 통과했다.

- Java 21 toolchain, Spring Boot 3.5.16과 Gradle 8.10.2 기반 애플리케이션
- local, test, prod 프로필
- Actuator health/liveness/readiness
- 최소 context-load 테스트
- PostgreSQL, Redis, Kafka KRaft, Kafka UI Docker Compose
- named volume, healthcheck, loopback 포트 바인딩
- Spring Data JPA, PostgreSQL Driver, Flyway 기반 설정
- Testcontainers PostgreSQL을 사용한 Spring context-load 통합 테스트
- Flyway V1으로 Account, AccountTransfer, FraudAlert, AuditLog 초기 스키마와 제약조건 구성
- Account, AccountTransfer, FraudAlert, AuditLog Entity와 문자열 enum 구성
- 네 핵심 Entity의 Spring Data JPA Repository와 Account 비관적 잠금 조회 구성
- 실제 PostgreSQL에서 UNIQUE·CHECK·JSONB와 비관적 잠금 조회를 검증하는 Testcontainers 통합 테스트
- Account 생성·단건 조회의 요청·응답과 오류 형식을 정의한 API 명세
- Account 생성 요청 validation과 Entity를 노출하지 않는 응답 DTO
- Account 생성·단건 조회 Service와 REST Controller, 공통 오류 처리
- Account Service 단위 테스트와 MockMvc API 계약 테스트
- Spring Kafka 의존성, 신뢰성 Producer 기본값과 환경별 bootstrap server 설정
- `requestId`, 출금·입금 계좌 ID와 금액으로 구성한 TransferCommand와 JSON 계약 테스트
- Kafka ack 이후 `202 Accepted`를 반환하는 이체 요청 API와 발행 실패 `503` 처리
- Testcontainers Kafka에 Topic을 명시적으로 생성하고 Producer의 key·JSON payload·타입 헤더를 검증하는 통합 테스트
- 타입 헤더 없이 `TransferCommand`를 역직렬화하는 `settlement` Consumer Group과 manual immediate ack 구성
- 처리 경계 성공 후에만 acknowledge하고 실패 시 acknowledge하지 않는 Consumer와 테스트
- 실제 Kafka 수신을 SettlementService로 처리해 PostgreSQL 잔액·완료 거래를 반영한 뒤 committed offset이 증가하는지 검증하는 통합 테스트
- Account가 양수·금액 정밀도·잔액 부족·최대 잔액을 검증하며 출금·입금하도록 도메인 동작 구성
- AccountTransfer가 `REQUESTED`에서 `COMPLETED`로만 전이하고 완료 시각을 기록하도록 도메인 동작 구성
- 두 계좌를 ID 오름차순으로 비관적 잠금하고 출금·입금·완료 거래 저장을 하나의 Settlement 트랜잭션으로 연결
- requestId를 잠금 전후 확인해 동일 완료 명령은 잔액 변경 없이 처리하고 다른 payload 충돌은 거절하도록 구성
- 계좌 미존재·잔액 부족·입금 실패가 예외로 전파되고 실제 PostgreSQL 트랜잭션에서 잔액과 거래 저장이 함께 rollback되는지 검증
- 같은 출금 계좌를 사용하는 동시 이체가 비관적 잠금으로 직렬화되어 잔액 손실 없이 완료되는지 검증
- 반대 방향 동시 이체가 계좌 ID 오름차순 잠금으로 교착상태 없이 완료되고 전체 잔액이 보존되는지 검증
- 동일 requestId의 동시 중복과 payload 충돌에서 단 한 건만 완료되고 패한 트랜잭션의 잔액이 rollback되는지 검증
- PostgreSQL의 실제 row lock 대기 상태와 Settlement 트랜잭션 timeout을 통합 테스트로 검증
- Consumer 실패·역직렬화 오류 시 offset을 넘기지 않고 정지하는 임시 fail-closed 정책 구성
- 이체 Consumer의 오류 처리 범위를 고정 Listener ID와 전용 factory로 격리
- 동시 계좌 생성에서 실제 DB UNIQUE 패자만 중복 계좌 업무 예외로 변환되는지 검증
- 로컬 `.env` 공유 계약, 운영 DB·Kafka 필수 환경변수와 Gradle Wrapper checksum 구성
- push·pull request에서 Gradle Wrapper 검증과 전체 빌드를 수행하는 최소 GitHub Actions CI
- 버전 있는 `TransferCompletedEvent` 계약과 정상 신규 Settlement 저장 후 이벤트 1회 발행
- DB commit 성공 후에만 완료 이벤트를 수신하고 rollback에서는 실행되지 않는 `AFTER_COMMIT` Listener
- `REQUIRES_NEW` 읽기 전용 트랜잭션으로 commit된 거래를 재조회하고 이벤트와 일치하는지 확인하는 `TransferPostCommitService`
- 후속 처리 런타임 예외를 Listener 경계에서 기록하고 이미 완료된 Settlement로 전파하지 않는 예외 격리
- 후속 처리 mock 예외에도 완료 거래·FDS `PENDING`·잔액·offset commit과 후속 서비스 1회 호출을 확인하도록 강화한 Kafka Consumer 통합 테스트 시나리오

Testcontainers 환경에서는 실제 Kafka에서 Settlement와 PostgreSQL까지의 정상 경로, 동시 이체 정합성과 후속 처리 실패 시의 Settlement·offset 격리를 검증했다. 실패 재시도와 DLT를 아직 구성하지 않았으므로 로컬·운영 애플리케이션 Consumer는 기본 비활성화되어 있으며, `AFTER_COMMIT` 후속 처리는 현재 commit된 거래와 이벤트의 일치 여부까지만 확인한다. 실제 FDS와 Slack은 아직 구현하지 않았다.

## 12. 현재 구조의 한계

- Kafka, PostgreSQL, Redis가 각각 단일 인스턴스다.
- Spring 인프로세스 이벤트는 내구성이 없다.
- FDS 보정 스케줄러는 단일 애플리케이션 인스턴스를 전제로 한다.
- API의 Kafka 발행 성공과 클라이언트 응답 수신 사이에는 요청 유실로 보일 수 있는 구간이 있다.
- 현재 이체 요청은 `202 Accepted` 이후 처리 결과를 조회하는 API를 제공하지 않는다.
- Redis와 PostgreSQL 사이에 분산 트랜잭션이 없다.
- Slack 알림은 best effort다.
- 단일 EC2 구성은 고가용성을 제공하지 않는다.

## 13. 향후 확장 방향

현재 코드에 미리 구현하지 않고 Future Work로만 관리한다.

- FDS 별도 서비스 분리
- Transactional Outbox와 `transfer-completed` topic
- CDC 또는 Outbox Poller
- 다중 Kafka broker
- PostgreSQL 이중화
- Redis Sentinel 또는 Cluster
- 다중 애플리케이션 인스턴스와 분산 스케줄러 락
- 외부 Identity Provider 연계와 개인정보 컬럼 암호화
- 다중 환경 Alertmanager 운영
- 규칙 관리 API와 머신러닝 위험 점수

## 14. 문서 읽는 순서

다른 PC나 새로운 Codex 작업에서는 다음 순서로 문서를 읽는다.

1. `README.md` — 실행 명령과 접속 정보
2. `AGENTS.md` — 학습 우선 작업 규칙
3. `docs/PROJECT_OVERVIEW.md` — 프로젝트 목표와 최종 설계
4. `docs/PROGRESS.md` — 실제 완료 상태와 다음 작업
5. `docs/DECISIONS.md` — 지금까지 확정한 설계 결정
6. `docs/API_SPEC.md` — 구현된 HTTP 계약과 현재 범위
