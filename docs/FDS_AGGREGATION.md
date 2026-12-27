# 9-3 FDS 집계 계약

갱신: 2026-09-26. 9-3 집계부터 9-6 Listener·FDS 상태 연결까지 작성했고 단계 종료 통합 테스트를 실행했다. 최종 회귀 결과는 PROGRESS를 따른다. 기본 비활성화 상태다.

## 시간과 관측 범위

- 신뢰할 수 있는 완료 거래 이벤트를 입력받는다. sourceAccountId별로 집계하고 transferId를 멱등 키로 쓴다. requestId/eventId를 집계 멱등 키로 사용하지 않는다.
- completedAt을 밀리초로 내림하여 `(t-window, t]`를 사용한다. 현재 거래 포함, 왼쪽 경계 제외다. 같은 밀리초의 거래는 별개 ID로 저장한다.
- 같은 시각이나 순서 역전 거래도 **Lua 실행 시점까지 Redis에 반영된 거래만** 포함한다. 미래 완료 시각의 거래는 해당 평가에서 제외한다. 나중에 도착한 거래로 이전 Alert를 자동 재계산하지 않는다.
- 재호출은 자기 거래를 다시 증가시키지 않지만 다른 거래가 추가되면 관측 집계는 달라질 수 있다. 최초 평가 결과를 영구 고정하는 스냅샷 캐시는 구현하지 않았다. 이후 Alert 저장은 실제 사용한 집계·시각·정책을 evidence로 남겨야 한다.
- Redis TIME 기준 완료 후 **5분 이하**까지 신규/중복 호출을 허용한다. 그보다 오래된 거래는 FDS_EVENT_TOO_OLD, Redis 시각보다 미래인 입력은 FDS_FUTURE_EVENT로 거절한다. DB/앱/Redis 시계 동기화가 전제다. 10단계 장기 재처리는 DB 재구성 또는 평가 불가 정책이 필요하다.

## 보존과 불완전한 이력

- 거래 시간 기준 **20분**을 보관한다. Redis 현재 시각에서 retention만큼 지난 거래는 세 자료 구조에서 함께 제거한다.
- 4개 키는 거래를 기록할 때마다 동일한 절대 만료 시각으로 갱신한다. 기본 idle TTL은 **1시간**이다. 창 크기는 5분/10분/10분이며 retention ≥ 최대 창 + 허용 지연, TTL > retention을 검증한다.
- 최초 계좌 관측 또는 전체 키 만료/유실 후에는 metadata.started를 Redis 현재 시각으로 만든다. 평가 창이 이 시각 이전까지 필요하면 **WARMING_UP**을 반환한다. 적은 집계를 정상 판정으로 간주하면 안 된다. 규칙 판정과 Alert 저장은 아래 계약을 따른다. 처리 경로는 WARMING_UP을 그대로 쓰기 전에 PostgreSQL과 한 번 대조한다([짧은 이력의 DB 대조 확인](#짧은-이력의-db-대조-확인)).
- AVAILABLE은 최대 창 길이만큼 관측 기반이 유지됐다는 뜻일 뿐, 모든 DB 완료 거래가 전달됐다는 보장이 아니다. 부분 키 유실·잘못된 타입·자료 개수/구성 불일치는 오류로 중단한다. 동일 개수의 값 변조·백업 시점 회귀·미전달 이벤트를 모두 탐지하지는 못한다.
- 키 임의 삭제·수정은 지원하지 않는다. DB 대조는 현재 평가 창만 보완하고 Redis의 과거 키를 수정하지 않는다.

## 저장 구조와 정밀도

| Key | 자료 구조 | 내용 |
| --- | --- | --- |
| `fds:{sourceAccountId}:transfers` | Sorted Set | member=transferId 문자열, score=completedAt epoch millis |
| `fds:{sourceAccountId}:amounts` | Hash | 거래 ID → 소수 둘째 자리의 금액 문자열 |
| `fds:{sourceAccountId}:recipients` | Hash | 거래 ID → 입금 계좌 ID 문자열 |
| `fds:{sourceAccountId}:meta` | Hash | 관측 시작 시각·정책 식별자·포화로 생략한 최신 완료 밀리초(`skippedThrough`, 선택) |

동일 거래 ID의 시각/금액/입금 계좌가 달라지면 충돌 오류다. 계좌/거래 ID는 Lua number로 바꾸지 않아 2^53 초과 Long ID도 보존한다. 금액은 NUMERIC(19,2) 입력을 검증하고 Java BigDecimal로 합산한다. 합계는 개별 거래 컬럼 한도보다 커질 수 있으며 잘라내지 않는다.

`fds-window.lua` 한 번으로 구조 검증·중복 확인·pruning·등록·TTL 갱신·관측 행 조회를 수행한다. 반환된 불변 관측 행은 Java에서 횟수/정확한 금액/수취인 수를 계산한다. 정책 식별자가 다른 기존 이력에는 쓰지 않고 중단한다. 이름의 hash tag는 키를 같은 슬롯에 묶기 위한 것이며 실제 Redis Cluster 검증은 하지 않았다.

기본 한도는 계좌당 보관 거래 **1,000건**(설정 상한 10,000)이다. 정상 이력이 꽉 차면 새 거래를 Redis에 쓰거나 기존 거래를 지우지 않는다. 현재 거래만 담은 INCOMPLETE를 DB 대조로 넘기고 최대 10,000건의 평가 창을 재구성한다. 이미 저장된 건수가 설정 상한을 넘으면 FDS_CAPACITY_EXCEEDED로 거절한다. 스크립트가 Redis를 장시간 점유하지 않도록 둔 초기 안전 한도이며 처리량을 보장하는 수치가 아니다.

Lua 실행 중 다른 명령이 끼어들지 않는다는 것과 오류 발생 시 쓰기가 rollback된다는 것은 다르다. 타입/구조/정책 등 예상 오류는 쓰기 전에 검사하지만 OOM·연결 장애 등 모든 부분 쓰기를 없애는 트랜잭션은 아니다. 오류는 전파하고 이후 부분 상태 검증으로 중단한다. Redis와 PostgreSQL의 원자성도 제공하지 않는다. 근거: [Redis Lua 실행](https://redis.io/docs/latest/develop/programmability/eval-intro/), [Spring Data Redis scripting](https://docs.spring.io/spring-data/redis/reference/redis/scripting.html).

## 9-4 규칙 평가 계약

- FdsRuleEvaluator는 스냅샷만 평가하는 순수 객체다. Redis/DB/현재 시각에 접근하지 않는다.
- app.fds.rules의 frequency-threshold=5, amount-threshold=5000000.00, recipient-threshold=4를 사용한다. 양수 설정만 허용하고 금액 임계값은 최대 소수 둘째 자리다. 임계값과 같아도 MATCHED이며 복수 규칙을 모두 반환한다.
- 규칙별 RuleResult는 코드·관측값·임계값·스냅샷의 실제 window·Decision을 포함한다. 전체 결과는 시각과 이력 정보를 가진 원본 스냅샷도 보존한다. 평가기 자체는 DB에 접근하지 않으며 9-5 저장 서비스가 MATCHED 결과를 evidence로 저장한다.
- MATCHED는 관측값이 기준 이상임을 뜻한다. AVAILABLE·DATABASE_VERIFIED·DATABASE_REBUILT에서 미달은 NOT_MATCHED, WARMING_UP·INCOMPLETE에서 미달은 INSUFFICIENT_HISTORY다. AVAILABLE은 Redis 관측 기간이 최대 창 이상일 때만 허용하고, DATABASE_VERIFIED는 그보다 짧을 때만 허용한다. 이력 부족이어도 양수 금액/건수의 관측값만으로 이미 기준을 넘었으면 MATCHED를 반환한다. 반환 목록이 비었다고 정상 처리하거나 FDS COMPLETED로 변경해서는 안 된다.
- AVAILABLE도 모든 DB 거래를 관측했다는 보장은 아니며 NOT_MATCHED는 규칙 미충족이지 실제 안전성 판정이 아니다. 전체 이력이 아직 부족하면 보수적으로 모든 미달 규칙을 INSUFFICIENT_HISTORY로 남긴다(짧은 규칙 창만 먼저 정상화하지 않음).
- 음수/0 등 불가능한 현재 거래 포함 집계, null 필드, 잘못된 시간 순서, 창 길이에 맞지 않는 이력 상태는 평가를 거부한다. FDS 상태 전이는 다음 연결 범위다.

## 9-5 Alert 저장 계약

FraudAlertService.saveMatches(snapshot)는 스냅샷을 평가하고 commit된 완료 거래·출금 계좌·밀리초 완료 시각을 확인한 뒤 MATCHED만 저장한다. 호출당 새 쓰기 트랜잭션(REQUIRES_NEW, READ_COMMITTED, 10초)이며 기존 UNIQUE 대상 ON CONFLICT DO NOTHING으로 재처리 시 최초 evidence·점수·검토/알림 상태·시각을 보존한다. 초기 상태는 OPEN/PENDING이다.

JSONB evidence는 schemaVersion=1, 거래/계좌 ID, 규칙/판정/>=, 정확한 관측값/임계값(십진 문자열), 창 길이(ISO Duration), 평가/관측/이력 시작 시각, historyStatus, riskScore를 포함한다. 전체 계좌번호나 인증정보는 넣지 않는다. app.fds.alert.frequency-score/amount-score/recipient-score 기본 40/60/50은 설정 가능한 교육용 등급(0~100)이지 사기 확률이나 합산 점수가 아니다.

WARMING_UP에서도 MATCHED 저장은 가능하지만 FDS 완료 처리를 하지 않는다. 빈 Alert 목록도 정상이라는 뜻이 아니다. 저장 서비스 직접 재호출 시 과거 Alert를 삭제/갱신하지 않으며 새롭게 충족된 규칙은 추가될 수 있다. 9-6 Listener 경로는 최초 PENDING만 처리하므로 완료/실패 거래를 자동 재평가하지 않는다. Bean은 aggregation.enabled=true일 때만 생성한다. 실제 PostgreSQL 중복 경쟁·호출 내 전체 rollback·JSONB 왕복은 대단계 종료에 검증한다.

## 9-6 연결 및 상태

Listener의 완료 검증 뒤 FdsProcessingService가 실행된다. FdsStateService.begin은 짧은 DB 행 잠금으로 PENDING → PROCESSING/시도 횟수 증가를 commit하고 DB 값으로 만든 완료 이벤트를 반환한다. Redis 집계는 DB 트랜잭션 밖에서 수행한다. finish는 현재 PROCESSING/시도 번호를 확인한 뒤 Alert 저장(MANDATORY)과 최종 상태를 같은 새 트랜잭션에 묶는다. AVAILABLE·DATABASE_VERIFIED·DATABASE_REBUILT 성공은 COMPLETED, INCOMPLETE이면 Alert를 보존하면서 FAILED/FDS_INSUFFICIENT_HISTORY다.

예외는 별도 트랜잭션에서 현재 소유 시도에만 FAILED/FDS_PROCESSING_FAILED를 기록한다. 이체 상태/잔액은 바꾸지 않는다. 실패 기록 자체가 실패하면 Listener 로그에 예외 유형을 남기며 고착 상태가 남을 수 있다. 자동 재시도·PROCESSING 회수·과거 창 재구성은 10단계 범위다. DB 선점은 Redis와 PostgreSQL 사이의 원자성을 제공하지 않는다.

## 짧은 이력의 DB 대조 확인

2026-12-16 추가. 이전에는 Redis 관측 이력이 최대 창보다 짧으면 항상 WARMING_UP이었다. 그래서 이전 거래가 없는 계좌의 첫 거래나, idle TTL(1시간)로 키가 만료된 뒤의 거래도 FAILED/FDS_INSUFFICIENT_HISTORY가 됐다. "이전 거래가 없다"와 "Redis가 이전 거래를 놓쳤다"를 구분할 수 없었기 때문이다.

2026-12-26부터 Redis 기록 직후 매 평가에서 PostgreSQL을 대조한다. 오래 관측한 계좌도 중간 거래가 빠질 수 있다.

- 출금 계좌별 완료 거래를 최대 창 기준으로 한 번 조회한다. Redis의 밀리초 기준 (시작, 종료]와 맞추기 위해 DB는 [시작+1ms, 종료+1ms) 범위를 쓴다. 독립 읽기 전용 트랜잭션의 제한 시간은 5초다.
- 양쪽 ID 집합과 빈도·금액 합계·수취인 수가 모두 같고 Redis 이력이 포화로 생략되지 않았으면 Redis 집계를 유지한다. 긴 이력은 AVAILABLE, 짧은 이력은 DATABASE_VERIFIED다.
- Redis 행을 읽었지만 ID 집합이나 집계값이 다르면 같은 조회로 읽은 완료 시각·금액·수취인으로 세 규칙을 다시 집계한다. 이 경우 DATABASE_REBUILT를 근거에 기록한다. 양쪽 합계를 더하지 않는다.
- Redis가 가득 차 거래를 생략하면 기존 거래와 만료 시각을 보존하고 meta에 생략한 최대 완료 시각을 남긴다. 오래된 거래가 빠져 새 거래를 다시 기록해도 생략 시각이 평가 창의 시작보다 뒤라면 DB 집계를 계속 사용한다. 지연 도착을 고려해 표식을 남기며 시작 경계와 같거나 더 오래된 표식은 무시한다. 기존 표식 없는 키는 호환되고 이전에 생략된 거래도 기존 행 대조로 검증한다. 포화·재충전 중에는 PostgreSQL에서 동일한 제한 조회를 먼저 수행하고 FILTER로 세 창의 빈도·정확한 금액 합계·서로 다른 수취인 수를 구한다. 결과 한 행에 창 크기와 현재 거래 ID·완료 밀리초 일치 건수도 포함한다. 검증을 통과하면 DATABASE_REBUILT를 기록하고 windowTransferIds는 빈 집합으로 둔다. 이때 빈 집합은 ID를 가져오지 않았다는 뜻이다. 규칙은 집계값을 사용한다. 반환량은 일정하지만 DB가 읽는 행 수는 여전히 창 크기에 따라 증가한다.
- 조회 결과가 10,000건을 넘거나 현재 거래의 ID와 완료 시각이 일치하는 행을 찾지 못하면 INCOMPLETE로 남긴다. 제한된 결과 일부로 창 전체를 재구성하지 않는다. 이력 부족에서도 관측값이 임계값을 넘은 경고는 보존한다.
- 미커밋 거래, 조회 이후의 변경, ID 집합과 세 집계값에 영향이 없는 Redis 값 변조는 이 대조로 확인할 수 없다. 이전 거래의 판정을 소급해 바꾸지 않는다. 기존 ID 전용 조회의 성능 수치를 새 조회 비용으로 해석하지 않는다.

선택 이유와 대안은 [설계 결정](DECISIONS.md)을 따른다.

## 연결 및 검증 범위

`app.fds.aggregation.enabled=false`가 기본이다. 로컬/운영 앱을 활성화하지 않았으며 격리된 FdsIntegrationTest에서만 활성화했다. Settlement/기존 완료 검증은 유지한다. test 프로필의 Redis 자동 구성 제외는 다른 테스트에 유지하고 FDS 테스트만 제외를 덮어써 컨테이너 접속 정보를 주입한다.

소단계 단위 검증 이후 RedisFdsWindowIntegrationTest에서 실제 Lua 실행·중복/충돌·동시 동일 시각 거래·TTL·pruning·지연/미래 거절·키 손상을 확인했다. FdsIntegrationTest는 실제 PostgreSQL과 Redis의 Listener 연결·JSONB 저장·DB UNIQUE 경쟁·최초 선점·Alert와 상태의 rollback을 검증한다. 첫 신규 통합 15개 통과 후 전체 검증에서 2개 시나리오를 추가했다. 최종 명령·결과는 [진행 상태](PROGRESS.md)를 따른다.

과거 경계와 이력 기반을 확인하는 일부 테스트는 격리된 키에 fixture를 직접 심는다. 실제 수십 분 연속 관측·모든 네트워크 분할/OOM·복구·Redis Cluster·운영 데이터 정확도를 검증한 것은 아니다. Lua가 PostgreSQL식 rollback이나 Redis/DB 원자성을 제공한다는 의미로 해석하지 않는다.
