# 8단계 복습 및 면접 가이드

작성일: 2026-09-24. 종료 검증 결과와 완료 여부는 [PROGRESS](PROGRESS.md) 및 [인수 현황](STAGE_8_ACCEPTANCE.md)을 기준으로 한다. 이 문서가 존재한다는 사실만으로 Consumer 운영 활성화나 모든 장애 상황의 검증 완료를 뜻하지 않는다.

최종 `clean build --offline`는 **38개 클래스·353개 테스트 통과(5분 21초), 실패/오류/건너뜀 0**이다. V3 처리권 통합 4개와 Kafka 실패 복구 18개를 포함한다. 로컬 Topic 검증은 앞선 실행 근거를 유지한다. 실제 NOWAIT 오류의 SQLState 55P03 변환과 테스트 spy 설정을 수정한 후 전체 회귀를 통과했다. 8단계 구현·인수 검증을 완료했으며 실제 환경의 Consumer는 명시적으로 활성화한다(기본 false).

## 1. 무엇을 만들었나

이체 자체의 원자성은 기존 Settlement의 PostgreSQL 트랜잭션과 계좌 잠금이 담당한다. 8단계는 그 바깥에서 Kafka 메시지의 재시도·실패 이관·재전달 복구·offset을 관리한다.

| 구성 | 역할 |
| --- | --- |
| TransferFailureClassifier / TransferRetryPolicy | 알려진 오류만 제한 재시도, 업무 실패·결과 재확인·정지·중단을 구분 |
| TransferRecordProcessor | 원본 메시지의 감사 표식 확인, 명시적 역직렬화, 최초 포함 3회/고정 1초 재시도 |
| CompletedTransferLookup | 원래 트랜잭션 종료 뒤 새 읽기 트랜잭션으로 완료 상태와 payload 확인 |
| AuditLogService / V2 | 메시지·이벤트 UNIQUE, 최종 실패는 MANDATORY로 보호 트랜잭션 참여, 확인 감사는 REQUIRES_NEW |
| TransferMessageTransactions / V3 | NOWAIT 행 잠금과 terminal 상태로 동일 메시지의 성공/실패 결정 직렬화 |
| TransferFailureRecoveryService | 실패 결정 → DLT → 발행 확인 감사의 순서와 중단 지점 복구 |
| TransferDltPublisher | 정상 명령 JSON 또는 원문 bytes, 허용 헤더만 발행하고 broker 확인 대기 |
| TransferCommandConsumer | 처리·복구 정상 반환 뒤 manual ACK |
| Initialize-KafkaTopics.ps1 | 로컬 원본/DLT의 명시적 생성과 설정 확인, 기존 불일치는 자동 변경 없이 중단 |

```text
원본 메시지 → 감사 표식 조회
  ├─ 이전 실패 표식 존재 → 업무 생략 → 이관/확인 기록만 재개
  └─ 신규 → 메시지 잠금 + Settlement 호출(각각 별도 트랜잭션)
       ├─ 성공 + COMPLETED commit → ACK
       ├─ 일시 오류 → 최대 3회
       ├─ 결과 불명 → 완료 거래 재확인 → 일치 성공 / 충돌 이관 / 불확실하면 정지
       └─ 확정 실패 → 메시지 잠금 + 실패 감사/FAILED commit → DLT broker ACK → 확인 감사 commit → 원본 ACK
```

알 수 없는 오류나 복구 중 오류는 정상 반환으로 숨기지 않는다. Consumer를 정지하고 원본 offset을 유지한다.

## 2. 핵심 개념·설계 질문과 답변

### Q1. Kafka 재전달에도 이체가 중복되지 않는 이유는?

`requestId` UNIQUE와 완료 거래의 payload 비교가 업무 멱등성의 기준이다. Settlement는 완료 거래가 같으면 잔액을 다시 변경하지 않는다. Kafka 전달 자체를 exactly-once로 바꾼 것이 아니라 at-least-once 전달에 업무 멱등성을 적용했다.

꼬리 질문: 같은 requestId로 금액을 바꾸면? 완료 거래와 다르면 충돌로 이관한다. 완료 거래가 없는 실패 메시지들 사이의 payload 변경까지 영구 예약하는 요청 원장은 아니다.

### Q2. 왜 감사 식별자는 requestId가 아닌가?

업무 성공은 requestId로 식별하지만 실패 이관은 원본 `(group, topic, partition, offset)`의 사건이다. 여기에 `eventType`을 더해 최종 실패와 DLT 확인을 각각 한 건으로 저장한다. 같은 requestId의 이전 메시지가 잔액 부족으로 실패했더라도, 입금 후 새 Kafka 메시지는 성공할 수 있다.

### Q3. 실패 이력을 원래 트랜잭션에 저장하면 안 되나?

원래 이체가 rollback되면 같은 트랜잭션의 감사도 rollback된다. Processor/복구 서비스는 `NEVER`로 바깥 트랜잭션을 금지한다. 이체 트랜잭션이 끝난 뒤 `TransferMessageTransactions.recordFailure()`가 `REQUIRES_NEW`로 새 트랜잭션을 시작하고, 감사 Bean의 `saveMessageInCurrentTransaction()`은 `MANDATORY`로 참여하여 실패 감사와 메시지 FAILED 상태를 함께 commit한다. DLT 발행 확인 감사는 별도의 `REQUIRES_NEW`로 저장한다. 무조건 예외를 잡고 정상 반환하면 부분 처리나 조기 ACK 위험이 있으므로 금지한다.

### Q4. 왜 모든 예외를 세 번 재시도하지 않았나?

잔액 부족·계좌 미존재는 같은 입력으로 즉시 반복해도 해결되지 않으며 SQL/스키마/인증 오류도 무조건 재시도할 문제가 아니다. 허용한 SQLState와 오류 경계만 재시도한다. commit 응답 불명은 실패로 단정하지 않고 완료 거래를 조회한다. 알 수 없는 상태는 정지하여 운영자가 조사하게 한다.

### Q5. 왜 retry topic이 아니라 같은 partition에서 기다리나?

초기에는 같은 partition의 앞 메시지가 처리되는 동안 뒤 메시지의 진행을 막는 정책을 단순하게 유지했다. 대신 다른 partition도 같은 Consumer 스레드에 묶이면 지연될 수 있다. 별도 retry topic은 장시간 지연 분리에 유리하지만 원래 순서를 유지하기 어려워 채택하지 않았다. DLT 이관 후 수동 재발행도 원래 순서로 돌아가는 것은 아니다.

## 3. 장애·동시성 꼬리 질문

### Q6. DLT 발행 성공 뒤 프로세스가 죽으면?

발행 확인 감사 저장 전에 죽으면 재개 시 DLT를 다시 보낼 수 있다. 두 감사 표식이 모두 저장된 뒤 ACK만 실패했다면 재전달에서 이체와 DLT를 반복하지 않고 offset 처리만 재개한다. DB와 Kafka 사이 원자적 commit이 없으므로 DLT exactly-once를 주장하지 않는다. 동일 원본 식별자로 복사본을 묶어 추적한다.

### Q7. UNIQUE 위반이면 무조건 중복 성공 아닌가?

제약 이름이 정확히 requestId UNIQUE이고 SQLState가 23505인지 구분한다. 실패 트랜잭션 종료 뒤 새 트랜잭션에서 COMPLETED와 계좌/금액을 확인한다. 같은 payload만 성공이며 다른 payload는 충돌이다. 거래 미존재·조회 실패·예상 밖 상태는 성공도 확정 실패도 아닌 정지다.

### Q8. 재시도는 요청의 전 생애에 세 번뿐인가?

아니다. 한 메시지 전달 처리 세션에서 최초 포함 세 번이다. 영속 실패 표식이 생기기 전에 재시작·재할당되면 새 세션이 시작될 수 있다. 표식 저장 후에는 업무 재실행 대신 이관만 복구한다. 오류 종류가 바뀌었다는 이유로 같은 세션의 횟수를 초기화하지 않는다.

### Q9. 이전 Consumer가 아직 실행 중인데 재할당되면?

소유권 이전은 이전 Java/DB 작업의 즉시 취소를 보장하지 않는다. 감사 UNIQUE만으로 이 경합을 막을 수 없어 V3 메시지 행 잠금을 추가했다. Settlement와 실패 결정은 같은 행을 NOWAIT로 잠그고, 각각 잔액+COMPLETED 또는 실패 감사+FAILED를 같은 트랜잭션으로 commit한다. 잠금 중첩은 STOP/no ACK이며, terminal 상태를 본 늦은 실행은 반대 결정을 하지 않는다. Kafka generation fencing이나 Java 스레드 취소가 아니라 PostgreSQL 내부 결정의 직렬화다. 실제 미완료 트랜잭션이 잠금을 가진 동안 새 Settlement/실패 결정이 거부되는 것과 rollback·늦은 실패 생략을 PostgreSQL 통합 테스트로 확인했다. 모든 Spring rebalance 경로의 결합 실험까지 수행한 것은 아니다.

### Q10. 120초 제한이면 무조건 120초 안에 끝나나?

아니다. 단조 시계로 새 시도를 시작할 여유를 확인하는 운영 목표다. 연결·트랜잭션·DLT·offset 대기는 개별 제한이 있지만 스케줄링과 후속 콜백까지 강제 중단하는 SLA는 아니다. 이미 정상 commit된 결과를 늦었다는 이유로 실패로 바꾸지도 않는다.

## 4. 테스트를 어떻게 설명할까

재현 명령은 `./gradlew.bat clean build --offline`이고 로컬 Topic은 [준비 안내](KAFKA_TOPICS.md)를 따른다. 단위 테스트는 분류·횟수·예산·오류 전파를, PostgreSQL/Kafka 통합 테스트는 잔액·거래·감사·DLT·offset을 함께 확인하도록 구성했다. 실제 실행 결과·실패 수정 이력은 PROGRESS에 기록한다.

면접에서는 근거의 수준을 구분한다.

- SQLState 주입은 실제 교착상태를 발생시킨 실험이 아니다. 실제 SQL 쓰기 rollback과 트랜잭션 ID 변경은 별도로 검증한다.
- commit 뒤 응답 유실 예외 주입은 실제 네트워크 응답 유실 실험이 아니다.
- 실제 UNIQUE 위반을 이용한 재확인과 동시성 경쟁 테스트는 서로 다른 근거다.
- broker pause 시나리오는 테스트 컨테이너에 한정하며 운영 장애 전체를 재현하지 않는다.
- commit 후 ACK 전 소유권 이전은 미완료 트랜잭션/실패 표식의 모든 경합을 검증하지 않는다.
- 테스트 통과 사실만으로 특정 구현이 유일한 해법이라고 주장하지 않는다.

## 5. 현재 한계와 개선 방향

- 단일 broker·복제 1은 로컬 학습 구성이다. 운영 복제/ISR/권한/용량을 별도로 정해야 한다.
- DLT 원문은 민감정보를 포함할 수 있다. 감사에는 통제된 코드·요약만 저장하고 DLT 접근과 보존을 제한한다.
- offset 기반 감사 식별자는 같은 Kafka 클러스터/Topic 세대를 전제한다. Topic 삭제·같은 이름 재생성은 기존 감사와 충돌할 수 있다.
- readiness UP만으로 Consumer 정지를 알 수 없다. Listener 상태·lag·감사·DLT를 확인하며 관측성 보완은 후속 단계다.
- 자동 DLT 재투입·요청 원장·Outbox·Kafka generation fencing은 제공하지 않는다. V3의 DB 처리권 보호는 실제 PostgreSQL 통합 검증을 완료했다. 구버전 Consumer와 진행 중 트랜잭션 종료 후 마이그레이션해야 하며 혼합 배포를 보장하지 않는다.

## 6. 1~2분 설명 예시

> 8단계에서는 Kafka 이체 명령의 실패 처리와 복구 경계를 만들었습니다. 일시적인 DB 오류는 별도 트랜잭션으로 최초 포함 세 번 재시도하고, 계좌 미존재나 잔액 부족 같은 확정 실패는 감사 기록과 DLT로 이관합니다. commit 응답이 불확실하면 먼저 완료 거래와 payload를 재확인하며, 확인되지 않으면 실패로 단정하지 않고 Consumer를 정지합니다.
>
> 복구는 최종 실패 감사 commit, DLT broker 확인, 발행 확인 감사 commit, 원본 offset ACK 순서입니다. 재전달 시 감사 표식을 확인해 이체나 DLT를 불필요하게 반복하지 않습니다. 다만 DB와 Kafka가 하나의 트랜잭션은 아니므로 발행 확인 저장 전 장애에는 DLT 중복이 가능합니다. requestId는 업무 성공의 멱등 키, topic·partition·offset은 메시지 실패 사건의 식별자로 구분했습니다. 검증도 잔액만이 아니라 감사·DLT·offset을 함께 확인하고, 재할당의 모든 처리 중첩을 해결했다고 주장하지 않습니다.
