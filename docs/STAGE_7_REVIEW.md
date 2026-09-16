# 7단계 복습 및 면접 가이드

- 완료일: 2026-09-09
- 기준 커밋: `e33afd2` (`feat: complete post-commit transfer event flow`)
- 문서 정정: 2026-09-11 — AFTER_COMMIT 콜백의 예외 전파 설명과 테스트 보장 범위를 수정했다. 기준 커밋과 아래 테스트 수·시간은 당시 구현·실행 기록이며 이번 문서 정정에서 재실행하지 않았다.

## 1. 7단계 목표와 결과

Settlement의 핵심 책임은 두 계좌의 잔액과 완료 거래를 하나의 DB 트랜잭션으로 확정하는 것이다. FDS 같은 후속 처리의 실패가 이미 성공한 이체를 실패로 바꾸거나, Kafka가 완료된 이체 명령을 계속 재처리하게 만들어서는 안 된다.

7단계에서는 다음 경계를 완성했다.

1. 완료된 거래를 값 기반 `TransferCompletedEvent`로 표현한다.
2. Settlement 트랜잭션 안에서 이벤트를 발행한다.
3. Listener는 DB commit 성공 뒤에만 실행한다.
4. 후속 DB 조회는 별도 Bean의 새 트랜잭션에서 실행한다.
5. 후속 처리 실패를 Settlement 성공 및 Kafka ACK와 분리한다.
6. 실제 PostgreSQL·Kafka Testcontainers로 전체 경계를 검증한다.

핵심 결과는 다음 한 문장으로 요약할 수 있다.

> 이체가 commit된 뒤에만 후속 처리를 시작하고, 후속 처리 실패가 이미 완료된 이체와 Kafka offset commit에 영향을 주지 않도록 경계를 분리했다.

## 2. 전체 처리 흐름

```mermaid
sequenceDiagram
    participant K as Kafka
    participant C as TransferCommandConsumer
    participant S as SettlementService
    participant DB as PostgreSQL
    participant E as Spring Event
    participant L as TransferCompletedEventListener
    participant P as TransferPostCommitService

    K->>C: TransferCommand 전달
    C->>S: handle(command)
    S->>DB: 계좌 ID 오름차순 잠금
    S->>DB: 출금·입금·완료 거래 saveAndFlush
    S->>E: TransferCompletedEvent 발행
    S->>DB: Settlement 트랜잭션 commit
    E->>L: AFTER_COMMIT callback
    L->>P: process(event)
    P->>DB: REQUIRES_NEW 읽기 트랜잭션으로 재조회·검증
    alt 후속 처리 성공
        P-->>L: 정상 반환
    else 후속 처리 실패
        P--xL: RuntimeException
        L->>L: 안전한 식별자 로그 후 예외 격리
    end
    S-->>C: 정상 반환
    C->>K: manual acknowledge
    K->>K: Consumer Group offset commit
```

Settlement 자체가 실패하면 흐름이 달라진다.

```text
Settlement 예외
→ PostgreSQL rollback
→ AFTER_COMMIT Listener 미실행
→ Consumer까지 예외 전파
→ acknowledge 미호출
→ offset 미커밋
```

## 3. 하위 단계별 구현

| 하위 단계 | 구현 내용 | 완료 기준 |
| --- | --- | --- |
| 7-1 | 완료 이벤트 계약과 Settlement 내부 발행 | 저장 후 1회 발행, 중복·실패 시 미발행 |
| 7-2 | `AFTER_COMMIT` Listener | commit 후 실행, rollback 시 미실행 |
| 7-3 | 별도 `REQUIRES_NEW` 후속 처리와 예외 격리 | commit 결과 재조회·검증, 실패가 Settlement로 미전파 |
| 7-4 | 실제 Kafka ACK/offset 경계 테스트 | 후속 실패에도 거래·잔액·offset 유지 |
| 7-5 | 7단계 전체 회귀 검증 | PostgreSQL·Kafka 포함 126개 테스트 성공 |

### 3.1 7-1: 완료 이벤트 계약과 발행

[TransferCompletedEvent.java](../src/main/java/com/example/realtime/transfer/event/TransferCompletedEvent.java)는 JPA Entity가 아닌 불변 `record`다.

이벤트 필드의 의미는 다음과 같다.

| 필드 | 역할 |
| --- | --- |
| `eventId` | 이벤트 한 건을 추적하기 위한 식별자 |
| `eventVersion` | 이벤트 계약 변경에 대비한 버전 |
| `transferId` | 저장된 거래의 PK |
| `requestId` | Kafka 재전달과 중복 요청을 구분하는 멱등성 식별자 |
| `sourceAccountId` | 출금 계좌 식별자 |
| `targetAccountId` | 입금 계좌 식별자 |
| `amount` | 이체 금액 |
| `completedAt` | 거래 완료 시각 |

생성 시점에 null, 지원하지 않는 버전, 0 이하 ID, 같은 출금·입금 계좌와 0 이하 금액을 거부한다. 잘못된 이벤트가 Listener까지 이동하지 않도록 계약 자체가 최소 불변식을 지킨다.

[SettlementService.java](../src/main/java/com/example/realtime/transfer/service/SettlementService.java)는 출금·입금과 거래 완료 후 `saveAndFlush()`를 호출하고, 저장된 거래의 값으로 이벤트를 만든 뒤 `ApplicationEventPublisher`에 전달한다.

`saveAndFlush()`의 의미는 commit이 아니다. 현재 트랜잭션 안에서 SQL을 DB에 반영해 생성된 ID와 DB 제약조건을 이벤트 발행 전에 확인하는 것이다. 이후 commit이 실패하면 `AFTER_COMMIT` Listener는 실행되지 않는다.

Entity를 이벤트로 직접 넘기지 않은 이유는 다음과 같다.

- LAZY proxy와 영속성 컨텍스트에 Listener가 결합되는 것을 피한다.
- Listener가 필요한 데이터가 계약에 명확히 드러난다.
- Entity 변경이 곧 이벤트 계약 변경이 되는 문제를 줄인다.
- 향후 외부 메시지로 전환할 때 직렬화 가능한 값 계약을 재사용하기 쉽다.

이미 완료된 동일 `requestId` 명령은 멱등 처리로 바로 반환하므로 이벤트를 다시 발행하지 않는다. 계좌 조회·출금·입금·거래 저장 중 실패해도 완료 이벤트를 발행하지 않는다.

### 3.2 7-2: commit 이후 Listener

[TransferCompletedEventListener.java](../src/main/java/com/example/realtime/transfer/event/TransferCompletedEventListener.java)는 다음 선언을 사용한다.

```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
```

중요한 점은 `publishEvent()` 호출과 DB commit이 같은 사건이 아니라는 것이다.

- 이벤트는 Settlement 트랜잭션 안에서 발행된다.
- Spring은 활성 트랜잭션에 Listener 실행을 등록한다.
- DB commit이 성공해야 Listener가 실행된다.
- rollback이면 Listener는 실행되지 않는다.
- 기본값인 `fallbackExecution=false`를 유지하므로 트랜잭션 밖에서 발행된 이벤트도 임의로 처리하지 않는다.

이 경계 덕분에 실제로 존재하지 않는, 즉 rollback된 거래를 FDS가 처리하는 문제를 막는다.

### 3.3 7-3: 별도 새 트랜잭션과 예외 격리

[TransferPostCommitService.java](../src/main/java/com/example/realtime/transfer/service/TransferPostCommitService.java)의 공개 메서드는 다음 트랜잭션 경계를 가진다.

```java
@Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
```

이 서비스는 이벤트의 `transferId`로 commit된 `AccountTransfer`를 다시 조회하고 다음을 확인한다.

- 거래 상태가 `COMPLETED`인지
- `completedAt`이 존재하는지
- `requestId`가 같은지
- 출금·입금 계좌 ID가 같은지
- 금액이 같은지

별도 Bean을 둔 이유는 Spring의 `@Transactional`이 프록시 기반이기 때문이다. 같은 클래스 안에서 자기 메서드를 호출하면 프록시를 우회해 `REQUIRES_NEW`가 적용되지 않을 수 있다. Listener에서 별도 Bean을 호출하면 트랜잭션 프록시를 통과하는 구조가 명확해진다.

현재는 실제 FDS를 수행하지 않으므로 이 서비스도 데이터를 변경하지 않는다. 따라서 `readOnly=true`가 맞으며 `fdsStatus`는 정직하게 `PENDING`으로 유지한다. 향후 FDS 결과를 저장할 때는 쓰기 전용 후속 서비스로 책임을 분리해야 한다.

Listener는 `TransferPostCommitService` 호출 바깥에서 `RuntimeException`을 잡는다. 이 위치가 중요한 이유는 후속 서비스의 새 트랜잭션이 먼저 rollback된 다음 예외를 격리할 수 있기 때문이다. 후속 트랜잭션 내부에서 예외를 삼키면 미래에 부분 변경이 commit될 위험이 있다.

로그 메시지에는 `eventId`와 `transferId`를 업무 문맥으로 넣고 예외도 함께 기록한다. 향후 외부 연동 예외에 민감정보가 포함될 수 있으므로 로그 전체의 안전성은 12단계에서 별도로 검증한다.

### 3.4 7-4: Kafka ACK와 offset 경계

[TransferCommandConsumer.java](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumer.java)는 Handler가 정상 반환한 뒤에만 `acknowledgment.acknowledge()`를 호출한다.

현재 Spring의 `@TransactionalEventListener(AFTER_COMMIT)`는 일반 트랜잭션의 `afterCompletion` 콜백 경로에서 실행되며, 프레임워크가 그 경로의 예외를 잡아 기록한다. 따라서 Listener catch가 없으면 반드시 예외가 Consumer까지 전파되어 ACK가 실패한다는 설명은 맞지 않는다. 직접 등록하는 `TransactionSynchronization.afterCommit()`과 구분해야 한다. 버전과 공식 소스 근거는 [설계 결정의 이벤트 경계 절](DECISIONS.md)에 정리했다.

명시적인 catch는 후속 서비스의 rollback 이후 업무 식별자를 포함해 실패를 기록하고, 애플리케이션이 후속 실패 처리 책임을 갖도록 한다. 후속 처리가 느리면 같은 Consumer 스레드의 ACK와 다음 메시지 처리가 지연되는 문제는 이 catch로 해결되지 않는다.

[TransferCommandConsumerIntegrationTest.java](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerIntegrationTest.java)는 실제 Kafka와 PostgreSQL을 사용하고 `TransferPostCommitService`만 mock으로 실패시킨다. 그 결과 다음을 한 흐름에서 검증한다.

- 거래 상태 `COMPLETED`
- FDS 상태 `PENDING`
- 출금 잔액 `10000 → 7000`
- 입금 잔액 `5000 → 8000`
- 후속 서비스 1회 호출
- `settlement` Consumer Group committed offset `1`

이 결과는 현재 구성에서 후속 처리 실패에도 거래·잔액·offset이 유지됨을 입증한다. catch를 제거한 비교 실험은 수행하지 않았으므로, catch가 없으면 ACK가 실패한다는 인과관계의 증거로 사용하지 않는다.

Consumer 자체에 광범위한 `try-catch`를 추가하지 않은 것도 중요하다. Consumer가 모든 예외를 삼키면 진짜 Settlement 실패까지 ACK할 수 있기 때문이다. Settlement 실패는 계속 전파하고, commit 이후 후속 처리 실패만 Listener 경계에서 분리한다.

### 3.5 7-5: 최종 검증

7-5는 기능 구현이 아니라 7단계 완료 판정이다.

- 7-4 Kafka·PostgreSQL Testcontainers 통합 테스트: 1개 성공
- 전체 `clean build --rerun-tasks`: 성공
- 테스트 클래스: 24개
- 전체 테스트: 126개
- 실패: 0개
- 오류: 0개
- 건너뜀: 0개
- 전체 빌드 시간: 2분 51초

이 전체 빌드는 7단계뿐 아니라 Account API, Kafka Producer·Consumer, Settlement 멱등성·잠금·rollback·동시성도 함께 회귀 검증했다.

## 4. 테스트가 보장하는 범위

### 4.1 단위 테스트

[SettlementServiceTest.java](../src/test/java/com/example/realtime/transfer/service/SettlementServiceTest.java)

- 거래 `saveAndFlush()` 이후 이벤트를 발행하는 순서를 검증한다.
- 저장 거래와 이벤트의 ID·요청 ID·계좌 ID·금액·완료 시각이 일치하는지 확인한다.
- 완료된 중복 명령과 잠금 대기 중 완료된 명령은 이벤트를 재발행하지 않는지 확인한다.
- 입금 실패 등 Settlement 실패에서는 이벤트가 발행되지 않는지 확인한다.

[TransferCompletedEventListenerTest.java](../src/test/java/com/example/realtime/transfer/event/TransferCompletedEventListenerTest.java)

- Listener가 같은 이벤트 객체를 후속 서비스로 위임하는지 확인한다.
- 후속 서비스의 런타임 예외가 호출부로 다시 전파되지 않는지 확인한다.

[TransferPostCommitServiceTest.java](../src/test/java/com/example/realtime/transfer/service/TransferPostCommitServiceTest.java)

- commit된 거래와 이벤트가 일치하면 정상 처리하는지 확인한다.
- 거래가 없거나 payload가 다르면 실패하는지 확인한다.
- `REQUIRES_NEW`, `readOnly=true` 트랜잭션 선언을 확인한다.

### 4.2 실제 PostgreSQL 통합 테스트

[SettlementIntegrationTest.java](../src/test/java/com/example/realtime/transfer/service/SettlementIntegrationTest.java)

- 바깥 트랜잭션이 열려 있는 동안 Listener와 후속 서비스가 실행되지 않는지 확인한다.
- commit 후 각각 정확히 한 번 실행되는지 확인한다.
- rollback이면 둘 다 실행되지 않고 잔액과 거래가 원복되는지 확인한다.
- 후속 처리 예외에도 Settlement 호출이 정상 반환하고 완료 거래와 잔액이 유지되는지 확인한다.
- FDS를 수행하지 않았으므로 `fdsStatus=PENDING`인지 확인한다.
- 2026-09-16 보완 테스트는 Settlement와 후속 처리의 PostgreSQL `txid_current()`가 다른지, 후속 트랜잭션이 실제 read-only인지와 실제 후속 검증이 정상 반환했는지를 함께 확인한다. 검증 결과는 Listener 바깥에서 assert한다. 실행 결과는 [진행 상태](PROGRESS.md)의 후속 리뷰 보완 기록을 따른다.

### 4.3 실제 Kafka·PostgreSQL 통합 테스트

`TransferCommandConsumerIntegrationTest`는 실제 메시지 발행·수신과 DB 반영, Consumer Group offset을 함께 확인한다. 후속 서비스는 의도적으로 mock 실패시키므로 이 테스트가 `REQUIRES_NEW` 자체를 증명하는 것은 아니다. 새 트랜잭션 선언과 실제 commit 이후 재조회는 앞선 단위·PostgreSQL 테스트가 나누어 담당한다.

2026-09-16에는 같은 시나리오에서 추가 레코드의 DB commit 후 ACK 직전에 예외를 주입하도록 보완했다. offset이 그대로인 상태에서 Consumer를 재시작해 실제 Kafka 재전달을 받고, 이미 완료된 requestId의 잔액·거래·이벤트가 중복 반영되지 않은 채 offset이 진행하는지 확인한다. 이는 제어된 ACK 실패·컨테이너 재시작 검증이며 JVM 강제 종료나 내구성 있는 FDS 이벤트 전달을 입증하는 것은 아니다.

즉, 테스트 책임은 다음과 같이 분리했다.

| 검증 대상 | 테스트 방식 |
| --- | --- |
| 이벤트 내용·호출 순서·분기 | Mockito 단위 테스트 |
| commit·rollback 실행 시점 | 실제 PostgreSQL Testcontainers |
| Kafka ACK·Consumer Group offset | 실제 Kafka Testcontainers |

## 5. 장애별 최종 결과

| 상황 | Settlement DB | 후속 처리 | `fdsStatus` | Kafka offset |
| --- | --- | --- | --- | --- |
| 정상 이체·정상 후속 검증 | commit | 실행 성공 | `PENDING` | commit |
| Settlement 실패 | rollback | 미실행 | 거래 없음 | 미커밋 |
| Settlement commit·후속 실패 | commit 유지 | 로그 후 격리 | `PENDING` | commit |
| DB commit 직후 JVM 종료 | commit 유지 | 누락 가능 | `PENDING` | 시점에 따라 재전달 가능 |

마지막 행이 현재 구조의 핵심 한계다. 인프로세스 이벤트에는 내구성이 없으므로 영속 상태 기반 보정 작업이 필요하다.

## 6. 현재 구현의 한계와 개선 방향

### 6.1 Spring 이벤트의 내구성 부재

DB commit 직후 Listener 실행 전에 JVM이 종료되면 이벤트가 사라질 수 있다. Kafka가 명령을 재전달하더라도 Settlement의 완료 중복 경로는 이벤트를 다시 발행하지 않는다.

개선 방향:

- `fdsStatus=PENDING/FAILED` 거래를 주기적으로 회수하는 보정 작업
- 장시간 `PROCESSING` 상태도 lease timeout 기준으로 회수
- FDS가 별도 서비스로 분리될 때 Transactional Outbox 검토

### 6.2 동기 Listener의 처리량 영향

`AFTER_COMMIT` Listener는 기본적으로 Kafka Consumer 스레드에서 동기 실행된다. 후속 처리가 느리면 ACK와 다음 메시지 처리가 지연된다.

개선 방향:

- 먼저 영속 상태 기반 복구를 만든다.
- 이후 별도 실행기 또는 비동기 처리 도입 여부를 측정 결과로 결정한다.
- 단순히 `@Async`만 추가해 유실 지점을 늘리지 않는다.

### 6.3 실패 기록이 로그에만 존재

현재 Listener 실패는 로그만 남고 AuditLog나 지표에는 기록되지 않는다.

개선 방향:

- 8단계에서 Kafka 명령 처리 실패·Retry·DLT의 별도 AuditLog 저장 경계 구성
- 9~10단계에서 FDS 실패 상태·사유 기록과 보정·수동 재처리 구성; Kafka 실패 감사와 책임 구분
- 12단계에서 실패 횟수·처리 지연·PENDING 적체량 지표 추가

### 6.4 실제 FDS 미구현

현재 후속 서비스는 commit된 거래와 이벤트의 일치 여부만 확인한다. Redis 집계, 규칙 평가와 FraudAlert 저장은 수행하지 않는다.

개선 방향:

- Redis Sliding Window 집계의 멱등성 설계
- 규칙별 FraudAlert UNIQUE 활용값을 이용한 중복 저장 방지
- 성공·실패 상태 전이와 재처리 선점 구현

### 6.5 새 트랜잭션의 자원 비용

`REQUIRES_NEW`는 별도 DB connection을 요구할 수 있다. 동시 처리량이 늘면 connection pool과 트랜잭션 시간이 중요해진다.

개선 방향:

- 후속 트랜잭션을 짧게 유지한다.
- pool 대기 시간과 처리 지연을 관측한다.
- 부하 테스트 결과로 HikariCP와 Consumer concurrency를 함께 조정한다.

## 7. 예상 면접 질문과 코드 기반 답변

### 질문 1. 왜 이벤트를 Settlement 트랜잭션 안에서 발행했나요?

모범 답변:

> 완료 이벤트가 특정 Settlement 처리에서 발생했다는 관계를 코드상 같은 업무 흐름에 두기 위해 트랜잭션 안에서 발행했습니다. 다만 `publishEvent()` 자체를 commit으로 간주하지 않고 Listener를 `AFTER_COMMIT`으로 등록했습니다. 그래서 Settlement가 rollback되면 Listener가 실행되지 않습니다.

후속 질문: 트랜잭션 밖에서 이벤트를 발행하면 어떻게 되나요?

> 현재 Listener는 기본 `fallbackExecution=false`이므로 실행되지 않습니다. rollback과 무관한 이벤트가 실수로 처리되는 것을 막기 위한 선택입니다.

### 질문 2. `publishEvent()`와 DB commit은 무엇이 다른가요?

모범 답변:

> `publishEvent()`는 Spring 애플리케이션 내부 이벤트 발행 호출입니다. `@TransactionalEventListener(AFTER_COMMIT)`가 있으면 활성 트랜잭션의 동기화 콜백에 Listener 실행을 등록할 뿐입니다. 실제 DB commit이 성공한 뒤에야 Listener가 실행되고, rollback이면 실행되지 않습니다.

### 질문 3. Entity 대신 별도 이벤트 record를 만든 이유는 무엇인가요?

모범 답변:

> JPA Entity를 넘기면 LAZY proxy와 영속성 컨텍스트에 Listener가 결합되고 Entity 변경이 이벤트 계약 변경으로 이어집니다. 그래서 필요한 값만 담은 불변 record를 사용했습니다. `eventVersion`도 포함해 향후 계약 변경을 명시적으로 다룰 기반을 마련했습니다.

### 질문 4. 왜 `REQUIRES_NEW`를 사용했고, 왜 별도 Bean인가요?

모범 답변:

> `AFTER_COMMIT` 시점에는 기존 Settlement 트랜잭션에 새 DB 작업을 기대하면 안 됩니다. 후속 처리를 독립 트랜잭션으로 실행하기 위해 `REQUIRES_NEW`를 사용했습니다. Spring 트랜잭션은 프록시 기반이므로 self-invocation 문제를 피하고 프록시 적용을 명확히 하려고 Listener와 후속 서비스를 별도 Bean으로 분리했습니다.

후속 질문: 지금은 읽기만 하는데도 새 트랜잭션이 필요한가요?

> commit된 결과를 영속성 컨텍스트와 분리해 실제 DB에서 다시 확인하고, 향후 후속 쓰기 경계를 같은 책임 분리 원칙으로 확장하기 위한 것입니다. 현재는 읽기만 하므로 `readOnly=true`를 사용했습니다.

### 질문 5. 후속 처리 예외를 왜 Listener에서 잡았나요?

모범 답변:

> 새 트랜잭션을 가진 서비스 밖에서 잡아 서비스 트랜잭션의 rollback 이후 업무 식별자와 함께 실패를 기록하고, 후속 실패 처리 책임을 명시했습니다. 현재 AFTER_COMMIT 이벤트는 Spring의 afterCompletion 경로에서 실행되고 그 경로도 예외를 잡기 때문에, 이 catch가 없으면 반드시 Kafka ACK가 실패한다고 설명하지는 않습니다. Consumer 전체에서 예외를 삼키지 않으므로 진짜 Settlement 실패는 계속 ACK되지 않습니다.

### 질문 6. 후속 처리 실패에도 Kafka ACK를 하는 것이 안전한가요?

모범 답변:

> 이 ACK는 계좌 이체 명령의 Settlement 성공을 의미합니다. FDS는 별도의 후속 상태로 관리할 계획이므로 FDS 실패 때문에 완료된 이체 명령을 무한 재처리하지 않습니다. 현재는 `fdsStatus=PENDING`을 남기고, 향후 보정 작업이 해당 거래를 다시 처리하게 할 예정입니다.

### 질문 7. 이 구조가 exactly-once를 보장하나요?

모범 답변:

> 아닙니다. Kafka는 at-least-once 전달을 전제로 하고 Spring 인프로세스 이벤트도 내구성이 없습니다. Settlement는 `requestId` 조회와 DB UNIQUE 제약으로 중복 잔액 변경을 막습니다. FDS도 상태 선점, 규칙별 UNIQUE와 Redis 멱등 집계를 추가해 재처리에 안전하게 만들어야 합니다.

### 질문 8. DB commit 직후 JVM이 죽으면 어떻게 되나요?

모범 답변:

> 거래는 commit됐지만 인프로세스 이벤트는 실행되지 않을 수 있습니다. ACK 전이라 Kafka가 명령을 다시 전달할 수 있지만 완료 중복 명령은 이벤트를 다시 발행하지 않으므로 그것만으로 FDS 누락을 복구할 수 없습니다. 그래서 `PENDING`, `FAILED`와 오래된 `PROCESSING` 거래를 조회하는 영속 상태 기반 보정 작업이 필요합니다.

### 질문 9. 왜 바로 Outbox 패턴을 사용하지 않았나요?

모범 답변:

> 현재 Settlement와 FDS는 같은 Spring Boot 애플리케이션 안에 있습니다. 지금 Outbox와 두 번째 Kafka 흐름을 추가하면 운영 복잡도가 학습 범위보다 크게 늘어납니다. 현재는 인프로세스 이벤트와 영속 상태 보정을 선택하고, FDS가 별도 서비스로 분리되는 시점에 Transactional Outbox를 도입하는 것이 적절하다고 판단했습니다.

### 질문 10. `saveAndFlush()`를 사용한 이유와 한계는 무엇인가요?

모범 답변:

> 이벤트에 저장된 거래 ID를 넣고 DB 제약조건 실패를 이벤트 발행 전에 드러내기 위해 flush했습니다. 하지만 flush는 commit이 아니므로 이후 트랜잭션이 rollback될 수 있습니다. 그래서 Listener 실행 여부는 `saveAndFlush()`가 아니라 `AFTER_COMMIT`에 맡겼습니다.

### 질문 11. 테스트에서 무엇을 mock하고 무엇을 실제 인프라로 검증했나요?

모범 답변:

> 이벤트 payload와 호출 순서는 Mockito 단위 테스트로 확인했습니다. commit·rollback 시점은 실제 PostgreSQL Testcontainers로 검증했고, ACK와 committed offset은 실제 Kafka Testcontainers로 확인했습니다. Kafka 실패 격리 테스트에서는 후속 서비스만 mock으로 실패시켜 메시징 경계를 의도적으로 검증했습니다.

### 질문 12. 현재 구조를 운영 수준으로 만들려면 무엇을 더 해야 하나요?

모범 답변:

> Kafka 오류를 재시도 가능·불가능으로 분류하고 Retry·DLT·AuditLog를 구성해야 합니다. 이후 Redis FDS의 멱등 집계, FDS 상태 선점과 고착 복구, 실패 지표와 알림을 추가해야 합니다. 인프로세스 이벤트 유실은 영속 상태 기반 보정으로 보완하고 서비스 분리 시 Outbox를 검토하겠습니다.

## 8. 1~2분 답변 예시

> 7단계에서는 계좌 이체가 완료된 뒤 FDS 같은 후속 처리를 안전하게 시작하는 경계를 구현했습니다. 먼저 JPA Entity 대신 `eventId`, 버전, 거래와 요청 식별자, 계좌 ID, 금액과 완료 시각만 가진 불변 `TransferCompletedEvent`를 만들었습니다. Settlement 트랜잭션 안에서 완료 거래를 `saveAndFlush()`한 뒤 이벤트를 발행하지만, Listener는 `AFTER_COMMIT`으로 등록해 DB commit이 성공한 뒤에만 실행되도록 했습니다. rollback된 거래에는 Listener가 실행되지 않습니다.
>
> commit 이후 DB 조회는 별도 `TransferPostCommitService`의 `REQUIRES_NEW`, 읽기 전용 트랜잭션에서 수행합니다. 이 서비스는 저장된 완료 거래를 다시 읽어 이벤트와 일치하는지 확인합니다. 후속 처리 예외는 트랜잭션 서비스 밖인 Listener에서 기록하고 격리합니다. 그래서 Settlement 자체가 실패하면 rollback되고 Kafka ACK도 하지 않지만, Settlement가 commit된 뒤 후속 처리만 실패하면 거래와 잔액은 유지되고 Consumer는 정상 ACK합니다.
>
> 이 경계를 Mockito 단위 테스트, 실제 PostgreSQL commit·rollback 테스트와 실제 Kafka Consumer Group offset 테스트로 나눠 검증했습니다. 최종적으로 24개 테스트 클래스, 126개 테스트가 모두 통과했습니다. 다만 Spring 인프로세스 이벤트는 내구성이 없으므로 commit 직후 JVM이 종료되면 후속 처리가 누락될 수 있습니다. 이후 단계에서는 `fdsStatus=PENDING/FAILED` 기반 보정 작업과 Kafka Retry·DLT를 추가하고, 서비스가 분리될 때 Outbox 도입을 검토할 계획입니다.

## 9. 기억해야 할 핵심 문장

- 이벤트 발행은 commit이 아니다.
- rollback된 거래에는 `AFTER_COMMIT` Listener가 실행되지 않는다.
- commit 이후 DB 작업은 종료된 기존 트랜잭션에 기대지 않는다.
- 새 트랜잭션의 예외는 트랜잭션 경계 밖에서 격리한다.
- Settlement 실패와 FDS 실패의 ACK 정책은 달라야 한다.
- Kafka at-least-once 환경에서는 멱등성이 필수다.
- 인프로세스 이벤트의 유실 가능성은 영속 상태 기반 복구로 보완한다.
