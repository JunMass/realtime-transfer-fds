# 6단계 복습 및 면접 가이드

작성 기준: 2026-09-13, `34a5869`의 코드와 기존 검증 기록을 바탕으로 작성한 회고 문서다. 이번 작업에서는 애플리케이션·설정·테스트를 변경하거나 컴파일·테스트·컨테이너 빌드를 실행하지 않았다.

## 1. 단계의 목적과 범위

6단계는 하나의 이체가 출금·입금·거래 저장을 원자적으로 반영하고, 동시 명령과 재전달에도 잔액이 잘못 바뀌지 않도록 만드는 단계다. Kafka Consumer의 `TransferCommandHandler`를 실제 `SettlementService`로 연결했다.

6단계 최초 완료 뒤 안정화에서 트랜잭션 timeout, 동일 requestId 경쟁·실제 row lock 관측 테스트와 임시 Kafka 오류 처리를 보강했다. 현재 Settlement에 있는 완료 이벤트 발행과 commit 이후 후속 서비스는 7단계에서 추가된 기능이다. 이 문서는 현재 코드의 안전성을 설명하되 이 작업 시점을 구분한다. 단계 이력은 [진행 상태](PROGRESS.md), 이벤트 경계는 [7단계 복습](STAGE_7_REVIEW.md)을 따른다.

## 2. 현재 코드에서 확인할 구현

| 책임 | 구현 근거 | 확인할 내용 |
| --- | --- | --- |
| 잔액 규칙 | [Account](../src/main/java/com/example/realtime/account/domain/Account.java), [MoneyValidator](../src/main/java/com/example/realtime/common/domain/MoneyValidator.java) | 양수 이체액, 잔액 부족, 정밀도, 입금 결과 검증 후 상태 대입 |
| 상태 전이 | [AccountTransfer](../src/main/java/com/example/realtime/transfer/domain/AccountTransfer.java) | REQUESTED → COMPLETED만 허용, 완료 시각 기록, FDS PENDING 유지 |
| 트랜잭션 | [SettlementService](../src/main/java/com/example/realtime/transfer/service/SettlementService.java) | requestId 확인 → ID 오름차순 잠금 → 재확인 → 잔액 변경 → 완료 거래 저장 |
| 동시성 잠금 | [AccountRepository](../src/main/java/com/example/realtime/account/repository/AccountRepository.java) | 활성 트랜잭션에서 `PESSIMISTIC_WRITE` 조회 |
| 최종 중복 방어 | [V1 스키마](../src/main/resources/db/migration/V1__create_initial_schema.sql), [AccountTransferRepository](../src/main/java/com/example/realtime/transfer/repository/AccountTransferRepository.java) | requestId 조회와 `uk_account_transfer_request_id` UNIQUE |
| timeout | [application.yml](../src/main/resources/application.yml) | 이후 안정화에서 추가한 Settlement 트랜잭션 기본값 10초 |
| Kafka 연결 | [TransferCommandConsumer](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumer.java) | Settlement 프록시 정상 반환 뒤 ACK |

## 3. 테스트 근거와 증거의 범위

| 테스트 | 확인하는 사실 | 이 테스트만으로 보장하지 않는 것 |
| --- | --- | --- |
| [AccountTest](../src/test/java/com/example/realtime/account/domain/AccountTest.java), [AccountTransferTest](../src/test/java/com/example/realtime/transfer/domain/AccountTransferTest.java) | 도메인 입력·잔액·상태 전이와 실패 시 객체 상태 유지 | 실제 DB rollback과 동시성 |
| [SettlementServiceTest](../src/test/java/com/example/realtime/transfer/service/SettlementServiceTest.java) | 두 방향의 잠금 순서, 중복·payload 충돌·실패 분기; 현재는 7단계 이벤트도 확인 | 실제 트랜잭션 프록시와 DB 제약 경쟁 |
| [SettlementIntegrationTest](../src/test/java/com/example/realtime/transfer/service/SettlementIntegrationTest.java) | 실제 PostgreSQL에서 잔액 부족·출금 후 입금 실패 rollback; 현재는 7단계 이벤트 경계도 포함 | 임의 외부 장애와 모든 commit 실패 |
| [SettlementConcurrencyIntegrationTest](../src/test/java/com/example/realtime/transfer/service/SettlementConcurrencyIntegrationTest.java) | 같은 출금 계좌·반대 방향 동시 이체, 동일 명령 한 번 반영, UNIQUE 패자 rollback, 실제 row lock 대기 관측 | 모든 부하·트랜잭션 조합의 무교착·성능 보장 |
| [SettlementTimeoutIntegrationTest](../src/test/java/com/example/realtime/transfer/service/SettlementTimeoutIntegrationTest.java) | 설정 1초에서 잠금 대기 실패 SQLState 57014와 잔액·거래 rollback | 모든 애플리케이션 작업의 엄격한 1초 반환 |
| [현재 Consumer 통합 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerIntegrationTest.java) | 실제 Kafka 명령 → DB 이체 반영 → group committed offset 확인; 7단계 후속 mock 실패 포함 | DB commit 직후 ACK 전 프로세스 중단과 동일 레코드 재전달의 전체 흐름 |

[진행 상태](PROGRESS.md)에는 2026-08-20에 같은 출금 계좌·반대 방향 동시 이체 테스트 2개와 전체 107개 테스트 성공이 기록돼 있다. 이후 안정화의 핵심 통합 검증과 전체 117개 성공은 2026-08-26 기록이다. 현재 코드의 최신 전체 실행 기록은 2026-09-09의 126개 통과이며, 이 문서를 작성하며 다시 실행한 결과가 아니다.

## 4. 예상 면접 질문과 코드 기반 답변

### 질문 1. 출금과 입금의 원자성을 어디에서 보장하나요?

모범 답변:

> 두 계좌와 거래 기록이 같은 PostgreSQL에 있으므로 SettlementService.handle 전체를 하나의 쓰기 트랜잭션으로 처리합니다. 잠근 계좌에서 출금과 입금을 수행하고 완료 거래를 저장합니다. 중간에 런타임 예외가 밖으로 전파되면 잔액 변경과 거래 저장이 함께 rollback됩니다. 출금·입금을 별도 트랜잭션으로 나누지 않았습니다.

꼬리질문: 두 계좌가 서로 다른 DB에 있다면 그대로 적용할 수 있나요?

> 현재 로컬 DB 트랜잭션만으로는 두 DB의 원자성을 보장할 수 없습니다. 보상·상태 추적 등 별도의 분산 업무 설계가 필요하며 이 프로젝트가 그 문제까지 해결했다고 설명하지 않습니다.

### 질문 2. 왜 Service에서 잔액을 계산하지 않고 Account 메서드를 호출하나요?

모범 답변:

> 잔액 변경의 진입점을 withdraw와 deposit으로 제한해 양수 금액, 정밀도와 잔액 부족 규칙을 도메인 안에 모았습니다. 특히 deposit은 더한 결과를 검증한 다음 필드에 대입합니다. 최대 금액을 초과하면 예외가 나더라도 해당 Account 객체의 잔액은 바뀌지 않습니다.

꼬리질문: deposit 객체 상태가 유지되면 앞서 실행한 withdraw도 복구되나요?

> 객체 하나의 검증만으로 다른 계좌 출금까지 취소되지는 않습니다. 두 계좌를 감싼 Settlement 트랜잭션의 rollback이 필요합니다. 실제 PostgreSQL 통합 테스트는 출금 뒤 입금 범위 초과를 만들어 두 계좌가 모두 원래 잔액인지 재조회합니다.

### 질문 3. 비관적 잠금을 선택한 이유는 무엇인가요?

모범 답변:

> 같은 계좌 잔액을 동시에 읽어 각각 변경하면 한쪽 변경이 사라질 수 있습니다. AccountRepository의 findByIdForUpdate에 PESSIMISTIC_WRITE를 적용해 이체 트랜잭션들이 해당 row를 차례로 변경하도록 했습니다. 잔액이 같은 DB에 있으므로 별도 Redis 락의 획득·해제·만료와 DB commit을 함께 조율하는 비용을 추가하지 않았습니다.

꼬리질문: 낙관적 잠금은 왜 사용하지 않았나요?

> 버전 충돌을 감지하고 재시도하는 대안입니다. 충돌이 적다면 유리할 수 있지만 집중 계좌에서는 재시도가 늘 수 있습니다. 현재는 잠금 순서와 대기·rollback을 명시적으로 학습하는 비관적 방식을 선택했으며 성능 비교 결과는 아직 없습니다.

### 질문 4. 두 계좌를 왜 항상 ID 오름차순으로 잠그나요?

모범 답변:

> A→B와 B→A 이체가 각자 출금 계좌부터 잠그면 서로가 가진 잠금을 기다리는 순환이 생길 수 있습니다. Math.min과 Math.max로 작은 ID부터 잠근 뒤 실제 출금·입금 역할을 다시 매핑합니다. 두 방향 모두 잠금 순서를 통일해 이 경로의 교착 가능성을 줄입니다.

꼬리질문: 이 규칙이면 시스템 전체의 deadlock이 불가능한가요?

> 아닙니다. 다른 코드가 다른 순서로 자원을 잠그거나 추가 제약·다른 자원 경쟁이 생길 수 있습니다. 현재 단위 테스트는 순서를 확인하고 PostgreSQL 테스트는 반대 방향 이체가 제한 시간 내 완료되는 해당 시나리오를 검증합니다.

### 질문 5. 출금 계좌를 Kafka key로 쓰는데 DB 잠금도 필요한가요?

모범 답변:

> 필요합니다. 다른 출금 계좌의 명령은 서로 다른 partition에서 처리되면서 같은 입금 계좌를 변경할 수 있습니다. 또 Settlement를 호출하는 모든 경로가 Kafka의 같은 partition 순서를 거친다고 가정할 수도 없습니다. key는 메시지 배치 기준이고, DB 잠금은 실제 두 계좌 잔액의 정합성 경계입니다.

꼬리질문: Consumer 수를 늘리면 처리량도 계속 늘어나나요?

> partition 수와 계좌 충돌, DB 연결·잠금 대기가 한계가 됩니다. 특히 한 계좌에 집중된 요청은 직렬화되어야 합니다. 현재 동시성 테스트는 잔액 보존 검증이며 처리량 벤치마크가 아닙니다.

### 질문 6. requestId만 같으면 무조건 성공 중복으로 반환하나요?

모범 답변:

> 아닙니다. 기존 거래의 출금 계좌·입금 계좌·금액이 모두 같고 상태가 COMPLETED일 때만 변경 없이 정상 반환합니다. payload가 다르면 TransferRequestConflictException, 같은 payload라도 미완료 상태면 InvalidTransferStateException을 던집니다. 다른 업무가 같은 식별자를 재사용하는 실수를 성공으로 숨기지 않습니다.

꼬리질문: 금액 비교에 equals 대신 compareTo를 쓴 이유는 무엇인가요?

> 1000.0과 1000.00처럼 scale이 달라도 금액이 같으면 같은 payload로 판단하려고 `compareTo(...) == 0`을 사용했습니다. 금액의 허용 범위는 별도 MoneyValidator로 검증합니다.

### 질문 7. requestId를 잠금 전후로 두 번 조회하는 이유는 무엇인가요?

모범 답변:

> 첫 조회는 이미 완료된 중복을 계좌 잠금 없이 빠르게 반환하기 위한 것입니다. 두 동시 요청이 모두 없다고 읽은 뒤 하나가 계좌 잠금을 기다릴 수 있어, 잠금을 획득한 다음 다시 조회해 대기 중 다른 트랜잭션이 완료한 거래를 확인합니다. 이 재확인이 없으면 불필요한 잔액 변경과 UNIQUE 실패까지 진행할 수 있습니다.

꼬리질문: 두 번 조회하면 DB UNIQUE 제약은 없어도 되나요?

> 안 됩니다. 계좌가 겹치지 않는 명령들이 같은 requestId로 경쟁하면 계좌 잠금으로 직렬화되지 않습니다. 최종 중복 방어는 account_transfer의 requestId UNIQUE가 담당합니다.

### 질문 8. 서로 다른 계좌 쌍이 같은 requestId로 경쟁하면 어떻게 되나요?

모범 답변:

> 각각 계좌를 잠그고 잔액을 변경할 수 있지만 거래 INSERT의 UNIQUE 제약에서는 하나만 성공합니다. 패자의 제약 위반이 트랜잭션 밖으로 전파되어 그 계좌들의 잔액 변경도 rollback됩니다. 현재는 이 DB 제약 경쟁의 패자를 모두 사전 조회의 업무 충돌 예외로 바꾸는 구현은 하지 않았습니다.

꼬리질문: 테스트에서 정말 UNIQUE 경로에 도달했는지 어떻게 확인했나요?

> 이후 안정화 테스트는 account_transfer에 SHARE 테이블 잠금을 걸어 두 Settlement가 INSERT에서 대기하도록 만들고 PostgreSQL의 차단 관계로 두 건 도달을 확인합니다. 잠금을 풀면 하나가 SQLState 23505와 해당 제약 이름으로 실패하며, 거래 한 건과 패자 잔액 원복을 확인합니다.

### 질문 9. Account에 save를 호출하지 않고 AccountTransfer에는 saveAndFlush를 호출하는 이유는 무엇인가요?

모범 답변:

> 잠금 조회로 가져온 Account는 영속 객체라 트랜잭션의 변경 감지로 잔액을 반영합니다. 새 AccountTransfer는 저장이 필요합니다. 현재는 완료 거래를 saveAndFlush해 제약 위반을 드러내고, 7단계에서는 저장된 거래 ID를 포함한 이벤트를 뒤이어 발행합니다. flush 자체는 commit이 아닙니다.

꼬리질문: complete를 두 번 호출해도 멱등하게 만들면 안 되나요?

> 현재 Entity는 REQUESTED → COMPLETED 전이만 허용하고 반복 완료를 거절합니다. Kafka 재전달 멱등성은 Service가 기존 완료 거래를 조회해 Entity를 다시 변경하지 않는 방식으로 처리합니다. 상태 전이 규칙과 명령 중복 처리를 분리한 것입니다.

### 질문 10. Settlement 실패 이력을 같은 트랜잭션에 저장하지 않는 이유는 무엇인가요?

모범 답변:

> 출금·입금이 rollback되면 같은 트랜잭션의 실패 거래나 AuditLog 저장도 함께 취소됩니다. 반대로 예외를 잡고 정상 반환하면 부분 변경이 commit되거나 Consumer가 실패 명령에 ACK할 수 있습니다. 현재는 실패를 밖으로 전파하고, 실패 기록·Retry·DLT 경계는 8단계에서 함께 정하기로 했습니다.

꼬리질문: AccountTransfer.status에 FAILED가 있는데 실패 거래를 조회할 수 없나요?

> enum과 컬럼이 있다고 해당 처리 흐름이 구현된 것은 아닙니다. 현재 신규 Settlement 실패는 거래 저장도 rollback됩니다. 그래서 DB 행이 없다는 이유만으로 접수 전·처리 대기·실패를 구분할 수 없고, 조회 계약은 아직 미완성입니다.

### 질문 11. 잠금 대기와 트랜잭션 timeout은 어떻게 검증했나요?

모범 답변:

> 이후 안정화에서 트랜잭션 timeout을 설정화해 기본 10초로 두었습니다. row lock 테스트는 다른 트랜잭션이 계좌를 잠근 동안 pg_blocking_pids로 Settlement가 실제 대기 중인지 관측합니다. timeout 테스트는 설정을 1초로 낮추고 잠금을 유지해 SQLState 57014 실패와 잔액·거래 rollback을 확인합니다.

꼬리질문: @Transactional timeout이 메서드를 정확히 10초에 중단하나요?

> 메서드의 모든 Java 작업을 강제로 중단하는 타이머라고 설명하지 않습니다. 현재 증거는 PostgreSQL 잠금 대기 경로에서 timeout이 적용된 결과입니다. DB 연결·쿼리·Kafka poll 간격·후속 처리 시간을 함께 관측해 운영값을 정하는 작업은 남아 있습니다.

### 질문 12. 이 구현이 장애 상황에서도 정확히 한 번의 처리를 보장하나요?

모범 답변:

> Kafka 전달 자체를 exactly-once로 만들지는 않았습니다. DB commit을 먼저 하고 Consumer가 ACK하기 때문에 그 사이 장애가 나면 같은 명령이 재전달될 수 있습니다. Settlement는 requestId 조회·잠금·UNIQUE로 잔액 중복 변경을 방어합니다. 동일 명령 직접 동시 호출은 검증했지만 DB commit 직후 ACK 전 중단과 실제 Kafka 재전달을 연결한 테스트는 보강 대상입니다.

꼬리질문: 현재 7단계 후속 처리 실패 테스트가 그 공백을 메우지 않나요?

> 그 테스트는 후속 서비스를 mock으로 실패시킨 상태에서 DB와 offset이 유지되는 결과를 확인합니다. 프로세스 중단·재전달 실험은 아닙니다. 또 AFTER_COMMIT 이벤트의 afterCompletion 경로는 Spring도 예외를 잡으므로 Listener catch가 없으면 반드시 ACK가 실패한다고 추론하지 않습니다. 정확한 경계는 [7단계 복습](STAGE_7_REVIEW.md)과 [설계 결정](DECISIONS.md)을 따릅니다.

## 5. 대안과 비용

| 선택 | 대안 | 선택 이유와 남는 비용 |
| --- | --- | --- |
| 같은 DB의 단일 트랜잭션 | 계좌별 독립 트랜잭션·보상 흐름 | 출금·입금·거래의 원자성이 단순함; 다른 DB로 확장 시 재설계 필요 |
| 비관적 쓰기 잠금 | 낙관적 버전 검증과 재시도 | 계좌 변경 직렬화가 명확함; 충돌 시 대기와 연결 점유 발생 |
| 계좌 ID 오름차순 잠금 | 출금 계좌부터 잠금 | 반대 방향의 순환 대기 방지; 다른 경로도 같은 순서 준수 필요 |
| 조회 + 잠금 후 재조회 + UNIQUE | 사전 조회만 또는 UNIQUE만 | 빠른 중복 반환과 동시성 최종 방어; 쿼리·분기 비용 증가 |
| 실패 전파 후 전체 rollback | 트랜잭션 안에서 예외를 잡고 정상 반환 | 부분 이체·실패 ACK 방지; 영속 실패 기록은 별도 경계 필요 |

## 6. 미해결 항목과 다시 확인할 방법

- DB commit 이후 ACK 이전 중단과 실제 Kafka 재전달을 연결한 검증이 필요하다. 기존 직접 중복 호출·정상 offset 테스트와 구분한다.
- 5단계 입력 경계의 소수 Long 절삭과 Producer 전체 대기 시간은 아직 수정하지 않았다. Settlement 검증이 이전 역직렬화 과정에서 바뀐 계좌 ID를 원래 입력으로 복구할 수는 없다. [5단계 복습](STAGE_5_REVIEW.md)과 [후속 리뷰](PROGRESS.md)를 참고한다.
- timeout과 잠금 테스트 통과는 처리량·지연 SLA·모든 교착 회피의 증거가 아니다. 계좌 집중 부하와 connection pool, Consumer concurrency를 함께 측정해야 한다.
- 로컬·운영 Consumer는 기본 비활성화이고, 명시 활성화 시 오류 처리도 임시 정지 정책이다. Retry·DLT·영속 실패 기록·자동 복구는 8단계 이후 작업이다.
- 7단계 인프로세스 완료 이벤트에는 내구성이 없으며 완료 중복 명령은 이벤트를 다시 발행하지 않는다. FDS 누락 복구는 별도의 영속 상태 기반 보정이 필요하다.

다른 PC에서 관련 기존 테스트를 다시 확인하려면 JDK 21을 준비한다. 아래 두 번째 명령은 Docker Engine과 Testcontainers PostgreSQL·Kafka도 필요하다. 아래는 재현 명령 안내이며 이번 문서 작업에서 실행하지 않았다.

```powershell
.\gradlew.bat test --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.domain.AccountTransferTest --tests com.example.realtime.transfer.service.SettlementServiceTest
.\gradlew.bat test --tests com.example.realtime.transfer.service.SettlementIntegrationTest --tests com.example.realtime.transfer.service.SettlementConcurrencyIntegrationTest --tests com.example.realtime.transfer.service.SettlementTimeoutIntegrationTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest
```

첫 번째 명령은 도메인·분기를, 두 번째 명령은 실제 DB rollback·잠금·timeout 및 Kafka offset 결과를 확인한다. 테스트에 없는 장애를 검증한 것으로 해석하지 않고, 새 검증의 명령과 결과는 [진행 상태](PROGRESS.md)에 기록한다.

## 7. 1~2분 설명 예시

> 6단계에서는 Kafka 이체 명령을 실제 PostgreSQL 이체로 연결했습니다. SettlementService 전체를 하나의 쓰기 트랜잭션으로 두어 출금·입금·완료 거래 저장이 함께 성공하거나 함께 rollback되도록 했습니다. 잔액 규칙은 Account의 withdraw와 deposit에 두고, 입금은 계산 결과를 검증한 뒤에만 상태를 바꿉니다.
>
> 동시 이체는 두 계좌의 비관적 쓰기 잠금으로 직렬화합니다. A→B와 B→A도 같은 순서로 잠그도록 작은 계좌 ID부터 조회하고, 실제 출금·입금 역할은 그 뒤에 매핑합니다. requestId는 잠금 전후로 조회해 동일 payload의 완료 명령을 변경 없이 반환하며, 계좌가 겹치지 않는 경쟁은 DB UNIQUE 제약으로 최종 방어합니다. 제약에서 패한 트랜잭션의 잔액도 rollback됩니다.
>
> 테스트는 단위 분기 검증과 실제 PostgreSQL rollback·동시성 검증을 나눴습니다. 이후 안정화에서는 PostgreSQL 차단 관계를 관측하는 잠금 테스트, UNIQUE 경쟁과 timeout 검증을 보강했습니다. 현재 Kafka 통합 테스트도 DB 결과와 offset을 확인하지만, DB commit 직후 ACK 전 프로세스 중단과 재전달을 연결한 검증은 남아 있습니다. 따라서 전달 자체의 exactly-once를 주장하지 않고, at-least-once 환경에서 잔액 중복 변경을 방어한 범위를 설명합니다.
