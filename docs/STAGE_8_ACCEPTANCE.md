# 8단계 인수 검증 현황

갱신: 2026-09-24. **처리권 보호 보완 후 전체 353개 테스트 통과. 8단계 구현·인수 검증 완료, Consumer는 명시적으로 활성화한다(기본 false).**

최종 `./gradlew.bat clean build --offline` 성공(5분 21초): **38개 클래스·353개 테스트, 실패/오류/건너뜀 0**. 처리권 통합 4개와 Consumer 실패 통합 18개가 포함된다. 앞선 35개 클래스·332개 통과는 V3 보호 보완 전 기록이다. 첫 실행 실패와 관련 재검증·수정 이력은 PROGRESS를 따른다. 아래 과거 실행 설명과 최신 결과를 구분한다.

## 앞선 보완 — 원격 커밋 0d6dab6

[Consumer 실패 통합 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerFailureIntegrationTest.java)에 아래 6개를 추가했다. 원격 커밋 작성 당시에는 컴파일만 확인했으며, 이후 이번 대단계 종료 전체 실행에서 통과했다.

| 추가 시나리오 | 확인하도록 작성한 결과 |
| --- | --- |
| rollback 후 오류 종류가 바뀌는 재시도와 성공 | 매 시도의 PostgreSQL txid가 다름, 시도 간 최소 1초, 3회째 성공, 잔액 한 번 반영, 실패 감사 없음 |
| 3회 소진 | 각 시도의 실제 SQL 쓰기 rollback, 잔액 불변·거래 없음, 감사의 횟수 3, DLT와 offset 진행 |
| 첫 트랜잭션 지연 후 재시도 | 지연 중 외부 조회에 미commit 데이터 없음, 뒤 메시지 미실행·offset 미진행, 재시도 완료 후 순서대로 처리 |
| 최초 실패 감사 저장 실패 | DLT 미호출·offset 미진행·Consumer 정지, 재시작 후 새 처리와 복구 |
| 복구 완료 후 ACK 실패 | 실제 Kafka 재전달, 감사 행 ID 유지, Settlement·DLT 재실행 없이 offset 진행 |
| 같은 requestId 새 메시지와 DLT 수동 재발행 | 잔액 부족 실패 뒤 입금하고 새 메시지로 성공, 원래 실패 감사 유지, DLT key/value 재발행 후 잔액 중복 변경 없음 |

재시도 오류는 테스트용 동기 이벤트 Listener가 실제 Settlement SQL 쓰기 뒤 commit 전에 SQLState `40P01`/`40001` 예외를 주입한다. 실제 DB rollback·트랜잭션 ID를 확인하지만 PostgreSQL에서 실제 교착상태·직렬화 충돌을 발생시킨 실험은 아니다. 지연 테스트의 latch는 짧은 제어 지연이며 운영 poll timeout 전체를 기다리는 부하 실험이 아니다. 감사 저장과 ACK 실패도 지정 경계의 예외 주입이며 실제 디스크 장애·프로세스 강제 종료를 뜻하지 않는다.

[Processor 단위 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferRecordProcessorTest.java)에 감사 조회 지연으로 첫 시도 예산 소진, 결과 불명 조회 실패 시 이관 금지, 120초를 넘긴 정상 호출의 성공 유지, 중단 후 재전달 세션 횟수 초기화 4개를 추가했다. 시간은 가짜 시계로 제어하며 실제 DB·네트워크 지연 측정이 아니다.

## 추가 보완 — 2026-09-24 로컬 작업

아래 통합 시나리오 7개(파라미터 실행 기준)를 같은 Consumer 실패 통합 테스트에 추가했다. 소단계 작업에서는 코드 작성·컴파일만 확인했고, 사용자의 대단계 마무리 요청 후 실제 Docker/Kafka/PostgreSQL 종료 검증에서 모두 통과했다.

| 추가 시나리오 | 확인하도록 작성한 결과 |
| --- | --- |
| raw 입력 경계 | 잘못된 UTF-8 key/value, tombstone, 빈 bytes, 잘못된 JSON이 원본 key/value 그대로 DLT에 남음; 입력 헤더 제거·원본 offset 보존·업무 미실행 |
| commit 응답 불명 + 완료 거래 존재 | 실제 Settlement 프록시 commit 뒤 응답 유실 예외를 주입하고 실제 완료 조회로 성공 ACK; 잔액 한 번 반영·실패 감사 없음 |
| 결과 불명 + 거래 미존재 | 실제 조회 후 Consumer 정지·offset 유지·실패 결정/DLT 없음 |
| 실제 requestId UNIQUE 위반 2개 | 선행 완료 거래와 같은/다른 payload를 별도 트랜잭션으로 삽입해 실제 제약 위반과 rollback 유발; Processor 재확인 후 중복 성공/충돌 DLT로 구분 |
| DLT 발행 중 broker 일시 중단 | 테스트 Kafka 컨테이너를 발행 경계에서 pause하고 finally에서 unpause; 발행 미확인 시 실패 표식만 저장·offset 유지·정지; 재시작 때 이체를 반복하지 않고 복구 |
| DB commit 후 이전 실행이 남은 상태의 소유권 이전 | 테스트용 두 KafkaConsumer에서 이전 Consumer의 max.poll.interval을 1초로 줄여 같은 offset 재할당; 이전 호출이 ACK 전 대기하는 동안 새 Consumer가 중복 성공·commit; 이전 세대 commit 거절·잔액 한 번 반영 |

정확한 검증 범위:

- 응답 불명은 실제 네트워크 응답 유실이 아니라 commit 완료 뒤 예외 주입이다. UNIQUE는 실제 PostgreSQL 제약 위반이지만 선행 거래가 이미 commit된 상태에서 pre-check를 우회한다. 동시 winner/loser 경쟁 자체는 기존 Settlement 동시성 테스트와 구분한다.
- broker pause는 실제 테스트 컨테이너 중단을 사용하도록 작성했지만, metadata 대기와 ACK 대기 중 어느 경로가 timeout되는지 고정하지 않는다. 20초 검사는 테스트용 여유 상한이지 운영 SLA가 아니다. timeout 뒤 지연 발행 가능성이 있어 DLT 정확히 한 건을 단정하지 않는다.
- 재할당 시나리오는 **DB commit 후 ACK 전**의 처리 중첩이다. 테스트용 raw KafkaConsumer가 실제 Processor를 호출하며 운영 Spring Listener의 300초 설정은 바꾸지 않는다. 서로 다른 소유자의 미완료 DB 트랜잭션과 최종 실패 표식이 경쟁하는 모든 경우, 운영 poll 시간 전체, Spring 컨테이너의 모든 rebalance 경로까지 검증하는 것은 아니다.
- 단위 테스트에는 requestId 제약 이름에 따른 재확인/정지 분기 2개, CompletedTransferLookup의 상태·payload 비교 4개, Future timeout 이후 늦은 완료 가능성 1개를 추가했다. 단위 테스트는 실제 broker ACK 지연이나 새 DB 트랜잭션을 입증하지 않는다.

## 인수표와 남은 범위

| 8-1 인수 항목 | 근거와 현재 한계 |
| --- | --- |
| 정상·동일 완료 중복 | 기존 Consumer 통합 테스트 및 새 DLT 재발행 시나리오 통과 |
| 일시 오류·소진·예외 종류 변화 | 새 트랜잭션 ID/rollback 통합 시나리오, 분류기·정책 단위 테스트 통과 |
| 업무 오류·잘못된 입력 | 업무 실패 및 신규 raw 입력의 실제 broker 왕복 시나리오 통과 |
| UNIQUE 경쟁·결과 불명 | 기존 Settlement 동시성 + 실제 UNIQUE rollback/재확인 + commit 뒤 예외 주입 시나리오 통과. 실제 동시 경쟁부터 재확인까지의 결합 경로/네트워크 응답 유실 실험은 미검증 |
| 감사·DLT·확인 저장 실패 | 기존 저장/발행 실패와 실제 broker pause 테스트 통과. broker ACK만 선택적으로 지연시키는 실험은 아님 |
| commit/복구 이후 ACK 실패 | 정상 commit 후 중단과 복구 후 ACK 실패·실제 Kafka 재전달 통과 |
| 동일 원본·새 메시지·수동 재발행 | 새 메시지/실제 DLT key·value 재발행 및 복구 재개 통과. 운영용 재처리 도구는 제공하지 않음 |
| 순서·장시간·재시작/재할당 | 제어 지연/순서·가짜 시계 예산·정지/재시작·commit 후 소유권 이전 통과. 별도 PostgreSQL 통합에서 미완료 DB 트랜잭션/실패 결정 중첩 차단도 통과. 운영 시간 전체·Spring rebalance 모든 경로는 미검증 |

위 구현·인수 범위의 실제 검증을 완료했다. Consumer 기본 false는 유지하고 실행 시 명시적으로 활성화한다. DLT 중복, DB/Kafka 비원자성, 재전달 후 시도 횟수 초기화는 설계상 한계이며 테스트 통과로 없어지지 않는다. 운영 배포를 수행한 것은 아니다.

## 실행 환경과 재개 순서

원격 커밋 0d6dab6을 작성한 PC에서는 WSL 미설치로 Linux Engine을 시작하지 못했다. 이번 종료 검증 PC는 JDK 21.0.12/Docker Engine 29.6.2 정상 응답으로 테스트를 실행했다. OS 설치/재부팅이나 `.env`/기존 데이터 삭제는 하지 않았다. 로컬 Kafka는 설정에 맞게 재생성했고 volume을 유지했다.

이번 종료 검증에서 아래 순서로 실행했다(`clean build`는 `--offline` 사용). 첫 전체 실행은 소유권 이전 테스트 1개 timeout으로 실패했고, 테스트의 기본 session 45초와 poll 대기 20초 불일치 및 close 대기를 조정한 뒤 단독 1개 재실행과 최종 전체 재실행이 통과했다. 애플리케이션의 poll 설정은 바꾸지 않았다.

```powershell
docker version
.\gradlew.bat clean build
docker compose up -d --wait kafka
.\scripts\Initialize-KafkaTopics.ps1
.\scripts\Initialize-KafkaTopics.ps1
.\scripts\Initialize-KafkaTopics.ps1 -CheckOnly
```

JDK 21을 설정해야 한다. 이 PC에서 빠른 검증에 사용한 임시 JDK 경로와 명령은 [PROGRESS.md](PROGRESS.md)에 있다. 다른 PC에 이 임시 폴더가 있다고 가정하지 않는다.

기존 Topic 설정이 다르면 초기화 스크립트가 중단하는 것이 정상이다. 삭제·재생성·설정 변경으로 우회하지 말고 [Topic 준비 안내](KAFKA_TOPICS.md)를 따른다. 실제 broker의 auto-create 비활성화와 Topic 설정, 반복 실행 시 메시지/offset 보존도 확인한다.

로컬 Topic의 생성/반복/CheckOnly 및 실제 auto-create=false를 확인했다. 6개 파티션 end offset은 재실행 전후 모두 0, Consumer group은 없었다. 기존 메시지를 넣은 상태의 보존 실험은 아니다.

`STAGE_8_REVIEW.md`에 구현·검증·면접 질문·한계를 정리했다. 기존 332개 실행 후 V3 메시지 행 잠금/terminal 상태를 추가하고 최종 353개 전체 회귀를 통과했다. 기본 설정 자동 활성화나 로컬 앱 실행은 하지 않았다.

### 보완 후 인수 검증 결과

`TransferMessageTransactionsIntegrationTest`의 4개 테스트로 다음 항목을 **실제 PostgreSQL에서 확인했다**.

- 미완료 잔액 변경 트랜잭션 중 새 Settlement와 실패 결정이 NOWAIT로 거절되는지.
- 이전 실행 commit 뒤 늦은 실패 감사/DLT 결정을 생략하는지.
- 잔액 변경 rollback 뒤 실패 확정과 늦은 Settlement 차단이 동작하는지.
- 실패 감사와 FAILED 상태를 쓴 뒤 예외가 발생하면 둘 다 rollback되는지.
- V2 기존 실패 감사를 보존하면서 V3 FAILED 상태를 backfill하는지.

Kafka 인수 테스트는 새 protected transaction 밖에서 commit 응답 유실을 주입한다. commit 후 재전달은 COMPLETED 상태로 handler 자체를 생략하며, 최종 실패 저장 장애는 MANDATORY 경로에 주입한다. 수정 후 18개가 모두 통과했다. NOWAIT의 SQLState 55P03이 UncategorizedSQLException으로 전달되는 실제 동작을 반영해 STOP 변환을 보완했다. 테스트 주입은 트랜잭션 프록시를 유지하면서 spy target에서 설정한다.

검증 후 테스트 컨테이너는 정리됐고 기존 로컬 Kafka만 healthy로 남았다. 로컬 DB의 V3 적용·기존 메시지 소비·운영 배포는 실행하지 않았다. 이전 버전 Consumer와 진행 중 트랜잭션을 종료한 뒤 마이그레이션하고, Topic/offset 확인 후 실행 환경에서 활성화해야 한다.
