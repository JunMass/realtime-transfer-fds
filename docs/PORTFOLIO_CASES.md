# 포트폴리오 대표 사례

2026-12-27 갱신. [처리 구조](ARCHITECTURE.md), [부하·장애 측정표](FDS_SOAK_RESULTS.md), [단계별 검증 기록](PROGRESS.md)을 함께 보면 각 사례의 구현 시점과 검증 범위를 확인할 수 있다.

## 사례 1. 중복 요청과 잔액 정합성

**문제**: Kafka 재전달이나 클라이언트의 재요청이 잔액을 두 번 변경할 수 있다. 다른 요청끼리도 같은 계좌를 동시에 수정할 수 있다.

**검토할 대안**: 애플리케이션 메모리의 중복 집합은 재시작/다중 인스턴스에서 충분하지 않다. Kafka key만으로 입금 계좌까지의 경합을 막을 수 없다. DB UNIQUE만 두면 중복 저장은 막아도 잠금·원자성·충돌 후 판단을 별도로 설계해야 한다.

**선택**: requestId와 payload 일치 확인, 계좌 ID 오름차순 비관적 잠금, 잠금 후 재확인, 잔액 변경/거래 저장의 트랜잭션, DB UNIQUE를 함께 사용했다. 동일 requestId에 다른 계좌·금액이 들어오면 같은 성공으로 처리하지 않는다. 잔액은 애플리케이션 검증과 DB 제약으로 방어한다.

**근거**:

- [SettlementService](../src/main/java/com/example/realtime/transfer/service/SettlementService.java), [AccountRepository](../src/main/java/com/example/realtime/account/repository/AccountRepository.java)
- [동시성 통합 테스트](../src/test/java/com/example/realtime/transfer/service/SettlementConcurrencyIntegrationTest.java), [이체 통합 테스트](../src/test/java/com/example/realtime/transfer/service/SettlementIntegrationTest.java)
- [12단계 S3](STAGE_12_ACCEPTANCE.md): 같은 요청 20회/동시성 8 시나리오에서 단일 반영을 확인했다.
- [14단계 원본 최소 인수](STAGE_14_STATUS.md): 같은 1,000원 요청 두 번에 거래 7→8건, 잔액 984,000/16,000→983,000/17,000으로 한 번만 변했다. 이는 2026-10-21 EC2 결과이며 현재 로컬 계좌 값이 아니다.

**트레이드오프·한계**: 잠금 경합과 대기 비용이 생긴다. 순서 통일은 교차 계좌 잠금의 교착 위험을 줄이지만 모든 DB 교착/타임아웃을 없애지는 않는다. 높은 처리량의 대안은 실측한 경합을 근거로 검토해야 한다. DB/Kafka 전체 exactly-once라는 표현은 사용하지 않는다.

**화면 재현**: [수동 가이드](LOCAL_DEMO_TEST_GUIDE.md)의 정상 이체 후 같은 요청 다시 보내기를 실행한다. 새 요청 버튼은 새 UUID이므로 중복 검증을 대신하지 않는다.

## 사례 2. 이체 성공과 FDS 실패의 분리

**문제**: Redis 장애 때문에 이미 성공한 이체를 실패로 보여주거나, 잔액을 다시 변경하며 FDS를 재시도하면 업무 정합성이 깨진다. 프로세스 종료로 커밋 후 후속 호출을 놓칠 수도 있다.

**검토할 대안**: 이체 DB 트랜잭션 안에서 Redis/Slack까지 호출하면 외부 지연이 잠금 시간을 늘리며 원격 변경까지 rollback할 수 없다. 처음부터 Outbox/별도 소비자를 도입하면 전달을 영속화할 수 있지만 발행기·중복 처리·정리 정책 등 운영 요소가 늘어난다.

**선택**: `AFTER_COMMIT` 내부 이벤트, 이체/FDS 상태 분리, DB 기반 복구 후보·lease·오류별 정책을 구현했다. 경고는 거래/규칙 UNIQUE로 중복을 방어한다. 내부 이벤트는 영속적이라고 주장하지 않으며 복구 정책으로 놓친 작업을 다룬다.

**근거**:

- [커밋 후 리스너](../src/main/java/com/example/realtime/transfer/event/TransferCompletedEventListener.java), [FDS 처리](../src/main/java/com/example/realtime/fraud/service/FdsProcessingService.java), [상태 관리](../src/main/java/com/example/realtime/fraud/service/FdsStateService.java)
- [복구 통합 테스트](../src/test/java/com/example/realtime/fraud/service/FdsRecoveryIntegrationTest.java), [장애 시나리오](../src/test/java/com/example/realtime/fraud/service/Stage12FdsFaultIntegrationTest.java)
- [12단계 S6](STAGE_12_ACCEPTANCE.md): Redis pause 후 이체와 FDS 실패를 분리하고 복구/경고 중복을 확인했다. 이 검사는 Settlement 직접 호출→AFTER_COMMIT 경로이며 Kafka/HTTP 전체 경로 시험은 아니다. 관측 이력 metadata fixture도 사용했다.
- [14단계 격리 인수](DEPLOYMENT_ACCEPTANCE.md): WARMING_UP 빈도 경고와 관측 시간이 지난 새 거래의 FDS COMPLETED를 각각 확인했다. 원본 EC2 최소 인수의 이력 부족 결과와 구분한다.

**트레이드오프·한계**: 복구 지연과 eventual consistency가 있고, 이력 부족을 모든 규칙 정상으로 판단할 수 없다. 짧은 이력도 PostgreSQL 대조나 해당 창 재집계로 보완한다([사례 5](#사례-5-짧은-관측-이력의-db-대조-확인)). Redis/DB가 원자적으로 함께 commit되는 것은 아니다. Outbox는 향후 대안이지 현재 구현된 기능이 아니다.

**화면 재현**: 독립 계좌에서 짧은 시간에 5회 이체해 빈도 경고를 확인하고, 가이드의 관측 시간 이후 새 거래를 보낸다. 강제 Redis 장애 주입은 일반 사용자의 화면 시연에 포함하지 않는다.

## 사례 3. 실패를 숨기지 않는 메시지 처리

**문제**: 잔액 부족은 반복해도 해결되지 않을 수 있지만 일시적 DB 경합은 재시도로 성공할 수 있다. 결과를 모르는 상황을 성공/실패 중 하나로 임의 분류하거나 DLT 발행 전에 ACK하면 추적이 어려워진다.

**검토할 대안**: 모든 예외를 무제한 재시도하면 같은 partition 처리가 막힌다. 예외를 삼키고 ACK하면 업무 처리 근거를 잃는다. 모든 오류를 즉시 DLT로 보내면 일시 장애도 최종 실패가 된다.

**선택**: 오류별 제한 재시도/종료/완료 재확인 정책, 메시지 식별 기반 상태, 감사 기록, DLT 발행 확인과 기록 후 ACK 경로를 둔다. 불명 결과를 가짜 성공으로 바꾸지 않으며 원본 처리가 끝나지 않은 경우 재전달 가능성을 유지한다.

**근거**:

- [메시지 처리기](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferRecordProcessor.java), [처리기 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferRecordProcessorTest.java), [복구 서비스 테스트](../src/test/java/com/example/realtime/transfer/messaging/recovery/TransferFailureRecoveryServiceTest.java)
- [8단계 인수](STAGE_8_ACCEPTANCE.md), [12단계 S3~S5](STAGE_12_ACCEPTANCE.md): 잔액 부족, DB/Kafka 장애에서의 응답·상태 경계를 확인했다. DB pause 검사는 실제 COMMIT 응답 유실 주입을 대신하지 않는다.
- [14단계 후보 인수](DEPLOYMENT_ACCEPTANCE.md): 잔액 부족 요청은 거래 0건 추가/잔액 불변, `FINAL_FAILURE`와 `DLT_PUBLISHED`, DLT offset 증가를 확인했다.

**트레이드오프·한계**: DLT 브로커 발행과 감사 DB 기록은 단일 트랜잭션이 아니므로 DLT 중복 가능성은 남는다. LAG=0은 소비 위치를 따라잡았다는 뜻이며 모든 업무가 성공했다는 뜻이 아니다. messageFailure가 있는 UNKNOWN 결과를 성공한 이체로 표시하지 않는다.

**화면 재현**: 잔액보다 큰 금액을 새 requestId로 제출한다. 202 이후 결과의 `INSUFFICIENT_BALANCE`, 잔액 불변을 확인한다. 자동 재POST는 하지 않는다.

## 사례 4. 기존 데이터를 보존하는 배포

**문제**: 보안 보완 이미지를 만들었다고 기존 데이터·권한·Kafka metadata와 호환된다는 보장은 없다. 태그만 바꾸고 실패하면 이전 이미지로 되돌리는 방식도 새로운 쓰기 이후에는 안전하지 않을 수 있다.

**선택**: 이미지 ID/소스 연결 → 중지 상태 백업 및 checksum → 격리 사본 인수 → 구버전+백업 복귀 시험 → 원본 교체 전 별도 백업 → 처리 비활성 기동/조회 → 명시적 활성화/최소 정상·중복 인수로 나눴다.

**실제 발견한 문제**: 복사한 Kafka 데이터 디렉터리가 root 소유/700이라 UID 1000 프로세스가 `meta.properties`를 읽지 못했다. 격리 대상 경로와 소유권을 확인해 접근 권한을 바로잡은 뒤 healthy 및 기준 데이터를 확인했다. consumer group 만료와 로그 보존 기간 경과도 이관 손상으로 단정하지 않고 offset/tombstone 근거로 구분했다.

**근거**: [배포 인수](DEPLOYMENT_ACCEPTANCE.md), [교체/복귀 계획](DEPLOYMENT_REPLACEMENT.md), [14단계 상태](STAGE_14_STATUS.md), [이관 기록](BOOT_4_MIGRATION.md), [이미지 점검](STAGE_14_IMAGE_SCAN.md).

**한계**: 단일 EC2 데모이며 독립 새 호스트 전체 복구·PITR·HA 시험은 아니다. 원본 신규 거래 8건 상태와 검증된 기존 외부 백업 7건 시점은 다르다. 날짜가 정해진 scanner High/Critical 0 결과는 영구적인 무취약성 보장이 아니다. UI 변경과 2026-12월 변경(FDS DB 대조, Tomcat 11.0.30·OS 패키지(glibc, shadow) 보안 패치)은 EC2 이미지에 아직 포함되지 않았다.

## 사례 5. 짧은 관측 이력의 DB 대조 확인

2026-12-16 구현, 2026-12-18 main 병합. 2026-12-26에 긴 이력의 중간 누락도 보완했다.

**문제**: Redis 관측 이력이 최대 창(10분)보다 짧으면 FDS는 항상 WARMING_UP이었다. 그래서 이전 거래가 없는 계좌의 첫 이체나 idle TTL(1시간)로 키가 만료된 뒤의 이체도 FAILED/FDS_INSUFFICIENT_HISTORY가 됐다. Redis만으로는 "이전 거래가 없다"와 "Redis가 이전 거래를 놓쳤다"를 구분할 근거가 없었다.

**검토할 대안**: DB로 집계를 다시 계산하면 정확하지만 집계 경로가 Redis와 DB 두 개가 된다. Redis의 관측 시작 시각을 DB 최초 거래 시각으로 앞당기면 키 유실을 충분한 이력(AVAILABLE)으로 숨길 수 있다. 현행 유지는 안전하지만 정상적인 첫 거래도 평가 실패로 보인다.

**선택** PostgreSQL이 이체 INSERT 시점에 완료 시각을 만들고 `RETURNING`으로 돌려준다. 이 시각을 기준으로 두 저장소의 창 경계를 밀리초 단위로 맞춘다. 일반 경로에서는 거래 ID 집합과 빈도·금액 합계·수취인 수를 모두 대조한다. 일치하면 관측 기간에 따라 `AVAILABLE` 또는 `DATABASE_VERIFIED`로 기록한다. 하나라도 다르면 해당 구간을 DB 이력으로 다시 계산하고 `DATABASE_REBUILT`로 기록한다.

**ID가 일치해도 놓칠 수 있는 경고** [통합 테스트](../src/test/java/com/example/realtime/fraud/service/FdsIntegrationTest.java)의 `historicalAmountMismatch`는 3.00 이체 후 Redis의 금액만 1.00으로 바꾸고 다시 3.00을 이체한다. Redis 합계 4.00은 임계값 5.00에 못 미친다. DB로 재집계한 결과 금액 합계 경고에 관측값 6.00과 `DATABASE_REBUILT`가 남는지 확인한다.

**근거**:

- [FdsHistoryVerifier](../src/main/java/com/example/realtime/fraud/service/FdsHistoryVerifier.java), [FdsWindowSnapshot](../src/main/java/com/example/realtime/fraud/aggregation/FdsWindowSnapshot.java), 계약은 [FDS 집계](FDS_AGGREGATION.md#짧은-이력의-db-대조-확인), 대안은 [설계 결정](DECISIONS.md)
- [검증기 단위 테스트](../src/test/java/com/example/realtime/fraud/service/FdsHistoryVerifierTest.java) 7개를 포함한 단위 89개와, [FDS 통합 테스트](../src/test/java/com/example/realtime/fraud/service/FdsIntegrationTest.java)의 첫 거래·미관측 거래·창 경계 시나리오를 포함한 FDS 통합 33개가 로컬에서 통과했다(2026-12-16).
- 병합 전 PR CI(커밋 22634fb)에서 전체 `clean build`와 이미지 검사가 통과했다. 기록은 [진행 상태](PROGRESS.md)에 있다.

**한계** 대조 시점에 커밋되지 않은 거래나 ID 집합과 세 집계값을 바꾸지 않는 변조는 검출하지 못한다. 평가 창이 10,000건을 넘거나 현재 거래의 ID·완료 밀리초를 확인하지 못하면 `INCOMPLETE`로 남긴다. 이미 확인한 경고는 보존하고 이체 완료와 FDS 실패를 구분한다.

**화면 재현**: 새 계좌의 첫 이체 결과에서 FDS `COMPLETED`, `failureCode=null`을 확인한다([수동 가이드](LOCAL_DEMO_TEST_GUIDE.md)). 이력 상태 `DATABASE_VERIFIED`는 결과 API와 화면에 없고, DB의 evidence와 Slack 문구에서 확인한다. 2026-12-18의 [시연 결과](STAGE_15_MANUAL_TEST.md)는 중간 누락 보완 전 기록이다.

## 사례 6. 20분 뒤에 급증한 이력 조회

**문제** 한 계좌의 Redis 이력이 1,000건에 도달하면 새 거래 저장을 생략하고 DB에서 집계했다. 20분 뒤 오래된 이력이 만료되자 빈자리에 새 거래가 기록됐다. 이때 평가 창에는 여전히 빠진 거래가 있었지만 일반 대조 경로로 돌아가 매번 수천 행을 앱으로 가져왔다.

**선택** [Redis 스크립트](../src/main/resources/redis/fds-window.lua)가 생략한 완료 시각의 최댓값을 `skippedThrough`에 남긴다. 이 값이 평가 창의 시작보다 뒤에 있으면 [검증기](../src/main/java/com/example/realtime/fraud/service/FdsHistoryVerifier.java)는 계속 DB에서 집계한다. 시작 시각과 같으면 그 시각은 창에서 제외된다. 늦게 도착한 이벤트에 대비해 표식은 남긴다.

**결과** 같은 20개 계좌로 31분씩 측정했다. 20~25분의 거래당 DB 반환량은 1,982.97행에서 1행으로, 이력 SQL 실행 시간은 2.529ms에서 1.931ms로 줄었다. 전체 평균 SQL 시간은 1.703ms에서 1.781ms로 늘었다. 반환량을 줄여도 DB는 여전히 창 안의 거래를 읽고 집계한다.

[측정표와 복합 장애 결과](FDS_SOAK_RESULTS.md)에 부하 조건과 해석 범위를 정리했다. [12단계 2,400건](STAGE_12_ACCEPTANCE.md)은 매 회차 새 계좌를 사용한 별도 실험이다.

## 시연과 제출 전 확인

- 3~5분 설명: 문제 → 구조 → 정상/중복 화면 → 업무 실패 화면 → 이미 기록한 FDS 근거 → 한계 순서로 설명한다. FDS 관측 대기는 미리 준비하고 오래 걸리는 절차를 성공한 척 생략하지 않는다.
- 실제 사용자 실행 전에는 화면 결과/스크린샷/결과표를 **예상 결과**로 둔다. 기록에는 코드 버전·환경·수행 시각을 함께 남긴다.
- 비밀 토큰·Webhook·접근 URL·실제 개인/금융정보를 노출하지 않는다. 합성 계좌만 사용한다.
- README 설명과 증거의 코드 버전이 다른 부분을 고지한다. 로컬 웹 수동 결과는 2026-12-18 [결과 문서](STAGE_15_MANUAL_TEST.md)에 기록했다. 단계 종료 검증도 같은 날 마쳤다([PROGRESS](PROGRESS.md)).
