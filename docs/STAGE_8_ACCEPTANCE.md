# 8단계 인수 검증 현황

갱신: 2026-09-24. **단계 완료 전이며 Consumer 기본값은 false다.**

이 문서는 8-1 인수 기준과 테스트의 대응 관계를 기록한다. 테스트 코드 존재, 컴파일 성공, 단위 테스트 성공, 실제 PostgreSQL·Kafka 검증을 구분한다. 최신 전체 빌드 기록은 아직 2026-09-16이며 이후 기능의 완료 증거로 대신하지 않는다.

## 이번 보완

[Consumer 실패 통합 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferCommandConsumerFailureIntegrationTest.java)에 아래 6개를 추가했다. 현재 PC에서는 컴파일만 확인하며 실제 실행 결과는 대기 상태다.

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

## 인수표와 남은 범위

| 8-1 인수 항목 | 근거와 현재 한계 |
| --- | --- |
| 정상·동일 완료 중복 | 기존 Consumer 통합 테스트 및 새 DLT 재발행 시나리오. 이번 전체 실행 대기 |
| 일시 오류·소진·예외 종류 변화 | 새 트랜잭션 ID/rollback 통합 시나리오, 분류기·정책 단위 테스트. 실제 통합 실행 대기 |
| 업무 오류·잘못된 입력 | 기존 Consumer 실패 통합 테스트, Processor raw key/value 단위 테스트. malformed UTF-8·tombstone 등 전체 raw 경계의 실제 broker 검증은 추가 확인 필요 |
| UNIQUE 경쟁·결과 불명 | 기존 Settlement 동시성 테스트, CompletedTransferLookup 통합 호출 및 Processor 분기 단위 테스트. 실제 경쟁/commit 응답 유실에서 Processor 재확인까지 연결하는 인수 시나리오는 남음 |
| 감사·DLT·확인 저장 실패 | 기존 발행·확인 저장 실패와 새 최초 감사 실패 시나리오. 실제 broker ACK 지연·접속 장애 측정은 별도 보완 필요 |
| commit/복구 이후 ACK 실패 | 기존 정상 commit 후 중단과 새 복구 후 ACK 실패 시나리오. 실제 Kafka 재전달 실행 대기 |
| 동일 원본·새 메시지·수동 재발행 | 새 메시지/DLT 재발행 및 기존 복구 재개 시나리오. 테스트는 실제 DLT key/value를 새 원본 메시지로 발행하며 운영용 재처리 도구는 제공하지 않음 |
| 순서·장시간·재시작/재할당 | 새 제어 지연/순서 시나리오, 가짜 시계 예산 단위 테스트, 기존 정지/재시작. 서로 다른 Consumer 소유권이 겹치는 실제 재할당 경합 및 운영 poll 간격 관측은 남음 |

남은 시나리오와 실제 검증이 끝나기 전에는 8단계 전체 완료 또는 Consumer 기본 활성화로 변경하지 않는다. DLT 중복, DB/Kafka 비원자성, 재전달 후 시도 횟수 초기화는 설계상 한계이며 테스트 통과로 없어지지 않는다.

## 실행 환경과 재개 순서

현재 PC에는 사용자별 Docker Desktop 설치가 있지만 WSL이 없어 Linux Engine이 시작되지 않는다. Docker Desktop 시작은 시도했으며 Docker API 연결은 실패했다. WSL 설치나 OS 재부팅은 수행하지 않았다. 기존 `.env`와 Docker 데이터도 변경하지 않았다.

WSL과 Docker Engine 준비 후 저장소의 나머지 인수 시나리오를 보완하고 다음 순서로 대단계 종료 검증을 수행한다. 아래는 **아직 실행하지 않은 명령**이다.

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

모든 인수 결과를 기록한 후 Consumer 활성화 여부를 판단하고 `STAGE_8_REVIEW.md`에 구현·검증·면접 질문·보장 한계를 정리한다. 현재 이 문서는 단계 완료 복습 문서를 대신하지 않는다.
