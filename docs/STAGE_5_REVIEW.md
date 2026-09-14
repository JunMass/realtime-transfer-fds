# 5단계 복습 및 면접 가이드

작성 기준: 2026-09-13, `34a5869`의 코드와 기존 검증 기록을 바탕으로 작성한 회고 문서다. 이번 작업에서는 애플리케이션·설정·테스트를 변경하거나 컴파일·테스트·컨테이너 빌드를 실행하지 않았다.

## 1. 단계의 목적과 범위

5단계는 HTTP 이체 요청을 `TransferCommand`로 발행하고, Consumer가 처리 경계의 정상 반환 후에만 ACK하도록 만드는 단계다. `202 Accepted`는 요청 접수이며 계좌 이체 완료를 뜻하지 않는다.

최초 5단계의 Consumer는 `TransferCommandHandler` 경계를 검증했고 실제 잔액 변경은 6단계 `SettlementService`에서 연결했다. 현재 파일에는 6단계 이후 안정화의 오류 처리와 7단계 후속 처리 검증도 포함되어 있다. 현재 코드를 설명하면서 이 기능을 모두 최초 5단계 결과로 소개하지 않는다. 전체 이력은 [진행 상태](PROGRESS.md), 후속 처리 경계는 [7단계 복습](STAGE_7_REVIEW.md)을 따른다.

## 2. 현재 코드에서 확인할 구현

| 책임 | 구현 근거 | 확인할 내용 |
| --- | --- | --- |
| 명령 계약 | [TransferCommand](../src/main/java/com/example/realtime/transfer/messaging/command/TransferCommand.java) | UUID 요청 ID, 출금·입금 계좌 ID, 금액만 담는 불변 record와 생성 시 검증 |
| HTTP 접수 | [TransferController](../src/main/java/com/example/realtime/transfer/controller/TransferController.java), [TransferRequestService](../src/main/java/com/example/realtime/transfer/service/TransferRequestService.java) | 요청 검증 → 명령 변환 → 발행 성공 → 202; DB 선저장 없음 |
| Producer | [TransferCommandProducer](../src/main/java/com/example/realtime/transfer/messaging/producer/TransferCommandProducer.java) | 출금 계좌 ID를 key로 발행, Future 대기, 실패 변환, interrupt 복원 |
| 메시징 설정 | [application.yml](../src/main/resources/application.yml) | `acks=all`, idempotence, 타입 헤더 비활성화, auto commit 해제, manual immediate ACK |
| Consumer | [TransferCommandConsumer](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumer.java) | Handler 정상 반환 뒤 ACK, 설정으로 기본 비활성화 |
| 이후 안정화 | [KafkaConsumerErrorConfiguration](../src/main/java/com/example/realtime/transfer/messaging/consumer/KafkaConsumerErrorConfiguration.java) | 이체 전용 factory에 임시 정지 오류 처리기 적용 |

## 3. 테스트 근거와 증거의 범위

| 테스트 | 확인하는 사실 | 이 테스트만으로 보장하지 않는 것 |
| --- | --- | --- |
| [TransferCommandTest](../src/test/java/com/example/realtime/transfer/messaging/command/TransferCommandTest.java) | record 생성 규칙과 정상 JSON 계약 | 모든 원시 JSON 입력에 대한 엄격한 타입 거부 |
| [TransferCommandProducerTest](../src/test/java/com/example/realtime/transfer/messaging/producer/TransferCommandProducerTest.java) | key·호출, 실패 변환, Future timeout, interrupt 복원 | 실제 broker 장애에서 `send()`를 포함한 전체 시간 상한 |
| [TransferControllerTest](../src/test/java/com/example/realtime/transfer/controller/TransferControllerTest.java) | 202, 요청 검증과 발행 실패 503 | 실제 Kafka 발행과 이체 완료 |
| [TransferCommandProducerIntegrationTest](../src/test/java/com/example/realtime/transfer/messaging/producer/TransferCommandProducerIntegrationTest.java) | 실제 레코드의 topic·key·네 필드 JSON·타입 헤더 부재 | 장애 복구와 운영 고가용성 |
| [TransferCommandConsumerTest](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerTest.java) | Handler → ACK 순서, Handler 실패 시 ACK 미호출 | 실제 DB·broker의 commit 결과 |
| [현재 Consumer 통합 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerIntegrationTest.java) | 실제 Kafka·PostgreSQL 반영과 group committed offset; 현재는 7단계 후속 서비스 mock 실패도 포함 | DB commit 직후 프로세스를 중단하고 같은 레코드를 재전달하는 전체 장애 흐름 |
| [Consumer 실패 통합 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerFailureIntegrationTest.java) | 이후 안정화에서 추가한 업무 처리 실패·잘못된 JSON의 Consumer 정지와 offset 미커밋 | 정식 Retry·DLT와 자동 복구 |

[진행 상태](PROGRESS.md)에는 2026-08-19의 Producer 실제 발행 검증과 5단계 Consumer 단위·통합 테스트 및 전체 81개 테스트 성공 기록이 있다. 이는 당시 코드의 결과다. 현재 코드에 대한 가장 최근 전체 실행 기록은 2026-09-09의 126개 테스트 통과이며, 이번 문서 작성에서 재실행한 결과가 아니다.

## 4. 예상 면접 질문과 코드 기반 답변

### 질문 1. 왜 이체 API에서 바로 DB 트랜잭션을 처리하지 않고 Kafka를 사용했나요?

모범 답변:

> 요청 접수와 실제 처리를 분리하고, 큐를 통한 부하 흡수와 장애 후 재전달·멱등성을 학습하려고 선택했습니다. API는 명령을 발행하고 실제 잔액 변경은 Consumer 뒤의 Settlement가 담당합니다. 대신 완료 지연, 결과 조회와 실패 추적, broker 운영이 필요해집니다. Kafka를 사용했다는 이유만으로 동기 처리보다 빠르다고 주장하지 않습니다.

꼬리질문: 트래픽이 작아도 Kafka가 필요한가요?

> 작은 서비스라면 동기 DB 처리로도 충분할 수 있습니다. 이 프로젝트의 선택 이유는 비동기 경계 학습이며, 성능 우위는 향후 동일 조건의 측정으로 판단해야 합니다. 선택 근거는 [설계 결정](DECISIONS.md)에 기록했습니다.

### 질문 2. `202 Accepted`를 받았으면 출금이 완료된 것인가요?

모범 답변:

> 아닙니다. 현재 API는 Kafka 발행 성공을 확인한 뒤 202와 requestId를 반환합니다. 계좌 존재 여부와 잔액은 이 시점에 조회하지 않고, AccountTransfer도 아직 없을 수 있습니다. 특히 로컬·운영 Consumer는 기본 비활성화여서 접수 후 로컬에서 이체가 진행되지 않습니다.

꼬리질문: 접수 직후 조회했는데 거래 행이 없다면 실패인가요?

> 처리 전인지 실패인지 행 부재만으로 구분할 수 없습니다. 실패 기록의 저장 근거는 8단계, 결과 조회 계약은 10단계에서 정할 예정입니다. [현재 API 계약](API_SPEC.md)에 이 한계를 명시했습니다.

### 질문 3. API에서 AccountTransfer를 먼저 저장하지 않는 이유는 무엇인가요?

모범 답변:

> DB 저장과 Kafka 발행을 각각 실행하면 한쪽만 성공하는 dual-write 문제가 생깁니다. 현재 TransferRequestService는 DB 트랜잭션 없이 명령 발행만 하고, 거래 저장은 잔액 변경과 같은 Settlement 트랜잭션에서 수행합니다. 따라서 접수 상태를 DB에 즉시 조회할 수 없다는 비용을 받아들였습니다.

꼬리질문: Outbox를 도입하면 클라이언트의 모든 불확실성이 없어지나요?

> Outbox는 DB 기록과 메시지 발행의 일관성을 위한 대안입니다. 서버가 처리한 응답을 클라이언트가 받지 못하는 문제까지 없애지는 않으므로 requestId 기반 재시도는 여전히 필요합니다.

### 질문 4. Kafka key를 requestId가 아닌 출금 계좌 ID로 정한 이유는 무엇인가요?

모범 답변:

> 같은 출금 계좌의 명령을 같은 partition으로 모으기 위해 `sourceAccountId.toString()`을 사용했습니다. 고정된 partition 구성에서 해당 계좌 명령의 partition 내 처리 순서를 활용할 수 있습니다. 다만 서로 다른 출금 계좌에서 같은 입금 계좌로 보내는 경우까지 직렬화하지 못하므로 두 계좌의 정합성은 DB 잠금으로 보호합니다.

꼬리질문: partition을 늘리거나 한 계좌에 요청이 집중되면요?

> partition 수 변경 시 기존 key의 배치가 달라질 수 있고, 집중 계좌는 한 partition과 DB row의 병목이 될 수 있습니다. 전역 순서나 무제한 확장성을 보장하는 선택은 아닙니다.

### 질문 5. `acks=all`과 Producer idempotence만 있으면 중복 이체가 없어지나요?

모범 답변:

> 아닙니다. 두 설정은 Producer가 broker에 발행하는 경계의 신뢰성을 위한 것입니다. 클라이언트가 같은 업무를 다시 발행하거나 DB commit 후 ACK 전에 Consumer가 중단되어 재전달되는 문제는 별개입니다. 잔액 중복 변경은 6단계의 requestId 조회와 DB UNIQUE 제약으로 방어합니다.

꼬리질문: 현재 구성을 Kafka exactly-once라고 설명해도 되나요?

> 안 됩니다. PostgreSQL commit과 Kafka offset commit을 하나의 원자적 트랜잭션으로 묶지 않았습니다. at-least-once 전달을 전제로 업무 멱등성을 구현했다고 설명합니다. 단일 broker 환경의 고가용성도 보장하지 않습니다.

### 질문 6. 메시지에 Entity 대신 record를 쓰고 Java 타입 헤더를 끈 이유는 무엇인가요?

모범 답변:

> 메시지에는 requestId, 두 계좌 ID와 금액 네 필드만 필요합니다. Entity를 보내면 영속성 구조와 불필요한 정보가 메시지 계약에 섞입니다. Producer의 타입 헤더를 끄고 Consumer가 TransferCommand를 기본 타입으로 선택하게 해 Java 클래스 경로 헤더에 기대지 않도록 했습니다.

꼬리질문: 타입 헤더를 끄면 언어 중립적인 계약 관리가 완성되나요?

> 클래스 경로 의존 하나를 줄인 것입니다. 현재 Consumer 설정에는 기본 Java 타입이 있고, 스키마 버전·호환성 정책은 별도입니다. 실제 발행 테스트는 문자열 Consumer로 JSON과 헤더를 확인해 Producer와 동일한 역직렬화 설정을 공유하는 검증을 피합니다.

### 질문 7. DTO와 TransferCommand가 모두 검증하는데 잘못된 입력을 전부 막나요?

모범 답변:

> DTO는 HTTP 경계를, TransferCommand 생성자는 Kafka 역직렬화와 내부 생성을 포함한 메시지 경계를 보호합니다. 그러나 생성자에 도착하기 전에 값이 변환될 수 있습니다. 2026-09-11 리뷰에서 기본 Jackson 변환이 `targetAccountId: 2.9`를 Long 2로 절삭할 수 있다는 보완 항목을 확인했습니다. 현재는 수정하거나 런타임 재현하지 않았습니다.

꼬리질문: 어떤 테스트가 더 필요한가요?

> Java의 `2L`을 넣는 생성자 테스트만으로는 부족합니다. 원시 JSON의 소수 ID를 HTTP와 실제 Kafka 역직렬화 경계에 각각 넣어 거부되는지 확인해야 합니다. 근거와 미해결 상태는 [후속 리뷰](PROGRESS.md)에 있습니다.

### 질문 8. 발행 timeout이 5초면 API가 반드시 5초 안에 반환하나요?

모범 답변:

> 현재 구현으로는 그렇게 보장하지 않습니다. 설정값 5초는 `kafkaTemplate.send(...)`가 반환한 Future의 `get()`에만 적용됩니다. 그 앞의 `send()`가 metadata나 buffer를 기다릴 수 있고, 현재 `max.block.ms`를 따로 지정하지 않았습니다. 기본 60초 한도가 적용될 수 있어 전체 호출 시간 정책은 보완 대상입니다.

꼬리질문: 기존 timeout 단위 테스트는 무엇을 검증했나요?

> mock의 send가 즉시 미완료 Future를 반환하게 하여 Future 대기 시간 초과와 예외 변환만 확인했습니다. broker 미접속 상태에서 전체 호출 시간을 재고, send 대기와 ACK 대기의 합산 정책을 검증해야 합니다. [후속 리뷰와 공식 설정 근거](PROGRESS.md)에 기록돼 있습니다.

### 질문 9. Kafka 발행에 실패해 503을 받았을 때 클라이언트는 어떻게 재시도해야 하나요?

모범 답변:

> 같은 requestId를 유지해야 합니다. 대기 시간 초과는 최종적으로 broker에 저장되지 않았다는 확정 판정이 아니어서 메시지가 뒤늦게 저장될 수 있습니다. 새 requestId로 보내면 다른 업무로 인식되어 두 번 이체할 수 있습니다. Producer는 발행 예외를 KafkaPublishException으로 변환하고 API는 내부 정보 없는 503을 반환합니다.

꼬리질문: `InterruptedException`에서 interrupt 상태를 복원한 이유는 무엇인가요?

> 스레드 중단 요청을 상위 실행 경계가 확인할 수 있도록 `Thread.currentThread().interrupt()`를 호출합니다. 예외를 업무 오류로 바꾸는 과정에서 중단 신호를 잃지 않으려는 것입니다. 이 동작은 Producer 단위 테스트가 확인합니다.

### 질문 10. Consumer는 언제 ACK하며, auto commit을 왜 껐나요?

모범 답변:

> Consumer는 `handler.handle(command)` 다음 줄에서 acknowledge합니다. 자동 offset commit에 의존하지 않고 실제 업무 처리의 정상 반환을 ACK 조건으로 두기 위해 auto commit을 끄고 manual immediate 모드를 사용했습니다. 현재 Settlement는 Spring 트랜잭션 프록시를 통해 호출되므로 DB commit과 동기 후속 콜백 뒤에 Consumer로 돌아옵니다.

꼬리질문: Handler가 정상 반환한 것과 Listener가 정상 반환한 것은 같은 시점인가요?

> 아닙니다. 현재 순서는 DB commit → 7단계 동기 후속 처리 → Handler 정상 반환 → Listener 내부 ACK → Listener 정상 반환입니다. 단위 테스트는 호출 순서를, 통합 테스트는 broker의 committed offset을 별도로 확인합니다.

### 질문 11. 처리 실패나 역직렬화 실패 시에는 어떻게 되나요?

모범 답변:

> Consumer는 Handler 예외를 삼키지 않아 ACK에 도달하지 않습니다. 6단계 이후 안정화에서는 ErrorHandlingDeserializer와 이체 전용 CommonContainerStoppingErrorHandler를 추가해 처리 또는 잘못된 JSON 실패 시 container를 정지하고 해당 offset을 넘기지 않도록 했습니다. 이는 현재의 임시 정책이며 정식 Retry·DLT 구현이 아닙니다.

꼬리질문: 왜 Consumer 기본값이 아직 false인가요?

> 실패 명령에 대한 제한 재시도·DLT·기록과 운영 복구 절차가 없기 때문입니다. 테스트에서만 명시적으로 활성화합니다. 임시 정지 상태는 현재 readiness에도 반영되지 않으므로 단순히 활성화하는 것으로 운영 준비가 끝나지 않습니다.

### 질문 12. DB commit 후 ACK 전에 종료되는 장애를 검증했나요?

모범 답변:

> 현재는 실제 Kafka 처리 후 DB 결과·committed offset을 확인하는 테스트와 Settlement에 같은 명령을 직접 중복 호출하는 테스트가 있습니다. DB commit 직후 ACK 전 중단을 강제로 만들고, 같은 Kafka 레코드를 재전달해 잔액이 한 번만 바뀌는 흐름까지 연결한 검증은 보강 대상입니다. 서로 다른 테스트의 결과를 전체 장애 재현 완료로 합쳐 말하지 않습니다.

꼬리질문: 다음 테스트에서 어떤 결과를 함께 확인하겠습니까?

> 첫 처리 DB commit과 offset 미커밋을 먼저 관측하고 재시작·재전달 이후 거래 한 건, 잔액 한 번 변경, 최종 offset 진행을 함께 확인하겠습니다. 이는 아직 실행 결과가 아닌 후속 검증 계획입니다.

## 5. 대안과 비용

| 선택 | 대안 | 선택 이유와 남는 비용 |
| --- | --- | --- |
| Kafka 비동기 접수 | HTTP 안에서 동기 DB 처리 | 접수·처리 분리와 재전달 학습; 결과 조회·운영 복잡성 증가 |
| API에서 DB 선저장 없음 | 접수 DB 저장 + Outbox | dual-write를 현재 경로에서 피함; 접수 직후 조회 근거 부재 |
| 출금 계좌 key | requestId key | 같은 출금 계좌 partition 집약; 입금 충돌·집중 계좌 병목은 별도 |
| Handler 정상 반환 뒤 manual ACK | 자동 offset commit | 업무 처리와 ACK 관계 명시; DB와 Kafka 사이 장애 구간은 남음 |
| 오류 시 임시 Consumer 정지 | 제한 재시도 + DLT | 실패 메시지의 조용한 건너뛰기 방지; 수동 복구 필요, 가용성 저하 |

## 6. 미해결 항목과 다시 확인할 방법

- 소수 계좌 ID 거부와 Producer 전체 대기 시간 정책은 2026-09-11 정적 리뷰의 미수정 항목이다.
- DB commit 이후 ACK 이전 중단·재전달 검증은 추가해야 한다. 7단계 후속 서비스 mock 실패 테스트가 이 시나리오를 대신하지 않는다.
- 로컬·운영 topic 사전 프로비저닝, Consumer 활성화, Retry·DLT·감사 기록은 8단계에서 다룬다. 아직 자동 복구 기능이 없다.
- Testcontainers Kafka는 Confluent Platform 7.6.1, Compose는 Apache Kafka 3.9.0 KRaft를 사용한다. 현재 테스트가 배포 이미지의 완전한 동일성이나 다중 broker 장애 복구를 검증한 것은 아니다.

다른 PC에서 관련 기존 테스트를 다시 확인하려면 JDK 21을 준비한다. 아래 두 번째 명령은 Docker Engine과 Testcontainers PostgreSQL·Kafka도 필요하다. 아래는 재현 명령 안내이며 이번 문서 작업에서 실행하지 않았다.

```powershell
.\gradlew.bat test --tests com.example.realtime.transfer.messaging.command.TransferCommandTest --tests com.example.realtime.transfer.messaging.producer.TransferCommandProducerTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerTest --tests com.example.realtime.transfer.controller.TransferControllerTest
.\gradlew.bat test --tests com.example.realtime.transfer.messaging.producer.TransferCommandProducerIntegrationTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerFailureIntegrationTest
```

기존 테스트가 통과해도 위 미해결 항목의 재현·수정까지 완료되는 것은 아니다. 관련 회귀 테스트를 추가한 뒤 실제 결과를 [진행 상태](PROGRESS.md)에 기록해야 한다.

## 7. 1~2분 설명 예시

> 5단계에서는 HTTP 이체 요청을 Kafka 명령으로 접수하고 Consumer가 처리 성공 뒤에만 ACK하는 경계를 만들었습니다. API는 계좌를 조회하거나 거래 행을 먼저 저장하지 않고 네 필드의 불변 TransferCommand를 발행합니다. DB 저장과 Kafka 발행의 dual-write를 피하는 대신, 202는 이체 완료가 아니라 접수라는 계약을 명확히 했습니다.
>
> 출금 계좌 ID를 key로 사용하고 Producer에는 acks=all과 idempotence를 적용했습니다. 하지만 이는 업무 중복까지 해결하지 않아, 6단계에서 requestId와 DB UNIQUE 제약으로 잔액 중복 변경을 방어했습니다. Consumer는 auto commit을 끄고 Handler가 정상 반환한 뒤 ACK합니다. 실제 발행 테스트에서는 문자열 Consumer로 key·JSON·타입 헤더를 검사하고, 현재 통합 테스트에서는 PostgreSQL 결과와 Kafka group offset을 함께 확인합니다.
>
> 한계도 있습니다. 현재 5초 timeout은 Future 대기만 제한하므로 전체 발행 시간은 보완해야 합니다. 소수 계좌 ID의 엄격한 역직렬화와 DB commit 이후 ACK 이전 중단·재전달 검증도 남아 있습니다. 이후 안정화에서 오류 시 Consumer를 정지하는 임시 정책을 추가했지만 Retry·DLT는 아직 없어서 로컬·운영 Consumer는 비활성화 상태입니다. 따라서 exactly-once나 운영 자동 복구까지 완성했다고 설명하지 않습니다.
