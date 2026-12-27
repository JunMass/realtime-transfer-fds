# 아키텍처와 처리 경계

2026-12-27 기준. 15단계 이후 이체 완료 시각과 FDS 이력 대조 변경을 반영했다. [README](../README.md) · [대표 사례](PORTFOLIO_CASES.md) · [API 계약](API_SPEC.md)

## 1. 하나의 서버, 분리된 책임

Spring Boot 애플리케이션 하나에서 HTTP API, Kafka 소비, 이체, FDS, 복구, 알림을 모듈로 구분한다. Kafka를 쓴다는 이유로 마이크로서비스 구조라고 부르지 않는다.

```mermaid
flowchart TD
    Client[웹 데모 / API 클라이언트] --> API[인증 / 검증 / 이체 요청 API]
    API --> Command[Kafka transfer-command]
    Command --> Consumer[메시지 상태 확인 / 오류 분류]
    Consumer --> Settlement[이체 DB 트랜잭션]
    Settlement --> Accounts[잠금 / 출금 / 입금 / 거래 저장]
    Settlement --> Event[AFTER_COMMIT 내부 이벤트]
    Event --> FDS[FDS 평가]
    FDS <--> Redis[Redis 거래 이력]
    FDS <--> History[PostgreSQL 이력 대조 및 집계]
    FDS --> Result[DB 평가 상태 / FraudAlert JSONB]
    Recovery[복구 스케줄러] --> FDS
    Consumer --> Failure[실패 감사 / DLT 발행]
    Result --> Worker[선택 활성 알림 Worker]
    Worker --> Slack[Slack Webhook]
    Query[결과 조회 API] --> Result
    Query --> Accounts
```

도식의 DB 항목은 같은 PostgreSQL을 사용하지만 모든 화살표가 하나의 트랜잭션인 것은 아니다. Kafka 완료 이벤트 토픽이나 Transactional Outbox는 현재 구현하지 않았다.

## 2. 요청부터 완료까지

1. 인증·입력 검증을 통과한 요청을 `transfer-command`에 발행한다. key는 출금 계좌 ID다. 발행 확인 후 202를 반환하므로 아직 잔액 변경 전일 수 있다.
2. Consumer가 메시지 처리 상태를 확인하고 이체 처리를 호출한다. 동일 Kafka 메시지 식별과 업무 requestId는 서로 다른 중복 방어 단위다.
3. 이체 서비스가 requestId 및 payload를 확인한다. 두 계좌는 ID가 작은 순서로 잠그고, 잠금을 획득한 뒤 다시 중복을 확인한다.
4. 출금·입금·거래 저장은 DB 트랜잭션에 포함한다. PostgreSQL이 INSERT 안에서 완료 시각을 생성하고 RETURNING으로 ID와 저장된 시각을 돌려준다. 실패 시 이 트랜잭션의 변경은 함께 rollback된다. `request_id UNIQUE`는 최종 DB 방어선이다.
5. 커밋 후 Spring 이벤트 리스너가 거래를 검증한다. 기본적으로 FDS를 동기 호출하며 [비동기 설정](FDS_RECOVERY.md)에서는 작업자에게 넘긴다. 이 경우 ACK가 FDS 완료보다 빠를 수 있고 미완료 건은 DB에서 복구한다. 이 과정의 실패로 이미 커밋한 잔액을 되돌리지 않는다. HTTP 비동기 이체와 이벤트 리스너의 실행 스레드는 별개 개념이며, 이벤트 자체를 독립 메시지 큐로 설명하지 않는다.
6. Consumer는 처리/복구 경로가 반환된 뒤 ACK한다. 장애로 재전달되더라도 업무 상태를 재확인한다. 전체 시스템의 exactly-once 보장은 아니다.
7. 클라이언트는 requestId 조회로 이체/FDS/메시지 실패 상태를 각각 확인한다. 202·조회 중 404·503을 임의로 완료나 영구 실패로 바꾸지 않는다.

코드: [SettlementService](../src/main/java/com/example/realtime/transfer/service/SettlementService.java), [이벤트 리스너](../src/main/java/com/example/realtime/transfer/event/TransferCompletedEventListener.java), [메시지 처리기](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferRecordProcessor.java), [ACK 위치](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumer.java).

## 3. 원자성의 범위

| 경계 | 함께 보장하려는 것 | 별도 처리·한계 |
|---|---|---|
| 이체 DB 트랜잭션 | 두 계좌 잔액과 거래 저장 | Kafka offset과 원자적 commit이 아님 |
| 메시지 실패 처리 | 메시지 상태·감사 이력으로 재처리 판단 | DLT 브로커 발행과 DB 기록 사이에 장애 구간이 있음 |
| 커밋 후 FDS | 이체와 독립적인 평가 상태, 경고 중복 제약 | 내부 이벤트 전달 자체는 영속 큐가 아님 |
| Redis 이력 | Lua를 통한 원자적 기록·조회, 재처리 대응 | Redis와 PostgreSQL의 분산 트랜잭션이 아님 |
| Slack 발송 | 알림 상태·시도·복구 판단 기록 | 원격 수신 후 응답 유실 시 전달 여부가 불명일 수 있음 |

후속 이벤트 유실/실패는 영속 평가 상태와 복구 후보 조회로 다루지만 모든 실패를 무제한 자동 재시도하지 않는다. 이력 부족·복구 대상·수동 경로는 [FDS 복구 정책](FDS_RECOVERY.md)을 따른다. 복구 스캔 `COMPLETED`는 스캔이 끝났다는 의미이지 모든 실패 거래가 성공했다는 뜻이 아니다.

## 4. FDS가 별도 상태인 이유

이체는 `COMPLETED`인데 FDS는 `FAILED/FDS_INSUFFICIENT_HISTORY`일 수 있다. 이는 돈이 이동하지 않았다는 뜻이 아니라 충분한 관측 이력이 없어 전체 평가를 완료할 수 없다는 뜻이다. Redis 관측 기간이 짧아도 PostgreSQL과 거래 ID 집합 및 세 집계값이 일치하면 `DATABASE_VERIFIED`로 평가를 완료한다. 불일치하면 DB 이력으로 다시 계산한다. DB 조회 한도를 넘거나 현재 거래의 ID와 완료 밀리초를 확인하지 못하면 `INCOMPLETE`로 남기고 이미 관측한 임계값 초과 경고는 보존한다.

- 일반 경로에서는 Java가 Redis 이력으로 빈도·금액 합계·수취인 수를 계산한다. 포화로 거래를 생략한 뒤 평가 창에 누락 가능성이 남아 있으면 PostgreSQL이 직접 집계한다. 두 경로 모두 DB로 재구성한 경우 `DATABASE_REBUILT`를 기록한다. [검증 규칙](FDS_AGGREGATION.md#짧은-이력의-db-대조-확인)과 [실측 결과](FDS_SOAK_RESULTS.md)를 함께 참고한다.
- 경고는 `UNIQUE (transfer_id, rule_code)`로 같은 거래/규칙 중복을 막는다. 서로 다른 거래의 같은 규칙 경고는 정상적으로 여러 개 생길 수 있다.
- JSONB evidence는 실제 관측값·임계값·시간·이력 상태를 담는다.
- 알림은 또 다른 상태다. 경고 저장이 곧 Slack 발송 완료는 아니다.

상세: [집계와 시간 정책](FDS_AGGREGATION.md), [복구](FDS_RECOVERY.md), [수동 복구](FDS_MANUAL_RECOVERY.md).

## 5. 실행 환경과 보안

### 로컬

브라우저 → `127.0.0.1:8080` Spring Boot → PC Docker의 PostgreSQL/Kafka/Redis다. 웹 데모는 같은 서버의 정적 파일이므로 별도 프런트엔드 서버가 필요 없다. `Start-LocalDemo.ps1` 기본값은 자동 처리 비활성이다. 실제 이체 시연은 [가이드의 활성화 절차](LOCAL_DEMO_TEST_GUIDE.md)를 사용한다.

### EC2 데모

사용자 PC → SSM 포트 포워딩 → EC2 loopback:8080 Nginx → 앱 → 내부 컨테이너 저장소다. 단일 호스트로 장애 도메인이 하나이고 Kafka 복제 계수도 1인 데모 구성이다. 공개 HTTPS/다중 AZ 운영 환경이 아니다. EC2의 현재 운영 구성은 [EC2_DEPLOYMENT](EC2_DEPLOYMENT.md)를 따르며 로컬 Compose 명령으로 대체하지 않는다.

화면 공개 GET과 데이터 API 인증을 구분한다. READER는 조회, OPERATOR는 허용된 쓰기를 수행하지만 고객 로그인/계좌 소유권 인가는 구현 범위 밖이다. UI 토큰은 메모리에만 보관하며 새로고침 후 다시 연결한다. 로컬 UI와 EC2 c382011 이미지의 포함 기능이 다르다.

## 6. 관측과 검증

- `health/readiness`: 요청 처리 준비 여부. 모든 외부 장애가 동일 정책으로 readiness DOWN을 만드는 것은 아니다.
- `info`: Consumer/FDS/알림 기능 상태, bounded 적체 관측. 조회 실패/UNKNOWN을 0건으로 취급하지 않는다.
- `metrics`: 처리 결과·시간 등 운영 지표. HTTP 접수 시간과 업무 완료 시간은 다르다.
- Testcontainers: 실제 PostgreSQL/Kafka/Redis의 제약·재처리·장애 경계를 검증한다. UI 합성 응답 테스트와 구분한다.

검증 근거는 [장시간 부하와 복합 장애](FDS_SOAK_RESULTS.md), [12단계 인수](STAGE_12_ACCEPTANCE.md), [14단계 인수](DEPLOYMENT_ACCEPTANCE.md), [UI 검사](DEMO_UI.md)에 나누어 보존한다. 배포/부하 이력을 현재 코드의 재실행 결과로 재사용하지 않는다.
