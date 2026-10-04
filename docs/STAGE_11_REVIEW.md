# 11단계 복습: 영속 Slack 알림

2026-10-01. 11단계 완료. 자동화/프로세스 검증에 이어 사용자가 합성 Alert 한 건의 실제 Slack 수신과 DB SENT/시도 1회를 확인했다. [인수 기록](STAGE_11_ACCEPTANCE.md)을 따르며, 이체/FDS부터의 전체 실발송이나 운영 exactly-once 보장으로 확대하지 않는다.

## 무엇을 구현했나

이체 완료 → FDS → FraudAlert 저장까지의 기존 흐름에, **commit된 Alert를 읽어 별도로 알리는 경로**를 추가했다. Slack 실패가 이체·Alert 저장을 rollback시키지 않는다.

1. `NotificationCandidates`가 PENDING 또는 기한이 된 재시도 가능 FAILED를 조회한다.
2. `NotificationStateService.begin`이 목적지 → Alert 순서로 잠그고 횟수/lease를 기록한다. 선점 트랜잭션이 반환될 때 commit이 끝난다.
3. `NotificationDispatchService`가 트랜잭션 밖에서 `SlackWebhookClient`를 한 번 호출한다.
4. `finish`의 새 트랜잭션이 동일 시도/기한을 확인하고 SENT 또는 FAILED와 목적지 대기/중단을 저장한다.
5. 만료한 PROCESSING은 결과 불명으로 닫는다. 미기록 Retry-After 가능성 때문에 목적지는 운영 확인 전까지 중단한다.

V6는 Alert 알림 metadata와 단일 Slack 목적지 제어 행을 추가한다. 기존 상태/evidence를 보존하고 과거 SENT의 시각은 만들어내지 않는다. 알림·자동 발송·수동 명령은 각각 opt-in이며 기본 false다.

## 파일과 책임

| 코드 | 책임 |
| --- | --- |
| `FraudAlert` / `NotificationDestination` | 선점·결과·만료·수동 한도, 목적지 cooldown/중단 |
| `NotificationStateService` | DB 시각·잠금·짧은 트랜잭션·감사 원자성 |
| `NotificationScheduler` / `NotificationCandidates` | 제한된 순차 스캔과 실패 시 중단 |
| `NotificationDispatchService` | DB 경계와 외부 HTTP 분리, commit 오류 재확인 |
| `SlackMessageFormatter` | 허용된 ID/규칙/위험 점수/시각/이력 상태만 고정 출력 |
| `SlackWebhookClient` / `SlackWebhookEndpoint` | HTTPS 목적지 제한, 응답 분류, timeout/본문 제한, 비밀값 보호 |
| `NotificationManualConfiguration` | 비공개 대화형 RETRY/RECOVER/RESUME 명령 |

## 예상 면접 질문과 코드 기반 답변

### 왜 이체 트랜잭션에서 Slack을 호출하지 않았나요?

외부 HTTP 지연 동안 계좌/거래 잠금과 DB 연결을 붙잡으면 이체 처리까지 영향을 받습니다. 또한 Slack 성공과 DB commit을 하나의 원자적 작업으로 만들 수 없습니다. 이 프로젝트는 commit된 Alert를 DB 작업 대상으로 삼고 `NOT_SUPPORTED` 전송과 별도 `REQUIRES_NEW` 선점/결과 저장으로 분리했습니다. 통합 테스트에서 HTTP 대역 호출 중 실제 트랜잭션이 없고 선점이 DB에 먼저 보이는 것을 확인합니다.

### 왜 별도 Kafka 알림 토픽이나 범용 Outbox를 만들지 않았나요?

이미 영속 FraudAlert가 있고 단일 채널·순차 작업자라는 초기 범위이므로 해당 행에 상태를 붙였습니다. 메모리 이벤트만 쓰면 재시작 시 미완료 작업을 잃을 수 있습니다. 별도 알림 테이블/토픽은 다중 채널·전송 이력·처리량 요구가 생기면 검토할 대안이지, 현재보다 반드시 우수하다는 뜻은 아닙니다.

### FraudAlert의 UNIQUE가 있는데 왜 알림 중복이 생기나요?

`UNIQUE(transfer_id, rule_code)`는 DB Alert 중복만 막습니다. Slack이 메시지를 받은 뒤 응답이 유실되거나 SENT 저장이 실패하면 DB에는 미완료로 남을 수 있습니다. 이후 재시도는 외부 메시지를 중복 생성할 수 있습니다. alertId를 표시하지만 Incoming Webhook의 멱등 키로 간주하지 않습니다. 제한 재시도와 운영 확인을 선택했으며 exactly-once는 보장하지 않습니다.

### 왜 lease와 시도 번호가 둘 다 필요한가요?

lease는 장시간 미완료 작업을 판별하고 시도 번호는 이전 실행의 결과 쓰기를 구별합니다. `ownsNotificationAttempt`는 PROCESSING·동일 번호·유효 기한을 모두 요구합니다. 만료된 실행은 Alert를 SENT로 덮을 수 없지만 이미 진행 중인 HTTP를 강제 취소하지는 못합니다. 목적지의 더 긴 대기/중단 제한은 늦은 결과에서도 반영합니다.

### 429는 일반 실패와 어떻게 다르게 처리하나요?

Retry-After를 검증하고 Alert 재시도 시각과 목적지 전체 대기를 DB에 저장합니다. 마지막 자동 시도라도 목적지 대기는 유지해야 다른 Alert가 제한을 우회하지 않습니다. 헤더가 없거나 잘못되면 임의 지연으로 대신하지 않고 목적지를 중단합니다. 재개는 저장된 cooldown을 단축하지 않습니다.

### 왜 만료 작업을 자동으로 바로 다시 보내지 않나요?

결과 기록이 사라졌다면 알 수 없는 Retry-After도 있을 수 있습니다. 만료 Alert를 FAILED로 정리하고 남은 자동 예산은 예약하지만 목적지는 중단합니다. 운영자가 제한과 이전 작업 종료를 확인한 뒤 재개합니다. 무인 복구 가용성을 일부 포기하고 불명 상태의 자동 우회를 막은 절충입니다.

### 수동 재처리가 무한 재시도 통로가 되지 않나요?

`notification_manual_used`를 수동 선점과 같은 트랜잭션에서 저장하고 Alert당 한 번만 허용합니다. 실패나 만료에도 환불하지 않으며 자동 재시도도 다시 부여하지 않습니다. 아직 예약된 자동 작업은 수동으로 앞당기지 않습니다. 대상 ID 확인·공유 비밀·운영 라벨·고정 사유·시작/결과 감사를 요구합니다.

### 감사 저장만 성공하거나 실패하면 어떻게 되나요?

수동 선점/표식/시작 감사, 결과/종료 감사는 각각 같은 DB 트랜잭션입니다. JdbcTemplate이 JPA와 같은 DataSource/트랜잭션에 참여하도록 구성했습니다. 감사 실패를 삼키지 않고 전파합니다. 통합 테스트는 테스트용 CHECK 제약으로 감사 INSERT를 실패시켜 상태 rollback을 확인합니다. 실제 TCP commit 응답 유실과는 다른 장애 주입입니다.

### URL이나 계좌정보는 어떻게 보호하나요?

Webhook은 환경변수로만 받고 정확한 Slack HTTPS 호스트/경로를 검사하며 redirect를 금지합니다. URI·원문 응답·원문 예외를 로그/DB에 기록하지 않습니다. Formatter는 전체 evidence·잔액·계좌번호 대신 허용된 식별자와 규칙 요약만 출력합니다. 공유 비밀 검증과 자기 신고 operator 라벨은 개인 인증/RBAC를 대체하지 않으며 이는 다음 보안 단계의 과제입니다.

## 검증을 설명할 때 구분할 것

- 단위: 입력/전이/응답 분류·설정·대역 호출 순서.
- DB 통합: 실제 PostgreSQL·Flyway·JPA·잠금·트랜잭션과 감사 실패 rollback.
- HTTP 통합: 로컬 실제 HTTP 서버에서 JSON·429·redirect·본문 timeout/크기 제한. 실제 Slack TLS/채널 설정 검증은 아님.
- 프로세스: `verify_stage11_smoke.py`의 독립 JVM/대화형 권한·RECOVER·RESUME. 성공한 RETRY의 실제 Slack 전달을 검증하는 스크립트는 아님.
- 전체 회귀: 기존 이체/Kafka/Redis/FDS 테스트까지 포함한 build. 정확한 결과는 인수 기록을 참조한다.
- 실제 Slack: 2026-10-01 사용자 직접 확인. 격리 DB의 합성 Alert 1건 → 애플리케이션 → 채널 수신 → SENT/시도 1회. 실제 이체·FDS 실행과 무관하게 알림 경로만 검증했다.

## 한계와 개선 방향

단일 활성 작업자/단일 목적지 범위이며 복수 JVM의 운영 제어·개인 권한·readiness 연계는 미완성이다. 기본 비활성화와 호스트 접근 제한을 유지한다. 자동/수동 예산 소진 후에는 전달을 포기할 수 있고 시스템이 Slack 사람의 열람 여부를 추적하지도 않는다. 실제 채널의 정상 경로 한 건 성공이 모든 장애/중복 가능성을 없애지는 않는다. 다음 보안·관측성 단계에서 인증/인가, 운영 지표와 정지 상태 표시를 검토한다.

## 1~2분 설명 예시

“이 프로젝트는 Kafka 비동기 이체가 완료되면 Redis 기반 규칙으로 이상거래를 탐지하고, 저장된 FraudAlert를 Slack으로 알립니다. 알림 실패가 이체에 영향을 주지 않도록 선점과 결과 저장은 짧은 DB 트랜잭션으로, HTTP는 트랜잭션 밖으로 분리했습니다. 시도 번호와 lease로 늦은 결과를 거절하고 429 대기는 목적지 전체에 영속화했습니다. HTTP 성공과 DB 저장 사이에는 원자성이 없어 중복 가능성이 남습니다. 그래서 exactly-once를 주장하지 않고 제한 재시도, 결과 불명 시 중단, 한 번의 수동 재전송과 감사 기록을 적용했습니다. DB·HTTP·프로세스 검증과 실제 Slack 채널 확인은 구분해서 설명하며, 현재의 단일 작업자 및 공유 비밀 기반 운영 한계도 명시합니다.”
