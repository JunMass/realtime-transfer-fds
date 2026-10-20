# 프로젝트 개요

2026-10-20 최신 정리: Boot 4.0.8 / Gradle 8.14.6 / Java 21, Tomcat 11.0.27·Jackson 3.1.8로 이관·보완했다. 10월 19일 로컬 테스트 833개(실패/오류/건너뜀 0)와 코드 커밋의 원격 build/test·이미지 CI, 새 clean 앱/인프라 4개의 갱신 DB Critical/High 0/0을 확인했다. 새 전달 묶음·출처 연결은 완료했지만 원격 격리 인수는 별도이며 아래 과거 기록을 새 이미지 배포 완료로 해석하지 않는다. [이관 기록](BOOT_4_MIGRATION.md), [현재 진행](PROGRESS.md)을 우선한다.

14단계 최신 백업(2026-10-05): 중지된 PG/Redis/Kafka 데이터 archive 4개 생성·비공개 S3 외부 보관·재다운로드/내부 checksum 확인을 완료했다. 실제 저장소 격리 복원·새 이미지/기존 데이터 호환성·복귀 인수는 남는다. [정확한 경로/결과](PROGRESS.md)를 따른다. 파일을 검증용 폴더에 푼 것을 서비스 복원으로 취급하지 않는다.

14단계 최신 준비(2026-10-05): clean 앱/이미지 5개 후보에 이어 배포 소스의 로컬 커밋 `758726d`와 [별도 출처 receipt](CANDIDATE_BUNDLE.md)를 연결했다. 기존 묶음 구성 6개와 커밋의 SHA-256이 일치하며 [교체 전 백업 체크리스트](DEPLOYMENT_REPLACEMENT.md)를 준비했다. GitHub 푸시·실제 백업/복원·유지보수/호환성/복귀/전체 회귀·EC2 적용은 남는다. 원격 서버/데이터를 변경하거나 앱 통합 테스트를 실행하지 않았다.

14단계 구성 준비(2026-10-05): 후보 4개를 opt-in Compose override와 식별 manifest에 연결하고 로컬 preflight/구문 확인·[교체/복귀 계획](DEPLOYMENT_REPLACEMENT.md)을 작성했다. 실제 EC2 변경·clean 앱/최종 전달·서비스/데이터 및 rollback 인수 완료는 아니다.

Kafka 최신 보완(2026-10-05): 별도 4.2.2 후보 strict build/짧은 확인·high gate를 통과했다(Critical/High 0/0). Medium 이하 경고와 유지보수 인수·최종 이미지/커밋 연결·서비스/기존 KRaft 데이터·rollback 인수는 남고 EC2는 변경하지 않았다. [최신 검사 기록](STAGE_14_IMAGE_SCAN.md)을 따른다.

14단계 최신 보안 작업(2026-10-05): Nginx·Redis·PostgreSQL zlib backport 후보 build/짧은 검증·scan exit 0을 확인했다. Kafka도 위 4.2.2 후보까지 보완했으며 자체 패키지 식별 한계/유지보수 인수·서비스 호환성·EC2 교체는 남는다. 아래 과거 요약보다 [최신 검사 기록](STAGE_14_IMAGE_SCAN.md)을 우선한다.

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

FDS의 범위는 **이체 완료 후 규칙 기반 사후 탐지와 알림**이다. 이미 완료된 이체를 차단하거나 취소하지 않는다. 합성 거래로 규칙 동작을 검증하며 실제 사기 탐지 정확도나 오탐률 개선을 입증했다고 표현하지 않는다. 이 문서의 최종 설계와 미결정 항목은 목표이며, 실제 구현 여부는 `PROGRESS.md`를 따른다.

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

API의 DB 저장과 Kafka 발행을 동시에 수행하면 dual-write 문제가 생기므로, 초기 버전의 거래 기록은 Settlement Consumer가 명령을 처리할 때 생성한다. 발행 성공 후 클라이언트가 응답을 받지 못할 수 있어 같은 requestId로 재시도한다. Transactional Outbox는 DB 기록과 메시지 발행의 일관성을 위한 향후 확장이며, HTTP 응답 수신 여부의 불확실성을 없애는 수단으로 설명하지 않는다.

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
11. Settlement Handler가 정상 반환되면 Kafka listener 안에서 offset을 acknowledge한다.
12. Kafka listener가 정상 반환한다.
```

출금과 입금은 같은 PostgreSQL 데이터베이스에 있으므로 Redis 분산 락이 아니라 DB 트랜잭션과 비관적 잠금으로 원자성과 동시성을 제어한다.

### 3.3 FDS

Settlement와 FDS는 같은 JVM 안에 있으므로 DB commit 이후 다음 방식으로 연결한다.

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
```

FDS는 Redis에서 Sliding Window를 집계하고, 탐지된 규칙별로 FraudAlert를 PostgreSQL에 저장한다. Redis 또는 Slack 장애가 이미 완료된 계좌 이체를 rollback시키면 안 되므로 FDS와 알림은 이체 트랜잭션 밖에서 처리한다.

`AFTER_COMMIT` listener는 기본적으로 발행 스레드에서 실행되어 후속 처리가 느리면 Kafka ACK와 다음 명령 처리가 지연된다. 현재 Spring의 `@TransactionalEventListener(AFTER_COMMIT)`는 `afterCompletion` 콜백 경로에서 실행되며, 그 경로의 예외는 프레임워크가 로그로 기록한다. Listener의 catch가 없으면 반드시 Consumer까지 예외가 전파되어 ACK가 실패한다고 설명하지 않는다. 호출 경로와 공식 소스는 [설계 결정](DECISIONS.md)의 이벤트 경계 절을 참고한다.

Listener는 별도 Bean인 `TransferPostCommitService`로 commit된 거래와 이벤트를 REQUIRES_NEW 읽기 전용 트랜잭션에서 확인한다. 9-6부터 FDS가 활성화된 경우 `FdsProcessingService`도 호출한다. 짧은 새 트랜잭션으로 최초 처리권을 획득하고, Redis는 DB 트랜잭션 밖에서 호출하며, Alert와 최종 FDS 상태는 같은 별도 트랜잭션에서 저장한다. 서비스 밖 Listener는 런타임 예외를 업무 식별자와 함께 기록한다. 9단계 종료 통합 검증을 완료했으며 기본 비활성화는 유지한다. 상세 상태 정책과 한계는 PROGRESS·DECISIONS를 따른다.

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

현재 `REQUESTED`는 Settlement 안에서 생성 후 완료로 전이하는 Entity 상태이며, API 접수 직후 저장되는 조회용 상태가 아니다. 실패 시 신규 거래 저장도 rollback된다. 8-4에서 메시지별 AuditLog 실패 기록과 DLT 복구를 Consumer에 연결했다. 조회 HTTP 계약은 10단계에서 확정한다.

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
→ AFTER_COMMIT 후속 처리
→ Settlement Handler 정상 반환
→ Kafka listener 내부 offset acknowledge
→ Kafka listener 정상 반환
```

DB commit 후 offset commit 전에 장애가 발생하면 같은 메시지가 재전달된다. 이를 Kafka exactly-once라고 표현하지 않고, `requestId` UNIQUE 제약과 중복 조회로 계좌 잔액 변경이 한 번만 발생하도록 만든다.

재시도 가능한 일시 장애는 제한된 backoff로 재시도하고, 검증 실패·잔액 부족 같은 비즈니스 오류는 불필요하게 재시도하지 않는다. 최대 재시도 횟수를 넘긴 메시지는 DLT로 이동해 requestId와 오류 원인을 추적한다.

재시도하지 않는 오류의 최종 처리, DLT 발행·감사 저장 실패 시 offset 정책과 중복 복구는 [설계 결정](DECISIONS.md)에 기록했다. 8-4에서 Consumer 재시도·완료 재확인·이관·ACK를 연결했다. Topic 프로비저닝과 8단계 전체 인수 검증 전이므로 기본 비활성화를 유지한다. 범위별 검증 결과는 PROGRESS를 따른다.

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
- Spring Boot 4.0.8 (2026-10-19 최종 테스트 833개·이미지 high gate 통과, 새 후보 배포 인수는 별도)
- Gradle 8.14.6
- Spring Web, Validation, Data JPA, Kafka, Data Redis, Actuator
- PostgreSQL, Flyway
- Redis
- Kafka KRaft, Kafka UI
- JUnit 6, Testcontainers 2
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
| 8 | Kafka Retry·DLT, AuditLog, Topic 준비와 명시적 Consumer 활성화 | 구현·인수 검증 완료: 353개 테스트 통과, 기본 false/실행 시 활성화 |
| 9 | Redis Sliding Window FDS, 멱등 집계와 FraudAlert | 완료: 전체 47개 클래스·432개 테스트 통과(2026-09-26), 기본 비활성화 유지 |
| 10 | FDS 원자적 선점·고착 복구·수동 재처리와 이체 결과 조회 | 완료: 자동화/프로세스 인수와 복습 |
| 11 | 영속 상태 기반 Slack 알림과 실패 격리 | 완료: 자동화/프로세스 인수와 사용자 실제 채널 확인 |
| 12 | 데모 보안·readiness/info·최소 지표/적체·성능/장애 인수 (MDC·외부 대시보드는 후속) | 합의 범위 완료: 전체 819개 + 보완 재검증 + 부하/장애 인수 |
| 13 | Dockerfile, 이미지·의존성 검사와 GitHub Actions 이미지 파이프라인 | 완료: 로컬 819개 회귀·이미지 인수 + GitHub build/scan·SHA 산출물 확인 |
| 14 | Nginx·EC2 배포, secret·rollback·backup/restore | 진행: 실제 기동·이체/FDS·재기동 보존·DB 복원/S3 백업 확인; 인프라 보안 보완·교체/rollback·종료 인수 대기 |
| 15 | 상세 README, Mermaid, ADR·Runbook·성능 결과와 데모 자료 | 예정 |

세부 진행 상태와 실제 검증 결과는 [PROGRESS.md](PROGRESS.md)에서 관리한다. 현재 14단계의 파일별 역할·완료 증거·남은 작업 순서와 완료 기준은 [상세 진행 정리](STAGE_14_STATUS.md)를 확인한다.

### 10.1 8단계: 오류 정책과 이체 실패 기록

아래 10.1~10.8절은 2026-09-11 문서 검토에서 정리한 **해당 단계의 결정 항목과 완료 기준**이다. 2026-09-24 V3 행 잠금/terminal 상태 보완 후 전체 353개 테스트가 통과하여 8단계 구현·인수 검증을 완료했다. Consumer는 기본 false, 실제 실행 때 명시적 활성화로 유지한다. 결과와 한계는 PROGRESS 및 STAGE_8_ACCEPTANCE를 따른다. 9~15단계의 미결정 사항과 미검증 보장은 현재 동작이 아니다.

8-1에서는 다음 항목을 검토해 [DECISIONS.md의 8-1 정책](DECISIONS.md)에 결정·대안·구현 인수 기준을 기록했다. 아래 목록은 결정 범위이며, 세부 정책과 적용 상태는 해당 문서를 따른다.

- 일시 인프라 오류, 영구 업무 오류, 역직렬화 오류의 분류; 최초 시도를 포함한 횟수·BackOff·총 처리 시간과 재시도 중 순서 보장 범위
- 재시도하지 않는 오류와 재시도 소진 오류의 최종 기록·DLT 이동 조건
- DLT 발행·AuditLog 저장·offset commit의 순서, 각 작업 실패 및 작업 사이 프로세스 중단 시 재전달·중복 처리 정책; DB와 Kafka를 하나의 원자적 트랜잭션으로 가정하지 않음
- 역직렬화 실패처럼 requestId가 없는 레코드의 topic·partition·offset 기반 추적, 원문 보관 범위와 로그 민감정보 처리
- 실패 이력을 AccountTransfer와 AuditLog 중 어디에 저장할지, 계좌 미존재 시 AccountTransfer FK 제약을 어떻게 고려할지, 확정 실패 후 동일 requestId 재요청의 의미
- 접수 직후 DB 기록이 없는 요청을 처리 전·미확인·실패와 어떻게 구분하거나 구분 불가로 표현할지; 10단계 조회가 사용할 상태·저장 근거
- 로컬·운영 Topic 사전 생성과 Consumer 활성화 조건, DLT 재처리의 주체·절차·멱등성 및 운영자가 확인할 실패 신호

8단계 완료 증거는 정상 처리, 일시 장애 후 성공, 영구 실패, 재시도 소진, DLT 발행 실패, 감사 저장 실패 및 재전달 시의 잔액·기록·offset 결과다. Kafka 처리 실패 감사는 8단계, FDS 실패 상태와 보정은 9~10단계의 책임이다. 8-1은 정책 문서화이며, 위 시나리오의 구현·통합 검증은 8단계 전체 완료 시점까지 수행한다.

### 10.2 9단계: FDS 시간 기준과 집계

- 완료 시각과 FDS 실행 시각 중 window 기준을 선택하고, 출금 계좌별 집계 범위·현재 거래 포함 여부·구간 경계·동일 시각 거래 처리 규칙을 정한다.
- 지연·순서 역전된 거래, 같은 거래의 반복 처리와 서로 다른 거래의 동시 집계에서 결과의 의미를 정의한다.
- 중복 삽입 방어뿐 아니라 금액·서로 다른 수취인 수·오래된 자료 제거·규칙 평가의 원자성을 설계한다.
- Redis TTL과 보관 기간, 평가 근거·적용 임계값 기록 범위를 정해 10단계 복구에서 필요한 자료를 합의한다.
- 정상·이상·임계값 직전/동일/직후·시간 경계·중복·동시·지연 거래의 합성 데이터를 만들고 예상 집계와 FraudAlert 결과를 검증한다. 실제 탐지 정확도 평가와 구분한다.

### 10.3 10단계: 복구와 결과 조회

2026-09-28 [복구 정책](FDS_RECOVERY.md)에 따라 **10단계 구현·전체 자동화 검증·프로세스 인수·면접 복습을 완료했다**. 전체 빌드는 58개 클래스·563개 테스트를 통과했다(실패/오류/건너뜀 0, 8분 28초). 격리 DB에서 V4/V5·SQL/스캔·조회 스냅샷·수동 감사 원자성을 검증했고 별도로 실제 CLI·JVM 재시작·수동 선점 commit의 TCP 응답 유실 등 4개 인수 묶음을 통과했다. [인수 결과와 한계](STAGE_10_ACCEPTANCE.md)를 확인한다. 다음은 11단계 Slack 알림 정책 설계다. 기본 자동/수동 복구 비활성화와 기존 데이터는 보존하며 기한 없는 PROCESSING을 자동 회수하지 않는다. 조회는 인증/인가가 없는 접근 제한 데모 범위이고 수동 실행은 공유 비밀값과 OS 접근 제한을 전제로 한다. DB 과거 창 재구성은 제외하며 모든 운영 장애를 검증했다는 뜻은 아니다.

- Listener와 스케줄러의 원자적 선점, 시도 횟수·재시도 시각·처리 기한·최대 시도 후 수동 재처리 정책을 정한다.
- 처리 기한을 넘겨 회수된 이전 실행이 늦게 종료되어 새 실행의 상태를 덮어쓰지 않도록 소유권 확인 방식을 정하고 검증한다.
- 거래 완료 20분 뒤 재처리처럼 window 밖으로 지연된 경우와 Redis TTL 만료·데이터 유실 시 복구 범위를 정한다. DB로 과거 집계를 재구성할지 또는 평가 불가 상태로 남길지 결정하며, 단순 재실행이 원래 결과를 복원한다고 가정하지 않는다.
- Redis 반영 후 DB 상태 저장 전에 실패한 경우와 프로세스 재시작에서 중복 집계·중복 Alert 없이 복구되는지 검증한다.
- 8단계의 저장 근거를 사용해 requestId 결과 조회, 접수 직후 미조회, 확정 실패, payload 충돌과 존재 여부 미확인의 의미를 정의한다. HTTP 경로·상태 코드·응답은 이 단계에서 `API_SPEC.md`에 확정한다.
- 요청 접수부터 결과 조회, FDS 누락·고착 복구와 수동 재처리까지 재현 가능한 시나리오를 제공한다.

### 10.4 11단계: Slack 알림

2026-10-01 **11단계를 완료**했다. 9월 30일 전체 clean build는 73개 클래스·726개 테스트, 실패/오류/건너뜀 0(7분 30초)이며 운영 CLI의 별도 JVM 인수 4개 묶음도 확인했다. 10월 1일에는 사용자가 격리 DB의 합성 Alert 1건을 애플리케이션으로 발송하고 실제 Slack 수신·DB SENT/시도 1회를 확인했다. 이체/FDS부터의 실발송 검증과 구분하며 [인수 기록](STAGE_11_ACCEPTANCE.md)과 [면접 복습](STAGE_11_REVIEW.md)을 따른다. [알림 정책](SLACK_NOTIFICATION.md)의 목적지 중단/대기, [수동 명령](NOTIFICATION_OPERATIONS.md)의 추가 한 번/감사 정책과 기본 false·접근 제한 데모 범위는 유지한다.

영속 알림 상태와 제한 재시도·최대 시도 후 처리·수동 복구를 설계한다. Slack 전송 성공 후 DB의 SENT 저장 전에 중단되거나 응답이 유실되는 경우, 재시도로 중복 전송될 수 있는 범위와 대응을 명시한다. FraudAlert UNIQUE만으로 외부 전송 exactly-once를 보장한다고 설명하지 않는다. 전송 실패가 이체와 FraudAlert를 rollback시키지 않고, 미완료 알림이 재시작 뒤 회수되는지 검증한다.

### 10.5 12단계: 보안·관측성·성능과 장애 검증

2026-10-02 **12단계의 합의된 최소 범위를 완료**했다. [데모 보안](DEMO_SECURITY.md), [운영 상태](OPERATIONS_HEALTH.md), [처리 지표](PROCESSING_METRICS.md), [PENDING 관측](PENDING_BACKLOG.md)을 구현하고 전체 회귀 819개·null 응답 보완 후 범위 재검증·부하 본 회차 2,400건과 분리된 장애 인수를 확인했다. [인수 기록](STAGE_12_ACCEPTANCE.md)에 최초 실패/보완·측정 조건·실제 범위와 한계를, [면접 복습](STAGE_12_REVIEW.md)에 코드 기반 설명을 남겼다. 공개 서비스 승인이나 고객 인증/고가용성/최대 TPS 인증은 아니다. 아래 항목의 실제 달성 범위는 인수 기록을 우선하며 MDC/구조화 로그·Prometheus/Grafana·상시 lag 수집은 후속이다. 이후 2026-10-04 보안 패치를 적용하고 13단계 로컬 회귀·이미지 실행·Linux HIGH/CRITICAL gate를 통과했다. 원격 CI 확인도 완료했으며 공개 배포는 14단계에 남아 있다.

- 합성 데이터 기반 접근 제한 데모로 진행한다. 조회는 READER/OPERATOR, 계좌 생성·초기 잔액 지정·이체 요청은 OPERATOR로 제한한다. 재처리는 기존 non-web CLI와 별도 운영 비밀 검증을 유지한다. 고객별 계좌 소유권·회원가입·외부 Identity Provider는 범위에서 제외한다. 토큰 만료/개인별 회수는 없으며 역할 토큰 교체·웹 프로세스 재시작으로 폐기한다.
- API 접수 지연, 실제 이체 완료 지연, FDS 탐지 지연을 구분한다. Consumer 정지·lag, PENDING 적체·실패 횟수, DB 잠금·connection pool 대기를 관측하고 readiness 의미를 정의한다.
- 장비·리소스·버전·데이터 크기·동시 요청 수·실행 시간·반복 조건을 기록한다. 특정 계좌 집중과 여러 계좌 분산 부하를 비교하고 처리량, p95/p99 지연, 오류율과 전체 잔액 보존을 함께 확인한다.
- PostgreSQL·Kafka·Redis 장애 및 느린 후속 처리에서 지연·재시도·복구 결과를 기록한다. 문제를 발견해 조정한 경우 같은 조건의 전후 결과와 비용을 남기며, 확인하지 않은 성능 개선을 주장하지 않는다.
- 동기 Listener의 지연과 자원 비용을 측정한 뒤 별도 실행기 도입 여부를 판단한다. 비동기화는 영속 상태 복구와 함께 검토한다.

### 10.6 13~14단계: 빌드 이미지와 배포

13단계에서는 커밋과 연결된 이미지 생성·검사·실행 방법을 남긴다. 14단계에서는 12단계에서 정한 접근 정책을 배포에 적용하고, 재현 가능한 기동·health 확인·secret 주입·rollback·backup/restore 절차와 실행 결과를 기록한다. 단일 EC2와 단일 DB·broker의 가용성 한계도 데모 설명에 포함한다.

14단계는 도메인 없이 SSM 터널로 접속하는 단일 EC2 데모로 착수했다. [EC2 배포 안내](EC2_DEPLOYMENT.md)에 Compose/Nginx·파일 비밀 주입·영속 저장과 미완료 인수를 기록한다. 2026-10-04 사용자 EC2/SSM에서 health/readiness·역할 접근·migration·Topic/처리 활성화·실제 이체/중복·빈도 Alert·FDS 완료·정상 재기동 보존과 DB 백업/같은 서버의 별도 DB 복원 기준값 일치를 확인했다. PC SSM 포워딩/익명 health와 비공개 S3 백업 암호화·재다운로드 무결성/형식도 확인했다. 알림은 비활성화 상태다. 독립 서버 복구·보관/정리 정책·이미지/운영 보완 인수는 남아 있으며 공개 HTTPS 배포 완료를 뜻하지 않는다.

14단계 초기 배포 앱 archive/인프라 digest 검사에서 앱은 high gate를 통과했지만 인프라 4개와 후속 공식 후보 7개는 실패했다. 이후 pcre2/OpenSSL·zlib backport와 Kafka 4.2.2 OS/JRE·Java 의존성 보완을 구현해 현재 로컬 후보 4개 모두 Critical/High 0/0으로 통과했다. 후보 Compose/manifest/preflight·빠른 단위 확인과 교체/복귀 계획도 작성했다. [배포 이미지 검사](STAGE_14_IMAGE_SCAN.md)에 실패/보완 과정·hash·판정 한계를 보존한다. 다음은 유지보수/라이선스 인수와 clean 앱/최종 전달 묶음이며, 백업/격리 사본·실제 호환성/rollback·EC2 교체와 단계 종료 검증은 미완료다. ignore/gate를 임의 완화하지 않으며 새 후보가 실제 EC2에 적용됐다고 표시하지 않는다.

2026-10-04 [13단계 이미지 구성](CONTAINER_IMAGE.md)·[격리 실행](CONTAINER_RUN.md)·[CI build/scan 설정](IMAGE_CI.md)을 작성하고 로컬·원격 CI 인수를 완료했다. 최초 보안 검사 실패 후 라이브러리 패치를 적용하고 OS 판정을 대조했다. 전체 회귀 819개·이미지 실행·갱신된 DB의 Linux gate(Critical/High 0)를 통과했으며 [인수 기록](STAGE_13_ACCEPTANCE.md)과 [면접 복습](STAGE_13_REVIEW.md)에 근거·한계를 남겼다. 코드 커밋 5851f2b의 원격 CI/SHA 산출물 확인도 완료했다. Medium 이하 경고는 남아 있고 registry 게시·배포는 실행하지 않았다. 14단계의 TLS/방화벽/백업·복구는 별도 결정·검증한다.

### 10.7 15단계: 취업 포트폴리오 전달 자료

- README 첫 화면에서 목적·현재 기능·대표 검증 결과·실행 방법을 확인할 수 있도록 요약하고 상세 작업 이력은 `PROGRESS.md`로 연결한다.
- 중복 이체 방어, 부분 실패 rollback, 후속 처리·복구 중 대표 사례를 골라 문제 → 대안 → 선택 이유 → 검증 결과 → 남은 한계로 설명한다.
- 정상 이체, 중복 요청, 업무 실패, 이상 패턴 탐지, 장애 후 복구를 재현할 입력·명령·예상 결과를 제공한다. 큰 프런트엔드 구현을 완료 조건으로 추가하지 않는다.
- 12단계 성능 자료와 14단계 배포 기록을 연결하고, 실제 수행한 것과 설계만 한 것을 구분한다.

### 10.8 공통 완료 증거

대단계마다 구현·적절한 테스트에 더해 선택 이유, 재현 방법과 한계를 `STAGE_<단계>_REVIEW.md`에 남긴다. 설계만 하는 소단계에는 확정 정책과 후속 검증 계획을 기록하고, 실제 측정 결과처럼 표현하지 않는다. 검증 규모는 `AGENTS.md`를 따른다. 기존 7단계 테스트 기록은 당시 실행 결과로 유지하며, 문서 정정만으로 테스트를 재실행했다고 기록하지 않는다.

## 11. 현재 구현 상태

2026-09-28 현재 10단계를 완료하고 전체 clean build에서 58개 클래스·563개 테스트, 별도 실제 프로세스 인수 4개 묶음을 통과했다. 복구·조회·제한된 수동 실행과 면접 복습을 포함한다. 기본 Consumer/FDS는 비활성화이며 검증 한계는 위 10.3절을 따른다. 아래는 이전 단계의 구현 이력이며 최신 완료 근거는 PROGRESS를 따른다.

2026-09-17에는 아래 7단계 처리 흐름 위에 오류 분류기·메시지별 재시도 판단 코드를 작성하고 관련 단위 테스트 73개를 통과했다. 2026-09-21에는 8-3 AuditLog 멱등 저장/조회와 관련 단위·PostgreSQL 테스트 45개를 통과했다. 당시에는 Consumer에 연결하지 않았다.

같은 날 8-4 첫 작업으로 정상 JSON·원본 bytes와 허용 헤더를 처리하는 DLT 전용 발행기를 작성했고 관련 빠른 테스트 27개가 통과했다. 2026-09-23에는 복구 서비스에 이어 Consumer의 재시도·완료 재확인·감사/DLT 복구·ACK를 연결했다. ByteArrayDeserializer로 수신한 뒤 명시적으로 JSON을 해석하여 해석 실패도 원문 bytes를 유지한다. 실제 DB/Kafka의 복구/정지/재개 검증 결과와 남은 인수 시나리오는 PROGRESS에 구분해 기록한다.

7단계 완료 당시에는 Account API, Kafka 이체 요청 경계, 멱등한 계좌 이체 트랜잭션, 실패 rollback과 실제 PostgreSQL 동시성을 검증했으며, 완료 이벤트 발행과 `AFTER_COMMIT` 실행, 새 트랜잭션의 commit 결과 검증과 예외 격리 경계까지 구성했다. 후속 처리 실패가 발생하는 실제 Kafka Consumer 통합 테스트와 전체 회귀 빌드도 통과했다.

- Java 21 toolchain, 현재 로컬 소스는 Spring Boot 4.0.8과 Gradle 8.14.6 기반. 기존 완료 이력의 Boot 3 검증과 [새 이관 검증 범위](BOOT_4_MIGRATION.md)를 구분한다.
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
- Slack 알림은 아직 미구현이다. 최종 목표는 영속 상태 기반 제한 재시도이며 외부 전송 성공과 DB 상태 기록을 원자적으로 묶을 수 없어 중복 가능성이 남는다. 구체적인 전달·복구 정책은 11단계에서 확정한다.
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
