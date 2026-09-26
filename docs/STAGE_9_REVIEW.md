# 9단계 복습: Redis 집계와 사후 이상거래 탐지

작성: 2026-09-26. 코드 기반 설명이며 **검증 완료 여부와 실제 실행 수치는 [PROGRESS](PROGRESS.md)를 따른다.** 합성 거래로 규칙과 저장 계약을 검증하는 프로젝트이지 실제 금융 사기 탐지 정확도를 입증하는 프로젝트는 아니다.

최종 검증: `.\gradlew.bat clean build --offline` 성공(13분 10초), **47개 클래스·432개 테스트, 실패/오류/건너뜀 0**. 새 Redis 통합 9개와 PostgreSQL/Listener FDS 통합 8개를 포함한다. 기본 활성화 설정은 변경하지 않았다.

## 무엇을 구현했나

| 구성 | 역할 |
| --- | --- |
| [RedisFdsWindowStore](../src/main/java/com/example/realtime/fraud/aggregation/RedisFdsWindowStore.java) / Lua | 출금 계좌별 거래를 중복 없이 반영하고 한 시점의 관측 자료 조회 |
| [FdsWindowCalculator](../src/main/java/com/example/realtime/fraud/aggregation/FdsWindowCalculator.java) | 시간 창의 횟수·정확한 금액 합계·서로 다른 수취인 수 계산 |
| [FdsRuleEvaluator](../src/main/java/com/example/realtime/fraud/rule/FdsRuleEvaluator.java) | 설정 임계값 이상인지 평가하고 이력 부족을 별도 판정 |
| [FraudAlertService](../src/main/java/com/example/realtime/fraud/service/FraudAlertService.java) | 규칙별 Alert와 JSONB 판단 근거를 멱등 저장 |
| [FdsStateService](../src/main/java/com/example/realtime/fraud/service/FdsStateService.java) | 짧은 DB 잠금으로 최초 처리권 획득, Alert와 최종 상태를 같은 트랜잭션에 저장 |
| [FdsProcessingService](../src/main/java/com/example/realtime/fraud/service/FdsProcessingService.java) / Listener | 이체 commit 뒤 집계·평가·저장을 실행하고 이체와 실패 경계를 분리 |

실행 순서는 이체 commit → 완료 거래 확인 → PENDING 선점/PROCESSING commit → Redis 집계 → Alert와 최종 FDS 상태 commit이다. Redis 호출 중에는 DB 트랜잭션과 행 잠금을 유지하지 않는다. 기본 FDS·Consumer 활성화 설정은 false다.

## 핵심 개념·설계 질문과 답변

### 1. 왜 Redis Sorted Set을 썼나요? INCR로는 안 되나요?

거래마다 완료 시각과 거래 ID가 필요하기 때문이다. ZSET의 score는 완료 시각(밀리초), member는 거래 ID다. 단순 INCR/고정 버킷은 구현이 간단하지만 정확한 이동 시간 창, 순서 역전, 개별 거래 중복과 수취인별 distinct 집계를 직접 표현하기 어렵다. 금액과 수취인은 별도 Hash에 저장하고 Java에서 BigDecimal/Set으로 계산한다. DB 조회 집계도 대안이지만 현재는 bounded Redis 이력의 관측 집계를 학습하는 선택이다. Redis가 DB보다 빠르다는 성능 비교를 측정한 것은 아니다.

### 2. 시간 창의 의미와 지연 거래 처리 정책은 무엇인가요?

DB에 commit된 completedAt을 정본으로 받아 밀리초 `(t-window, t]`를 사용한다. 현재 거래는 포함하고 왼쪽 경계는 제외한다. 횟수 창 5분, 금액/수취인 창 10분이 기본이다. Redis 시각 기준 5분까지의 지연만 허용하고 미래 시각과 더 오래된 입력은 거부한다. 같은 밀리초도 ID가 다르면 별도 거래다.

순서 역전 거래를 받더라도 **그 호출 시점까지 Redis에 도착한 거래만 관측**한다. 이후 도착한 거래가 과거 Alert를 자동 수정하지 않는다. AVAILABLE도 DB의 모든 거래를 받았다는 보증은 아니다.

### 3. Lua를 쓰면 모두 원자적이고 rollback되나요?

Lua 호출 동안 다른 Redis 명령이 끼어들지 않아 중복 확인·pruning·등록·TTL 갱신·자료 조회를 한 관측 경계로 묶는다. 이 때문에 서로 다른 자료구조를 개별 명령으로 읽고 쓰는 경합을 줄일 수 있다. 하지만 SQL 트랜잭션처럼 중간 오류 이전 쓰기를 rollback하지는 않는다. 코드가 예상 가능한 타입·구성·정책 오류를 쓰기 전에 검사하는 이유다. Redis와 PostgreSQL을 합친 원자성도 제공하지 않는다.

### 4. 돈과 큰 ID의 정밀도는 어떻게 지키나요?

Redis 금액은 소수 둘째 자리의 십진 문자열이고 Java BigDecimal로 합산한다. Lua 부동소수점으로 금액을 더하지 않는다. 거래/계좌 ID도 문자열로 다뤄 2^53보다 큰 Long 값이 변형되지 않게 한다. JSONB 관측값과 임계값도 십진 문자열로 보존한다. 타임스탬프는 허용 범위를 검사하고 epoch millis를 사용한다.

### 5. 세 종류의 멱등 키가 왜 다른가요?

- Settlement: requestId — 같은 업무 요청으로 잔액을 두 번 바꾸지 않는다.
- Redis 집계: transferId — 같은 완료 거래를 두 번 세지 않는다.
- FraudAlert: `(transfer_id, rule_code)` — 같은 거래에서 같은 규칙의 Alert를 중복 생성하지 않는다.

Alert는 DB UNIQUE 대상 ON CONFLICT DO NOTHING 후 저장된 행을 조회한다. 조회 후 insert만 하는 방식은 동시 요청 사이의 경쟁을 막지 못한다. 중복이면 최초 판단 근거·점수·검토/알림 상태를 유지한다. 이 보장은 Slack 같은 외부 부수 효과의 exactly-once와 다르다.

### 6. FDS COMPLETED면 정상 거래인가요? WARMING_UP은 무엇인가요?

COMPLETED는 관측 정책에 따른 평가와 저장의 완료다. 이상 규칙이 충족되어 Alert가 있어도 완료일 수 있다. 정상 거래 보증이나 실제 사기 여부의 판정이 아니다.

처음 관측하거나 전체 키가 유실되면 필요한 과거 창을 확보하지 못하므로 WARMING_UP이다. 이미 관측된 양수 금액/건수가 기준 이상이면 MATCHED Alert는 남긴다. 부족한 집계를 근거로 안전하다고 단정하지 않으며, 전체 FDS 상태는 FAILED/FDS_INSUFFICIENT_HISTORY로 남긴다. 빈 Alert 목록도 정상이라는 뜻은 아니다. 당시 과거 창은 시간을 기다리는 것만으로 복원되지 않는다.

### 7. DB 트랜잭션을 왜 나눴나요? 동시 호출은 어떻게 막나요?

Settlement는 이미 commit됐다. FDS begin은 새 짧은 트랜잭션에서 거래 행을 잠그고 PENDING만 PROCESSING으로 전이하며 시도 횟수를 증가시킨다. 다른 호출은 PROCESSING을 확인하고 건너뛴다. Redis는 NOT_SUPPORTED 조정 서비스에서 호출하므로 DB 잠금을 잡고 네트워크를 기다리지 않는다.

finish는 다시 잠금과 시도 번호를 확인하고 Alert 저장(MANDATORY)과 최종 상태를 같은 REQUIRES_NEW 트랜잭션에 묶는다. 여러 Alert 중 하나라도 실패하면 그 호출의 Alert와 완료 상태를 함께 rollback할 수 있다. 실패 표시는 rollback 뒤 별도 트랜잭션에서 한다. 늦은 실패 콜백이 완료 상태나 다른 시도를 덮어쓰지 않도록 소유권을 확인한다. 현재는 최초 선점만 제공하며 만료된 PROCESSING 회수는 아직 없다.

### 8. Redis 반영 뒤 DB 저장 전에 죽으면 어떻게 되나요?

Redis와 DB가 분산 트랜잭션으로 묶여 있지 않으므로 PROCESSING만 남거나 Redis만 반영될 수 있다. 재호출 시 집계/Alert의 중복을 방어하는 기반은 있지만, 현재 Listener는 PROCESSING/FAILED를 자동 재실행하지 않는다. DB commit 직후 이벤트 실행 전 JVM 종료도 가능하다. 자동 복구는 10단계에서 처리 기한·재시도 제한·장기 지연 평가 정책과 함께 구현할 항목이다. 인프로세스 이벤트가 내구성 있는 큐라고 설명하지 않는다.

### 9. 위험 점수 40/60/50은 어떤 근거인가요?

횟수/금액/수취인 규칙에 부여한 설정 가능한 교육용 등급이다. 실데이터로 보정한 사기 확률이 아니고 점수를 합산하지 않는다. 기본 임계값 5회/5,000,000.00/수취인 4명도 규칙 동작을 학습하기 위한 정책이다. 실제 운영 정책은 도메인 검토·라벨 데이터·오탐 비용·규제/보안 검토 등이 별도로 필요하다.

## 검증 근거를 설명하는 방법

- 단위 테스트는 정확한 경계 계산·규칙 임계값 직전/동일/직후·설정·상태 분기와 호출 순서를 검증한다.
- [Redis 통합 테스트](../src/test/java/com/example/realtime/fraud/aggregation/RedisFdsWindowIntegrationTest.java)는 실제 Lua의 중복/충돌·동시 동일 시각·순서 역전·정밀도·지연/미래 거절·키 손상·pruning·용량·만료를 검사한다.
- [FDS 통합 테스트](../src/test/java/com/example/realtime/fraud/service/FdsIntegrationTest.java)는 실제 PostgreSQL과 Redis에서 Listener 연결·JSONB 저장·선점 경쟁·Alert 중복 경쟁·상태/Alert rollback·이체 실패 격리를 검사한다.
- 경계/pruning 테스트는 격리된 Redis에 과거 행·metadata를 직접 심는 fixture도 사용한다. 실제 수십 분 연속 운영이나 모든 장애를 검증한 것이라고 과장하지 않는다.
- 실행 여부·성공 수치·첫 실패와 수정 기록은 PROGRESS를 확인한다. 테스트 코드 작성/컴파일, 개별 통과, 전체 build 성공은 서로 다른 근거다.

## 현재 한계와 다음 개선

1. 자동 재시도·고착 회수·장기 지연 평가: 10단계. TTL 만료 뒤 원래 창의 복원 정책도 필요하다.
2. 인프로세스 이벤트 누락, Redis/DB 사이 부분 성공: 영속 상태를 기반으로 보정하되 exactly-once를 주장하지 않는다.
3. 관측 이력 불완전: AVAILABLE은 모든 완료 거래의 도착을 보증하지 않는다.
4. 동기 AFTER_COMMIT 호출이므로 FDS가 Kafka ACK를 지연할 수 있다. 별도 실행기 도입은 복구/관측 설계와 함께 검토한다.
5. 계좌당 기본 1,000건 상한과 bounded Lua는 안전 한도일 뿐 처리량 수치가 아니다. 부하·장애·Redis Cluster 검증은 별도다.
6. Slack 전송·실제 탐지 정확도·보안/운영 배포는 이번 단계 완료 범위가 아니다.

## 1~2분 설명 예시

“이체가 DB에 commit된 뒤 완료 이벤트를 받아 Redis 이동 시간 창으로 이상거래 규칙을 평가하도록 구현했습니다. 출금 계좌별 거래를 ZSET에 저장하고 거래 ID로 중복을 막습니다. 금액은 문자열로 보관해 Java BigDecimal로 계산하며, Lua로 여러 Redis 자료구조의 갱신과 조회를 한 호출에 묶었습니다.

규칙은 횟수·금액 합계·서로 다른 수취인 수입니다. 기준 이상이면 거래·규칙별 UNIQUE 제약으로 Alert를 저장하고, 최초 관측값·임계값·시간 창과 이력 상태를 JSONB에 보존합니다. 이력이 부족하면 Alert가 없다고 정상이라고 보지 않습니다.

FDS 시작과 종료에는 짧은 DB 행 잠금을 사용하지만 Redis 호출 중에는 DB 트랜잭션을 유지하지 않습니다. 종료 시 Alert와 FDS 상태를 함께 저장하고, FDS 실패가 이미 완료된 이체를 되돌리지 않게 분리했습니다. 검증 범위는 단위 계산과 실제 컨테이너에서 재현한 시나리오이며 실행 수치는 프로젝트 기록으로 제시합니다. 아직 자동 복구와 실제 사기 탐지 정확도를 보장하지 않으며, 다음 단계에서 누락·고착 상태와 오래된 거래 재처리 정책을 보완할 계획입니다.”
