# 진행 상태

## 15단계 이후 검증과 포트폴리오 갱신 — 2026-12-27

- `de4475c`에 반영한 애플리케이션 코드로 Java 21에서 `.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain`을 실행했다. 5분 23초에 성공했고 97개 클래스 948건의 실패·오류·건너뜀이 모두 0이었다.
- 이후 Kafka 의존성을 4.2.2로 맞춘 `62f0f66`의 [PR #34 CI](https://github.com/JunMass/realtime-transfer-fds/actions/runs/52055417330)에서 빌드·테스트, 데모 JavaScript, 이미지 빌드·검사를 통과했다. 로컬 948건은 의존성 변경 전 결과다.
- README, [설계 사례](PORTFOLIO_CASES.md), [아키텍처](ARCHITECTURE.md), [면접 복습](STAGE_15_REVIEW.md), [포트폴리오 PDF](../output/pdf/Realtime_Transfer_FDS_Portfolio.pdf)와 생성 원본을 갱신했다. [장시간 부하와 복합 장애](FDS_SOAK_RESULTS.md)에 측정 조건과 결과를 정리했다. 유입률을 고정한 비교는 후속 검증으로 남긴다.
- 문서 검증은 `python scripts/build_portfolio_pdf.py`의 7쪽 생성·본문 추출 검사, `pdftoppm -png` 렌더링과 전 페이지 육안 확인, Markdown 상대 경로와 변경한 문서 링크 검사, `git diff --check`를 통과했다. 문서 갱신 중 로컬 컴파일·단위/통합 테스트·컨테이너 빌드·부하 시험은 재실행하지 않았다.

## 장시간 부하 및 PostgreSQL·Kafka·Redis 동시 장애 검증 — 2026-12-27

기존 이력이 포화된 뒤 20분 보관 기한이 지나면 DB 행 전송이 급증했다. Redis meta에 생략된 최신 완료 밀리초를 기록하고 재충전 중에도 DB 집계를 유지했다. 늦은 중복 이벤트와 창 시작 경계, Redis 관측 하한 보존을 회귀 테스트에 추가했다. 관련 8개 클래스 107건이 통과했다.

같은 계좌 20개, 200건 단위 집중·분산 교대, 동시 요청 8개, 소비자 3개로 전후 각 31분 실행했다. 수정 전 100,800건과 수정 후 123,200건에서 잔액·FDS 경보 불일치가 없었다. 중단된 첫 재시험 53,400건은 집계에서 제외했다. 20~25분의 거래당 DB 반환량은 1,982.97 → 1행, 이력 SQL은 2.529 → 1.931ms였다. 전체 거래당 SQL은 1.703 → 1.781ms로 증가했다. 발송 속도가 고정되지 않아 전체 TPS 차이는 코드 효과로 단정할 수 없다. 동일한 유입률에서 DB CPU와 지연을 추적하는 것이 다음 과제다.

세 서비스의 응답을 격리 환경에서 12초간 동시에 멈춘 후 복원했다. 74.67초 안에 고유 거래 200건의 FDS가 자동 완료됐고 같은 200건을 재전송해도 정산과 경보 수가 유지됐다. Kafka 잔여 메시지와 DLT 0건. 개발 Compose는 사용하지 않았다. 별도 자료의 Run-Checks.ps1에서 steady 및 revised는 각각 수정 전후 소스에서 실행한다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test --tests "*FdsHistoryVerifierTest" --tests "*FdsLookupIndexIntegrationTest" --tests "*FdsIntegrationTest" --tests "*FdsRecoveryIntegrationTest" --tests "*FdsWindowCalculatorTest" --tests "*FdsRuleEvaluatorTest" --tests "*RedisFdsWindowIntegrationTest" --tests "*FdsProcessingServiceTest" --no-build-cache --console=plain
.\Run-Checks.ps1 -Repository <수정전경로> -Mode steady
.\Run-Checks.ps1 -Repository <수정후경로> -Mode combined
.\Run-Checks.ps1 -Repository <수정후경로> -Mode revised
```

## 단일 계좌 상한과 최적화 후 전체 검증 — 2026-12-26

전체 clean build가 6분 25초에 성공했다. Java 97개 클래스 947건과 Node 21건이 모두 통과했다. 격리 DB 이력 9,999건과 Redis 1,000건을 준비한 뒤 두 번 정산하는 회귀 테스트를 추가했다. 10,000번째는 DATABASE_REBUILT로 빈도 10,000건과 합계 10,009.00이 일치했다. 10,001번째는 정산과 잔액 변경은 완료됐고 FDS는 FAILED/FDS_INSUFFICIENT_HISTORY로 기록됐다. 현재 거래 10.00만으로 기준을 충족한 금액 경보는 INCOMPLETE 근거와 함께 보존됐다.

별도 PostgreSQL 16.4 컨테이너에서 6만 건 중 같은 1만 건을 대상으로 행 조회와 DB 집계를 60회씩 6쌍 교차 측정했다. 이력 검증 메서드 평균은 13.026 → 5.419ms, 컨테이너 CPU는 호출당 10.030 → 5.077ms다. 예열한 실행 계획의 공유 버퍼 적중은 양쪽 244회였다. 두 쿼리는 동일한 V8 인덱스를 사용했다. 이전 장시간 시험의 적중 증가가 고정 데이터에서 재현되지 않았다. 쓰기와 복구가 겹치는 조건에서의 원인은 미확정이다. 한도 초과 시 판정이 불완전해지는 정책은 유지했다. 다음 운영 점검 항목은 한도 도달 빈도와 이력 부족 사유별 건수다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain
node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs
# 교차 측정 자료 압축 해제 경로를 $dir에 지정
.\scripts\Invoke-LocalGradle.ps1 fdsBench --no-build-cache --console=plain --init-script "$dir/fds.gradle" "-PfdsBenchDir=$dir" -Pmode=paired -Pconsumers=3 -Pminutes=10
```

## 단일 계좌 Redis 포화 구간 이력 조회 최적화 — 2026-12-26

Redis 포화 시 PostgreSQL이 제한된 완료 거래를 직접 집계해 한 행을 반환한다. 10,001번째 행 감지와 현재 거래 완료 밀리초 대조를 유지했다. 일반 이력 대조, V8 인덱스와 스키마는 그대로다. 관련 8개 클래스 105건 통과. 5만 건에서 V8 인덱스와 집계 전 LIMIT을 확인했다.

격리 환경에서 수정 전후 각 1회, 단일 계좌 200건 × 50회, 시작 간격 12.25초, 비동기 FDS 소비자 3개와 동시 요청 8개로 측정했다. 전후 각 1만 건의 잔액, 정산, FDS 완료와 세 규칙의 경보 근거가 일치했다. 이력 SQL 누적 41.831 → 21.018초, 반환량 49,993,731 → 509,500행, 회차별 FDS 지연 p95 평균 119.905 → 97.314ms였다. 발송 대기 제외 처리 구간 48.14 → 56.89 TPS, 전체 시간 605.00 → 604.05초다. DB 공유 버퍼 적중은 16.90% 증가했다. 운영 환경에서 버퍼·CPU와 이력 상한 도달 빈도를 관측하는 것이 다음 과제다. 전체 clean build는 반복하지 않았다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test --tests "*FdsHistoryVerifierTest" --tests "*FdsLookupIndexIntegrationTest" --tests "*FdsIntegrationTest" --tests "*FdsRecoveryIntegrationTest" --tests "*FdsWindowCalculatorTest" --tests "*FdsRuleEvaluatorTest" --tests "*RedisFdsWindowIntegrationTest" --tests "*FdsProcessingServiceTest" --no-build-cache --console=plain
# 부하 자료의 스크립트를 각 버전에서 실행
.\Run-HotCost.ps1 -Repository <수정전경로> -Mode old
.\Run-HotCost.ps1 -Repository <수정후경로> -Mode new
```

## 이력 대조·재시작·복구 적체·계좌 상한 보완 — 2026-12-26

DB 조회 결과로 세 집계까지 대조하고 Kafka 중단 전 ACK를 세대로 구분했다. 복구는 16배치까지 이어서 처리하며 정상 Redis 포화 시 DB 이력으로 최대 10,000건까지 재구성한다. 첫 실행에서 모의 이력의 시간 경계 입력이 틀린 상속 테스트 2건을 확인하고 입력을 바로잡았다. 원본과 별도 Git 인덱스에서 체크아웃한 소스의 전체 빌드가 각 945건 통과했다. Node 21건과 표준 부하 6개 시나리오도 통과했다. 표준 본측정 2,400건의 잔액과 정산 건수가 일치했다.

별도 테스트 소스를 Gradle 초기화 스크립트로 주입해 실제 Kafka 두 파티션의 재시작, 작업자 포화 후 합성 PENDING 240건의 1회 복구(5.86초), 단일 계좌 1,200건의 DB 재구성, 비동기 소비자 3개와 동시 요청 8개의 3분 혼합 부하 16,400건을 확인했다. 회차별 FDS 완료 확인 시간 합 기준 초당 92.01건이다. 별도 시험은 스캔 간격을 1시간으로 두고 직접 복구를 호출했다. 단일 계좌 조회 비용은 이력에 따라 증가한다. 개발 Compose 데이터는 사용하지 않았고 배포하지 않았다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain
.\scripts\Invoke-LocalGradle.ps1 stage12Load --no-build-cache --console=plain
node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs
# 별도 검증 압축 파일을 푼 폴더에서 실행
.\Run-Probes.ps1 -Repository <저장소경로>
```

## INSERT RETURNING 반영 후 전체 빌드 및 최종 점검 — 2026-12-26

기존 개발용 PostgreSQL·Kafka·Redis를 중지한 채 이전 빌드 산출물과 검증 자료를 저장소 옆 캐시로 복사하고 해시를 대조했다. Java 21의 전체 빌드는 4분 40초, 97개 클래스 938건 통과, 실패·오류·건너뜀 0건이다. JS 21건과 구문 검사, 변경 공백 검사, 문서 상대 파일 경로 검사가 통과했다. 실행 JAR에서 변경 클래스와 V1~V8, 화면·설정·Lua 리소스를 확인했다. 이번에는 별도 부하 태스크와 이미지 스캔, 브라우저, 외부 알림·배포를 실행하지 않았다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain
node --check src/main/resources/static/demo/demo.js
node --check src/main/resources/static/demo/demo-core.js
node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs
git diff --check
```

별도 임시 복사본에서만 테스트 4건을 추가해 아래 필터로 실행했다. 기존 빌드 결과와 분리한다. 대조군 2건 통과, 경계 사례 2건 실패였다. 저장소 코드에는 수정하지 않았다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test --tests '*FdsIntegrationTest.historicalAmountMismatch' --tests '*FdsIntegrationTest.sameAmountUntouched' --tests '*TransferConsumerRestartsTest.lateAckDuring*' --no-build-cache --console=plain
```

- PostgreSQL·Redis Testcontainers에서 동일 ID의 과거 금액만 불일치시켰다. DB 합계 6.00이 임계값 5.00을 넘었지만 금액 경고가 없었고 DATABASE_VERIFIED와 COMPLETED가 기록됐다. DB 집계값과 Redis 집계값을 함께 대조할 필요가 있다.
- 레코드 좌표 없이 중단을 예약한 직후 ACK를 전달한 모의 스케줄러에서 대기 예약이 1개에서 0개로 바뀌었다. 재시작 전후의 ACK를 구별하고 실제 다중 Consumer 환경에서 순서와 복구를 검증하는 것이 다음 과제다.

## PostgreSQL INSERT RETURNING 전환과 교차 부하 검증 — 2026-12-26

기존 DB와 볼륨은 중지 상태로 유지했다. 신규 거래의 시각을 생성하는 별도 SELECT를 제거하고 INSERT에서 생성한 시각과 ID를 이벤트에 사용한다. [설계 결정](DECISIONS.md)에 트랜잭션 조건과 네이티브 저장의 제약을 기록했다. 마이그레이션과 기존 행 변경은 없다.

- 총 36쌍 중 29쌍에서 정산 처리량이 증가했다. 전체 정산 처리량은 초당 67.71건에서 69.93건으로 3.28% 증가했다. 거래별 평균 저장 시간은 2.078ms에서 1.681ms로 19.1% 감소했다. 거래당 독립 시각 조회는 4회에서 FDS용 3회로 줄었다. 워밍업 960건을 제외한 14,400건 모두 HTTP 202, 거래 내역, 잔액, FDS 완료를 확인했다.
- 격리된 Java 21과 Testcontainers에서 관련 7개 클래스 62건이 모두 통과했다. 실제 충돌·롤백과 반환 시각 일치도 검증했다. 부하는 동시 요청 8개, 1쌍 집중·10쌍 분산, 방식별 200건씩 각 6회다. 매 쌍마다 순서를 바꿨다. 정산 관측은 50ms 간격이다. 전체 clean build와 장기 부하는 이번에 실행하지 않았다.
- 측정 복사본에서 별도 제공한 Gradle 초기화 스크립트로 control 1, async 1, async 3을 각각 실행했다. 아래 $dir은 복사본 절대 경로다. 배포 소스에는 이전 저장 경로 전환 코드가 없다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test --tests '*Settlement*Test' --tests '*TransferCommandConsumerFailureIntegrationTest' --tests '*FdsIntegrationTest' --tests '*DatabaseIntegrationTest' --no-build-cache --console=plain
$opts = @('--project-dir',$dir,'fdsBench','--no-build-cache','--console=plain','--init-script',"$dir/fds.gradle","-PfdsBenchDir=$dir","-Pmode=$mode","-Pconsumers=$c",'-Pminutes=0')
& .\scripts\Invoke-LocalGradle.ps1 @opts
git diff --check
```

## DB 완료 시각 조회 부하 비교 — 2026-12-26

같은 소스의 격리 복사본에서 정산 완료 시각을 가져오는 호출만 Instant.now()와 저장소의 completionTime()으로 바꿨다. 기존 개발 DB와 토픽, Redis는 기동하지 않았다. 실제 프로젝트 코드와 기본 설정을 유지했다.

- 각 구성에서 동시 HTTP 요청 8개, 집중 1쌍과 분산 10쌍 각각 200건씩 6쌍, JVM과 DB 우선 순서를 교대했다. Testcontainers와 Java 21, FDS 및 자동 복구를 켜고 알림을 껐다. 정산 관측 주기는 50ms다. 워밍업 960건 제외 14,400건 모두 HTTP 202, 고유 정산 내역, 잔액, FDS 완료를 검증했다. 실행 3회 모두 성공했다.
- DB 방식의 시각 호출은 평균 1.245ms, p95 1.673ms였다. PostgreSQL에서 시각 SQL이 거래당 3회에서 4회로 늘었다. JPA 처리와 DB 왕복을 포함하므로 이 시간 전체를 순수 정산 지연 증가로 보지 않는다.
- 집중과 분산을 같은 건수로 합쳐 정산 건수를 측정 시간 합계로 나누면 JVM 대비 DB 처리량 변화는 동기 1개 -0.93%, 비동기 1개 -3.18%, 비동기 3개 -1.00%였다. 거래 시각 오판을 피하기 위해 현재 DB 기준을 유지한다. 원격 DB와 장기 부하는 미검증이다.
- 실제 비교는 별도 자료에 동봉한 Gradle 초기화 파일과 계측 복사본을 사용했다. 아래 명령에서 $dir은 복사본 절대 경로다. control 1, async 1, async 3으로 각각 실행했다. 이번에는 부하 검증만 수행했고 전체 빌드는 재실행하지 않았다.

```powershell
$opts = @('--project-dir',$dir,'fdsBench','--no-build-cache','--console=plain','--init-script',"$dir/fds.gradle","-PfdsBenchDir=$dir","-Pmode=$mode","-Pconsumers=$c",'-Pminutes=0')
& .\scripts\Invoke-LocalGradle.ps1 @opts
git diff --check
```

## 신규 이체의 미래 시각 오판 수정 — 2026-12-26

앱이 PostgreSQL보다 앞서면 JVM 기준 완료 시각이 DB 선점 시각보다 늦어질 수 있다. 신규 정산과 FDS 선점의 기준을 PostgreSQL `clock_timestamp()`로 통일했다. [설계 결정](DECISIONS.md)과 [운영 확인](FDS_RECOVERY.md)에 비용 및 한계를 기록했다. 기존 거래, 개발 DB와 Redis·Kafka 데이터, 미래 판정 및 재시도 기준은 변경하지 않았다.

Java 21, 격리 Testcontainers에서 다음 순서로 실행했다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test --tests '*FdsIntegrationTest.applicationClockAhead*' --tests '*FdsIntegrationTest.genuinelyFuture*' --no-build-cache --console=plain
.\scripts\Invoke-LocalGradle.ps1 test --tests '*FdsIntegrationTest' --tests '*AccountTransferTest' --tests '*SettlementServiceTest' --tests '*FdsStateServiceTest' --no-build-cache --console=plain
.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain
git diff --check
```

- 수정 전 두 사례 중 앱 시각만 30초 앞당긴 정상 이체가 FDS_EVENT_IN_FUTURE로 실패했다. 실제 DB 완료 시각을 60초 뒤로 설정한 사례는 의도대로 거부됐다. 과거 장애 시점의 시계 차이 자체는 확인할 수 없었다.
- 수정 후 선별 테스트 52건 통과. 전체 clean build는 4분 48초, 97개 클래스 938건 통과, 실패·오류·건너뜀 0건이다. 앱 시각이 앞선 정상 이체가 평가됐고 실제 미래 거래는 Redis 기록과 시도 횟수 증가 전에 차단됐다.
- 기존 부하 자료와 테스트 결과 및 JAR은 clean 전 저장소 옆 캐시에 복사해 파일별로 대조했다. 별도 부하 태스크는 재실행하지 않았다. 신규 정산당 DB 조회 1회가 추가돼 다음 성능 비교에서 비용 확인이 필요하다. PostgreSQL과 Redis의 시계 동기화도 계속 필요하다.

## FDS 병목 개선과 부하 비교 — 2026-12-26

기존 개발 컨테이너는 중지 상태로 두고 Testcontainers만 사용했다. 커밋 후 검증을 유지하면서 [선택형 비동기 FDS](FDS_RECOVERY.md)를 추가했다. 기본값은 동기다. 비동기는 자동 복구가 필요하며 ACK 시점에 평가가 끝나지 않을 수 있다. DB 대조는 순서가 필요 없는 ID 정렬만 제거했다. Consumer 기본 동시성과 커넥션 풀은 유지했다.

- 단기 각 2,400건에서 거래당 Consumer 처리 시간은 동기 1개 21.29ms, 비동기 1개 11.23ms였다. FDS 자체는 10.58ms에서 11.27ms로 늘었다. 이력 SQL의 PostgreSQL 실행은 평균 0.0992ms에서 0.0875ms였다. 단기 동시 요청 8개 분산 정산 처리량 중앙값은 변경 전 48.6건/초, 비동기 1·2·3개에서 77.8·97.3·128.9건/초였다.
- 3분씩 반복한 변경 후 동기 1개 8,000건과 비동기 3개 15,200건에서 정산·FDS 확인까지 포함한 회차별 측정 시간 합계 기준 43.9건/초와 85.7건/초였다. 분산 회차의 정산 후 FDS 지연 p95 중앙값은 13.2ms에서 56.4ms로 늘었다. 10ms 간격 표본에서 연결 사용은 최대 8개, 대기 0개였다. 우선 비동기 1개로 평가하고 분산 부하에서는 지연 허용치와 연결 여유를 확인한 뒤 늘린다.
- 워밍업 960건 제외 32,800건의 HTTP 접수, 정산 내역, 잔액, FDS 완료 검증을 통과했다. DB 조회는 500ms 간격이다. 매 회차 새 계좌를 썼으며 단일 계좌 상한 도달과 장시간 연속 유입, 운영 배포는 검증하지 않았다. 다음 검증은 장기 적체와 장애 중 복구 속도다.
- 새 리스너 테스트가 처음에 Mockito의 인자 불일치로 실패했다. 정상 입력도 명시했다. 작업 재개 후 FDS 통합 테스트 9건이 한 차례 실패했고 FDS_EVENT_IN_FUTURE가 관측됐다. Docker Desktop 재시작 뒤 같은 테스트를 수정 없이 다시 실행해 56건 모두 통과했다. 시각 차이가 원인인지는 확정하지 못했다. 최종 결과는 변경 경로 7개 클래스 56건 통과, 실패·오류·건너뜀 0건이다. 전체 clean build는 이번 변경 후 재실행하지 않았다.

부하 측정은 별도 제공한 측정 자료의 Gradle 초기화 스크립트로 실행했다. `$bench`는 압축을 푼 절대 경로다. before는 수정 전, control은 수정 후 동기, after와 soak은 비동기다. 마지막 두 인자는 Consumer 수와 반복 시간(분)이며 0은 단기 시나리오다.

```powershell
function Invoke-FdsMeasurement([string]$mode, [int]$consumers, [int]$minutes) {
    & .\scripts\Invoke-LocalGradle.ps1 fdsBench --no-build-cache --console=plain --init-script "$bench/fds.gradle" "-PfdsBenchDir=$bench" "-Pmode=$mode" "-Pconsumers=$consumers" "-Pminutes=$minutes"
}
Invoke-FdsMeasurement before 1 0
Invoke-FdsMeasurement after 1 0
Invoke-FdsMeasurement after 2 0
Invoke-FdsMeasurement after 3 0
Invoke-FdsMeasurement control 1 3
Invoke-FdsMeasurement soak 3 3
.\scripts\Invoke-LocalGradle.ps1 test --tests '*FdsEventDispatcherTest' --tests '*TransferCompletedEventListenerTest' --tests '*FdsHistoryVerifierTest' --tests '*FdsLookupIndexIntegrationTest' --tests '*FdsIntegrationTest' --tests '*FdsRecoveryIntegrationTest' --tests '*TransferCommandConsumerRestartIntegrationTest' --no-build-cache --console=plain
git diff --check
```

## 개발 DB V8 전환과 부하 검증 — 2026-12-26

`fc4c585` 기반 로컬 수정본에서 개발 PostgreSQL 16.4를 V6에서 V8로 전환했다. `pg_dump -Fc`로 V6을 보관하고 `pg_restore -f /dev/null`로 백업을 읽었다. 기존 Kafka 로그와 볼륨을 대조하고 최신 Compose로 Kafka를 교체했다. 원본과 DLT의 TopicId는 유지됐고 각 3개 파티션의 끝 offset은 모두 0이었다. 소비 그룹과 다른 DB 접속이 없는 상태에서 Kafka를 중지했다.

빌드 JAR의 Flyway와 마이그레이션을 사용해 target 8, group true, cleanDisabled true로 migrate와 validate를 실행했다. V1~V8 성공, 두 source_topic_id 열과 V8 인덱스 2개를 확인했다. 적용 전후 7개 테이블의 기존 열과 행 수가 일치했다. notification_destination 1행이 유지됐고 나머지 6개 테이블은 비어 있었다. 개발 DB에서는 기존 메시지 행의 변환 사례가 없었다.

### 실행 결과

Java 21.0.12.1과 Docker Desktop, 별도 Testcontainers를 사용했다. 마지막 명령은 저장소 밖의 추가 측정용 초기화 스크립트를 사용한다. `$bench`는 별도 제공한 측정 자료의 압축을 푼 절대 경로다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain
.\scripts\Invoke-LocalGradle.ps1 stage12Load --no-build-cache --console=plain
.\scripts\Invoke-LocalGradle.ps1 fdsBench --no-build-cache --console=plain --init-script "$bench/fds.gradle" "-PfdsBenchDir=$bench"
git diff --check
```

- 전체 빌드 4분 44초, 96개 클래스 928건 통과. 기본 부하·장애 검증 2분 11초, 6건 통과. FDS 활성화 추가 검증 1분 34초, 1건 통과. 실패·오류·건너뜀 0건.
- HTTP로 1쌍 집중 또는 10쌍 분산, 동시 요청 1개 또는 8개, 각 조건 200건씩 3회 측정했다. 워밍업 480건을 제외한 총 4,800건 모두 HTTP 202와 정산 완료를 확인했다. 요청 내용과 잔액이 일치했고 미확정 및 관측 오류가 없었다. FDS 활성화 2,400건 모두 FDS 완료를 확인했다.

| FDS | 유형 | 동시 요청 | 정산 건/초 | HTTP p95 ms | 정산 관측 p95 ms | 정산 후 FDS p95 ms |
|---|---|---:|---:|---:|---:|---:|
| 꺼짐 | 집중 | 1 | 55.2 | 16.5 | 519.6 | – |
| 꺼짐 | 분산 | 1 | 55.6 | 16.7 | 515.8 | – |
| 꺼짐 | 집중 | 8 | 78.1 | 21.9 | 1786.9 | – |
| 꺼짐 | 분산 | 8 | 78.1 | 21.6 | 1910.0 | – |
| 켜짐 | 집중 | 1 | 48.5 | 16.5 | 1149.5 | 13.8 |
| 켜짐 | 분산 | 1 | 48.7 | 16.6 | 1280.8 | 14.1 |
| 켜짐 | 집중 | 8 | 48.5 | 22.2 | 3788.8 | 15.2 |
| 켜짐 | 분산 | 8 | 55.4 | 21.9 | 3311.8 | 12.0 |

각 수치는 회차별 측정값의 중앙값이다. 정산 관측은 요청 시작부터 DB에서 처음 확인할 때까지로 500ms 폴링 지연을 포함한다. FDS 시간은 완료된 거래의 updated_at과 completed_at 차이로 근사했다. Consumer 1개, 파티션 3개, 알림과 자동 복구를 끈 로컬 단기 측정이다. 동시 요청 8개에서 FDS를 켜면 정산 처리량이 약 29~38% 감소했다. FDS 전체 경로를 켠 효과이며 새 DB 대조만의 비용은 분리하지 않았다. 운영 최대 처리량이나 장기 안정성은 검증하지 않았다.

## 15단계 이후 유지보수 · 이체 결과와 FDS 복구 점검 — 2026-12-26

- 기존 작업 브랜치를 보존하고 로컬 main을 origin/main의 `fc4c585`까지 fast-forward했다. 점검 후 수정은 `fix/transfer-review-followup`에서 진행했다.
- 개발 환경의 Flyway 이력은 V6였다. 확인한 업무 테이블과 Redis 키는 비어 있었고 원본·DLT의 모든 파티션 끝 offset은 0이었다. 이전 Kafka는 볼륨 밖에 실제 로그를 기록했다. 정상 종료 후 로그를 별도 tar로 백업하고 비어 있던 개발용 Kafka 볼륨에 복사한 뒤 파일을 대조했다. 기존 컨테이너를 보존하고 개발 DB에 V7·V8을 적용하지 않았다. 다음 기동은 [로컬 가이드](LOCAL_DEMO_TEST_GUIDE.md)를 따른다.
- 같은 화면에서 재전송한 요청의 이전 실패를 새 전송 결과로 단정하지 않는다. 결과와 재전송 대상 ID를 고정 표시하고 늦은 계좌 응답을 알림과 실패 집계에서 제외한다. Consumer 상태에 따라 전송을 제한하고 연결 해제 시 입력값을 지운다.
- FDS는 기한을 넘길 재시도를 예약하지 않는다. 평가마다 완료 거래 ID를 DB와 대조하고 누락 시 조회 한도 안에서 해당 평가의 집계를 다시 계산한다. Kafka는 실패한 파티션의 진행을 확인한 뒤 재시작 횟수를 초기화한다. API와 메시지의 필드 타입 검사를 강화하고 예외 원문이 로그에 남는 두 경로를 수정했다.

### 검증

사용자가 격리 통합 테스트에 사전 동의했다. 아래 명령은 저장소 루트의 별도 PowerShell에서 Java 21과 Docker Desktop으로 실행했다. 개발 Compose와 분리된 Testcontainers를 사용했다.

```powershell
$env:JAVA_HOME=(Resolve-Path .gradle/verification-jdk/jdk-21.0.12.1+1).Path
$testArgs=@('test','--no-build-cache','--console=plain')
$isolated=@('FdsIntegrationTest','FdsRecoveryIntegrationTest','FdsLookupIndexIntegrationTest','RedisFdsWindowIntegrationTest','TransferCommandConsumerRestartIntegrationTest','TransferCommandConsumerFailureIntegrationTest','TransferCommandConsumerIntegrationTest')
foreach ($sourceTest in (Get-ChildItem src/test/java -Recurse -Filter '*Test.java' | Where-Object { $_.BaseName -in $isolated -or $_.Name -notmatch 'IntegrationTest|RealtimeTransferApplicationTest|ProducerUnavailableBrokerTest|SlackHttp|OperationsConfigurationTest|TransferConsumerHealthIndicatorTest' })) { $testArgs += @('--tests', $sourceTest.BaseName) }
& .\scripts\Invoke-LocalGradle.ps1 @testArgs
node --check src/main/resources/static/demo/demo.js
node --check src/main/resources/static/demo/demo-core.js
node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs
git diff --check
```

- Java 81개 클래스 846건 통과, 실패·오류·건너뜀 0건. FDS 집계 누락과 복구, 조회 인덱스, Kafka 소비 실패 및 재시작을 포함한다. 다중 파티션 ACK 순서별 검증은 단위 테스트로 수행했다.
- JS 구문 검사 및 21건 통과. 별도로 이전 브랜치의 화면 회귀 테스트 6건도 수정본에서 모두 통과했다. 수정 전에는 이 중 3건이 실패했다. 변경 공백 및 문서 상대 경로 검사도 통과했다.
- 전체 clean build, 실제 브라우저·Slack·EC2, 이미지 검사, 부하 측정은 실행하지 않았다. 화면 세션 밖에서는 전송별 실패를 식별할 수 없다. DB 대조는 조회 시점에 커밋된 거래까지만 반영한다. 추가 조회에 따른 부하와 지연은 별도 측정이 필요하다.

## 주간 점검 시각을 일요일 19:00으로 변경 — 2026-12-20

사용자 요청("시간을 오늘 오후 7시로 바꾸자")으로, 주간 점검 예약을 월요일 03:00 KST(`0 18 * * 0`)에서 일요일 19:00 KST(`0 10 * * 0`, 일요일 10:00 UTC)로 옮겼다. 매주 한 번이라는 점은 같다. 이 변경이 그 전에 main에 들어가면 첫 예약 실행은 2026-12-20 19:00 KST다.

- **바꾼 것:** `.github/workflows/ci.yml`의 cron과 주석, [이미지 CI](IMAGE_CI.md#주간-점검--2026-12-19-추가)의 실행 시각, README 검증 표.
- **한계 추가:** GitHub 예약 실행은 붐빌 때(특히 매시 정각) 늦게 시작되거나 그 회차를 건너뛸 수 있다. 이미지 CI 문서에 적었다.
- **확인:** `git diff --check` 통과, 바꾼 문서의 상대 링크·anchor 검사. 워크플로 YAML은 PR CI가 그대로 읽어 돌리는 것으로 확인한다. 로컬 컴파일·테스트는 실행하지 않았다(코드 변경 없음).
- **아직 보지 못한 것:** 예약 시각에 저절로 시작되는지는 첫 예약 실행 뒤 확인한다.

## 주간 점검 수동 실행 — 2026-12-20

사용자 요청("좀 빨리 하면 안되나?")으로, 첫 예약 실행(2026-12-21 03:00 KST)을 기다리지 않고 같은 CI 워크플로를 main(`b19b4d5`)에서 수동으로 돌렸다(`gh workflow run ci.yml --ref main`). 수동 실행도 예약 실행과 같이 Gradle 빌드 캐시를 끄고 최신 취약점 DB로 이미지를 검사한다. PR 27~31을 합친 뒤 캐시 없이 돈 첫 실행이다.

- **실행 [50565106547](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50565106547):** 성공. 01:28:58Z에 시작해 7분 20초 걸렸다.
  - build: `BUILD_CACHE_FLAG=--no-build-cache`로 `./gradlew clean build`가 돌았고, 캐시에서 가져온 작업(FROM-CACHE)은 0개였다. `test` 작업은 약 4분 30초였다.
  - 데모 JavaScript 테스트: 성공.
  - 이미지 빌드·검사: Grype v0.118.0, 취약점 DB v6.1.11(2026-12-19T00:16:55Z 빌드). 264개 패키지에서 144건이 매칭됐지만 HIGH 이상 기준을 넘지 않아 통과했다. 예외 목록의 검토 기한도 지나지 않았다.
- **아직 보지 못한 것:** 예약 시각에 저절로 시작되는지는 수동 실행으로 확인할 수 없다. 첫 예약 실행이 끝나면 확인한다. [이전 수동 실행 기록](#ci-수동-실행-확인--2026-12-19)의 "아직 보지 못한 것"과 같은 항목이다.
- 문서만 바꿨으므로 로컬 컴파일·단위 테스트·컨테이너 빌드는 실행하지 않았다. 문서 확인은 `git diff --check`와 상대 링크·anchor 검사로 했다.

## 개발용 DB에 V7·V8 적용 — 2026-12-20

사용자 요청("남은거하자"에서 "개발 DB에 V7·V8 적용" 선택)으로, 로컬 데모용 개발 스택(`realtime-transfer-fds-*` 컨테이너 3개)을 최신 main(`82bd1a1`)으로 한 번 띄워 마이그레이션을 적용했다. 데이터는 지우지 않았다.

1. **적용 전 확인 (조회만):** Flyway 이력은 V6까지였다. `settlement` 그룹 lag은 모든 파티션에서 0이었다(파티션 0: 10/10, 2: 6/6, 1: 메시지 없음). 남은 FDS 작업(PENDING·PROCESSING·재시도 대기 FAILED)은 0건이었다. 기존 기록은 메시지 처리 16건, 메시지 감사 2건, FDS 경보 3건이었다.
2. **기동:** [로컬 데모 가이드](LOCAL_DEMO_TEST_GUIDE.md#1-4-로컬-이체fds-활성-서버-실행)의 1-4 절차 그대로 처리 활성 서버를 띄웠다. Flyway가 V7·V8을 적용했고(`now at version v8`), 서버는 7.8초 만에 떴다.
3. **적용 결과:** 기존 처리 기록 16건과 감사 2건에는 예약 ID `AAAAAAAAAAAAAAAAAAAAAA`가 들어갔다. `account_transfer` 인덱스는 `idx_account_transfer_source_completed_at`과 `idx_account_transfer_fds_unfinished`로 바뀌었다.
4. **정상 이체 1건:** 검증용 계좌 2개(`V8-CHECK-SRC-20261220` 잔액 10000.00, `V8-CHECK-DST-20261220` 잔액 0)를 만들고 1000.00을 보냈다. 202 접수 뒤 결과 조회는 거래 COMPLETED, FDS COMPLETED(시도 1회, 경보 0)였다. 잔액은 9000.00/1000.00이 됐다.
   - 새 처리 기록에는 `kafka-topics --describe`가 보여 주는 `transfer-command`의 실제 TopicId가 들어갔다.
   - 처리 뒤 lag은 모든 파티션에서 0이었다. readiness는 200, info의 `transferConsumer`는 RUNNING, 자동 재시작은 IDLE 0/3이었다.
   - 새 계좌의 첫 거래라 FDS가 이력 대조 경로를 탔을 것으로 보지만, 그 경로를 탔는지는 따로 확인하지 않았다.
5. **로그:** 앱 로그에 ERROR 0줄. 토큰 원문과 그 해시는 0건이었다("bearer"는 Kafka 클라이언트 설정 이름 `sasl.oauthbearer.*`뿐이었다).
6. **정리:** 직접 띄운 앱 프로세스를 종료했다(bootRun은 그 때문에 실패 코드로 끝났다). 컨테이너 3개는 원래대로 멈췄고, 직접 켠 Docker Desktop도 껐다. 검증용 계좌 2개와 이체 1건은 개발 DB에 남아 있다.

문서만 바꿨으므로 로컬 컴파일·단위 테스트·컨테이너 빌드는 실행하지 않았다. 문서 확인은 `git diff --check`와 상대 링크·anchor 검사로 했다.

## README 한계 절 보강 — 2026-12-19

사용자 요청("README에 추가")으로, 단계 종료 뒤 더한 개선 세 가지의 한계를 README "보장하지 않는 것" 절에 짧게 적었다. 대상은 [정산 리스너 자동 재시작](#정산-리스너-자동-재시작-추가--2026-12-19), [처리 기록 키의 TopicId](#처리-기록-키에-kafka-topicid-추가--2026-12-19), [FDS 조회 인덱스](#fds-조회-인덱스-정비--2026-12-19)다. 설계 결정 문서의 "보장하지 않는 범위"를 줄인 것이고 새 주장은 없다.

- 문서 확인: `git diff --check` 통과. README와 PROGRESS의 상대 링크·anchor를 검사했다(누락 0).
- 문서만 바꿨으므로 로컬 컴파일·단위 테스트·컨테이너 빌드는 실행하지 않았다.

## FDS 조회 인덱스 정비 — 2026-12-19

사용자 요청("FDS 복구 인덱스")으로, FDS 이력 대조와 복구 후보 조회가 쌓인 이력에 비례해 느려지던 인덱스를 바꿨다. 설계와 대안은 [설계 결정](DECISIONS.md#fds-이력-대조와-복구-조회의-인덱스를-쿼리-모양에-맞춘다--2026-12-19)에 있다.

**바꾼 것**
- **V8 마이그레이션:** `V8__index_fds_lookups.sql`.
  - `idx_account_transfer_source_account (source_account_id)` → `idx_account_transfer_source_completed_at (source_account_id, completed_at)`
  - `idx_account_transfer_fds_recovery (status, fds_status, fds_attempt_count)` → `idx_account_transfer_fds_unfinished (completed_at, id)`, FDS 작업이 남은 행만 담는 부분 인덱스
- **`FdsHistoryVerifier`:** 이력 대조 SQL을 `SQL` 상수로 뺐다. 테스트가 같은 문장의 실행 계획을 검사하기 위해서이고, 동작은 같다.
- **`FdsRecoveryCandidates`:** SQL 위에 부분 인덱스와의 관계를 주석으로 남겼다.
- **테스트:** 새 `FdsLookupIndexIntegrationTest`(Testcontainers PostgreSQL). `PendingBacklogIntegrationTest`의 10만 건 테스트에 미처리 수 조회의 실행 계획 검사를 추가했다.

**검증**
- **실행 계획 측정 (Docker Desktop 29.6.2):** 일회용 `postgres:16.4-alpine` 컨테이너(호스트 포트 없음)에 V1~V7을 적용하고 합성 데이터를 넣었다.
  - 데이터: 계좌 10,000개, 90일에 걸친 완료 이체 2,000,000건. 계좌 1이 200,000건을 보낸다. 재시도가 끝난 FDS 실패 5,049건, 미처리 행 370건(유예가 지난 PENDING 200, 방금 된 PENDING 100, 재시도 FAILED 50, PROCESSING 20).
  - 애플리케이션과 같은 파라미터 타입의 prepared statement를 한 번 실행해 캐시를 데운 뒤 `EXPLAIN (ANALYZE, BUFFERS)`로 쟀다. V8을 적용하고(3초) `ANALYZE` 뒤 같은 쿼리를 다시 쟀다.

| 쿼리 | V7까지 | V8 |
| --- | --- | --- |
| 이력 대조, 이체 20만 건 계좌, 10분 창(15건) | Parallel Bitmap Heap Scan, 85.3 ms, 버퍼 34,660 (66,662행 걸러냄) | `source_completed_at` 범위 검색, 0.21 ms, 버퍼 7 |
| 이력 대조, 일반 계좌(이체 180건) | 0.57 ms, 버퍼 183 | 0.11 ms, 버퍼 3 |
| 복구 후보 20건 | BitmapOr + 정렬, 4.6 ms, 버퍼 135 (5,134행 걸러냄) | `fds_unfinished` 순서대로 읽기, 0.08 ms, 버퍼 6 |
| FDS 미처리 수(최대 1,001행) | 0.32 ms, 버퍼 11 | 0.23 ms, 버퍼 19 |

  - 인덱스 크기: 이력용 16 MB → 60 MB, 복구용 13 MB → 32 kB.
  - 같은 데이터에서 인덱스 사용을 끄고(`enable_indexscan`·`enable_bitmapscan`·`enable_indexonlyscan` off) 돌린 결과와, 켜고 돌린 결과의 정렬된 id 목록 md5가 같았다(복구 335행, 이력 15행).
  - 재사용되는 prepared statement의 generic plan(`plan_cache_mode = force_generic_plan`)에서도 복구 조회는 부분 인덱스를 썼다.
  - 새 통합 테스트와 같은 데이터(끝난 이체 50,000건)를 같은 컨테이너의 별도 DB에 넣고 계획과 결과(복구 3건, 이력 54건)를 미리 확인했다. 끝난 뒤 컨테이너와 익명 볼륨을 지웠다.
  - 숫자는 이 합성 데이터에서 한 번 잰 값이다. 쓰기 쪽 비용은 재지 않았다.
- **로컬 컴파일 (`Invoke-LocalGradle.ps1`):** scratchpad init 스크립트로 `-Xlint:deprecation,removal,unchecked,rawtypes`를 켜고 `compileJava compileTestJava`. BUILD SUCCESSFUL, 경고 0.
- **로컬 단위 테스트:** `FdsHistoryVerifierTest`, `FdsRecoverySchedulerTest`, `PendingBacklogObservationTest`, `FdsProcessingServiceTest` 4개 클래스 36개 통과, 실패 0.
- **통합 테스트 (Testcontainers):** 로컬에서는 실행하지 않았다. [PR 29](https://github.com/JunMass/realtime-transfer-fds/pull/29) CI(`77e901c`)의 `./gradlew clean build`에서 `test` 작업이 캐시 없이 돌아 통과했다(build job 6분, 그중 `test` 약 4분 46초). `test`는 `stage12-load` 태그만 빼고 모두 실행한다. 이미지 빌드·검사 job도 통과했다.
  - `FdsLookupIndexIntegrationTest`: V8이 두 인덱스를 바꿨는지, 복구 조회가 부분 인덱스로 기한이 된 3건만 오래된 순으로 돌려주는지, 이력 대조가 새 인덱스로 10분 창만 읽어 54건을 돌려주는지.
  - 기존 FDS·미처리 집계 통합 테스트가 V8 위에서 그대로 통과하는지.
- 문서 확인: `git diff --check` 통과. 바꾼 문서 3개(PROGRESS, DECISIONS, PENDING_BACKLOG)의 상대 링크·anchor 302개 중 누락 0.

## 정산 리스너 자동 재시작 추가 — 2026-12-19

사용자 요청("리스너 정지 정책")으로, 알 수 없는 오류로 멈춘 정산 리스너가 짧은 장애 뒤에도 앱을 재시작해야만 다시 돌던 문제를 고쳤다. 정지 원칙(ACK하지 않고 멈춤)은 그대로이고, 정지 뒤 정해진 간격으로 몇 번만 다시 켠다. 설계와 대안은 [설계 결정](DECISIONS.md#알-수-없는-오류로-멈춘-정산-리스너를-몇-번만-자동으로-다시-켠다--2026-12-19)에 있다.

**바꾼 것**
- **`TransferConsumerRestarts`(새 클래스):** 재시작 간격·횟수·초기화·종료 중 처리를 맡는다. 데몬 스레드 하나로 예약한다.
- **`RestartingContainerStoppingErrorHandler`(새 클래스):** 기존 정지 처리기를 그대로 쓰고, 멈추기 직전에 재시작을 요청한다.
- **`TransferCommandConsumer`:** ACK 뒤에 진행을 알려 횟수를 0으로 돌린다.
- **`WorkerInfoContributor`:** info의 `transferConsumer.restart`에 상태를 보여 준다.
- **`application.yml`:** `app.kafka.consumer.transfer-command.restart-delays: 30s,2m,10m`. 빈 값이면 자동 재시작을 끈다.
- **기존 실패·정상 경로 통합 테스트:** 리스너를 직접 다시 켜는 테스트라 자동 재시작을 끄도록 설정했다.

**검증**
- **로컬 컴파일 (`Invoke-LocalGradle.ps1`):** scratchpad init 스크립트로 `-Xlint:deprecation,removal,unchecked,rawtypes`를 켜고 `compileJava compileTestJava`. BUILD SUCCESSFUL, 경고 0.
- **로컬 단위 테스트:** 바꾼 범위 9개 클래스 81개 통과, 실패 0.
  - `TransferConsumerRestartsTest` 12개: 가짜 스케줄러로 간격 순서, 소진, 초기화, 다음 재시작 시각, 중복 정지 보고, 덜 멈춘 컨테이너, 수동 시작, 시작 실패, 종료 중, 컨테이너 없음, 끔, 잘못된 간격을 확인했다.
  - `KafkaConsumerErrorConfigurationTest` 5개: 쉼표·YAML 목록 읽기, 빈 값, 오류 처리기 연결, 정지 처리기가 여전히 컨테이너를 멈추는지(Spring Kafka 4 기본값 `stopAbnormally`).
  - 그 밖에 `TransferCommandConsumerTest`(ACK 뒤에만 진행 보고), `WorkerInfoContributorTest`(재시작 상태 출력·비활성 시 생략·예외 숨김)와 기존 관련 테스트.
- **통합 테스트 (Testcontainers):** 로컬에서는 실행하지 않았다. [PR 28](https://github.com/JunMass/realtime-transfer-fds/pull/28) CI의 전체 `test`가 캐시 없이 돌아 통과했다(build job 5분 25초). 새 `TransferCommandConsumerRestartIntegrationTest`(간격 1초·1초)의 시나리오는 두 가지다.
  - 한 번 실패하고 풀리는 오류: 자동 재시작 뒤 정산이 한 번만 되고 offset 1이 커밋된다.
  - 계속되는 오류: 재시작 2번을 쓰고 멈춘 채 대기한다. 정산 시도 3번, 감사·DLT·거래 0건, offset은 넘어가지 않는다. 수동 시작 뒤에는 처리된다.
- **고치기 전·후 실제 재현 (Docker Desktop 29.6.2):** 일회용 Compose 프로젝트 `fds-restart-check`(포트 18080)에서 했다. 사용자의 `fds-quickstart` 볼륨과 이미지는 건드리지 않았고, 앱 이미지는 별도 태그로 빌드했다. 이체 접수 API는 Kafka에 발행만 하므로 DB가 멈춰 있어도 202를 받는다.
  1. 고치기 전 코드(main `33cb3c8`, git worktree)로 기동하고 정상 이체 1건을 처리했다. 리스너는 RUNNING이었다.
  2. PostgreSQL 컨테이너를 멈추고 이체를 보냈다. 5초 뒤 리스너가 멈췄다(앱 로그 기준). DB는 멈춘 지 14초 뒤 다시 켰다.
  3. DB가 돌아오고 75초가 지나도 리스너는 STOPPED였다. readiness는 503, 결과 조회는 404, 파티션 0은 lag 1이었다. **문제가 재현됐다.**
  4. 같은 볼륨에서 앱만 이 브랜치(`06770b2`)로 다시 빌드해 기동했다. 앱을 새로 켰기 때문에 밀린 이체는 처리됐다(자동 재시작의 효과가 아니다). info에는 `restart: IDLE, used 0, limit 3`이 나왔다.
  5. 같은 장애를 다시 만들었다. 리스너가 멈추며 `UnknownHostException`을 원인으로 "Automatic restart 1 of 3 in PT30S"를 남겼고, info는 SCHEDULED와 다음 재시작 시각을 보였다. DB는 리스너가 멈추고 9초 뒤 돌아왔다.
  6. 리스너가 멈추고 30초 뒤 스스로 다시 켜져 이체를 처리했다. 결과는 COMPLETED, lag 0, readiness 200이었고 횟수는 0으로 돌아왔다.
  7. 이 일회용 앱만 간격을 5초·5초로 줄이고(`APP_KAFKA_CONSUMER_TRANSFERCOMMAND_RESTARTDELAYS`) DB를 멈춘 채 두었다. 재시작 2번을 다 쓰고 EXHAUSTED로 멈췄다.
  8. DB가 돌아오고 30초가 지나도 EXHAUSTED·STOPPED, readiness 503, lag 1로 남았다. 앱을 재시작하자 그 이체가 처리됐다.
  9. 최종 잔액은 96000.00/4000.00이고 거래는 4건이다. 앱 로그에 Bearer·Authorization 문자열은 0건이었다. 끝난 뒤 이 프로젝트만 `down -v`로 볼륨 5개를 지우고, 별도 이미지 태그와 worktree도 지웠다. 직접 켠 Docker Desktop도 껐다.
- 3단계 결과는 "고치기 전에는 사람이 다시 켜야 했다"를 보여 줄 뿐이다. 모든 정지 원인이 재시작으로 풀린다는 뜻은 아니다. 계속되는 원인은 7·8단계처럼 횟수를 다 쓰고 멈춘다.
- 문서 확인: `git diff --check` 통과. 바꾼 문서 3개(PROGRESS, DECISIONS, OPERATIONS_HEALTH)의 상대 링크·anchor 297개 중 누락 0.

## 처리 기록 키에 Kafka TopicId 추가 — 2026-12-19

사용자 요청("처리 기록 키 개선")으로, 토픽이 다시 만들어지면 새 이체가 조용히 건너뛰어지던 문제를 고쳤다. 이 문제는 [한 줄 실행 확인](#한-줄-실행-추가--2026-12-19) 때 찾았다. 설계와 대안은 [설계 결정](DECISIONS.md#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)에 있다.

**바꾼 것**
- **V7 마이그레이션:** `V7__add_source_topic_id.sql`. `transfer_message_state`와 `audit_log`에 `source_topic_id`를 추가하고, 기본키·감사 유일 제약·형식 CHECK에 넣었다. 예전 행에는 예약 ID `AAAAAAAAAAAAAAAAAAAAAA`를 넣었다.
- **`KafkaTopicIds`(새 클래스):** Admin API로 TopicId를 조회해 캐시한다. 정산 컨테이너의 리밸런스 리스너로도 쓴다.
- **`TransferRecordProcessor`:** 식별자에 TopicId를 넣는다. 처리 기록이 이미 있으면 TopicId를 다시 조회한다.
- **`TransferMessageStateStore.prepare`:** 새 행을 만들었는지 돌려준다.
- **`TransferFailureRecoveryService`:** 그룹 대신 식별자를 받고, 저장된 감사의 TopicId까지 검사한다.
- **`AuditLog`·`AuditLogRepository`·`AuditLogService`:** TopicId 필드와 조회를 추가했다.
- **바꾸지 않은 것:** API 응답, DLT 헤더, FDS.

**검증**
- **로컬 컴파일 (`Invoke-LocalGradle.ps1`):** scratchpad init 스크립트로 `-Xlint:deprecation,removal,unchecked,rawtypes`를 켜고 `compileJava compileTestJava`. BUILD SUCCESSFUL, 경고 0.
- **로컬 단위 테스트:** 바꾸거나 새로 만든 단위 테스트 8개 클래스 147개 통과, 실패 0. 새로 넣은 시나리오는 아래와 같다.
  - `KafkaTopicIdsTest`: 캐시, 재조회, 할당 때 캐시 비우기, 쓸 수 없는 ID, 컨테이너 연결.
  - 처리기: 새 메시지, 재전달, 재생성 토픽의 성공·실패, TopicId 조회 실패.
  - 복구 서비스: 다른 레코드의 식별자 거부, 감사의 TopicId.
- **통합 테스트 (Testcontainers):** 로컬에서는 실행하지 않았다. [PR 27](https://github.com/JunMass/realtime-transfer-fds/pull/27) CI에서 전체 `test`가 캐시 없이 돌아 통과했다(build job 5분 7초). 새로 넣은 것은 아래와 같다.
  - V7을 예전 처리 기록과 감사 행에 적용하는 테스트 2개
  - DB 제약
  - 같은 좌표에서 서로 다른 토픽 세대의 감사
  - 예전 토픽의 offset 0이 완료된 뒤, 다시 만든 토픽의 offset 0 정산
- **고치기 전·후 실제 재현 (Docker Desktop 29.6.2):** 일회용 Compose 프로젝트 `fds-topicid-check`(포트 18080)에서 했다. 사용자의 `fds-quickstart` 볼륨과 이미지는 건드리지 않았고, 앱 이미지는 별도 태그로 빌드했다.
  1. 고치기 전 코드(main `7ef55f9`, git worktree)로 기동했다. 계좌 2개를 만들고 이체 2건을 보냈다. 파티션 0의 offset 0·1이 COMPLETED가 됐다.
  2. 이 프로젝트의 Kafka 볼륨만 지우고 다시 기동했다. TopicId가 `ecget0j0SRqZVDEpe5tevA`에서 `oC1rq1aHSMGFacmi1L7nMQ`로 바뀌었다.
  3. 고치기 전 코드로 새 이체 1건을 보냈다. 202로 접수됐고 offset 0이 커밋됐다(lag 0). 그런데 거래는 2건 그대로, 잔액도 그대로, 감사 0건, 결과 조회는 404였다. **문제가 재현됐다.**
  4. 같은 볼륨에서 앱만 이 브랜치(`5f36bef`)로 다시 빌드해 기동했다. V7이 적용됐고, 예전 처리 기록 2건에는 예약 ID가 들어갔다.
  5. 새 이체 2건을 보냈다. offset 1(예전 키라면 겹치는 자리)과 offset 2 모두 COMPLETED가 됐다. 잔액은 96000.00/4000.00, 거래는 4건이다. 처리 기록의 TopicId는 `kafka-topics --describe`의 값과 같았다.
  6. 잔액 부족 이체 1건을 보냈다. 결과는 UNKNOWN·INSUFFICIENT_BALANCE다. FINAL_FAILURE·DLT_PUBLISHED 감사와 FAILED 처리 기록에 새 TopicId가 들어갔고, DLT에 1건이 쌓였다.
  7. 앱 로그에 ERROR/exception은 0건이었다. 끝난 뒤 `down -v`로 이 프로젝트의 볼륨 5개를 지우고, 별도 이미지 태그와 worktree도 지웠다. 직접 켠 Docker Desktop도 껐다.
- 3단계에서 건너뛴 이체는 고친 뒤에도 돌아오지 않았다. 그 메시지는 이미 ACK됐기 때문이다.
- 개발용 DB에는 V7을 적용하지 않았다(개발 앱을 켜지 않았다). 다음에 켤 때 적용된다. 그 전에 consumer lag이 0인지 확인한다.
- 문서 확인: `git diff --check` 통과. 바꾼 문서 4개(PROGRESS, DECISIONS, QUICKSTART, KAFKA_TOPICS)의 상대 링크·anchor 295개 중 누락 0.

## 테스트 코드 경고 정리 — 2026-12-19

사용자 요청("테스트 경고 정리")으로, [작은 정리](#작은-정리-오래된-개요-수치와-컴파일-경고--2026-12-19) 때 범위 밖으로 남긴 테스트 코드 경고 56개를 모두 없앴다. 테스트의 검사 내용은 바꾸지 않았다.

**왜 정리했나:** 경고가 쌓여 있으면 새로 생긴 경고가 묻힌다. deprecated API는 다음 라이브러리 업그레이드에서 사라질 수 있다.

**바꾼 것 (테스트 코드 14개 파일)**
- **Mockito raw 타입 matcher (unchecked 38개, 19곳):** `any(RedisScript.class)`, `any(RowMapper.class)`, `any(HttpResponse.BodyHandler.class)`, `any(ConsumerRecord.class)`를 타입 있는 helper로 바꿨다.
  - helper 4개: `anyScript()`, `anyRowMapper()`, `anyBodyHandler()`, `anyRecord()`. 각각 `return any();` 한 줄이고, 타입은 운영 코드와 같다(`RedisScript<List<?>>`, `RowMapper<Instant>`, `ConsumerRecord<byte[], byte[]>` 등).
  - `RedisFdsWindowStoreTest`의 응답 stub 두 곳은 `doReturn(...).when(redis)`로 바꿨다. 스크립트 결과 타입이 `List<?>`라 `thenReturn(List<String>)`이 컴파일되지 않기 때문이다.
  - 차이: `any(Class)`는 null 인자와 맞지 않지만 `any()`는 맞는다. 바꾼 곳은 모두 null이 오지 않는 인자다.
- **Jackson 3 (deprecation 15개):** `asText()` → `asString()`, `textValue()` → `stringValue()`. `javap -c`로 보면 jackson-databind 3.1.8에서 예전 메서드는 새 메서드를 그대로 부른다.
- **Kafka (deprecation 2개):** `close(Duration)` → `close(CloseOptions.timeout(...))`. kafka-clients 4.1.2의 두 consumer 구현 모두 예전 메서드가 새 메서드를 그대로 부르는 것을 `javap -c`로 확인했다.
- **AssertJ (deprecation 1개):** `catchThrowableOfType(callable, 타입)` → `catchThrowableOfType(타입, callable)`. 3.27.7에서 인자 순서만 바뀐 메서드다.

**검증 (Windows 로컬, `Invoke-LocalGradle.ps1`)**
- 경고 진단: scratchpad init 스크립트로 `-Xlint:deprecation,removal,unchecked,rawtypes`를 켜고 `compileJava compileTestJava --rerun-tasks --no-daemon`을 실행했다. BUILD SUCCESSFUL. 경고는 운영 코드 0개, 테스트 코드 56 → 0개다.
  - 첫 시도는 위 `thenReturn` 문제로 컴파일 오류 2개가 났고, `doReturn`으로 고친 뒤 통과했다.
- 기본 빌드: lint 없이 `compileTestJava --rerun`을 실행했다. deprecation·unchecked 안내(Note) 줄도 사라졌다.
- 단위 테스트: 바꾼 단위 테스트 9개 클래스를 `test --tests`로 실행했다. 132개 통과, 실패 0, 건너뜀 0(XML 결과 집계).
  - 대상: `RedisFdsWindowStoreTest`, `NotificationStateServiceTest`, `NotificationRecoveryTest`, `SlackWebhookClientTest`, `SlackHttpIntegrationTest`(JDK 내장 HTTP 서버, Docker 없음), `FraudAlertServiceTest`, `PendingBacklogInfoContributorTest`, `TransferCommandTest`, `TransferDltPublisherTest`.
- 통합 테스트: Testcontainers 테스트 5개 클래스는 로컬에서 컴파일만 했다. 대상은 `TransferCommandConsumerFailureIntegrationTest`, `TransferCommandConsumerIntegrationTest`, `TransferCommandProducerIntegrationTest`, `SettlementTimeoutIntegrationTest`, `Stage12LoadIntegrationTest`.
  - 앞의 4개는 PR CI의 전체 `test`에서 실행된다.
  - `Stage12LoadIntegrationTest`는 `stage12-load` 태그라 기본 `test`와 CI에서 빠진다. 이번에 바꾼 곳은 `asText()` 세 줄뿐이다.
- 처음 고칠 때 Python이 Windows 줄바꿈(CRLF)으로 파일을 썼다. 커밋 전에 LF로 되돌렸다(`.gitattributes`의 `eol=lf`).

## 잔액 부족 캡처와 PDF 갱신 — 2026-12-19

사용자 요청("캡처·PDF 갱신")으로, 저장소의 잔액 부족 화면 캡처와 포트폴리오 PDF 6쪽 ③을 [새 화면 문구](#잔액-부족-화면-표시-개선--2026-12-19)로 바꿨다.

**어디서 찍었나:** 개발 환경에서 15단계 테스트 때의 잔액 부족 요청 `684c97b6…`을 다시 조회했다.
- 빠른 시작에서 새로 찍지 않은 이유: 결과 문서의 캡처 표는 15단계 테스트의 requestId와 데이터를 가리킨다. 같은 요청을 다시 조회하면 문구만 바뀌고 나머지 기록은 그대로 맞는다.
- 새 이체는 보내지 않았다.

**순서와 확인**
1. **켜기 전 상태:** Docker Desktop과 개발용 컨테이너 3개(postgres, redis, kafka)를 `docker start`로 켰다.
   - Kafka 상태 기록이 데이터 이전 직후의 기록과 `diff`로 같았다. 클러스터 ID, TopicId, offset, `settlement` 그룹 offset 10·6(lag 0), 처리 기록이 모두 같다.
   - DB: 거래 13건 모두 FDS `COMPLETED`, 경고 3건, 계좌 11개, 잔액 합계 10,300,000원. 대기 작업이 없다.
2. **앱:** [가이드 1-4](LOCAL_DEMO_TEST_GUIDE.md#1-4-로컬-이체fds-활성-서버-실행) 블록 그대로 `bootRun`으로 실행했다. 12.3초 만에 시작됐다.
   - 소비자는 커밋된 offset에서 이어받았다. 로그 기준 파티션 0은 10, 파티션 2는 6이다.
3. **캡처:** 2026-12-18 캡처 스크립트를 조회 전용으로 줄여 헤드리스 Edge로 찍었다.
   - 토큰은 스크립트가 로컬 토큰 파일에서 읽어 페이지에 넘겼다. 연결 뒤 토큰 칸이 비었는지 스크립트가 확인했다.
   - 화면: "이체 안 됨 · 잔액 부족", 거래 ID "—", 설명 네 부분, API 응답 `UNKNOWN`/`INSUFFICIENT_BALANCE`.
   - 이미지는 1156×534로, 설명이 두 줄이 되어 예전(1156×513)보다 21px 길다. 열어서 비밀값이 없음을 확인했다.
4. **끈 뒤 상태:** Kafka·처리 기록이 1과 같았다. 차이는 소비자 그룹 설명에 할당만 되고 커밋 offset이 없는 파티션 1이 한 줄 더 나온 것뿐이다.
   - 앱(8080)을 끄고 포트 해제를 확인했다. Gradle은 앱을 직접 멈춘 탓에 종료 코드 1로 끝났다.
   - 컨테이너 3개는 `docker compose stop`으로 정지했고, Docker Desktop도 껐다. 캡처용 Edge 프로세스는 남지 않았다.

**바꾼 것**
- `docs/images/stage15/04-insufficient-balance.png`: 새 캡처. 예전 화면은 D 드라이브 `realtime-transfer-fds-evidence/demo-ui-20261218`, 새 화면은 `demo-ui-20261219`에 있다.
- `scripts/build_portfolio_pdf.py`: 6쪽 ③ 설명을 "이체 안 됨 · 잔액 부족…"으로 바꾸고, 길어진 이미지에 맞춰 자르는 범위 아래쪽을 345 → 368px로 늘렸다. 6쪽 부제에 ③을 12-19에 다시 조회했다고 적었다.
- `output/pdf/Realtime_Transfer_FDS_Portfolio.pdf`: 다시 만들었다. `PDF_OK pages=7 bytes=252882`. 6쪽을 렌더링해 겹침이 없는지 눈으로 확인했다. 다른 쪽의 내용은 바꾸지 않았다.
- 문서: STAGE_15_MANUAL_TEST(화면 캡처 절), DECISIONS(잔액 부족 항목의 한계), 이 문서의 앞선 두 항목.
- STAGE_15_MANUAL_TEST의 테스트 결과 표에는 그날 화면 문구 "거래 미확정"을 그대로 두었다.

**검증:** `git diff --check`, 바꾼 문서의 내부 링크 확인. 코드를 바꾸지 않아 컴파일·테스트는 실행하지 않았다.

**남은 것:** 새 이체가 offset 10·6을 받아 처리되는지는 이번에도 보지 않았다. 새 데이터를 만들어야 하는 확인이라 범위 밖으로 두었다.

## 잔액 부족 화면을 실제 서버로 확인 — 2026-12-19

사용자 요청("실제 화면 확인")으로 [한 줄 실행](QUICKSTART.md)을 빈 볼륨에서 띄웠다. 그리고 [잔액 부족 화면 표시 개선](#잔액-부족-화면-표시-개선--2026-12-19)을 실제 API 응답으로 확인했다.

**기동 (Docker Desktop 29.6.2, Compose 5.3.1)**
- 시작 전에는 `fds-quickstart` 볼륨이 없었다. 그래서 tmpfs를 넣은 최종 설정의 첫 실행도 이번에 함께 확인됐다.
- `docker compose -f compose.quickstart.yml up -d --build --wait`: 175초 걸려 종료 코드 0으로 끝났다. 이미지 재빌드가 포함된 시간이다.
  - app·postgres·redis·kafka는 healthy, 한 번 실행 서비스 credentials·kafka-topics는 종료 코드 0.
- Kafka 데이터는 볼륨 경로 `/var/lib/kafka/data`에 있고, 예전 경로 `/tmp/kafka-logs`는 없다.
- 익명 볼륨은 11개 → 11개. 새로 생긴 볼륨은 `fds-quickstart_*` 5개뿐이다.
- 서버가 내보내는 `demo-core.js`에 새 문구가 들어 있다.

**화면 확인 (브라우저 미리보기, `http://127.0.0.1:8080/demo/index.html`)**
- **토큰 연결:** 운영자 토큰을 출력 없이 클립보드에 복사했다. 브라우저 창에서는 붙여넣기와 클립보드 읽기가 막혀 있어, 사용자가 직접 붙여넣고 연결했다. 토큰 값은 대화와 문서에 남기지 않았고, 쓴 뒤 클립보드를 비웠다.
- **계좌:** 화면에서 QS-A-001(ID 1, 100,000원)과 QS-B-001(ID 2, 0원)을 만들었다.
- **1,000원 이체:** "이체 완료", FDS "평가 완료", 거래 ID 1. 잔액 99,000 / 1,000원.
- **1,000,000원 이체(`a325421a…`)**
  - 이체 상태 칸과 흐름 표시: "이체 안 됨 · 잔액 부족"(경고 색). 거래 ID·FDS·탐지 경고는 "—".
  - 자동 조회는 "현재 결과 확인"으로 끝났다.
  - 설명 순서: 잔액 부족으로 이체하지 않음 → 잔액은 바뀌지 않음 → 더 이상 자동 재시도하지 않음(`INSUFFICIENT_BALANCE`) → 같은 requestId로 다시 보낸 요청의 결과까지 정하지는 않음.
  - API 응답: `transferStatus=UNKNOWN`, `messageFailure`는 `MESSAGE`/`INSUFFICIENT_BALANCE`.
  - 화면의 잔액은 99,000 / 1,000원 그대로다.
- 501px 폭 화면에서 문구가 칸 안에 들어갔다.

**서버 기록 대조**
- 거래는 1,000원 1건(COMPLETED, FDS COMPLETED)뿐이다. DB 잔액은 99,000.00 / 1,000.00.
- 실패 요청의 감사 기록: `FINAL_FAILURE`/`FAILED`와 `DLT_PUBLISHED`/`SENT`, 둘 다 `INSUFFICIENT_BALANCE`.
- Kafka: `transfer-command` 파티션 0의 offset 2, DLT 파티션 0의 offset 1. `settlement` 그룹 lag 0.
- 앱 로그에 토큰 두 개와 DB 비밀번호가 각각 0번 나왔다.

**정리**
- `docker compose -f compose.quickstart.yml down`으로 내렸다. 볼륨은 남겼고, 남은 컨테이너는 0개다.
- 예전 `realtime-transfer-fds:quickstart` 이미지는 새 빌드로 바뀌어 남지 않았다. 빠른 시작 이미지는 596MB 1개다.
- Docker Desktop은 다시 껐다.

**남은 것**
- `fds-quickstart_*` 볼륨 5개에 이번 테스트 데이터가 남아 있다. 지우려면 `docker compose -f compose.quickstart.yml down -v`.
- 화면 캡처와 포트폴리오 PDF는 바꾸지 않았다. → 같은 날 바꿨다([기록](#잔액-부족-캡처와-pdf-갱신--2026-12-19)).
- 개발 환경에서 앱을 켜서 새 이체가 offset 10, 6을 받는지는 여전히 확인하지 않았다. → 같은 날 캡처 때 앱을 켜서, 소비자가 offset 10·6에서 이어받는 것까지 확인했다. 새 이체는 보내지 않았다.
- 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

## 잔액 부족 화면 표시 개선 — 2026-12-19

사용자 요청("잔액 부족 표시 개선")으로 데모 화면의 결과 문구를 바꿨다. 선택 이유와 대안은 [설계 결정](DECISIONS.md#잔액-부족은-화면에서-사유로-보여-주고-api의-unknown은-그대로-둔다--2026-12-19)에 있다.

**문제:** 잔액 부족 요청을 조회하면 화면이 "거래 미확정"만 보여 줬다. API 응답(`UNKNOWN`, `MESSAGE`/`INSUFFICIENT_BALANCE`)은 맞았지만, 화면만 보면 이체가 됐는지 안 됐는지 알기 어려웠다.

**바꾼 것**
- `demo-core.js`: 허용 목록의 실패 코드 6개(`TransferDltErrorCode`)를 사유로 바꾼다. 이체 상태는 "이체 안 됨 · 잔액 부족"처럼 보인다.
  - 설명 문장은 세 가지를 말한다. 이체하지 않은 이유, 조회 시점에 처리된 이체가 없어 잔액이 바뀌지 않았다는 사실, 이 메시지는 더 이상 자동으로 재시도하지 않는다는 사실.
  - 마지막에 "같은 requestId로 다시 보낸 요청의 결과까지 정하지는 않는다"는 문장을 남겼다.
- 허용 목록 밖 코드(일반 코드 `MESSAGE_PROCESSING_FAILED`, `__proto__` 같은 값 포함)는 "처리 실패 기록"과 예전의 신중한 설명을 보여 준다.
- API 응답, Java 코드, 실패 기록·DLT 처리는 바꾸지 않았다.
- 문서: DECISIONS(새 항목), DEMO_UI(응답 해석 절), LOCAL_DEMO_TEST_GUIDE(6절 예상 화면).

**테스트 추가**
- `demo-core.test.cjs`
  - 잔액 부족 문구.
  - 코드 6개가 각각 자기 사유를 보여 주는지.
  - 일반·예상 밖 코드가 신중한 문구를 유지하는지. 객체 기본 속성 이름도 포함했다.
- `demo-ui.test.cjs`: 결과 조회 폼에서 잔액 부족 응답을 받으면 이체 상태 칸, 흐름 표시, 설명이 바뀌고 자동 조회가 끝나는지.
- 기존 테스트 "message failure stays request-unknown…"은 위 세 테스트로 나눴다. 응답 requestId가 다르면 거부하는 확인은 그대로 두었다.

**검증**
- `node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs`(Node 22.12.0): 15개 통과(이전 12개 → 15개).
- 브라우저 미리보기로 정적 `index.html`을 열고 가장 긴 문구 "이체 안 됨 · 잔액 한도 초과"를 넣어 봤다.
  - 1280px 폭에서는 한 줄로 보인다.
  - 375px 폭에서는 두 줄로 줄바꿈되지만 칸 안에 들어간다.
  - 서버 없이 문구만 넣어 본 것이고, 실제 API 응답으로 화면을 확인하지는 않았다. → 같은 날 실제 서버로 확인했다([기록](#잔액-부족-화면을-실제-서버로-확인--2026-12-19)).
- `git diff --check` 통과, 바꾼 문서의 내부 링크 확인.
- Java 코드가 바뀌지 않아 Gradle 컴파일·테스트와 브라우저 E2E(`demo-browser.test.cjs`)는 실행하지 않았다.

**남은 것**
- [15단계 수동 테스트](STAGE_15_MANUAL_TEST.md) 기록, 화면 캡처 `04-insufficient-balance.png`, 포트폴리오 PDF에는 당시 문구 "거래 미확정"이 남아 있다. 그날의 기록이라 고치지 않았다. → 같은 날 캡처와 PDF는 새 화면으로 바꿨다([기록](#잔액-부족-캡처와-pdf-갱신--2026-12-19)). 테스트 결과 표는 그대로 두었다.

## 개발용 Kafka 데이터를 볼륨으로 옮김 — 2026-12-19

사용자 요청("Kafka 문제 고치기")으로, [한 줄 실행](#한-줄-실행-추가--2026-12-19)을 확인하다 찾은 개발용 `docker-compose.yml`의 Kafka 문제를 고쳤다.

**문제**
- `KAFKA_LOG_DIRS`가 없어서 Kafka가 데이터를 컨테이너 안 `/tmp/kafka-logs`에 썼다.
- 붙여 둔 `kafka-data` 볼륨(`/tmp/kraft-combined-logs`)은 2026-08-10에 만들어진 뒤 비어 있었다. 이미지에 없는 경로라 root 소유로 생겨서 Kafka가 쓸 수도 없었다.

**선택:** 기존 데이터를 볼륨으로 옮겼다. 버리고 새로 시작하지 않은 이유는 이렇다. DB의 `transfer_message_state`에는 offset 0~9, 0~5의 처리 기록이 남아 있다. Kafka만 새로 시작하면 새 메시지가 같은 offset을 받아 처리되지 않는다. 빠른 시작 시험에서 실제로 확인한 현상이다. 이유는 [설계 결정](DECISIONS.md#개발용-kafka-데이터는-버리지-않고-볼륨으로-옮긴다--2026-12-19)에 있다.

**바꾼 것:** `docker-compose.yml`의 kafka 서비스에 `KAFKA_LOG_DIRS=/var/lib/kafka/data`를 넣고, `kafka-data` 볼륨을 그 경로로 옮겼다. 이 경로는 이미지가 Kafka 사용자(uid 1000) 소유로 만들어 둔 곳이다.

**옮긴 순서와 확인 (Docker Desktop 29.6.2)**
1. **옮기기 전 상태 기록:** 정지해 있던 개발용 Kafka와 PostgreSQL만 켰다. 앱은 켜지 않았다. 읽기 전용 명령으로 다음을 기록했다.
   - 클러스터 ID `5L6g3nShT-eMCtK--X86sw`, 두 토픽의 TopicId·파티션·보존 설정.
   - 메시지 offset: `transfer-command` 파티션 0은 10, 파티션 2는 6이고, DLT 파티션 0은 1.
   - `settlement` 그룹 커밋 offset 10·6(lag 0). DB 처리 기록의 최대 offset 9·5, 행 수 10·6.
   - `Initialize-KafkaTopics.ps1 -CheckOnly`는 통과했다.
2. **백업:** Kafka를 정상 종료한 뒤(`docker stop --timeout 60`) `docker cp`로 `/tmp/kafka-logs`를 받았다.
   - 위치: `realtime-transfer-fds-cache/kafka-migration-20261219/kafka-logs.tar`. 4.4MB, 363개 항목, 모두 1000:1000 소유. SHA-256 파일과 옮기기 전 상태 기록을 같은 폴더에 두었다.
3. **볼륨 채우기:** 일회용 컨테이너에서 백업 SHA-256을 확인했다. 대상 볼륨이 비어 있지 않으면 멈추도록 했다. 그 뒤 압축을 풀어 `cp -a`로 복사했다. 363개 모두 1000:1000이다.
4. **Kafka만 재생성:** `docker compose up -d --wait kafka`. 새 컨테이너에는 `/tmp/kafka-logs`가 없고, Kafka는 "already formatted"로 기존 데이터를 그대로 열었다. 1의 기록과 `diff`가 완전히 같았다. 클러스터 ID, TopicId, 설정, offset, 그룹 offset, DB 처리 기록 모두 같다. `-CheckOnly`도 통과했다.
5. **예전에 데이터가 사라지던 경우 재현:** `docker compose up -d --force-recreate --wait kafka`로 컨테이너를 새로 만들었다(ID `f676242333c2`→`6eaa642732bf`). 그 뒤에도 1의 기록과 같았다.
6. **원래 상태로 되돌림:** Kafka와 PostgreSQL을 `docker compose stop`으로 다시 정지했다. `down`은 쓰지 않았다. 볼륨 목록은 오늘 아침 기준선과 같다. Docker Desktop은 다시 껐다.

**남은 것**
- 예전 Kafka 컨테이너가 `/var/lib/kafka/data`에 붙이던 익명 볼륨(`21843a2a7c1e…`)이 이제 어느 컨테이너에도 붙어 있지 않다. 비어 있음을 확인했다. 지우지 않았다.
- 백업 tar는 확인용으로 남겼다.
- 앱을 켜서 새 이체가 이어지는 offset으로 처리되는지는 이번에 확인하지 않았다. offset과 처리 기록이 그대로이므로, 다음 메시지는 파티션 0이면 offset 10, 파티션 2면 6을 받는다.
- 코드 변경이 없어 컴파일·테스트는 실행하지 않았다.

## 한 줄 실행 추가 — 2026-12-19

사용자 요청("한 줄 실행")으로, Docker만 있으면 웹 데모를 한 명령으로 띄우는 [빠른 시작](QUICKSTART.md)을 만들었다. 선택 이유와 대안은 [설계 결정](DECISIONS.md#한-줄-실행은-따로-떨어진-compose-프로젝트로--2026-12-19)에 있다.

**새 파일과 바꾼 파일**
- `compose.quickstart.yml`: 단독 프로젝트 `fds-quickstart`.
  - 한 번 실행 서비스: `credentials`(토큰·DB 비밀번호), `kafka-topics`(토픽 두 개).
  - 저장소: `postgres`, `redis`, `kafka`. 호스트 포트는 열지 않는다.
  - `app`: 소스에서 빌드, prod 프로필. 이체 Consumer·FDS 집계·FDS 자동 복구를 켜고, Slack과 수동 복구는 끈다. `127.0.0.1:8080`만 연다.
- `scripts/quickstart-credentials.sh`: 토큰과 DB 비밀번호를 처음 한 번 만들고, 앱과 PostgreSQL이 읽을 파일을 만든다. 값을 출력하지 않는다.
- `scripts/Initialize-KafkaTopics.ps1`: 주석 한 줄. 파티션·보존 설정을 빠른 시작과 맞추라는 내용이다.
- README의 실행 절, 문서 목록, 설계 결정.

**확인한 것**
- **Compose 설정:** `docker compose -f compose.quickstart.yml config --quiet` 통과(Docker Compose v5.3.1, 데몬 없이 해석만).
  - 해석 결과에서 서비스 6개를 확인했다.
  - 호스트 포트는 app의 `127.0.0.1:8080` 하나다.
  - 볼륨 5개는 모두 이 프로젝트 안에 있다.
  - 원래 토큰이 든 볼륨은 `credentials`만 붙이고, app과 postgres는 해시·비밀번호 볼륨을 읽기 전용으로 붙인다.
- **자격 증명 스크립트 (Git Bash `sh`, 임시 폴더):** 아래를 모두 확인했다.
  - 첫 실행에서 64자리 16진수 값 3개를 만들고, 공개 파일 3개를 줄바꿈 없이 쓴다.
  - 해시가 토큰의 SHA-256과 같고, DB 비밀번호가 원래 값과 같다.
  - 두 번째 실행은 기존 값을 재사용한다.
  - 형식이 잘못된 토큰은 덮어쓰지 않고 종료 코드 1로 실패한다. 두 토큰이 같아도 실패한다.
  - 출력에 토큰·해시·비밀번호가 없다.
- **토픽 생성 스크립트:** Compose가 해석한 명령을 가짜 `kafka-topics.sh`로 돌렸다.
  - 토픽 두 개를 파티션 3개, 보존 7일·14일로 만든다. 이 값은 `Initialize-KafkaTopics.ps1`과 같다.
  - 파티션 6개를 확인하면 통과한다. 5개면 실패하고, 생성 명령이 실패해도 실패한다.
- `sh -n` 통과. `git diff --check` 통과. 상대 링크·anchor 누락 0.

**실제 기동 확인 (사용자 동의 후, 같은 날)**
- **환경:** Docker Desktop 29.6.2(데이터 `D:\DockerData`), Compose v5.3.1. Docker Desktop은 꺼져 있어서 켜고 시작했고, 끝난 뒤 다시 껐다. 개발용 컨테이너 4개와 기존 볼륨은 시험 전후 그대로였다.
- **첫 실행:** `docker compose -f compose.quickstart.yml up -d --wait`가 109초 만에 종료 코드 0으로 끝났다.
  - 그중 Docker 안 Gradle `bootJar`가 69초였다. 기반 이미지와 runtime `apt-get` 레이어는 이전 로컬 빌드 캐시를 썼다.
  - `up --wait`는 정상 종료한 한 번 실행 서비스 두 개(`Exited (0)`)를 실패로 보지 않았다.
  - 앱은 healthy가 됐다. bash `/dev/tcp` 헬스체크가 동작했다.
- **비밀 파일:** 앱(uid 10001)과 PostgreSQL에서 `/run/quickstart-secrets`의 파일 3개가 `0444 root`이고 64바이트였다. 앱에는 `/credentials`가 보이지 않는다.
- **API (모두 기대값):**
  - 인증: 익명 health 200 `UP`. 익명과 잘못된 토큰은 401. READER readiness는 200, READER 계좌 생성은 403. 데모 화면은 200.
  - 이체: OPERATOR가 계좌 2개를 만들고(201) 1,000원을 보냈다(202). 1초 안에 COMPLETED가 됐고 FDS도 COMPLETED였다. 잔액은 99,000원과 1,000원이 됐다.
  - 중복 요청: 같은 requestId로 다시 보내면 202를 주지만 잔액은 그대로였다.
  - FDS 경고: 같은 계좌에서 4건을 더 보내자 5번째 거래에 `HIGH_FREQUENCY` 경고가 생겼다(observed 5, threshold 5, `DATABASE_VERIFIED`, 알림 PENDING).
  - README의 PowerShell 토큰 명령은 클립보드 대신 변수로 받아 확인했다. 종료 코드 0, 64자리 16진수 문자열 하나였다.
- **비밀값 노출:** Compose 로그 전체에서 토큰·해시·DB 비밀번호가 0건이었다. 앱 컨테이너 환경변수에도 해당 항목이 0건이었다.
- **재시작:** `down` 뒤 다시 `up`하면 35초 안팎에 끝났다.
  - 토큰은 재사용됐고 계좌 잔액도 남았다.
  - 고친 뒤(아래 1)에는 토픽을 다시 만들지 않았다.
  - Kafka offset이 이어졌다(6→7→8). 재시작 뒤 보낸 이체도 COMPLETED가 됐다.
  - 마지막에 consumer lag 0, 거래 7건, 메시지 상태 8건(중복 요청 포함)이 Kafka offset 8과 맞았다.

**기동하며 찾아서 고친 것**
1. **Kafka 데이터가 볼륨에 저장되지 않았다.**
   - 원인: `apache/kafka` 이미지는 환경변수로 설정할 때 `KAFKA_LOG_DIRS`가 없으면 컨테이너 안 `/tmp/kafka-logs`에 쓴다. 그래서 `down` 뒤 토픽이 다시 만들어졌다.
   - 첫 수정: `KAFKA_LOG_DIRS=/tmp/kraft-combined-logs`를 넣었더니 Kafka가 `AccessDeniedException`으로 시작하지 못했다. 그 경로는 이미지에 없어서, Docker가 root 소유로 만들었기 때문이다.
   - 최종 수정: 이미지가 Kafka 사용자(uid 1000) 소유로 만들어 둔 데이터 경로 `/var/lib/kafka/data`를 로그 위치로 정하고, 볼륨도 그곳에 붙였다.
2. **Kafka 데이터만 사라지면 새 이체가 조용히 처리되지 않았다.**
   - 고치기 전의 재시작 때문에 Kafka offset은 0부터 다시 시작했다. 그런데 DB의 `transfer_message_state`에는 예전 offset 0~5가 COMPLETED로 남아 있었다.
   - `TransferMessageTransactions.settle()`은 OPEN이 아닌 상태를 이미 처리한 것으로 보고 넘어간다. 그래서 새 메시지 2건이 202로 접수됐지만 거래가 생기지 않았다(consumer lag 0, 감사·DLT 0건).
   - 이 상태가 된 `fds-quickstart` 시험 볼륨은 지우지 않고 그대로 두었다. 검증은 새 프로젝트 이름 `fds-qs-verify`로 처음부터 다시 했고, 위 결과는 모두 그쪽 결과다.
   - 빠른 시작 문서와 설계 결정에 "Kafka 볼륨만 지우지 말 것"을 적었다.
3. **`up`/`down`마다 익명 볼륨이 남았다.**
   - 원인: Redis(`/data`)와 Kafka(`/etc/kafka/secrets`, `/mnt/shared/config`, `/var/lib/kafka/data`) 이미지의 `VOLUME` 선언 때문이다. 시험 중 58개가 쌓였다.
   - 수정: 쓰지 않는 경로에 tmpfs를 붙였다.
   - 확인: 고친 뒤 기동, 토큰 읽기, API 확인, 종료를 한 바퀴 돌아도 익명 볼륨 수가 69에서 69로 그대로였다.
4. **Git Bash에서 토큰 읽기 명령이 실패했다.** Git Bash가 `/credentials/...`를 `C:/Program Files/Git/credentials/...`로 바꾸기 때문이다. PowerShell 명령은 영향이 없다. 빠른 시작 문서에 `MSYS_NO_PATHCONV=1`을 안내했다.

**남은 것**
- 시험 볼륨 68개는 사용자 확인("볼륨 지우기") 뒤 지웠다.
  - 대상: 이름 있는 볼륨 10개(`fds-quickstart_*` 5개는 위 2의 어긋난 상태, `fds-qs-verify_*` 5개)와 수정 전에 생긴 익명 볼륨 58개.
  - 지우기 전에 확인한 것: 68개 모두 시험 시작 기준선(02:49:05Z) 뒤에 생겼고, 이 볼륨을 쓰는 컨테이너는 없었다.
  - 방법: `prune` 대신 목록의 이름을 지정해 `docker volume rm`으로 지웠다. 오류 0.
  - 결과: 남은 볼륨 16개가 시험 전 기준선 목록과 정확히 같다. 개발용 볼륨 3개와 컨테이너 4개도 그대로다.
  - 끝난 뒤 Docker Desktop은 다시 껐다.
- 고친 설정(tmpfs 포함)으로 빈 볼륨에서 시작하는 첫 실행은 다시 돌리지 않았다. tmpfs를 넣은 뒤에는 기존 볼륨으로 재시작 한 바퀴만 확인했다. → 같은 날 화면 확인 때 빈 볼륨에서 다시 띄웠다([기록](#잔액-부족-화면을-실제-서버로-확인--2026-12-19)).
- 이미지 `realtime-transfer-fds:quickstart`(596MB)는 다음 실행의 캐시로 남겼다.
- 개발용 `docker-compose.yml`의 Kafka에도 위 1과 같은 문제가 있었다. 같은 날 데이터를 옮겨 고쳤다([기록](#개발용-kafka-데이터를-볼륨으로-옮김--2026-12-19)).
- 단위 테스트와 Gradle 빌드는 다시 실행하지 않았다. 앱 코드를 바꾸지 않았기 때문이다.

## 작은 정리: 오래된 개요 수치와 컴파일 경고 — 2026-12-19

사용자 요청("작은 정리부터")으로 프로젝트 전체 점검에서 나온 작은 항목 두 가지를 고쳤다.

- **[프로젝트 개요](PROJECT_OVERVIEW.md):**
  - 맨 위에 2026-12-19 항목을 추가했다. 공개 전환, README, CI 주간 점검, 테스트한 JAR 이미지, Kafka 공유 테스트를 적었다.
  - 2026-10-20 줄은 "최신 정리"라고 적혀 있었다. 이 줄을 "당시 기준"으로 바꾸고, 현재 버전·테스트 수는 맨 위 항목과 README 검증 절을 보라고 적었다. 당시 수치(Tomcat 11.0.27, 테스트 833개)는 기록이므로 그대로 두었다.
- **삭제 예정 API:**
  - `TransferCommandTest`는 `SerializationUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER`를 썼다. spring-kafka 4.0.7에서 `forRemoval=true`인 상수다.
  - 같은 값(`springDeserializerExceptionValue`)을 가진 `KafkaUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER`로 바꿨다. 두 상수의 값과 deprecated 표시는 `javap`로 확인했다.
- **원시 타입:**
  - `RedisFdsWindowStore`의 `DefaultRedisScript<List>`를 `DefaultRedisScript<List<?>>`로 바꿨다.
  - Java에는 `List<?>.class`가 없어 unchecked 변환이 한 번 필요하다. 이 변환은 주석을 단 메서드 하나에만 두었다.
  - Spring에 넘기는 값은 이전과 같은 `List.class`라 동작은 같다.
- **확인한 것:**
  - **lint 진단 (전체 재컴파일):** scratchpad의 init 스크립트로 `-Xlint:deprecation,removal,unchecked,rawtypes`를 이번 실행에만 켜고 `compileJava compileTestJava --rerun-tasks`를 실행했다. 운영 코드 경고는 3개에서 0개가 됐다. 테스트 코드 경고는 57개에서 56개가 됐다(removal 1개→0개). 프로젝트 빌드 설정은 바꾸지 않았다.
  - **기본 빌드:** 같은 컴파일을 lint 없이 실행하면 `warning:` 줄이 없다. 테스트 코드의 deprecation·unchecked 안내(Note) 두 줄만 남는다.
  - **단위 테스트:** 바뀐 범위의 4개 클래스 43개가 통과했다. `TransferCommandTest` 22개, `RedisFdsWindowStoreTest` 4개, `FdsAggregationConfigurationTest` 4개, `FdsProcessingServiceTest` 13개다.
  - `git diff --check` 통과. 이 문서와 PROJECT_OVERVIEW의 상대 링크·anchor 229개 누락 0.
- **실행하지 않은 것:**
  - 소단계 규칙에 따라 Redis Testcontainers 통합 테스트와 전체 `clean build`는 로컬에서 실행하지 않았다. 바뀐 것은 타입 선언뿐이다.
  - PR을 만들면 테스트 입력이 바뀌었으므로 CI가 전체 테스트를 다시 실행한다.
- **남은 경고 (이번 범위 밖, 모두 테스트 코드 56개):** → 같은 날 모두 정리했다([기록](#테스트-코드-경고-정리--2026-12-19)).
  - unchecked 38개: Mockito `any(Class)` stub 등.
  - deprecation 18개: Jackson 3 `JsonNode.asText()`·`textValue()`, `KafkaConsumer.close(Duration)`, AssertJ `catchThrowableOfType`.

## 이미지 빌드 429 근본 대책: 테스트한 JAR 사용 — 2026-12-19

사용자 요청("429 근본 대책")으로, CI의 Docker 빌드가 Maven Central에서 의존성을 받지 않게 바꿨다. 결정 근거는 [설계 결정](DECISIONS.md#이미지-job은-build-job이-테스트한-jar를-쓴다--2026-12-19), 동작 계약은 [이미지 CI](IMAGE_CI.md#테스트한-jar-사용--2026-12-19-변경)에 있다.

- **배경:** 같은 날 넣은 [재시도](#이미지-빌드-429-대비--2026-12-19)가 PR 18에서 429를 넘지 못했다. 2026-12-19(UTC) 이미지 job 13회 중 2회가 429로 실패했다. build job은 setup-gradle 캐시를 써서 이 문제를 겪지 않았다.
- **변경 ([CI](../.github/workflows/ci.yml)):**
  - workflow `env.APP_JAR`에 실행 JAR 이름을 둔다.
  - **build job:** `clean build` 뒤 그 JAR를 artifact `app-jar`로 올린다(1일 보관, 압축 안 함, 재실행 때 덮어씀).
  - **image job:** 고정한 `actions/download-artifact` v8.0.2(`9000827c…`)로 JAR를 받고, `docker build --build-context builder=<폴더>`로 Dockerfile의 builder 단계를 대신한다.
  - **해시 대조:** 빌드 뒤 이미지의 `/app/app.jar`를 꺼내 SHA-256을 비교한다. 다르면 실패하고, 같으면 증거 artifact에 `app-jar.sha256`을 남긴다.
  - 재시도 루프와 `build-attempts.txt`는 지웠다.
  - [Dockerfile](../Dockerfile)은 주석 두 줄만 고쳤다. 로컬 빌드와 배포 묶음은 이전처럼 소스에서 JAR를 빌드한다.
- **문서:**
  - [이미지 CI](IMAGE_CI.md)에 새 절을 넣고, 흐름·주간 점검 한계·증거 목록·Action 고정 설명을 고쳤다. 앞선 기록의 링크를 위해 재시도 절 제목은 남겼다.
  - [컨테이너 이미지](CONTAINER_IMAGE.md)에 `APP_JAR`도 함께 갱신하라고 적었다.
  - [설계 결정](DECISIONS.md)에 새 결정을 넣고, 재시도 결정에 "같은 날 대체"를 표시했다.
- **확인한 것:**
  - workflow에서 잘라 낸 이미지 빌드 단계 스크립트가 `bash -n`을 통과했다.
  - 가짜 `docker`로 두 경우를 돌렸다. 이미지 안 JAR가 같으면 통과하고 `app-jar.sha256`을 남겼다. 다르면 오류를 내고 실패했다. 두 경우 모두 `--build-context builder=…tested-builder`가 전달됐고 임시 컨테이너를 지웠다.
  - download-artifact v8.0.2의 태그 commit SHA와 입력값을 GitHub API로 확인했다.
  - `git diff --check` 통과. README·이 문서·IMAGE_CI·CONTAINER_IMAGE·DECISIONS의 상대 링크·anchor 300개 누락 0.
- **확인하지 못한 것:**
  - 로컬에 actionlint가 없고 Docker Desktop이 꺼져 있었다. 그래서 workflow 정적 검사와 실제 `docker build --build-context`는 로컬에서 실행하지 않았다.
  - 실제 동작은 아래 PR CI에서 확인했다.
- **PR CI 결과 ([PR 19](https://github.com/JunMass/realtime-transfer-fds/pull/19), [실행 50428935639](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50428935639)):** 3개 job이 모두 통과했다.
  - **build:** `:test FROM-CACHE`(Gradle 코드는 바꾸지 않음). JAR 업로드 단계는 2초가 걸렸고, artifact `app-jar`는 99,182,561 bytes, 업로드 digest는 `fc66ea4d…`다.
  - **image job JAR 받기:** 4초가 걸렸다. 받은 artifact의 digest도 `fc66ea4d…`로 같았다.
  - **builder 단계 생략:** Docker 빌드 로그에는 `[context builder] load from client`와 `[runtime 1/4]`~`[runtime 4/4]`만 있었다. JDK 기반 이미지 pull과 `RUN ./gradlew bootJar`는 없었다. 이 job 로그에서 `gradlew`·`repo.maven.apache.org`·`plugins.gradle.org`는 0건이다.
  - **이미지 빌드 단계:** 19초가 걸렸다. 전에는 Docker 안 Gradle 단계만 40초 안팎이었다.
  - **해시 대조:** 증거 artifact의 `app-jar.sha256`은 `adb533fe…`다. artifact `app-jar`를 로컬로 받아 `sha256sum`으로 계산한 값과 같았다. CI 단계는 이 값이 이미지 안 `/app/app.jar`와 같을 때만 파일을 남긴다.
  - **Grype:** HIGH/CRITICAL 0으로 통과했다(약 90초). 보고서 매칭은 Medium 113, Low 27, Negligible 3이고, DB 빌드 시각은 2026-12-18T06:20:06Z다.
  - 429가 다시 나지 않는다는 것은 한 번의 실행으로 증명되지 않는다. 다만 이 job은 이제 Maven Central에 접속하지 않으므로 같은 원인으로는 실패할 수 없다.
- **PR 18 두 번째 CI 실행:** [Kafka 공유 기록](#느린-통합-테스트의-kafka-컨테이너-공유--2026-12-19)에 넣지 못한 결과를 여기 남긴다. 기록 커밋 `750af21`의 [실행 50427357713](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50427357713)이다.
  - test 작업 구간은 4분 22초, `BUILD SUCCESSFUL in 4m 40s`로 첫 실행(4분 26초)과 비슷했다.
  - 이미지 job은 재시도 없이 통과했다.

## 느린 통합 테스트의 Kafka 컨테이너 공유 — 2026-12-19

사용자 요청("느린 테스트 개선")으로 가장 느린 `TransferCommandConsumerFailureIntegrationTest`를 고쳤다. 프로젝트 전체 점검에서 이 클래스가 전체 테스트 시간의 대부분(306.7초)을 쓴다고 본 항목의 후속이다.

- **원인:** 테스트마다 `@DirtiesContext(AFTER_EACH_TEST_METHOD)`로 Spring 컨텍스트를 새로 띄우고, Kafka·PostgreSQL 컨테이너도 컨텍스트 bean이었다. 마지막 로컬 실행(2026-12-18) 로그를 집계하면 다음과 같다.
  - 컨텍스트 시작이 테스트당 평균 12.6초였다. 그중 Kafka가 8.8초, PostgreSQL이 1.9초다.
  - 클래스 전체는 306.7초, 테스트 본문 합계는 약 97초였다.
- **변경:**
  - Kafka를 `@Container @ServiceConnection static` 필드로 옮겨 클래스에서 한 번만 띄운다.
  - `ApplicationContextInitializer`가 컨텍스트마다 명령 토픽·DLT 토픽·컨슈머 그룹 이름에 무작위 8자리 접미사를 붙인다. 각 테스트는 새 브로커처럼 offset 0부터 시작하고, 다른 테스트의 레코드·커밋·DLT를 보지 않는다. 검사 코드는 바꾸지 않았다.
  - Spring 컨텍스트와 PostgreSQL은 테스트마다 새로 띄운다. bean 상태와 DB 행은 공유하지 않는다.
  - `KafkaTestcontainersConfiguration.IMAGE`로 Kafka 이미지 태그를 한 곳에 둔다.
  - 컨텍스트 하나를 공유하는 안은 택하지 않았다. 멈춘 리스너, probe bean, DB 행을 테스트마다 되돌려야 하기 때문이다.
- **로컬 확인:**
  - `compileTestJava` 통과.
  - 통합 테스트는 로컬에서 실행하지 않았다. 그때 Docker Desktop이 꺼져 있었고, 사용자가 "PR CI로 확인"을 골랐다.
- **CI 결과 ([PR 18](https://github.com/JunMass/realtime-transfer-fds/pull/18), [실행 50426054580](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50426054580)):**
  - **build:** `:compileTestJava`와 `:test`가 실제로 실행됐다(`FROM-CACHE` 아님). `BUILD SUCCESSFUL in 4m 43s`로 전체 테스트가 통과했다. CI 로그에는 테스트 개수가 나오지 않아 개수는 확인하지 않았다.
  - **비교:** 캐시 없이 돈 [주간 점검 수동 실행](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50420673915)과 로그 시각으로 비교했다.
    - test 작업 구간(`testClasses`→`check`)이 5분 29초에서 4분 26초로 63초(약 19%) 줄었다.
    - `BUILD` 시간은 5분 54초에서 4분 43초가 됐다.
    - 두 실행은 runner가 다르고 표본이 하나씩이다. PR 실행은 `compileJava`를 캐시에서 가져왔지만, 수동 실행에서도 이 작업은 3초 안팎이었다.
  - **예상과의 차이:** 로컬 측정으로는 약 150초 단축을 예상했지만 CI에서는 63초였다. Linux runner에서 Kafka가 로컬 Windows Docker Desktop보다 빨리 뜨기 때문이라고 추정한다. CI는 클래스별 테스트 보고서를 남기지 않아 직접 확인하지는 않았다.
- **이미지 job 실패:**
  - 같은 실행의 이미지 job은 테스트 변경과 무관하게 실패했다. Docker 빌드 안의 Gradle이 Maven Central에서 세 번 모두 `429 Too Many Requests`를 받았다.
  - 직전에 넣은 재시도가 GitHub runner에서 처음 동작했다. 60초·120초 경고 뒤 마지막 오류가 설계대로 나왔지만, 요청 한도가 3분 넘게 이어져 통과하지 못했다. [이미지 CI](IMAGE_CI.md#일시적-다운로드-오류-재시도--2026-12-19-추가)의 한계에 적었다.
  - 2026-12-19(UTC) 이미지 job 13회(재실행 포함) 중 2회가 429로 실패했다. 둘 다 오늘 처음 나온 실패다. Docker 빌드가 Maven Central에서 의존성을 받지 않게 하는 근본 대책이 필요하다. 아직 하지 않았다.
- **이 기록의 확인:** `git diff --check` 통과, 이 문서와 IMAGE_CI의 상대 링크·anchor 175개 누락 0. 테스트 주석만 함께 고쳤으며, 이 커밋의 PR CI가 테스트를 다시 실행한다.

## 이미지 빌드 429 대비 — 2026-12-19

사용자 요청("429 대비부터")으로, [CI 수동 실행 확인](#ci-수동-실행-확인--2026-12-19)에서 본 Maven Central 429 실패에 대비했다. 결정 근거는 [설계 결정](DECISIONS.md#이미지-빌드는-일시적-다운로드-오류만-재시도--2026-12-19), 동작 계약은 [이미지 CI](IMAGE_CI.md#일시적-다운로드-오류-재시도--2026-12-19-추가)에 있다.

- **변경:** [CI](../.github/workflows/ci.yml)의 "Build local image and record identity" 단계만 바꿨다.
  - `docker build` 출력을 `$RUNNER_TEMP/docker-build-<n>.log`에도 남긴다.
  - 실패한 로그에 429·500~504·연결/읽기 시간 초과·연결 재설정 문구가 있으면 60초, 120초를 쉬고 다시 빌드한다(최대 3회). 그 밖의 실패는 바로 job을 실패시킨다.
  - 몇 번째 시도에서 끝났는지 증거 artifact의 `build-attempts.txt`에 남기고, 재시도할 때는 Actions 경고를 띄운다.
  - Dockerfile, 다른 job, 권한, 외부 Action은 바꾸지 않았다.
- **고르지 않은 것:** 앞서 후보로 말한 BuildKit 캐시와 build job의 JAR 재사용은 Dockerfile이나 새 Action까지 바꿔야 해서 택하지 않았다. 이유는 설계 결정에 있다.
- **확인한 것:**
  - workflow에서 이 단계의 `run` 블록을 그대로 잘라 내 `bash -n` 문법 검사를 통과했다.
  - 가짜 `docker`·`sleep`을 PATH 앞에 두고 Git Bash에서 8가지 경우를 돌려 모두 기대대로였다.
    - 첫 시도 성공: 1회, 쉼 없음.
    - 429 한 번: 2회, 60초. 429 두 번: 3회, 60·120초. 503 한 번, 읽기 시간 초과 한 번: 각각 2회, 60초.
    - 429 세 번: 3회 뒤 실패, 60·120초.
    - 컴파일 오류, 없는 의존성(`Could not find`): 1회 만에 실패, 쉼 없음.
    - 성공한 경우 `image-id.txt`가 만들어지고, 모든 경우 `build-attempts.txt`가 실제 `docker build` 호출 횟수와 같았다.
  - `git diff --check` 통과. 이 문서·IMAGE_CI·DECISIONS의 상대 링크·anchor 242개 누락 0.
- **확인하지 못한 것:**
  - 로컬에 YAML 파서와 actionlint가 없어 workflow 정적 검사는 하지 못했다. YAML 문법과 정상 경로(1회 성공)는 이 변경의 PR CI가 확인한다.
  - 실제 GitHub runner에서 429가 나 재시도하는 장면은 일부러 만들 수 없어 확인하지 않았다.
- 앱 코드와 빌드 설정은 바꾸지 않았으므로 컴파일·로컬 테스트·컨테이너 빌드는 실행하지 않았다.

## CI 수동 실행 확인 — 2026-12-19

[PR 15](https://github.com/JunMass/realtime-transfer-fds/pull/15)를 main에 병합(`c76eabf`)한 뒤, 사용자 요청("커밋하고 확인")으로 `gh workflow run ci.yml --ref main`을 실행해 [주간 점검](IMAGE_CI.md#주간-점검--2026-12-19-추가) 경로를 확인했다.

- **YAML:** PR 15의 CI가 새 workflow를 정상으로 읽고 3개 job을 통과했다. 그 실행의 build는 `:test FROM-CACHE`(28초)여서, push/PR 실행이 계속 캐시를 쓰는 것도 확인했다.
- **수동 실행 [50420673915](https://github.com/JunMass/realtime-transfer-fds/actions/runs/50420673915):**
  - **build:** `--no-build-cache`로 `:compileJava`·`:compileTestJava`·`:test`가 실제로 실행됐다. `BUILD SUCCESSFUL in 5m 54s`, "9 actionable tasks: 8 executed, 1 up-to-date"다.
  - **Demo JavaScript tests:** 통과.
  - **Build and scan image, 1회차:** Docker 안의 `./gradlew bootJar`가 Maven Central에서 `429 Too Many Requests`를 받아 33초 만에 실패했다. 검사 단계는 건너뛰었다.
  - **Build and scan image, 2회차:** `gh run rerun --failed`로 이 job만 다시 돌렸고, 이미지 빌드와 Grype HIGH/CRITICAL 검사를 통과했다(약 2분). 검사 증거 artifact `image-scan-c76eabf…-2`가 남았다.
  - **비교:** 같은 커밋으로 거의 같은 시각에 돈 push 실행은 이미지 job까지 한 번에 통과했다. 2026-12-16~18의 이전 실패 4건은 모두 취약점 검사 실패였고, 429로 실패한 것은 이번이 처음이다.
- **남은 위험:**
  - Docker 빌드가 의존성을 매번 Maven Central에서 새로 받는다. 같은 429가 주간 실행에서 나면 코드 문제가 없어도 실패 알림이 갈 수 있다.
  - BuildKit 캐시를 붙이거나 build job의 JAR를 다시 쓰면 줄일 수 있다. 아직 하지 않았다.
  - [이미지 CI](IMAGE_CI.md#주간-점검--2026-12-19-추가)의 한계에도 적었다.
- **아직 보지 못한 것:** 첫 예약 실행(2026-12-21 월요일 03:00 KST)이 실제로 시작되는지는 그때 확인한다. 수동 실행 로그에는 테스트 개수가 나오지 않아 개수는 확인하지 않았다.
- **이 기록의 확인:** `git diff --check` 통과, 이 문서와 IMAGE_CI의 상대 링크·anchor 168개 누락 0. 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

## CI 주간 점검 추가 — 2026-12-19

사용자 요청("CI 주간 점검 추가")으로 [CI](../.github/workflows/ci.yml)에 주간 예약 실행과 수동 실행을 추가했다. 프로젝트 전체 점검에서 나온 두 문제의 후속이다.

- **문제 1:** push/PR CI는 Gradle 빌드 캐시를 쓴다. 문서만 바뀐 PR에서는 `:test FROM-CACHE`였다. 2026-12-18~19 문서 PR 17회 실행이 모두 그랬다.
- **문제 2:** 이미지 검사는 커밋이 있을 때만 돌아서, 커밋이 없으면 새 CVE를 알 수 없다.
- **변경:**
  - `schedule: '0 18 * * 0'`(한국 시각 월요일 03:00)과 `workflow_dispatch`를 추가했다.
  - 두 실행에서만 `build` job이 `--no-build-cache`를 붙여 모든 테스트를 실제로 돌린다. push/PR 실행은 그대로 캐시를 쓴다.
  - 이미지 job은 원래 매번 최신 취약점 DB를 받으므로(`cache-db: 'false'`) 바꾸지 않았다. 매주 같은 이미지를 새 DB로 다시 검사하고, Grype 예외 기한 검사도 함께 돈다.
- **문서:** [이미지 CI](IMAGE_CI.md#주간-점검--2026-12-19-추가)에 실행 시각, 이유, 한계를 적었다. 한계는 공개 저장소의 60일 무활동 시 예약 중지, 실패 알림 대상, digest 고정 기반 이미지다. README 검증 표의 CI 행에도 한 줄을 더했다.
- **확인한 것:**
  - `git diff --check` 통과.
  - README·IMAGE_CI·이 문서의 상대 링크·anchor 200개 누락 0.
  - 표현식 `(event == schedule || event == workflow_dispatch) && '--no-build-cache' || ''`을 직접 검토했다. 조건이 거짓이면 빈 문자열이 되고, 따옴표 없는 `$BUILD_CACHE_FLAG`는 인자를 남기지 않는다.
- **확인하지 못한 것:**
  - 로컬에 YAML 파서와 actionlint가 없어 정적 검사는 하지 못했다. 새로 내려받지도 않았다.
  - 예약·수동 실행이 실제로 캐시 없이 테스트를 돌리는지는 병합 전에는 확인하지 않았다. 병합 후 수동 실행 결과는 [CI 수동 실행 확인](#ci-수동-실행-확인--2026-12-19)에 있다.
- 컴파일·로컬 테스트는 실행하지 않았다. 앱 코드와 빌드 설정은 바꾸지 않았다.

## README 첫인상 정리 — 2026-12-19

사용자 요청("README 정리부터")으로 공개 저장소를 처음 보는 사람 기준으로 README를 다시 썼다. 프로젝트 전체 점검에서 "README가 내부 작업 기록처럼 읽힌다"는 지적의 후속이다.

- **구성:** CI 배지, 한 문단 소개와 합성 데이터 안내, 데모 화면(`docs/images/stage15/02-transfer-completed.png`), 핵심 내용 4개, 처리 흐름, 대표 설계 사례 5개, 검증 표, 직접 실행하기, 기술 스택, 보장하지 않는 것, 진행 이력, 문서 안내 순서다.
- **뺀 것:** "15단계", "확대하지 않는 범위" 같은 내부 용어 위주의 표와 날짜별 현재 상태 목록. 같은 내용은 이 문서와 각 단계 문서에 남아 있다. 2026-10-26 이전 README는 [README_HISTORY](README_HISTORY.md)에, 이번 직전 README는 Git 이력에 있다.
- **새로 넣은 것:**
  - 직접 실행 명령 4줄: `.env` 복사, `docker compose up -d --wait`, Kafka 토픽 준비, `Start-LocalDemo.ps1 -CreateCredentials -PrepareOnly`. 처리 활성 서버 실행은 가이드 1-4절로 연결했다.
  - Outbox를 구현하지 않은 대신 이체 행의 FDS `PENDING` 상태를 복구 스케줄러가 다시 평가한다는 설명. 허용 지연(기본 5분)을 넘긴 거래는 실패로 닫는다는 한계도 함께 적었다.
  - CI 설명에 "입력이 같으면 Gradle 캐시 결과를 쓴다"는 점. 문서만 바꾼 PR에서는 테스트가 `FROM-CACHE`로 복원된다.
- **유지한 사실:** 테스트 851개(2026-12-18), 부하 2,400건(2026-10-02, Boot 4 이관 전), 웹 시나리오 11개 항목(Claude가 내장 브라우저로 실행), EC2 배포 검증(2026-10, 지금은 AWS 계정 정지로 접속 불가). 숫자는 기존 기록에서 옮겼고 새로 측정하지 않았다.
- **확인:** `git diff --check` 통과, README와 이 문서의 상대 링크·anchor 192개 누락 0. GitHub 화면 렌더링은 병합 전에 보지 않았다. 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

## GitHub 저장소 공개 전환 — 2026-12-19

사용자 요청("공개 전 점검")으로 공개 전에 Git 이력과 GitHub 설정을 점검했다. 사용자가 커밋 이메일을 그대로 두고 공개하기로 정해("그대로 공개") Claude가 `gh repo edit --visibility public`으로 저장소를 공개로 바꿨다. 이후 저장소 상태는 `PUBLIC`이다.

- **점검 범위:**
  - 모든 ref의 커밋 65개: main 52개와 GitHub에 남은 PR head 커밋 13개. PR 커밋은 `refs/pull/*/head`를 임시 ref로 받아 검사한 뒤 지웠다.
  - PR 본문 12개와 PR·리뷰 댓글(0개).
  - 커밋된 적 있는 파일 이름, `.github/workflows`, 저장소 시크릿·릴리스.
- **방법:**
  - gitleaks 같은 전용 도구가 없어 `git log --all -p`의 추가된 줄을 Python 정규식으로 검사했다.
  - 일치한 값은 가려서만 출력했다.
  - 데모 토큰 2개는 원문과 SHA-256 해시를 정확히 대조했고 값은 출력하지 않았다.
- **결과 — 비밀 값 없음:**
  - AWS 키·개인 키·GitHub 토큰·Slack 토큰·JWT·presigned URL 서명이 모두 0건이다.
  - Slack 웹훅 1건은 테스트의 가짜 값(`TTEST…`)이다.
  - 데모 토큰 원문·해시는 0건이다.
  - `passw…` 일치는 일회용 smoke 컨테이너 비밀번호와 Dockerfile의 `passwd` 패키지 이름이다.
  - `.env`와 비밀 파일은 커밋된 적 없다. 커밋된 것은 `.example` 파일과 테스트용 env뿐이고, 로컬 compose 포트는 `127.0.0.1`에만 연다.
  - IPv4 일치는 루프백·`0.0.0.0`·버전 번호뿐이고, 12자리 숫자는 UUID 일부다.
- **GitHub 설정:**
  - Actions 저장소 시크릿과 릴리스가 모두 0개다.
  - 워크플로는 main 대상 `push`/`pull_request`와 `contents: read`뿐이고 `pull_request_target`은 없다.
- **공개된 정보(사용자가 알고 공개함):**
  - 커밋 작성자 이메일(62개 커밋). 가리려면 이력 재작성과 force-push가 필요해 하지 않았다.
  - 문서의 EC2 인스턴스 ID·리전·S3 버킷 이름. 접근 권한이 아니며 계정은 정지 상태다.
  - 로컬 Windows 사용자 경로 8곳.
  - 작성자 이름 `unknown`(5개 커밋)과 GitHub 표시 이름(3개 커밋).
  - main 커밋 14개의 `Co-Authored-By: Claude`, `AGENTS.md`, `CLAUDE_HANDOFF.md`.
  - LICENSE 파일이 없다. 보기와 GitHub 안의 fork는 되지만 재사용 허락은 주지 않은 상태다.
- **공개 후 확인:**
  - 로그인 없이 저장소 페이지·API·README의 PDF 미리보기·raw PDF가 모두 HTTP 200이다.
  - 받은 raw PDF가 7쪽 최종본과 바이트 단위로 같다(`cmp`).
  - 저장소가 비공개라고 적은 문서는 없어 다른 문서는 고치지 않았다.
- **확인하지 않은 것:**
  - 전용 도구 수준의 검사.
  - 스크린샷 이미지 재검토. 캡처 때 토큰 입력 칸이 비어 있는 것은 확인했다.
  - 공개 뒤 외부 캐시나 fork 여부.
- **이 기록의 확인:** `git diff --check` 통과, 이 문서의 상대 링크·anchor 156개 누락 0. 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

## 포트폴리오 PDF 최종본 — 2026-12-18

사용자 요청("최종본 만들기")으로 포트폴리오 PDF를 7쪽 최종본으로 정리했다.

- **6쪽 "로컬 데모 화면" 추가:** [화면 캡처](STAGE_15_MANUAL_TEST.md#화면-캡처) 4장을 잘라 넣었다.
  - 정상 이체 결과(거래 13)
  - 같은 요청 재전송 안내와 서버 상태
  - 잔액 부족(거래 미확정)
  - FDS 경고(거래 6, 1건)
  - FDS 경고 설명에는 결과 API에 규칙 코드가 없어 DB로 확인했다는 한계를 그대로 적었다.
  - 이미지는 빌드 때 `docs/images/stage15/` 원본에서 잘라 쓰므로 저장소만으로 다시 만들 수 있다.
- **쪽 구성:** 기존 6쪽 "DEMO & NEXT"는 7쪽이 됐고, "15단계 완료 근거"가 6쪽 화면을 가리킨다.
- **초안 표시 제거:** 꼬리말과 PDF 속성(subject), README 링크에서 "초안"을 뺐다. 새 화면 쪽 외의 본문 내용은 바꾸지 않았다.
- **`.gitattributes`에 `*.pdf binary`, `*.png binary` 추가:**
  - 원인: 이미지가 들어간 PDF는 앞부분이 ASCII85 텍스트라 NUL 바이트가 없다. 그래서 기존 `* text=auto eol=lf` 규칙에서 git이 PDF를 텍스트로 판정했다. 실제로 `git diff --check`가 PDF 내부 줄을 후행 공백으로 보고했다.
  - 위험: 텍스트로 판정되면 commit 때 줄바꿈 정규화로 뒤쪽 바이너리 글꼴 스트림이 깨질 수 있다.
  - 조치 결과: 지정 뒤 `text: unset`을 확인했다.
- **확인:** `PDF_OK pages=7 bytes=243421`. 7쪽 모두 쪽번호 `n / 7`, "초안" 문구 없음, 6쪽 이미지 4개를 pypdf로 확인했다. 1·6·7쪽은 렌더링해 눈으로 확인했다. 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

## AWS 계정 정지 기록 — 2026-12-18

사용자가 AWS 계정이 정지됐다고 알렸다("aws 정지먹어서 못할거같애"). 그래서 14단계 EC2/SSM 데모와 S3 백업에 지금은 접근할 수 없는 것으로 기록한다.

- **확인하지 않은 것:** 정지 사유, 정지 시각, 인스턴스·EBS 볼륨·S3 객체가 남아 있는지. Claude는 AWS에 접속하거나 설정을 바꾸지 않았다.
- **기록의 효력:** 14단계 배포·백업·복귀 인수 결과는 2026-10 당시 검증한 사실로 그대로 남긴다. "지금 접속할 수 있는 데모"라는 뜻으로 쓰지 않는다.
- **지금 보여 줄 수 있는 것:** 로컬 실행([가이드](LOCAL_DEMO_TEST_GUIDE.md)), [웹 수동 테스트 결과와 화면 캡처](STAGE_15_MANUAL_TEST.md#화면-캡처), 단계 종료 검증 기록.
- **문서:** README(14단계 상태, 검증 표, 배포 링크), PROJECT_OVERVIEW(맨 위 줄, 로드맵 14행), STAGE_14_OPERATIONS·STAGE_14_STATUS·EC2_DEPLOYMENT 머리말 안내, DEMO_UI, STAGE_15_REVIEW 질문 8 꼬리 질문, 이 문서의 현재 단계와 다음 작업, PDF 6쪽을 고쳤다. 14단계 세부 기록 본문은 당시 이력이라 고치지 않았다.
- **확인:** `git diff --check` 통과. 변경 문서 8개의 상대 링크·anchor 343개 누락 0. PDF 재생성 `PDF_OK pages=6`, 6쪽 렌더링을 눈으로 확인했다. 문서만 바꿨으므로 컴파일·테스트는 실행하지 않았다.

다음 작업: 사용자가 고른다. 후보는 데모 토큰 재발급, shadow 고정 버전 갱신, 정지 사유 확인(결제 문제면 미납 정리, 보안 문제면 액세스 키 교체 우선)이다. EC2 재배포는 후보에서 뺐다.

## 15단계 화면 캡처 추가 — 2026-12-18

사용자 요청("진행해줘")으로 완료 판단 뒤 웹 데모 화면을 캡처해 [결과 문서의 화면 캡처 절](STAGE_15_MANUAL_TEST.md#화면-캡처)에 넣었다. 저장소에는 5장(`docs/images/stage15/`, 합계 약 600KB)을 넣었다. 같은 형태라 뺀 3장을 포함해 8장 모두 D 드라이브 `realtime-transfer-fds-evidence/demo-ui-20261218`에 보관했다.

- **방법:** Node 22 스크립트로 헤드리스 Edge를 Chrome DevTools Protocol로 조작했다. 추가 설치는 없었다. 서버는 가이드 1-4의 처리 활성 실행(main `620560c`)이며 캡처 뒤 종료해 8080 해제를 확인했다. 캡처용 Edge 프로세스도 남지 않았다.
  - 앱 안 내장 브라우저는 화면을 파일로 저장하지 못해 쓰지 않았다.
  - 캡처 스크립트는 일회용이라 저장소에 넣지 않았다.
- **토큰:** 스크립트가 로컬 토큰 파일을 읽어 페이지에 넘겼고 출력하지 않았다. 연결하면 화면이 토큰 칸을 비운다. 8장 모두 열어 토큰·Webhook 같은 비밀값이 없음을 확인했다.
- **데이터 변화:** 중복 방어 화면을 위해 A(1)→B(2) 1,000원을 새로 보냈다(거래 13, 이체·FDS `COMPLETED`, 경고 0). 같은 요청 재전송에서 같은 거래 ID와 잔액 유지를 확인했다.
  - 캡처 뒤 DB는 거래 13건·경고 3건·메시지 처리 기록 16건(`COMPLETED` 15, `FAILED` 1)이다. 계좌 잔액 합계는 10,300,000원으로 그대로다.
  - 가이드 0절의 데이터 상태도 고쳤다.
- **한계:** 결과 조회 API가 규칙 코드를 주지 않아 FDS 경고 화면만으로는 규칙을 알 수 없다. 규칙은 DB로 확인했다. PDF에는 이미지를 넣지 않고 6쪽 문구만 고쳤다.

문서: STAGE_15_MANUAL_TEST(화면 캡처 절, 확인하지 않은 범위), STAGE_15_REVIEW(머리말, 체크리스트 캡처 항목 [x]), README(캡처 링크, 검증 표, 완료 범위), PROJECT_OVERVIEW, LOCAL_DEMO_TEST_GUIDE 0절, 이 문서의 현재 단계와 다음 작업, PDF 6쪽.

확인: `git diff --check` 통과. 변경 문서 6개의 상대 링크·anchor 270개 누락 0, 결과 문서가 가리키는 이미지 5개 존재. PDF 재생성 `PDF_OK pages=6`, 6쪽 렌더링을 눈으로 확인했다. 문서와 이미지만 바꿨으므로 컴파일·테스트는 다시 실행하지 않았다.

다음 작업: 사용자가 고른다. 후보는 새 코드의 EC2 재배포, 데모 토큰 재발급(웹 테스트 때 토큰이 Claude 대화 기록에 남음), shadow 고정 버전 갱신이다.

## 15단계 완료 판단 — 2026-12-18

단계 종료 검증 결과를 보고 사용자가 "완료로 판단"을 선택해 15단계를 완료로 처리했다. 화면 캡처를 먼저 추가하는 선택지는 고르지 않았다. 이로써 [로드맵](PROJECT_OVERVIEW.md#10-단계별-로드맵) 1~15단계를 모두 마쳤다.

근거:

- [웹 수동 테스트](STAGE_15_MANUAL_TEST.md): 로컬 웹→Kafka→DB 가이드 11개 항목 통과(2026-12-18, main `67e77e4`).
- [단계 종료 검증](#15단계-단계-종료-검증--2026-12-18): main `468101e`에서 캐시 없는 전체 `clean build` 성공, 91개 클래스·851개 테스트 실패·오류·건너뜀 0.
- 복습 자료: [STAGE_15_REVIEW](STAGE_15_REVIEW.md)의 구현 설명·면접 질문·1~2분 설명·종료 체크리스트.

완료 범위에 넣지 않은 것: 화면 캡처, 로컬 UI와 2026-12 변경의 EC2 재배포·재검증, 성능 재측정. 14단계의 합의 범위와 검증 한계는 그대로 유지한다.

문서: README·PROJECT_OVERVIEW(로드맵 15행)·STAGE_15_REVIEW 체크리스트·이 문서의 현재 단계와 다음 작업, PDF 6쪽을 완료 상태로 갱신했다. 문서만 바꿨으므로 컴파일·테스트·컨테이너 빌드는 다시 실행하지 않았다.

다음 작업: 로드맵에 16단계는 없다. 이후 작업은 사용자가 고른다. 후보는 새 코드의 EC2 재배포, 비밀값을 뺀 화면 캡처 추가, Ubuntu가 다음 shadow 수정을 낼 때 고정 버전 갱신이다.

## 15단계 단계 종료 검증 — 2026-12-18

사용자 요청("검증 실행해줘")으로 AGENTS.md의 대단계 종료 검증을 실행했다. 범위는 전체 `clean build`이며 PostgreSQL·Kafka Testcontainers 통합 테스트를 포함한다. 대상은 main `468101e`로, 15단계 기간의 변경(데모 UI, 2026-12 FDS DB 대조 확인, Tomcat·OS 패키지 패치, 문서)을 모두 포함한다.

결과:

- `.\scripts\Invoke-LocalGradle.ps1 clean build --no-build-cache --console=plain`
  - `BUILD SUCCESSFUL in 8m 46s`, `9 actionable tasks: 9 executed`(캐시 복원 없음)
  - 실행 중 PostgreSQL(`postgres:16.4-alpine`)과 Kafka(`confluentinc/cp-kafka:7.6.1`) 테스트 컨테이너가 뜬 것을 확인했다. 끝난 뒤 남은 테스트 컨테이너는 없다.
- 테스트(`build/test-results/test` XML 집계): 91개 클래스, 851개, 실패·오류·건너뜀 0.
  - 이름에 `Integration`이 들어간 클래스는 16개·126개다. Testcontainers를 쓰는 다른 클래스도 있어 이 숫자가 통합 테스트 전체 수는 아니다.
  - 가장 오래 걸린 클래스는 `TransferCommandConsumerFailureIntegrationTest`(18개, 306.7초)다.
- Gradle problems report 5건은 모두 컴파일러 경고이며 실패가 아니다. Spring Kafka `SerializationUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER`가 폐기 예정이라는 경고와 deprecation·unchecked 안내다.

세 번 실행한 이유:

1. 1차: 로그를 남기려고 PowerShell 안에서 `*>>`로 리디렉션했다. 실행기가 `$ErrorActionPreference = 'Stop'`이라 JVM의 stderr 경고가 PowerShell 오류로 바뀌어 스크립트가 중단됐다. Gradle은 계속 돌아 91개 클래스·851개·실패 0의 XML을 남겼지만, 빌드 종료 코드와 로그가 없어 검증 기록으로 쓰지 않는다.
2. 2차: 출력을 호출하는 쪽(OS)에서 리디렉션해 다시 실행했다. `BUILD SUCCESSFUL in 17s`였지만 `:test FROM-CACHE`로 1차 결과를 build cache에서 복원했다. 테스트가 실제로 실행되지 않아 검증 기록으로 쓰지 않는다.
3. 3차: `--no-build-cache`로 모든 작업을 실제 실행했다. 위 결과가 이 실행이다.

정리하면, 이 실행기의 출력을 파일로 남길 때는 PowerShell 안이 아니라 호출하는 쪽에서 리디렉션한다. 또 build cache가 테스트 결과를 복원할 수 있다(문서만 바뀐 PR 7·8의 CI도 `:test FROM-CACHE`였다). 그래서 단계 종료 검증은 `--no-build-cache`로 테스트가 실제로 실행됐는지 확인한다.

실행하지 않음: 로컬 이미지 빌드와 Grype 검사(같은 코드의 PR 8 CI에서 통과), EC2 재검증, 성능 재측정.

문서: STAGE_15_REVIEW 체크리스트와 질문 7·10, README·PROJECT_OVERVIEW·PORTFOLIO_CASES·STAGE_15_MANUAL_TEST의 "단계 종료 검증 대기" 문구, PDF 6쪽을 갱신했다. PDF 재생성 `PDF_OK pages=6 bytes=154818`, 6쪽 렌더링을 눈으로 확인했다. `git diff --check` 통과, 변경 문서 6개의 상대 링크·anchor 281개 누락 0.

다음 작업: 15단계 완료 여부 판단(사용자 결정), 화면 캡처 추가 여부. → 같은 날 완료로 판단했다(위 항목).

## 15단계 웹 수동 테스트 실행 — 2026-12-18

사용자 요청("테스트 너가해줄래?")으로 Claude가 [웹 데모 전체 테스트 가이드](LOCAL_DEMO_TEST_GUIDE.md)를 선택 항목까지 모두 실행했다. 화면 조작은 Claude 데스크톱 앱의 내장 브라우저로 했다. 결과는 [15단계 웹 수동 테스트 결과](STAGE_15_MANUAL_TEST.md)에 있다. 브랜치는 `docs/stage15-manual-test-results`이며 코드는 바꾸지 않았다.

실행:

- 시작 상태 확인(읽기 전용): Kafka 두 토픽 끝 offset 모두 0, `settlement` 그룹 없음, DB 사용자 테이블 0건, Redis 키 0개.
- 가이드 1-4 블록을 그대로 옮긴 스크립트로 처리 활성 서버를 켰다(main `67e77e4`, Consumer·FDS 집계·자동 복구 true, 알림·수동 false).
- 토큰은 내장 브라우저가 클립보드 읽기를 막아, 사용자 선택에 따라 Claude가 로컬 토큰 파일을 읽어 입력했다. 토큰 값은 문서·Git에 남기지 않았다.

결과: 기록표 11개 항목 모두 통과.

- 정상 이체 거래 1: 새 계좌의 첫 거래인데도 FDS `COMPLETED`였다. 12월 DB 대조 확인이 실제 화면에서 의도대로 동작했다.
- 중복 재전송: 같은 거래 ID, 잔액 불변.
- 잔액 부족: `INSUFFICIENT_BALANCE`, 거래 미생성. DLT에 1건이 기록됐는데, 설계대로다.
- 잘못된 입력 5종: 이체 4종은 브라우저가 거절해 요청이 나가지 않았고, 계좌번호 중복은 서버 409로 거절됐다.
- READER: 조회 200, 생성 403.
- 경고 3종: `HIGH_FREQUENCY`·`HIGH_AMOUNT_SUM`·`MANY_DISTINCT_RECIPIENTS`가 모두 기준값에서 생겼다. historyStatus는 `DATABASE_VERIFIED`다.
- 13분 대기 후 새 거래 12: FDS `COMPLETED`, 경고 0.
- 재시작 보존: 앱 종료와 컨테이너 3개 중지·시작 뒤 계좌 11개 잔액과 requestId 4개 결과가 같았다.
- 최종 DB: 계좌 11개·잔액 합계 10,300,000원(초기 합계와 같음)·거래 12건·경고 3건.

문서:

- 결과 문서를 새로 만들었다.
- README·PROJECT_OVERVIEW·STAGE_15_REVIEW(체크리스트)·PORTFOLIO_CASES의 "수동 결과 대기" 문구를 갱신했다.
- 가이드에 현재 로컬 데이터 상태와 Ctrl+C 뒤 `gradlew.bat` 질문 대처를 추가했다.
- PDF 5·6쪽 문구를 바꿔 다시 만들었다.

검증:

- PDF: Codex 런타임 번들 Python으로 `scripts/build_portfolio_pdf.py`를 실행했다. 첫 실행은 6쪽 "로컬 시연 순서" 상자 넘침 검사에 걸려 문구를 줄였고, 재실행 결과 `PDF_OK pages=6 bytes=154634`. `pdftoppm -r 80`으로 5·6쪽을 렌더링해 겹침·잘림이 없음을 눈으로 확인했다.
- `git diff --check` 통과. 변경 문서 7개(README, STAGE_15_MANUAL_TEST, LOCAL_DEMO_TEST_GUIDE, STAGE_15_REVIEW, PORTFOLIO_CASES, PROJECT_OVERVIEW, PROGRESS)의 상대 링크·`#anchor` 283개 누락 0. 문서·스크립트에 토큰 값이 없음을 검색으로 확인했다.
- 실행하지 않음: 단계 종료 검증(전체 `clean build`, PostgreSQL·Kafka Testcontainers 통합 테스트), Java 컴파일·단위 테스트(코드 변경 없음), EC2 변경.

다음 작업: 화면 캡처 추가 여부 결정, 단계 종료 검증, 15단계 완료 판단.

## 15단계 자료에 FDS DB 대조 확인 반영 — 2026-12-18

사용자 요청으로 main에 병합된 12월 변경(PR #4 FDS DB 대조 확인, PR #5 Tomcat 11.0.30·glibc 패치, 아래 PR #7 기반 이미지 갱신·shadow 패치)을 15단계 설명 자료에 반영했다. 브랜치는 `docs/stage15-fds-db-verification`이다. 문서와 PDF만 바꿨고 애플리케이션 코드는 바꾸지 않았다.

변경:

- [PORTFOLIO_CASES](PORTFOLIO_CASES.md): 사례 5 "짧은 관측 이력의 DB 대조 확인"을 문제/대안/선택/근거/한계/화면 재현 형식으로 추가했다. 기존 사례 번호와 README anchor는 유지했다. 사례 2의 한계에 사례 5 연결, 사례 4의 한계에 12월 변경의 EC2 미배포를 적었다.
- [STAGE_15_REVIEW](STAGE_15_REVIEW.md): 질문 5에 "새 계좌의 첫 거래도 이력 부족인가" 꼬리 질문과 답을 추가했다. 12월 코드 변경을 단계 종료 검증 범위에 포함한다고 적었다.
- README: FDS 설명, 대표 사례 표(사례 5), 확인 결과 표(FDS DB 대조 행), 현재 상태(2026-12-18)를 갱신했다.
- [PROJECT_OVERVIEW](PROJECT_OVERVIEW.md): 맨 위에 2026-12-18 요약을 추가하고, 로드맵의 15단계 상태 "다음 단계·미착수"를 "진행 중"으로 고쳤다.
- 포트폴리오 PDF: `scripts/build_portfolio_pdf.py`의 4쪽 이력 부족 절에 DB 대조 확인을, 6쪽 미보장 범위에 12월 변경의 EC2 미배포를 반영했다. 날짜를 2026-12-18로 바꾸고 "커밋/푸시 전일 수 있다"는 오래된 문구를 고쳤다.
- 아래 FDS 항목의 "다음" 문구를 PR #4 병합 결과로 바꿨다.

검증:

- 시스템 Python 3.11에는 ReportLab이 없어 PC에 설치된 Codex 런타임의 번들 Python(ReportLab 4.4.9, pypdf 6.10.0)으로 `scripts/build_portfolio_pdf.py`를 실행했다. `PDF_OK pages=6 bytes=153806`. 스크립트의 쪽별 텍스트 길이·대체 문자 검사를 통과했고, pypdf로 4쪽의 `DATABASE_VERIFIED`·날짜와 6쪽의 새 문구를 확인했다.
- `pdftoppm -r 80`으로 6쪽을 PNG로 만들어 바뀐 4쪽과 6쪽을 눈으로 확인했다. 글자 겹침이나 잘림은 없었다.
- 변경 문서 5개(README, PORTFOLIO_CASES, STAGE_15_REVIEW, PROJECT_OVERVIEW, PROGRESS)의 상대 링크와 `#anchor` 261개를 GitHub 방식 slug로 대조했다. 누락 0.
- `git diff --check` 통과.
- 실행하지 않음: 문서만 바꿨으므로 컴파일·테스트·컨테이너 빌드는 실행하지 않았다. EC2 변경도 없다.
- PR #6 첫 CI(head 47b0090): build·Demo JavaScript tests는 통과, 이미지 검사는 기반 이미지 shadow 패키지의 CVE-2026-150246으로 실패했다. 문서 변경과 무관해 PR #7로 따로 고쳤다. PR #7 병합 뒤 이 브랜치에 main을 병합했다. `PROGRESS` 충돌은 양쪽 새 항목을 모두 남겨 해결했고, 문서 4곳의 "Tomcat 11.0.30·glibc 보안 패치"를 shadow까지 포함하도록 고쳤다.

다음 작업: 사용자 웹 수동 테스트([수동 가이드](LOCAL_DEMO_TEST_GUIDE.md))와 결과·캡처 정리, 단계 종료 검증, 15단계 완료 판단. 첫 이체의 FDS `COMPLETED`도 이때 실제 화면에서 확인한다.

## 기반 이미지 갱신과 shadow 버전 고정 — 2026-12-18

PR #6(15단계 문서)의 CI에서 build·Demo JavaScript tests는 통과했지만 이미지 검사가 CVE-2026-150246(High)으로 실패했다. 문서 변경과 무관한 실패라 사용자 결정으로 별도 브랜치 `build/refresh-jre-base-shadow`에서 고친다. 보안 유지보수이며 15단계 기능 작업이 아니다.

확인:

- PR #6 CI(run 50285010026, head 47b0090)의 `grype.json`: Grype 0.118.0, DB v6.1.11(2026-12-18T06:20:06Z 빌드). HIGH 이상은 `login`·`passwd` 1:4.13+dfsg1-4ubuntu3.2의 CVE-2026-150246 2건뿐이고 수정 버전은 1:4.13+dfsg1-4ubuntu3.4다.
- Docker Hub의 최신 `21-jre-noble` index는 `db4cf613…`다(amd64 config 2026-12-16 생성, `JAVA_VERSION=jdk-21.0.13.1+2`). 이 이미지를 pull해 실행하니 glibc 3개 패키지는 2.39-0ubuntu8.13, `login`·`passwd`는 3.2였다. 이미지 안 `apt-cache policy`의 후보는 3.4였다.

변경:

- `Dockerfile` runtime 단계: digest를 `db4cf613…`로 바꾸고 glibc 고정 RUN을 지웠다. 같은 자리에 `login`·`passwd`만 3.4로 고정해 올리는 RUN을 넣었다. builder digest는 그대로다.
- [DECISIONS](DECISIONS.md)에 새 항목과 glibc 항목의 해제 기록을 추가했고, [IMAGE_CI](IMAGE_CI.md)·[CONTAINER_IMAGE](CONTAINER_IMAGE.md)를 맞췄다.

검증:

- `Dockerfile`의 runtime `FROM` 줄과 새 RUN 블록을 그대로 옮긴 시험용 Dockerfile을 `docker build --platform linux/amd64`로 만들었다. 실행 결과 `login`·`passwd` 1:4.13+dfsg1-4ubuntu3.4, glibc 3개 2.39-0ubuntu8.13이었다. 시험 이미지는 확인 후 지웠다.
- `git diff --check` 통과.
- 실행하지 않음: builder 단계를 포함한 전체 이미지 빌드(JDK 이미지와 Gradle 의존성을 새로 받아야 함), 로컬 Grype 검사, Java 컴파일·테스트(Java 변경 없음). 전체 이미지 빌드와 HIGH 이상 0건 여부는 이 PR의 CI 이미지 검사로 확인한다.

결과: PR #7 CI(run 50286639802, head e3a0c03)에서 build·Demo JavaScript tests·이미지 검사가 모두 통과했고, 2026-12-18 사용자 요청으로 main에 rebase 병합했다(1cfcbe0). build의 `test`는 Java·테스트 입력이 main과 같아 Gradle build cache에서 복원됐다(`FROM-CACHE`). Ubuntu가 다음 shadow 수정을 내면 고정 버전 때문에 이미지 빌드가 실패할 수 있다([DECISIONS](DECISIONS.md) 참고).

## FDS 짧은 Redis 이력의 DB 대조 확인 — 2026-12-16

사용자 요청으로 브랜치 `fix/fds-history-db-verification`에서 FDS 이력 판정을 보완했다. 운영 코드는 2026-12-02에 작성했다가 C 드라이브 공간 부족으로 중단했고, 오늘 테스트와 문서를 마쳤다. 15단계 기능이 아니라 FDS 동작 보완이다. 설계와 대안은 [DECISIONS](DECISIONS.md), 계약은 [FDS 집계](FDS_AGGREGATION.md#짧은-이력의-db-대조-확인)에 기록했다.

동작 변화: Redis 이력이 최대 창보다 짧아도, PostgreSQL에서 같은 계좌의 창 안 완료 거래를 Redis가 모두 관측했음이 확인되면 FDS가 COMPLETED가 된다(historyStatus `DATABASE_VERIFIED`). 다른 완료 거래가 없는 계좌의 첫 거래가 대표적인 예다. Redis가 못 본 완료 거래가 창 안에 있으면 기존대로 FAILED/FDS_INSUFFICIENT_HISTORY다.

코드:

- 신규 `FdsHistoryVerifier`: WARMING_UP일 때만 독립 읽기 트랜잭션으로 조회한다.
- `FdsWindowSnapshot`: 최대 창 관측 ID(`windowTransferIds`), `DATABASE_VERIFIED`, `complete()`, `databaseVerified()`를 추가했다. `FdsWindowCalculator`는 관측 ID를 모은다.
- `FdsRuleEvaluator`·`FdsStateService`·`FdsProcessingService`: 판정·최종 상태·지표를 `complete()` 기준으로 바꿨다.
- `SlackMessageFormatter`: 새 상태를 `DATABASE_VERIFIED (DB 대조 확인)`로 표시한다. 오늘 확인 중 이 처리가 빠져 UNKNOWN으로 표시되는 것을 발견해 추가했다.

테스트:

- 단위: `FdsHistoryVerifierTest` 7개를 새로 만들었다(완전/미관측/현재 거래 없음/한도 초과/AVAILABLE 미조회/트랜잭션 속성/설정 검증). 처리 순서·DB 대조 결과 사용·조회 실패 기록(FdsProcessingServiceTest), DATABASE_VERIFIED 평가와 긴 이력 거절(FdsRuleEvaluatorTest), 관측 ID 경계와 상태 승격 규칙(FdsWindowCalculatorTest), 최종 상태(FdsStateServiceTest), Slack 문구 테스트를 추가했다.
- 통합: `FdsIntegrationTest`의 첫 거래 기대값을 FAILED/WARMING_UP에서 COMPLETED/DATABASE_VERIFIED로 바꿨다. "Redis가 못 본 완료 거래가 있으면 이력 부족 유지"와 "실제 PostgreSQL에서 (t − 10분, t] 경계 조회" 시나리오를 추가했다. `FdsRecoveryIntegrationTest`는 상속으로 같이 실행되며, 기존 기대값이 유지되는 이유를 주석으로 남겼다.
- `scripts/verify_stage10_smoke.py`: 계좌의 유일한 완료 거래인 거래 1의 기대값을 `COMPLETED|4|true|`로 바꿨다([10단계 인수](STAGE_10_ACCEPTANCE.md)에 변경 표시).

문서: FDS_AGGREGATION, DECISIONS, ARCHITECTURE, FDS_RECOVERY, PROCESSING_METRICS, FDS_MANUAL_RECOVERY, SLACK_NOTIFICATION, LOCAL_DEMO_TEST_GUIDE, STAGE_10_ACCEPTANCE를 현재 동작에 맞췄다. 과거 운영·인수 기록(EC2 원본의 "초기 이력 부족 FAILED" 등)은 당시 사실이므로 고치지 않았다.

검증:

- `.\scripts\Invoke-LocalGradle.ps1 compileJava compileTestJava test --tests <아래 7클래스> --console=plain`. 첫 실행은 PowerShell의 `2>&1` 리디렉션 때문에 javac 경고 한 줄에서 실행기가 종료 코드 1을 보고했다. 리디렉션 없이 다시 실행하니 모든 task가 UP-TO-DATE였고 BUILD SUCCESSFUL(28초)이었다. 즉 Gradle은 첫 실행에서 이미 성공했다. JUnit XML(2026-12-16T01:16Z)에서 89개, 실패·오류·건너뜀 0을 확인했다: FdsWindowCalculatorTest 9, SlackMessageFormatterTest 12, FdsRuleEvaluatorTest 18, FdsHistoryVerifierTest 7, FdsProcessingServiceTest 13, FdsStateServiceTest 19, FraudAlertServiceTest 11. 모두 컨테이너를 쓰지 않는다.
- 사용자의 명시적 동의를 받아 FDS 통합 테스트 두 클래스만 실행했다. 실행 전 Docker Desktop이 꺼져 있어 켰고(엔진 29.6.2), 이미지는 기존 `postgres:16.4-alpine`·`redis:7.4.2-alpine`을 썼다. `.\scripts\Invoke-LocalGradle.ps1 test --tests 'com.example.realtime.fraud.service.FdsIntegrationTest' --tests 'com.example.realtime.fraud.service.FdsRecoveryIntegrationTest' --console=plain` → BUILD SUCCESSFUL(3분 30초). JUnit XML(2026-12-16T01:26Z) 기준 FdsIntegrationTest 10개, FdsRecoveryIntegrationTest 23개(상속 10개 포함)이며 실패·오류·건너뜀은 0이다. 새 시나리오 3개(첫 거래 DB 확인, 미관측 거래 시 이력 부족 유지, 실제 PostgreSQL 경계 조회)는 두 클래스에서 모두 통과했다. 수정 전 코드에 대해 새 테스트가 실패하는지는 따로 실행하지 않았다.
- 로컬에서 실행하지 않음: 다른 통합 테스트(Kafka 등), 전체 clean build, stage10 smoke 스크립트, Docker build·scan, EC2 배포.
- PR #4 CI(run 49720248454, head 826d73c): `build` job(`./gradlew clean build`, 9분 10초)과 Demo JavaScript tests는 통과했다. 이미지 검사는 실행 기반 이미지의 glibc CVE-2026-136270(High)으로 실패했다. FDS 변경과 무관한 실패이며, 사용자 결정으로 수정을 PR #5에 넣었다(아래 glibc 항목).

알려진 제약: 조회 시점에 commit되지 않은 거래는 보지 못한다. 로컬 통합 테스트는 FDS 두 클래스만 실행했고, 전체 테스트는 PR CI의 `clean build`에서 통과했다.

결과: PR #5 병합 뒤 main을 이 브랜치에 병합했다. `DECISIONS`·`PROGRESS`의 충돌은 양쪽 새 항목을 모두 남겨 해결했다. 병합 커밋 22634fb의 PR CI에서 build(`clean build`, 7분 9초)·Demo JavaScript tests·이미지 검사가 모두 통과했고, 2026-12-18 사용자 요청으로 main에 squash 병합했다(67664d6). Grype 예외 재검토는 PR #5에서 처리했다.

## PR #5에 glibc 버전 고정 업그레이드 추가 — 2026-12-16

PR #4의 이미지 검사가 CVE-2026-136270(High)으로 실패했다. PR #5도 같은 기반 이미지를 쓰므로 같은 이유로 실패할 것으로 보고, 사용자가 이 수정을 PR #5에 넣기로 결정했다. 보안 유지보수다.

확인:

- PR #4 CI(run 49720248454, job "Build and scan image")의 `grype.json`: Grype 0.118.0, DB v6.1.10(2026-12-15T06:25:18Z 빌드). HIGH 이상은 `libc6`·`libc-bin`·`locales` 2.39-0ubuntu8.12의 CVE-2026-136270 3건뿐이고 수정 버전은 2.39-0ubuntu8.13이다. Tomcat 항목은 없다.
- Docker Hub 메타데이터: `21-jre-noble` 태그는 index `d8c4be3c…`이고 amd64 config는 2026-12-02 생성, `JAVA_VERSION=jdk-21.0.13.1+2`다. 이 이미지와 현재 runtime digest가 8.12를 포함한다는 것, 그 안의 `apt-cache policy` 후보가 8.13이라는 것은 PR #4를 검토한 세션의 확인 결과다. 이 세션에서는 이미지를 pull하지 않았다.
- Ubuntu archive·security pool에 세 패키지의 2.39-0ubuntu8.13 `.deb`가 있다(HEAD 200).

변경:

- `Dockerfile` runtime 단계: `ARG VCS_REF` 앞에 세 패키지만 `--only-upgrade`로 8.13에 고정해 올리는 RUN을 추가했다. 기반 digest는 그대로다.
- [DECISIONS](DECISIONS.md)에 새 항목을 추가했고 [IMAGE_CI](IMAGE_CI.md)·[CONTAINER_IMAGE](CONTAINER_IMAGE.md)를 갱신했다.

검증:

- `git diff --check` 통과.
- 로컬 Docker build와 결과 이미지의 `dpkg-query` 확인은 기반 이미지 두 개와 Gradle·Ubuntu 패키지 내려받기가 필요해 사용자 확인을 기다린다. 아직 실행하지 않았다.
- 로컬 Grype 검사는 실행하지 않았다.

최종 근거는 PR #5 CI의 이미지 검사다. Ubuntu가 다음 glibc 수정을 내면 고정 버전 때문에 이미지 빌드가 실패할 수 있다([DECISIONS](DECISIONS.md) 참고).

결과: PR #5 CI(run 49724370510, head f0c7a0f)에서 build·Demo JavaScript tests·이미지 검사가 모두 통과했고, 2026-12-16 사용자 요청으로 main에 rebase 병합했다. 로컬 Docker build는 실행하지 않았다.

## Tomcat 11.0.30 적용과 기한부 예외 해제 — 2026-12-16

CVE-2026-133325 예외의 재검토일(2026-12-16)에 해제 조건을 확인했다. 예외를 그대로 두면 2026-12-17부터 CI `image` job의 기한 검사 단계가 모든 PR에서 실패한다. 15단계 기능 작업이 아니라 보안 유지보수다.

확인:

- Maven Central: `tomcat-embed-core`·`tomcat-embed-websocket`·`tomcat-embed-el` 11.0.30 POM은 200, 11.0.31 POM은 404다. `maven-metadata.xml`의 latest/release는 11.0.30이고 갱신 시각은 2026-12-09다.
- [Tomcat 11 보안 페이지](https://tomcat.apache.org/security-11.html): "Fixed in Apache Tomcat 11.0.30"(2026-12-08)에 CVE-2026-133325(Critical, 영향 11.0.28~11.0.29)가 있다. 같은 절의 다른 17건(Important 9·Moderate 2·Low 6)도 모두 11.0.29에 영향을 주며 2026-12-15에 공개됐다.
- 최신 Boot 4.0.x인 4.0.10의 BOM은 `tomcat.version` 11.0.27을 관리한다(4.0.8은 11.0.24). override는 계속 필요하다.

변경:

- `build.gradle`: `tomcat.version` 11.0.29 → 11.0.30.
- `.github/grype.yaml`: CVE-2026-133325 예외를 삭제하고 `ignore: []`로 되돌렸다. 예외 정책 주석은 남겼다.
- [DECISIONS](DECISIONS.md)의 첫 기한부 예외 항목에 해제 기록을 추가했고, [IMAGE_CI](IMAGE_CI.md)의 예외 설명을 갱신했다. CI 기한 검사 단계는 바꾸지 않았다.

검증:

- D 캐시 실행기 `dependencyInsight --dependency org.apache.tomcat.embed --configuration runtimeClasspath`: core·websocket·el 모두 11.0.30 선택(selected by rule, Boot 기본 요청 11.0.24). BUILD SUCCESSFUL 43초.
- 같은 실행기 `compileJava compileTestJava --rerun-tasks`: BUILD SUCCESSFUL 22초. 기존 테스트 코드의 deprecation 경고 1건은 이번 변경과 무관하다.
- 같은 실행기 `test --tests`로 DemoSecurityMvcTest·MvcSecuritySurfaceTest·DemoSecurityConfigurationTest·Lz4CompatibilityTest 실행: 4클래스 33개 성공(실패·오류·건너뜀 0), BUILD SUCCESSFUL 30초. 2026-11-30 Tomcat 11.0.29 적용 때와 같은 범위이며 컨테이너를 쓰지 않는다. MockMvc 테스트라 내장 Tomcat 서버 기동까지는 확인하지 않는다.
- 워크플로의 기한 검사 스크립트를 PyYAML로 추출해 날짜만 바꿔 실행했다. 새 설정은 2026-12-16·2026-12-17·2027-06-01 모두 통과(exit 0). 이전 설정은 2026-12-16 통과, 2026-12-17·2027-06-01은 "review date passed: 2026-12-16"으로 실패(exit 1). PyYAML로 `grype.yaml`을 해석해 `ignore: []`를 확인했다.
- `git diff --check` 통과.
- 처음에는 compile/test 호출을 PowerShell `*>&1`로 감쌌다. 그러자 javac 경고(stderr)가 실행기의 `ErrorActionPreference=Stop`에서 종료 오류가 됐다. 빌드 실패가 아니라 호출 방식 문제였고, 리다이렉트 없이 다시 실행한 결과가 위 기록이다.

실행하지 않음: 통합 테스트(Testcontainers)·전체 clean build, 로컬 Docker build·Grype 검사, EC2 변경. 11.0.30 이미지의 HIGH 이상 0건 여부는 PR CI 이미지 검사로 확인한다.

결과: 위 glibc 수정과 함께 PR #5 CI를 통과해 2026-12-16 병합했다. EC2의 기존 이미지는 이번 범위에서 재배포하지 않는다.

## 남은 Tomcat Critical의 기한부 예외 — 2026-12-02

PR #3(아래 최소 패치)의 CI 결과: build 통과(9분 28초), 이미지 검사 실패. 처음의 Critical 2·High 17은 모두 사라졌고 Critical 1건만 남았다. CVE-2026-133325(`tomcat-embed-core` 11.0.29, 영향 11.0.28~11.0.29, 수정 11.0.30)이다. 같은 DB(2026-11-29 생성)의 11.0.27 검사에는 없던 항목이다. 증거는 D 드라이브 `realtime-transfer-fds-evidence/image-scan-20261202-pr3`에 보존했다.

확인: Maven Central에 Tomcat 11.0.30 POM이 없다(core·el·websocket 모두 404). Gradle 캐시의 `tomcat-embed-core-11.0.29.jar`에는 `org/apache/catalina/tribes`·`catalina/ha` 클래스가 0개이고 `Cluster` 인터페이스만 있다.

사용자 결정으로 `.github/grype.yaml`에 이 CVE만 버전 고정 예외로 추가했다. 재검토일은 2026-12-16이다. CI 이미지 job 첫 단계에 예외 기한 검사를 추가했다. 근거와 해제 조건은 [DECISIONS](DECISIONS.md)에 기록했다.

검증: PyYAML로 두 YAML을 해석했다. 워크플로에서 추출한 기한 검사 스크립트를 네 경우로 실행했다. 오늘(2026-12-02) 통과, 2026-12-17로 가정하면 실패, `review-by` 누락 시 실패, 빈 ignore 목록은 통과. `git diff --check` 통과. 로컬 Grype·Docker 검사는 실행하지 않았고 PR CI에서 확인한다.

다음: PR #3 CI가 통과하면 main에 fast-forward 병합하고 PR #2를 rebase·재검사·병합한다. 11.0.30 배포 후 버전을 올리고 예외를 삭제한다.

## 앱 이미지 보안 gate 최소 패치 — 2026-11-30

데모 UI P2 보완 PR #2의 CI에서 build·Demo JavaScript tests는 통과했지만 `Build and scan image`가 HIGH 이상 취약점으로 실패했다. 사용자 요청으로 원인을 확인하고 별도 브랜치 `fix/image-scan-2026-11`에서 최소 패치를 적용했다. 15단계 기능 작업이 아니라 보안 유지보수다.

원인: Grype v0.118.0, 취약점 DB v6.1.10(2026-11-29T06:20:13Z 생성) 기준으로 Critical 2·High 17이 보고됐다(Medium 249·Low 52 등은 gate 대상 아님). PR #2의 변경(정적 JS·CI)과 무관한 기존 의존성·기반 이미지 항목이며 모두 수정본이 있다.

| 대상 | 현재 → 조치 | 건수 |
|---|---|---|
| Tomcat embed core·websocket | 11.0.27 → `tomcat.version` 11.0.29 | Critical 2, High 7 |
| snappy-java (kafka-clients 전이) | 1.1.10.7 → 관리 버전 1.1.10.9 | High 2 |
| runtime JDK | 21.0.12.1 → 기반 이미지 갱신(21.0.13.1+2) | High 6 |
| Ubuntu apt·libapt-pkg 2.8.3, libbrotli1 1.1.0-2build2 | 새 기반 이미지(ubuntu:noble 2026-11-10)에 수정본 포함 여부를 CI scan으로 확인 | High 4 |

증거는 D 드라이브 `realtime-transfer-fds-evidence/image-scan-20261130-pr2`에 보존했다. `grype.json`과 revision(PR merge commit `9d36f2c`), image ID를 포함한다. 같은 계열 패치만 올렸고 Boot·Kafka·Java major는 바꾸지 않았다. builder 이미지는 최종 이미지에 들어가지 않아 그대로 두었다. 기반 이미지 고정 값은 [CONTAINER_IMAGE](CONTAINER_IMAGE.md)에 갱신했다.

검증:

- Maven Central에서 Tomcat core·el·websocket 11.0.29와 snappy-java 1.1.10.9 POM 존재를 확인했다(HTTP 200).
- Docker Hub registry 메타데이터로 새 runtime index의 `JAVA_VERSION=jdk-21.0.13.1+2`, 생성 시각, 기반 layer를 확인했다. pull·실행하지 않았다.
- 처음 로컬 Gradle 의존성 해석·컴파일은 실패했다. PC 시계가 실제보다 약 5일 늦어(로컬 2026-11-25, GitHub 서버 2026-11-30) JVM이 Maven Central 인증서(유효 시작 2026-11-27)를 "PKIX validity check failed"로 거부했다. 시스템 로그에서 `SecTimeSync.exe`가 11-30으로, 약 1분 뒤 W32Time이 다시 11-25로 시계를 바꾼 기록을 확인했다. 원인은 확정하지 못했다.
- 시계가 정상(2026-11-30)으로 돌아온 뒤 D 캐시 실행기로 다시 실행했다. runtimeClasspath에서 tomcat-embed-core·el·websocket 11.0.29, snappy-java 1.1.10.9 선택을 확인했다. `compileJava compileTestJava` BUILD SUCCESSFUL(56초). DemoSecurityMvcTest·MvcSecuritySurfaceTest·DemoSecurityConfigurationTest·Lz4CompatibilityTest 4클래스 33개 성공(실패·오류·건너뜀 0), BUILD SUCCESSFUL 38초. 모두 컨테이너를 쓰지 않는 빠른 테스트다.
- 전체 clean build·통합 테스트·이미지 scan은 PR CI에서 확인한다.
- 실행하지 않음: 로컬 통합 테스트·전체 clean build, Docker build·scan, EC2 변경.

남은 것: PR CI 결과 확인. Ubuntu 패키지가 남으면 대응을 별도로 정한다. 통과하면 main에 fast-forward 병합한 뒤 PR #2를 rebase·재검사·병합한다. EC2에서 실행 중인 기존 이미지(c382011)도 같은 취약점을 가질 수 있지만 이번 범위에서 재배포하지 않는다.
## 15단계 P2 두 건 보완 — 2026-11-30

작업 당시 PC 시계 오류(실제보다 약 5일 늦음)로 2026-11-25로 적었던 날짜를 2026-11-30으로 정정했다. PR #2 CI 실행 기록이 2026-11-30이다. 위 보안 패치보다 먼저 한 작업이며, 보안 패치 브랜치 위로 rebase했다.

사용자 요청으로 2026-10-27 점검의 미수정 P2 두 건을 보완했다. 15단계 데모 UI 범위의 소단계이며 새 API·Entity·서버 코드는 바꾸지 않았다.

1. **계좌 조회 응답 역전**: `demo-core.js`에 계좌 ID별 요청 순번 `latestTracker()`를 추가했다. `demo.js`는 같은 계좌에서 가장 최근에 시작한 조회의 응답만 잔액을 바꾸거나 "갱신 실패"로 표시한다. 계좌 생성 응답도 최신 관측으로 순번을 올리고, 연결 해제 때 초기화한다. 순번은 초기화 뒤에도 재사용하지 않는다. 기준은 응답 도착 순서가 아니라 요청 시작 순서다. 먼저 보낸 요청을 서버가 더 늦게 처리했다면 그 값은 버려지고, 다음 갱신 때 반영된다.
2. **JS 테스트 CI 미연결**: `.github/workflows/ci.yml`에 Node 22 `demo-js` job을 추가하고 `image` job이 `build`와 `demo-js` 모두를 통과한 뒤에만 실행되게 했다. Gradle에는 Node 의존성을 추가하지 않았다. 브라우저 검사 `demo-browser.test.cjs`는 기존 결정대로 선택 실행으로 남긴다.

회귀 테스트: 새 `scripts/demo-ui.test.cjs`가 실제 `demo.js`를 Node VM의 합성 DOM과 응답 순서를 제어하는 fetch에 올려 확인한다(브라우저·서버·네트워크 없음). 수정 전 코드에서 늦게 도착한 이전 응답이 900원을 1,000원으로 덮어쓴 것과 늦은 이전 실패가 최신 값을 stale로 바꾼 것, 두 건이 실패하는 것을 먼저 확인했다. `demo-core.test.cjs`에 순번 단위 테스트 1개를 추가했다.

검증:

- `node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs`: 12개 성공(core 9, 화면 3), Node v22.12.0.
- `node --check`로 demo.js/demo-core.js/두 테스트 스크립트 구문 확인.
- PyYAML로 workflow를 해석해 job 3개와 `image.needs=[build, demo-js]`를 확인했다. actionlint는 설치돼 있지 않아 실행하지 않았다.
- `git diff --check` 통과.

실행하지 않은 것: Java 코드 변경이 없어 Gradle 컴파일·테스트는 생략했다. 통합 테스트·전체 clean build·브라우저 검사·이미지 scan·EC2 배포·원격 CI 실행은 하지 않았다. 새 `demo-js` job의 실제 GitHub 실행은 푸시 후에 확인해야 한다. 커밋·푸시하지 않았다.

다음 작업: 사용자 웹 수동 결과 반영과 15단계 종료 검증. 15단계 전체 완료로 처리하지 않는다.

## 현재 작업 Git 게시 준비 — 2026-11-02

사용자 요청으로 14단계 운영/인수 기록, 로컬 데모 UI와 선택 검사, 수동 가이드, 15단계 설명 자료/PDF 초안을 함께 커밋·푸시할 대상으로 확인했다. 원격 fetch 후 HEAD와 origin/main은 같은 a64d48e로 앞섬/뒤처짐 0이다. 변경 파일 32개 및 PDF 텍스트의 제한된 비밀값 패턴 검사에서 일치가 없었고 `git diff --check`를 확인했다. 비밀 토큰/.env/덤프/캐시 파일은 게시 대상에 없다.

아래 점검의 P2 두 건(계좌 조회 응답 역전, JS 핵심 테스트 CI 미연결)은 여전히 미수정이다. 이번 작업은 게시 요청으로 기능 보완이나 테스트/build·EC2 배포를 추가 실행하지 않는다. 과거 테스트 결과를 새 CI 성공으로 간주하지 않으며 실제 푸시/원격 반영 결과는 Git 기록으로 확인한다. 15단계 전체 완료와 사용자 웹 수동 테스트는 계속 대기 상태다.

## 전체 점검 요청: 핵심 경로·최근 변경 검토 — 2026-10-27

코드/보안 설정·로컬 실행기·문서·PDF 및 선택 테스트를 점검했다. 수정 요청이 아니므로 기능/설정 수정 없이 아래 미해결 항목과 검증 결과만 기록한다. 소단계 통합 테스트 금지 원칙에 따라 Docker/Testcontainers·전체 clean build·부하/장애 인수·새 이미지 scan은 실행하지 않았다. 모든 코드 경로의 무결성이나 15단계 종료를 보증하는 점검은 아니다.

발견 사항(미수정):

1. **P2 - 같은 계좌의 역순 조회 응답이 최신 화면 잔액을 덮어씀.** `demo.js`의 `loadAccount`/`rememberAccount`는 인증 epoch만 구분하고 계좌별 요청 순서는 구분하지 않는다. 실제 JS를 Node VM의 합성 DOM/fetch에 로드해 동시 GET 두 개를 제어한 결과, 최신 응답 900원이 먼저 표시된 뒤 늦은 과거 응답 1,000원이 도착하면 최신 조회값처럼 덮어썼다. 실제 네트워크/DB 호출은 0이며 DB 잔액 변경 문제가 아닌 화면 표시 경합이다. 계좌별 요청 버전 검사와 응답 역전/오래된 실패 응답 회귀 테스트가 필요하다.
2. **P2 - 새 JS 핵심 테스트가 CI에 연결되지 않음.** `.github/workflows/ci.yml`은 Gradle build/test와 이미지 검사만 실행하며 `scripts/demo-core.test.cjs`를 호출하지 않는다. Gradle에도 JS 테스트 task 연결이 없어 JS 회귀가 있어도 기존 CI가 통과할 수 있다. Node 실행 환경 및 핵심 JS 테스트 단계를 추가하는 보완이 필요하다. 브라우저 fixture 전체를 필수 CI로 확대할지는 별도 선택이다.

검증 결과:

- `node --test scripts/demo-core.test.cjs`: 8개 성공. `node --check`로 demo.js/브라우저 테스트 스크립트 구문 확인.
- D 캐시 실행기로 `test --offline` 및 정확한 클래스 selector 7개(DemoSecurityMvcTest, MvcSecuritySurfaceTest, DemoSecurityConfigurationTest, SettlementServiceTest, TransferRecordProcessorTest, FdsStateServiceTest, FdsProcessingServiceTest): 최종 7클래스/102개, 실패·오류·건너뜀 0, BUILD SUCCESSFUL 21초. 이 수에는 먼저 실행한 보안 31개가 포함되므로 합산하지 않는다. 컴파일 task는 UP-TO-DATE, test는 실제 실행됐다.
- 최초 샌드박스 Java 검사는 Gradle daemon 연결 실패로 테스트 전 종료했다. 승인된 재실행에서 보안 31개 성공(32초), 이후 위 102개 범위로 확인했다.
- 문서 56개 상대 파일 링크 916개 누락 0, scripts의 PowerShell 구문 오류 0, `git diff --check` 통과.
- 기존 PDF 6쪽 텍스트 추출/대체 문자 없음 및 Poppler 렌더 6장 시각 검사에서 한글·구조도·표·페이지 구성의 깨짐/잘림을 발견하지 않았다. PDF를 변경하지 않았다.
- Git 추적 대상의 주요 텍스트 파일에서 실제 Slack Webhook 형태/AWS access key ID/개인키 헤더의 제한된 패턴 검색은 일치 0. 비밀 파일의 Git 추적도 발견하지 않았다. 전문 secret scan이나 최신 취약점 검증을 대신하지 않는다.

실서버 POST·데이터 변경·EC2/Docker 조작·커밋/푸시는 하지 않았다. 다음은 위 2개 보완 여부 결정, 사용자 웹 수동 결과 반영, 단계 종료 시 최종 검증이다. 이번 선택 테스트 성공으로 전체 통합 검증이나 15단계 완료를 처리하지 않는다.

## 포트폴리오 PDF 초안 — 2026-10-27

사용자 요청으로 [6쪽 PDF](../output/pdf/Realtime_Transfer_FDS_Portfolio.pdf)를 작성했다. 소개·벡터 구조도·중복/잔액 정합성 사례·FDS/메시지 실패 경계·날짜별 검증 근거·시연/남은 작업을 포함한다. 이름/경력·실제 화면 캡처·미실행 테스트 결과는 임의로 만들지 않았다. 웹 수동 결과와 단계 종료 검증 반영 전 초안이며 15단계 완료 선언이 아니다.

재생성 소스는 `scripts/build_portfolio_pdf.py`이며 Windows 맑은 고딕과 ReportLab/pypdf가 필요하다. 번들 Python으로 생성했고 pypdf 6쪽/페이지별 텍스트 추출·대체 문자 없음 확인, Poppler PNG 6장 전체 시각 점검으로 한글·표·구조도·여백·페이지 번호를 확인했다. PDF는 D 드라이브 저장소의 output/pdf에 저장했다. 기존 문서의 검증 근거를 요약했으며 앱 테스트/build·서버·DB·Docker·AWS·커밋/푸시는 실행하지 않았다.

## 15단계 포트폴리오 자료 정리 — 2026-10-26

사용자의 조건부 진행 요청에 따라 14단계가 합의한 개인 비공개 EC2/SSM 데모 범위로 완료됐음을 문서에서 확인하고 15단계 자료 정리를 진행했다. 사용자가 수행할 웹 수동 테스트와 병행 가능한 문서 작업이며 테스트 완료를 전제하지 않는다.

README를 목적·구조·직접 실행·대표 사례·날짜별 검증과 한계 중심으로 정리하고 이전 내용을 [README_HISTORY](README_HISTORY.md)에 보존했다. [아키텍처](ARCHITECTURE.md), [설계/장애/배포 사례](PORTFOLIO_CASES.md), [면접 질문 10개·1~2분 설명·종료 체크리스트](STAGE_15_REVIEW.md)를 작성하고 개요/결정/인수인계의 최신 상태를 맞췄다. 12단계 2,400건, Boot 4 이관 833개, UI 선택 검사, EC2 후보/원본 인수를 서로 다른 근거로 구분했다.

검증: 대상 문서 9개의 상대 파일/코드 링크 424개 누락 0, README 사례 anchor 4개 누락 0을 확인했다. 신규 문서 4개의 fence 짝/후행 공백과 `git diff --check`도 통과했다. Mermaid는 텍스트 구조를 확인했으며 렌더러 실행 검증은 하지 않았다. 애플리케이션 테스트/통합/전체 build·새 시연 요청·서버/데이터·AWS 변경·커밋/푸시는 하지 않았다. 다음은 사용자 [수동 가이드](LOCAL_DEMO_TEST_GUIDE.md)의 실행 결과 반영과 단계 종료 검증이며 **15단계 전체 완료는 대기**다.

## 저장용 웹 수동 테스트 가이드 작성 — 2026-10-26

사용자 요청으로 [LOCAL_DEMO_TEST_GUIDE.md](LOCAL_DEMO_TEST_GUIDE.md)를 작성하고 README/DEMO_UI에서 연결했다. 로컬 Docker·기존 앱 종료·Kafka 대기 확인·기존 토큰 해시를 사용하는 처리 활성 bootRun 명령, 정상/고정 중복/잔액 부족/입력 검증/READER 권한, 독립 계좌의 빈도 탐지·11분 후 새 거래 평가, 선택 고액/수취인/재시작 보존 및 종료 절차와 빈 결과 기록표를 포함한다. Start-LocalDemo가 자동 처리를 끄는 실행기라는 점, 202/404/503·UNKNOWN·FDS 이력 부족의 의미와 실제 rule_code를 현재 코드와 대조했다.

문서만 작성했으며 활성화 명령·계좌 생성/이체·FDS 관측·새 서버 기동·테스트/build·AWS 변경은 실행하지 않았다. PowerShell 코드 블록 9개의 구문 검사를 실행 없이 통과했고, 가이드/DEMO_UI 상대 파일 링크 7개 누락 0과 `git diff --check`를 확인했다. 현재 서버/초기화 후 데이터는 직전 관측을 유지하며 다음은 사용자가 가이드에 따라 수행할 수동 확인이다. 자동화 전체/15단계 완료 증거로 취급하지 않는다.

## 사용자 요청 로컬 테스트 데이터 초기화 — 2026-10-26

초기화 후 기존 토큰으로 로컬 앱을 재기동했고 `/demo/index.html` HTTP 200을 확인했다. 자동 처리 비활성 상태를 유지했으며 `git diff --check`도 통과했다.

사용자가 로컬 전체 초기화와 DEMO-1024/DEMO-0319 정리를 요청했다. PC Docker 프로젝트 `realtime-transfer-fds`와 로컬 DB `realtime_transfer`를 확인했다. 삭제 전 계좌는 demo-001/DEMO-1024/DEMO-0319 총 3개, 거래·경고·감사·메시지상태·수동복구는 0건이었다. Redis DB0 키 0, 두 Kafka 토픽의 모든 partition earliest/latest는 기존 관측과 이번 latest 0이며 소비자 그룹 목록도 비어 있어 메시지·캐시 삭제나 volume 재생성이 필요하지 않았다.

로컬 앱을 종료하고 8080 미수신을 확인한 뒤 PostgreSQL custom dump(28,075 bytes)를 D 캐시 `pre-reset-20261026-e37786cc88274fc5a40826e37d55c11d/realtime_transfer.dump`에 접근 제한해 보관했다. SHA-256 `291538a88cde23ee0a7db76baf37636ca800deec54f6bd8c8d6e64e8397d1c79`, archive 목차의 account 데이터 포함을 확인했으며 별도 복원 시험은 하지 않았다.

백업 hash·로컬 프로젝트·앱 정지·삭제 전 계좌/업무 건수를 재확인하고 단일 트랜잭션에서 업무 6개 테이블을 TRUNCATE RESTART IDENTITY했다. notification_destination의 SLACK seed 행은 유지하고 정지/대기 상태만 기본값으로 되돌렸다. 업무 6개 테이블 모두 0건, account_id_seq=1/is_called=false, 성공 migration 6개 보존을 확인했다. 토큰/.env/스키마·컨테이너·volume·EC2는 삭제/변경하지 않았다. 이후 기존 로컬 실행기로 자동 처리 7개 false 상태의 서버 재기동을 진행한다. 화면에는 이전 계좌가 메모리에 남을 수 있으므로 새로고침과 토큰 재연결이 필요하다. 삭제 데이터는 위 백업으로 복구 가능하며 전체 테스트·새 거래 생성·커밋/푸시는 하지 않았다.

## 로컬 토큰 준비 및 화면 기동 성공 — 2026-10-22

사용자가 기존 토큰을 모른다고 답하고 로컬용 신규 생성에 동의했다. `Start-LocalDemo.ps1`로 CSPRNG 32byte/역할별 64hex 토큰을 저장소 밖 D 캐시 `local-demo-credentials`에 생성했다. 폴더/파일의 상속 차단과 현재 사용자·SYSTEM만 FullControl인 ACL을 확인했다. 기존 토큰을 덮어쓰지 않고 이후 재사용하며 해시만 프로세스 환경에 주입한다. `.env`/EC2/사용자 전역 환경은 그대로다. 승인 프로세스에서 불필요한 ACL 재설정의 권한 오류가 발생해 이미 정확히 제한된 ACL은 검사 후 재사용하도록 보완했다.

로컬 DB·Redis·Kafka healthy, 앱은 8080/127.0.0.1에서 6.397초에 기동했다. 실제 GET으로 데모 HTML HTTP200/제목 일치, 두 역할 각각 info 인증 성공, 인증 readiness UP을 확인했다. Consumer DISABLED/FDS false/알림 false이며 실제 계좌 생성/이체 POST·Slack 발송은 하지 않았다. 로컬 화면 연결까지 완료했고 다음은 사용자가 OPERATOR 토큰을 직접 붙여넣어 연결하는 단계다. 사용법은 [DEMO_UI](DEMO_UI.md). PowerShell 구문·ACL·재사용 확인을 수행하며 전체 테스트/컨테이너 재생성·이미지 빌드·커밋/푸시는 하지 않는다. 아래 기동 실패 기록은 해결 전 이력이다.

## 로컬 데모 기동 준비 — 2026-10-22

사용자가 Docker Desktop을 켠 뒤 기존 로컬 PostgreSQL·Redis·Kafka 컨테이너를 재생성/삭제 없이 시작했다. D 캐시 실행기로 bootRun을 시도하면서 Consumer/FDS 집계·복구·수동 및 알림/dispatch/수동 7개 설정은 실행 인자로 false를 지정했다. DB 연결과 Flyway V1~V6 검증(새 migration 없음)은 성공했지만 `Two valid SHA-256 demo credential digests are required for web startup`으로 종료했다. 현재 실행 환경의 데모 토큰 해시 구성이 유효하지 않아 웹 서버는 아직 실행되지 않았다. 기존 토큰 보유 여부를 사용자에게 확인하고 해시 설정을 준비하는 것이 다음 작업이다. 토큰/해시 생성·교체, .env 내용 출력/수정, 실제 이체·알림 전송, 통합 테스트·전체 build·EC2 변경은 하지 않았다.

## 15단계 데모 UI — 2026-10-21

사용자의 “지금 데모 화면 만들어 줄래?” 요청으로 `/demo/index.html`과 CSS/JS를 추가했다. 기존 같은 서버 API로 토큰 연결·운영 상태·합성 계좌 생성/ID 조회·새 이체·고정 동일 payload 중복 요청·UUID 결과 조회·잔액 갱신을 제공한다. 이체/FDS 상태·경고 건수와 원문 JSON을 분리해 표시한다. 새 API/Entity/계좌 목록·경고 상세 API는 만들지 않았다. [사용법·한계](DEMO_UI.md)를 따른다.

정확한 정적 파일 4개의 GET만 공개하고 보호 API의 READER/OPERATOR 계약은 유지했다. 토큰은 메모리/헤더 전용이며 same-origin·CSP·no-referrer를 적용했다. Long/금액은 숫자 문자열로 정밀도를 보존하고 202/404/503의 불확실성·FDS 이력 부족을 별도로 보여준다. POST 자동 재시도는 없으며 GET만 약 60초 bounded poll한다.

검증: `node --test scripts/demo-core.test.cjs` 8개 성공. D 캐시 실행기 `scripts/Invoke-LocalGradle.ps1 test`로 DemoSecurityMvcTest 20·MvcSecuritySurfaceTest 7·DemoSecurityConfigurationTest 4, 합계 31개(실패/오류/건너뜀 0), BUILD SUCCESSFUL 1분 11초. 첫 시도는 Gradle 데몬 연결 실패로 테스트 전 종료했고 승인된 재실행에서 성공했다. 선택 브라우저 스크립트 `scripts/demo-browser.test.cjs`는 설치된 Chromium/로컬 합성 응답으로 계좌·잔액·고정 중복 요청·503/404 조회·권한·토큰 비저장·모바일을 확인했다. Edge 기동 실패 후 기존 Chromium을 사용했으며 추가 설치는 하지 않았다. 실제 DB/Kafka 통합·전체 build·이미지 scan·EC2 호출은 하지 않았다. 기존 833개 전체 결과를 이번 UI 검증으로 재사용하지 않는다.

브라우저 증거는 D 드라이브 `realtime-transfer-fds-evidence/demo-ui-20261021`에 보존한다. 기존 Stage14 더티 문서를 유지했고 커밋/푸시·실제 비밀 변경·새 배포는 하지 않았다. 현재 EC2 c382011 이미지에는 새 UI가 없으며 로컬 서버는 재시작이 필요하다. 다음은 사용자 로컬 화면 확인과 포트폴리오 요약/구조도·대표 시연 자료 정리이며 15단계 전체 완료는 아니다. 아래 미착수/대기 문구는 당시 이력이다.

## 14단계 마무리 — 개인 비공개 EC2 데모 범위, 2026-10-21

합의한 단일 EC2/SSM 학습 데모의 구현·선택 인수·수동 운영 기준·복습 문서를 마무리했다. [운영·보관 기준](STAGE_14_OPERATIONS.md), [유지보수·고지 범위](CANDIDATE_MAINTENANCE.md), [면접 질문 11개와 답변](STAGE_14_REVIEW.md)을 연결했다. 최종 후보의 격리 인수와 원본 교체·최소 정상/중복 인수, 로컬 XML 90클래스/833개·정확한 코드 CI·10월 20일 동일 DB 이미지 5개 high gate는 기존 실제 근거다. 이번 문서 작업으로 다시 실행하지 않았다. 최종 로컬 전체 명령의 exit·완전한 로그/시간 미보존 한계도 유지한다.

현재 원본은 8거래·잔액 983000/17000·Alert 1이며 검증된 교체 전/외부 백업 경계는 7거래다. 기존 volume·설정·구이미지·백업·격리 사본·D 드라이브 증거는 보존한다. 숫자 보관 일수·자동 백업/삭제·예산 알림·S3 lifecycle을 대신 확정하거나 실행하지 않고, 삭제나 다음 변경 전 대상·대체 복구 근거를 별도로 검토하는 수동 기준만 정리했다. 독립 새 호스트 전체 복구·PITR/HA·무손실 downgrade·공개 HTTPS·전체 라이선스 법률 검토/공개 재배포 승인은 이번 완료 범위가 아니다.

다음은 **15단계 포트폴리오 전달 자료 정리(아직 미착수)**다. 기존 목적·구조·대표 검증/장애 사례·재현 자료를 연결하며 새 기능이나 추가 EC2 실험은 시작하지 않는다. 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/프로젝트 `fds-demo`이고 서버/원본 5개는 마지막 사용자 출력에서 실행 중이다. 이번 작업으로 중지·기동·POST·AWS 설정 변경·커밋/푸시를 하지 않았다. 아래 날짜별 대기·미완료 표시는 각 당시의 이력이다.

문서 변경 13개(기존 갱신 11개·신규 운영/복습 2개)의 상대 파일 링크 492개/누락 0, `git diff --check`와 신규 파일의 줄 끝 공백 검사를 통과했다. 링크 검사는 파일 존재 범위이며 외부 URL/문서 내 anchor를 재검증한 것은 아니다. 컴파일·앱 테스트·전체 build·이미지 scan·AWS 조회를 새로 실행하지 않았다. 이번 변경은 미커밋 상태이며 커밋/푸시도 하지 않았다.

## 원본 교체·정상/중복 최소 인수 완료 — 2026-10-21

사용자 실제 `ORIGINAL_DUPLICATE_RESULTS_COLLECTED`(UTC 06:18:45)로 새 UUID `fd500014-0021-4000-8000-000000000001`의 동일 1,000원 요청 두 건이 모두 202를 반환했음을 확인했다. 발행 직전 계좌 2개·잔액 984000/16000·거래 7·Alert 1·FDS 작업 0·해당 UUID 0이었고, 발행 후에는 거래 8·해당 UUID 1·잔액 983000/17000이다. 실제 거래 8의 source 1→target 2, amount 1000, COMPLETED를 확인해 신규 거래와 잔액 변경이 한 번임을 검증했다. Kafka source end 9→11, DLT 0/0/0, settlement partition 0 committed/end 11/11·lag 0이며 다른 partition은 end 0/미사용이다. 두 202만으로 exactly-once를 주장하지 않고 DB·소비 결과를 함께 근거로 삼는다.

거래 8의 FDS는 FAILED/FDS_INSUFFICIENT_HISTORY·시도 1·nextRetryAt=null·신규 Alert 0·messageFailure=null이다. 전체 Alert 1/FDS 작업 0이며 이력 부족은 이체 실패/rollback이나 FDS 평가 COMPLETED가 아니다. info는 Consumer RUNNING·FDS 집계/복구 true, 복구 스캔 COMPLETED(lastScanCompletedAt=06:18:37.077009317Z), FDS PENDING 0/알림 PENDING 1·알림/dispatch false다. 빈 스캔 완료를 새 장애 복구 실험으로 확대하지 않는다. 같은 최종 후보의 격리 FDS 완료/빈도/DLT/정상 재시작 근거와 구분해 원본에서 10분 warmup·전체 suite를 반복하지 않는다.

원본 새 버전 교체·선택 데이터/metadata 확인·처리 활성화·정상/중복 최소 인수는 완료다. 현재 원본 8거래와 교체 직전 77M snapshot/기존 외부 백업의 7거래 경계를 구분하며, 이번 신규 거래까지 새 외부 백업에 포함됐다고 기록하지 않는다. 다음은 운영/보관·고지 범위·면접 복습/인계 문서 마무리다. 보관 기간·예산 알림·S3 lifecycle·삭제/비밀 외부 보관을 새로 설정하지 않았고, STAGE_14_REVIEW.md·14단계 전체 완료·커밋/푸시는 아직이다. 추가 POST/재시작/전체 테스트/scan은 하지 않는다. 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`과 `-p fds-demo`이며 서버/원본 5개는 마지막 관측에서 실행 중이다. 아래 발행/활성화 대기는 이전 시점 이력이다.

이번 후속 정리는 문서 8개만 갱신했으며 `git diff --check`와 상대 파일 링크 343개/누락 0을 확인했다. 원격 기동·조회·POST는 사용자 실행 결과로 기록했고 에이전트가 AWS/EC2를 직접 호출하거나 추가 앱 테스트/build/scan·커밋/푸시를 실행하지 않았다.

## 원본 처리 활성화·실제 readiness 통과 — 2026-10-21

사용자 실제 `PROCESSING_ENABLE_RESULTS_COLLECTED`(UTC06:05:38)에서 앱만 재생성/Started, 인증 readiness/info200·UP, Consumer RUNNING·FDS 집계/자동 복구true를 확인했다. 알림/dispatchfalse·worker DISABLED·destination NOT_CHECKED, FDS PENDING0/알림 PENDING1이다. recoveryState NEVER_RUN은 아직 첫 복구 스캔 미실행 관측이며 오류나 복구 스캔 성공으로 확대하지 않는다. 안내는 비활성config 고유사본 저장·3개 환경값만 변경한 resolved모델 비교/atomic replace 뒤 앱만 재생성하는 순서였고 구체 backup파일명은 사용자 출력에 포함되지 않았다. 저장소/Nginx는 재시작하지 않았으며 metadata/offset/알림은 변경하지 않았다. Consumer/복구 활성화로 발생 가능한 내부 쓰기와 새 API POST를 구분한다.

다음은 새 UUID `fd500014-0021-4000-8000-000000000001`의 합성1000원 동일payload POST2개로 원본 정상/중복 경로만 확인하는 일이다. 아직 발행 결과는 없다. 직전 SQL snapshot에서 원본 잔액984000/16000·계좌2/거래7/경고1·해당UUID0 및 최신 Kafka end source9/DLT0, 실제 readiness/Consumer/FDS/알림 설정을 다시 확인해 다르면 발행하지 않는다. 각 POST가202와 동일UUID를 반환할 때만 두 번째 의도된 발행을 하며 자동 POST재시도는 없다. GET만 제한적으로 조회하고 DB 잔액983000/17000·총8/UUID1·금액/계좌/완료 상태 및 Kafka group관측으로 판단한다. 초기FDS이력부족은 이체실패와 별도로 설명하고 전체/10분warmup 검증을 반복하지 않는다. 오류/응답불명/timeout 때 재POST하지 않는다. 운영정책/복습·14단계 종료도 아직이다. 아래 활성화대기는 이전 시점 이력이다.

## 원본 선택 데이터·Kafka metadata 조회 통과 — 2026-10-21

사용자 실제 `ORIGINAL_BASELINE_COLLECTED`(UTC05:51:53)에서 계좌2개·잔액984000/16000·거래7·Alert1, Flyway V1~V6 성공, 거래7/기존 UUID 끝번호7의 이체/FDS COMPLETED를 확인했다. 과거 원본 관측과 일치하며 격리 사본14거래를 가져온 상태가 아니다. 교체 직전 SQL 전수 비교를 새로 수행한 것으로 확대하지 않는다. Redis loading0·AOF enabled1·rewrite/write status ok다.

Kafka finalized metadata.version3.9-IV0/kraft.version0(epoch47244), 두 토픽의 기존 TopicId와 각3partition·replication1·기존 보관 설정을 확인했다. earliest/latest는 둘 다 source9/0/0·DLT0/0/0으로 현재 보관된 처리대상 레코드는 없고 end offset9는 메시지9개가 아직 남았다는 뜻이 아니다. 기존 세 사본 qcnwbng3/hcjepyoh/kk6pl8oa도 모두 중지다. offset reset·feature 승격·재format·새 POST·처리 활성화는 하지 않았다.

다음은 운영 JSON에서 Consumer/FDS 집계/자동 복구3개만 true로 바꾸고 알림/dispatch/수동4개false를 유지한 앱 단독 재생성이다. 아직 실행 결과는 없다. 변경 전7개false를 요구하고 전후 Compose 해석 차이가 정확히3개 환경값인지 비교한 뒤 비활성 구성의 고유 private 사본을 보존하고 atomic replace한다. 저장소/Nginx는 재시작하지 않으며 actual 인증 readiness/info를 확인한다. 활성화 순간부터 처리 쓰기가 가능하므로 dry run으로 표현하지 않고 실패 시 자동 config rollback·구버전 기동을 하지 않는다. 이후 정상/중복 요청 최소 인수·운영정책/복습·14단계 종료가 남는다. 아래 원본 선택 조회 대기는 이전 시점 이력이다.

## 원본 새 이미지 기동·비활성 웹 인수 통과 — 2026-10-21

사용자 결과 `ORIGINAL_START_RESULTS_COLLECTED`(UTC05:46:58)에서 원본 `fds-demo` 5개가 승인 후보 이미지로 재생성·기동된 것을 확인했다. 실제 ps는 clean 앱 c382011 Up, Kafka4.2.2/나머지4개 Healthy, Nginx host loopback8080만 공개다. 익명 health·인증 readiness/info 모두 HTTP200·health/readiness UP이다. Compose 진행 표시의 app Healthy를 Docker healthcheck 존재 근거로 삼지 않으며 app의 ps에는 health가 없고 실제HTTP로 판정했다.

info는 Consumer DISABLED·FDS 집계/복구false·복구 DISABLED, 알림/dispatchfalse·worker DISABLED·destination NOT_CHECKED다. FDS PENDING0, 알림 PENDING1을 확인했다. 구성의 수동 기능도 false이며 새 POST/처리 활성화/실제Slack은 실행하지 않았다. **원본 이미지 적용과 비활성 웹 기동은 이제 완료**지만 선택 데이터/metadata 조회와 처리 활성화 뒤 최소 인수·운영정책/복습·14단계 종료는 남는다. 기존 원본 설정 파일과6volume·교체 전77M snapshot은 보존했다. 저장소의 새 실행에 따른 내부 쓰기까지 없다고 표현하지 않는다.

다음은 PostgreSQL 잔액/건수·V1~V6/기존 거래7, Redis AOF 상태, Kafka finalized metadata/토픽/offset과 다른3개 사본 중지 상태의 읽기 전용 조회다. 아직 이 결과는 없다. 교체 직전 SQL 기준값을 수집하지 않았으므로 기동 후 관측을 즉시 교체 전 값과 전수 일치한 증거로 확대하지 않고 과거 원본7거래 기록과 대조한다. 격리 사본14거래 기준값을 원본에 요구하지 않으며 retention 만료/소비자 그룹 소실을 임의 reset/복구하지 않는다. 원본 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`과 프로젝트 `fds-demo`이며 아래 기동 대기는 이전 시점 이력이다.

## 원본 새 구성 검사 통과·적용 기동 대기 — 2026-10-21

사용자 실제 결과는 `STAGING_DIR=/opt/fds-promote-kgeh6psb`, `IMAGES_MATCH=5`, `EXISTING_VOLUMES_FIXED=6`, `PROCESSING_FLAGS_FALSE=7`, `ORIGINAL_FILES_UNCHANGED`, `STAGING_CONFIG_OK`다. 승인 payload의 공개 구성3개 checksum·후보5개 native image ID/앱 revision·기존6volume와 미사용·원본 secret 경로/Kafka cluster ID·loopback8080·처리/알림/수동7개false를 확인하고 standalone `compose.promotion.json`의 Compose 구문 검사를 통과했다. 원본 설정/권한/데이터와 컨테이너는 아직 변경하지 않았다. private stage700·JSON/env600, Nginx 공개 구성은 bind 안에서 읽을 수 있도록644다.

다음은 이 JSON과 `-p fds-demo`만 사용해 자동 pull/build 없이 원본5개를 새 이미지로 재생성·기동하고 실제 익명 health와 인증 readiness/info를 확인하는 일이다. 이는 이제 실제 원본 변경이며 기존6volume·복귀 백업은 보존한다. 아직 원격 기동 결과는 없고 서비스 성공/14단계 완료로 기록하지 않는다. 앱은 Docker healthcheck가 없어 actual HTTP로 판정한다. 원본/격리 data를 복사하거나 metadata를 승격하지 않으며 실패 시 volume 삭제나 구버전 태그의 무조건 재기동을 하지 않는다. 기동 뒤 원본 선택 데이터 기준값/처리 활성화·운영 정책/복습이 남는다. **향후 운영 기준 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`이며 기존 원본 base Compose나 env만 바꿔 실행하지 않는다.** 아래 staging 미실행 문구는 이전 시점 이력이다.

## 현재 원본 일관 백업 완료·새 구성 준비 대기 — 2026-10-21

변수 충돌을 수정한 재개 명령의 사용자 결과 `CURRENT_ORIGINAL_BACKUP_OK`로 `/var/backups/fds-preupgrade-uDX706BL`의 완료를 확인했다. 원본 저장소6개(postgres/redis/kafka/kafka-extra-data/kafka-shared-config/kafka-secrets) archive와 private-config·original-layout·volume-map·prior-image-checksum·recovery 총11개 파일의 SHA-256 검사가 모두 OK이며 표시 사용량은77M다. 명령의 private 디렉터리700/root·완료 파일600/root와 원본 중지/volume 미사용 조건도 통과했다. 앞선 부분 백업/실패를 이 결과로 갱신한다. 원본 데이터·권한·설정과 서비스 기동은 변경하지 않았다. 같은 서버의 교체 전 복구 경계이며 외부 보관·복원 실행이나 이후 쓰기의 무손실 복귀를 새로 입증한 결과는 아니다.

다음은 별도 root700 staging에 승인 payload의 Compose/Nginx와 private env 사본을 준비하고, 정확한5개 이미지 native ID/앱 revision·기존6개 volume external 연결·원본 secret/cluster ID·loopback8080·처리/알림/수동7개false를 검사하는 일이다. app이미지를 별도 고정하고 Docker inspect는 환경값이 아닌 필요한 식별/연결 필드만 조회한다. 새 구성은 standalone Compose JSON으로 재해석하며 아직 원격 실행/폴더 생성/검사 결과는 없다. 기동/metadata 변경·volume 갱신/원본 덮어쓰기·전체 회귀/scan은 하지 않는다. 아래 백업 미완료/실패 문구는 각 이전 시점 이력이다.

## 현재 원본 백업 중단·안내 함수 수정 — 2026-10-21

사용자 결과는 `BACKUP_DIR=/var/backups/fds-preupgrade-uDX706BL` 뒤 `VOLUME_NAME_MISMATCH=postgres`다. 원인은 안내한 Bash 함수의 변수 범위 오류다. `fdsSaveVolume`의 local `fdsService`가 `fdsCheckStopped`의 같은 이름 비local 반복변수에 의해 kafka로 바뀌어 PostgreSQL 목적지를 Kafka 컨테이너에서 조회했다. 실제 volume 변경/불일치가 확인된 것은 아니다. 설정/식별 파일 작성 단계 뒤 첫 volume archive 작성 전에 멈췄으며 원본 권한/데이터/서비스는 변경하지 않았다. 새 snapshot 전체 완료/무결성은 미확인이다.

수정은 중지 검사 함수의 반복변수를 별도 local `fdsCheckService`로 분리하고 실패를 명시 전파하는 것이다. 로컬의 Docker/파일 비접근 Bash 예제에서 수정 전 kafka/수정 후 postgres를 확인했다. 다음은 위 private snapshot의 기존 파일 mode/소유권과 미작성 출력 경로를 검사하고 volume 백업부터 이어가는 일이다. 기존 파일을 덮거나 기존 명령 전체를 재실행하지 않는다. 원격 수정 재개 결과는 아직 없다. 아래 새 백업 경로 미생성/대기 문구는 이전 시점 이력이다.

## 원본 연결 확인 완료·현재 원본 백업 대기 — 2026-10-21

사용자가 **“원래 배포 버전 적용하자”**고 명시적으로 요청했다. 이에 검증한 새 앱/인프라를 원본 `fds-demo`에 적용하는 작업을 진행한다. 기존 원본 데이터·설정·이미지와 백업을 보존하며 검증 사본의14거래 데이터를 원본으로 복사하지 않는다. Kafka metadata/features 승격·재format, 실제Slack 전송·외부포트/IAM 확대·새AWS자원 생성은 승인 범위에 추가하지 않는다.

사용자 결과 `ORIGINAL_LAYOUT_COLLECTED`에서 원본5개 모두 exited·기존 이미지 ref/ID 기록 일치, Nginx/DB secret bind와 기존 PostgreSQL/Redis/Kafka named volume 및 Kafka 익명 volume3개 연결을 확인했다. 원본 root는755/root, Compose/Nginx/env는644/root이며 크기는 각각5214/1300/509bytes다. 비밀 본문은 출력하지 않았다. 정확한 mount 목록은 [인계 기록](CLAUDE_HANDOFF.md)에 남겼다.

다음은 중지된 현재 원본의6개 volume(기존 데이터4개와 Kafka 보조 설정/비밀2개) 및 명시한 설정파일8개·부모 directory metadata를 새 root700/파일600 백업에 보존하는 일이다. 아직 새 백업 경로/완료 결과는 없다. 원본 권한은 바꾸지 않고 UID/GID·volume 최상위 metadata를 보존한다. 현재 이미지 ref/ID와 보관 inventory 일치를 검사해 이미 확인한548MB 구버전 image archive를 참조하고 중복 저장하지 않는다. 이 백업은 교체 직전 경계이며 이후 쓰기를 포함하는 무손실 downgrade 보장이 아니다. 현재 원본 실제 데이터와 과거 백업의 동일성을 checksum7개만으로 증명하지 않으므로 이 백업 뒤 공개 구성 staging을 진행한다. app이미지는 환경값으로 별도 고정하고 격리 acceptance override를 원본에 사용하지 않는다. 원본 컨테이너 기동·설정 덮어쓰기·이미지 교체는 아직 실행하지 않았다. 최초 처리는 비활성 상태로 인수한 뒤 필요한 기능만 켜며 app은 실제HTTP로 확인한다. 아래 승인 대기 문구는 이전 시점의 이력이다.

## 복귀 파일 확인 완료·원본 적용 선택 대기 — 2026-10-21

사용자 결과 `ROLLBACK_BACKUP_CHECKS_COLLECTED`에서 고정 보관 파일 7개 모두 checksum OK·mode 600/owner 0:0을 확인했다. 안내 명령의 보관 디렉터리 두 곳 realpath·비링크·700/root 조건과 대상 일반파일·비링크 검사도 통과했다. 예상 파일명의64자리 hash만 골라 고정 경로를 대조했고 비밀 본문이나 archive 내용을 출력하지 않았다.

| 파일 | 실제 크기(bytes) |
| --- | ---: |
| postgres.tar | 74823680 |
| redis.tar | 10240 |
| kafka.tar | 3655680 |
| kafka-extra-data.tar | 10240 |
| private-config.tar.gz | 3206 |
| old-images.txt | 599 |
| old-images.tar | 548211712 |

데이터4개는 `/var/backups/fds-volumes-PHl2UdiL`, 설정/목록/이미지는 `/var/backups/fds-rollback-IkCTX2h5`에 있다. 이는 보관 manifest와 파일의 현재 일치/권한 확인이지 독립 서명·외부 비밀 보관·오늘 새 복원 실행의 증거는 아니다. 같은 자료의 기존7거래 스냅샷 선택 복원 근거와 새 후보14거래 쓰기의 무손실 downgrade를 구분한다. 다음은 **원본을 검증한 새 버전으로 교체할지, 격리 검증 상태로 보관할지 사용자 선택**이다. 아직 교체 승인은 없고 기동·새POST·추출/재load/재복원·전체테스트/scan·원본교체는 하지 않았다. 유지보수/고지·운영정책/단계복습·14단계완료 판단도 남는다. 아래 대기 문구는 이전 관측 이력이다.

## 작업 재개·컨테이너 20개 중지 확인 — 2026-10-21

사용자가 작업을 재개했고 EC2 ON·SSM 접속 가능을 확인했다. 후속 실제 `docker ps -a`에서 **새 후보 qcnwbng3 5개(16시간 전), 기존 hcjepyoh/kk6pl8oa 각5개(5일 전), 원본 fds-demo 5개(2주 전) 모두 Exited**임을 확인했다. 앱/Kafka는143, 나머지는0이며 표시된 새 후보 태그5개도 전일과 일치한다. 전일 저장소3개 중지 미확인 상태는 오늘 출력으로 갱신하지만 과거 EC2 Stop 완료·native ID·volume/backup 무결성을 이 출력으로 추정하지 않는다.

다음은 `/var/backups/fds-volumes-PHl2UdiL`의 데이터4개와 `/var/backups/fds-rollback-IkCTX2h5`의 설정/이미지목록/구버전이미지, 총7개 고정 파일의 보관 checksum·권한을 읽기 전용으로 확인하는 일이다. 아직 checksum 결과는 없다. manifest의 다른 경로를 따라가지 않고 예상 파일명/64자리 hash만 골라 대조하며 비밀 본문은 출력하지 않는다. 동일 자료의 이전 7거래 스냅샷 복원 근거 재사용과 새 후보14거래 쓰기의 무손실 downgrade를 구분한다. 기동·새 POST·재복원/재load·전체 테스트/scan·원본 교체는 하지 않고, 원본 적용 여부의 별도 선택과 운영 정책/복습을 이어간다. 기존 미커밋 문서5개는 보존했고 커밋/푸시하지 않았다. 아래 종료 문구는 전일 이력이다.

## 오늘 작업 종료 — 2026-10-20

사용자가 오늘은 여기까지 진행하겠다고 해 추가 작업을 중단했다. 새 후보의 대표 기능·정상 재시작 인수까지 완료됐으며 실제 원본 교체는 선택/승인 전이다. 다음 재개 시 EC2/SSM과 새 후보 및 원본/기존 사본의 실제 상태를 먼저 확인하고 복귀 자료의 재사용 범위·원본 적용 여부를 결정한다. 운영 정책·단계 복습과 14단계 종료 판단도 남는다. 마지막 사용자 관측에서 새 후보는 실행 중이었으며, 컨테이너 stop/EC2 Stop 완료 결과는 아직 받지 않았다. 안내만으로 중지됐다고 기록하지 않는다. 오늘 추가 테스트·배포·커밋/푸시는 하지 않았다.

## 새 후보 재시작·선택 데이터 보존 확인 완료 — 2026-10-20

사용자 재개 결과(UTC **13:14:31**)에서 새 Nginx 시작, 익명 health 및 인증 readiness/info 모두 HTTP200·health/readiness UP을 확인했다. Redis 중지 전/후 **count7·started1792500333149**가 같고, DB **잔액977000/23000·거래14·Alert3**, 거래14의 UUID 끝번호8·이체/FDS COMPLETED도 유지됐다. Kafka source end18/0/0·DLT1/0/0, settlement partition0 committed/end **18/18·lag0**, finalized **metadata.version=3.9-IV0/kraft.version=0**(epoch54057)이 일치했다. Consumer ID는 재시작으로 바뀌었지만 committed offset은 유지됐다. info는 Consumer RUNNING·FDS 집계/복구true·복구스캔COMPLETED(lastScanCompletedAt=13:14:22.413044550Z), FDS PENDING0/알림 PENDING3·알림/dispatchfalse다.

앱은 Docker healthcheck가 없으므로 **running 및 실제 HTTP 준비 상태**로 판정했다. 아래 잘못된 대기 명령 뒤 전체 재시작을 반복하지 않고 Nginx 시작부터 이어 확인했으며 코드/healthcheck/이미지/설정·새 POST는 추가하지 않았다. 새 후보의 대표 기능과 정상 컨테이너 재시작의 선택 인수는 완료다. 강제 전원 유실·호스트 재부팅·모든 데이터/장애·무중단/HA나 원본 교체 완료를 뜻하지 않는다.

남은 것은 교체 전 복귀 자료/이전 복원 근거의 재사용 범위 최종 확인, **실제 원본 교체 여부의 별도 결정**, 유지보수/고지·최소 운영 보관/비용 정책 및 단계 복습이다. 새 후보가 기록한 데이터에 구버전 태그만 붙이는 downgrade는 하지 않는다. 기존 backup/config/image의 동일성이 확인된 과거 복원 근거만 조건부 재사용하고 원본 교체를 자동 승인으로 해석하지 않는다. 로컬833개/CI/scan을 문서 갱신 때문에 반복하지 않았으며 14단계 완료·커밋/푸시도 아직 아니다.

### 이전 대기 조건 오류와 수정 경위

사용자 실제 결과에서 Redis 중지 전 count=7/started=1792500333149, 새 후보 5개 정상 stop 응답과 저장소 3개 재시작 후 각각 Healthy를 확인했다. 앱은 시작됐지만 안내의 대기가 **`HEALTH_TIMEOUT ...app-1 running NONE`**으로 끝났다. `set -e` 때문에 다음 Nginx 시작과 Redis/DB/Kafka/HTTP 재조회는 실행되지 않았다. 재시작 보존 인수 전체를 통과로 기록하지 않는다.

로컬 Dockerfile과 배포 Compose의 app에는 Docker healthcheck가 없고 Nginx/저장소에만 있다. `NONE`은 healthcheck 부재이며 앱 장애 판정이 아니다. 모든 서비스에 Docker Healthy를 요구한 에이전트 안내가 잘못됐다. 과거 Compose 진행 화면의 앱 Healthy 표시도 앱에 Docker healthcheck가 있다는 근거로 쓰지 않는다. 앱 실제 준비 상태는 아직 이번 재시작 뒤 HTTP로 확인하지 않았다.

다음은 전체 stop/start를 반복하지 않고 앱 running을 확인한 뒤 **현재 새 Nginx만 시작**해 익명 health와 인증 readiness/info를 확인하는 일이다. 이어 중지 전 Redis7/started와 실제 이후 값, DB14/Alert3/잔액977000·23000, Kafka source18/DLT1/group18 및 finalized metadata3.9-IV0/kraft0을 비교한다. 아직 이 후속 결과는 없다. 코드/healthcheck 추가·이미지 재빌드·Compose 재생성·새 POST·원본 기동은 하지 않는다. 이하 기록은 이전 관측 이력이다.

## 새 후보 정상 이체·FDS 완료 확인 — 2026-10-20

사용자 결과(UTC **13:00:21**)에서 끝번호8의 POST202/조회200, 실제 거래 **14**의 이체/FDS **COMPLETED**·failureCode=null·시도1·nextRetryAt=null·alertCount=0·messageFailure=null을 확인했다. SQL은 거래총14·Alert총3·잔액 **977000.00/23000.00**, 해당 requestId 한 행의 양쪽 COMPLETED다. settlement partition0 committed/end **18/18·lag0**, 다른 partition end0이다. info는 Consumer RUNNING·FDS 집계/복구true·복구스캔COMPLETED(lastScanCompletedAt=13:00:01.952309159Z), FDS PENDING0/알림 PENDING3·알림/dispatchfalse다. 사전 명령의 동일 Redis started/610초 경과 검사를 통과한 새 거래이며 이전 이력부족FAILED 거래를 재평가한 결과는 아니다. 시간/TTL/규칙을 바꾸지 않았다.

새 Boot4/Kafka 후보에서 선택한 정상/중복 이체·빈도 경고·이력 준비 뒤 FDS 완료·잔액부족/DLT 경로가 통과했다. 다음은 **새 프로젝트5개만 정상 stop/start**하고 DB·Redis 관측값·Kafka offset/metadata와 처리 설정 보존을 확인하는 일이다. Redis ZCARD/started는 중지 직전과 재기동 직후를 함께 수집한다. 기존 컨테이너를 사용해 stdin override의 활성화 설정을 유지하고 기본Compose 앱재생성/pull은 하지 않는다. 아직 이 재기동 결과는 없다. 원본/과거 사본15개는 계속 중지·보존하며 실제교체/복귀판단·운영정책/최종복습·14단계완료는 남는다. 문서만 갱신해 로컬 전체테스트/build/scan을 반복하지 않는다. 이하 기록은 이전 관측 이력이다.

## 잔액 부족/DLT 확인 완료·다음은 FDS 관측 완료 — 2026-10-20

UTC **12:54:39** 사용자 결과로 끝번호7·1000000.00 단일 POST202 뒤 조회200·transferId=null·UNKNOWN·MESSAGE/INSUFFICIENT_BALANCE를 확인했다. 거래13·Alert3·잔액978000/22000 불변, 실패요청 거래0이다. 같은 settlement/transfer-command/partition0/offset16에 FINAL_FAILURE/FAILED와 DLT_PUBLISHED/SENT 감사가 시도1로 기록됐다. source end16→17, DLT partition0 end0→1·나머지0, group committed/end **17/17·lag0**과 Redis started1792500333149 유지를 확인했다. 단일 업무 실패 경로의 선택 인수이며 모든 장애 복구나 exactly-once 보장이 아니다.

다음은 끝번호8의 정상1000.00 새 요청으로 FDS 완료를 확인하는 일이다. 아직 발행 결과는 없다. 현재 Redis started가 그대로인지 확인하고 **started+610초 / UTC12:55:43.149** 이후에만 발행한다. WAIT_SECONDS만 출력되면 아직 발행하지 않은 것이므로 기다렸다 재실행할 수 있지만202 이후 전체 재실행은 하지 않는다. 기대 거래14·잔액977000/23000·신규경고0/총3이며 실제 GET/SQL로 판정한다. rollback으로 sequence가 소비될 수 있어 다음 성공 거래ID를14로 고정하지 않는다. 원본/metadata/Slack은 변경하지 않고 14단계 완료도 아직 아니다. 이하의 대기 문구는 각 이전 관측 시점의 이력이며 이 결과를 우선한다.

## 새 후보 빈도 탐지 인수 통과 — 2026-10-20

사용자 SSM 결과(UTC **12:49:56**)에서 requestId `fd500014-0020-4000-8000-000000000002`~`000006`의 POST 5개 모두 202, settlement partition 0 committed/end **16/16·lag 0**을 확인했다. 새 사본 `fds-acceptance-qcnwbng3`의 DB는 거래 13건·잔액 **978000.00/22000.00**이며 거래 9~13 모두 이체 COMPLETED/FDS FAILED다. 마지막 거래 13은 FDS_INSUFFICIENT_HISTORY·시도 1·retry 없음·alertCount 1이다.

HIGH_FREQUENCY 경고가 거래 12/13에 각각 추가돼 총 Alert는 **3건(기존 1+신규 2)**이다. JSONB evidence는 PT5M·threshold 5·observedValue 5/6·MATCHED·WARMING_UP이며 첫 거래도 5분 창에 포함됐다. 경고의 notification_status=PENDING은 알림 비활성과 일치한다. Redis started **1792500333149 / UTC12:45:33.149**는 유지됐고 info에서 Consumer RUNNING·집계/복구 true·복구 스캔 COMPLETED(lastScanCompletedAt=12:49:31.886059169Z), FDS PENDING 0/알림 PENDING 3을 확인했다. 부분 규칙 MATCHED와 전체 관측 이력 부족 FAILED는 모순이 아니다.

다음은 실제 10분 관측을 기다리는 동안 requestId 끝번호 **7**, 금액 **1000000.00**의 잔액 부족 업무 실패를 한 번만 발행해 DLT·감사·commit과 잔액 불변을 확인하는 일이다. 기대 source end/commit 17, DLT partition 0 end 1, 거래 13·Alert 3·잔액 978000/22000 불변이며 아직 실행 결과는 없다. 이후 끝번호 **8**의 정상 새 요청으로 FDS 완료를 확인한다. 최대 관측 창의 경과 기준은 UTC12:55:33.149이며 현재 Redis started를 다시 조회하고 시각/TTL을 바꾸지 않는다. 실패 rollback의 sequence 소비 가능성 때문에 다음 성공 거래 ID를 14로 고정하지 않는다. 원본 교체·metadata 승격·실제 Slack·14단계 종료는 여전히 미완료다. 아래 기록은 각 이전 관측 시점의 이력이며 이 결과가 우선한다.

## Clean 전달 후보·출처 연결·원격 CI 완료 — 2026-10-20

이관 코드와 당시 결과를 **`c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`로 커밋·푸시**하고 원격 main 일치를 확인했다. [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)는 전체 `build` 및 `Build and scan image` 작업 모두 success다. 10월 19일 로컬 최종 XML 833개와 이 원격 실행은 별도 근거이며 로컬에서 같은 전체 테스트를 다시 돌리지 않았다.

코드 커밋의 공개 입력 132개를 `git archive`로 추출해 실제 SHA 라벨 앱을 새로 빌드했다. archive SHA-256은 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`이며 독립 재생성과 바이트가 같다. 이전 테스트 입력과 차이는 7개 파일의 CRLF→LF뿐으로 내용 변경은 없다. `bootJar`는 1분 10초 성공, UID/read-only/소스·비밀 부재의 오프라인 확인도 통과했다. dirty 재태그나 CI와 같은 image bytes를 주장하지 않는다.

새 clean 앱의 high gate는 통과했으나 자동 갱신 DB built가 **`2026-10-19T06:39:15Z`**여서 어제 인프라 보고서와 결합한 guard는 올바르게 exit 1이었다. 혼합 DB 결과를 덮지 않고 인프라 4개만 같은 DB로 재검사했다. 최종 **5개 모두 C/H 0/0, 오류/차단 0·동일 DB true·exit 0**을 `fresh-five-summary.json`과 실제 archive/config/내장 report config/보고서 SHA로 대조했다. 앱/정책/기존 태그를 다시 바꾸거나 gate/ignore/VEX를 완화하지 않았다. 하위 등급 경고는 남는다.

새 전달 묶음은 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`, **599,356,233 bytes / 571.6 MiB**, SHA-256 **`097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`**다. payload checksum 22개·압축 archive member 23개를 확인했다. 실제 묶음 구성 6개와 deployment source commit **`b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`**의 바이트 일치도 검증했다. receipt SHA-256은 `0c009332d74eff6f8103334cee639b59f20436183d851730ec381d114dbd792f`다. 앱 소스 c382011과 배포 metadata b9fe7dd를 구분하며 서명된 build provenance나 원격 인수는 아니다.

묶음·checksum·두 source tar·receipt·build 로그/metadata는 D 증거 루트의 **`delivery-20261020`**에도 복사하고 모든 SHA를 대조했다. 이전 증거/묶음·원격 파일·비밀은 보존한다. b9fe7dd는 보고서 hash와 receipt의 일반 설명문만 바꾼 metadata 후속이어서 `[skip ci]`로 같은 앱 CI를 중복 실행하지 않았다. 최종 문서 9개의 상대 파일 링크 339개/누락 0과 `git diff --check`를 통과했고 앱·테스트·CI 입력이 검증한 c382011과 변함없음도 확인했다. 문서 후속도 `[skip ci]`로 정리하며 코드 CI/gate는 그대로 유지한다.

사용자 SSM의 `sudo docker ps -a --format 'table {{.Names}}\t{{.Image}}\t{{.Status}}'` 결과로 **원본 fds-demo 5개, 기존 후보 fds-acceptance-kk6pl8oa 5개, 복귀 사본 fds-acceptance-hcjepyoh 5개 모두 Exited**임을 확인했다. app/Kafka는 exit 143, Nginx/PostgreSQL/Redis는 exit 0이다. 이 출력은 중지 상태와 기존 이미지 참조만 증명하며 volume/백업 무결성이나 새 후보 적용을 증명하지 않는다. 조회 결과를 문서 3개에 기록하고 diff 검사만 수행했으며 테스트/컨테이너 기동은 추가하지 않았다.

사용자 S3 화면에서 `fds-demo-artifacts-0/deployments/20261020-c382011-482502ff/`에 새 묶음(표시 571.6 MB)과 `.sha256`(98 B) 두 객체가 올라온 것을 확인했다. 이는 경로·목록·표시 크기 확인이며 객체 내용의 원격 무결성 검증은 아니다. 사용자는 묶음의 미리 서명된 URL을 복사했다고 답했다. URL/자격 증명은 받거나 문서에 저장하지 않는다.

사용자 SSM 결과로 **`/opt/fds-candidate-hfWWRgmF/fds-candidate-deployment.tar.gz`의 신뢰한 SHA-256 OK, 599,356,233 bytes·mode 600, `CANDIDATE_DOWNLOAD_OK`**를 확인했다. 기존 후보 폴더/파일을 덮지 않은 새 경로다. 압축 내부 구조도 로컬의 동일 SHA archive에서 정규 파일 23개·기대 경로만 확인했다.

압축 결과 예시를 명령으로 입력해 발생한 `CANDIDATE_EXTRACT_OK: not found`는 압축 성공/실패의 근거로 삼지 않았다. 읽기 전용 조회로 실제 **`/opt/fds-candidate-hfWWRgmF/payload-IQLG6eqX`** 폴더를 확인한 뒤 다시 압축을 풀지 않고 내부 검증만 수행했다. 사용자 출력에서 **checksum 22개 모두 OK / FILES=23**을 확인했다.

사용자 SSM 출력에서 **새 후보 이미지 5개 모두 Linux/amd64 native ID 일치와 `CANDIDATE_IMAGES_READY`**를 확인했다. 앱·Nginx·PostgreSQL·Kafka는 새로 load됐고 Redis는 이미 같은 ID라 재사용했다. 마지막 표식은 앱 revision `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` 대조까지 통과한 결과다. Desktop index/config digest와 구분한 실제 EC2 native ID는 다음과 같다.

| 이미지 | EC2 native ID (sha256) |
| --- | --- |
| 앱 c382011 | `51f1b3042ced1613098273e3b80b5cc282e14442f229520cf13049ea80756351` |
| Nginx 20261015-openssl | `60f11589f1dc6237d74dcb46b808ca7ae705117216c511ed74deafd9dd3d1f24` |
| PostgreSQL 20261015-openssl | `7414957a4b2a953fb18a050d12a412da809609af26cf15dcc3e3108371d7f6d9` |
| Redis 20261005-zlib | `183e8bb24de63e357462ee61e1e298a30dc8274c08f6920002011f2344711f65` |
| Kafka 20261019-lz4-a94221d0 | `9a16498c0aeb3e1604b7f4e6af1282985467372f032d6f34b438a67aeb61d8e9` |

후속 사용자 SSM 출력에서 **`BACKUP_PREFLIGHT_OK`**를 확인했다. 세 기존 프로젝트의 15개 컨테이너는 모두 exited이며 데이터 archive 4개, 설정 archive·이미지 inventory 2개 checksum이 OK다. 도구의 격리 override SHA-256 `602b27dc48fe8274040c329c911515b094cf775b504a928320432f9da5724679`도 일치했다. 명령의 세 보관 디렉터리 realpath/700/root 소유 검사와 Python 3 존재·1GiB 이상 여유 검사를 통과했고, `/dev/root`는 29G 중 9.4G 사용/19G 여유/34%다. 실제 구버전 image archive의 재검사·새 저장소 기동을 수행한 결과는 아니다.

사용자 SSM 출력에서 새 root 전용 **`/opt/fds-acceptance-qCnwbng3` / 프로젝트 `fds-acceptance-qcnwbng3`**와 `ISOLATED_COPY_PREPARED`를 확인했다. `postgres`/`redis`/`kafka`/`kafka-extra-data` 네 사본의 RESTORED_FILES와 부모 700/root:root가 일치한다. 안내 명령은 이 새 사본에만 백업을 복원하고 공개 Compose/Nginx/격리 override를 최신 검증 파일로 맞췄다. 실제 env·secrets/credentials는 복원 사본을 유지하며 저장소 UID/권한은 archive대로 보존한다. 기존 후보/복귀/원본 데이터는 재사용하거나 덮지 않았다. 백업 시점의 기대 DB 기준값은 잔액 984000.00/16000.00·거래 7건·Alert 1건이며, 과거 후보의 시험 거래 14건과 구분한다. 이번 출력은 파일 준비 결과일 뿐 실제 DB/Redis/Kafka 기동이나 기준값 조회 결과가 아니다.

후속 사용자 출력 **`ISOLATION_CONFIG_OK`**를 확인했다. 새 사본의 Compose resolved JSON을 메모리에서 검사해 최신 이미지 5개/플랫폼, 새 경로만 사용하는 bind/secret, named volume 없음, loopback 19080 하나, 별도 기본 network, pull/restart 금지와 처리 7개 false가 일치했다. 구버전 전용 helper는 호출하지 않았고 실제 env/secret/전체 JSON도 출력하지 않았다. 설정 검사 통과는 저장소나 앱을 시작한 결과가 아니다.

사용자 실행 결과로 새 프로젝트 network 생성과 저장소 3개 기동 시도를 확인했으나 **Kafka가 약 3.7초 표시 시점에 exit 1로 종료해 `up --wait`가 실패**했다. PostgreSQL/Redis는 마지막 출력에서 Waiting이며 Healthy를 확인한 결과는 아니다. `CANDIDATE_STORES_READY` 이후의 Kafka feature·DB 기준값·Redis AOF·Topic/offset 조회는 실행되지 않았다. 앱/Nginx나 처리 기능은 기동하지 않았다. exit 1만으로 권한·데이터·의존성 중 원인을 단정하지 않는다.

후속 사용자 Kafka 로그는 실행 UID/GID 1000:1000과 **`AccessDeniedException: /tmp/kraft-combined-logs/meta.properties`**, 이어 `No available log directories to format`을 보여준다. 시작 과정의 기존 metadata 읽기 접근 거부는 확인됐지만 어느 경로 구성요소의 UID/mode가 원인인지는 아직 조회하지 않았다. 파일 손상·버전 비호환·재format 성공으로 해석하지 않으며 `storage format`이나 metadata 재작성으로 해결하지 않는다. 사용자가 보낸 출력에는 이전 안내의 실제 stop/종료 상태 결과가 없어 정지 완료도 아직 확정하지 않는다.

후속 출력에서 `docker stop`이 새 PostgreSQL·Redis·Kafka 컨테이너 이름 3개를 반환해 정지 요청의 성공 응답을 확인했다. `--time` deprecation 경고는 `--timeout` 사용 안내이며 이번 Kafka 접근 거부의 원인이 아니다. 다만 사용자가 보낸 내용에는 `stat` 명령문만 있고 실제 mode/UID/GID 행은 없다. 추정으로 chmod/chown하지 않으며 권한 조회를 한 줄짜리 명령으로 다시 안내한다.

사용자 stat 출력으로 **`data/kafka`와 `data/kafka-extra-data`가 700/0:0, `data/kafka/meta.properties`가 644/1000:1000**임을 확인했다. Kafka UID 1000이 bind 루트 디렉터리를 통과하지 못하는 직접 원인이다. metadata 파일 자체는 해당 UID가 읽을 수 있다. 앞선 사본 준비 명령은 파일 존재/PG_VERSION과 최상위 root 전용 경로만 확인해, 복원 후 Kafka bind 루트의 실제 소유권 대조를 놓쳤다. archive 복원 옵션을 지정했다는 이유만으로 디렉터리 권한까지 보존됐다고 보장하지 않으며 앞선 권한 보존 표현은 이 실제 결과로 정정한다.

사용자는 이번 오류까지만 확인하고 오늘 마무리하겠다고 했다. **다음은 정지한 새 사본의 위 두 디렉터리만 비재귀 chown으로 1000:1000에 맞추고 stat으로 확인하는 일**이다. mode 700이면 소유자가 UID 1000인 Kafka에 필요한 접근권이 있으므로 chmod로 더 열지 않는다. meta.properties/하위 파일·원본/기존 사본·백업은 변경하지 않는다. 보완 실행 결과는 아직 대기이며 재기동과 실제 데이터/metadata 확인은 다음 작업으로 남긴다. 재귀 chown/chmod·재빌드·추가 테스트·앱 기동으로 확대하지 않는다. 원본 교체·metadata 승격·실제 Slack 전송·새 cloud 리소스 생성도 하지 않았다. 14단계는 미완료이며 [격리 실행 주의](DEPLOYMENT_ACCEPTANCE.md), [상세 상태](STAGE_14_STATUS.md)를 따른다. 문서와 안내만 갱신하며 추가 로컬 앱 테스트·build/scan·커밋/푸시는 하지 않았다.

문서 확인은 변경 3개 파일의 상대 링크 198개/누락 0과 `git diff --check` 통과다. 새 사본 준비 안내의 Bash 본문은 `bash -n`을 통과했다. 최초 제한 환경에서 Git Bash 시작이 거절됐으나 승인된 읽기 전용 구문 검사로 재확인했으며 복원 본문/Docker/원격 작업을 실행하지 않았다. 이어 새 resolved-config 안내의 Python 본문도 로컬 `compile`로 구문 확인만 통과했다. 실제 원격 설정 검사는 위 사용자 성공 출력으로 확인했고 JSON·stderr/실제 env/비밀은 출력하지 않았다. 다음 저장소 기동·기준값 안내도 승인된 `bash -n` 구문 검사만 통과했으며 실제 실행 결과는 대기다. 사본/설정 결과를 반영한 문서 작업이므로 앱 테스트·이미지 build/scan은 다시 실행하지 않았다.

사용자가 이후 "못한 거 마저 하자"고 재개를 요청했다. 앞선 오늘 종료 범위는 이후 진행 제한으로 적용하지 않는다. 후속 실제 stat에서 **두 Kafka 디렉터리 모두 700/1000:1000, meta.properties는 그대로 644/1000:1000**임을 확인해 소유권 보완은 완료됐다. chmod나 하위 파일/metadata 변경은 하지 않았다. 이는 디렉터리 접근 조건 보완이며 broker/데이터 호환성 인수 완료는 아니다.

사용자 후속 출력에서 새 프로젝트의 **PostgreSQL·Redis·Kafka 모두 running/healthy와 `CANDIDATE_STORES_READY`**를 확인했다. 소유권 보완 뒤 이미 생성된 컨테이너 3개만 다시 시작했으며 새 파일/이미지 준비·pull/recreate는 하지 않았다. 이 결과는 저장소 기동/health 인수이고 DB 내용·Kafka feature/offset·앱 호환성까지 확인한 것은 아니다.

사용자 읽기 전용 기준값 출력(UTC **2026-10-20 12:17:32**, `CANDIDATE_BASELINE_COLLECTED`)에서 다음 실제 값이 백업 기준과 일치했다. 붙여넣기 명령의 연속 프롬프트 `>`와 실제 SQL/CLI 결과를 구분했으며 오류 없이 COMMIT/마지막 수집 표식까지 확인했다.

| 대상 | 실제 결과 |
| --- | --- |
| PostgreSQL | 계좌 2개, 잔액 984000.00/16000.00, 거래 7건, Alert 1건, Flyway V1~V6 모두 success=t |
| Redis | loading=0, AOF=1, 마지막 rewrite/write status 모두 ok |
| Kafka finalized | metadata.version=3.9-IV0, kraft.version=0, epoch=47119, 나머지 출력 feature도 모두 0 |
| Topic | 기존 두 TopicId 유지, 각각 partition 3/RF 1/leader·ISR 1, source 7일/DLT 14일·partition당 268435456 bytes |
| earliest/latest | 두 조회 모두 source 9/0/0, DLT 0/0/0 |

source TopicId는 `ue79pGQhQ3m3QmK736xo8Q`, DLT는 `yBi_SAihQ9usbx6IOmPyXQ`다. source partition 0의 log 범위가 [9,9)로 현재 보존 레코드는 없으며 과거 메시지 영구 보존이나 committed offset 유지로 표현하지 않는다. Consumer group은 이번에 조회/리셋하지 않았다. 저장소 기동과 선택한 기존 데이터/metadata 호환성은 확인했지만 앱 처리 인수는 아직이다.

사용자 결과 **`CANDIDATE_WEB_READY`**에서 새 앱/Nginx 기동과 익명 health·READER 인증 readiness/info·계좌 1/2·백업 거래 7 GET을 모두 HTTP 200으로 확인했다. health/readiness UP, 잔액 984000.00/16000.00과 거래 7의 이체/FDS COMPLETED·실패 코드 없음·시도 1·경고 0이 일치한다. info attemptedAt은 UTC **2026-10-20T12:23:50.252980032Z**다. Consumer DISABLED, FDS 집계/복구 false·복구 DISABLED, 알림/dispatch false·worker DISABLED·destination NOT_CHECKED이며 FDS PENDING 0/알림 PENDING 1이다. 이는 비활성 기동/선택 인증 조회 통과이며 실제 신규 이체/FDS 처리·복구 스캔·Slack 발송 성공을 뜻하지 않는다.

사용자 후속 결과 **`PROCESSING_CONFIG_OK` / `PROCESSING_STATE_COLLECTED`**에서 새 사본의 앱/Nginx Healthy, readiness UP·info 모두 HTTP200을 확인했다. info UTC **2026-10-20T12:36:06.413469562Z**는 Consumer RUNNING, FDS 집계/복구 true, recoveryState NEVER_RUN, 알림/dispatch false·worker DISABLED·destination NOT_CHECKED이며 FDS PENDING0/알림 PENDING1이다. stdin 마지막 Compose override로 처리 3개 true/수동·알림 4개 false를 검사했고 기본 env/격리 파일·저장소/원본/이전 사본은 변경하지 않았다. NEVER_RUN은 첫 복구 스캔을 아직 관측하지 못한 상태이며 장애나 스캔 완료로 단정하지 않는다. 기존 컨테이너 stop/start는 설정을 유지하지만 stdin override 없이 기본 Compose로 앱을 재생성하면 false로 돌아갈 수 있다.

신규 requestId `fd500014-0020-4000-8000-000000000001`로 계좌 1→2에 동일 1000.00을 두 번 보낸 사용자 결과를 확인했다. 두 POST 모두 202, settlement source partition 0 committed/end **11/11·lag 0**, DB 거래 총 8건·id>7 조회는 해당 requestId의 거래 8 한 건이며 잔액 **983000.00/17000.00**이다. 선택한 중복 메시지에서 거래 생성/잔액 변경이 한 번뿐임을 확인했으며 exactly-once 전체 보장이나 만료된 과거 메시지 재소비 성공으로 확대하지 않는다. Alert 총 1건은 유지됐고 거래 8은 이체 COMPLETED/FDS FAILED·`FDS_INSUFFICIENT_HISTORY`·시도 1·nextRetryAt=null·alertCount=0·messageFailure=null이다. 신규 관측 이력 부족과 이체 실패를 구분한다. 출력 마지막 표식은 `DUPLICATE_RESULTS_COLLECTE`로 잘렸지만 앞선 실제 HTTP/SQL/group 결과를 판정 근거로 삼았다.

Redis started는 **1792500333149 / UTC2026-10-20T12:45:33.149Z**다. info UTC12:45:35.628927544Z에서 Consumer RUNNING·FDS 집계/복구 true와 복구 스캔 **COMPLETED**(lastScanCompletedAt=12:45:31.868453256Z)를 확인했다. FDS PENDING0/알림 PENDING1, 알림/dispatch false·worker DISABLED·destination NOT_CHECKED다. 스캔 완료는 이력 부족 FAILED 거래의 복구 성공을 뜻하지 않는다.

다음은 같은 새 사본에 서로 다른 requestId 끝번호2~6의1000.00 요청5개를 발행해 대표 HIGH_FREQUENCY evidence를 확인하는 일이다. 아직 이5건의 결과는 없다. 기대 거래총13건·잔액978000/22000이며5분 창 안의 첫 거래 포함 여부에 따라 observedValue와 Alert총수는 달라질 수 있어 고정하지 않는다. 최대10분 실제 관측은 위 started부터 계산하되 현재 Redis 키를 다시 확인하며 시각/TTL/임계값을 바꾸지 않는다. 소비 Timer는 ACK 앞에서 기록돼 Kafka commit 증명으로 대체하지 않는다. POST 자동 재시도/오류 후 전체 발행 재실행은 하지 않고 토큰은 파일→메모리→curl stdin 헤더로만 전달한다. 원본 교체·실제 Slack·metadata 승격·14단계 완료는 여전히 아니다.

문서 검증은 변경 4개 파일의 상대 링크 207개/누락 0과 `git diff --check` 통과다. 원격 소유권 보완·저장소 기동·기준값·비활성 웹/인증 조회 및 후속 처리 활성화는 위 사용자 실제 출력으로 확인했으며 에이전트가 직접 원격 실행한 것은 아니다. 활성화 안내의 Python compile/승인된 bash -n은 로컬 구문 확인이며 원격 인수 근거와 구분한다. 문서만 수정해 로컬 앱 테스트·build/scan은 다시 실행하지 않았다.

## 중단 후 최종 결과 보존·문서 정리 — 2026-10-20

10월 19일 종료된 검증 산출물을 다시 읽어 **보안 패치 후 테스트 90개 클래스·833개 / 실패·오류·건너뜀 0**을 확인했다. 본체 시간 합계는 389.815초이며 앞선 7분 45초 회차와 다른 결과다. 종료된 실행 세션의 콘솔/최종 명령 exit code를 다시 읽을 수 없어 최종 전체 build 시간이나 종료 code는 추정하지 않는다. 최종 XML/HTML 사본 93개/119개와 호스트 JAR을 D 증거 루트에 별도로 보존하고 전체 SHA 일치를 확인했다. 테스트한 JAR SHA-256은 `19de024bffe8c0816e530fd25b10a50d7e6306e681751f280f58e2fa0fb4b7c3`이다.

최종 앱 검사도 **exit 0 / Critical 0 / High 0**으로 끝났으며 `app-patch-final/combined-scan-summary.json`의 다섯 이미지 모두 PASS다. 동일 실제 DB·정책과 인프라 네 archive/report hash를 확인해 재사용했고 두 번째에 다섯 개를 다시 검사한 것은 아니다. 오류/차단 0, ignored match 0이며 Medium 이하 경고는 남는다. 소스/실제 이미지 config·archive/report의 독립 읽기 전용 재검토도 일치했다. [이관 결과](BOOT_4_MIGRATION.md), [검사 식별값과 한계](STAGE_14_IMAGE_SCAN.md)를 따른다.

오늘은 문서의 “실행 중” 상태를 정정하고 커밋/원격 상태를 정리한다. 문서 정리 때문에 전체 테스트를 재실행하지 않는다. `git fetch origin` 후 작업 시작 기준 HEAD와 origin/main은 모두 `e0fe5bd`로 ahead/behind 0/0이었다. 실제 비밀/env와 build 증거는 Git 제외이며 원격 반영 여부는 최종 `git status -sb`·`git log -1`·`git ls-remote`로 확인한다. 아직 새 전달 묶음·EC2 새 후보 인수나 14단계 완료로 표시하지 않는다. 사용자는 EC2가 켜져 있고 SSM 접속 가능하다고 답했으나 현재 원격 컨테이너 조회 결과는 대기다.

새 전달 준비를 위해 **로컬 후보 manifest/Compose만** 최신 검사 이미지로 연결했다. 인프라 네 archive/report를 `build/stage14-evidence/20261020-boot4-ready-4033726a`로 복사하고 원본/복사본 SHA를 대조했다. exporter fixture 14개·candidate fixture 8개와 읽기 전용 Docker preflight 4개 이미지 모두 통과했다. 최초 fixture 호출부는 PowerShell 스크립트 뒤 native `$LASTEXITCODE`를 잘못 검사해 실패로 표시했으나 fixture 본체는 통과했다. 호출부를 PowerShell 성공/예외 기준으로 정정해 22개 전부 확인했으며 프로젝트 스크립트를 불필요하게 수정하지 않았다. 기존 묶음과 EC2 파일은 그대로다. 후속 clean 앱 빌드/검사는 **실제 커밋과 연결된 새 전달 산출물**을 만들기 위한 것이며 같은 전체 회귀를 반복하는 작업은 아니다.

## Boot 4 최신 이미지 검사 후 최소 보안 패치 — 2026-10-19

첫 새 이미지 검사에서 앱은 **Critical 3 / High 5로 gate 실패(exit 2)**, Nginx·PostgreSQL·Redis·Kafka는 각각 Critical/High 0/0으로 통과했다. 검사 오류는 0이며 다섯 보고서의 DB는 동일한 `2026-10-18T06:27:17Z` 빌드다. 기존 high gate·빈 ignore·VEX 미사용 정책은 변경하지 않았다. 앱 매칭은 Tomcat 11.0.24의 공지 3개와 Jackson 3.1.5의 공지 5개이며, 실제 공격 성공을 관측한 결과로 해석하지 않는다. 최초 실패 보고서·이미지·소스 사본은 아래 증거 루트에 보존한다.

무료 수정판이 있으므로 예외 대신 **같은 계열 Tomcat 11.0.27 / Jackson 3.1.8 BOM**으로 보완했다. Boot 4.0.8·Java 21·Jackson 2.21.7 호환 bridge·업무 코드는 유지한다. Boot BOM이 수정본을 포함하면 임시 속성을 재검토한다. 당시 최종 전체 회귀와 앱 재검사를 시작했으며 종료 결과는 위 10월 20일 확인 기록을 따른다. 앞선 833개 성공을 수정 후 결과로 바꾸어 표시하지 않는다. EC2·기존 태그·배포 manifest는 변경하지 않았다.

## Boot 4 전체 회귀와 새 이미지 검사 — 2026-10-19

사용자가 다음 작업인 전체 통합 회귀와 새 이미지 보안 검사를 명시적으로 진행 요청했다. PC Docker 엔진을 켠 뒤 기존 build 315개 파일/3,264,355,020 bytes를 `D:\Project\realtime-transfer-fds-evidence\boot4-stage-end-20261019-preclean-51b5369b`에 복사하고 전체 SHA-256 일치를 확인했다. 실제 EC2/Slack/기존 운영 데이터는 변경하지 않는다.

`.\scripts\Invoke-LocalGradle.ps1 clean build --rerun-tasks --no-build-cache --console=plain`은 **BUILD SUCCESSFUL / 7분 45초, 9개 task 모두 실행**이다. JUnit XML 기준 **90개 클래스·833개 테스트 / 실패·오류·건너뜀 0**이며 본체 시간 합계는 312.731초다. 이전 단위 211개를 더하지 않는다. 기본 전체 회귀에는 PostgreSQL/Flyway/JSONB/제약·잠금, Kafka 처리/DLT·복구와 Redis/FDS가 포함되며 별도 opt-in stage12Load 부하 회차는 실행하지 않았다. Testcontainers의 기존 이미지와 새 Kafka 4.2.2 후보 런타임 인수는 구분한다.

새 증거 루트는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`다. 전체 JUnit/HTML을 보존했고 test-results 93개 파일 SHA-256이 일치했다. Docker build 입력 132개/339,050 bytes도 공개 파일만 별도 사본으로 SHA 대조했으며 `app-build-inputs.tar.gz` SHA-256은 `4bd95db2a58caaa9302b79afe488c5f1c1f0b1b3b66f07d1b7ee23af0895f9a6`이다. 이 사본으로 최초 Boot 4 앱과 LZ4 1.11.4 Kafka 후보를 빌드했고, 최초 앱 gate 실패 후 별도 패치 입력·새 앱 태그로 보완했다. 과거 태그·보고서와 배포 manifest는 덮어쓰지 않았다. 최신 종료 결과는 위 기록을 따르며 14단계 완료/교체 승인은 별도다.

## Boot 4 로컬 코드 이관·빠른 검증 — 2026-10-19

사용자가 무료 보안 유지보수와 포트폴리오의 선택·검증 근거를 남기는 Boot 4 이관에 동의했다. Boot 4.0.8 / Framework 7.0.9 / Gradle 8.14.6, Java 21 유지가 목표다. 기존 미커밋 변경과 이관 전 공개 소스/설정 사본을 D에 보존했다. [이관 기록](BOOT_4_MIGRATION.md)에 대안·범위·계약·실제 결과를 남긴다. 아래 10월 15일의 "Boot 4 미승인"은 당시 기록이며 이번 로컬 이관만 승인됐다. 예외/VEX·유료 지원·EC2 변경·커밋/푸시는 포함하지 않는다.

소스/테스트 이관과 D 경로 컴파일을 완료했다. 1회차 지정 21개 클래스 207개(1분 16초), 작은 경계 테스트 4개 보완 후 2회차 3개 클래스 60개(58초)를 통과했다. 모두 실패/오류/건너뜀 0이며 중복을 제외한 고유 testcase는 211개다. 267개나 전체 회귀 성공으로 표현하지 않는다. API/Kafka는 Jackson 3 JsonMapper와 새 serializer이며 Hibernate 7.2 JSONB/Flyway 라이브러리 호환에는 Jackson 2.21.7도 유지한다(Jackson 2 앱 Bean은 없음). 실제 mapper 왕복/선별 구성·입력 강제 변환 거부·금액 정밀도·원문 DLT/STOP 경계를 검증했다. 전체 통합/새 이미지 검사는 실행하지 않았고 819개는 Boot 3 당시 결과다. 14단계 완료/원본 교체 보류는 유지한다.

`compileJava`는 성공(2분 58초)했고 공식 Wrapper 생성+테스트 컴파일은 Gradle SUCCESSFUL(2분 4초) 뒤 배치 종료 255가 발생해 그 명령 전체를 성공으로 집계하지 않는다. 이후 새 Wrapper로 실행한 두 단위 회차의 컴파일/종료 code 0을 확인했다. 최초 제한 DNS 실패·실행 범위/재현 명령과 보존한 D 보고서/소스 사본은 [상세 기록](BOOT_4_MIGRATION.md)을 따른다. 기존 Grype 정책 checksum은 그대로며 테스트를 비활성화하거나 assertion을 완화하지 않았다.

최종 리뷰에서 새 Kafka serializer 테스트의 헤더 관측 시점을 역직렬화 전으로 고쳤다(역직렬화기가 헤더를 제거하므로 거짓 통과를 피함). 해당 명령 클래스 22개만 다시 실행해 성공했다(36초/본체 0.351초, 실패·오류·건너뜀 0). 고유 211개에 더해 세지 않는다. 오프라인 runtime 의존성 조회도 18초 성공으로 목표 계열과 실제 선택을 대조했다. 보고서는 별도 D 사본에 보존했으며 자세한 경로/checksum 범위는 이관 기록에 있다.

마지막 정적 검증은 `git diff --check`와 변경 Markdown 13개의 상대 파일 링크 398개/누락 0이다. 문서 보완을 이유로 전체 테스트·컨테이너 build·AWS 작업을 추가 실행하지 않았다.

최종 갱신: 2026-10-20

## 현재 단계

**15단계 완료(2026-12-18) — 로드맵 1~15단계를 모두 마쳤다. 브라우저 데모 UI([사용법](DEMO_UI.md))·포트폴리오 자료·[웹 수동 테스트](STAGE_15_MANUAL_TEST.md)·캐시 없는 전체 851개 회귀를 근거로 사용자가 완료로 판단했다. 화면 캡처는 [결과 문서](STAGE_15_MANUAL_TEST.md#화면-캡처)에 있고, 로컬 UI와 2026-12 변경은 EC2에 배포하지 않았다. 2026-12-18 AWS 계정이 정지돼 EC2 데모와 S3 백업에는 지금 접근할 수 없다. [15단계 복습](STAGE_15_REVIEW.md)을 따른다. 14단계는 개인 비공개 단일 EC2/SSM 합의 범위로 완료이며 원본 8거래/백업 7거래·초기 FDS 이력 부족·검증 한계를 유지한다. [운영 기준](STAGE_14_OPERATIONS.md), [면접 복습](STAGE_14_REVIEW.md), [인수인계](CLAUDE_HANDOFF.md)를 따른다.**

## Spring MVC 선별 구성 단위 테스트 6개 — 2026-10-15

사용자가 작은 검증 코드 추가를 승인해 [MvcSecuritySurfaceTest](../src/test/java/com/example/realtime/security/MvcSecuritySurfaceTest.java) 한 파일을 추가했다. 실제 Boot MVC/기본 오류/JSON/Validation/Security 자동 설정·Controller 3개·공통 예외/보안 설정과 mock 서비스 3개만 사용한다. MockServletContext/MockMvc이며 실제 서버·DB·브로커·Redis·Docker·prod/local 환경 비밀을 사용하지 않는다. [검증 내용·경계](SPRING_MVC_SECURITY_ASSESSMENT.md)를 따른다.

`.\scripts\Invoke-LocalGradle.ps1 test --tests 'com.example.realtime.security.MvcSecuritySurfaceTest' --console=plain`은 **BUILD SUCCESSFUL/40초**, JUnit XML **6개/실패·오류·건너뜀 0, 본체 4.3초**다. D 캐시/임시 경로를 사용했고 compileTestJava/test 2개 task 실행, 3개 up-to-date였다. 업무 매핑 4개의 DTO/JSON 응답·HTML/SSE Accept 거절·중첩 view/resolver의 XSLT 부재·정적 리소스 catch-all 구분·직접 error 접근 차단·모의 ERROR dispatch의 기본 HTML error view를 확인했다. 읽기 전용 코드 리뷰에서도 필수 수정 사항은 없었다.

선별한 실제 MVC 구성에서 두 취약 기능의 실행 경로가 없는 근거를 보강했지만 전체 운영 환경의 비영향/VEX 승인은 아니다. 실제 컨테이너 재dispatch·전체 앱 자동 구성·새 Controller/배포 설정은 미검증이다. 운영 코드/버전·ignore/VEX·CI·EC2는 변경하지 않았다. 전체 테스트·build/scan은 추가 실행하지 않았으며 기존 819개/29개를 이번 결과에 합산하지 않는다. 다음은 두 건의 제한적 예외를 별도 승인할지 또는 Boot 4 이관을 선택하는 일이다.

테스트 후 C 여유가 약 **0.13GiB**, D 여유 약 616.69GiB로 관측됐다. Gradle은 D 실행기를 사용했지만 C 추가 점유의 원인은 아직 조사하지 않았다. C 부족을 앱 테스트나 특정 도구 탓으로 확정하지 않는다. 큰 후속 build/scan은 시작하지 않았고 파일 삭제·Windows 설정 변경도 하지 않았다. 커밋/푸시하지 않았다.

JUnit XML과 테스트 소스 사본 2개는 `D:\Project\realtime-transfer-fds-evidence\stage14-mvc-20261015-818a3900`에 복사해 SHA-256 일치를 확인했다. 정적 확인은 `git diff --check`와 변경 Markdown 10개 상대 링크 300개/누락 0이다.

## Spring MVC 보안 영향 검토 — 2026-10-15

사용자의 1번 검토 요청으로 공식 CVE 두 공지·현재 Controller/오류 처리/보안 설정·Boot 3.5.16 자동 구성 소스와 직전 app.json을 대조했다. [상세 조건·근거·선택지](SPRING_MVC_SECURITY_ASSESSMENT.md)에 기록했다. 업무 Controller 3개는 JSON DTO 응답이고 XsltView 및 SSE view fragment 사용을 찾지 못해 조사한 업무 경로의 발현 조건은 불충족으로 판단한다. 다만 기본 HTML error view/정적 리소스·ViewResolver 자동 구성 가능성을 확인했으며 전체 런타임 비영향은 확정하지 않았다. 기존 security MVC slice를 전체 자동 구성 증명으로 재사용하지 않는다.

공식 6.2.20은 Enterprise 전용이고 공개 수정본은 7.0.9다. Boot 4 관리 조합 이관은 Gradle·Servlet/Tomcat·Jackson 등 연관 변경을 포함하므로 MVC 숫자 하나만 올리지 않는다. 추천하는 다음 최소 범위는 외부 DB/Docker 없는 MVC 자동 구성 단위 검증·영향 근거 보강이며 구현 승인은 아직 받지 않았다. 두 건에 한정한 예외는 그 이후 별도 승인 사항이다. 예외 없이 공개 수정본으로 해결하려면 Boot 4 이관을 별도 결정해야 한다.

이번에는 검토 문서만 갱신했다. 소스/버전·ignore/VEX·CI·EC2는 변경하지 않았고 새 테스트 작성/실행·build/scan도 하지 않았다. 원시 scan 실패와 14단계 완료 보류를 유지하며 커밋/푸시하지 않았다.

문서 확인은 `git diff --check`와 변경 Markdown 10개의 상대 파일 링크 294개/누락 0이다. 검토서에서 실제 조건 미사용과 런타임 전수 비영향/보안 예외 승인을 구분했다.

## Windows 로컬 Gradle 캐시·임시 경로 D 지정 — 2026-10-15

사용자가 D 사용 설정에 동의해 [전용 실행기](../scripts/Invoke-LocalGradle.ps1)를 추가했다. 기본 경로는 저장소 옆 `D:\Project\realtime-transfer-fds-cache\gradle`와 `tmp`다. 실행 중에만 GRADLE_USER_HOME/TEMP/TMP를 바꾸고 성공/실패 후 원복한다. 기존 JVM tmp override는 조용히 덮지 않고 거절하며 상대 StorageRoot도 거절한다. 다른 PC에서는 저장소가 놓인 드라이브의 옆 폴더를 사용하고 사용자 지정은 절대 로컬 경로만 허용한다.

C의 기존 `caches/modules-2`와 Wrapper 8.10.2 배포본만 D로 복사했다. daemon/lock·다른 Wrapper·사용자 gradle.properties/init script는 복사하지 않았고 원본을 삭제하지 않았다. 기존 대상 덮어쓰기·미러 삭제 옵션도 쓰지 않았다. 복사된 **2,799개 파일/796,336,575 bytes의 SHA-256이 모두 일치**했다. 이후 Gradle이 사용하는 D 캐시는 정상적으로 갱신될 수 있다.

빠른 확인은 PowerShell 구문, D 캐시의 `--version`(Gradle 8.10.2/JDK 21), 오프라인 init script+`help`였다. 실제 Gradle 프로세스의 gradleUserHomeDir와 JVM java.io.tmpdir가 각각 위 D 경로와 일치했고 **help BUILD SUCCESSFUL/9초**다. 의도한 잘못된 Gradle 옵션 실패 뒤에도 환경변수 3개/작업 디렉터리 원복, 상대 경로 거절, JVM tmp 충돌 거절을 확인했다. 첫 미설정 환경변수 원복 검증에서 null이 빈 문자열로 바뀌는 문제를 발견해 `[NullString]::Value`로 수정한 뒤 통과했다. 제한 환경의 JVM 로컬 연결은 실패해 승인된 환경에서 같은 오프라인 help만 재확인했다.

이전에 C 여유만으로 Docker 빌드를 보류한 판단은 저장 위치 확인 전의 제한적인 판단이었다. Docker 설정의 CustomWslDistroDir와 실제 VHDX는 이미 `D:\DockerData\DockerDesktopWSL`에 있다. Docker 저장 위치를 다시 옮기거나 WSL/가상 디스크를 삭제·압축하지 않았다. C는 약 4.18GiB 여유로 부족한 상태가 남지만 이번 복사로 C 공간이 늘었다고 주장하지 않는다. Windows 전체 TEMP/사용자 환경변수·IDE 전역 설정·표준 Wrapper·CI/Linux는 그대로다. IDE 자체 실행에는 전용 실행기가 자동 적용되지 않는다.

README/AGENTS에 Windows의 이후 실행 방법을 기록했다. 앱 컴파일/단위·통합 테스트·전체 build·이미지 build/scan·AWS 작업은 이 경로 변경에서 실행하지 않았다. LZ4/OpenSSL 후속 검증과 Spring MVC 선택/14단계 보류는 그대로이며 커밋/푸시하지 않았다.

최종 정적 확인은 실행기 PowerShell 구문, `git diff --check`, 변경 Markdown 9개의 상대 링크 283개/누락 0이다. 표준 gradlew/gradlew.bat/gradle.properties의 git diff 없음도 확인했다.

## LZ4/OpenSSL 최소 보완·빠른 검증 — 2026-10-15

사용자의 다음 작업 진행 요청으로 로컬 보완만 수행했다. EC2 중지 방법을 먼저 안내했지만 인스턴스 Stop 완료는 아직 미확인이다. 원격 접속·기동·배포는 하지 않았다.

- 앱: `dependencyManagement`에서 기존 `at.yawk.lz4:lz4-java`를 1.11.4로 관리한다. 구 `org.lz4`나 불필요한 운영 직접 의존성은 추가하지 않는다. `dependencyInsight --dependency lz4-java --configuration runtimeClasspath`는 Kafka client 3.9.2의 1.10.1→1.11.4 선택을 확인했다.
- Kafka 후보: resolver·strict lock·공식 JAR/POM/module SHA-256을 갱신했다. module의 API/runtime 전이 의존성은 비어 있다. smoke는 수정 버전/단일 classpath·네이티브 로더/safe decoder를 확인하도록 보완했다. 첫 HTTPS checksum이며 독립 서명 검증은 아니다. **새 broker strict build/이미지는 아직 미실행이다.** [고정값](../deploy/images/kafka4.README.md)을 따른다.
- 빠른 검증: `Lz4CompatibilityTest` 2개로 단일 수정 artifact 및 실제 JNI/Java의 양방향 압축 호환을 확인했다. JDK 21에서 `.\gradlew.bat test --tests 'com.example.realtime.transfer.messaging.producer.Lz4CompatibilityTest' --tests 'com.example.realtime.transfer.messaging.producer.TransferCommandProducerTest' --tests 'com.example.realtime.transfer.messaging.command.TransferCommandTest' --console=plain` 최종 실행은 **29개/실패·오류·건너뜀 0, BUILD SUCCESSFUL/26초**다. 첫 확인 22초와 최종 확인을 중복 합산하지 않는다.
- OpenSSL: [전용 Dockerfile](../deploy/images/openssl.Dockerfile)로 기존 Nginx/PostgreSQL 후보의 ID·Alpine 3.24.2·fds-zlib를 대조하고 stable 서명 저장소의 libcrypto3/libssl3 두 패키지만 3.5.8-r0→3.5.9-r0로 갱신했다. 새 태그는 `candidate-20261015-openssl`이며 이전 태그는 보존한다. 고정 base digest 최종 캐시 build와 `docker build --check`도 통과했다. [명령·식별값](../deploy/images/README.md)을 따른다.
- 오프라인 확인: read-only/network-none/cap-drop ALL/no-new-privileges/128MiB·1CPU·pids64 일회성 컨테이너에서 정확한 APK revision·libz의 fds-zlib 소유권·Nginx 1.30.5의 OpenSSL 3.5.9 로딩·PostgreSQL 16.15 버전을 확인했다. 서비스 start·volume/비밀 연결은 아니다.

소단계이므로 Testcontainers·서비스 통합·전체 clean build·부하·새 Grype scan은 실행하지 않았다. C 드라이브 여유가 약 5GiB여서 대용량 앱/Kafka 재빌드·검사는 추가하지 않았다. 새 태그를 manifest/전달 묶음에 연결하거나 보안 통과라고 표시하지 않는다. 이전 819개/4개 gate 실패는 수정 전 검사다. 다음은 여유 공간을 확인한 뒤 수정 후보 build/scan을 모아 확인하고 Spring MVC 지원/계열/영향 판정 방식을 사용자와 결정하는 일이다. major 업그레이드·유료 지원·ignore/VEX·원본 적용은 하지 않는다.

최종 정적 확인은 `git diff --check`와 변경 Markdown 8개 상대 링크 280개/누락 0이다. 실제 JUnit XML도 3개 클래스·29개/실패·오류·건너뜀 0으로 재집계했다. 다운로드 3개와 테스트 결과를 `D:\Project\realtime-transfer-fds-evidence\stage14-patch-20261015-e9202eb7`에 9개 파일/964,372 bytes로 별도 복사·SHA 대조했다. 이전 819개 증거는 그대로 보존했다. 최종 Docker 실행 목록은 비어 있으며 PC Docker 엔진 자체를 종료한 것은 아니다. 커밋/푸시는 하지 않았다.

## 종료 회귀 통과·최신 보안 gate 실패 — 2026-10-15

전체 clean build는 87개 클래스·819개 테스트/실패·오류·건너뜀 0, 7분 15초·9개 task 실제 실행이다. 별도 PowerShell fixture 검증 22개도 통과했다. EC2 후보의 대표 이체/FDS·멱등성·업무 실패/DLT/ACK와 별도 교체 전 복원 사본의 저장소/구버전 인증 조회·정상 중지까지 확인했다. 원본 서비스 승격은 하지 않았다.

최종 scan은 Grype 0.118.0/고정 amd64 image, DB v6.1.10/built `2026-10-14T06:30:34Z`/valid=true이며 archive/config 식별 5개가 기존 후보와 일치했다. 기존 high gate·only-fixed=false·ignore-wontfix 빈 값·VEX/exclude 없음과 실제 JSON을 대조했다. 검사 오류 0, gate 실패 4개로 배치 exit 2다.

| 후보 | Critical | High | Medium | Low | gate |
| --- | ---: | ---: | ---: | ---: | --- |
| 앱 | 2 | 1 | 80 | 26 | 실패 |
| Nginx | 0 | 8 | 13 | 8 | 실패 |
| PostgreSQL | 0 | 8 | 14 | 8 | 실패 |
| Redis | 0 | 0 | 3 | 2 | 통과 |
| Kafka | 0 | 1 | 76 | 26 | 실패 |

이는 컴포넌트/이미지별 중복 매칭 수이며 실제 공격 가능성이나 고유 취약점 개수와 같지 않다. 과거 10월 5일 0/0은 당시 DB 결과로 보존하고 오늘 보안 승인으로 사용하지 않는다. 주요 대상은 앱 Spring MVC 6.2.19의 두 매칭, 앱/Kafka의 at.yawk.lz4 1.10.1/1.11.2, Nginx/PostgreSQL의 OpenSSL 3.5.8-r0다. 공식 출처·조건·수정 버전·원본 hash는 [검사 기록](STAGE_14_IMAGE_SCAN.md)에 있다.

기존 자료 464개/7,235,402,022 bytes는 `D:\Project\realtime-transfer-fds-evidence\stage14-preclean-20261015-69b16bd6`에 보존했다. 오늘 JUnit/HTML·정책 사본·첫 미완료 보고서·최종 JSON 5개도 `D:\Project\realtime-transfer-fds-evidence\stage14-results-20261015-e2ade5b3`에 213개/8,807,183 bytes를 복사·SHA 대조했다. 실행 컨테이너 목록은 최종 확인에서 비어 있다. 유효한 공개 DB의 전용 Linux cache volume은 후속 검사에 사용할 수 있도록 남겼고 사용자 DB/백업은 삭제하지 않았다.

다음은 보안 보완 방향의 사용자 확인이다. LZ4/OpenSSL은 공식 수정 버전의 실제 배포 패키지·호환성을 확인한 새 후보로 보완할 수 있으나 현재 구현하지 않았다. Spring 6.2.20은 공식 공지상 Enterprise 전용이고 공개 수정 계열은 7.0.9이므로 6.2 유지/지원/계열 변경 또는 근거 있는 제한적 영향 판정의 선택이 필요하다. 정적 검색에서 XsltView/SSE view fragment의 명시적 사용은 찾지 못했지만 이를 전체 런타임 비영향 증명이나 gate 예외로 바꾸지 않는다. Boot/Spring major 변경·유료 지원·ignore/VEX 추가·원본 적용은 임의로 진행하지 않는다. 14단계 완료/15단계 전환·최종 면접 복습 완료도 아직 선언하지 않는다.

마지막 문서 검증은 변경 Markdown 6개의 상대 파일 링크 246개/누락 0과 `git diff --check` 통과다. 보고서 hash와 실제 gate 실패를 기록했으며 현재 새 커밋/푸시는 없다. 남아 있는 검사 캐시는 공개 DB이고 실행 컨테이너는 없으며, EC2 인스턴스 자체는 사용자가 Stop할 수 있도록 안내했다(실제 Stop 이력 미조회).

## 구버전 앱/Nginx 인증 조회·복원 사본 정상 중지 — 2026-10-15

사용자 SSM 결과로 새 복귀 사본의 config/이미지 ID·원본/후보 중지 확인 경로를 통과한 뒤 구버전 앱/Nginx 기동과 HTTP 조회를 확인했다. info attemptedAt은 UTC `2026-10-15T06:09:09.081304434Z`다.

| 확인 대상 | 사용자 실제 결과 |
| --- | --- |
| 익명 health / 인증 readiness | 각각 UP, HTTP 200 |
| 인증 info | HTTP 200, Consumer/FDS/복구/알림 비활성, FDS PENDING 0·알림 PENDING 1 |
| 계좌 1/2 GET | 각각 HTTP 200, 백업 당시 잔액 984000.00/16000.00 |
| 백업 거래 7 GET | HTTP 200, 이체/FDS 모두 COMPLETED·실패 코드 없음·시도 1·경고 0 |
| 정상 종료 | ROLLBACK_COPY_STOPPED, 복원 프로젝트 5개 Exited(app/Kafka 143, 나머지 0) |

별도 교체 전 백업과 기존 구버전 이미지로 **기동·저장소 기준값·인증 조회·정상 중지**의 선택 복귀 인수를 통과했다. 신규 이체/알림은 실행하지 않았으며 구버전 처리 기능은 의도적으로 false다. 후보가 기록한 데이터를 구버전으로 읽거나 백업 이후 시험 거래를 합친 것이 아니고, 독립 호스트 재해 복구·이미지 archive 재load·구버전의 모든 쓰기 경로까지 검증한 것은 아니다. 원본 `fds-demo`와 후보 `fds-acceptance-kk6pl8oa`는 기동 전 exited 확인을 통과했고 복원 프로젝트 `fds-acceptance-hcjepyoh`도 최종 ps에서 exited다. 세 데이터 집합과 백업은 모두 보존한다. EC2 인스턴스 자체의 Stop은 사용자가 할 수 있도록 안내하며 실제 Stop 이력은 별도 미확인이다.

사용자가 PC Docker Desktop을 켰다고 응답했다. 기본 제한 환경의 Docker 파이프 접근이 거절돼 승인된 읽기 전용 조회로 Client/Server 29.6.2와 실행 컨테이너 없음(빈 목록)을 확인했다. 이는 테스트 통과가 아니라 엔진 준비 확인이다.

clean 전 `build/deployment`, `stage12-evidence`, `stage13-evidence`, `stage14-evidence`, `reports`, `test-results`를 새 `D:\Project\realtime-transfer-fds-evidence\stage14-preclean-20261015-69b16bd6`에 복사했다. 464개 파일/7,235,402,022 bytes의 개수·길이·SHA-256이 모두 일치해 PRECLEAN_EVIDENCE_PRESERVED를 확인했다. Git 제외의 기존 원본은 이후 clean으로 정리됐지만 동일 증거는 위 외부 사본에 보존한다. 과거 문서/manifest의 build 상대 경로는 생성 시점 기록이며 현재 파일은 이 보존 경로 아래 같은 하위 구조에 있다. 이 증거 폴더는 Git으로 다른 PC에 자동 전달되지 않는다.

JDK 21을 지정하고 `.\gradlew.bat clean build --rerun-tasks --no-build-cache --console=plain`을 실행해 **BUILD SUCCESSFUL/7분 15초/9개 task 실제 실행**을 확인했다. JUnit XML 집계는 **87개 클래스·819개 테스트, 실패/오류/건너뜀 모두 0**이다. 제한 환경 밖에서 사용자 Gradle 캐시와 Docker에 접근했으며 테스트 결과 캐시를 재사용하지 않았다. 별도 opt-in `stage12Load` 부하/장애 배치는 이번 build에 포함하지 않았고 기존 2400건 부하 결과를 재실행한 것으로 기록하지 않는다.

빠른 PowerShell 검증도 `Test-DeploymentCandidateImages.Unit.ps1` 8개와 `Export-CandidateDeploymentBundle.Unit.ps1` 14개를 통과했다. 메모리 fixture의 정상/거절 경로 22개이며 Docker·실제 archive/네트워크 검사와 구분한다. 앱 빌드 입력은 clean 코드 SHA `5851f2bb8b93180757467459dbf5a69f33ac4238`과 git diff 없음(exit 0)을 재확인했다.

보존 사본의 실제 후보 archive 5개를 manifest/기존 기록의 SHA와 다시 대조하고 `.github/grype.yaml` SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`의 사본을 고정했다. 전체 테스트 종료 후 Grype 0.118.0/amd64 고정 이미지·빈 정책 ignore·only-fixed=false·high gate·DB 자동 갱신/나이 검증/갱신 확인 필수로 5개를 순차 검사 중이다. 결과 경로는 `build/stage14-evidence/final-scan-20261015-69368113/reports`이며 새 전용 DB cache를 사용한다. archive/정책은 읽기 전용, UID10001/read-only root/cap-drop/no-new-privileges/2GiB·2CPU·pids128/tmp tmpfs 1GiB로 제한하고 Docker socket/AWS/비밀은 mount하지 않는다. **최신 scan 결과는 아직 대기**이며 10월 5일 0/0을 오늘 판정으로 재사용하지 않는다.

보안 검사 후속: 첫 Windows bind cache의 DB 다운로드/분석이 오래 걸려 본인이 시작한 고유 scanner 배치와 해당 컨테이너만 중지했다. 완료 보고서는 없고 첫 app.json은 0 bytes여서 gate 결과로 취급하지 않는다. 캐시에는 아직 `grype-db-download.../vulnerability.db`라는 임시 파일만 있어 유효한 `/6/vulnerability.db`로 복사하는 시도는 경로 부재로 실패했다. 이 실패를 정상 DB 보존/검사 성공으로 숨기지 않는다.

기존 이미지/보고서/Windows 임시 파일은 보존했다. 방금 만든 `fds-stage14-scan-db-20261015-69368113`의 목적 라벨과 연결 컨테이너 부재를 확인한 뒤 **불완전한 공개 검사 DB 사본만 든 검사 전용 volume**을 제거·빈 volume으로 다시 만들었다. 삭제 대상은 사용자 DB/백업이 아니며 공개 DB 재다운로드로 재생성할 수 있다. root helper는 네트워크 없이 이 새 volume 최상위 소유권만 10001로 준비했다. 현재 같은 이미지 5개/고정 도구/보안 정책으로 Linux volume에서 DB를 새로 받아 재검사 중이며 보고서는 `build/stage14-evidence/final-scan-20261015-69368113/linux-cache-retry/reports`에 분리한다. DB 나이 검증이나 gate를 완화하지 않았다.

[Docker 공식 WSL 파일시스템 권고](https://docs.docker.com/desktop/features/wsl/best-practices/)를 참고했지만 이번 지연의 내부 원인이 Windows I/O 하나라고 정량 입증한 것은 아니다. 초기에 DB가 완전히 다운로드된 상태라고 판단하지 않는다. 이 변경은 검사 도구의 캐시 배치뿐이며 프로젝트/EC2의 DB 저장 위치를 바꾼 것이 아니다.

이번 종료 묶음은 기존 승인한 14단계 전체 검증 범위이며 소단계마다 통합 테스트를 반복하는 작업이 아니다. 원본 교체/metadata 승격·실 Slack 발송·커밋/푸시는 수행하지 않는다.

## 별도 새 복귀 사본의 구버전 저장소 복원 확인 — 2026-10-15

사용자 SSM 실행 결과다. 데이터 archive 4개와 설정/inventory/기존 이미지 archive checksum을 모두 통과한 뒤 새 `/opt/fds-acceptance-HCjEpYoH`(700/root:root)에 설정과 데이터 4개를 복원했다. 프로젝트는 `fds-acceptance-hcjepyoh`이며 원본과 후보 5개씩 exited 확인/구버전 이미지 ID 대조·격리 config 검사를 통과했다. 실제 명령은 기존 이미지를 재사용했고 old-images.tar를 다시 load한 것은 아니다. 저장소 3개 Healthy/OLD_STORES_READY, baseline UTC `2026-10-15 06:01:49`와 ROLLBACK_STORES_BASELINE_COLLECTED를 확인했다.

| 확인 대상 | 사용자 실제 결과 |
| --- | --- |
| PostgreSQL | 잔액 984000.00/16000.00, 거래 7건, Alert 1건, Flyway V1~V6 모두 t |
| Redis | ZCARD 0, started 없음, transfers PTTL=-2; 오래된 키의 idle TTL 만료와 일치 |
| Topic | 기존 TopicId 두 개 유지, 각각 partition 3/RF 1·leader/ISR 1, source 7일/DLT 14일·partition당 256MiB |
| offset | earliest 모두 0, latest source 9/0/0·DLT 0/0/0 |
| finalized feature | metadata.version=3.9-IV0, kraft.version=0, epoch 46610 |
| Consumer group | active member 없음, settlement source partition 0 committed/end=9/9·lag 0 |

선택한 백업 기준값의 구버전 저장소 복원은 통과했다. 그룹 offset은 이 조회 시점에 관측됐으며 비활성 그룹의 7일 보존 기간이 지나 이후 정리될 수 있다. 원본/후보/백업은 보존했고 새 사본에는 후보의 추가 시험 거래가 없는 것이 정상이다. 데이터 무손실 downgrade·독립 호스트 재해 복구·이미지 archive 재load 검증으로 확대하지 않는다.

다음은 같은 새 경로의 config 검증·구버전 앱/Nginx 이미지 ID 및 원본/후보 중지를 확인한 뒤 앱/Nginx만 기동하는 일이다. Consumer/FDS/알림/수동 처리 7개는 false를 유지하고 health·인증 readiness/info·계좌 1/2·백업 거래 7을 GET으로 조회한다. 신규 계좌/이체/알림은 발행하지 않는다. 출력 수집 후 복원 프로젝트 전체를 정상 stop해 세 데이터 집합을 모두 보존한다. 구버전 웹 조회/중지의 실제 결과는 아직 대기다.

에이전트는 실제 결과와 후속 안내만 문서로 갱신하며 원격 직접 실행·추가 로컬 앱/통합 테스트·이미지 build/scan·커밋/푸시는 하지 않았다.

정적 확인: 문서 5개 상대 파일 링크 215개/누락 0, `git diff --check`, 새 웹 조회/중지 안내의 실제 Bash 본문 `bash -n` 통과다. Git Bash 시작 권한 문제를 피한 승인 환경의 읽기 전용 구문 검사이며 실제 구버전 웹 인수 결과는 아니다.

## 별도 복귀 검증 사전 확인·후보 정상 중지 — 2026-10-15

사용자 SSM 출력에서 교체 전 `postgres.tar`/`redis.tar`/`kafka.tar`/`kafka-extra-data.tar` checksum 모두 OK를 확인했다. 설정 archive의 gzip 검사도 오류 없이 통과했다. `/var/backups/fds-rollback-IkCTX2h5`는 700/root:root, `private-config.tar.gz`는 600/root:root/3206 bytes, `old-images.tar`는 600/root:root/548211712 bytes다. 목록에서 `SHA256SUMS`, `OLD_IMAGE_SHA256SUMS`, 설정 archive/이미지 inventory/이미지 archive를 확인했다. 이번 출력은 두 설정/이미지 checksum 파일의 재검사까지 수행한 결과는 아니다.

helper의 ISOLATION_CONFIG_OK 뒤 후보 `fds-acceptance-kk6pl8oa` 5개 stop을 확인했다. 최종 ps는 Nginx/PostgreSQL/Redis exit 0, 앱/Kafka exit 143이다. 원본 5개 exited 확인을 통과한 경로이며 후보 컨테이너/데이터·원본 volume·기존 백업은 삭제/덮어쓰기하지 않았다. EC2 자체는 복귀 검증을 위해 계속 켜둔다.

다음 사용자 실행은 보존 archive의 checksum 3묶음(데이터/설정·inventory/이미지)을 재확인한 뒤 `mktemp`로 root 전용 새 `/opt/fds-acceptance-XXXXXXXX`를 만들고 설정·데이터 4개를 그 안에만 추출하는 일이다. 같은 구버전 helper의 config/stores-up/baseline을 **새 경로에만** 실행해 구버전 저장소 3개의 준비와 백업 기준값을 조회한다. 후보 경로에 stores-up을 재실행하지 않는다. 신규 복귀 경로는 아직 생성하지 않아 실제 값이 없으며 사용자 결과로 기록한다. 원본과 후보 5개씩 중지를 확인하고 기존 이미지 ID가 일치할 때만 구버전 저장소를 시작한다. 앱/Nginx·처리/알림은 이 명령에서 기동하지 않는다.

기대 복귀 값은 잔액 984000.00/16000.00·거래 7건·Alert 1건·Flyway V1~V6와 finalized metadata 3.9-IV0/kraft 0이다. Redis 키/과거 Kafka 메시지·settlement 그룹은 보존 기간 만료가 가능하며 당시 offset의 영구 보존을 주장하지 않는다. baseline 마지막 표식만으로 그룹/데이터 검증 성공을 확정하지 않는다. 설정/데이터 추출은 서비스 인수나 후보 이후 시험 쓰기의 무손실 복구가 아니며 실제 결과는 아직 대기다.

에이전트는 문서와 안내만 갱신한다. 원격 직접 실행·추가 로컬 앱/통합 테스트·이미지 build/scan·커밋/푸시는 하지 않았다.

정적 확인: 문서 5개 상대 파일 링크 215개/누락 0, `git diff --check`, 새 복원 안내의 실제 Bash 본문 `bash -n` 통과다. Git Bash 시작 권한 문제를 피한 승인 환경의 읽기 전용 구문 검사이며 EC2 파일 추출/서비스 기동 검증은 아니다.

## 후보 잔액 부족 실패·감사/DLT·ACK 확인 — 2026-10-15

사용자 SSM 출력으로 requestId `fd500014-0015-4000-8000-000000000007`(1→2, 1000000.00)의 HTTP 202 뒤 결과 조회 HTTP 200을 확인했다. transferId/fds/alertCount=null, transferStatus=UNKNOWN, messageFailure scope=MESSAGE/code=INSUFFICIENT_BALANCE다. 이는 해당 메시지의 확정 업무 실패이며 requestId 전체의 영구 실패를 선언하는 응답은 아니다.

| 확인 항목 | 사용자 실제 결과 |
| --- | --- |
| 잔액·거래 | 977000.00/23000.00·총 14건으로 불변, 해당 requestId 거래 0건 |
| 실패 감사 | FINAL_FAILURE/FAILED/INSUFFICIENT_BALANCE, 시도 1 |
| DLT 확인 감사 | DLT_PUBLISHED/SENT/INSUFFICIENT_BALANCE, 시도 1 |
| 감사 메시지 위치 | 두 행 모두 settlement/transfer-command/partition 0/offset 17 |
| broker 끝 offset | source partition 0 17→18, DLT partition 0 0→1; 다른 partition은 0 |
| Consumer ACK | settlement partition 0 committed/end=18/18·LAG=0, active member 유지 |

잔액 부족 rollback·실패 기록·DLT 발행 확인 뒤 원본 ACK까지의 대표 업무 실패 경로를 통과했다. DLT 원문을 소비해 key/value/헤더 전체를 대조하거나 broker 중단·재시도 소진·프로세스 crash 복구까지 검증한 것은 아니다. exactly-once도 보장하지 않는다.

다음은 기존 후보 사본을 정상 stop하고 교체 전 데이터 archive 4개 checksum, 비밀 포함 설정 archive의 gzip 형식/파일 메타데이터와 checksum 파일 이름을 읽기 전용으로 확인하는 일이다. 원본 5개 exited를 유지하며 후보 컨테이너/데이터/백업을 삭제하지 않는다. 이후 별도 **새** `/opt/fds-acceptance-XXXXXXXX`에만 교체 전 백업을 복원한다. 현재 후보 데이터에 구버전 태그를 붙이지 않는다. 복귀 기준값은 후보의 14건이 아니라 백업 시점 984000.00/16000.00·거래 7건·Alert 1건/V1~V6이며 Redis/Kafka 만료는 보존 정책과 구분한다. 이 복원은 백업 이후 후보 시험 쓰기를 합치는 무손실 downgrade가 아니다. 현재 중지/백업 재확인/새 복원은 사용자 실행 대기다.

에이전트는 결과와 후속 안내를 문서로 갱신하며 직접 원격 실행·추가 앱/통합 테스트·이미지 build/scan·커밋/푸시는 하지 않았다.

문서 검증: 상대 파일 링크 215개/누락 0, `git diff --check`, 후속 사전 확인 명령의 실제 Bash 내부 본문 `bash -n`을 통과했다. Git Bash 시작 권한 문제를 피한 승인 환경의 읽기 전용 구문 검사이며 원격 중지나 복원 실행으로 기록하지 않는다.

## 후보 FDS 관측 준비 후 신규 거래 완료 — 2026-10-15

사용자 실행 결과로 신규 요청 `fd500014-0015-4000-8000-000000000006`의 HTTP 202와 거래 14 조회 HTTP 200을 확인했다. 이체와 FDS 모두 COMPLETED, failureCode=null, attemptCount=1, nextRetryAt=null, alertCount=0, messageFailure=null이다. 잔액 977000.00/23000.00·거래 총 14건·Alert 총 2건이 예상값과 일치했다.

관측 시작은 UTC 05:33:38.988이었다. 앞선 실행은 `WAIT_SECONDS=160`만 반환해 요청을 발행하지 않았고 재실행 결과에서 새 거래를 처리했다. 시간/키/규칙을 바꾸지 않고 실제 10분 이상 관측 기반이 유지된 뒤 새 거래의 평가 완료를 확인했다. 이전 FAILED 거래 9~13의 상태를 바꾸거나 재평가한 것은 아니다. COMPLETED는 규칙 평가 완료이며 실제 거래의 안전성이나 DB 거래 전체의 Redis 전달을 보장하지 않는다.

info HTTP 200에서 Consumer RUNNING·FDS 집계/복구 true, recoveryState=COMPLETED, lastScanCompletedAt=`2026-10-15T05:43:56.558565629Z`를 확인했다. snapshot attemptedAt은 `2026-10-15T05:44:07.010791281Z`다. FDS PENDING backlog 0·알림 PENDING backlog 2이며 알림/dispatch/worker는 비활성이다. 스캔 완료는 이번 JVM에서도 관측됐지만 실제 재시도 대상의 복구 성공이나 FAILED 부재를 증명하지는 않는다. 실 Slack 발송은 하지 않았다.

다음 사용자 실행은 후보 계좌 1→2에 잔액을 초과한 1000000.00을 새 requestId `fd500014-0015-4000-8000-000000000007`로 한 번 요청하는 일이다. 접수 202 뒤 메시지 실패 INSUFFICIENT_BALANCE, 거래 미생성·잔액 불변, FINAL_FAILURE/DLT_PUBLISHED 감사, DLT 끝 offset 증가와 settlement ACK를 확인한다. 원본/설정/metadata는 변경하지 않고 broker 중단·offset reset·DLT 재발행도 하지 않는다. 이는 확정된 업무 실패의 후속 처리 검증이며 모든 일시 장애·프로세스 복구를 포괄하지 않는다. 실행 결과는 아직 대기다.

에이전트는 문서와 안내 명령만 갱신한다. 원격 직접 실행·추가 로컬 앱/통합 테스트·이미지 build/scan·커밋/푸시는 하지 않았다.

정적 확인 결과: 변경 문서 5개의 상대 파일 링크 215개/누락 0, `git diff --check`, 신규 DLT 안내의 실제 Bash 내부 본문 `bash -n` 구문 검사 통과다. Git Bash 시작 권한 문제를 피한 승인 환경의 읽기 전용 검사이며 실패 요청의 실제 실행 결과는 아니다.

## 후보 FDS 대표 빈도 경고 확인 — 2026-10-15

사용자 SSM 출력으로 신규 requestId `fd500014-0015-4000-8000-000000000001`~`000000000005` 모두 HTTP 202, 거래 9~13 모두 COMPLETED를 확인했다. 잔액은 978000.00/22000.00, 거래 총 13건으로 예상값과 일치한다. 다섯 번째 거래 13의 조회는 HTTP 200, alertCount=1, messageFailure=null이다.

거래 13의 HIGH_FREQUENCY evidence는 window=PT5M, decision=MATCHED, operator=>=, observedValue=5/threshold=5, historyStatus=WARMING_UP, historyStartedAt=`2026-10-15T05:33:38.988Z`다. 실제 observedAt은 `2026-10-15T05:33:39.222Z`다. 대표 빈도 규칙과 JSONB 경고 저장을 통과했지만 다른 두 규칙/모든 시간 경계의 원격 검증으로 확대하지 않는다. 신규 거래 5개는 FDS FAILED이고, 거래 13의 구체 코드는 FDS_INSUFFICIENT_HISTORY/attemptCount=1/nextRetryAt=null이다. 이체는 성공했으며 이력 부족 상태에서도 관측값이 임계값에 도달한 경고를 보존하는 계약과 일치한다. 전체 Alert 총계는 이번 출력에서 별도 조회하지 않았다.

Redis metadata.started=`1792042418988`, 출력 UTC 시각은 05:33:39다. 다음은 키/관측 시작이 유지된 상태에서 실제 10분 이상 경과 후 새 요청 `fd500014-0015-4000-8000-000000000006`으로 1→2에 1000.00을 보내 FDS COMPLETED를 확인하는 일이다. 한국시간 10월 15일 14:44 이후가 충분한 여유를 둔 시점이다. 안내 명령은 현재 started 일치와 610초 경과를 확인하고 이르면 남은 초만 출력한다. 만료/초기화됐다면 발행을 중단한다. 예상 새 잔액은 977000.00/23000.00, 거래 총 14건이며 실제 결과는 아직 대기다. FAILED 거래 9~13의 재전송/자동 재평가로 대신하지 않는다.

이번 에이전트 작업은 실제 결과의 문서 반영과 후속 안내 명령 준비다. 원격 직접 실행·원본 변경·metadata 승격·Slack 발송·추가 로컬 앱/통합 테스트·이미지 build/scan·커밋/푸시는 하지 않았다.

정적 확인: 변경 문서 5개의 상대 파일 링크 215개/누락 0, `git diff --check`, 신규 안내의 실제 `sudo bash -c` 내부 본문에 대한 `bash -n` 검사를 통과했다. Git Bash 시작 권한 문제를 피한 승인 환경의 읽기 전용 구문 검사이며 안내 명령을 실행한 결과가 아니다.

## 후보 재시작·DB 보존과 집계 만료 확인 — 2026-10-15

사용자 SSM 실행 결과 `CANDIDATE_STORES_READY`와 `CANDIDATE_RESUMED`를 확인했다. 기존 컨테이너를 저장소 → 앱 → Nginx 순서로 시작한 결과다. 원본 5개 exited 확인을 통과한 명령 경로이며 원본 서비스나 volume은 변경하지 않았다.

- readiness UP/HTTP 200, info HTTP 200, Consumer RUNNING, FDS 집계/복구 true, 알림/dispatch false다. info 관측 시각은 UTC `2026-10-15T05:18:02.053719163Z`다.
- DB 잔액 983000.00/17000.00, 거래 8건·Alert 1건이 전일 최종 기준값과 일치한다.
- Redis 계좌 1 집계는 ZCARD=0, metadata.started 없음, PTTL=-2다. 키 부재는 기본 idle TTL 1시간과 장시간 중지에 따른 만료 정책에 부합하며 과거 집계 보존 성공으로 기록하지 않는다.
- 이번 JVM의 recoveryState는 NEVER_RUN이다. 전일 스캔 COMPLETED와 구분하며 오늘 스캔 성공을 아직 주장하지 않는다. FDS PENDING backlog=0, 알림 PENDING backlog=1이다. 알림은 비활성화돼 발송하지 않는다.

다음 사용자 실행은 후보 사본의 계좌 1→2에 1000.00씩 새 requestId 5개(`fd500014-0015-4000-8000-000000000001`~`000000000005`)를 보내 대표 HIGH_FREQUENCY 규칙을 검증하는 일이다. 모두 5분 안에 완료되면 예상 잔액은 978000.00/22000.00·거래 총 13건이며 다섯 번째 거래의 빈도 경고가 예상된다. 이력 초기화 직후이므로 FDS_INSUFFICIENT_HISTORY와 경고 저장은 동시에 가능하다. 이후 실제 metadata.started에서 10분 이상 관측한 뒤 **다른 신규 거래**의 FDS COMPLETED를 확인한다. 이번 원격 대표 사례는 세 규칙 전체의 임계값·시간 경계 검증을 대신하지 않는다. 신규 5건의 실제 실행 결과는 아직 대기다.

문서와 안내 명령만 갱신했다. 변경 문서 5개의 상대 파일 링크 214개/누락 0, `git diff --check`, 안내 Bash 블록과 `sudo bash -c` 내부 본문의 `bash -n` 구문 검사를 통과했다. 제한 환경에서 Git Bash 시작이 Windows 객체 권한 오류로 실패해 승인된 환경에서 동일 읽기 전용 구문 검사만 재실행했다. 실제 원격 명령은 사용자가 실행하며 추가 로컬 앱/통합 테스트·이미지 build/scan·커밋/푸시는 수행하지 않았다.

## 14단계 재개 및 전일 최종 결과 반영 — 2026-10-15

사용자가 재개를 요청하고 EC2를 켜서 SSM에 접속했다. 사용자 `docker ps -a` 출력에서 원본 5개는 Exited(10일 전), 후보 5개는 Exited(22시간 전)이며 후보 이미지 태그 5개가 이전 검증 구성과 일치함을 확인했다. 양쪽 모두 앱/Kafka exit 143, 나머지 exit 0이다. 이 출력은 태그/상태 확인이지 native 이미지 ID나 오늘 DB 보존 확인은 아니다. 아래는 10월 14일 마지막 사용자 출력이며 당시 결과 판정만 요청해 추가 작업을 중단했으므로 이번 재개 때 문서에 반영한다.

| 확인 대상 | 사용자 실제 결과 | 판정 범위 |
| --- | --- | --- |
| 동일 요청 2회 | requestId `fd500014-0014-4000-8000-000000000001`, 두 POST 모두 HTTP 202 | 동일 업무 payload 2회 발행 확인 |
| 이체 결과 | transferId=8, COMPLETED, HTTP 200, messageFailure=null | 신규 거래 1건 완료 |
| 잔액/거래 | 984000.00/16000.00 → 983000.00/17000.00, 총 거래 7 → 8 | 두 요청에도 1000.00 이동/거래 추가가 한 번만 발생 |
| Alert | 전체 1건 유지, 신규 거래 alertCount=0 | 초기 단일 거래에서 신규 경고 없음 |
| Kafka | settlement partition 0 committed/end=11/11, LAG=0 | 발행한 두 레코드 처리 및 ACK 확인. 빈 partition 1/2는 committed offset 없음 |
| FDS | FAILED/FDS_INSUFFICIENT_HISTORY, attemptCount=1, nextRetryAt=null | 초기 Redis 이력 부족의 예상 결과. 이체 실패나 전체 FDS 검증 통과로 해석하지 않음 |
| 복구 스캔/info | recoveryState=COMPLETED, lastScanCompletedAt=`2026-10-14T06:58:27.022485788Z`, info HTTP 200 | 스캔 실행 완료 확인이며 해당 FAILED 거래를 복구했다는 뜻은 아님 |
| 관측 | Consumer RUNNING, FDS/복구 true, 알림 false, FDS backlog 0·알림 backlog 1 | 최초 PENDING 집계이므로 FDS backlog 0이 FAILED 부재를 의미하지 않음 |

다음은 원본/후보 현재 상태와 후보의 실제 처리 설정·DB 기준값·Redis 이력을 읽기 전용으로 확인한 뒤 FDS 규칙과 이력 준비 후 새 거래의 COMPLETED를 검증하는 일이다. 기본 idle TTL 1시간이 지나 키가 만료됐을 수 있어 재조회 없이 전일 관측 시작 시각을 재사용하지 않는다. 필요하면 새 합성 requestId로 관측을 시작하고 기본 최대 창 10분 이후 새 완료 거래로 FDS COMPLETED를 확인한다. 전일 거래 8을 재전송하는 것만으로 FDS를 재평가하거나 하루 지난 이벤트를 Redis에 다시 넣지 않는다. 현재 키/시간/규칙 설정을 임의로 바꾸어 이력을 준비한 것으로 만들지 않는다. 별도 복귀 사본과 전체 종료 인수는 계속 남는다.

전일 컨테이너 중지는 오늘 상태 조회로 확인했고 EC2 Stop 실행 이력은 별도 확인하지 않았다. 다음은 [기존 후보 재시작](DEPLOYMENT_ACCEPTANCE.md) 명령으로 저장소 → 앱 → Nginx 순서로 시작하고 info·DB·Redis를 조회하는 일이다. `docker start`로 기존 앱의 활성화 설정을 유지하며 구버전 기준값 도구의 `stores-up`으로 후보를 재생성하지 않는다. 현재 재기동/오늘 DB·이력 조회 결과는 아직 대기다. 이체 추가 발행/테스트는 실행하지 않았으며 문서와 안내 명령의 정적 확인만 수행한다. 기존 후속 변경은 보존하고 커밋/푸시는 하지 않았다.

## 오늘 작업 종료 지점 — 2026-10-14

사용자가 오늘 작업 종료를 요청했다. 마지막 확인 결과는 후보 5개 서비스 기동, Consumer RUNNING·FDS 집계/복구 true, readiness/info HTTP 200이다. 알림은 비활성이고 복구 스캔 상태는 마지막 조회에서 NEVER_RUN이었다. 그룹 삭제 시각/보존 정책과 사본 DB 기준값·과거 업무 메시지 만료를 확인했다.

같은 신규 requestId `fd500014-0014-4000-8000-000000000001`로 1000.00을 두 번 보내는 명령은 제공했으나 결과를 받지 않았다. 실제 실행 여부나 멱등성 테스트 통과를 확정하지 않는다. 다음 재개 시 컨테이너 상태와 이 requestId의 결과/잔액을 먼저 읽기 전용으로 확인하고 동일 requestId/payload를 유지해 이어간다. 재생성으로 기본 false 설정이 적용될 수 있으므로 실제 info도 확인한다. 종료용 사본 stop과 EC2 Stop은 안내만 하며 실행 확인은 아직 없다. 이번 문서 변경은 미커밋/미푸시다. 종료 정리 중 추가 발행·기동·통합 테스트·전체 회귀는 실행하지 않는다.

## 14단계 재개·중지 상태 확인 — 2026-10-14

사용자가 작업을 재개했다. 사용자 SSM 출력에서 원본 `fds-demo` 5개 모두 Exited(9일 전), 후보 `fds-acceptance-kk6pl8oa` 5개 모두 Exited(47시간 전)를 확인했다. 두 프로젝트 모두 앱/Kafka exit 143, Nginx/PostgreSQL/Redis exit 0이다. 후보 컨테이너 중지는 확인됐지만 EC2 Stop 실행 이력은 이 출력만으로 확정하지 않는다. 실제 이미지·mount·기능 설정은 아직 재조회하지 않았다.

사용자 첨부 로그를 확인했다. 후보 Kafka의 10월 12일 설정 출력에 `offsets.retention.minutes = 10080`(7일), `offsets.retention.check.interval.ms = 600000`(10분)가 있어 실제 보존 설정은 확인됐다. 필터 결과의 `ExpirationReaper`는 지연 작업 정리 스레드이고 `Removed fetcher for partitions`는 fetcher 제거 기록이므로 `settlement` 그룹 삭제 근거로 취급하지 않는다. 해당 그룹의 만료/삭제를 직접 보여주는 로그는 제공된 출력에 없다. 7일 경과에 따른 만료 가능성은 있지만 원인은 여전히 미확정이다.

후속 사용자 결과: 후보 Kafka만 `docker start`한 뒤 `KAFKA_READY`를 확인했고 `settlement` 조회는 다시 `GroupIdNotFoundException`이다. 현재 확인된 실행 서비스는 후보 Kafka 하나이며 원본 5개와 후보 앱/Nginx/PostgreSQL/Redis의 추가 기동은 수행하지 않았다. 정상 broker 준비와 그룹 부재는 확인했지만 7일 만료가 직접 원인임을 입증하지는 못했다.

내부 기록 후속 결과: `__consumer_offsets-49`에서 offset 9의 commit 값 9, offset 12의 빈 그룹 metadata(`members=[]`), offset 13/14의 offset·그룹 삭제 표식을 확인했다. UTC 환산 시각은 commit `2026-10-04 12:08:46.383`, 빈 그룹 `2026-10-04 17:36:17.330`, 삭제 `2026-10-12 06:41:07.638`이다. 7일 만료 기준은 `2026-10-11 17:36:17.330`이고 실제 삭제는 비활성 상태 약 7일 13시간 후다. 후보 broker 시작 로그 `2026-10-12 06:45:09.458`보다 삭제가 먼저이므로 후보 전환 후 offset 유실로 해석하지 않는다.

실제 보존 설정·시각·사용자 실행 이력에 근거해 비활성 그룹의 보존 기간 만료에 따른 삭제로 판단한다. 삭제 표식 단독으로 수동 삭제와 만료를 구분한 것은 아니며, 기존 committed offset의 무기한 보존을 보장하지 않는다. `9 is followed by 12`는 compacted log에서 생길 수 있는 번호 간격이며 그 경고만으로 데이터 손상을 확정하지 않는다. [Kafka 보존 설정](https://kafka.apache.org/42/configuration/broker-configs/#offsets.retention.minutes), [로그 compaction](https://kafka.apache.org/42/design/design/)을 참고한다. 업무 메시지 payload는 읽지 않았다.

후속 사용자 결과: 후보 PostgreSQL/Redis도 기동하고 `STORES_READY`를 확인했다. DB 잔액은 984000.00/16000.00, 거래 7건·Alert 1건으로 일치한다. Topic earliest/latest가 모두 source partition 0=9, partition 1/2=0이고 DLT는 모두 0이다. 현재 조회 가능한 과거 업무 메시지는 없으며, end offset 9만으로 9건이 보존돼 있다고 해석하지 않는다. 현재 후보 저장소 3개가 실행 중이며 앱/Nginx는 아직 재기동하지 않았다.

후속 사용자 결과(UTC 2026-10-14 06:47:29): 마지막 stdin override를 적용해 `PROCESSING_CONFIG_OK`, 앱/Nginx Healthy, readiness UP·HTTP 200, info HTTP 200 및 `PROCESSING_WEB_READY`를 확인했다. Consumer는 RUNNING, FDS 집계·복구는 true, 알림/dispatch는 false다. FDS recoveryState=NEVER_RUN은 이 조회 시점까지 스캔 관측 기록이 없다는 뜻이며 스케줄러 성공 인수로 확대하지 않는다. FDS backlog 0·알림 backlog 1도 확인했다. 현재 후보 5개가 실행 중이다.

다음은 동일 신규 requestId `fd500014-0014-4000-8000-000000000001`과 동일 payload(source=1, target=2, amount=1000.00)를 두 번 POST하고 완료 결과·DB 잔액/거래 수·Kafka 그룹 offset 및 info를 조회하는 일이다. 최초 1회 이체 후 예상 잔액은 983000.00/17000.00, 거래 총 8건이고 재전송으로 추가 차감/거래 생성이 없어야 한다. 현재 Redis 이력이 비어 있어 최초 FDS는 이력 부족 FAILED일 수 있으며 이체 실패와 구분한다. 과거 만료 메시지 재소비 검증으로 표현하지 않는다. 신규 요청의 실제 발행/처리 결과는 아직 대기다. 기본 설정 파일은 처리 false를 유지하므로 추가 override 없이 앱을 재생성하면 false로 되돌아갈 수 있다. offset reset·원본 기동·metadata 승격은 하지 않는다. 에이전트는 문서와 안내 명령의 정적 확인만 수행하며 전체 회귀는 재실행하지 않는다. 후속 변경은 미커밋/미푸시다.

## 오늘 작업 종료 지점 — 2026-10-12

사용자 요청으로 오늘은 확인만 하고 이후 검증은 다음 작업으로 미뤘다. 후속 사용자 출력(UTC 06:55:41)으로 후보 DB 선택 기준값, 토픽 끝 offset 원본 9/0/0·DLT 0/0/0, TopicId/partition/ISR 유지, Redis loading=0·AOF 활성 및 마지막 쓰기/재작성 ok를 확인했다. 앱/Nginx도 Healthy이며 health/readiness/info HTTP 200과 `CANDIDATE_WEB_READY`를 확인했다. Consumer/FDS/알림은 DISABLED, 알림 backlog 1건이다. 원본 `fds-demo` 중지 조건을 확인하는 경로에서 실행했다.

단, Kafka `settlement` 조회에서 `GroupIdNotFoundException`이 발생했다. 앞선 구버전 사본에서 committed/end=9/9였으므로 그룹 보존 통과로 기록하지 않는다. 비활성 그룹 offset의 기본 보존 기간 10080분(7일)과 경과 시간상 만료 가능성이 있으나 실제 설정/정리 로그를 확인하지 않아 원인은 미확정이다. [Kafka 공식 보존 설정](https://kafka.apache.org/40/generated/kafka_config.html)을 참고한다. 토픽 끝 offset과 소비자 committed offset은 별개다. 오류 뒤에도 CLI/셸이 진행해 웹 준비 표식이 출력됐으므로 마지막 표식만으로 전체 성공을 판단하지 않는다.

다음 재개 때 원본/사본 상태와 Kafka 그룹 보존 설정·정리 로그부터 읽기 전용으로 확인한다. `auto-offset-reset: earliest` 설정이 있어 그룹 offset 없이 Consumer를 켜면 남아 있는 과거 메시지 재소비가 가능하다. 원인과 처리 방침 확인 전 활성화/offset reset을 하지 않는다. 사본 정상 stop과 EC2 중지는 안내했지만 실제 중지 확인은 아직 없다. 이번 변경은 미커밋/미푸시이며 종료 정리 중 추가 기동·통합 테스트·전체 회귀는 실행하지 않았다. 문서 변경 검증은 `git diff --check`와 상대 링크 확인만 수행한다.

## 14단계 재개·격리 실행 파일 준비 — 2026-10-12

- 로컬 작업 트리는 재개 시 깨끗했으며 GitHub main을 읽기 전용으로 확인해 로컬과 같은 `e0fe5bd0d7db4e42c7828896ba3c0439374c81ed`임을 확인했다. 10월 5일 인수인계 문서는 푸시된 상태다. 위와 아래의 이전 “푸시 미완료”는 당시 기록이며 이번 새 설정은 아직 커밋/푸시하지 않았다.
- 사용자 SSM 출력으로 원본 `fds-demo` 컨테이너 5개가 모두 exited인 것을 확인했다(app/Kafka 143, 나머지 0). `/opt/fds-acceptance-kk6PL8oa`와 `/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm`은 모두 700/root:root다. EC2 재접속 후 확인 결과이며 내부 파일 무결성 재검사나 사본 서비스 기동 결과는 아니다.
- [격리 Compose와 실행 도구](DEPLOYMENT_ACCEPTANCE.md)를 작성했다. 별도 프로젝트·loopback 19080·사본 4개 bind/secret·7개 처리 기능 false·pull/restart 금지 및 경로 부재 자동 생성 금지다. 구버전 초기 기준 작업은 config의 경계와 원본 5개 중지/이미지 ID를 확인하고 저장소 3개만 기동하도록 제한한다.
- Redis idle TTL 1시간의 절대 만료, Kafka 원본 7일/DLT 14일 보존을 새 기준값 비교에 반영했다. 이전 Redis 7건이 만료된 것을 즉시 복원 실패로 판단하지 않는다. 구버전 복귀는 후보가 쓴 사본에 태그만 되돌리는 것이 아니라 교체 전 archive의 새 복원 사본으로 확인한다.
- 현재는 로컬 파일 준비다. 원격 서비스 기동·후보 적용·metadata 승격·전체 회귀를 실행하지 않았다. 로컬 Docker CLI는 PATH에서 찾지 못해 실제 Compose config 검증은 EC2 전달 뒤 수행한다. 검증 결과와 도구 묶음 식별값은 아래 후속 기록에 추가한다.

로컬 확인 결과: Git Bash `--noprofile --norc -n scripts/Run-DeploymentAcceptance.sh`와 내장 Python validator의 AST 구문 검사를 통과했다. 변경 문서 5개의 상대 파일 링크 209개/누락 0 및 `git diff --check`를 확인했다. JShell/SnakeYAML의 별도 파싱 시도는 로컬 class resolution/Java Preferences 권한 오류로 성공 결과를 얻지 못했으므로 YAML/Compose 검증 통과로 기록하지 않는다. 실제 Docker config 검사는 EC2에서 수행한다.

전달 자료: `build/deployment/acceptance-tools-20261012/fds-acceptance-tools.tar.gz`, 5,684 bytes, SHA-256 `19a242e29284099671e4d6335b201b734e829f277bfd8556eebfaa86e8fa13be`. 새 격리 Compose·Bash 도구·실행 안내 3개만 포함하며 실제 env/비밀/이미지/데이터는 넣지 않았다. 기존 후보/백업을 덮어쓰지 않았다. 기본 권한에서 새 산출물 폴더 생성이 거절돼 승인된 생성 명령으로 별도 묶음만 만들었다. 아직 S3 업로드·EC2 다운로드/추출·원격 기동·새 커밋/푸시는 하지 않았다.

전달 대상은 기존 비공개 버킷 `fds-demo-artifacts-0`의 새 key `acceptance-tools/2026-10-12/fds-acceptance-tools.tar.gz`다. 사용자가 업로드 완료했다고 응답했다. 현재 객체 key/크기/암호화의 조회 출력과 EC2 재다운로드 hash는 아직 확인하지 않았다. 다음은 CloudShell에서 공개 차단 4개 true 및 객체 5,684 bytes/AES256을 확인한 뒤 900초 GET URL을 생성하는 일이다. URL은 채팅/Git에 전달받지 않고 EC2 숨김 입력에서만 사용한다. 이후 새 root 전용 도구 경로에 다운로드하고 위 크기/SHA를 대조한다. 실제 env/secret/백업 archive는 추가하지 않는다.

후속 사용자 확인: 안내한 CloudShell 명령 뒤 URL을 복사했다고 응답했다. URL 원문·자격 증명이나 객체 조회 출력을 받지 않았으므로 직접 확인한 객체 인수 결과로 확대하지 않는다. 다음 EC2 명령은 새 `/opt/fds-acceptance-tools-XXXXXXXX` 폴더에만 GET 다운로드하고 5,684 bytes/SHA·허용 파일 3개를 확인해 추출한다. 이후 `config`로 격리 경계만 검사하며 서비스 기동은 하지 않는다. 현재 다운로드/새 config의 실제 결과는 사용자 실행 대기다.

최신 사용자 EC2 결과: `/opt/fds-acceptance-tools-RUq4bs5q/fds-acceptance-tools.tar.gz: OK`, `TOOLS_FILES_READY`, `ISOLATION_CONFIG_OK`를 확인했다. 고정 크기/SHA 확인과 허용 파일 3개 추출 뒤 저장된 격리 설정의 resolved JSON을 검사한 경로다. 도구 루트는 `/opt/fds-acceptance-tools-RUq4bs5q`이며 원본 설정/volume은 변경하지 않았다. 다음은 동일 도구의 `stores-up`으로 원본 5개 중지/구버전 이미지 ID를 재확인하고 사본 저장소 3개를 기동한 뒤 `baseline`으로 실제 기준값·만료/보존·metadata/offset을 수집하는 일이다. 현재 실제 사본 기동/복원 인수는 아직 대기다.

## 14단계 구버전 격리 사본의 기동·기준값 확인 — 2026-10-12

사용자 SSM 실행 결과다. 에이전트의 원격 직접 실행으로 표시하지 않는다. 도구의 `stores-up && baseline` 경로에서 설정 검사·원본 5개 exited/기존 이미지 ID 확인을 거친 뒤 PostgreSQL·Redis·Kafka 사본이 Healthy 및 `OLD_STORES_READY`가 됐다. 앱/Nginx는 생성·기동하지 않았다. 기준값 수집 시각은 UTC `2026-10-12 06:31:10`(한국 15:31:10), 마지막은 `OLD_BASELINE_COLLECTED`다.

| 대상 | 사용자 결과 | 확인 범위 |
| --- | --- | --- |
| PostgreSQL | 잔액 984000.00 / 16000.00, 이체 7건, Alert 1건, Flyway V1~V6 모두 t | 교체 전 DB의 선택한 기준값과 일치 |
| Redis | ZCARD=0, HGET started 없음, PTTL=-2 | 키 부재는 일주일 경과/기본 idle TTL 1시간 만료 정책과 일치. 원래 7건 보존이나 AOF 전체 무결성을 입증한 것은 아님 |
| Kafka Topic | 기존 TopicId 2개 유지, 각각 partitions 3/RF 1, 원본 7일/DLT 14일·256MiB 한도 | 기존 Topic 구조/선택 설정 조회 |
| Kafka offset | earliest 모두 0; latest 원본 9/0/0, DLT 0/0/0 | 마지막 원본 end offset과 일치 |
| Kafka features | `metadata.version=3.9-IV0`, `kraft.version=0`, epoch 46610 | 실제 finalized 기준값. 소프트웨어 업그레이드와 feature 승격은 별도로 유지 |
| Consumer group | settlement active member 없음, partition 0 CURRENT-OFFSET=9/LOG-END-OFFSET=9/LAG=0 | 앱을 켜지 않은 사본에서 기존 committed offset 보존 확인 |

구버전 사본의 위 저장소 기동/선택 기준값 확인은 통과했다. 후보 4.2.2/16.15/7.4.11 기동, 새 앱의 JPA validate/HTTP·producer/consumer/FDS/DLT, 새 데이터 집계와 복귀·전체 회귀는 아직 남는다. 다음은 구버전 사본을 정상 중지하고 이미 전달된 후보 Compose와 마지막 격리 override로 사본 저장소만 전환하는 일이다. 후보 native ID를 다시 대조하고 정적 quorum/cluster/node/log dir 및 finalized 버전을 유지한다. [Kafka 공식 upgrade 절차](https://kafka.apache.org/42/getting-started/upgrade/)에 따라 broker 교체와 metadata 승격을 분리하며 이번에는 승격 명령을 실행하지 않는다.

후보 전환의 사용자 실행 명령을 [격리 실행 안내](DEPLOYMENT_ACCEPTANCE.md)에 기록했다. payload 내부 checksum/저장소 후보 native ID·원본 중지 상태 확인 → config → 구버전 사본 stop → 후보 저장소 3개 기동 → finalized metadata/kraft 비교 순서다. 로컬 Git Bash `--noprofile --norc -n`으로 명령 구문만 통과했고 `git diff --check`도 확인했다. EC2 후보 실제 기동 결과는 아직 대기며 새 도구 업로드/원본 변경·로컬 앱 전체 회귀·커밋/푸시는 하지 않았다.

## 14단계 후보 저장소 기동·metadata 유지 확인 — 2026-10-12

사용자 SSM 결과로 `CANDIDATE_CONFIG_OK`, 구버전 사본 정상 stop 3개, 후보 PostgreSQL·Redis·Kafka Healthy 및 `CANDIDATE_STORES_READY`를 확인했다. 실행한 명령 경로의 payload checksum/저장소 native ID·원본 5개 exited 확인을 거친 뒤 같은 검증 사본에만 후보를 적용했다.

Kafka 결과는 supported maximum metadata=4.2-IV1이지만 **finalized metadata=3.9-IV0**다. finalized kraft/eligible.leader.replicas/group/share/streams/transaction은 모두 0, epoch는 48381이며 마지막 `CANDIDATE_METADATA_PRESERVED`를 확인했다. SupportedMaxVersion은 지원 범위이고 실제 승격 여부는 finalized로 구분한다. epoch 변경을 metadata 버전 승격으로 해석하지 않는다. Consumer/FDS/알림 비활성화와 원본 중지를 유지했고 앱/Nginx는 아직 기동하지 않았다.

현재 통과 범위는 후보 저장소의 기존 사본 기동 및 위 finalized 버전 보존이다. 후보 DB 잔액/거래·TopicId/offset/그룹의 재비교, Redis AOF 상태/새 합성 집계, 새 앱의 Flyway/JPA·HTTP·producer/consumer/FDS/DLT·별도 복귀 사본·전체 회귀는 남는다. 다음은 후보 저장소 기준값을 확인하고 clean 앱/Nginx 이미지 ID를 대조한 뒤 처리 비활성화 상태로 앱을 기동하는 일이다. 아직 원격 앱 기동 결과나 원본 교체·최신 scan 통과·커밋/푸시는 없다.

후속 실행 명령을 [격리 실행 안내](DEPLOYMENT_ACCEPTANCE.md)에 작성하고 Git Bash `-n` 구문 검사를 통과했다. DB의 선택 기준값과 source/DLT 끝 offset 일치를 기동 전 확인하고 TopicId/그룹·Redis persistence 상태를 출력한다. 이후 app/nginx 두 후보 ID와 원본 중지 상태가 맞는 구성에서 처리 비활성화 상태로 두 서비스만 기동하고 health·사본 READER 토큰의 readiness/info를 확인한다. 토큰은 stdout·curl command argument에 넣지 않는다. 실제 원격 실행/앱 인수 결과는 아직 대기다.

## 14단계 후보 native 이미지 등록·식별 대조 — 2026-10-05

- 사용자 EC2 실행 출력에서 후보 5개 `Loaded image`, Linux/amd64 및 `CANDIDATE_IMAGES_LOADED`를 확인했다. 안내한 명령은 기존 5개 서비스의 exited 상태·내부 checksum을 확인하고 새 후보 태그가 이미 있으면 중단한다. 기존 서비스 교체/기동·설정/비밀/원본 volume 변경은 포함하지 않는다.
- 개발 PC에서 같은 후보 archive 5개의 `index.json`과 Linux manifest blob을 읽어 사용자 보고 ID 및 bundle manifest의 config digest를 대조했다. 모두 일치해 `REPORTED_NATIVE_IMPORT_IDS_MATCH=5`를 확인했다. 아래 EC2 `.Id`는 이번 archive의 Linux manifest digest이며 Desktop index/config digest와 다른 객체다. 에이전트가 원격 Docker를 직접 조회한 결과는 아니다.

| 후보 | 사용자 보고 EC2 ID = 원본 Linux manifest digest |
| --- | --- |
| 앱 | `sha256:fefc82864bd8fdcd51603ac92a1f5ab44bf5a99a6e9c0d1ed9d6c95822123775` |
| Nginx | `sha256:482ec5cf3dd77d609a54c3a655a8b41756e66f70a28cf159bd6b7feea4986a9c` |
| PostgreSQL | `sha256:8abb66b74b99a2690cd0b91a0c100ec5a44b633b71a5f040b0a387b437269913` |
| Redis | `sha256:183e8bb24de63e357462ee61e1e298a30dc8274c08f6920002011f2344711f65` |
| Kafka | `sha256:87e7150f709886e033f10dc3bbeabdd390228145594c81dd17dd5d456c6c2451` |

- 같은 원본 archive를 오프라인으로 읽고 layer whiteout/상속을 반영해 선택한 고지 파일의 최종 존재를 확인했다. Nginx/PG/Redis 각각 `/usr/share/licenses/fds-zlib/README` 5,291 bytes와 `BACKPORT` 124 bytes를 확인했다. Kafka는 LICENSE 14,810 bytes·NOTICE 26,348 bytes·LICENSE-OVERRIDES.txt 315 bytes·DEPENDENCY_OVERRIDES.json 10,543 bytes, resolved JAR 29개와 별도 dependency notice 파일 30개를 확인했다. 실제 비밀/Config.Env는 읽지 않았고 파일을 디스크에 추출하거나 컨테이너를 만들지 않았다.
- 이 확인은 선택 파일의 보존 증거이며 모든 OS/JRE/JAR의 법적 적합성·재배포/라이선스 선택 승인이나 최신 보안 scan이 아니다. 관련 범위는 [후보 관리 기준](CANDIDATE_MAINTENANCE.md)을 따른다. 서비스 호환성/복귀 인수도 남아 있다.
- 다음은 기존 데이터 archive 4개와 비밀 포함 설정 사본을 원본과 다른 새 root 전용 준비 디렉터리에만 풀어 검증용 파일 사본을 구성하는 일이다. 서비스·실제 저장소 복원/metadata/offset 검증은 단계 종료에 모아 수행한다. 이 시점 사본 구성 명령은 사용자 실행 대기다. 이번 로컬 작업은 위 archive 읽기·문서 갱신뿐이며 추가 build/scan·앱/통합 테스트·AWS 조작·커밋/푸시는 하지 않았다.
- 문서 검증: 변경 문서 4개 상대 파일 링크 148개/누락 0, `git diff --check` 통과. 외부 URL/Markdown anchor 자동 검사와 전체 회귀는 하지 않았다.

후속 사용자 실행 결과: `ACCEPTANCE_DIR=/opt/fds-acceptance-kk6PL8oa`, 데이터 archive 4개와 설정/inventory checksum OK, 사본 4개 `DATA_COPY_OK`, 준비 디렉터리 mode 700/owner 0:0 및 `ISOLATED_FILES_PREPARED`를 확인했다. 데이터는 새 준비 경로의 `data/{postgres,redis,kafka,kafka-extra-data}`, 비밀 포함 설정은 `config/`에만 풀었다. 원본 volume/배포 설정·이전 백업은 그대로 보존한다. 이는 파일 사본 준비이며 PostgreSQL/Redis/Kafka 실제 복원 기동/기준값/호환성 검증 결과가 아니다.

다음은 복사한 기존 Compose를 바탕으로 별도 프로젝트 `fds-acceptance-kk6pl8oa`·loopback 포트 19080·새 데이터 bind/비밀 사본만 선택한 메모리 override의 구문 확인이다. Consumer/FDS/알림은 비활성화, pull/restart 금지이며 기존 named volume 선언을 제거한다. `config --quiet`만 안내하며 원격 설정 파일 저장/서비스 기동은 하지 않는다. local CLI가 PATH/확인한 설치 정보에 없어 로컬 Compose 실행은 하지 못했으며 EC2의 실제 config 결과는 사용자 실행 대기다. 전체 회귀/서비스 테스트·AWS 조작·커밋/푸시는 하지 않았다.

후속 사용자 응답으로 EC2 메모리 override의 `ISOLATION_CONFIG_OK`를 확인했다. 별도 프로젝트/loopback 포트·새 데이터 bind/비밀 사본·처리 비활성화 설정의 구문 확인 결과이며 실제 컨테이너 생성/서비스 기동·격리 복원/데이터 정합성 인수는 아니다. override는 표준입력으로만 전달했으므로 재사용 가능한 설정 파일은 아직 저장하지 않았다. 다음은 검증 설정을 파일로 정리하는 범위와 14단계 종료 검증 묶음(구버전 사본 기준 확인 → 후보 호환성 → 복귀 → 앱 전체 회귀)을 사용자에게 확인한 뒤 진행하는 일이다. 실제 EC2 원본 서비스 교체/metadata 승격은 별도이며 이 응답만으로 승인하지 않는다.

## 14단계 교체 전 데이터 volume 백업 생성 — 2026-10-05

후속 사용자 진행 요청으로 [기존 설정·이미지 복귀 자료 준비](DEPLOYMENT_REPLACEMENT.md)를 작성했다. 실제 비밀이 포함되는 설정 사본은 root 전용 새 로컬 폴더에만 보존하도록 범위를 분리했으며 원문 출력/채팅/Git/일반 S3 업로드를 하지 않는다. 아래 후속 사용자 결과로 설정 snapshot과 기존 이미지 save 완료를 확인했다. 현재 후보 적용·서비스 기동/실제 복원·전체 회귀를 시작하지 않았다.

후속 사용자 결과: `ROLLBACK_DIR=/var/backups/fds-rollback-IkCTX2h5`, private-config.tar.gz/old-images.txt checksum 모두 OK, 설정 archive 3,206 bytes/mode 600, `ROLLBACK_CONFIG_OK`를 확인했다. 비밀/토큰/실제 env의 원문은 받거나 저장하지 않았으며 설정 archive는 S3 데이터 묶음과 분리해 EC2 로컬에만 둔다. 기존 이미지 자체의 save·재load/복귀 확인은 아직 미실행이며 다음은 inventory ID/중지 상태를 대조한 뒤 기존 이미지 5개를 별도 archive로 저장하는 일이다. 이 준비를 실제 서비스 복원 인수나 안전한 비밀 외부 보관 완료로 표시하지 않는다.

추가 사용자 실행 결과: 같은 root 전용 디렉터리의 `old-images.tar`에 기존 이미지 5개 저장, 크기 548,211,712 bytes(약 523MiB)/mode 600, checksum OK 및 `OLD_IMAGE_BACKUP_OK`를 확인했다. 실행 명령은 설정/inventory checksum과 컨테이너 exited 상태·현재 이미지 ID의 inventory 일치를 먼저 확인하고 기존 태그로 `docker image save`를 수행한다. `tar -tf`와 `OLD_IMAGE_SHA256SUMS` 확인은 archive 생성/파일 무결성 증거이며 재load·실제 복원/rollback 성공을 의미하지 않는다. 이미지 archive/비밀 포함 설정 사본은 EC2 로컬에만 보관하며 호스트 소실 복구를 완료했다고 주장하지 않는다.

다음 준비는 PC의 새 후보 묶음을 비공개 S3의 별도 새 객체로 전달한 뒤 EC2의 새 staging 디렉터리에서 무결성/native 식별·고지를 확인하는 일이다. 기존 설정/volume에 덮어쓰거나 서비스를 시작하지 않는다. 로컬 전달 후보 `build/deployment/candidate-20261005-091404-6cb40a8e/fds-candidate-deployment.tar.gz`를 다시 읽어 588,033,997 bytes, SHA-256 `eb1fb1f3d95248f84f0208851cf6ae74df1bdb9f2532838f89cd6028b7883508` 일치를 확인했다. 이 시점 후보의 S3 업로드/EC2 전달은 아직 사용자 실행 대기다.

이번 기록 갱신 검증: 문서 3개 상대 파일 링크 139개/누락 0, `git diff --check` 통과. 로컬 후보 파일 hash 확인 외 build/scan·앱/통합 테스트·원격 서비스 조작·커밋/푸시는 하지 않았다. Markdown anchor/외부 링크 자동 검증은 포함하지 않는다.

후속 사용자 확인: 새 후보 파일을 S3에 업로드했다고 응답했다. 안내한 대상 key는 `candidates/2026-10-05-091404-6cb40a8e/fds-candidate-deployment.tar.gz`다. 아직 객체의 실제 key/크기/암호화·EC2 재다운로드 hash를 확인한 출력은 받지 않았으므로 업로드 사용자 확인과 무결성 인수를 구분한다. 다음은 CloudShell에서 공개 차단/객체 크기·AES256 확인 후 15분 GET URL 생성, 이후 EC2 별도 staging 다운로드다. URL/자격 증명은 채팅이나 문서에 기록하지 않는다. 서비스 기동·원본 설정/데이터 교체·통합 테스트는 실행하지 않는다.

사용자가 CloudShell 명령 안내 뒤 다운로드 URL을 복사했다고 응답했다. URL 원문과 자격 증명은 받지 않았으며 객체 검사 출력의 독립 확인으로 확대하지 않는다. 다음 사용자 실행 명령은 `/opt/fds-candidate-XXXXXXXX`의 새 root 전용 staging 디렉터리에만 다운로드하고 고정 SHA-256·gzip 무결성·크기/권한을 확인한다. 원본 배포 디렉터리 추출·Docker load/up·복원·서비스 검증은 포함하지 않는다. 실제 다운로드 결과는 아직 대기이며 이번 에이전트 작업은 문서 갱신과 `git diff --check`만 수행한다(새 상대 링크 없음).

최신 사용자 결과: `CANDIDATE_DIR=/opt/fds-candidate-6tocAQfy`, 후보 archive checksum OK, 588,033,997 bytes/mode 600, `CANDIDATE_DOWNLOAD_OK`를 확인했다. 안내 명령의 고정 SHA-256·gzip 무결성 확인을 통과한 사용자 실행 결과이며 에이전트의 직접 AWS 검사 결과가 아니다. URL 원문은 받지 않았다. 다음은 이 staging 아래 새 root 전용 payload 디렉터리로만 추출하고 내부 checksum 22개/파일 23개를 확인하는 일이다. 현재 Docker image load·원본 배포 설정/volume 변경·서비스 기동·실제 복원/호환성 인수는 하지 않았다.

후속 사용자 결과: `PAYLOAD_DIR=/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm`, 내부 checksum 22개 모두 OK, `PAYLOAD_FILES=23` 및 `CANDIDATE_EXTRACT_OK`를 확인했다. 준비 폴더의 새 root 전용 payload에만 풀었으며 원본 배포 파일/실제 비밀/volume을 변경하지 않았다. 다음은 후보 archive 5개를 기존과 다른 새 태그로 Docker에 load하고 native ID/플랫폼을 기록하는 작업이다. 기존 태그가 이미 있으면 덮어쓰지 않고 중단하며 기존 서비스의 exited 상태도 먼저 확인한다. load는 서비스 기동/원본 데이터 연결이 아니며 native ID의 config/manifest 종류별 대조와 고지 검토·격리 복원 인수는 구분한다. 아직 load 실행 결과는 받지 않았다.

- 사용자 SSM 실행 결과로 `/var/backups/fds-volumes-PHl2UdiL`에 `postgres.tar`·`redis.tar`·`kafka.tar`·`kafka-extra-data.tar` 생성, 4개 checksum OK와 `VOLUME_BACKUP_OK`를 확인했다. 명령은 기존 5개 컨테이너의 exited 상태, 실제 volume mountpoint, 해당 volume을 사용하는 실행 컨테이너 부재를 확인하고 새 디렉터리에 전체 데이터를 tar로 보존한다. 원본/이전 백업 삭제·덮어쓰기·서비스 기동은 포함하지 않는다.
- 앞서 공유된 Kafka 종료 로그에서 broker SHUTDOWN/Raft graceful shutdown completed를 확인했다. 실제 백업은 사용자가 실행했으며 에이전트가 원격으로 직접 재검사한 결과가 아니다. tar 목록 확인과 checksum 재검사는 복원·앱 정합성 인수 또는 S3 외부 보관 성공을 의미하지 않는다.
- 주 data volume 3개 외 Kafka `/var/lib/kafka/data`의 익명 volume도 별도 archive로 보존했다. 실제 DB_PASSWORD bind 및 Kafka secrets/config volume은 이 데이터 archive에 포함하지 않으며 원본 그대로 둔다. 설정·기존 이미지·필요한 비밀의 별도 안전한 보존은 전체 복귀 준비에서 구분한다.
- 사용자 실행으로 같은 백업 디렉터리의 `fds-volumes.tar.gz` 생성과 `BACKUP_BUNDLE_OK`를 확인했다. 크기 9,780,866 bytes, mode 600, SHA-256 `42641b5ea2aabd7c1a5ad64e5c5208b4754dcf4a6fb816483e69f5893464606e`. 입력 4개 checksum 재확인 및 gzip 무결성 검사 경로를 통과했다. 이 묶음은 data archive 4개와 SHA256SUMS만 포함하며 기존 data archive를 그대로 보존한다.
- 다음은 기존 비공개 S3 버킷의 새 backups 객체에 단기 PUT URL로 보관하고 객체 크기/암호화·재다운로드 SHA를 확인하는 일이다. URL/자격 증명은 채팅/Git에 기록하지 않는다. 아직 신규 S3 전송·복원·서비스 호환성/전체 회귀는 미실행이며 후자의 검증은 단계 종료 묶음에서 수행한다.
- 후속 사용자 실행으로 `s3://fds-demo-artifacts-0/backups/2026-10-05/fds-volumes-9828adf8956349bd8ff22e916dc503f8.tar.gz` 업로드 HTTP=200/UPLOAD_OK를 확인했다. 업로드 명령은 위 고정 SHA-256을 재확인하고 AES256/If-None-Match:* 헤더를 사용한다. URL은 공유/저장하지 않는다. 객체의 실제 크기/암호화 및 재다운로드 hash 대조는 아직 미실행이며 다음 작업이다. 업로드 성공을 복원 성공으로 기록하지 않는다.
- 추가 사용자 CloudShell 결과 `PUBLIC_ACCESS_BLOCK_OK`, `BYTES=9780866 ENCRYPTION=AES256`, `OBJECT_METADATA_OK`로 현재 공개 차단 4개 true와 위 신규 객체의 크기/암호화 일치를 확인했다. GET URL 원문은 받거나 저장하지 않았다. 다음은 새 root 전용 경로에 내려받아 원본 묶음 SHA-256·내부 archive 4개 checksum을 대조하는 작업이며 실제 DB/Redis/Kafka 복원/서비스 인수와 구분한다.
- 최종 사용자 실행 결과: `/var/backups/fds-volumes-s3-verify-MAkadg00`의 재다운로드 묶음 SHA-256 OK, 크기 9,780,866 bytes/mode 600, 내부 `postgres.tar`·`redis.tar`·`kafka.tar`·`kafka-extra-data.tar` 모두 checksum OK와 `S3_VOLUME_BACKUP_VERIFY_OK`를 확인했다. 새 검증 폴더에는 wrapper 묶음과 data archive만 풀었고 DB/Redis/Kafka를 기동하거나 실제 volume에 복원하지 않았다.
- 현재 완료 범위는 교체 전 **데이터 백업 생성·외부 보관·파일 무결성 확인**이다. 기존 설정/이미지/필요한 비밀의 안전한 보존과 native 후보 식별, 실제 격리 복원·서비스 호환성/복귀·최종 라이선스/전체 회귀는 별도 인수다. 원본 volume·이전 DB dump·새 백업/검증본은 모두 보존한다. 에이전트는 로컬 문서만 갱신했으며 Git 커밋/푸시·직접 AWS 조작·서비스 기동을 하지 않았다.
- 마무리 문서 5개 상대 파일 링크 218개/누락 0, `git diff --check` 통과. 외부 URL/Markdown anchor 자동 검증·추가 build/scan·앱 테스트는 하지 않았다. 다음은 설정/기존 이미지 복귀 자료 및 후보 native 식별/고지 확인과 원본 비공유 격리 복원 준비이며 실제 서비스 호환성/복귀·전체 회귀는 단계 종료 검증에 모아 수행한다.

## 14단계 후보 유지보수 기준 정리 — 2026-10-05

후속 원격 준비 확인: 사용자가 EC2/SSM 재접속 후 공유한 출력에서 기존 5개 컨테이너는 exited다. PG/Redis exit 0, Kafka exit 143이며 3개 모두 OOM=false. 첨부 Kafka 로그의 broker SHUTDOWN 및 Raft graceful shutdown completed를 확인했다. 복원/데이터 정합성까지 검증한 결과는 아니다. 주 volume은 `fds-demo_postgres-data`·`fds-demo_redis-data`·`fds-demo_kafka-data`이며 Kafka log 목적지는 `/tmp/kraft-combined-logs`다. `/var/lib/kafka/data`의 추가 익명 volume도 존재해 별도 보존 대상으로 취급한다. 사용자 출력의 여유 공간은 24GiB, 크기는 PG 약 71MiB·Redis 28KiB·Kafka 4MiB·추가 data 4KiB다. volume 백업 생성/복원은 아직 미완료이며 다음은 중지 상태를 재확인하고 새 비공개 백업 디렉터리에 원본을 변경하지 않는 복사다. 실제 DB_PASSWORD bind와 Kafka secrets/config volume은 이 데이터 백업과 구분하며 삭제하지 않는다.

- [유지보수/전달 범위](CANDIDATE_MAINTENANCE.md)를 작성했다. 서비스별 공식 공지 추적, 자체 zlib 수동 advisory 매핑, Kafka 29 JAR inventory/lock 관리, vendor 수정 포함 시 공식 이미지 복귀 조건, 배포/재개 직전 재검토 기준을 정리했다. 자동 감시·상시 SLA나 새 보안 예외를 추가하지 않았다.
- Redis 7.4.11의 해당 태그 LICENSE와 공식 버전별 안내, zlib·Apache 2.0·Nginx·PostgreSQL 공식 고지 조건을 조회했다. Redis 7.4의 RSALv2/SSPLv1과 8의 AGPL 선택을 구분한다. 라이선스 선택/상용 재배포를 대신 승인하거나 전체 OS/JRE/전이 의존성의 법적 적합성을 검증했다고 표시하지 않는다. 실제 archive 고지 검토는 최종 전달 전 남는다.
- 교체 문서의 오래된 “소스 커밋 연결 미완료” 현재형을 `758726d`/별도 receipt 완료로 바로잡았다. 원본 후보 묶음·당시 문서는 수정/재압축하지 않았다.
- 이번에는 문서만 변경했다. 이미지 build/scan·단위/통합/Testcontainers/전체 빌드·Git 커밋/푸시·AWS 조회/EC2 기동·서비스 stop/copy·데이터/비밀 변경은 하지 않았다. EC2 실행/SSM 접속 상태는 사용자 확인 대기다. 다음은 실행 중인 서버의 읽기 전용 상태/volume 식별이며 중지 상태라면 임의로 켜지 않는다.
- 문서 확인: 변경 문서 6개 상대 파일 링크 245개/누락 0, `git diff --check`와 새 문서 끝 공백 검사 통과. 웹 조회는 공식 license 문서 확인에 한정했으며 신규 advisory 전체 조사/새 이미지 scan·Markdown anchor 자동 검증은 하지 않았다.

## 14단계 배포 소스 커밋·교체 전 백업 준비 — 2026-10-05

- 배포 소스만 로컬 커밋으로 연결하는 작업이다. GitHub 푸시·AWS/EC2 기동·백업/copy·원본 데이터 변경은 범위에 포함하지 않는다.
- [출처 receipt 스크립트](../scripts/Export-DeploymentSourceReceipt.ps1)는 후보 archive hash와 HEAD에 커밋된 입력을 확인하고, tar에서 구성 6개를 추출해 Git 커밋 archive의 같은 구성과 SHA-256으로 비교한다. recipe/lock/patch/스크립트의 명시적 소스 archive와 별도 JSON receipt를 새 Git 제외 경로에 생성한다. 커밋 전 build를 커밋 후 CI build로 바꾸어 주장하지 않는다.
- 원본 후보 묶음/manifest는 당시 미커밋 상태를 보존한다. exporter의 향후 출력은 미커밋을 무조건 가정하지 않고 별도 source receipt가 필요함을 명시한다. 기존 묶음 재압축·이미지 재build/scan을 하지 않는다.
- [백업 준비 문서](DEPLOYMENT_REPLACEMENT.md)에 저장소별 기준값/복원 판정과 비밀을 출력하지 않는 volume 식별 명령을 작성했다. 정상 종료 후 같은 중단 시점의 3개 저장소 백업이 필요하며 실제 백업·격리 복원은 아직 미실행이다.
- 빠른 검증: exporter 단위 14개/preflight 단위 8개 통과, 변경 스크립트 2개 parser 오류 0, `git diff --check` 통과. 실제 Docker/앱 통합/Testcontainers/전체 빌드·원격 작업은 실행하지 않았다. 마무리 문서 7개 상대 파일 링크 269개/누락 0, 공백 검사 통과. 외부 URL/Markdown anchor는 자동 검증하지 않았다. 로컬 커밋과 실제 receipt 결과는 아래에 기록한다.
- 로컬 소스 커밋 `758726d3d2cde61f924cc40c1d59033f81f2039e` 완료(배포/recipe/문서/스크립트 48파일, 실제 비밀·build 증거 제외). Git index 생성 권한 제한 뒤 승인된 로컬 커밋으로 진행했다. vendored upstream patch의 의미 있는 공백/마지막 빈 줄은 해당 patch에만 whitespace 검사 예외를 적용해 원본 바이트를 보존했다.
- 실제 receipt 실행 성공: 후보 archive SHA `eb1fb1f3d95248f84f0208851cf6ae74df1bdb9f2532838f89cd6028b7883508`, Git 커밋 구성 6개 모두 일치. 출력은 `build/stage14-evidence/source-link-3d2f6381c6374d53acca0e06c0932f87/source-receipt.json`, SHA `88253d647fb0804b3f45573ab96ef2f791f3c2fadd6258beb8e47e1c99efb418`. source archive SHA `5356fd8473bef33702a8ddf03db2fa80bd7e22c73c8eca83e5c2d21d2d2f5f85`도 재확인했다. 지정 root 밖 입력 거부 확인. 생성 디렉터리 권한 제한 뒤 승인된 프로젝트 build 출력에서 성공했다.
- receipt 상태는 `LOCAL_SOURCE_LINK_ONLY_NOT_DEPLOYMENT_ACCEPTED`. 이미지의 새 빌드/scan·원본 archive 재압축·EC2/S3/사용자 데이터 변경 없이 출처만 연결했다. 다음은 후보 유지보수/라이선스 경계 인수와 원격 재개 시 읽기 전용 상태·volume/metadata/offset 확인, 동일 중단 시점 백업 준비다. 서비스 호환성/복귀/전체 회귀는 대단계 종료 검증에 모은다.

## 14단계 clean 앱과 새 전달 후보 준비 — 2026-10-05

- 앱 빌드 입력을 테스트/CI 완료 커밋 `5851f2bb8b93180757467459dbf5a69f33ac4238`과 `git diff --quiet <SHA> -- Dockerfile .dockerignore gradlew gradle/wrapper build.gradle settings.gradle gradle.properties src/main`으로 비교해 차이 없음을 확인했다. 같은 파일들만 `git archive`로 격리 context에 추출해 새 이미지를 만들었다. 미커밋 deploy/실제 env·비밀은 context에 넣지 않았다.
- `docker build --platform linux/amd64 --pull=false --build-arg VCS_REF=<SHA> --tag realtime-transfer-fds:sha-<SHA> <clean context>` exit 0. Dockerfile의 `bootJar`만 1분 2초에 성공했고 앱 서비스/테스트는 실행하지 않았다. 새 Linux/amd64·UID10001·revision 전체 SHA를 확인했다. 기존 local-dirty 이미지/volume을 보존했다.
- 새 앱 archive를 기존 pinned Grype/제한된 일회성 scanner로 검사해 exit 0/Critical 0·High 0·Medium 73·Low 16·Negligible 3, DB valid=true. Docker socket/AWS/앱 비밀은 mount하지 않았고 검사 종료했다. 기존 CI와 같은 소스지만 같은 image bytes·새 CI/전체 회귀 인수라고 기록하지 않는다. [식별값/원본 hash](CANDIDATE_BUNDLE.md)를 확인한다.
- [새 exporter](../scripts/Export-CandidateDeploymentBundle.ps1)는 clean 앱·검사된 인프라 4개 archive/report와 허용 목록 파일만 새 출력으로 묶는다. 앱 입력 tar는 같은 커밋에서 재생성해 checksum을 비교하고 앱 archive의 config/revision/platform/user·보고서/정책·인프라 hash·복사 후 무결성을 확인한다. 실제 env/secrets/credentials·DB 데이터는 포함하지 않는다. 과거 exporter는 보존했다.
- [빠른 검증](../scripts/Export-CandidateDeploymentBundle.Unit.ps1): scan 검증 정상/실패 10개와 안전/위험 config 경로 4개, 총 14개 통과. 최초 검사 정책 파싱은 Grype의 ignore-wontfix가 bool이 아닌 빈 문자열인 점을 수정했다. 경로 fixture의 배열/문자열 연산 우선순위도 보완했다. 제한 환경의 출력 디렉터리 접근 거절 뒤 승인된 생성 범위에서 재실행했다.
- 묶음 status는 `TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`. 앱만 clean 소스에 연결됐고 배포/인프라 recipe·exporter/문서는 미커밋이며 byte/hash로 기록한다. 인프라 재빌드/재scan·새 앱 서비스 기동/통합·전체 clean build·S3 업로드/EC2 load·원격 설정/데이터 변경·커밋/푸시는 하지 않았다. [사용법과 남은 인수](CANDIDATE_BUNDLE.md)를 따른다.
- 다음: 배포/인프라 소스의 커밋 연결과 후보 유지보수/라이선스 인수를 정리한 뒤 교체 전 일관된 DB/Redis/Kafka 백업·격리 사본 준비. 실제 호환성/복귀/앱 전체 회귀는 14단계 종료 검증에서 수행하고 원본 EC2는 그 전까지 교체하지 않는다. 서버의 실제 중지/과금 상태는 이번에 조회하지 않았다.
- 최신 후보 묶음: `build/deployment/candidate-20261005-091404-6cb40a8e/fds-candidate-deployment.tar.gz`, 560.8MiB, SHA-256 `eb1fb1f3d95248f84f0208851cf6ae74df1bdb9f2532838f89cd6028b7883508`. 이미지 5개/허용 파일 23개만 들어 있음을 tar 목록과 manifest로 확인했고 출력 payload checksum 22개/압축 archive hash도 일치했다. `CANDIDATE_BUNDLE_LOCAL_VERIFY_OK`. native Linux import나 압축 묶음 전체를 새 디렉터리에 복원하는 검증은 아직 하지 않았다.
- 문서 갱신 전 생성한 `candidate-20261005-090656-5081a315/`도 그대로 보존하며 최신 전달 후보 대신 사용하지 않는다. 두 묶음의 설정은 같지만 포함 문서의 스냅샷이 다르다. 생성 파일 이름의 시각은 호스트 기준 식별자이며 사용자 시간대를 의미하지 않는다.
- 마무리: exporter 단위 14개/PowerShell parser 2개 오류 0, 변경 문서 8개 상대 파일 링크 283개/누락 0, 새 파일 trailing whitespace·`git diff --check` 통과. 외부 URL/Markdown anchor 자동 검증은 포함하지 않았다. 이번 단위 확인과 이미지 build/scan·패키징 외 앱 통합/전체 회귀는 하지 않았다.

## 14단계 완료·남은 작업 문서 통합 — 2026-10-05

- 사용자 요청으로 [상세 상태 문서](STAGE_14_STATUS.md)의 완료표·파일 역할·최신 보안 후보/구성 확인·남은 순서·증거 보존 위치를 최신화했다. 이전 실패 수치는 당시 기록으로 유지하고 로컬 후보 통과와 실제 EC2 미교체를 구분했다.
- 완료: 기존 EC2 기동/이체·멱등성·FDS/정상 재기동, DB 복원/S3 무결성 확인, 후보 4개 build/짧은 확인·scan gate, Compose 연결/preflight·8개 단위 확인, 교체/복귀 계획 작성. 모두 기존 결과이며 이번 문서 작업에서 재실행하지 않았다.
- 남음: 후보 유지보수/라이선스 인수 → clean 소스·앱 이미지/새 전달 묶음 → 동일 중단 시점 DB/Redis/Kafka 백업 → 단계 종료 검증의 격리 사본 호환성/복귀·전체 회귀 → EC2 교체/인수 → 최소 운영 정책과 14단계 종료·면접 복습. C의 서비스 확인과 전체 회귀는 소단계 중 실행하지 않고 종료 검증 묶음으로 진행한다.
- README와 프로젝트 개요의 오래된 "다음은 zlib/Kafka 보완" 현재형을 최신 상태와 맞췄다. 문서만 수정하며 앱/배포 설정·이미지·AWS/EC2/데이터 변경, 테스트/build/scan·커밋/푸시는 하지 않는다. 다른 PC에는 문서 커밋을 가져와야 반영되며 Git 제외 archive/보고서·비밀·DB 데이터는 별도 전달 대상이다.
- 이번 문서 검증: 변경 문서 4개 상대 파일 링크 188개/누락 0, `git diff --check` 통과. 외부 URL/Markdown anchor 자동 검증은 포함하지 않았다.

## 14단계 후보 구성 연결·교체 준비 — 2026-10-05

- [후보 override](../compose.deploy.candidate.yml)에 검사한 Nginx·PostgreSQL·Redis·Kafka 태그와 pull 금지를 연결했다. 기존 Compose/실제 env·앱·보안·volume·정적 quorum/feature 설정은 보존했다. override 선택은 자동이 아니며 실제 `up`은 실행하지 않았다.
- [후보 manifest](../deploy/candidate-images.json)에 Desktop index/config·archive/보고서 hash를 구분했다. [읽기 전용 preflight](../scripts/Test-DeploymentCandidateImages.ps1)는 현재 Desktop 이미지·플랫폼, 원본 증거 checksum, 보고서 config/DB valid/Critical·High 0을 대조한다. native EC2 import identity나 최신 scan/서비스 인수를 대신하지 않는다.
- 실제 preflight: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-DeploymentCandidateImages.ps1 -DockerPath <Docker executable>` exit 0, 4개 `CANDIDATE_EVIDENCE_OK`/`DESKTOP_CANDIDATE_PREFLIGHT_OK`. 최초 제한 환경에서 native 실행 오류/접근 거절 후 읽기 전용 승인 범위로 재확인했으며 이미지/검사 실패로 해석하지 않는다.
- Compose 확인: example env + 메모리의 가짜 앱 참조/cluster ID로 base 및 base+candidate `config --format json` exit 0. 후보 4개/manifest 일치, 앱·ports·volume·secret 경로·Kafka 설정 등 image/pull 외 전체 서비스/루트 설정 일치. 앱 참조/cluster ID 누락은 각각 거부했다. 실제 env/secrets는 읽지 않았다.
- [빠른 in-memory 단위 확인](../scripts/Test-DeploymentCandidateImages.Unit.ps1): 정상/태그 변경/플랫폼 불일치/이미지 없음/hash 불일치/report config 불일치/High 경고/DB invalid 8개. Docker/서비스를 호출하는 테스트가 아니다.
- [교체·복귀 계획](DEPLOYMENT_REPLACEMENT.md)에 동일 중단 시점의 DB·Redis·Kafka 백업, 별도 Kafka/KRaft/offset 복원, 원본 비공유 격리 사본 인수, metadata 승격 분리와 단순 태그 복귀의 한계를 기록했다. 과거 앱 전용 exporter는 새 후보 묶음으로 사용하지 않는다.
- 다음: 후보 유지보수/라이선스 인수와 clean commit 앱·새 전달 묶음 연결. 실제 Kafka 4.2.2/기존 데이터 사본·rollback 및 전체 회귀는 14단계 종료 검증으로 모아서 진행한다. 이번에 앱 통합/전체 build·새 scan/build·AWS/EC2 작업·백업/volume 변경·커밋/푸시는 하지 않았다.
- 마무리 확인: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-DeploymentCandidateImages.Unit.ps1` exit 0/8개 통과, 새 PowerShell 2개 parser 오류 0. 변경 문서 7개의 상대 파일 링크 249개/누락 0, 새 파일 trailing whitespace 및 `git diff --check` 통과. 외부 링크/anchor의 자동 검증은 포함하지 않는다.

## 14단계 Kafka 4.2.2 보안 후보 구현 — 2026-10-05

- 앞서 제안한 후보 작성·검사에 대한 사용자의 진행 요청 범위로 [별도 4.2.2 후보](../deploy/images/kafka4.README.md)를 구현했다. 실제 EC2/데이터 변경 동의로 확장하지 않았다.
- 공식 Linux amd64 source digest와 기존 검토한 JDK/JRE digest를 고정하고 Jetty 12.0.38/Jackson 2.21.7을 정렬했다. Jetty의 SLF4J2와 기존 1.7 binding 불일치를 짧은 확인에서 발견해 API 2.0.17/Log4j2 2.25.5의 slf4j2 binding을 함께 맞췄다. 원본 legacy binding은 후보 내에서 제거·교체 내역에 기록했다. 기존 3.9.2 후보/증거는 보존했다.
- `docker build --platform linux/amd64 --pull=false --build-context gradle-wrapper=gradle/wrapper --file deploy/images/kafka4.Dockerfile --tag realtime-transfer-fds/kafka:candidate-20261005-4.2.2 deploy/images` 최종 strict lock/checksum build exit 0. 오프라인 JSON/YAML/Blackbird·Jetty/EE10·JLine·단일 로그 제공자·Snappy/Zstd/LZ4 왕복, bash 구문, Java 21.0.12.1/Kafka CLI 4.2.2 확인 통과. broker/listener·storage format은 실행하지 않았다.
- 기존 Grype 정책 그대로 exit 0/Critical 0·High 0·Medium 71·Low 16·Negligible 3, DB valid=true. 예외/ignore/VEX 없이 검사했다. [config/manifest와 원본 hash](STAGE_14_IMAGE_SCAN.md)를 기록했고 build/stage14-evidence/20261005-kafka4/에 별도 보존한다. 29개 JAR inventory/라이선스와 lock/checksum을 이미지에 남겼다. checksum은 첫 HTTPS 관측값이며 독립 서명/바이너리 호환성/운영 승인 보장은 아니다.
- EC2/Compose/volume·비밀·백업·앱 client/테스트 설정은 변경하지 않았다. 앱 통합/전체 build·커밋/푸시는 하지 않았다. 다음은 후보 유지보수 인수·최종 배포 이미지/커밋 연결과 Kafka 백업/교체·rollback 준비다. 기존 KRaft 사본/실제 앱 경로 검증은 14단계 종료에 모아 수행하며 metadata/features 승격은 별도 판단한다.
- 마무리: 문서 11개의 상대 파일 링크 287개/누락 0, 새 후보 파일 trailing whitespace와 `git diff --check` 통과. scanner는 종료/제거되어 실행 목록에 없다. 기존 보고서/archive·후보/사용자 volume은 삭제하지 않았다.

## 이전 작업: 14단계 Kafka major 업그레이드 검토 — 2026-10-05

- 사용자는 major 업그레이드 **검토**에 동의했다. 이번에는 공식 자료/현재 설정을 읽고 방향을 정리했으며 코드·Dockerfile·Compose·의존성 설정이나 EC2/데이터를 변경하지 않았다. 아래는 후보 제안과 검증 계획이지 전환 완료/보안 승인 결과가 아니다.
- [공식 지원 목록](https://kafka.apache.org/community/downloads/)에서 4.3.1과 4.2.2를 확인했다. [4.3.1 의존성](https://raw.githubusercontent.com/apache/kafka/4.3.1/gradle/dependencies.gradle)은 Jetty 12.0.34/Jackson 2.21.2/JLine 3.30.4, [4.2.2 의존성](https://raw.githubusercontent.com/apache/kafka/4.2.2/gradle/dependencies.gradle)은 Jetty 12.0.37/Jackson 2.21.6/JLine 3.30.15다. 지원되는 4.2.2의 최근 보안 패치를 우선 활용하는 후보를 제안한다. 단순히 숫자가 큰 4.3.1을 보안 인수된 이미지로 취급하지 않는다.
- [Jetty 공식 공지](https://jetty.org/security.html)에 따르면 12.0.37도 후속 High 영향을 받으므로 12.0.38 이상 적절한 수정 artifact/BOM 정렬과 새 이미지 검사가 필요하다. 존재/출처·전이 의존성·라이선스·바이너리 확인 전 교체하지 않는다. 4.2.2 원본/보완 이미지의 실제 scan 결과는 아직 없다.
- [공식 upgrade 절차](https://kafka.apache.org/43/getting-started/upgrade/)는 KRaft software/metadata 3.3 이상에서 4.x 전환을 안내한다. 저장소는 3.9.0/정적 quorum/단일 broker 구성이나 실제 EC2 finalized feature 값은 이번에 조회하지 않았다. 현재 cluster ID/node ID/log dir와 정적 quorum을 보존하고 전환 중 dynamic quorum·새 기능을 동시에 활성화하지 않는다. metadata/features 승격은 기능·복구 검증 후 별도 결정이며, 3.9→4.x 사이 metadata 변경이 있으면 단순 이미지 복귀가 불가능할 수 있다. 4.2 자체의 downgrade 설명을 3.9까지의 복귀 보장으로 해석하지 않는다.
- [Java 지원](https://kafka.apache.org/42/operations/java-version/)상 현재 Java 21을 유지할 수 있다. Boot 3.5.16의 공식 BOM은 spring-kafka 3.3.16/kafka-clients 3.9.2다. 앱 client를 임의로 4.x로 강제하지 않고 기존 producer/consumer/admin 경로 호환성을 먼저 검증할 방향이다. 프로토콜 문서상의 호환성을 프로젝트 테스트 통과로 취급하지 않는다. 현재 통합 테스트는 cp-kafka:7.6.1을 사용하므로 단계 종료 인수에서는 선정한 4.x broker를 실제 대상으로 해야 한다.
- 다음 구현 범위: 별도 4.2.2 후보/필요한 Jetty·OS/JRE 보완과 digest/lock 고정 → 짧은 offline 확인·high gate 검사. 데이터 연결·통합 테스트는 이번에 실행하지 않고 14단계 종료에 모은다. 실제 전환 전 Kafka volume의 일관된 별도 백업/복원과 격리 사본 호환성·rollback 인수가 필요하다. PostgreSQL dump만으로 Kafka topic/offset을 복구할 수 없다. 단일 broker이므로 실제 교체에는 중단 시간이 필요하다.
- 읽기 전용 확인 중 sandbox 네트워크 거절은 승인된 공식 HTTPS 조회로 재확인했다. 파일 변경은 검토 결과 문서 기록뿐이며 이미지 build/scan·앱 테스트·AWS 명령·커밋/푸시는 하지 않았다.
- 문서 확인: `git diff --check` 통과, 변경 문서 3개의 상대 파일 링크 138개/누락 0. 외부 링크/anchor 자동 검증은 포함하지 않는다.

## 14단계 Kafka Java 의존성 부분 보완 — 2026-10-05

- [후보](../deploy/images/kafka.README.md)에서 Jackson/Netty/JLine/ZooKeeper/Plexus 및 전이 의존성을 정렬했다. ZooKeeper의 SLF4J 2 요구에 맞춰 API/binding을 함께 갱신하고 전이 Logback 중복을 제외했다. 같은 이름의 다른 group artifact는 좌표로 구분한다.
- 별도 resolver/strict lock/checksum과 44개 JAR inventory·라이선스 텍스트 보존을 추가했다. 최종 후보 build exit 0, 짧은 offline library smoke와 Kafka CLI/스크립트 확인 성공. 실제 broker나 앱 통합 테스트는 아니다.
- 기존 Grype 정책 그대로 exit 2/Critical 0·High 2·Medium 74·Low 16·Negligible 3, DB valid=true. 남은 Jetty 두 매칭·checksum·한계는 [검사 기록](STAGE_14_IMAGE_SCAN.md)에 남겼다. 공개 9.4 수정 artifact 부재/지원 종료로 단순 버전 교체를 멈추고 지원 계열 전환 또는 backport 방식 선택이 필요하다. gate/ignore 예외는 없다.
- EC2/Compose/데이터/비밀/백업을 변경하지 않았고 앱 통합 테스트·전체 build·커밋/푸시는 하지 않았다. 원본 증거는 build/stage14-evidence/20261005-kafka-java/에 기존 결과와 구분해 보존한다.
- 마무리 확인: 문서 10개의 상대 파일 링크 260개/누락 0, 새 후보 소스 trailing whitespace 검사와 `git diff --check` 성공. 일회성 scanner는 종료/제거되어 실행 목록에 없다. 추가 서비스/앱 테스트는 실행하지 않았다.

## 이전 작업: 14단계 Kafka OS·JRE 부분 보완 — 2026-10-05

- 사용자 빠른 진행 요청에 따라 [Kafka 후보](../deploy/images/kafka.Dockerfile)를 작성했다. 공식 3.9.2 배포본/설정 경로/라이선스를 유지하고 검토한 Temurin 21 Noble로 runtime을 바꿨다. 이전 CDS archive 2개와 launch의 해당 옵션만 제거했으며 Java JAR·metadata.version·실제 Compose는 그대로다. [빌드/범위](../deploy/images/kafka.README.md)를 참고한다.
- `docker build --platform linux/amd64 --pull=false --file deploy/images/kafka.Dockerfile --tag realtime-transfer-fds/kafka:candidate-20261005-os-jre deploy/images` exit 0. 내부 `bash -n`과 UID 1000의 오프라인 Java 21.0.12.1/Kafka CLI 3.9.2 확인 성공. 이는 broker 서비스/저장소 호환성 테스트가 아니다.
- 기존 Grype/DB valid=true/빈 ignore/only-fixed=false/high gate 검사 exit 2, Critical 1/High 20/Medium 85/Low 17/Negligible 3. 이전 공식 3.9.2의 15/108에서 감소했고 남은 Critical/High는 모두 Java 21매칭이다. [새 결과·checksum](STAGE_14_IMAGE_SCAN.md)을 보존한다. gate 통과나 배포 완료로 기록하지 않는다.
- 다음은 Jackson·Jetty·Netty·JLine·ZooKeeper·plexus-utils의 정렬된 수정 의존성/배포 구성 보완이다. 실제 artifact·전이 의존성·LICENSE와 바이너리 호환성을 확인해야 한다. EC2/volume/비밀/백업·앱 코드·CI 정책을 변경하지 않았고 앱 통합/전체 build·커밋/푸시는 실행하지 않았다.
- 문서 10개의 상대 파일 링크 243개/누락 0, `git diff --check` 성공. 후보 읽기 전용 파일 조회와 scanner의 일회성 컨테이너는 종료했고 현재 실행 목록에 없다. 원본/새 보고서를 덮어쓰거나 volume을 삭제하지 않았다.

## 14단계 zlib backport 후보 — 2026-10-05

- 공식 1.3.2 tarball+gzip 수정 6개와 자체 Linux/musl errno include-order 수정 1개를 `fds-zlib`로 패키징했다. [빌드 명령](../deploy/images/README.md), [출처·검증](../deploy/images/zlib/README.md), [검사 증거](STAGE_14_IMAGE_SCAN.md)에 기록한다. 버전 이름 조작/ignore/VEX/서명 우회를 하지 않았다.
- 세 기반의 Docker build exit 0. build-time upstream static/shared/64-bit `make check`, 원본 exit 42·수정본 exit 0 nonblocking stale-pointer 회귀와 최종 libz 패키지 소유권을 확인했다. 첫 시도는 입력이 모두 버퍼링되어 실패했고 1MiB 재현 입력으로 수정했다. 후속 회귀가 errno include 순서 문제를 드러내 로컬 patch를 추가했고, 서명 index 생성 전 공개키 신뢰 등록 순서도 수정했다. 전체 exploit/fuzz 검증은 아니다.
- 동일 Grype 0.118.0/pinned digest/DB valid=true/빈 ignore/only-fixed=false/high gate로 3개 archive 검사: 모두 exit 0, Critical 0/High 0/Medium 3, Redis만 Low 2. 자체 `fds-zlib`는 vendor advisory/CPE 식별 공백이 있을 수 있으므로 매칭 0을 보안 인수 완료로 처리하지 않는다. patch/회귀 근거와 유지보수 정책을 함께 검토해야 한다. Kafka 기존 실패로 전체 배포 기준도 아직 충족하지 않는다.
- 원본 archive·JSON은 Git 제외 `build/stage14-evidence/20261005-zlib-backport/`에 보존한다. 전체 clean 전 별도 보존 필요. 앱 서비스/데이터 컨테이너 기동·Testcontainers·전체 build·EC2/Compose/비밀/백업 변경·커밋/푸시는 하지 않았다. Kafka 3.9.2의 공식 dependency map/컨테이너 정의도 확인했으나 broker를 변경하지 않았다.
- 마무리: 문서 9개의 상대 파일 링크 227개/누락 0, `git diff --check` 성공. backport scanner 컨테이너 3개는 종료/제거되어 실행 목록에 없다. `.gitattributes`의 LF 규칙을 유지하고 upstream diff의 의미 있는 space-only context에만 whitespace 예외를 한정했다. 추가 앱 테스트는 실행하지 않았다.

완료 시각 기반 관측 집계이며 과거 판단 자동 재계산·DB 이력 재구성은 하지 않는다. 시간·이력 정책은 [FDS 집계 계약](FDS_AGGREGATION.md), 기간 초과와 복구 제한은 [복구 정책](FDS_RECOVERY.md)을 따른다.

## 14단계 수정 가능한 OS 패키지 보완 — 2026-10-05

- 다음 작업 요청에 따라 [Nginx/Redis 보안 후보](../deploy/images/README.md)를 작성했다. 공식 기반의 amd64 digest를 고정하고 pcre2 10.49-r0, libcrypto3/libssl3 3.3.7-r2를 정확한 버전/서명 검증으로 설치했다. 최종 Docker build 두 개 exit 0. 첫 Nginx build의 apk info 출력 비교 실패를 설치 버전 제약으로 보완했다. 별도 디렉터리 생성은 sandbox 접근 거절 뒤 승인된 프로젝트 내부 생성으로 완료했다.
- 기존 scanner/정책/DB valid=true로 archive를 검사해 Nginx pcre2 High 1매칭과 Redis OpenSSL High 6매칭 제거를 확인했다. 최종 Critical/High는 각각 0/1이며 둘 다 zlib CVE-2026-85091로 exit 2다. 전체 gate 실패를 유지한다. source.target.imageID로 config와 archive/checksum을 대조했고 [검사 결과](STAGE_14_IMAGE_SCAN.md)에 build index/config/원본 hash를 기록했다.
- zlib 공식 CVE 수정 커밋 df84af25dc1942490e1d1c899a07619152a46148을 확인했다. Alpine 3.21/3.23/3.24 package 정의는 아직 1.3.2-r0로, 업스트림 수정 부재와 배포판/보고서 수정 버전 부재를 구분했다. 후속 backport 패키징과 검증이 필요하다. Kafka 3.9.2 공식 source 의존성도 보고서의 오래된 Java 버전과 일치한다. zlib/Java JAR 수정·gate/ignore/VEX 예외는 적용하지 않았다.
- 원본 증거는 Git 제외 build/stage14-evidence/20261005-os-patches/에 보존했다. scanner 2개 종료/제거 확인. 서비스 통합 테스트·전체 clean build·기존 데이터 연결·EC2/Compose 교체·prune·커밋/푸시는 하지 않았다. 소단계 취약점 검사이며 애플리케이션 통합 검증은 대단계 종료에 모은다. `git diff --check` 통과, 관련 문서 9개 상대 파일 링크 219개/누락 0개를 확인했다. 외부 링크/anchor 자동 검증은 포함하지 않는다.

## 14단계 상세 현황·남은 작업 문서화 — 2026-10-05

- 사용자 요청으로 [14단계 상세 진행 정리](STAGE_14_STATUS.md)를 작성했다. 목적·구조·파일별 역할·기능 활성화·비밀 관리·실제 이체/FDS 결과·정상 재기동·DB 복원/S3 검증·오류 해결·이미지 검사와 한계를 설명하고 남은 작업 A~F의 순서와 완료 기준을 구분했다. 이는 새 단계 번호나 전체 완료 선언이 아니다.
- README/프로젝트 개요/배포 안내에 연결하고 오래된 현재 요약의 첫 기동 대기·후보 검사 미실행 표현을 정정했다. 과거 날짜별 실행 이력은 보존한다. 현재 미해결은 인프라 보안 대응·최종 이미지/커밋 연결·교체/rollback·운영 정책·대단계 종료 검증/복습이다.
- 이번 작업은 문서만 변경했다. 앱/Compose/보안 정책·EC2·DB·S3·실제 비밀을 변경하지 않았고 새 이미지 검사·통합 테스트·전체 빌드·커밋/푸시는 실행하지 않았다. `git diff --check` 통과, 관련 문서 8개의 상대 파일 링크 203개/누락 0개를 확인했다. 완료 표·로드맵·다음 작업을 대조했으며 링크 검사는 외부 URL 응답이나 Markdown anchor 자동 검증을 포함하지 않는다.

## 14단계 공식 패치 후보 검사·대응 범위 확인 — 2026-10-05

- 사용자 다음 단계 요청으로 공식 image 카탈로그와 registry의 같은 서비스 계열 후보를 조회했다. 초기 sandbox 소켓 접근 거절 뒤 승인된 읽기 전용 조회로 Nginx 1.30.5/PostgreSQL 16.15/Redis 7.4.11/Apache Kafka 3.9.2의 Linux amd64 child digest를 확인했다. EC2/사용자 volume에 연결하거나 Compose를 바꾸지 않았다.
- Grype 0.118.0/같은 최신 DB valid=true/빈 ignore/only-fixed=false/high gate로 후보 7개를 검사했다. Critical/High는 Nginx Debian 18/115, PostgreSQL bookworm 28/105, Redis bookworm 8/63, Kafka 3.9.2 15/108, Nginx Alpine slim 0/2, PostgreSQL Alpine 0/1, Redis Alpine 0/7이다. 모두 exit 2로 검사 완료/gate 실패였다. 최신 공식 태그라고 통과를 가정하지 않는다.
- [후보 검사 결과](STAGE_14_IMAGE_SCAN.md)에 7개 source digest/원본 hash/남은 항목/공식 근거를 기록했다. PostgreSQL Alpine의 남은 High는 수정 후보가 보고서에 없는 zlib CVE-2026-85091이다. 공식 CVE API/업스트림 최신 v1.3.2 조회를 대조했고 실제 호출 도달 가능성은 미확인이다. Nginx pcre2·Redis OpenSSL은 fixed 후보가 있고 Kafka에는 base 외 Netty 등 Java 매칭도 남는다. Debian의 no-dsa/wont-fix 정책과 scanner 심각도 차이를 모든 오탐으로 단정하지 않는다.
- 후보 scanner 7개는 종료됐고 기존 보고서를 덮어쓰지 않았다. 앱 통합 테스트/전체 build·새 서비스 이미지 build·CI/Compose/ignore/gate 수정·EC2 교체·사용자 데이터/비밀/S3/백업 변경·prune·커밋/푸시는 하지 않았다. 다음은 자체 패치 이미지 유지/다른 지원 계열 검토와 수정본 없는 항목의 대응 방향을 사용자와 정하는 작업이다. 자동 예외나 major 전환을 하지 않는다. 문서 diff/상대 링크를 확인한다.

## 14단계 Docker 복구 후 배포 이미지 보안 검사 완료 — 2026-10-04

- 사용자 요청으로 전용 Linux 캐시의 `grype --config /config/grype.yaml db update`를 재개했고 exit 0/최신 업데이트 성공을 확인했다. 같은 scanner/정책으로 앱 archive와 인프라 4개 registry digest를 순차 검사했다. 5개 모두 DB v6.1.10/built=2026-10-04T08:11:47Z/valid=true다. 이전 read-only 오류는 이번 실행에서 재발하지 않았다.
- 실제 Critical/High 매칭은 앱 0/0(exit 0), Nginx 0/5, PostgreSQL 6/65, Redis 12/51, Kafka 10/109(인프라 각각 exit 2)다. 모든 검사는 완료됐지만 배포 묶음 전체 high gate는 실패다. 앱에도 Medium 이하가 남아 있고 실제 공격 가능성/중복 제거된 독립 취약점 수를 입증한 것은 아니다. PostgreSQL/Kafka 기반 Alpine 3.20.3 EOL 경고도 있었다.
- 콘솔 Packages=0은 없는 최상위 artifacts 필드에서 만든 잘못된 요약이며 전체 검사 패키지 수가 아니다. 완료 JSON의 matches/DB valid를 별도로 재집계하고 원본 SHA-256을 확인했다. [배포 이미지 검사 결과](STAGE_14_IMAGE_SCAN.md)에 정책·대상 digest·원본 보고서 hash·매칭/공식 공지·한계를 기록했다. 원본은 build/stage14-evidence/20261004-f11b72d8/reports/*-after-move.json에 보존했고 이전 실패 보고서는 덮어쓰지 않았다.
- 이번 scanner 컨테이너 5개는 종료/제거되고 후속 ps에 남아 있지 않다. 검사 도구의 전용 캐시와 증거는 유지한다. 앱/CI/Compose 버전·ignore/gate·EC2 실행 서비스·사용자 데이터·비밀·S3/백업은 변경하지 않았다. 앱 통합 테스트/전체 build·prune·커밋/푸시는 하지 않았다. 다음은 같은 major/데이터 호환성을 고려한 후보 선정·고정 digest 검사이며 원격 교체는 별도다. 문서 diff/상대 링크를 확인한다.

## 14단계 실제 보안 검사 중 PC Docker 저장소 오류 — 2026-10-04

- 사용자가 Docker 공식 Disk image location 이동을 수행했다. 후속 읽기 전용 조회에서 D:/DockerData/DockerDesktopWSL/disk/docker_data.vhdx(약 11.6GiB)와 main/ext4.vhdx(약 0.09GiB), 기존 C 데이터 VHD 경로 부재, C 여유 11.82GiB/D 여유 641.00GiB, Docker Server 29.6.2 응답을 확인했다. 기존 프로젝트 PostgreSQL/Redis/Kafka named volume과 검사 전용 cache volume은 목록에 남아 있고 로컬 Compose 컨테이너 4개는 Exited 상태다. 데이터 내용의 무결성·Docker 저장소 쓰기 정상성·scanner 성공까지 검증한 것은 아니다. 임의 삭제/정리·로컬 인프라 재기동·검사 재실행·EC2 변경은 하지 않았다. 문서 갱신 뒤 git diff --check를 수행했다.
- 후속 Docker 재시작에서 사용자가 WSL 목록 조회 timeout을 보고했고 이후 Docker 기동을 확인했다. 읽기 전용 조회에서 Server 29.6.2는 응답했고 이전 scanner 컨테이너는 목록에 없었다. 같은 Linux 전용 캐시의 DB update를 재시도했으나 약 67초 후 read-only file system/meta.db 쓰기 오류로 exit 125였다. 첫 재시도의 /tmp 권한 오류는 검사 컨테이너 tmpfs mode=1777 지정으로 보완했으며 앱/EC2 설정은 바꾸지 않았다. 재시도 컨테이너 fds-stage14-db-retry-f11b72d8은 후속 ps에서 Up으로 표시되어 정상 종료를 단정하지 않는다.
- PC Get-Volume 실제 조회는 C=216.9GiB/여유 0.00GiB, D=931.5GiB/여유 653.1GiB였다. Docker 가상 디스크 C:/Users/jws02/AppData/Local/Docker/wsl/disk/docker_data.vhdx(12414091264바이트)도 확인했다. C 공간 부족은 반복 쓰기 오류의 유력한 원인이지만 Docker 내부 파일시스템 손상 여부까지 확정한 것은 아니다. 추가 검사를 중단하고 사용자가 C 여유 공간을 확보한 뒤 재시작/진단하도록 안내한다. 파일/VHD/volume 삭제·prune·강제 종료·초기화·호스트 재부팅은 실행하지 않았다. 취약점 DB 준비/5개 이미지의 보안 판정은 여전히 미완료다.
- 앱 scanner를 실제로 실행했으나 최초 Windows bind 캐시의 DB 준비가 지연되어 결과가 나오지 않았다. 진행 중 다운로드 파일은 약 3.19GB까지 증가했고 OOM=false/CPU 사용을 확인했다. 재사용 가능한 기존 Grype 캐시를 찾지 못해 새 검사 전용 Linux volume fds-stage14-grype-db-f11b72d8을 만들고 UID 10001/0700으로 준비했다. 사용자 앱/DB/Redis/Kafka volume은 변경하지 않았다.
- 공식 DB index 조회는 schemaVersion=v6.1.10/built=2026-10-04T08:11:47Z/checksum=2bd87418b8877e75d07351ef8daa9636ef98d69e09e0f69a15ae9c191e895d39다. 이는 배포 메타데이터 확인이며 다운로드된 DB valid/gate 성공은 아니다.
- Linux cache 업데이트는 downloaded DB activation 실패/SQLite disk I/O error (778)/read-only file system으로 exit 1이었다. Docker도 /var/lib/desktop-containerd/daemon/io.containerd.metadata.v1.bolt/meta.db에 read-only file system을 보고했다. 증거는 PC Docker 실행 환경의 오류이며 EC2 장애나 특정 이미지의 취약점 실패를 의미하지 않는다. 근본 원인은 아직 확정하지 않았다. PC D 드라이브 여유는 약 644GiB였지만 Docker VM 내부 저장소/파일시스템 정상성을 증명하지는 않는다.
- 검사 전용 컨테이너 fds-stage14-scan-app-f11b72d8/fds-stage14-db-native-f11b72d8만 stop 요청하고 로컬 배치 실행을 종료했다. stop 명령은 이름을 반환했으나 후속 ps에는 여전히 Up이 남아 엔진 상태를 정상으로 단정하지 않는다. 앱 scanner 호출의 최종 exit는 125였고 app.json은 유효한 완료 보고서가 아니다. 출력된 PACKAGES=1은 null 배열 요약의 잘못된 표시이며 실제 검사 패키지 수가 아니다. Nginx/PostgreSQL/Redis/Kafka 검사는 시작하지 못했다. 5개 모두 보안 판정은 미확인이다.
- 사용자 전체 Docker 엔진 재시작/컨테이너 정리·삭제·prune·volume 삭제·캐시 무시/gate 완화는 하지 않았다. 원본 전달 묶음·새 검사 자료·S3 백업·EC2 데이터는 보존했다. 다음은 사용자가 다른 로컬 컨테이너 영향 여부를 확인해 PC Docker Desktop을 재시작한 뒤 동일 대상/설정으로 재시도하는 작업이다. EC2 이미지 교체/서비스 중지·통합 테스트/재빌드·커밋/푸시는 하지 않았다.

## 14단계 배포 이미지 보안 검사 시작 — 2026-10-04

- 사용자 다음 작업 요청에 따라 실제 검사를 시작했다. 공식 anchore/grype v0.118.0의 registry index는 8a93fc48da96bd6ec5981279d099b69de11541dc68fdf222fb9161f8ff284af7이고 Linux/amd64 manifest 461c87fefcd20d133f4d99db4623608637eecb439045f9fc8d6eebbb4149e766을 지정해 도구를 내려받았다. version은 0.118.0/linux/amd64다. 외부 문서 최신 CLI는 0.119.0 기준이므로 실제 실행 도구 버전을 별도로 확인했다.
- 기존 전달 묶음의 SHA-256 bca0193d29b1e8902ed4df38630f494d54693f0605d86689aa22bafc36926ee5를 재확인한 뒤 새 Git 제외 경로 build/stage14-evidence/20261004-f11b72d8/source에 app-image.tar(185893376바이트)만 추출했다. 초기 제한 환경의 폴더 생성 거절 후 승인된 범위로 새 경로를 준비했다. 기존 전달 파일을 덮어쓰지 않았다.
- 실제 검사 컨테이너는 PC Docker에서 UID 10001/read-only/cap-drop ALL/no-new-privileges/2GiB/2CPU 제한으로 실행한다. 읽기 전용 앱 archive와 프로젝트 Grype 설정, 쓰기 가능한 전용 보고서/DB 캐시만 mount하며 Docker 소켓·AWS/앱 자격 증명을 전달하지 않는다. .github/grype.yaml의 ignore 없음/only-fixed false/DB 자동 갱신·나이·갱신 확인 필수/high gate를 사용한다.
- 앱 docker-archive 검사 후 기록한 인프라 4개 registry digest를 linux/amd64로 검사하는 명령이 실행 중이다. 현재 첫 앱 scanner 실행과 새 DB 다운로드를 확인했으며 아직 통과/실패 결과를 확정하지 않았다. 실제 scanner 실행은 애플리케이션 통합 테스트·재빌드·EC2 서비스 재기동과 구분한다. 원격 변경·비밀 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 실행 이미지 식별 확인 — 2026-10-04

- 사용자가 실행 중인 컨테이너의 .Image에서 image ID/RepoDigests/platform과 앱 revision을 조회했다. 5개 모두 linux/amd64다. 앱 manifest/image ID는 기존 전달 값 23c5c923...이고 revision=local-dirty다. Nginx 0985e772..., PostgreSQL 5660c2cb..., Redis 02419de7..., Kafka fbc7d7c4...의 전체 값은 [배포 안내](EC2_DEPLOYMENT.md)에 기록했다. clean CI SHA 이미지로 표시하지 않는다.
- 최초 조회 서식이 .Config.Labels의 존재를 가정해 PostgreSQL/Redis에서 template parsing error가 났다. 서비스 장애가 아닌 조회 서식 오류이며 이 두 이미지에 대해서만 Labels 없는 서식으로 재조회하여 성공했다. 파일/이미지/서비스 설정은 수정하지 않았다. 전체 inspect의 환경변수나 비밀은 출력하지 않았다.
- 로컬 Docker 버전 읽기 전용 진단은 제한 환경에서 실행 접근 거절 후 승인된 실행으로 Server 29.6.2를 확인했다. 엔진 꺼짐이나 EC2 오류로 해석하지 않는다. 기존 13단계의 Linux Grype 0.118.0/명시적 ignore 없음/high gate 방법을 읽었으며 scanner 컨테이너 기동·새 이미지 검사·pull·재빌드·통합 테스트는 아직 하지 않았다.
- 다음은 앱 clean CI provenance와 배포 이미지의 새 보안 검사 결과를 정리하는 작업이다. digest 기록만으로 공급망 서명/취약점 통과를 주장하거나 DB/Redis/Kafka 버전을 임의 교체하지 않는다. 문서만 갱신했으며 git diff --check/상대 링크를 확인한다. 원격 직접 실행·비밀 조회·커밋/푸시는 하지 않는다.

## 14단계 사용자 디스크·비밀 파일 권한 확인 — 2026-10-04

- 사용자 EC2 df 결과: /dev/root 29G/Used 4.6G/Avail 24G/Use 17%. docker system df는 Images 6/active 5/1.729GB, Containers 5/active 5/655.4kB, Local Volumes 6/active 6/1.27GB, Build Cache 0이다. 조회 시점의 사용량이며 장기 증가율·모든 volume의 용도·최대 부하 여유를 검증한 것은 아니다. prune/삭제를 실행하지 않았다.
- stat 실제 출력: deploy/secrets와 deploy/credentials 모두 700/0:0, secrets의 DB_PASSWORD·DEMO_READER_TOKEN_SHA256·DEMO_OPERATOR_TOKEN_SHA256 세 파일은 400/10001:10001, credentials의 reader.token/operator.token은 600/0:0이다. 계획한 mode/소유권과 일치하므로 수정하지 않았다. 파일 내용은 조회/공유하지 않았다. root/Docker 관리자의 접근까지 막는 보장은 아니다.
- 다음은 실행 중인 5개 컨테이너의 실제 image ID에서 RepoDigests/platform/revision만 읽어 앱 provenance와 인프라 식별값을 기록하는 작업이다. 전체 inspect의 환경변수/비밀을 출력하거나 이미지 pull/교체/서비스 재기동은 하지 않는다. 새 보안 검사·clean CI SHA 이미지 전달은 별도 미완료다.
- 문서만 갱신했다. git diff --check/문서 상대 링크 확인을 수행하며 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀 조회·커밋/푸시는 하지 않는다.

## 14단계 사용자 S3 백업 재다운로드 무결성 확인 — 2026-10-04

- 사용자가 GET presigned URL로 S3 객체를 새 root 전용 경로 /var/backups/fds-s3-verify-2yHvmZRQ/fds-demo.dump에 내려받았다. 실제 출력은 fds-demo.dump: OK, DUMP_BYTES=28237/MODE=600, S3_BACKUP_VERIFY_OK다. 원본 SHA256SUMS와 일치하고 pg_restore --list 명령이 정상 종료한 경로다.
- 사용자 출력 SHA-256은 d7a20af56d99ac857a6f7efe72e50ce1affca66a2c755f930155b1d7c11e9a93이다. 대상은 아래 fds-demo-artifacts-0/backups/2026-10-04/fds-demo-f901d47c379f46feb649123abb039263.dump다. 버킷 공개 차단·객체 크기/AES256·업로드·재다운로드 바이트 일치/형식 확인까지 사용자 실행으로 확인했다. 백업 본문/URL/자격 증명은 공유하지 않았다.
- 이 파일은 앞서 같은 PostgreSQL 서버의 새 DB 복원에서 선택한 조회 기준이 일치한 백업과 바이트가 같다. 재다운로드 파일로 새 DB 복원을 다시 실행하거나 독립 서버·전체 시스템 재해 복구/Redis/Kafka 복원을 검증한 것은 아니다. 원본 DB·원본 백업·재다운로드 검증 경로·시험 DB·S3 객체는 보존한다. 보관 기간/정리 정책은 남는다.
- 다음은 EC2의 디스크/Docker 사용량과 비밀 디렉터리/파일 mode·소유권만 읽기 전용으로 확인하는 작업이다. 파일 내용 조회·데이터 삭제·이미지 prune은 하지 않는다. 문서 변경의 git diff --check/상대 링크 확인만 수행하며 로컬 통합 테스트/전체 빌드·원격 직접 실행·커밋/푸시는 하지 않는다.

## 14단계 사용자 S3 백업 메타데이터 확인 — 2026-10-04

- 사용자가 PC의 head-object 조회 결과가 기대값과 같다고 확인했다. 대상은 아래 업로드 객체이며 ContentLength=28237/ServerSideEncryption=AES256이다. 전체 원문 대신 사용자 일치 확인에 근거한다. 백업 내용 자체는 조회/공유하지 않았다.
- 다음은 동일 객체의 900초 GET presigned URL로 EC2의 새 root 전용 임시 경로에 내려받아 원본 SHA256SUMS와 비교하고 pg_restore --list로 읽을 수 있는지 확인하는 작업이다. 원본 DB/백업/시험 복원 DB를 덮어쓰지 않는다. 다운로드·checksum/list 확인은 아직 수행하지 않았다.
- 문서만 갱신했으며 로컬 통합 테스트/전체 빌드·AWS 직접 로그인·비밀/백업 원문 조회·원격 변경·커밋/푸시는 하지 않았다.

## 14단계 사용자 S3 백업 업로드 결과 — 2026-10-04

- 사용자가 CloudShell SDK 준비 후 새 객체의 900초 PUT presigned URL을 생성하고 EC2 SSM에서 기존 백업의 checksum check OK 뒤 업로드했다. 사용자 실제 출력은 HTTP=200/UPLOAD_OK이며 객체는 s3://fds-demo-artifacts-0/backups/2026-10-04/fds-demo-f901d47c379f46feb649123abb039263.dump다. URL 원문/자격 증명/백업 내용은 문서에 저장하지 않는다.
- 업로드 요청은 x-amz-server-side-encryption=AES256 및 If-None-Match=*를 포함했다. 버킷 수준 설정과 PUT 응답 확인이며 저장된 객체의 실제 암호화/크기·재다운로드 체크섬/복원 성공은 아직 미확인이다. URL 생성만으로 발급자의 PUT 권한을 검증했다고 주장하지 않는다.
- 다음은 사용자 PC의 head-object 조회로 ContentLength=28237/ServerSideEncryption=AES256을 확인한 뒤 별도 경로 재다운로드 무결성을 확인하는 작업이다. 원본 DB·EC2 백업·복원 시험 DB를 보존하며 공개 설정·EC2 역할 권한 확대·자동 덮어쓰기/삭제는 진행하지 않는다. 보관 기간/정리 정책은 남는다.
- 문서만 갱신했다. 로컬 통합 테스트/전체 빌드·AWS 직접 로그인·비밀/백업 원문 조회·원격 변경·커밋/푸시는 하지 않았다.

## 14단계 외부 백업 버킷 설정 확인 — 2026-10-04

- 사용자가 PC의 fds-demo-ssm/ap-northeast-2로 fds-demo-artifacts-0의 get-public-access-block/get-bucket-encryption을 조회했다. 실제 출력은 BlockPublicAcls/IgnorePublicAcls/BlockPublicPolicy/RestrictPublicBuckets 모두 true, 기본 SSEAlgorithm=AES256이다. 버킷 수준 설정 확인이며 객체 업로드·실제 객체 암호화·재다운로드/복원을 확인한 것은 아니다.
- 다음은 CloudShell의 기존 SDK로 해당 버킷의 새 backups/ 객체에 한정된 짧은 수명 PUT presigned URL을 준비하는 방법이다. EC2 역할의 S3 권한 확대·장기 키·공개 설정을 추가하지 않는다. CloudShell 준비/URL 발급/업로드는 아직 하지 않았다. URL은 전달 권한이므로 채팅/Git/로그에 저장하지 않는다.
- 문서만 갱신했다. 로컬 통합 테스트/전체 빌드·AWS 직접 로그인·비밀/백업 원문 조회·원격 변경·커밋/푸시는 하지 않았다.

## 14단계 사용자 PC SSM 포워딩 확인 — 2026-10-04

- 사용자가 fds-demo-ssm 프로필/ap-northeast-2의 IAM 사용자 임시 로그인 성공을 제공했다. 에이전트 실행 환경의 조회는 해당 프로필을 찾지 못해 실패했으며 사용자 로그인 실패나 IAM 권한 거절로 해석하지 않는다. 이후 사용자 PC에서 조회한 대상 instance ID는 i-0f6f1baf5e90a11f3이다. 로그인 URL/자격 증명/실제 토큰은 문서에 저장하지 않는다.
- 사용자가 AWS-StartPortForwardingSession으로 PC 18080 → EC2 8080을 연결해 Port 18080 opened/Waiting for connections 출력을 제공했다. 후속 PC 브라우저 http://127.0.0.1:18080/actuator/health의 실제 응답은 status=UP, groups=liveness/readiness다. 터널과 익명 health 경로 확인이며 PC의 인증된 readiness/API 호출 성공이나 공개 HTTPS 배포를 주장하지 않는다.
- 보안 그룹 인바운드·IAM 정책·장기 Access Key·원격 설정을 추가하지 않았다. 터널 종료는 EC2 중지가 아니며 EC2의 실행 비용은 별도로 관리한다. 사용자가 기존 버킷 fds-demo-artifacts-0을 외부 백업 보관 후보로 제공했다. 다음은 공개 차단/기본 암호화 조회와 전달 방법 확인이다. 업로드/권한 확대는 진행하지 않았으며 현재 백업은 여전히 같은 EC2 디스크다.
- 이번 변경은 완료 결과와 문서 상태 동기화다. 로컬 통합 테스트/전체 빌드·AWS 자격 증명 조회·백업 원문 조회·원격 변경·커밋/푸시는 하지 않았다.

## 14단계 사용자 PC SSM plugin 준비 확인 — 2026-10-04

- 사용자가 PC PowerShell의 기본 설치 경로에서 session-manager-plugin.exe --version을 실행해 1.2.835.0 출력을 제공했다. 앞서 로컬 절대 경로 AWS CLI 2.35.21도 확인했다. 설치 준비 확인이며 AWS 로그인/권한/SSM 포워딩 성공을 의미하지 않는다.
- 다음은 aws login --profile fds-demo-ssm --region ap-northeast-2의 사용자 브라우저 임시 로그인이다. IAM 사용자로 진행하고 장기 Access Key/root 사용이나 기존 프로필 전환/덮어쓰기 요청은 진행하지 않는다. 동일 프로필이 이미 있거나 덮어쓰기 질문이 나오면 중단해 이름을 별도로 정한다.
- 로그인 URL/인증 코드/비밀번호/캐시 자격 증명은 공유하지 않는다. IAM 로그인 권한 오류는 문구만 확인하고 권한을 임의로 확대하지 않는다. 실제 로그인·IAM 정책 변경·포워딩은 아직 수행하지 않았다.
- 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·AWS 직접 로그인·원격 변경·비밀 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 별도 DB 복원 확인 — 2026-10-04

- 사용자가 checksum check OK와 RESTORE_DB=fds_restore_20261004123101 및 복원 DB의 실제 조회 결과를 제공했다. 계좌 1=984000.00/2=16000.00, 거래 7행/Alert 1행, Flyway V1~V6 모두 success=t, Alert 1/transferId 6/HIGH_FREQUENCY/PENDING, 거래 7의 status/fds_status 모두 COMPLETED, unvalidated_constraints=0으로 기준값과 일치한다.
- 동일 PostgreSQL 서버의 새 이름 DB 복원·선택한 조회 기준 일치를 확인했다. 기존 fds_demo/앱 연결 변경이나 원본/백업/임시 DB 삭제는 안내하지 않았다. role/소유권/ACL·독립 서버/디스크 유실·Redis/Kafka 일관 복원·전체 행 hash/제약 위반 행동·복원 DB로 앱 기동을 검증한 것은 아니다. 백업은 같은 EC2 디스크이며 외부 보관은 남아 있다.
- 다음은 PC의 SSM 포워딩 준비다. 로컬 PATH에서 aws/plugin 명령을 찾지 못했지만 기본 위치의 aws.exe를 직접 실행해 AWS CLI 2.35.21을 확인했다. Session Manager plugin은 PATH/기본 설치 경로에서 확인되지 않았다. 실제 AWS 자격 증명·프로필·계정/권한은 조회하지 않았다.
- 사용자가 공식 Windows plugin 설치 후 버전을 확인하도록 안내한다. 설치/로그인/IAM 권한 변경/실제 포워딩은 아직 수행하지 않았다. 새 long-term Access Key 생성이나 root CLI 사용은 진행하지 않는다. 백업/임시 DB는 보존한다.
- 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀/백업 원문 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 DB 백업 생성 확인 — 2026-10-04

- 사용자 출력: `fds-demo.dump: OK`, DUMP_BYTES=28237/MODE=600, BACKUP_DIR=/var/backups/fds-demo-QUkBjWqu, BACKUP_OK다. custom dump의 비어 있지 않은 파일·pg_restore 목록 읽기·체크섬 대조 단계가 성공했다. digest 원문/백업 내용은 제공받지 않았으며 실제 비밀값을 읽지 않았다.
- 다음은 같은 PostgreSQL 서버에 별도 새 이름의 DB를 createdb(template0)로 생성하고 복원하는 최소 인수다. 새 DB 이름은 UTC 시각으로 만들며 기존 이름이 있으면 실패하고 덮어쓰지 않는다. 원본 fds_demo/앱 연결은 변경하지 않는다. 복원은 --single-transaction/--exit-on-error/--no-owner/--no-acl로 안내한다.
- 복원 후 잔액·거래/Alert 수·V1~V6·Alert 규칙·7번 거래의 FDS 완료와 미검증 constraint 개수를 조회한다. 아직 복원 실행/내용 비교 결과는 확인하지 않았다. 별도 DB를 쓰는 동일 서버 복원이며 독립 서버/디스크 유실 복구나 role/권한/Redis/Kafka의 종단 일관성 복원은 아니다.
- 문서 5개 상대 링크 160개/누락 0개·배포 안내 Bash 블록 12개 `bash -n` 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·백업/비밀 원문 조회·커밋/푸시는 하지 않았다. 백업과 임시 복원 DB는 자동 삭제하지 않는다.

## 14단계 사용자 EC2 정상 재기동 보존 확인 — 2026-10-04

- 사용자가 Compose stop으로 5개 서비스를 정상 종료하고 같은 env/project/compose로 up --wait를 실행해 모두 Healthy 결과를 제공했다. volume 삭제/Topic 재생성/비밀 재생성은 하지 않았다.
- 후속 실제 조회에서 DB 계좌 1=984000.00/2=16000.00·거래 7행/Alert 1행, Redis ZCARD=7/meta.started=1791114929853이 재기동 전 기준과 동일하다. Kafka 원본 latest offset은 partition 0=9/1=0/2=0, DLT partition 0~2 모두 0으로 같다.
- 인증된 info/readiness 모두 HTTP 200이며 Consumer RUNNING, FDS aggregation/recovery=true·최근 스캔 COMPLETED, readiness UP이다. FDS PENDING 관측 0, 알림 PENDING 관측 1·countIsLowerBound=false다. 알림 enabled/dispatch=false를 유지하므로 기존 Alert의 미발송 상태와 일치한다.
- 정상 종료 후 재기동의 저장 보존을 확인한 것이며 EC2 호스트 reboot·강제 전원 유실·디스크 장애·전체 payload/consumer commit offset 비교·백업 복원의 성공을 증명하지 않는다. 시간 창/TTL·Redis AOF 한계와 단일 broker/DB 가용성 한계는 유지한다.
- 다음은 원본 DB를 변경하지 않는 pg_dump custom 백업 생성·체크섬/목록 확인 후 별도 DB 복원이다. 백업은 Git 밖 root 전용 새 임시 디렉터리에 생성하도록 안내하고 기존 파일을 덮어쓰지 않는다. 아직 백업/복원 실행 결과는 미확인이다. 문서 5개 상대 링크 160개/누락 0개·배포 안내 Bash 블록 11개 `bash -n` 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 재시작 전 기준값 — 2026-10-04

- 사용자 읽기 전용 DB 조회: 계좌 ID 1=984000.00/ID 2=16000.00, account_transfer 7행/fraud_alert 1행이다.
- 사용자 Redis 조회: `ZCARD fds:{1}:transfers`=7, `HGET fds:{1}:meta started`=1791114929853(기존 관측 시작 epoch millis)다. 키/이력/TTL을 수정하지 않았다.
- 사용자 Kafka latest offset 출력: transfer-command의 partition 0=9/1=0/2=0, transfer-command-dlt의 partition 0~2 모두 0이다. 중복 요청을 포함한 broker 위치와 DB의 고유 거래 수를 구분한다. 모든 메시지 payload/consumer committed offset을 검증한 결과는 아니다.
- 다음은 기존 volume을 유지하는 Compose stop/up의 정상 종료·재기동 후 같은 조회를 비교하는 작업이다. 실제 재기동/보존 결과는 아직 확인 전이다. 데이터 삭제·Topic 재생성·전체 Redis 초기화는 하지 않는다. 정상 종료 보존 확인과 강제 장애/전원 유실 내성을 구분한다. Redis TTL과 시간 창 정책은 유지한다.
- 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 이력 준비 후 FDS 완료 — 2026-10-04

- 사용자가 requestId 끝 번호 7의 A→B 1000 신규 요청 HTTP 202와 후속 실제 결과 HTTP 200을 제공했다. transferId=7/transferStatus=COMPLETED, fds.status=COMPLETED/failureCode=null/attemptCount=1/nextRetryAt=null, alertCount=0/messageFailure=null이다.
- 계좌 조회 HTTP 200에서 A=984000.00/B=16000.00이며 합계 1000000을 유지했다. updatedAt은 각각 2026-10-04T12:08:46.347108Z/12:08:46.347168Z다. 과거 이력 부족 거래 상태를 수정하거나 재평가하지 않았다.
- 현재 실행의 정상 이체·동일 요청 재처리 시 잔액 유지·WARMING_UP 중 HIGH_FREQUENCY Alert 저장·최대 창 경과 후 새 거래 FDS 완료를 확인했다. Alert 0/FDS COMPLETED는 규칙 평가 완료일 뿐 실제 거래 안전성 증명이 아니다.
- 다음은 읽기 전용 DB 행/잔액·Redis 집계/관측 시작·Kafka 원본/DLT end offset을 재시작 전 기준값으로 확보한다. 아직 저장소 재시작 보존/백업·복원/SSM 포워딩/전체 14단계 인수를 완료하지 않았다. 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 Alert 근거·관측 시간 확인 — 2026-10-04

- 사용자의 읽기 전용 SQL 실제 출력은 Alert ID 1/transferId 6/rule_code=HIGH_FREQUENCY, observedValue=5/threshold=5, historyStatus=WARMING_UP, historyStartedAt=2026-10-04T11:55:29.853Z, notification_status=PENDING이다. 정확한 기준 일치와 초기 이력 부족 중 경고 저장을 확인했다. 알림은 비활성화 상태이므로 PENDING을 실제 Slack 발송으로 해석하지 않는다.
- 같은 사용자 EC2 `date -u` 출력은 2026-10-04 12:06:45 UTC다. 기록된 관측 시작부터 약 11분 15초로 최대 창 10분을 넘었다. 시계/Redis 자료를 변경하지 않았다.
- 다음은 requestId `fd500014-0001-4000-8000-000000000007`, A(ID 1)→B(ID 2) 1000의 새 거래다. 기대 잔액은 A=984000/B=16000이고 FDS 완료를 별도 조회한다. 아직 이 새 요청의 접수/처리 결과는 확인하지 않았으며 과거 FAILED 거래를 재평가하지 않는다.
- 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 연속 이체·Alert 저장 결과 — 2026-10-04

- 사용자가 requestId 끝 번호 2~6의 A→B 각 1000 요청 5건 모두 HTTP 202를 제공했다. 후속 5건 조회는 모두 HTTP 200/transferStatus=COMPLETED이며 transferId는 2~6이다. messageFailure는 모두 null이다.
- FDS는 모두 FAILED/FDS_INSUFFICIENT_HISTORY·attemptCount=1·nextRetryAt=null이다. Alert 개수는 거래 2~5에서 0, 거래 6에서 1이다. 전체 평가 이력은 부족하지만 경고 저장이 가능하다는 정책과 일치한다. 해당 경고의 정확한 rule_code/evidence는 DB 조회로 다음에 확인한다.
- 계좌 조회 HTTP 200에서 A=985000.00/B=15000.00이며 합계 1000000을 유지했다. updatedAt은 각각 2026-10-04T12:03:13.404103Z/12:03:13.404160Z다. 사용자 EC2 결과이며 에이전트의 직접 원격 조회나 로컬 테스트가 아니다.
- 다음은 경고의 규칙/관측값/임계값/이력 상태를 읽기 전용 SQL로 확인한다. 최대 관측 창 10분을 확보한 뒤 새 거래의 FDS 완료도 별도 확인한다. 과거 FAILED 거래 자동 재평가·이력 조작은 하지 않으며 FDS COMPLETED/전체 단계 인수 완료로 처리하지 않는다.
- 문서 5개 상대 링크 160개/누락 0개、배포 안내 Bash 블록 10개 `bash -n` 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 동일 요청 재처리 결과 — 2026-10-04

- 사용자가 동일 requestId/계좌 ID/금액의 재전송에서 HTTP 202를 확인했다. 후속 완료 상태 Consumer 지표는 HTTP 200/COUNT=3이고 결과 조회는 같은 transferId=1/COMPLETED다. COUNT는 중복·재전달을 포함한 호출 수이며 새 거래 수가 아니다. 3회가 된 정확한 전달 원인은 이 지표만으로 확정하지 않는다.
- 두 계좌 HTTP 200에서 A=990000.00/B=10000.00과 updatedAt이 최초 이체 이후 그대로 유지됐다. FDS도 FAILED/FDS_INSUFFICIENT_HISTORY·attemptCount=1·alertCount=0이다. 해당 사용자 실행에서 중복 처리 후 추가 차감/증가와 FDS 재시도가 없음을 확인했다. 모든 동시성 경합/offset commit/종단 exactly-once 보장으로 확대하지 않는다.
- 다음은 requestId 끝 번호 2~6의 서로 다른 새 요청으로 A→B 각각 1000씩 5건을 안내한다. 기본 빈도 기준은 현재 거래를 포함한 5분 내 5건 이상이다. WARMING_UP에도 이미 기준을 충족한 규칙의 Alert는 저장할 수 있지만 전체 FDS 상태는 이력 부족으로 FAILED일 수 있다. 아직 이 5건의 접수/처리/Alert 결과는 확인하지 않았다.
- 문서만 갱신하고 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다. 다음 생성 요청을 자동 재전송하거나 기존 DB/Redis 이력을 수정하지 않는다.

## 14단계 사용자 EC2 최초 이체 결과 — 2026-10-04

- 사용자가 고정 requestId `fd500014-0001-4000-8000-000000000001`의 A(ID 1)→B(ID 2) 10000 요청에서 HTTP 202를 확인했다. 후속 결과 조회는 HTTP 200, transferId=1/transferStatus=COMPLETED/messageFailure=null이다.
- 계좌 조회 모두 HTTP 200이며 A=990000.00/B=10000.00이다. 합계 1000000을 유지했고 요청 금액만큼 차감/증가했다. 실제 EC2 사용자 응답을 근거로 확인했으며 새 부하/동시성/장애 테스트 결과가 아니다.
- FDS는 FAILED/FDS_INSUFFICIENT_HISTORY, attemptCount=1/nextRetryAt=null/alertCount=0이다. 새 계좌의 최초 Redis 관측 이후 WARMING_UP이면 평가 완료로 처리하지 않는 기존 집계·복구 정책과 일치한다. 이체 실패나 안전한 거래 판정으로 바꾸지 않는다. 이 거래는 이력 부족 사유로 자동 재시도하지 않으며 과거 완료 시각을 바꾸거나 상태/Redis 이력을 강제로 수정하지 않는다.
- 다음은 같은 requestId/출금·입금 ID/금액 그대로 재전송하고 처리 진행을 확인한 뒤 거래 ID와 잔액이 유지되는지 확인하는 중복 인수다. FDS 정상 평가/규칙 탐지와 14단계 전체 인수는 아직 남아 있다. 문서 5개 상대 링크 160개/누락 0개와 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 합성 계좌 생성 확인 — 2026-10-04

- 사용자가 OPERATOR 인증으로 `POST /api/accounts`를 수행한 결과 두 계좌 모두 HTTP 201이다. `EC2-DEMO-A-20261004`는 ID 1/잔액 1000000, `EC2-DEMO-B-20261004`는 ID 2/잔액 0이다. createdAt은 각각 2026-10-04T11:53:48.345735303Z/11:53:48.517773436Z이며 실제 고객 계좌가 아닌 합성 데모다.
- 다음 요청은 A→B 10000, 고정 requestId `fd500014-0001-4000-8000-000000000001`로 안내한다. 아직 발행/이체 결과를 확인하지 않았다. 202는 접수이며 완료는 결과 조회·잔액으로 별도 확인한다. 불명확한 발행 결과에 새로운 requestId로 재시도하지 않는다.
- 문서만 갱신하고 문서 5개 상대 링크 160개/누락 0개와 `git diff --check`를 확인했다. 에이전트는 계좌/이체 API를 직접 호출하거나 로컬 통합 테스트/전체 빌드·비밀값 조회·커밋/푸시를 하지 않았다.

## 14단계 사용자 EC2 처리 활성화 확인 — 2026-10-04

- 사용자가 활성화 전 `/actuator/info` HTTP 200에서 Consumer DISABLED, FDS aggregation/recovery=false, 알림 enabled/dispatch=false, 두 PENDING 관측 AVAILABLE/count=0을 제공했다.
- 사용자가 EC2의 배포 env에서 Consumer/FDS/자동 복구 세 설정만 true로 바꾸고 `up -d --no-deps --force-recreate app`의 Started 결과를 제공했다. 전체 스택 재생성이나 volume 삭제는 하지 않았다.
- 후속 인증된 실제 출력: info HTTP 200, Consumer RUNNING, FDS aggregation/recovery=true, recoveryState=COMPLETED와 최근 스캔 시각. 알림 enabled/dispatch=false·worker DISABLED·destination NOT_CHECKED 유지. FDS/알림 PENDING 관측은 AVAILABLE/count=0이며 readiness는 HTTP 200/UP이다. 이는 현재 Listener 상태·스캔 완료·관측 시점 적체 확인이며 파티션 할당·메시지 처리·장애 복구 성공을 보장하지 않는다.
- 토큰 없는 브라우저 요청의 UNAUTHORIZED와 인증된 EC2 요청 결과를 구분한다. PC 브라우저의 loopback은 SSM 포워딩 전에는 EC2를 가리키지 않는다. 실제 토큰을 공유하거나 인증 정책을 완화하지 않았다.
- 다음은 새 합성 계좌 두 개를 생성하고 반환 ID를 확인하는 작업이다. 아직 계좌 생성/이체 결과는 확인하지 않았다. 문서 5개 상대 링크 160개/누락 0개와 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 Topic 준비 확인 — 2026-10-04

- 사용자가 EC2 `kafka-topics.sh --describe`의 실제 결과를 제공했다. `transfer-command`와 `transfer-command-dlt` 모두 PartitionCount 3/ReplicationFactor 1, cleanup.policy=delete, retention.bytes=268435456이며 retention.ms는 각각 604800000/1209600000이다. segment.bytes=67108864도 출력에서 확인했다. 각 Topic의 partition 0~2 모두 Leader/Replicas/Isr는 broker 1이다.
- TopicId는 원본 `ue79pGQhQ3m3QmK736xo8Q`, DLT `yBi_SAihQ9usbx6IOmPyXQ`다. 사용자 출력 기준 생성·현재 설정/리더 확인이며 복제 장애 내성·기간 보존·메시지 처리 성공의 검증은 아니다. Topic 삭제/재생성은 하지 않는다.
- 다음은 인증된 `/actuator/info`로 현재 Consumer/FDS/복구·알림 설정을 확인하는 조회다. 이번에 처리 기능을 활성화하거나 메시지를 넣지 않았다. 문서만 갱신하고 관련 문서 5개 상대 링크 160개/누락 0개 및 `git diff --check`를 확인했다. 로컬 통합 테스트/전체 빌드·원격 직접 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 Topic 사전 조회 — 2026-10-04

- 사용자가 EC2 Kafka의 `kafka-topics.sh --bootstrap-server localhost:9092 --list` 뒤 `TOPIC_LIST_OK`만 나왔다고 확인했다. 조회 성공과 당시 빈 목록을 확인한 것이며 Topic 생성 성공이나 메시지 처리 결과는 아니다.
- 배포 안내에 원본/DLT 생성과 설정 조회 명령을 추가했다. 각각 3 partitions/RF 1, delete, 7일/14일 및 partition당 256MiB를 명시한다. 기존 Topic 변경/삭제나 Consumer/FDS 활성화는 하지 않는다. 실제 생성 결과는 사용자 실행 후 확인한다.
- 이번 작업은 문서뿐이며 배포 안내 Bash 블록 9개의 `bash -n`, 관련 문서 5개 상대 링크 160개/누락 0개, `git diff --check` 정적 확인을 통과했다. 로컬 컨테이너/통합 테스트·전체 빌드·원격 명령 실행·비밀값 조회·커밋/푸시는 하지 않았다.

## 14단계 사용자 EC2 역할 접근·migration 확인 — 2026-10-04

- 사용자가 EC2/SSM에서 익명 계좌 조회 401, READER의 readiness 200/UP, READER의 빈 JSON 계좌 생성 요청 403을 확인했다고 응답했다. OPERATOR의 동일 POST 요청은 실제 출력으로 `HTTP=400`, `INVALID_REQUEST`, 필수 `accountNumber`/`initialBalance` 오류를 확인했다. 실행 역할의 요청이 입력 검증까지 도달한 것이며 계좌가 생성된 것은 아니다. 전체 인증/인가 조합을 검증했다는 뜻은 아니다.
- 사용자가 PostgreSQL에서 `SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;`를 실행했다. V1~V6 모두 `success=t`인 실제 출력을 제공했다. 에이전트의 AWS/원격 DB 직접 조회나 새 통합 테스트 결과가 아니다.
- 다음은 기존 Kafka Topic 목록을 먼저 조회한 뒤 배포 계약에 따라 준비하는 작업이다. 이번 확인에서는 Topic 생성/변경·Consumer/FDS 활성화·합성 이체·SSM 포워딩·백업/복원을 수행하지 않았다. 실제 비활성 설정은 인증된 운영 정보로 별도 확인한다.
- 결과를 README·프로젝트 개요·배포 안내에 반영했다. `git diff --check`와 관련 문서 5개 상대 링크 160개/누락 0개 확인을 통과했다. 로컬 Gradle·컨테이너/통합 테스트·전체 빌드는 실행하지 않았다. 실제 비밀값 조회와 커밋·푸시는 하지 않았다. 14단계 전체 인수는 아직 미완료다.

## 14단계 사용자 EC2 첫 기동 확인 — 2026-10-04

- 사용자가 SSM 터미널에서 `curl --connect-timeout 5 --max-time 15 --silent --show-error --write-out '\nHTTP=%{http_code}\n' http://127.0.0.1:8080/actuator/health` 결과 `HTTP=200`, `{"status":"UP","groups":["liveness","readiness"]}`를 제공했다. Nginx를 경유한 익명 최소 health 확인이며 에이전트의 직접 원격 요청은 아니다.
- 같은 사용자의 Compose `ps -a`: 앱 Up, Kafka·PostgreSQL·Redis·Nginx healthy. Nginx의 호스트 공개 주소는 `127.0.0.1:8080`; 나머지 포트와 Nginx의 `80/tcp` 표시는 호스트 공개 매핑이 아니다. AWS 보안 그룹/외부 도달성을 API로 재검증한 결과는 아니다.
- 최초 실패·해결을 보존한다. env 주석의 `i#`와 이미지 값의 `IMAGE=` 중복을 정정했다. Kafka는 UID/GID 1000:1000인데 volume 경로에 bootstrap checkpoint를 쓰지 못했다. 실제 mount 확인 후 Kafka만 중지하고, 네트워크 없는 root 일회성 도구를 통해 `fds-demo_kafka-data` 최상위 디렉터리만 소유권/모드 수정했다. 사용자 출력 `after: 750 1000:1000 /data`와 뒤이은 broker healthy로 확인했다. 재귀 chown·파일 삭제·재format·DB/Redis 변경은 안내하지 않았다.
- Nginx는 EC2 편집 중 첫 줄이 `iworker_processes`로 바뀌어 재시작했다. 해당 접두사만 수정하고 Nginx만 force-recreate하여 새 bind 파일을 읽도록 안내했다. 이후 사용자 HTTP/상태 결과로 첫 기동을 확인했다. 로컬 설정의 임시 경로 보완과 사용자 편집 오타를 구분한다.
- [배포 안내](EC2_DEPLOYMENT.md)에 새 배포의 Kafka volume 권한 준비와 첫 기동 증거를 반영했다. broker를 상시 root로 바꾸지 않는다. Consumer/FDS/알림의 초기 비활성 정책은 유지하며 인증된 운영 정보로 실제 설정 확인은 다음 작업이다.
- 이번 후속 변경은 문서뿐이다. `git diff --check`, 문서 5개 상대 링크 160개/누락 0개, 배포 안내 Bash 블록 8개의 `bash -n` 구문 검사를 통과했다. Bash 명령 자체와 로컬 Gradle·컨테이너/통합 테스트·전체 회귀/새 보안 검사는 실행하지 않았다. 원격 기동 명령은 사용자가 수행했으며 14단계 전체 인수 완료를 뜻하지 않는다. 커밋·푸시와 실제 비밀값 조회는 하지 않았다.

## 14단계 사용자 전달·초기 설정 확인 — 2026-10-04

- 사용자가 S3 업로드와 SSM 다운로드의 외부 checksum OK, 내부 checksum 확인, `/opt/realtime-transfer-fds`의 image load 결과를 제공했다. inspect 결과 Linux/amd64/revision=local-dirty이며 ID는 `sha256:23c5c923fc3c0d603b787971e928620ba2b3f7172e0294b85335b2c68b05ad1f`다.
- 로컬 전달 archive의 OCI index/manifest를 대조하여 EC2 ID가 Linux amd64 manifest digest이고, 그 config가 기존 인수 `0a37489b...`임을 확인했다. manifest 원본 바이트 SHA-256도 일치한다. 첫 별도 파일 추출은 tar 경로 생성 오류로 실패했고 파일 추출 없이 메모리로 원본 바이트를 읽어 확인했다. Desktop index ID/플랫폼 manifest/config digest는 서로 구분한다.
- 사용자 확인: `DEPLOY_APP_IMAGE`를 설정하고 Kafka 도구로 cluster ID를 생성·저장했다. 화면에 비밀을 출력하지 않는, 기존 경로 거절 방식의 DB 비밀번호/서로 다른 역할 토큰·해시 생성에서 `SECRET_SETUP_OK`를 확인했다. 에이전트는 실제 자격 증명을 조회하지 않았고 원격 소유권·권한/설정은 후속 확인 대상이다.
- 첫 기동 전 non-root/read-only Nginx의 fastcgi/uwsgi/scgi 임시 경로 누락을 공식 안내와 대조하여 발견했다. 로컬 `deploy/nginx.conf`에 `/tmp` 경로 3개를 추가하고 이미 전달한 EC2 파일에도 같은 변경을 안내한다. 원격 반영·실제 Nginx 기동 성공은 아직 확인 전이다. 원본 bundle/image는 재생성하거나 덮어쓰지 않는다.
- 정적 확인은 temp 경로 5개·블록 균형·문서 링크·`git diff --check`에 한정하며 로컬 컨테이너/통합 테스트/전체 빌드·새 보안 검사는 하지 않는다. 앱 첫 기동·SSM 터널·Topic 준비/처리 활성화·백업/복원/종료 인수는 남아 있다.

## 14단계 이미지·파일 전달 묶음 — 2026-10-04

- `scripts/Export-DeploymentBundle.ps1` 작성·실행 성공. 기존 인수 `realtime-transfer-fds:local-dirty`의 Linux amd64 이미지를 save했고 빌드·컨테이너 기동 없이 배포 파일 허용 목록만 묶었다. 기존 .env/비밀/사용자 DB/Slack은 복사하거나 변경하지 않았다.
- 출력: `build/deployment/20261004-192842-3f5dd84d/fds-deployment.tar.gz`, 175.5MiB. SHA-256 `bca0193d29b1e8902ed4df38630f494d54693f0605d86689aa22bafc36926ee5`. Git 제외된 로컬 산출물이며 다른 PC에서는 스크립트와 기준 인수 이미지/보고서를 별도로 준비해야 한다.
- Docker Desktop index `64e6b87d...`와 export한 실제 config SHA-256 `0a37489b...`를 구분했다. config 바이트의 digest와 기존 Linux Grype 보고서의 image ID/Critical 0/High 0을 대조했다. clean CI 커밋 이미지로 가장하지 않았으며 새 취약점 검사/재현 빌드/원격 load 성공은 아니다.
- 비공개 S3 콘솔 업로드·짧은 presigned URL·SSM 다운로드·체크섬 대조 절차를 [배포 안내](EC2_DEPLOYMENT.md)에 추가했다. 실제 AWS 자원 생성·업로드·권한 변경·자격 증명 조회·커밋/푸시는 하지 않았다. 사용자 업로드 후 EC2 추출/load·비밀 생성·기동을 함께 진행한다.
- API 보안 계약 대조에서 인증이 필요한 readiness를 Nginx의 무인 healthcheck가 호출하는 오류를 발견했다. 익명 허용 `/actuator/health`로 수정하고 인증된 readiness는 후속 별도 점검으로 분리했다. 토큰 노출이나 기존 보안 정책 완화는 없다.
- 빠른 검증: PowerShell Parser, export 실제 실행, 압축파일 허용 목록 7개/내부 checksum 6개/외부 checksum 일치, Compose 정적 health probe 확인, 문서 상대 링크 및 `git diff --check` 통과. 서버 import·Nginx 실행·인증/인가·통합 테스트·전체 회귀는 실행하지 않았다.

## 14단계 서버 준비·배포 구성 — 2026-10-04

- 사용자와 무료 플랜/크레딧·실습 시간 운영·도메인 없는 SSM 접근을 정했다. 사용자가 서울 Ubuntu 24.04 x86 EC2의 SSM 터미널에서 Compose v5.6.0과 hello-world 성공을 확인했다. 에이전트의 AWS API 재조회나 애플리케이션 배포 검증은 아니다.
- `compose.deploy.yml`, `deploy/nginx.conf`, `deploy/deployment.env.example`과 [EC2 배포 안내](EC2_DEPLOYMENT.md)를 작성했다. Nginx만 호스트 loopback에 공개하고, DB/Redis/Kafka 저장 volume·로그 제한·안정적인 cluster ID와 이미지 참조를 사용한다. 앱은 non-root/read-only이며 실제 비밀을 파일 mount/configtree로 주입한다.
- 첫 기동의 Consumer/FDS/자동 복구는 false, Slack/수동 명령은 비활성화다. 이미지 import·SHA/ID 대응 확인·Topic 준비 후 별도 명시적 활성화를 안내한다. Kafka partition당 256MiB 보존 한도는 7일/14일보다 빠른 삭제가 가능하며 disk hard quota가 아니다. Redis AOF는 이력 완전성이나 백업을 보장하지 않는다.
- 서버용 실제 설정·비밀·토큰 보관 폴더를 Git 제외에 추가했다. 실제 `.env`/토큰/DB/Slack·실행 중 서비스·CI는 변경하지 않았다. registry 게시·커밋·푸시는 수행하지 않았다.
- 정적 확인: `docker compose --env-file deploy/deployment.env.example -p fds-demo -f compose.deploy.yml config --quiet`와 가짜 설정의 JSON 메모리 검사로 구문/loopback/내부 포트/secret mount/초기 비활성화/영속 volume을 확인했다. 이미지·cluster ID 필수값 누락을 각각 거절했다. 첫 sandbox CLI 실행은 접근 거부로 중단됐고 권한 있는 실행으로 정적 검사를 통과했다. 실제 비밀/config 전체 값은 출력하지 않았다.
- `git diff --check`, 새 파일 끝 공백, 문서 5개 상대 링크 155개/누락 0개, 런타임 설정·비밀·토큰 파일의 Git 제외를 확인했다. Nginx 블록 균형만 확인했으며 `nginx -t`나 실제 프록시/파일 권한 동작의 검증은 아니다.
- 컨테이너 기동·이미지 pull/build·Gradle/통합 테스트·전체 회귀는 실행하지 않았다. 공개 TLS·예산 알림·이미지/인프라 검사·원격 기동·SSM 포워딩·백업/복원/rollback와 14단계 종료 복습은 미완료다.

## 13단계 원격 인수 완료 — 2026-10-04

- 코드 커밋 `5851f2b`를 `origin/main`에 푸시했다. [GitHub CI 37190222044](https://github.com/JunMass/realtime-transfer-fds/actions/runs/37190222044)의 build와 image job 모두 success다. 원격 `clean build` 7분 40초, 이미지 내부 빌드 40초를 로그로 확인했다. 로컬 전체 테스트는 반복하지 않았다.
- artifact를 내려받아 revision이 코드 커밋과 일치하고 image-id와 Grype source image ID가 동일함을 확인했다. 235개 패키지, Critical 0/High 0/Medium 73/Low 16/Negligible 3, 제외 매칭 0개. DB v6.1.10/built 2026-10-04T08:11:47Z/valid true이며 차단 기준·DB 갱신 확인을 유지했다.
- [인수 기록](STAGE_13_ACCEPTANCE.md)·[면접 복습](STAGE_13_REVIEW.md)·현재 상태 문서를 원격 완료로 동기화했다. 실제 검증 SHA는 위 코드 커밋이며 결과만 담은 후속 Markdown 커밋은 `[skip ci]`로 중복 전체 검사를 생략한다.
- 후속 변경은 Markdown 8개뿐이며 `git diff --check`와 관련 문서 9개의 상대 링크 165개/누락 0개 확인을 완료했다. 로컬 전체 빌드·컨테이너 검사는 다시 실행하지 않았다.
- 로컬 서버·DB·사용자가 만든 계좌·실제 `.env`·Slack은 변경하지 않았다. registry 게시·배포는 하지 않았다. 다음은 14단계 배포 범위와 비용/접근 제한/TLS/백업·복구 계획 결정이며 인프라를 선행 생성하지 않는다.

## 13단계 원격 마무리 착수 — 2026-10-04

- 사용자 요청으로 미커밋 11~13단계 구현·문서·테스트를 함께 버전 관리한다. 13단계가 사용하는 선행 기능을 누락하지 않으며 실제 `.env`/로컬 IDE 설정/빌드 증거는 커밋하지 않는다.
- VS Code 생성 `bin/`을 Git 제외에 추가했다. 파일 자체는 삭제하지 않았고 사용자 실행 서버·계좌 데이터·Docker 서비스는 유지한다.
- 로컬 전체 회귀 819개·이미지 실행·Linux gate는 앞 절의 기존 결과를 사용한다. 이번 마무리에서는 불필요한 로컬 전체 빌드 대신 GitHub 원격 CI의 실제 실행·산출물을 확인한다. 완료 결과는 확인 후 추가한다.

## 13-5 보안 보완 — 2026-10-04

- 사용자 승인 후 Boot 3.5.16은 유지하고 Tomcat 10.1.60/Jackson BOM 2.21.7/Netty 4.1.137.Final/PostgreSQL JDBC 42.7.12로 보안 패치를 적용했다. Tomcat 후보 10.1.58은 Maven Central에 없어 실제 릴리스·공식 공지를 확인해 10.1.60을 선택했다. 실행 JAR 내부의 실제 모듈 버전도 확인했다.
- `.\gradlew.bat clean build` **7분 31초, 87개 클래스·819개 테스트 통과(실패/오류/건너뜀 0)**. clean 전 기존 stage13 증거를 별도 임시 폴더에 복사했다. stage12Load는 반복하지 않았다.
- 패치 이미지 build 성공, `Test-ContainerImage.ps1` **약 45초 성공**: HTTP 8개·V1~V6·non-root/read-only·SIGTERM 종료. 새 합성 DB와 전용 스택만 정리했으며 기존 Compose 4개 동일 ID·healthy다.
- 같은 이전 이미지 config/DB를 Linux Grype 0.118.0으로 대조해 Critical 4/High 7(Java archive 11)만 남고 Windows binary/CPE 45개는 재현되지 않음을 확인했다. dpkg 파일 소유권도 확인했다. source adapter도 다르므로 내부 원인 확정은 하지 않는다. 비교용 DB 고정과 최종 gate의 갱신 확인을 구분한다.
- 최종 Linux gate **exit 0, Critical 0/High 0/Medium 73/Low 16/Negligible 3**. DB v6.1.10/built 2026-10-03T06:31:58Z/valid true, 자동 갱신·나이 검증·갱신 확인 필수 모두 유지했다. DB 다운로드/검증 포함 약 13분이며 경고 ignore나 gate 완화는 없다. 상세 이미지 ID·원본 보고서·비교 한계는 [인수 기록](STAGE_13_ACCEPTANCE.md)에 기록했다.
- 이 로컬 검증 당시 **13단계 로컬 인수와 면접 복습을 완료**했고 원격 CI/SHA 산출물은 확인 전이었다. 이후 위 원격 인수 절에서 완료했다. Medium 이하 결과를 취약점 0건으로 표현하지 않는다. 당시 `.env`/업무 코드/기존 DB/Slack/원격 Git은 변경하지 않았으며 커밋·푸시·배포는 하지 않았다.
- `git diff --check`, actionlint, PowerShell Parser 통과. 변경 문서 9개 상대 링크 163개/누락 0개를 확인했다. 시험용 자원은 정리했고 기존 Compose 4개만 healthy로 남아 있다.

## 13-5 종료 검증 1차 결과 — 2026-10-03

- `.\gradlew.bat clean build --offline` 8분 48초, 87개 클래스·819개 테스트 통과(실패/오류/건너뜀 0). 기존 stage12 build 증거는 clean 전에 임시 폴더로 복사했다. stage12Load 부하/장애 전용 태스크는 이번에 반복하지 않았다.
- 실제 Linux amd64 멀티스테이지 이미지 빌드 성공. build context 352.86kB, 이미지에서 복사한 JAR에 라이브러리 95개와 migration 6개가 있음을 확인했다. 검사한 파일명/이미지 Env에 제외할 비밀 입력은 없었다. 모든 파일 내용에 대한 secret scan은 아니다.
- `scripts/Test-ContainerImage.ps1`을 추가했다. 기존 전용 자원이 있으면 거절하고 메모리 일회용 자격 증명으로 새 스택을 기동·확인·정리한다. 첫 실행에서 PowerShell byte[] 응답의 JSON 해석이 실패하여 검사 코드만 보완했고, 두 번째 실행은 54초로 HTTP 8개·V1~V6·합성 계좌 잔액·non-root/read-only/tmpfs·SIGTERM 종료를 통과했다.
- Grype v0.118.0의 실제 로컬 이미지 검사 **exit 2**, Critical 15/High 41/Medium 116/Low 23/Negligible 3 매칭. 차단 대상 56개는 Java archive 11 + binary/CPE 45이며 독립 공격 경로 수가 아니다. DB schema v6.1.9/built 2026-10-02T06:31:53Z/valid true. ignore 추가나 gate 완화는 하지 않았다.
- Java 수정 후보(Tomcat/Jackson/Netty/PostgreSQL JDBC)와 실제 dpkg 패치 버전을 구분해 [인수 기록](STAGE_13_ACCEPTANCE.md)에 남겼다. Java 업데이트/호환성 검증과 Ubuntu backport·Linux scanner 판정 대조가 필요하다. 의존성 버전은 아직 변경하지 않았다.
- [면접 복습 초안](STAGE_13_REVIEW.md)을 작성했으며 **13단계 최종 완료나 14단계 배포 진행으로 처리하지 않는다.** 기존 Compose 4개 동일 ID·healthy 확인, 시험 자원과 합성 DB만 삭제 완료. 기존 `.env`/DB/Slack/서버·원격 Git은 변경하지 않았다.
- 원격 CI는 실행하지 않았다. 보안 의존성 업데이트와 재검증까지 이어갈지 사용자에게 확인을 요청했으며, 현재 테스트 통과를 보안 gate 통과로 확대하지 않는다.
- 마무리 `git diff --check`, 검증 스크립트 Parser, 신규 파일 공백 검사 통과. 변경 문서 9개의 상대 링크 160개/누락 0개를 확인했다. 기존 Java 파일 CRLF 안내 외 공백 오류는 없다.

## 13-4 CI 이미지 빌드·검사 연결 — 2026-10-03

- 기존 `.github/workflows/ci.yml` build/test job 뒤에 `needs: build` image job을 추가했다. Linux amd64 이미지에 workflow SHA 태그/revision을 부여하고 로컬 image ID를 기록한다. PR에서는 합성 merge SHA일 수 있음을 명시했다.
- full SHA 고정 Anchore Scan Action v7.4.2 + Grype v0.118.0으로 OS/Java 의존성을 검사하도록 설정했다. HIGH/CRITICAL 차단, 수정본 없는 항목 포함, 빈 ignore 목록과 필수 DB 갱신 확인을 `.github/grype.yaml`에 명시했다.
- 실패 때도 JSON 보고서와 생성된 image ID/revision/검사 요청 시각을 14일 artifact로 보관한다. 원격 이미지 게시/배포·registry 자격 증명은 추가하지 않았다. [CI 안내](IMAGE_CI.md)에 결과 확인과 미검증 범위를 기록했다.
- 공식 Action 릴리스/SHA/입력을 읽어 확인했다. 임시 actionlint 1.7.12를 공식 checksum과 대조한 뒤 `actionlint -shellcheck= -pyflakes= .github/workflows/ci.yml` 통과. YAML/표현식/Action 입력 정적 검사이며 실제 scanner/build/runner 성공은 아니다. 로컬 Python에는 PyYAML이 없어 설치하지 않았으며 전용 linter로 확인했다.
- 이번에는 이미지 build/pull/scan, 컨테이너 실행, Gradle/통합 테스트, 원격 CI 실행·커밋·푸시를 하지 않았다. 실제 보고서/취약점 조치·전체 회귀·격리 실행·면접 복습은 13-5에서 진행한다.
- 최종 actionlint 재확인 및 CI 정책 정적 확인 통과(테스트 선행, high 차단, 수정본 없는 항목 포함, 읽기 권한, push/login/실패 우회 없음). `git diff --check` 통과, 문서 7개의 상대 링크 145개/누락 0개를 확인했다.

## 13-3 격리 이미지 실행 설정 — 2026-10-03

- `compose.image-smoke.yml`을 단독 프로젝트 `fds-image-smoke`로 작성했다. 앱·DB·Redis·Kafka를 별도 네트워크/전용 DB volume으로 분리하고 앱만 loopback 18080에 공개한다. 기존 Compose와 merge하거나 기존 DB/volume을 참조하지 않는다.
- 비밀 없는 `compose.image-smoke.env`를 명시적 `--env-file`로 사용해 실제 `.env` 자동 로드를 피한다. 비밀번호/서로 다른 역할 해시는 전용 IMAGE_SMOKE 환경변수로 요구한다. prod 내부 DNS·non-root/read-only/tmpfs·자원 한도와 Consumer/FDS/알림 비활성화를 명시했다.
- [실행 안내](CONTAINER_RUN.md)에 일회용 메모리 자격 증명, 이미지 준비·기동·HTTP 확인·종료·전용 데이터 폐기 절차를 작성했다. 앱에는 Docker healthcheck가 없으므로 `up --wait`와 HTTP 준비 완료를 구분한다. 기존 DB 비밀번호/volume 재사용 주의도 기록했다.
- Docker CLI `compose --env-file compose.image-smoke.env -p fds-image-smoke -f compose.image-smoke.yml config --format json`을 가짜 값으로 메모리 파싱해 구문/프로젝트/volume/포트/사용자/읽기 전용/DB/기능 비활성화를 확인했다. 필수 변수 3개를 각각 누락한 `config --quiet`도 모두 거절됨을 확인했다. 최초 샌드박스의 CLI 실행 오류 후 승인된 정적 확인으로 통과했다. 민감값/전체 config는 출력하지 않았다.
- 실제 이미지 build/pull/up, HTTP 호출, Gradle 테스트와 전체 회귀는 실행하지 않았다. 기존 서비스·실제 `.env`·CI·Java는 변경하지 않았으며 커밋·푸시하지 않았다. 실행 가능 여부와 자원 한도 적절성은 13-5 인수에 남는다.
- `git diff --check` 통과, 신규 파일 끝 공백 0, 변경 문서 6개의 상대 링크 137개/누락 0개. 실행 안내의 PowerShell 코드 블록 6개를 Parser로 구문 검사했으며 실행하지 않았다.

## 13-2 이미지 빌드 파일 작성 — 2026-10-03

- `Dockerfile`과 `.dockerignore`를 추가했다. digest 고정 Temurin Java 21 JDK/JRE 멀티스테이지, Wrapper bootJar 전용 빌드, root 소유 읽기 전용 JAR와 UID/GID 10001 실행, exec ENTRYPOINT, prod 기본 프로필과 local-dirty revision을 구성했다.
- context는 기본 제외/필수 소스 허용 방식이다. 실제 `.env`, Git/IDE/로컬 빌드/테스트 자료를 복사하지 않는다. 기존 CI·Compose·Java·애플리케이션 설정·실행 중 서비스는 변경하지 않았다.
- 공식 registry manifest/config 조회로 base index digest·Linux amd64·Java 21.0.12.1+1 메타데이터를 확인했다. 첫 샌드박스 네트워크 조회는 거절되어 승인된 읽기 전용 조회로 확인했다. 이미지 pull/build/run은 하지 않았다.
- PowerShell 정적 검사 통과: Wrapper LF, COPY 입력 존재, Gradle 이름/버전과 정확한 JAR 경로 일치, USER/ENTRYPOINT, 신규 파일 끝 공백. `git diff --check` 통과(기존 Java 파일 CRLF 안내만 존재). 실제 Docker ignore 처리·기동·스캔·전체 회귀는 13-5에서 검증한다. Java 변경이 없어 Gradle 컴파일/테스트는 하지 않았다. 커밋·푸시하지 않았다.
- 변경 문서 5개의 PowerShell 상대 링크 검사: 128개 확인, 누락 0개. 상세 참조와 미검증 범위는 [이미지 계획](CONTAINER_IMAGE.md)에 기록했다. 다음은 기존 prod를 사용하는 격리 실행 설정/안내인 13-3이다.

## 13-1 이미지 빌드 범위 설계 — 2026-10-03

- [이미지 계획](CONTAINER_IMAGE.md)에 Java 21 멀티스테이지, bootJar 전용 산출물, non-root 실행, context 비밀값 제외, 커밋/dirty 이미지 식별, CI 검사와 종료 인수 범위를 정리했다.
- 기존 `prod` 프로필의 외부 DB/Kafka/Redis 설정을 재사용한다. 같은 Compose 네트워크의 내부 DNS/포트를 사용하고 컨테이너 내부 바인딩과 호스트 loopback 공개를 구분한다. 새 프로필·Dockerfile·CI 구현은 아직 하지 않았다.
- `git diff --check` 통과, PowerShell 상대 링크 검사로 변경 문서 5개의 로컬 링크 124개/누락 0개를 확인했다. 현재/다음 단계도 일치한다. 기존 Java 파일의 CRLF→LF 안내는 있었으나 해당 파일은 수정하지 않았다. 문서만 변경하여 Gradle 테스트·이미지 빌드·스캔·컨테이너 실행은 하지 않았다. 실제 `.env`, 기존 실행 서비스/volume, 미커밋 코드는 보존했으며 커밋·푸시도 하지 않았다.

## 12단계 종료 검증·보완 — 2026-10-02

- `.\gradlew.bat clean build --offline` **8분 6초, 87개 클래스·819개 테스트, 실패/오류/건너뜀 0**. PostgreSQL 실제 PENDING 조회의 0/1/1000/1001 경계·상태 필터·SQL timeout/회복·10만 배경 데이터 계획을 포함했다. 현재 조건에서는 기존 인덱스를 사용해 새 인덱스/migration은 추가하지 않았다.
- 별도 `stage12Load`를 실행해 S1 실제 HTTP 보안/운영 조회, S2 집중·분산 부하, S3 중복/잔액 부족을 통과했다. S2 본 회차 12개·**2,400건 모두 완료/계좌별 잔액 일치**, 별도 warm-up 240건도 통과했다. 단일 Consumer·공유 JVM·누적 데이터의 로컬 기준선이며 최대 TPS/운영 SLO가 아니다.
- 최초 별도 인수 6개 중 장애 3개 실패를 분리했다. 실제 Actuator 응답이 null을 생략하는 계약 차이는 `Measurement @JsonInclude(ALWAYS)`로 수정했다. Redis 테스트의 복구 비활성 설정, 컨테이너 stop/start 준비 영향, pool validation 대기와 watchdog 경합은 테스트만 보완했다. DB/Kafka는 pause/unpause로 포트를 보존하고 Redis도 같은 방식으로 지연을 주입한다. 운영 설정/기본 활성화·잔액 로직은 바꾸지 않았다.
- 보완 후 `.\gradlew.bat test --offline --tests '*PendingBacklogInfoContributorTest' --tests '*PendingBacklogIntegrationTest'` **1분 8초, 11개 통과**. `.\gradlew.bat stage12Load --tests '*Stage12FdsFaultIntegrationTest' --tests '*Stage12LoadIntegrationTest.owned*' bootJar --offline`에서 Kafka/Redis 인수를 통과했고, 마지막 `.\gradlew.bat stage12Load --tests '*Stage12LoadIntegrationTest.ownedDatabaseOutageAndRecovery' --offline` **59초, DB 인수 1개 통과**. 819개 전체 회귀는 null 보완 전 결과이고 이후 전체를 다시 돌렸다고 표현하지 않는다. 실패했던 범위만 재검증했다.
- S4 readiness 503/liveness 200/조회 503/UNKNOWN과 명시적 null 및 복원 후 완료, S5 발행 timeout/동일 ID 재시도와 잔액 한 번 반영, S6 Redis timeout에도 이체 commit 유지·정책상 복구·Alert 중복 방지를 확인했다. S6은 Settlement→AFTER_COMMIT 직접 호출과 보존된 이력 fixture이며 단일 HTTP/Kafka/FDS 종단 장애 실험은 아니다.
- [인수 기록](STAGE_12_ACCEPTANCE.md)에 명령/실패/보완/결과·부하 수치·쿼리 비용·보장하지 않는 범위를, [면접 복습](STAGE_12_REVIEW.md)에 핵심/설계/장애 꼬리 질문과 코드 기반 답변·1~2분 설명을 작성했다. 대화형 CLI 스크립트는 pywinpty 미설치로 재실행하지 않고 기존 자동 회귀와 과거 프로세스 증거를 구분했다.
- 검증 컨테이너는 정리됐고 기존 Compose 4개는 동일 ID·healthy를 유지했다. 실제 `.env`/서버/Slack·원격 Git은 변경하지 않았고 기존 작업/bin/도 보존했다. 보완된 bootJar를 생성했다. 다음은 13-1 설계이며 커밋/푸시는 별도 요청 전 수행하지 않는다.
- 최종 `git diff --check` 통과, 변경 문서 12개의 상대 링크 166개 누락 0개를 확인했다. API 명세에 남아 있던 인증/인가 미구현 표현도 현재의 역할 제어/고객 소유권 미구현 구분으로 바로잡았다.

## 12-7 최소 검증 도구·격리 fixture — 2026-10-02

- 테스트 전용 `Stage12Workload`/`Stage12LoadRunner`와 S2 전용 `Stage12LoadIntegrationTest`를 추가했다. 집중/분산·동시성 1/8·200건·3회, 분리 계좌 warm-up, 생성 DB 확인, 합성 UUID/계좌 fixture, READ_ONLY/REPEATABLE_READ 완료 관측과 계좌별 잔액 대조를 준비했다. 업무 코드·migration은 변경하지 않았다.
- 실행 시 기존 PostgreSQL/Kafka Testcontainers 구성과 임시 loopback 웹 서버를 사용한다. 외부 URL/DB 인자는 없고 FDS/복구/알림/수동 명령은 false, 임시 역할 토큰은 메모리에만 둔다. 결과는 build/stage12-load 아래 합성 fixture/허용된 환경 정보/요약 JSON이며 원문 예외·응답·헤더를 저장하지 않는다. 실제 기동/격리 동작 검증은 아직 남는다.
- 일반 test/build에서 부하 태그를 제외하고 별도 `stage12Load` task로 분리했다. 이 task는 단계 종료 opt-in이며 일반 전체 build 성공이 S2 부하 완료를 뜻하지 않는다. S1/S3~S7까지 모두 자동화한 것은 아니며 기존 회귀/운영 절차를 재사용하고 부족한 실제 HTTP/SQL 검증은 종료 작업에서 보완한다.
- 빠른 검증: `.\gradlew.bat test --offline --tests '*Stage12WorkloadTest' --tests '*Stage12LoadRunnerTest'` **35초 성공, XML 기준 2개 클래스·12개 테스트·실패/오류/건너뜀 0**. 전체 테스트 소스 컴파일은 했지만 통합 테스트는 실행하지 않았다. 생성 상한/분배/금액/분위수, 202와 완료 구분, 응답 불명인데 DB 반영된 경우, 관측 실패/기한, 전체 합이 같은 계좌별 오차, 비밀 제외를 대역으로 확인했다.
- `.\gradlew.bat stage12Load --dry-run --offline` **14초 성공**으로 task 연결만 확인했다. 출력의 SKIPPED는 dry-run이며 Docker/실제 부하 성공 기록이 아니다. 실제 부하·통합/전체 build·서버/DB/Slack·`.env` 변경·커밋/푸시는 하지 않았다. 기존 변경과 bin/을 보존했다.
- [도구 안내](STAGE_12_TOOLS.md)에 공유 JVM/누적 데이터·단일 Consumer·polling 지연·기한/관측 한계·아직 수집하지 않은 환경 증거를 명시했다. 계획 시나리오는 모두 NOT_RUN이다. 다음은 최신 전체 회귀 + 별도 S2 부하 + 나머지 필수 시나리오의 종료 검증·필수 보완·인수 기록·면접 복습이다.
- `git diff --check` 통과, 변경 문서 6개의 상대 링크 128개 누락 0개를 확인했다. README/개요/현재 단계/다음 작업을 종료 검증 대기로 맞췄다.

## 12-6 성능·장애 검증 계획 — 2026-10-02

- [검증 계획](STAGE_12_VALIDATION_PLAN.md)에 실제 HTTP 보안/정상 경로, 집중·분산 부하, 멱등성/업무 실패, DB/Kafka/Redis 장애·복구, PENDING SQL/캐시/비용의 7개 시나리오를 정의했다. 모두 NOT_RUN이며 실행 성공이나 12단계 완료 기록이 아니다.
- 부하는 동시성 1/8 × 집중/분산, 별도 계좌 warm-up 20건 후 200건씩 3회 반복으로 계획했다. requestId별 DB 완료와 payload, 계좌별/전체 잔액을 대조하고 202/실제 완료·HTTP 시간/완료 관측 지연·표본/고유 건수를 분리한다. 기한 초과/불명 결과를 실패 확정으로 바꾸지 않는다.
- 테스트 자원만 장애 주입, 실발송 차단, 예외 시 복원, 고정 입력/시간 상한과 증거 보존을 정했다. Kafka 단절의 readiness 한계와 Redis WARMING_UP/FDS 이력 부족의 정상 정책을 반영했다. 임의 TPS 목표/성능 개선을 미리 주장하지 않는다.
- 다음은 12-7 최소 실행 도구와 격리 fixture 구현이며 대역 기반 빠른 검증만 한다. 실제 프로세스·통합/전체 build·부하/장애 실행은 12단계 종료에 모으고 이후 인수·면접 복습 문서를 작성한다. MDC/대시보드 등 기존 장기 목표를 이번 완료로 취급하지 않는다.
- 이번 작업은 문서 5개만 변경했다. `git diff --check` 통과, 해당 문서의 상대 링크 119개 누락 0개와 현재/다음 단계 일관성을 확인했다. 컴파일·테스트·Docker·실제 DB·HTTP·서버/Slack·`.env` 변경·커밋/푸시는 수행하지 않았다. 기존 코드 변경과 bin/은 보존했다.

## 12-5 PENDING 관측 — 2026-10-02

- 인증된 info에 `backlog`를 추가했다. 완료 거래의 FDS PENDING과 알림 PENDING만 독립 SELECT로 조회하며 건수·하한 여부·DB 시각 기준 최장 대기 초·관측 시각을 제공한다. 처리 설정 네 개를 함께 표시하고 기능 비활성화 중에도 적체를 관측한다. 선점/복구/발송·FAILED/PROCESSING·Kafka lag는 포함하지 않는다.
- 시간순 최대 1,001행을 골라 count는 1,000 상한으로 표시하고 초과는 하한으로 구분한다. 성공/실패 모두 완료 후 10초 캐시하고 JVM 내 갱신을 공유한다. 조회 실패는 UNKNOWN/null이며 0건이나 이전 성공으로 위장하지 않는다. 전용 query timeout은 각 2초지만 연결 획득·직렬 조회·캐시 대기를 포함한 HTTP deadline이 아니다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*operations.*Test' --tests '*ApplicationProfileConfigurationTest' --tests '*DemoSecurity*Test'`. **40초 성공, XML 기준 11개 클래스·58개 테스트·실패/오류/건너뜀 0**. 컴파일과 빠른 단위/설정/보안 테스트만 실행했다. 빈 결과/상한 경계/실패 독립성/캐시 만료·실패 후 회복/동시 갱신 공유/JSON 필드/기동 시 DB 접근 없음/기능 플래그를 확인했다.
- JDBC 대역과 SQL 문자열 확인이며 실제 PostgreSQL 실행·실행 계획·timeout·HTTP/부하 인수는 아니다. LIMIT가 검색/정렬 비용 상한을 보장하지 않으므로 데이터 규모별 비용과 인덱스 필요성을 단계 종료 때 확인한다. migration/인덱스·외부 모니터링 서버를 선행 추가하지 않았다.
- [PENDING 관측 계약](PENDING_BACKLOG.md)과 README/개요/API/운영/설계 기록을 갱신했다. `git diff --check` 통과, 변경 문서 7개의 상대 링크 124개 누락 0개를 확인했다. 전체 build·Docker/Testcontainers·실제 DB/Slack·서버 재시작·커밋/푸시는 하지 않았다. 기존 변경·bin/·실제 `.env`·토큰은 보존했다. 다음은 성능·장애 검증 시나리오 설계이며 통합 실행은 12단계 종료에 모은다.

## 12-4 최소 처리 지표 — 2026-10-02

- 기존 Micrometer에 요청/Consumer/FDS Timer와 RETRY 결정 Counter를 추가했다. 고정 outcome/source만 태그로 사용하고 요청 ID·계좌·예외 원문·토큰은 넣지 않는다. 측정 clock은 업무 재시도 clock과 독립이며 호출당 finally에서 한 번 기록한다. registry의 등록/기록 RuntimeException은 고정 경고 한 번으로 격리하여 기존 반환/예외를 보존한다.
- 요청 ACCEPTED는 publish 정상 반환, Consumer COMPLETED_STATE는 재전달 포함 완료 상태 반환, RECOVERY_RETURNED는 복구 경로 반환일 뿐 새 이체/DLT 건수가 아니다. FDS SKIPPED·FINISH_RETURNED·INSUFFICIENT_HISTORY·ERROR와 EVENT/RECOVERY/MANUAL을 구분했다. commit 결과 불명은 ERROR 관측이지 rollback 확정이 아니다. 트랜잭션·내부 재시도·ACK 순서·수동 boolean 의미는 변경하지 않았다.
- metrics exposure를 추가하되 `/actuator/metrics/` 아래 이번 네 이름의 GET만 READER/OPERATOR에게 허용한다. 목록/다른 이름/다른 메서드/Prometheus는 계속 차단한다. 지표 미등록 시 404 가능성과 메모리 소실·표본/종단 지연 구분은 [처리 지표 계약](PROCESSING_METRICS.md)에 기록했다. 외부 모니터링 서버·DB count/적체 조회·lag·p95/p99는 추가하지 않았다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*ProcessingMetricsTest' --tests '*TransferRequestServiceTest' --tests '*TransferRecordProcessorTest' --tests '*FdsProcessingServiceTest' --tests '*DemoSecurity*Test' --tests '*ApplicationProfileConfigurationTest'`. 최종 **31초 성공, XML 기준 7개 클래스·72개 테스트·실패/오류/건너뜀 0**. 최초 compileTestJava에서 기존 직접 생성 테스트의 생성자 호환 오류를 확인해 호환 생성자를 유지했다. 통합 테스트 소스도 컴파일되지만 해당 테스트는 실행하지 않았다.
- SimpleMeterRegistry/서비스 대역으로 호출·재전달·재시도·복구 반환/오류·FDS 건너뜀/이력 부족/마무리 반환·원본 예외 보존과 고정 태그를 확인했다. 보안은 대역 endpoint에 실제 필터를 적용했다. 실제 관리 endpoint HTTP·DB/Kafka/Redis/commit 이벤트·부하 검증이 아니며 12단계 종료에 모아 실행한다.
- README/개요/설계/API/보안/운영 안내를 갱신했다. `git diff --check` 통과, 문서 8개의 상대 링크 116개 누락 0개를 확인했다. 실행 중 서버·Docker·DB·`.env`·토큰·Slack은 변경하지 않았고, 전체 build·통합 테스트·커밋/푸시는 하지 않았다. 기존 변경과 bin/은 보존했다. 새 코드는 서버 재시작 후 적용된다. 다음은 12-5 적체·지연 관측 범위 설계다.

## 12-3 운영 상태·readiness — 2026-10-01

- `TransferConsumerHealthIndicator`와 health 그룹 설정을 추가했다. readiness=readinessState/db/transferConsumer, liveness=livenessState다. 비활성 Consumer는 DISABLED/UP으로 중립 처리하고 활성 부모/자식의 누락·정지·일시정지·조회 오류는 DOWN이다. Kafka 연결/할당/lag 또는 전체 이체 완료를 증명하지 않으며 readiness 신호 자체가 API 직접 호출을 차단하지 않는다.
- 인증된 info의 `operations`에 Consumer 상태, FDS 설정·복구 scan snapshot, 알림 설정·메모리 halted·DB 목적지 상태를 제공한다. FDS는 최근 시작/종료/완료 시각과 NEVER_RUN/RUNNING/COMPLETED/FAILED/INTERRUPTED를 관측하며 기존 실패 후 재시도·배치/interrupt/트랜잭션 경계를 유지한다. 스캔 완료를 전체 거래 FDS 성공으로 해석하지 않는다.
- 목적지는 최대 한 행 SELECT와 DB 시각으로 STOPPED/COOLDOWN/OPEN을 분류한다. 누락/실패는 MISSING/UNKNOWN이고 비활성화 시 DB 조회를 생략한다. 전용 SQL timeout=2초이며 connection 획득을 포함한 HTTP 전체 deadline은 아니다. 조회로 초기화/잠금/복구/발송하지 않는다. 계좌/거래/비밀값/원문 오류를 표시하지 않는다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*operations.*Test' --tests '*FdsRecoverySchedulerTest' --tests '*FdsRecoverySchedulingConfigurationTest' --tests '*NotificationSchedulerTest' --tests '*ApplicationProfileConfigurationTest' --tests '*DemoSecurity*Test'`. 최종 **26초 성공, XML 기준 11개 클래스·63개 테스트, 실패/오류/건너뜀 0**. 초기 대역 재설정 오류와 health 그룹 테스트의 Boot probe 자동 구성 누락을 보완한 뒤 같은 범위로 통과했다.
- 메모리 내 Boot health 그룹에서 DB/Consumer 대역 DOWN과 liveness UP, 종료 준비 상태 OUT_OF_SERVICE를 검증했다. 실제 JDBC SQL/카프카 이벤트/HTTP 응답/소켓/Slack 검증은 아니며 통합 테스트·전체 build는 12단계 마지막에 수행한다. 사용자 실행 중 서버·Docker·DB·토큰·`.env`·기존 작업을 변경하지 않았고 커밋/푸시도 하지 않았다. 새 코드는 이후 웹 서버 재시작 시 적용된다.
- [운영 상태 계약](OPERATIONS_HEALTH.md), API/README/개요/보안/설계 결정을 갱신했다. 사용자 제공 12-2 수동 인증 결과도 아래에 기록했다. `git diff --check` 통과, 변경 문서 7개의 상대 링크 109개 누락 0개를 확인했다. 다음은 12-4 최소 처리 지표 설계다.

## 12-2 API 접근 제어 — 2026-10-01

사용자 수동 확인 추가: 실제 서버 시작·health 정상 응답, 무인증 계좌 조회 401, 조회자 토큰의 계좌 조회 `404 ACCOUNT_NOT_FOUND`, 조회자 빈 계좌 생성 요청 403, 실행자 같은 요청 `400 INVALID_REQUEST`(필수 필드 오류)를 확인했다. 사용자 제공 결과이며 에이전트가 서버를 재기동/직접 HTTP 호출한 검증이 아니다. 계좌 생성·실제 이체 쓰기 검증을 수행한 것으로 해석하지 않는다.

- 표준 Spring Security Bearer 필터 + 로컬 `DemoTokenIntrospector`를 추가했다. 서로 다른 두 난수 토큰의 SHA-256 hex만 외부 주입하며 누락/형식 오류/동일 해시는 웹 기동을 거절한다. 고객 로그인/JWT/만료/개인별 회수는 추가하지 않는다. 토큰 원문을 principal 속성/응답/설정 오류에 넣지 않는다.
- 조회는 READER/OPERATOR, 계좌 생성·이체 POST는 OPERATOR만 허용한다. 정확한 health/liveness GET만 공개하고 readiness/info GET은 조회 권한을 요구한다. 미등록 경로·메서드는 기본 거절한다. 401/403 JSON·no-store와 401 Bearer challenge, 내부 ERROR dispatch와 직접 /error 차단을 구현했다.
- 헤더 인증만 허용하고 query/form/cookie·Basic·폼 로그인·세션 저장을 사용하지 않는다. 이 조건에서 CSRF 비활성화, cross-origin 거절, local 127.0.0.1 바인딩을 적용했다. non-web 컨텍스트는 웹 보안 Bean을 만들지 않는다. 실제 운영 CLI 재실행은 하지 않았다.
- 기존 Controller 테스트는 실행자 권한으로 유지하고 별도 실제 토큰 필터 테스트에서 무인증/오토큰/역할별 조회·쓰기·서비스 호출 차단/미등록 경로·메서드/토큰 전달 위치/세션 미생성/CORS/ERROR dispatch를 확인했다. Actuator 경로 테스트는 대역 Controller를 쓰므로 실제 health contributor 연결 검증이 아니다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*DemoTokenIntrospectorTest' --tests '*DemoSecurity*Test' --tests '*AccountControllerTest' --tests '*TransferControllerTest' --tests '*TransferResultControllerTest' --tests '*ApplicationProfileConfigurationTest'`. 최종 **53초 성공, XML 기준 7개 클래스·65개 테스트·실패/오류/건너뜀 0**. 최초 의존성 다운로드 실행의 테스트 컴파일 오류와 다음 실행의 테스트 MVC 구성 누락을 수정한 뒤 같은 범위로 통과했다.
- [데모 보안/토큰 준비](DEMO_SECURITY.md), API 계약·README·개요·설계 결정을 갱신했다. 실제 `.env` 직접 열람/수정·토큰 생성·DB/Slack·Docker·통합 테스트·전체 build·커밋/푸시는 하지 않았다. 기존 11단계 변경과 `bin/`은 보존했다. 소단계 빠른 검증이며 실제 웹 소켓/관리 endpoint·non-web CLI/DB/Kafka/Redis 회귀는 12단계 종료에 남긴다.
- 문서 검증: `git diff --check` 통과, 문서 6개의 상대 링크 101개 누락 0개, PowerShell 예제 2개 구문 오류 0개(실제 토큰 생성/서버 실행 없이 Parser만 사용).

## 12-1 보안·운영 범위 — 2026-10-01

- 사용자가 접근 제한 데모를 선택해 [DEMO_SECURITY.md](DEMO_SECURITY.md)에 범위를 확정했다. READER는 합성 계좌/결과 조회, OPERATOR는 조회+계좌 생성/초기 잔액+이체 요청, 운영 CLI는 별도 호스트 접근/비밀 검증으로 분리한다. 고객 계좌 소유권·회원가입·JWT 발급/외부 IdP는 추가하지 않는다.
- 공개 최소 health 경로와 그 밖의 기본 거절, 로컬 바인딩/원격 암호화·접근 제한, 비밀값/로그 정책, 12-2 검증 기준을 정했다. 상세 인증 방식/CSRF/CORS/설정 키는 12-2 구현 범위다.
- 실제 Controller 4개 API, build.gradle의 보안 의존성 부재, Actuator 노출 설정과 Compose loopback 포트를 읽어 현재 상태와 계획을 구분했다. 현재 HTTP 인증/인가는 없으므로 공개 서비스로 취급하지 않는다.
- 문서만 변경했으며 코드/의존성/환경변수/DB/방화벽 변경·실발송·컴파일/테스트·커밋/푸시는 하지 않았다. 기존 11단계 변경과 사용자 데이터는 보존했다.
- 검증: `git diff --check` 통과, 변경 문서 6개의 상대 링크 98개 누락 0개. OWASP REST/Authorization과 Spring Security CSRF 공식 자료를 정책 근거로 확인했다.

## 11단계 실발송 확인·마무리 — 2026-10-01

- 사용자가 직접 격리 PostgreSQL `fds-slack-test-db`(25432/slack_test)를 준비하고 실행 JAR의 migration으로 테이블을 생성했다. 합성 Alert 1건을 직접 삽입한 뒤 notification/dispatch를 이번 실행에만 활성화했다. max-attempts=1·빈 retry-delays·batch-size=1이며 기존 Consumer/FDS는 껐다.
- 사용자 제공 증거: Slack 실제 수신, alertId=1/transferId=1, notification_status=SENT, attempt_count=1, failure_code=NULL, sent_at=`2026-10-01 07:37:38.019147+00`(한국 16:37:38). 16:40:27의 JPA/Hikari 정상 종료 로그도 확인했다. 에이전트가 실발송을 반복하거나 DB를 다시 조회하지 않았다.
- 합성 Alert 이후 경로의 실제 Slack 확인이며 이체/Kafka/FDS부터 시작한 통합 실발송은 아니다. 사용자는 새 Webhook을 로컬 `.env`에 넣었다고 확인했으며 비밀 URL은 문서에 기록하지 않는다. 구 URL 폐기는 안내했지만 별도 API 검증하지 않았다.
- 인수 기록·복습·정책·운영 안내·README·개요·설계 결정의 현재 보류 표시를 완료로 갱신했다. 과거 9월 30일의 보류 기록과 726개 테스트 결과는 당시 이력으로 유지했다.
- 이번 변경은 문서만 수정했다. 코드/설정 변경·테스트 재실행·외부 발송·커밋·푸시는 하지 않았다. 사용자 테스트 DB는 삭제하지 않았다. 다음은 12-1의 운영 모델/권한 범위 결정이며 미결정 보안을 선행 구현하지 않는다.
- 문서 검증: `git diff --check` 통과, 변경 문서 8개의 상대 링크 92개 누락 0개. 현재 완료/다음 단계 표현과 과거 검증 이력을 구분했다.

## 11-6 자동 검증·복습 — 2026-09-30

- 사용자 요청으로 대단계 종료 통합 검증을 실행했다. Docker가 사용자 설치 경로로 이동해 CLI를 찾지 못했으나 사용자 기동 후 `C:\Users\jws02\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe`에서 엔진 29.6.2를 확인했다. 재설치/기존 데이터 삭제는 하지 않았다.
- NotificationIntegrationTest와 SlackHttpIntegrationTest 추가. 최초 두 클래스 15개 테스트는 51초에 통과했다. 실제 선점 commit/트랜잭션 밖 HTTP, 동시 선점, 마지막 시도의 목적지 대기, 만료/늦은 결과, 수동 한도와 감사 실패 rollback, JSON/429/redirect/503/응답 timeout·크기 제한을 확인했다.
- V5→V6 기존 상태/evidence 보존·후보 SQL 검증을 추가한 뒤 `.\gradlew.bat clean build --offline` **7분 30초 성공**. XML 기준 **73개 클래스·726개 테스트, 실패/오류/건너뜀 0**. 새 DB 10개·HTTP 7개 포함. 상속 테스트 재실행이 포함된 실행 수이며 고유 시나리오 수와 구분한다.
- `python scripts/verify_stage11_smoke.py --docker '<확인한 Docker CLI 경로>'` **4개 인수 묶음 통과**: 실제 대화형 비밀 거절, ID 확인 거절, 독립 JVM의 만료된 수동 작업 복구/예산 보존, 검토 없는 resume 거절 및 cooldown 보존 재개. 성공 RETRY/Slack 전송은 실행하지 않았다. 임시 DB 컨테이너와 검증 JVM은 종료/정리했고 기존 Compose DB/.env/bin/은 보존했다.
- [인수 기록](STAGE_11_ACCEPTANCE.md)과 [복습·예상 면접 질문](STAGE_11_REVIEW.md)을 작성했다. 사용자의 질문에 따라 [운영 안내](NOTIFICATION_OPERATIONS.md)에 직접 콘솔/DB 변화를 확인하는 방법도 추가했다.
- 실제 Slack 채널은 사용자가 아직 준비하지 않았다고 답해 보류했다. 실제 외부 요청·기본 활성화·운영 DB V6 이관·커밋·푸시는 하지 않았다. 전체 자동 검증 성공을 실제 Slack 연동 완료로 취급하지 않는다.

## 11-5 복구·수동 명령 — 2026-09-29

- 스캔 시작 시 만료 PROCESSING을 FAILED/OUTCOME_UNKNOWN으로 정리하고 남은 자동 예산만 예약한다. 미기록 Retry-After 가능성 때문에 목적지를 중단하며 무조건 자동 재개하지 않는다. 수동 소진/만료에는 새 예약이나 기회 환불이 없다.
- 결과 commit 실패에는 새 읽기 트랜잭션으로 동일 시도를 재확인하지만 재전송/추측한 FAILED 기록은 하지 않는다. 스케줄러는 보수적으로 정지한다.
- 비공개 대화형 일회 명령 RETRY/RECOVER/RESUME을 추가했다. 대상 ID 재확인·운영 라벨/고정 사유·공유 비밀 검증과 non-web/일반 작업 비활성화/작업자 종료·중복 위험 확인을 요구한다. RESUME은 대기 제한 검토도 요구하고 기존 cooldown을 지우지 않는다. 개인 인증/RBAC나 타 JVM 종료 검증은 아니다.
- 수동 선점/표식/시작 감사와 결과/종료 감사는 각각 같은 트랜잭션이다. Alert당 추가 한 번만 허용하며 자동 예약이 있는 FAILED·SENT·PROCESSING은 수동 선점하지 않는다. 감사 실패는 전파한다. 실제 rollback/원자성 증명은 11-6에 남긴다.
- 검증: `.\gradlew.bat test --offline --tests '*Notification*Test' --tests '*Slack*Test' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 최종 성공(35초), XML 기준 **15개 클래스·160개 실행, 실패/오류/건너뜀 0**. 복구 테스트 클래스에서 상속한 기존 상태 테스트 13개 재실행을 포함한 수치다. 컴파일·대역 기반 전이/호출 순서/설정/비밀 검증이며 실제 SQL/HTTP 테스트가 아니다.
- [운영 안내](NOTIFICATION_OPERATIONS.md)를 추가하고 정책·개요·README를 갱신했다. Docker·통합 테스트·전체 build·실제 Slack 전송·커밋·푸시는 하지 않았다. 기존 변경·`.env`·`bin/`은 보존했다.

## 11-4 전송 흐름 연결 — 2026-09-29

- 후보 조회 → 목적지/Alert 잠금과 선점 commit → 트랜잭션 밖 HTTP → 별도 결과 commit을 연결했다. DB 시각과 destination → alert 잠금 순서를 사용하고, 순차 스케줄러는 batch 상한을 적용한다.
- 429 목적지 대기는 Alert 횟수 소진과 무관하게 저장한다. 만료한 시도는 Alert를 덮어쓰지 않지만 목적지 중단/대기 제한은 반영한다. 응답 이후에도 최소 전송 간격을 적용한다.
- 저장/예상 밖 실행 오류에는 해당 스케줄러를 정지한다. 미해결 PROCESSING이 하나라도 있으면 재시작 뒤에도 새 선점을 차단한다. 만료 복구·결과 재확인·수동 실행은 11-5에 남으며 현재 자동으로 이 차단을 해제하지 않는다.
- 자동 전송에는 `app.notification.enabled=true`와 `app.notification.dispatch.enabled=true`가 모두 필요하다. 둘 다 기본 false이며 실제 Slack 전송·기존 PENDING 소비를 활성화하지 않았다.
- 검증: `.\gradlew.bat test --offline --tests '*Notification*Test' --tests '*Slack*Test' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(35초). XML 기준 **13개 클래스·132개 테스트, 실패/오류/건너뜀 0**. 신규 28개를 포함하며 컴파일·대역 기반 순서/실패/설정 검증이다. 실제 DB 잠금/commit·V6 적용·네트워크 동작 검증은 아니다.
- Docker·통합 테스트·전체 build·실제 Slack·커밋·푸시는 수행하지 않았다. 기존 변경과 `.env`, `bin/`을 보존했다.

## 11-3 전송 클라이언트 완료 — 2026-09-29

- SlackDeliveryResult에 성공/안전한 원인/Retry-After/목적지 중단 여부를 담고 모순된 조합을 거절한다. DB 상태나 재시도 횟수를 변경하지 않는다.
- SlackWebhookEndpoint는 HTTPS·정확한 hooks.slack.com 호스트·정해진 services 경로만 허용한다. user-info/port/query/fragment/인코딩 우회는 거절하고 toString/오류 원인에 비밀 URL을 포함하지 않는다. 알림 true일 때만 SLACK_WEBHOOK_URL을 필수 검증하고 클라이언트/Formatter Bean을 만든다. Bean 생성만으로 전송하지 않는다.
- SlackWebhookClient는 Jackson JSON POST, redirect 금지, 설정된 timeout과 응답 전체 완료 대기 한도, 응답 4096바이트 제한을 적용한다. 한 호출에서 sendAsync 한 번만 실행하며 자체 재시도/DB 접근/스케줄러는 없다. timeout/취소가 외부 전송 취소를 보장하지 않는다.
- 200/ok 성공, 429 대기값 보존 또는 잘못된 헤더에 목적지 중단, 5xx 제한 재시도 분류, 입력 오류/목적지 거절/예상 밖 응답을 구분한다. 연결 거절·연결 timeout 이외 전송 오류는 보수적으로 결과 불명이다. interrupt는 취소 시도 후 interrupt 플래그와 안전한 예외로 상위에 전파한다. 원문 응답/예외/URL은 결과/로그에 담지 않는다.
- 실제 Slack·가짜 HTTP 서버·DB/Docker·전체 build는 실행하지 않았다. 전송/헤더/timeout 검증은 HttpClient 대역을 사용하며 실제 네트워크 동작은 11-6에 남긴다. 기존 11-1/11-2 변경과 .env·bin/은 보존하고 커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat test --offline --tests '*Slack*Test' --tests '*NotificationPropertiesTest'` 성공(34초), XML 기준 **5개 클래스·73개 테스트, 실패/오류/건너뜀 0**. URL 거절/비밀값 비노출, 조건부 Bean, JSON POST, 성공/오류/429 헤더, timeout 취소, interrupt 플래그, 응답 크기 제한을 대역으로 확인했다. 실제 네트워크 재시도나 TLS/timeout 효력을 입증한 것은 아니다.

## 11-3 첫 작업: 메시지 Formatter — 2026-09-29

- 사용자 요청으로 SlackMessageFormatter만 구현했다. 저장된 Alert에서 알림/거래 ID·허용된 규칙 코드·위험 점수·UTC 생성 시각·이력 상태를 문자열로 만든다. 사기 확정/확률이 아니라는 문구를 포함한다.
- historyStatus는 AVAILABLE/WARMING_UP만 표시하고 누락·미확인·잘못된 타입은 UNKNOWN으로 둔다. 전체 evidence·계좌·금액·임의 문자열을 출력하지 않는다. 알 수 없는 규칙과 저장 식별자/시각 누락은 안전한 고정 오류로 거절한다.
- 순수 Formatter이며 Spring Bean/DB 조회/상태 변경/JSON 직렬화/HTTP 전송을 추가하지 않았다. 후속 서비스는 필요한 연관 ID가 읽기 가능한 상태에서 호출해야 한다. 실제 lazy loading 경로 검증은 후속 통합 범위다.
- 11-3 전체 완료가 아니다. 다음은 SlackDeliveryResult와 Webhook 설정/HTTP 클라이언트다. 기존 11-1/11-2 변경·.env·bin/을 보존하고 Docker·통합 테스트·실제 Slack 전송·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat test --offline --tests '*SlackMessageFormatterTest'` 성공(34초), 단위 11개·실패/오류/건너뜀 0. 정상 메시지·이력 부족/미확인·허용 규칙·임의 멘션/URL 거절·민감 필드 제외·필수 metadata를 확인했다. `git diff --check` 통과. 실제 HTTP/DB 동작 검증은 아니다.

## 11-2 알림 저장 구조·상태 전이 — 2026-09-28

- V6에 FraudAlert 알림 metadata/PROCESSING/CHECK와 단일 목적지 제어 테이블을 추가했다. 기존 V1~V5·상태·evidence는 보존하며 기존 SENT의 시각을 추측하지 않는다. 실제 migration은 실행하지 않았다.
- FraudAlert에 자동 선점/결과/만료 전이를 추가했다. 시도 번호·기한을 검사해 늦은 쓰기를 거절하고 정확한 재시도 가능 코드/시각/횟수로 재선점을 제한한다. 수동 사용 표식은 자동 예산 부활을 막으며 실제 수동 실행/감사는 11-5 범위다.
- NotificationDestination은 URL 없이 중단 사유와 전송 재개 시각을 보관한다. cooldown을 단축하지 않고 운영 resume 전이도 대기 시각을 보존한다. 실제 잠금/운영 승인/영속 서비스는 아직 없다.
- app.notification 초기 설정과 유효성 검증을 추가했다. 기본 false를 유지하며 HTTP·Repository·스케줄러·Webhook 설정/연결은 추가하지 않았다. 문서에 구버전 작성자 종료와 DB 검증 보류를 명시했다.
- 새 패키지 폴더 생성은 권한 오류 후 해당 3개 폴더 생성 권한으로 진행했다. 기존 11-1 문서 변경·.env·bin/을 보존했다. Docker·통합 테스트·전체 build·DB 적용·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FraudAlertNotificationTest' --tests '*NotificationDestinationTest' --tests '*NotificationPropertiesTest' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(32초). XML 기준 **5개 클래스·46개 테스트, 실패/오류/건너뜀 0**. 객체 전이·설정 바인딩과 기존 Alert 서비스 회귀이며 실제 DB 영속/동시성 검증은 아니다. `git diff --check`와 변경 문서 상대 링크 검사도 통과했다.

## 11-1 Slack 알림 정책 — 2026-09-28

- [Slack 알림 정책](SLACK_NOTIFICATION.md)을 정리했다. commit된 Alert당 알림 하나, DB 기반 선점/재시작 복구, 트랜잭션 밖 HTTP, 제한 재시도와 목적지 cooldown/중단, 수동 한 번과 감사 경계를 후속 구현 계약으로 정했다.
- 초기 자동 3회·30/120초 backoff·30초 기한·단일 순차 작업자이며 응답 유실 시 중복 가능성을 허용하되 전달을 보장하지 않는다. 기존 Alert UNIQUE를 Slack exactly-once로 설명하지 않는다.
- 기존 NotificationStatus는 PENDING/SENT/FAILED다. PROCESSING·시도 metadata·목적지 제어의 저장 구조는 11-2에서 추가하며 이번에는 구현하지 않았다. 실제 Slack 연결은 11-6 테스트 채널에서 확인한다.
- 문서만 변경했다. 코드·migration·설정·테스트·Docker·Slack 호출·커밋·푸시는 하지 않았다. 10단계 563개/프로세스 4개 통과는 과거 근거이며 이번 정책의 검증 결과가 아니다. 기존 bin/을 보존했다.
- 검증: `git diff --check` 성공, 변경 문서 5개의 상대 링크 73개 누락 0개. README·개요·진행·결정·정책의 11-1 설계 완료/11-2 다음 작업 및 실제 전송 미구현 표시를 대조했다. 공식 Slack Webhook/Rate limits 문서의 성공 응답·429/Retry-After·비밀값 취급을 확인했다.

## 10단계 최종 인수 완료 — 2026-09-28

커밋 인수인계: 사용자 요청으로 10단계 구현·migration·테스트·인수 스크립트·문서를 함께 커밋 대상으로 정리했다. `.env`와 IDE 생성물 `bin/`은 제외하고 보존한다. 이번 Git 작업에서는 테스트를 재실행하지 않았으며 위 전체 563개와 별도 프로세스 인수 4개 묶음의 근거를 유지한다. 커밋 ID와 실제 원격 반영 여부는 `git log -1 --oneline` 및 `git status -sb`로 확인한다.

- 사용자 요청으로 남은 CLI·JVM 재시작·commit 응답 유실 검증을 수행했다. Docker가 꺼져 있어 시작 후 엔진을 확인했고 기존 Kafka/Compose 데이터는 변경하지 않았다.
- `scripts/verify_stage10_smoke.py` 추가. Windows pywinpty 가상 콘솔로 실제 JAR/JVM을 실행하며 새 임시 PostgreSQL/Redis와 loopback TCP 중계기를 사용한다. 수동 선점 INSERT 뒤 서버의 COMMIT 완료 응답을 관측한 정확한 연결에서 응답 보류/유실을 주입한다. 애플리케이션 예외 대역으로 대체하지 않았다.
- `.\gradlew.bat bootJar --offline` 성공(9초, 4개 UP-TO-DATE). `python scripts/verify_stage10_smoke.py --docker '<Docker CLI 전체 경로>'` 성공: **4개 인수 묶음 통과**, 종료 코드 0. 잘못된 비밀값·숨김 입력/종료, 정상 수동 실행/새 JVM 중복 거절, JVM 종료 뒤 실제 타이머의 만료 마감/PENDING 복구, 실제 TCP commit 응답 유실 뒤 상태 보존/재시작 마감을 확인했다. 잔액 90.00/10.00 유지, 수동 감사 3건, 중단/응답 유실 거래 Alert 0건이다.
- 이번에 애플리케이션 코드는 바꾸지 않았다. 기존 전체 58개 클래스·563개 통과와 별도의 프로세스 인수 결과이며 전체 테스트를 불필요하게 반복하지 않았다. 상세 조건·재현 방법·보장하지 않는 범위는 [인수 결과](STAGE_10_ACCEPTANCE.md)를 따른다.
- 생성 컨테이너/임시 volume은 소유 label과 ID 확인 후 정리했다. 기존 Kafka healthy, 기존 정지된 Compose 컨테이너·.env·bin/을 보존했다. Docker Desktop은 켜 두었고 커밋·푸시는 하지 않았다.
- 최종 문서/스크립트 점검: `git diff --check`, Python AST 구문 검사 성공. 주요 문서 9개의 상대 링크 85개에서 누락 0개이며 현재 상태·다음 작업을 10단계 완료/11단계 정책 설계로 맞췄다.

## 10단계 대단계 자동화 검증 — 2026-09-28

- Docker 엔진이 처음에는 꺼져 있어 Docker Desktop 시작 후 준비 상태를 확인했다. 기존 Kafka healthy는 보존하고 PostgreSQL/Redis/Kafka Testcontainers만 검증에 사용한다. 로컬 DB에 migration을 실행하거나 기존 메시지를 소비하지 않는다.
- FdsRecoveryIntegrationTest에 V3→V5 기존 데이터 보존/CHECK, 후보 SQL, SKIP LOCKED와 동시 선점, 만료 회수/늦은 완료, 수동 기회/감사 rollback/만료 마감, 감사 정렬/완료 우선, 조회 스냅샷을 추가했다. 기존 9단계 8개 테스트를 상속하므로 전체 개수를 모두 새 시나리오라고 표현하지 않는다.
- 첫 통합 실행: 19개 중 2개 실패(1분 4초). 실제 RedisCommandExecutionException이 `ERR FDS_WRONG_KEY_TYPE`를 반환해 분류기가 일반 실패로 기록했고, 조회 스냅샷 테스트는 abstract Repository 메서드에 callRealMethod를 시도했다.
- Redis 명령 예외 타입에서 정확한 `ERR ` 접두사만 제거한 뒤 기존 허용 목록을 적용하도록 수정했다. 스냅샷 테스트의 count는 동일 트랜잭션에 참여하는 JdbcTemplate으로 읽도록 수정했으며 원래 Repository count 동작은 다른 실 DB 조회 테스트로 확인한다.
- 재검증 `.\gradlew.bat test --offline --tests '*FdsRecoveryIntegrationTest' --tests '*FdsFailureClassifierTest'` 성공(1분 8초), 통합 19개+분류기 단위 22개 통과. 이후 실제 Redis 반영 후 주입 DB 잠금 실패/재시도, 결과 불명 상태 보존, 실제 Spring 타이머 호출 테스트를 추가해 전체 build에 포함했다.
- [10단계 복습·면접 질문](STAGE_10_REVIEW.md)과 [인수 범위/잔여 항목](STAGE_10_ACCEPTANCE.md)을 작성했다. 실제 CLI 숨김 입력/프로세스 종료, 실제 JVM 재기동/commit 응답 유실 검증을 자동화 테스트와 구분한다. 전체 결과는 아래에 기록한다.
- 최종 `.\gradlew.bat clean build --offline` 성공: **8분 28초, 58개 클래스·563개 테스트, 실패/오류/건너뜀 0**. PostgreSQL·Redis·Kafka 회귀를 포함한다. FdsRecoveryIntegrationTest는 21개(기존 상속 8개+신규 13개), 분류기 22개, 예약 설정 7개다. 실제 타이머 테스트의 DB/처리 서비스는 대역이며 실제 SQL/Redis 스캔은 별도 통합 테스트로 검증했다.
- V4/V5는 격리된 테스트 DB에서 검증했다. 로컬 DB 이관·Consumer/FDS 활성화는 하지 않았다. 종료 시 테스트 컨테이너는 정리되고 기존 Kafka healthy만 남았다. 기존 .env·bin/과 작업 변경을 보존했으며 커밋·푸시는 하지 않았다.
- 후속 문서 마무리: 앞선 도구 사용 한도로 누락된 최종 결과를 반영하고 기존 XML 보고서의 563개/실패 0을 재집계했다. 이번에는 문서만 수정하며 빌드·테스트·Docker 실행은 반복하지 않는다. 하위 소단계의 미검증 표기는 당시 이력이며 최신 검증 범위는 이 절과 인수 문서를 따른다.
- 문서 검증: `git diff --check` 성공, 변경 문서 9개의 상대 파일 링크 82개에서 누락 0개. README·개요·진행·정책·API·복습의 자동화 완료/운영 인수 잔여 구분을 맞췄다. 이번 문서 정리에서도 커밋·푸시는 하지 않았다.

## 10-6 수동 복구 경계/운영 안내 — 2026-09-28

- 공개 HTTP 대신 opt-in 일회성 ApplicationRunner를 추가했다. non-web/FDS 활성화/자동 스캔 및 Consumer 비활성화 모드만 허용하며 대화형 콘솔의 공유 비밀값을 외부 SHA-256 설정과 비교한다. 대상 ID 재확인과 제한된 operator 라벨·고정 사유를 요구하고 context를 닫는다. 개인별 인증은 아니며 OS 접근 제한/작업 승인을 전제로 한다.
- V5는 fds_manual_used와 거래당 PK인 수동 실행 감사 테이블만 추가한다. 기존 상태·횟수·원인은 바꾸지 않는다. metadata가 있는 완료 거래의 자동 한도 소진·재시도 시각 없음·확인된 일시 실패·기본 5분 이내 조건만 한 번 허용한다. 같은 행 잠금/기한/시도 번호와 기존 실행 경로를 사용한다.
- 선점과 사유/시작 감사를 같은 트랜잭션에 저장하고 finish/fail/만료 마감의 결과 감사도 상태 변경과 묶었다. 감사 쓰기 건수가 1이 아니면 실패시킨다. 실제 원자성/rollback은 아직 미검증이다. 수동 시도 후 자동 한도가 변경돼도 새 예산을 주지 않으며 만료 시 재실행 없이 마감한다.
- [수동 운영 안내](FDS_MANUAL_RECOVERY.md)에 승인·비밀값·실행 명령·결과 해석·장애/만료 대응을 기록했다. 비밀값 확인은 앱 시작/Flyway 권한을 대신하지 않고 시작 DB 접근은 프롬프트 이전에 발생할 수 있다. 실제 명령/DB 데이터는 실행·변경하지 않았다.
- V5 실제 적용·콘솔/동시성·감사 rollback·재시작 검증은 10단계 전체 검증에 남긴다. 이번에는 소단계 단위 테스트만 수행하며 Docker·앱 실행·전체 build·커밋·푸시를 하지 않는다. 기존 변경·.env·bin/을 보존한다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsManual*Test' --tests '*AccountTransferFds*Test' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FdsRecovery*Test' --tests '*TransferResultServiceTest'` 성공(40초). XML 기준 **10개 클래스·96개 테스트, 실패/오류/건너뜀 0**. 최초 42초 통과 후 감사 쓰기 건수 확인을 보완하고 동일 범위를 재검증했다. 모의 JDBC/설정과 Entity 전이 검증이며 실제 DB 원자성이나 콘솔 동작 검증이 아니다.

## 10-5 결과 조회 — 2026-09-28

- GET /api/transfers/requests/{requestId}와 응답 DTO·조회 Service를 추가했다. 완료 거래 우선, 메시지 FINAL_FAILURE만 있으면 UNKNOWN, 둘 다 없으면 404 결과 미확인이다. FDS 실패를 이체 실패로 표현하지 않으며 UNKNOWN은 응답용 enum에만 존재한다.
- 조회 Service는 독립 readOnly/REPEATABLE_READ/10초 트랜잭션이다. 거래/FDS/Alert 수와 감사 조회를 같은 DB 스냅샷에서 읽도록 선언했다. 계좌 관계나 Alert evidence를 응답에 직렬화하지 않는다. 이체/이벤트/복구 서비스를 호출하지 않는다.
- 메시지 감사는 requestId·FINAL_FAILURE·FAILED로 한정하고 createdAt DESC/id DESC의 첫 행을 선택한다. 완료 거래가 있으면 감사는 조회하지 않는다. FDS/메시지 코드는 기존 enum 허용 목록을 쓰고 알 수 없는 저장값은 안전한 일반 코드로 치환한다.
- 예상 밖 거래 상태는 503, 저장소와 트랜잭션 시작/종료 오류도 조회 Controller 범위에서 503으로 변환한다. 원문 예외를 응답/해당 오류 로그에 넣지 않는다. 성공/404/503은 no-store이며 아직 인증/인가가 없어 로컬·접근 제한 데모 범위다.
- 실제 DB 스냅샷·감사 정렬·Alert count SQL은 단계 종료 통합 검증 대상이다. 기존 변경·.env·bin/·기본 비활성화를 보존한다. Docker·V4 적용·앱 실행·통합 테스트·전체 build·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*TransferResult*Test' --tests '*TransferControllerTest' --tests '*AccountControllerTest'` 성공(1분 6초). XML 기준 **4개 클래스·40개 테스트, 실패/오류/건너뜀 0**. 조회 Service·MockMvc와 기존 접수/계좌 API 회귀를 포함한다. DB는 mock이며 트랜잭션 애너테이션 확인을 실제 DB 스냅샷 검증으로 표현하지 않는다.

## 10-4 제한된 복구 스캔 — 2026-09-27

- FdsRecoverySchedulingConfiguration은 aggregation.enabled와 recovery.enabled가 모두 true일 때만 스케줄러와 예약 기능을 등록한다. 기본 false는 유지한다. 최초 대기도 scan-interval(기본 30초)이며, 이후 배치 완료 후 같은 간격으로 실행하는 fixed delay다.
- FdsRecoveryCandidates가 REQUIRES_NEW/readOnly/10초 조회에서 DB statement_timestamp() 기준 유예 PENDING·재시도 도래 일시 FAILED·non-null 기한 만료 PROCESSING의 ID만 최대 batch-size(기본 20개) 반환한다. 완료 시각/ID 순서이며 실제 선점은 기존 recover의 행 잠금 안에서 재검사한다.
- 기간/횟수 초과 행도 후보에서 미리 제외하지 않아 기존 claim 경로가 종료할 수 있게 한다. 기한 없는 기존 PROCESSING은 제외한다. 별도 스캔 트랜잭션 종료 뒤 거래별 recover를 순차 실행하며 배치 전체를 하나의 트랜잭션에 묶지 않는다.
- 후보 조회 실패는 해당 회차를 종료하고 다음 회차에 재조회한다. 개별 복구 실패는 나머지 후보를 계속 처리한다. 로그는 거래 ID/예외 타입만 남기고 예외 원문은 출력하지 않는다. interrupt를 보존하고 다음 후보 실행을 멈춘다.
- 단일 인스턴스 기준이다. 여러 인스턴스의 전역 배치 상한/분산 스캔 락/공정성을 보장하지 않는다. 오래 잠긴 선두 후보나 반복 장애가 있으면 뒤 후보가 지연될 수 있다. SQL 성능·실제 DB 시간 경계·스캔/Listener 경쟁은 대단계 종료 검증 범위다.
- 기본 비활성화·기존 변경·.env·bin/을 보존했다. V4 적용·Docker·앱 실행·통합 테스트·전체 build·커밋·푸시는 하지 않는다. 초기 단위 실행은 62개 중 2개가 mock JdbcTemplate의 Spring 초기화 호출을 DB 작업과 구분하지 못해 실패했고 해당 검증을 수정했다. 최종 결과는 아래에 기록한다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsRecovery*Test' --tests '*FdsProcessingServiceTest' --tests '*FdsStateServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(31초), XML 기준 **7개 클래스·62개 테스트, 실패/오류/건너뜀 0**. 모의 타이머로 30초/1500ms fixed delay 등록, 두 활성화 조건, 배치 상한/실패 격리/interrupt, 후보 SQL 바인딩을 확인했다. 실제 SQL 실행·시간 경과·DB 트랜잭션을 검증한 것은 아니다.

## 10-3 복구 선점·오류 분류 — 2026-09-27

- AccountTransfer.claimFds가 잠금 안에서 최초/복구 공통 판단을 한다. 복구 PENDING은 완료 후 30초 유예, FAILED는 확인된 일시 장애 코드와 nextRetryAt 도래, PROCESSING은 non-null 기한 만료가 필요하다. 기한 없는 기존 PROCESSING과 완료/종료 실패는 변경하지 않는다.
- 최초 포함 최대 3회와 집계 allowedLateness(기본 5분)를 적용한다. 정확히 5분이면 선점 가능하고 초과 시 FDS_EVENT_TOO_OLD로 마감한다. 만료된 마지막 시도는 FDS_LEASE_EXPIRED로 종료해 영구 PROCESSING을 방지한다. 실패의 횟수 소진은 마지막 원인을 유지하고 nextRetryAt을 비운다. 실제 이체 상태·잔액·기존 Alert는 변경하지 않는다.
- FdsStateService.beginRecovery는 recovery.enabled=true일 때만 동작하고 FOR UPDATE SKIP LOCKED로 단건을 선점한다. 누락/경합 행은 건너뛰고, DB 시각과 현재 상태로 재확인한다. 새 시도는 번호 증가·시작/기한 저장과 같은 짧은 트랜잭션이며 DB 정본 이벤트를 반환한다. 실제 SQL 경쟁은 아직 미검증이다.
- FdsProcessingService.recover는 기존 실행 경로를 공유한다. Redis 호출은 DB 트랜잭션 밖, Alert/종료는 같은 새 트랜잭션이며 이전 시도·기한 만료는 쓰기를 거절한다. 새 실패 분류 후 확인된 일시 장애만 30/60초 재시도 시각을 기록한다. 자동 스캔·HTTP·수동 운영 진입점은 추가하지 않았다.
- 오류 분류는 Redis 연결/명령 timeout의 타입과 DB SQLState 40001/40P01/55P03/08001만 재시도 허용한다. TransactionSystemException과 08006/08007/40003은 결과 불명으로 처리하고 새 트랜잭션에서 조회하되 PROCESSING을 추측 변경하지 않는다. 조회 자체가 실패해도 남은 상태는 이후 기한 회수 대상으로 둔다. Lua의 알려진 오류는 고정 안전 코드로 변환하고 기타 오류는 비재시도 FDS_PROCESSING_FAILED다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*AccountTransferFds*Test' --tests '*FdsFailureClassifierTest' --tests '*FdsRecoveryPropertiesTest' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(33초), XML 기준 **8개 클래스·79개 테스트, 실패/오류/건너뜀 0**. 첫 실행은 제한된 환경에서 Wrapper 다운로드 접근이 막혔고 사용자 Gradle 캐시 접근 권한으로 재실행했다.
- 기존 FdsIntegrationTest의 변경된 실패 기록 메서드와 원인 코드 기대값만 맞췄으며 소스 컴파일 외 통합 테스트 실행은 하지 않았다. V4 적용·실제 SKIP LOCKED/재선점 경쟁·commit 결과 불명·DB rollback·Redis 연결 통합 검증은 10단계 종료에 남긴다. Docker·전체 build·앱 실행·커밋·푸시는 하지 않았고 이전 변경·.env·bin/을 보존했다.

## 10-2 복구 기반 구현 — 2026-09-27

- V4에 처리 시작/기한/다음 재시도 시각과 일관성 CHECK를 추가했다. V1~V3는 변경하지 않았다. 기존 행의 상태·횟수·원인은 그대로 두고 새 열은 null로 남긴다. 기존 PROCESSING의 일괄 FAILED 변환은 안전 검토에서 차단되어 적용하지 않았고, 이관이 필요하면 별도 승인을 받는다.
- AccountTransfer의 최초 PENDING 선점에 시도 증가와 시작/기한 기록을 묶었다. 현재 PROCESSING·시도 번호·시작 이후/기한 이전 조건으로 종료 권한을 검사한다. 기한과 같은 시각에도 종료를 거절한다. 기한 없는 기존 PROCESSING은 소유/만료로 추측하지 않으며 자동 회수하지 않는다.
- 기존 FdsStateService에 DB clock_timestamp()와 기한 설정을 연결했다. Alert 저장 전후 기한을 확인하며 최종 검사 실패는 트랜잭션 rollback 대상이다. 실제 DB rollback은 이번 단위 테스트로 검증한 것이 아니다.
- app.fds.recovery 기본값은 비활성화, 스캔 30초/20건, PENDING 유예 30초, 기한 60초, 최대 3회, 재시도 30/60초다. 양수 밀리초 단위·최대 1일, 배치 1~1000, 횟수 1~10과 지연 목록 길이를 검증한다. 재시도 시각 계산만 제공하며 실제 실패 분류/재선점/스케줄러/조회 API는 아직 없다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*AccountTransferFdsMetadataTest' --tests '*FdsRecoveryPropertiesTest' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*AccountTransferTest' --tests '*ApplicationProfileConfigurationTest'` 성공(35초). XML 기준 **6개 클래스·44개 테스트, 실패/오류/건너뜀 0**. 만료 경계·이전 시도 거절·잘못된 전이의 무변경·설정 검증·기존 처리 경로를 확인했다.
- V4 실제 적용·DB 제약·잠금/rollback 통합 검증은 10단계 종료에 수행한다. Docker·전체 build·앱 실행·커밋·푸시는 하지 않았다. `.env`와 기존 `bin/`을 보존한다. 배포 전 구버전 FDS 실행을 모두 종료해야 하며 혼합 버전 실행은 지원하지 않는다.

## 10-1 정책 정리 — 2026-09-27

- [FDS 복구·조회 정책](FDS_RECOVERY.md)을 작성했다. 초기값은 30초 스캔/최대 20건, PENDING 유예 30초, 처리 기한 60초, 최초 포함 자동 3회, 실패 후 30/60초 재시도다. 측정 기반 운영 수치가 아닌 후속 구현 기준이다.
- 확인된 일시 장애만 재시도한다. 기존 포괄 실패를 자동 재시도 대상으로 바꾸지 않는다. 이력 부족·5분 초과·유실은 DB 재구성 대신 평가 불가 사유를 남긴다. 만료/시도 번호 보호와 제한된 수동 대응의 원칙도 기록했다.
- 조회는 완료 거래/FDS 결과와 메시지 단위 실패를 구분한다. 거래 미조회만으로 이체 실패나 접수 성공을 단정하지 않는다. API_SPEC에 미구현 계약을 분리했다.
- 문서만 변경했다. 코드·migration·설정·테스트 실행·Docker·커밋·푸시는 하지 않았다. 마지막 전체 검증은 9단계의 432개 통과이며 이번 정책의 검증 근거가 아니다.
- 검증: `git diff --check` 성공, 변경 문서 6개의 상대 파일 링크 정상. 현재 구현/미구현 계획 표시, 재시도 초기값, 조회의 UNKNOWN/404 의미를 문서 간 대조했다. 기존 `bin/`은 보존했다.

## 9단계 종료 검증 — 2026-09-26

커밋 인수인계: 사용자 요청으로 9단계 코드·설정·단위/통합 테스트·복습 문서를 함께 커밋 대상으로 정리했다. `.env`와 IDE 생성물 `bin/`은 제외하고 로컬에 보존한다. 이번 Git 작업에서는 테스트를 재실행하지 않았으며 직전 전체 432개 통과 근거를 유지한다. 원격 반영 여부와 커밋 ID는 `git log -1 --oneline` 및 `git status -sb`로 확인한다.

- RedisFdsWindowIntegrationTest와 FdsIntegrationTest를 추가했다. 격리된 Redis 7.4.2/PostgreSQL 16.4 컨테이너만 사용하며 test 프로필의 Redis 제외는 해당 FDS 테스트에서만 덮어쓴다. 기존 앱/Consumer 비활성화·로컬 데이터·기존 Kafka 컨테이너는 보존한다.
- 초기 파일/CLI 조회는 실행 도구 지연과 사용자별 Docker 설치 경로의 접근 제한으로 늦어졌다. 실제 Docker CLI 경로는 `C:\Users\jws02\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe`였고, 권한 있는 읽기 확인으로 Engine 29.6.2와 기존 Kafka healthy를 확인했다. Docker 재설치/설정 변경은 하지 않았다.
- `compileTestJava --offline` 성공(51초). 이후 `.\gradlew.bat test --offline --tests '*RedisFdsWindowIntegrationTest' --tests '*FdsIntegrationTest'` 성공(1분 25초), 새 통합 15개 통과. Lua 정밀도·중복/충돌·동시/순서 역전·지연/미래 거절·손상/정책·경계/pruning·용량·TTL와 DB/Listener 저장·중복 경쟁·최초 선점·실제 Alert rollback·이체 실패 격리를 확인했다.
- 이력 fixture를 갖춘 실제 Listener 완료와 실패 기록 자체 장애 시 PROCESSING 보존 2개를 추가한 뒤 전체 `.\gradlew.bat clean build --offline` 성공: **13분 10초, 47개 클래스·432개 테스트, 실패/오류/건너뜀 0**. XML 보고서로 확인했다. Redis 통합 9개와 FDS DB/Listener 통합 8개를 포함하며 기존 PostgreSQL/Kafka 회귀도 통과했다. 이번 실행은 이전 전체 빌드보다 오래 걸렸고 단순 실행 시간 차이를 코드 성능 저하의 근거로 해석하지 않는다.
- [9단계 복습·면접 질문](STAGE_9_REVIEW.md)을 작성했다. 모범 답변·대안/선택 이유·장애/동시성 꼬리 질문·관측 이력의 한계·1~2분 답변을 포함한다. 실제 검증 수치는 이 절의 최종 결과를 따른다.
- 종료 후 docker ps에는 시작 전부터 있던 로컬 Kafka healthy만 남았다. 테스트 컨테이너는 정리됐으며 기존 로컬 데이터·.env·Consumer/FDS 기본 false·기존 bin/을 변경하지 않았다. `git diff --check`와 변경 문서 상대 링크를 확인했다. 커밋·푸시는 하지 않았다.

## 9-6 Listener 연결·상태 전이 — 2026-09-26

- AFTER_COMMIT Listener는 기존 완료 검증 뒤 활성화된 FdsProcessingService를 호출한다. 기본 aggregation.enabled=false와 Consumer=false는 유지한다. 실제 앱/로컬 데이터에 실행하지 않았다.
- 짧은 REQUIRES_NEW/READ_COMMITTED/10초 트랜잭션에서 거래 행 잠금으로 PENDING만 PROCESSING으로 바꾸고 시도 횟수를 1 증가시킨다. PROCESSING/COMPLETED/FAILED 재호출은 건너뛴다. 최초 선점만 구현했으며 자동 재시도·회수는 없다.
- DB의 완료 시각/금액/계좌를 정본 이벤트로 반환한다. 이후 NOT_SUPPORTED 조정 서비스가 DB 트랜잭션 밖에서 Redis를 호출한다. 이벤트의 완료 시각을 그대로 집계에 신뢰하지 않아 DB timestamp 정밀도 차이도 피한다.
- 종료는 거래 행 잠금과 시도 번호 확인 후 Alert 저장(MANDATORY)과 FDS 최종 상태를 동일 새 트랜잭션에 묶는다. AVAILABLE이면 Alert 유무와 관계없이 COMPLETED(평가 완료)다. WARMING_UP은 탐지 Alert를 저장하되 FAILED/FDS_INSUFFICIENT_HISTORY로 남긴다.
- 처리 예외는 별도 트랜잭션에서 현재 시도에만 FAILED/FDS_PROCESSING_FAILED를 기록한다. 이미 완료되거나 다른 시도가 된 상태를 덮어쓰지 않는다. 실패 기록 자체의 예외는 suppressed로 보존하고 Listener에서 기록한다. DB에는 원문 예외/비밀값 대신 고정 오류 코드만 저장한다.
- begin commit 결과 불명·JVM 종료·실패 기록 불가 시 PENDING/PROCESSING이 남을 수 있다. 10단계에서 고착 회수·재시도·오래된 거래 재평가 정책을 구현한다. 이력 부족 거래는 시간이 흐른다고 과거 창이 채워지는 것이 아니다.
- 이번 범위는 컴파일·관련 빠른 단위 테스트뿐이다. 실제 잠금 경쟁·트랜잭션 rollback·Redis 실행·이체 후 전체 연결은 9단계 종료 통합 검증 대상으로 남긴다. Docker·전체 build·커밋·푸시는 하지 않았다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FraudAlertServiceTest' --tests '*TransferCompletedEventListenerTest' --tests '*TransferPostCommitServiceTest' --tests '*AccountTransferTest'` 성공(53초). 6개 클래스·38개 테스트, 실패/오류/건너뜀 0. 거래 Entity는 실제 객체, 외부 저장소/서비스는 대역이며 애너테이션 확인을 실제 DB 트랜잭션 검증으로 표현하지 않는다. `git diff --check`와 변경 문서 상대 링크 검사도 통과했다.

## 9-5 FraudAlert 저장 — 2026-09-26

- FraudAlertService가 스냅샷을 순수 평가하고 commit된 COMPLETED 거래·출금 계좌·밀리초 완료 시각을 확인한 뒤 MATCHED 규칙을 저장한다. REQUIRES_NEW/READ_COMMITTED/10초 쓰기 트랜잭션 안에 해당 호출의 Alert들을 묶는다.
- 기존 UNIQUE에 대한 INSERT ON CONFLICT DO NOTHING 후 조회한다. 재처리 시 최초 evidence·점수·검토/알림 상태·시각을 덮어쓰지 않는다. 다른 무결성/저장 오류는 전파한다. V1/Entity는 변경하지 않았다.
- JSONB 근거에 규칙·정확한 관측값/임계값(십진 문자열)·창 길이·평가/관측/이력 시작 시각·이력 상태·위험 점수·버전을 포함한다. 점수 기본값 40/60/50은 교육용 등급이며 사기 확률이 아니다.
- WARMING_UP도 MATCHED만 저장하며 정상/FDS COMPLETED로 바꾸지 않는다. 빈 반환값은 정상 판정이 아니다. Listener·FDS 상태 전이·Slack은 미연결이고 기본 비활성화를 유지한다.
- 컴파일 및 빠른 단위 검증만 수행한다. DB SQL 실행·동시 중복 경쟁·실제 rollback·JSONB 왕복·Redis/Lua는 9단계 종료 검증 대상으로 남긴다. 단위 테스트의 애너테이션 확인은 실제 트랜잭션 검증이 아니다. Docker·통합 테스트·전체 build·커밋·푸시는 하지 않았다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FraudAlertServiceTest' --tests '*FdsRuleEvaluatorTest' --tests '*FdsAggregationConfigurationTest'` 성공(58초), 3개 클래스·32개 테스트, 실패/오류/건너뜀 0. 최초 31개 통과 뒤 기본 비활성화/명시적 활성화 Bean 검증을 추가해 위 명령으로 재확인했다. `git diff --check` 및 변경 문서 5개의 상대 파일 링크 검사 통과. 기존 9-2~9-4 변경과 사용자 생성 `bin/`은 보존했다.

## 9-4 규칙 평가 — 2026-09-25

- FdsRuleEvaluator가 집계 스냅샷을 입력받아 HIGH_FREQUENCY/HIGH_AMOUNT_SUM/MANY_DISTINCT_RECIPIENTS를 모두 평가한다. 횟수 5·금액 5,000,000.00·수취인 4 기본 임계값은 app.fds.rules로 설정한다. 기준과 같아도 MATCHED다.
- 규칙별 관측값·적용 임계값·실제 창 길이·판정과 원본 스냅샷(거래/계좌/기준 시각/관측 시각/이력 시작/이력 상태)을 불변 결과로 반환한다. DB Entity나 HTTP DTO가 아니다.
- WARMING_UP에서 기준 이상은 MATCHED, 미달은 INSUFFICIENT_HISTORY다. AVAILABLE 미달만 NOT_MATCHED이며 실제 거래가 안전하다는 확정 의미는 아니다. 빈 matches만으로 정상 판정하면 안 된다.
- 잘못된 집계값·시각·이력 상태를 거부한다. 창 길이는 별도 평가 설정에서 재추측하지 않고 실제 집계 스냅샷에서 가져온다.
- Redis/DB 접근·위험 점수·Alert 저장·Listener 연결·FDS 상태 변경은 추가하지 않았다. 집계 기본 비활성화와 기존 변경을 보존했다. 통합 테스트·Docker·전체 build·커밋·푸시는 실행하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsRuleEvaluatorTest' --tests '*FdsWindowCalculatorTest' --tests '*RedisFdsWindowStoreTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(19초). 5개 클래스·36개 테스트, 실패/오류/건너뜀 0. 세 규칙의 직전/동일/직후, 복수 탐지, 이력 부족, 불변 근거, 설정 변경·검증과 집계 단위 회귀를 확인했다. 테스트 소스 컴파일 외 실제 Redis/Lua 통합 실행은 하지 않았다. `git diff --check`와 문서 링크 검사도 통과했다.

## 9-3 Redis 집계 — 2026-09-25

- 계좌별 Sorted Set + 금액/수취인 Hash + 이력 metadata와 Lua 단일 호출 저장소를 추가했다. transferId 중복 확인·충돌 거절·pruning·TTL·관측 행 조회를 묶고 Java BigDecimal로 합산한다.
- 밀리초 `(t-window, t]`, 현재 거래 포함. 허용 지연 5분, 보관 20분, idle TTL 1시간, 계좌당 1,000건 상한을 설정으로 관리한다. 초기/전체 키 유실 후 이력 부족은 WARMING_UP, 부분 상태 손상/용량 초과/너무 오래된 거래는 오류로 처리한다.
- `app.fds.aggregation.enabled=false`로 기본 비활성화. Listener·Alert·FDS 상태 전이는 아직 연결하지 않았다. 기존 9-2 변경과 .env를 보존했다.
- 실제 Redis/Lua·Docker·통합 테스트·전체 build·커밋·푸시는 실행하지 않았다. 단위 검증은 Java 계산과 설정, Redis 대역 호출 계약에 한정한다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsWindowCalculatorTest' --tests '*RedisFdsWindowStoreTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 최종 성공(19초), 4개 클래스·18개 테스트 통과. 전체 테스트 소스는 컴파일했으며 해당 네 클래스만 실행했다.
- 첫 컴파일의 DefaultRedisScript 리소스 초기화 API 사용을 수정했고, 설정 테스트의 mock Bean 생명주기 호출을 실제 Redis 연결과 구분하도록 고친 뒤 통과했다. `git diff --check` 및 문서 파일 링크 확인 성공. Lua 자체 실행 성공으로 표현하지 않는다.

## 9-2 Redis 연결 준비 — 2026-09-25

- Boot 버전 관리에 따르는 Redis starter를 추가했다. 별도 RedisConfig나 Redis Repository는 만들지 않고 StringRedisTemplate 자동 구성을 사용한다.
- 공통 연결/명령 timeout 2초, Redis Repository 스캔 비활성화. local은 기존 `.env`의 REDIS_PORT(기본 16379), prod는 기본값 없는 REDIS_URL을 사용한다. 실제 `.env`는 변경하지 않았다.
- 기존 test 프로필에서 Redis/Reactive Redis 자동 구성을 제외한다. 9단계 Redis 통합 테스트 작성 시 이 제외를 격리된 Testcontainers 설정으로 대체해야 한다. 이 설정은 FDS 테스트 완료나 실제 Redis 연결 성공을 뜻하지 않는다.
- 이번 범위는 연결 준비뿐이다. 집계/Lua/FDS 서비스·Alert 저장·TTL 정책은 추가하지 않았다. Docker·통합 테스트·전체 build·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --tests '*ApplicationProfileConfigurationTest'` 성공(26초). local REDIS_PORT 매핑·prod REDIS_URL 매핑·test 자동 구성 제외 및 공통 timeout/Repository 설정 3개 테스트 통과. 전체 테스트 소스도 컴파일했지만 다른 테스트는 실행하지 않았다. 실제 Redis 접속 성공을 검증한 것은 아니다. `git diff --check`도 통과했다.

## 이전 단계 완료 근거

8-4 복구 연결과 8-5 Topic 확인 후 V3 메시지 상태·동일 트랜잭션 행 잠금을 추가했다. 실제 PostgreSQL NOWAIT의 SQLState 55P03을 STOP으로 처리하도록 보완하고 전체 검증을 완료했다. 잔액+COMPLETED 및 실패 감사+FAILED 원자성, 미완료 경합 차단, V3 backfill을 확인했다. Consumer는 명시적 실행을 위해 기본 false를 유지하며 이번에 로컬 앱을 실행하거나 기존 메시지를 소비하지 않았다.

원격 커밋 0d6dab6의 테스트 보완과 로컬 추가 보완 뒤 사용자의 대단계 마무리 요청으로 실제 통합 테스트를 실행했다. 소단계 당시 미실행 기록은 과거 이력으로 보존한다. 다른 PC의 WSL 제약은 이 PC에 해당하지 않았으며, 인수 항목별 근거·미검증 범위는 [8단계 인수 현황](STAGE_8_ACCEPTANCE.md)에 기록한다.

보완 전 전체 `clean build --offline`는 2026-09-24 성공(6분 6초): 35개 클래스·332개 테스트, 실패/오류/건너뜀 0개다. 이번 보완의 전체 통합 검증 결과로 재사용하지 않는다. 실제 로컬 Topic 검증도 이전 실행 근거로 보존한다.

## 커밋 준비 및 단계 복습 — 2026-09-25

- 사용자 요청으로 8단계 변경·인수 검증·복습 문서를 커밋 대상으로 정리했다. `.env`는 제외하며 애플리케이션 코드는 추가 변경하지 않았다.
- 복습 Q3의 최종 실패 저장 경계를 실제 V3 구현과 맞췄다: 새 보호 트랜잭션(REQUIRES_NEW)에 감사 저장(MANDATORY)이 참여한다. 발행 확인 감사의 별도 트랜잭션과 구분한다.
- 이번 작업에서는 테스트를 반복 실행하지 않았다. 직전 전체 353개 통과 근거를 유지하며 `git diff --check`와 커밋 대상·문서 내용을 확인한다. 9단계 구현 전에 8단계 구현/테스트 설명과 예상 면접 질문을 복습한다.

## 보완 후 전체 검증 — 2026-09-24

- 사용자 요청으로 8단계 대단계 종료 검증을 재개했다. Docker Desktop 설치 경로가 현재 PATH에 없어 실제 설치 위치의 docker.exe로 Engine 29.6.2 응답을 확인했다. 시스템 PATH나 Docker 설정은 변경하지 않았다.
- 첫 `.\gradlew.bat clean build --offline`: 5분 35초, 352개 중 5개 실패. MANDATORY 프록시 밖에서 Mockito spy 설정을 호출한 테스트 오류와 그 후속 오류, PostgreSQL NOWAIT 오류의 예외 변환 차이가 드러났다.
- 테스트는 AopTestUtils로 spy target에 예외를 주입하도록 수정했다. 실제 호출의 트랜잭션 프록시는 유지한다. 상태 저장소는 CannotAcquireLockException뿐 아니라 UncategorizedSQLException 안의 SQLState 55P03도 TransferMessageBusyException(STOP)으로 변환하도록 보완하고 단위 회귀를 추가했다.
- 위 첫 실행은 완료 증거가 아니다. 수정 후 재검증 결과는 이 절에 이어 기록한다. 로컬 데이터·기존 컨테이너·Consumer 기본값은 변경하지 않았다.
- 관련 9개 재검증(`TransferMessageTransactionsIntegrationTest`, `TransferMessageStateStoreTest`, Consumer 최초 감사 실패·ACK 실패 재전달): 1분 39초, 8개 통과/1개 실패. 실제 잠금 충돌 STOP, V3 backfill, 업무 rollback, Kafka 복구는 통과했다. 남은 실패는 Repository 예외 변환 후 타입이 InvalidDataAccessApiUsageException인 점을 테스트가 반영하지 않은 것으로, 타입·원인·주입 메시지를 함께 검증하도록 수정했다.
- 최종 `.\gradlew.bat clean build --offline`: **BUILD SUCCESSFUL, 5분 21초, 38개 클래스·353개 테스트, 실패/오류/건너뜀 0**. 테스트 XML로 확인했다. 새 처리권 통합 4개와 Kafka 실패 복구 통합 18개 모두 통과했다.
- 검증 종료 후 `docker ps`에는 기존 로컬 Kafka(healthy)만 남았다. 테스트 컨테이너는 정리됐고 로컬 DB 마이그레이션·기존 Topic 변경·앱 실행·커밋·푸시는 하지 않았다. Topic 준비 결과는 앞선 실제 검증 근거를 유지하며 이유 없이 반복하지 않았다.
- 8단계 구현·인수 검증 완료로 상태를 갱신했다. 기본 false는 검증 미완료가 아니라 명시적 활성화 정책으로 유지한다. 실제 환경에서는 구버전 작업 종료 → V3 적용 → Topic/offset 확인 후 활성화하며, 운영 배포·모든 rebalance/네트워크 장애·DLT exactly-once를 검증했다고 표현하지 않는다.

## 처리권 보호 보완 검증 — 2026-09-24

- V3 `transfer_message_state`, 메시지 식별자·상태 저장소·트랜잭션 경계·busy STOP 예외를 추가했다. 기존 V1/V2 및 Consumer 기본 false는 변경하지 않았다.
- 동일 트랜잭션에서 Settlement+COMPLETED 또는 최종 실패 감사+FAILED를 저장한다. 완료 재확인 MATCH도 잠금 아래 완료 상태로 기록하며, 이미 FAILED라면 기존 실패 복구로 진행한다. DLT와 확인 감사 경계는 유지한다.
- 실행: `.\gradlew.bat compileTestJava test --offline --tests '*TransferMessageTransactionsTest' --tests '*TransferMessageStateStoreTest' --tests '*TransferRecordProcessorTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferFailureClassifierTest' --tests '*TransferRetryPolicyTest'`.
- 최종 결과: **BUILD SUCCESSFUL, 33초, 6개 클래스·118개 테스트, 실패/오류/건너뜀 0**. 테스트 XML로 집계했다. 첫 단위 실행의 mock 재설정/기존 표식 대역 오류는 수정 후 재실행하여 통과했다.
- 신규 PostgreSQL 통합 테스트(미완료 경합, 잔액 rollback, 감사+상태 rollback, V2→V3 backfill)와 변경된 Kafka 통합 테스트는 **컴파일만 완료**했다. 이번 소단계에서는 Docker 명령·Testcontainers 실행·전체 clean build를 수행하지 않았다.
- README·개요·설계 결정·인수 현황·복습 문서를 동기화했다. `git diff --check` 성공. 기존 변경은 보존했고 커밋·푸시는 하지 않았다.
- V3 적용 전 구버전 Consumer/진행 중 트랜잭션 종료가 필요하다. 상태 자동 정리·혼합 rolling 배포·Kafka generation fencing·DLT exactly-once는 제공하지 않는다. 다음은 보완 후 8단계 전체 종료 검증이다.

## 다른 PC·새 작업을 위한 인수인계

- 2026-09-11 작업은 문서 정리다. 애플리케이션·설정·테스트 코드는 변경하지 않았고, 8단계 구현도 시작하지 않았다.
- 2026-09-13에는 사용자의 요청으로 1~6단계 복습·면접 가이드를 추가했다. [README의 단계별 가이드](../README.md)에서 질문·답변과 근거 코드로 이동한다. 기존 단계 완료 기록과 아래 후속 리뷰의 미해결 상태는 유지한다.
- 2026-09-16 후속 리뷰 보완: 정수 계좌 ID 역직렬화, MVC 404·405·415 보존, Producer metadata/buffer 대기 한도, 공유 `.env` 공통 문법 검증을 추가했다. 새 DB 트랜잭션과 commit 후 ACK 실패·Kafka 재전달 테스트도 보강했다. 아래 보완 기록에서 최종 검증 결과를 확인한다. 8단계는 시작하지 않았다.
- `STAGE_1_REVIEW.md`~`STAGE_6_REVIEW.md`에는 작성 당시의 미해결 표현이 일부 남아 있다. 과거 시점의 학습·복습 기록으로 보존하며, 현재 보완 상태는 이 문서의 "후속 리뷰 보완 — 2026-09-16" 절을 기준으로 판단한다.
- 2026-09-17에는 대화에서 정리한 8-1 오류 분류·재시도·감사·DLT·offset·재처리 정책을 [설계 결정](DECISIONS.md)에 반영했다. 문서 작업이며 Consumer 활성화나 애플리케이션·설정·테스트 변경은 하지 않았다.
- 같은 날 후속 8-2에서는 오류 분류·재시도 판단 코드와 잔액 한도 전용 예외를 작성하고 관련 단위 테스트 73개를 검증했다. 실제 Consumer는 기존 정지 정책을 유지한다.
- 2026-09-21에는 V2·AuditLog 생성 검증·멱등 저장/조회 Service와 관련 PostgreSQL 검증을 완료했다. 3개 클래스·45개 테스트 통과. 다음은 **8-4 DLT 발행·복구 연결 작업**이며, 시작 시 결과 재확인·재시도 실행·감사 표식·DLT·offset의 연결 순서를 세분화한다. Consumer는 여전히 기본 비활성화다.
- 같은 날 8-4의 첫 작업인 DLT 발행기와 관련 빠른 테스트 27개를 완료했다. 재개할 작업은 **실패 감사 저장 → DLT 발행 → 발행 확인 감사 저장의 복구 경계 연결**이다. 실제 Kafka 통합 검증·Consumer 연결·재시도/ACK 복구는 남아 있으며 8-4 전체 완료로 취급하지 않는다.
- 2026-09-23에는 위 복구 경계를 `TransferFailureRecoveryService`로 구현했다. 기존 표식에 따라 재개하며 실제 Consumer 연결과 PostgreSQL/Kafka 통합 검증은 남아 있다. 최신 범위·검증은 아래 9월 23일 기록을 기준으로 확인한다.
- 목적은 이체 완료 후 규칙 기반 사후 탐지·알림이다. 사전 차단이나 실제 금융기관 수준의 탐지 성능을 보장한다고 소개하지 않는다.
- [프로젝트 개요 10.1~10.8절](PROJECT_OVERVIEW.md)에 단계별 결정 범위와 완료 증거가 있다. 8-1 정책 중 8-2 분류·판단 코드를 작성했으며, 9~15단계의 미결정 정책·API·성능 수치는 아직 확정하거나 구현하지 않았다.
- 7단계 문서의 예외 전파 설명을 정정했다. AFTER_COMMIT 이벤트의 afterCompletion 경로는 Spring도 예외를 잡는다. catch가 ACK 유지의 필수 조건이라는 주장은 하지 않으며, [설계 결정](DECISIONS.md)의 버전별 공식 소스와 [7단계 복습](STAGE_7_REVIEW.md)을 따른다.
- 최신 전체 코드 검증은 **2026-09-24의 38개 클래스·353개 테스트 통과**다(`clean build --offline`, 5분 21초). 처리권 보호 보완 후 실제 통합 검증까지 완료했다. Consumer 명시적 활성화(기본 false)와 FDS 미구현 상태는 유지한다.
- 변경 문서가 담긴 커밋을 가져온 뒤 `git status --short`와 `git log -1 --oneline`으로 자신의 작업 상태·기준 커밋을 확인한다. 기존 변경과 `.env`는 보존한다.

## 테스트 운영 원칙

- 같은 대단계 안의 소단계에서는 컴파일과 변경 범위의 빠른 단위 테스트만 실행한다.
- 소단계에서는 통합 테스트(Docker·Testcontainers 포함)와 전체 `clean build`를 실행하지 않는다.
- 7단계 전체 또는 8단계 전체처럼 하나의 대단계가 모두 끝났을 때 통합 테스트와 전체 `clean build`를 한 번에 실행한다.
- 소단계 중 통합 테스트가 꼭 필요하다고 판단해도 필요 이유와 최소 검증 범위를 설명하고 사용자의 명시적인 사전 동의를 받은 뒤에만 실행한다. 단순 안내나 일반적인 구현 요청은 동의가 아니며, 응답이 없으면 실행하지 않는다.
- 실행한 테스트 명령과 결과는 이 문서의 "최근 검증"에 기록한다.

### 테스트 실행 시점 재확인 — 2026-09-23

- 사용자 요청에 따라 위 원칙과 AGENTS.md의 예외 규칙을 명확히 했다. 기존의 "먼저 알린 뒤 실행"은 폐기하고 "명시적인 사전 동의 후 실행"으로 변경했다.
- 이미 수행한 8-4 통합 테스트 결과는 과거 실행 기록으로 보존하며, 이후 소단계에서도 통합 테스트를 실행해도 된다는 근거로 사용하지 않는다. 남은 8단계 통합 검증은 대단계 전체 구현 종료 시 모아서 수행한다.
- 이번 변경은 문서만 수정했다. 컴파일·단위 테스트·통합 테스트·전체 빌드는 실행하지 않고 `git diff --check`와 문서 규칙·링크 일관성만 확인했다.

## 완료한 작업

- Spring Boot 3.5.16 기반 Gradle 프로젝트 구성
- Java 21 컴파일 타깃 설정
- Gradle Wrapper 추가
- Web, Validation, Actuator, 테스트 기본 의존성 추가
- `local`, `test`, `prod` 프로필 구성
- Actuator health 및 liveness/readiness probe 설정
- Spring context-load 테스트 작성
- GitHub 원격 저장소 연결 및 `main` 브랜치 푸시
- 다른 PC 작업 인수인계를 위한 `AGENTS.md`, 진행 상태, 설계 결정 문서 추가
- PostgreSQL, Redis, Kafka KRaft, Kafka UI용 Docker Compose 및 `.env.example` 추가
- 명시적인 구현 요청이 없으면 가이드와 리뷰만 제공하는 학습 우선 작업 규칙 추가
- PostgreSQL, Redis, Kafka KRaft, Kafka UI 실제 기동 및 연결 검증 완료
- Temurin JDK 21 설치 및 Java 21 Gradle toolchain 적용
- Spring Boot 3.5.16과 호환되는 Gradle Wrapper 8.10.2 구성 유지
- Docker Compose 호스트 포트를 `127.0.0.1`로 제한
- 프로젝트 목적, 최종 아키텍처, 핵심 설계와 단계별 로드맵을 정리한 `PROJECT_OVERVIEW.md` 추가
- Spring Data JPA, PostgreSQL Driver, Flyway 의존성 및 기본 설정 추가
- Testcontainers PostgreSQL과 `@ServiceConnection`을 사용한 context-load 통합 테스트 구성
- Docker Engine 29 환경에서 Testcontainers 테스트 재현성을 위해 테스트 JVM의 Docker API 버전을 `1.44`로 지정
- Flyway `V1__create_initial_schema.sql`로 Account, AccountTransfer, FraudAlert, AuditLog 테이블 구성
- 잔액·금액·동일 계좌·상태값 CHECK, requestId 및 FDS 탐지 결과 UNIQUE, FK와 조회 인덱스 구성
- FraudAlert 판단 근거를 PostgreSQL JSONB 객체로 저장하도록 스키마 구성
- TransferStatus, FdsStatus, AlertStatus, NotificationStatus 문자열 enum 작성
- Account, AccountTransfer, FraudAlert, AuditLog Entity와 V1 컬럼 매핑 작성
- 연관관계를 단방향 LAZY로 구성하고 cascade를 사용하지 않도록 제한
- FraudAlert의 `evidence`를 Hibernate JSON 타입으로 PostgreSQL JSONB에 매핑
- Account, AccountTransfer, FraudAlert, AuditLog Spring Data JPA Repository 작성
- Account 일반 조회와 구분되는 `PESSIMISTIC_WRITE` 전용 조회 메서드 구성
- requestId 및 `(transferId, ruleCode)` 조회 메서드로 멱등성 확인 기반 구성
- Testcontainers PostgreSQL에서 UNIQUE·CHECK 제약조건 통합 테스트 작성
- FraudAlert JSONB 왕복 저장·조회와 Account 비관적 쓰기 잠금 조회 테스트 작성
- DB의 `NUMERIC(19, 2)` 반올림에 의한 금액 변경을 막도록 도메인에서 정수부 17자리·소수부 2자리 검증 추가
- 두 Spring 테스트 클래스가 하나의 Spring 관리 PostgreSQL Testcontainer와 Context를 공유하도록 테스트 구성 통합
- Account 생성·단건 조회의 엔드포인트, 요청·응답, validation, HTTP 상태와 오류 형식을 `API_SPEC.md`에 정의
- `CreateAccountRequest` record에 계좌번호와 초기 잔액 Bean Validation 구성
- Entity를 직접 노출하지 않도록 `AccountResponse` record와 Entity 변환 팩터리 구성
- Account 생성 요청의 정상값, 필수값, 길이, 음수, 금액 정밀도 validation 단위 테스트 작성
- `AccountService`에 계좌 생성·단건 조회 트랜잭션과 응답 변환 구현
- 계좌번호 앞뒤 공백 정규화와 사전 중복 조회·DB UNIQUE 위반의 이중 방어 구현
- 중복 계좌번호와 존재하지 않는 계좌를 나타내는 업무 예외 구현
- `AccountController`에 `POST /api/accounts`, `GET /api/accounts/{accountId}` 구현
- 공통 오류 응답과 전역 예외 처리로 validation `400`, 미존재 `404`, 중복 `409`, 예상하지 못한 오류 `500` 매핑
- Mockito 기반 Account Service 단위 테스트로 생성·정규화·중복 이중 방어·조회·미존재 예외 검증
- MockMvc API 슬라이스 테스트로 생성·조회 응답, Location 헤더, validation, 잘못된 JSON·경로 변수와 `400`·`404`·`409`·`500` 오류 형식 검증
- Spring Kafka 의존성 추가
- 공통 Producer 설정에 `acks=all`, idempotence 활성화
- local·prod 프로필에 환경별 Kafka bootstrap server 설정
- `transfer-command` Topic 이름을 `app.kafka.topics` 사용자 정의 설정으로 분리
- `requestId`, 출금·입금 계좌 ID와 금액으로 구성한 불변 `TransferCommand` record 작성
- 필수값, 양수 계좌 ID, 서로 다른 계좌, 양수·정밀도 제한 금액을 메시지 생성 시 검증
- Kafka JSON payload를 네 필드로 고정하고 출금 계좌 ID를 Producer의 메시지 key로 사용하도록 결정
- TransferCommand 생성 규칙과 JSON payload 단위 테스트 작성
- 이체 요청 DTO와 Bean Validation, 동일 계좌 교차 필드 검증 구현
- Kafka String key·JSON value Serializer와 Java 타입 헤더 비활성화 설정
- 출금 계좌 ID를 key로 `transfer-command` Topic에 발행하고 Broker ack를 최대 5초 기다리는 Producer 구현
- 비동기 이체 요청을 `TransferCommand`로 변환하는 DB 트랜잭션 없는 Service 구현
- `POST /api/transfers`가 Kafka 발행 성공 후 `202 Accepted`와 requestId를 반환하도록 구현
- Kafka 발행 실패·시간 초과를 내부 정보 없는 `503 TRANSFER_REQUEST_UNAVAILABLE` 응답으로 변환
- 이체 요청 DTO·Producer·Service·MockMvc API 단위 테스트 작성
- Spring Kafka 테스트와 Testcontainers Kafka 의존성 추가
- Kafka Testcontainer를 `@ServiceConnection`으로 Spring Kafka bootstrap server에 연결
- 테스트 Context 시작 시 `transfer-command` Topic을 1 partition·replication factor 1로 명시적으로 생성
- 실제 Producer 발행 후 문자열 Consumer로 Topic, 출금 계좌 ID key와 네 필드 JSON payload 검증
- Java 클래스 경로에 종속되는 `__TypeId__` Kafka 헤더가 발행되지 않는 것을 실제 레코드에서 검증
- `settlement` Consumer Group에 auto commit 비활성화와 `manual_immediate` ack mode 구성
- Producer 타입 헤더 없이 제한된 trusted package의 `TransferCommand` 기본 타입으로 역직렬화하도록 구성
- Kafka Listener와 향후 Settlement 구현 사이에 `TransferCommandHandler` 처리 경계 구성
- Handler가 정상 반환한 뒤에만 offset을 acknowledge하고 예외 시 acknowledge하지 않는 Consumer 구현
- Settlement 미구현 상태에서 명령을 소비해 버리지 않도록 Consumer를 설정 기반으로 기본 비활성화
- Consumer 단위 테스트로 Handler 호출과 acknowledge 순서, Handler 실패 시 미확인 동작 검증
- Testcontainers Kafka 통합 테스트로 실제 명령 역직렬화·수신과 성공 처리 이후 committed offset 증가 검증
- `Account.withdraw()`로 양수·금액 정밀도와 잔액 충분 여부를 검증한 뒤 잔액을 차감하도록 구현
- `Account.deposit()`으로 양수·금액 정밀도와 계산 결과의 DB 금액 범위를 검증한 뒤 잔액을 증가하도록 구현
- 잔액 부족을 일반 입력 오류와 구분하는 `InsufficientBalanceException` 추가
- 출금·입금 실패 시 Entity 잔액이 변경되지 않도록 계산과 검증 이후에만 상태를 대입
- 정상 출금·전액 출금·입금, 잔액 부족, 잘못된 금액과 최대 잔액 초과 도메인 단위 테스트 추가
- `AccountTransfer.complete()`로 `REQUESTED` 거래만 `COMPLETED`로 전이하도록 구현
- 이체 완료 시각을 기록하면서 FDS 상태와 시도 횟수는 `PENDING`·0으로 유지
- 이미 완료된 거래의 중복 상태 전이를 `InvalidTransferStateException`으로 거절하고 최초 완료 시각 유지
- 정상 완료, FDS 상태 유지와 중복 완료 거절 도메인 단위 테스트 추가
- `TransferCommandHandler`를 구현하는 `SettlementService`와 쓰기 트랜잭션 경계 구성
- 출금·입금 방향과 관계없이 두 계좌 ID를 오름차순으로 `PESSIMISTIC_WRITE` 조회하도록 구현
- 잠근 계좌를 명령의 출금·입금 역할로 다시 구분해 `withdraw()`와 `deposit()` 호출
- AccountTransfer를 생성해 `COMPLETED`·FDS `PENDING`으로 저장하도록 정상 이체 흐름 연결
- 출금 계좌 ID가 작은 경우와 큰 경우의 잠금 순서·잔액 변경 역할·저장 거래를 Mockito 단위 테스트로 검증
- 실제 SettlementService 추가로 Consumer 통합 테스트에 Handler Bean이 두 개가 된 문제를 테스트용 `@Primary` Handler로 격리
- Settlement 처리 시작 전 requestId로 기존 AccountTransfer를 조회하도록 구성
- 동일 requestId·동일 출금·입금 계좌·동일 금액의 `COMPLETED` 거래는 잠금과 잔액 변경 없이 정상 반환
- 동일 requestId에 계좌나 금액이 다른 명령을 `TransferRequestConflictException`으로 거절
- 동일 payload라도 기존 상태가 `COMPLETED`가 아니면 상태 예외로 처리
- 계좌 잠금 대기 중 다른 트랜잭션이 완료할 수 있어 잠금 획득 후 requestId를 다시 조회하도록 구성
- 애플리케이션 사전·사후 조회와 DB `request_id` UNIQUE 제약의 다중 멱등성 방어 유지
- 완료 중복, payload 충돌, 미완료 상태와 잠금 대기 중 완료 상황을 Settlement 단위 테스트로 검증
- 첫 번째·두 번째 계좌 미존재, 잔액 부족과 입금 실패 시 예외를 삼키지 않고 호출 경계로 전파하도록 검증
- 실패 시 AccountTransfer를 저장하지 않고 후속 잔액 변경을 중단하는 Settlement 단위 테스트 추가
- Testcontainers PostgreSQL에서 잔액 부족 시 두 계좌가 유지되고 거래가 생성되지 않는 통합 테스트 추가
- 출금 후 입금 단계에서 최대 잔액 초과가 발생해도 출금까지 rollback되고 거래가 생성되지 않는 실제 트랜잭션 통합 테스트 추가
- 실패 이력을 같은 Settlement 트랜잭션에 저장하지 않고, Retry·DLT와 별도 실패 기록 경계는 8단계에서 함께 설계하기로 결정
- Consumer 통합 테스트의 Queue 기반 `@Primary` 가짜 Handler를 제거하고 실제 SettlementService를 연결
- Testcontainers Kafka에 발행한 TransferCommand가 실제 PostgreSQL 계좌 잔액을 출금·입금하도록 검증
- 처리된 AccountTransfer가 `COMPLETED`, FDS 상태 `PENDING`, 완료 시각 기록 상태로 저장되는지 검증
- DB 트랜잭션 반영을 재조회한 뒤 `settlement` Consumer Group의 committed offset이 증가하는지 검증
- 같은 출금 계좌에서 두 대상 계좌로 동시에 이체해 비관적 잠금 직렬화와 lost update 방지를 검증
- 반대 방향의 두 이체를 동시에 실행해 계좌 ID 오름차순 잠금이 교착상태 없이 완료되는지 검증
- 두 동시성 시나리오에서 제한 시간 내 작업 완료, 최종 계좌 잔액, 전체 잔액 보존과 완료 거래 두 건을 확인
- Retry·DLT가 구현되기 전까지 로컬·운영 Consumer 기본값을 `false`로 유지하기로 결정하고 6단계 완료
- Gradle Wrapper 8.10.2 배포 파일의 SHA-256 checksum과 Unix 실행 권한을 저장소에 기록
- Docker Compose와 Spring `local` 프로필이 같은 `.env`의 PostgreSQL·Kafka 접속 변수를 사용하도록 설정 통합
- `prod` 프로필의 DB와 Kafka 접속 정보를 명시적인 필수 환경변수로 분리하고 프로필 설정 테스트 추가
- Account 생성 시 실제 계좌번호 UNIQUE 제약 위반만 중복 업무 예외로 변환하고 다른 DB 무결성 오류는 보존
- PostgreSQL 테이블 잠금으로 동시 계좌 생성 두 건이 사전 조회를 함께 통과하게 한 뒤 실제 UNIQUE 패자를 중복 업무 예외로 변환하는 통합 테스트 추가
- Kafka 처리·역직렬화 실패 시 offset을 commit하지 않고 이체 전용 listener container만 정지하는 임시 fail-closed 오류 처리 구성
- 이체 Kafka Listener에 고정 ID와 전용 Listener factory를 부여해 오류 처리 범위를 다른 Listener와 분리
- Settlement 트랜잭션 timeout을 설정화하고 잠금 대기 timeout 시 잔액과 거래 저장이 rollback되는지 검증
- 동일 requestId·동일 payload 동시 처리가 한 번만 반영되는지 실제 PostgreSQL에서 검증
- 겹치지 않는 계좌 쌍의 서로 다른 payload가 동일 requestId로 경쟁할 때 UNIQUE 제약에서 패한 트랜잭션의 잔액까지 rollback되는지 검증
- PostgreSQL `pg_blocking_pids`로 Settlement가 실제 비관적 row lock을 기다리는 상태를 확인하는 통합 테스트 추가
- 지원 중인 Spring Boot 3.5.16으로 업그레이드하고 기존 Java 21·Gradle 8.10.2 구성 유지
- `main` push와 pull request에서 Gradle Wrapper 검증 및 `clean build`를 실행하는 최소 GitHub Actions CI 추가
- `eventId`, `eventVersion=1`, 이체·요청·계좌 ID, 금액과 완료 시각을 담는 불변 `TransferCompletedEvent` 계약 추가
- 정상 신규 이체를 저장한 뒤 같은 Settlement 트랜잭션 안에서 완료 이벤트를 한 번 발행하도록 구성
- 완료된 중복 명령과 이벤트 발행 전 실패에서는 완료 이벤트를 발행하지 않도록 단위 테스트 보강
- `@TransactionalEventListener(AFTER_COMMIT)`로 commit된 완료 이벤트만 수신하는 Listener 추가
- 트랜잭션 내부 미실행, commit 후 1회 실행과 rollback 후 미실행을 실제 PostgreSQL 통합 테스트로 검증
- 7-2 Listener는 민감정보 없이 eventId와 transferId만 기록하고 실제 FDS 처리는 뒤 단계로 유지
- Listener가 별도 Bean인 `TransferPostCommitService`로 후속 처리를 위임하도록 책임 분리
- `TransferPostCommitService`가 `REQUIRES_NEW` 읽기 전용 트랜잭션에서 commit된 거래를 재조회하고 완료 상태·요청 ID·계좌·금액이 이벤트와 일치하는지 검증하도록 구성
- 후속 처리의 `RuntimeException`을 Listener에서 eventId·transferId와 함께 기록하고 밖으로 다시 던지지 않도록 구성; 현재 구성의 Settlement·Kafka 처리 결과는 통합 테스트로 검증
- 실제 FDS 상태 변경, Redis 집계와 FraudAlert 저장은 이후 단계까지 미리 구현하지 않음
- 기존 Kafka Consumer 정상 경로 통합 테스트를 `TransferPostCommitService` mock 예외 시나리오로 강화해 후속 처리 실패 시의 전체 처리 경계를 검증하도록 구성
- 통합 테스트가 완료 거래의 `COMPLETED`·FDS `PENDING`, 출금·입금 잔액, committed offset `1`, 후속 서비스 1회 호출을 함께 확인하도록 작성
- 7-4는 운영 코드 변경 없이 기존 실제 Kafka→Consumer→Settlement→PostgreSQL 테스트의 검증 범위만 확장
- 7-5에서 실제 PostgreSQL·Kafka Testcontainers 통합 테스트와 전체 회귀 빌드를 실행해 7단계 완료 조건 검증
- 7단계 구현·테스트 설명, 예상 면접 질문과 코드 기반 답변, 한계·개선 방향 및 1~2분 답변을 `STAGE_7_REVIEW.md`로 정리
- 2026-09-11 문서 정리: 사후 탐지 범위, Kafka 선택 이유·비용, ACK 호출 순서와 AFTER_COMMIT 예외 설명 정정
- 8~15단계의 실패 처리·결과 조회·FDS 시간/복구·알림·보안·성능·배포·포트폴리오 완료 기준을 프로젝트 개요에 추가하고 문서별 책임과 인수인계 경로 정리
- 2026-09-13 문서 작업: `STAGE_1_REVIEW.md`~`STAGE_6_REVIEW.md`에 총 60개 예상 면접 질문(단계별 8·8·10·10·12·12개)과 모범 답변·꼬리질문, 구현·테스트 근거, 대안·한계와 1~2분 설명 예시를 추가하고 README에 단계별 진입 링크 구성

## 최근 검증

### 2026-09-24 대단계 종료 검증 결과

- 사용자의 "8단계 마무리" 요청에 따라 소단계가 아닌 전체 종료 검증으로 실행했다. Temurin JDK 21.0.12, Docker Engine 29.6.2 정상 응답을 확인했다. 다른 PC의 WSL 미설치 기록을 이 PC의 장애로 간주하지 않았다.
- 첫 `./gradlew.bat clean build --offline`: 6분 59초, 35개 클래스·332개 테스트 중 소유권 이전 테스트 1개 실패(나머지 331개 통과, 오류/건너뜀 0개). 새 Consumer Future 대기 timeout이며, 로그에서 이전 Consumer poll 만료 이후 새 Consumer의 group join이 완료되지 않은 것을 확인했다. 테스트의 poll 대기 20초보다 기본 session timeout 45초가 길고 close 기본 대기 30초도 실패 관측을 지연시켰다.
- 테스트 전용 두 KafkaConsumer의 session timeout 6초/heartbeat 0.5초, 새 소유자 poll 제한 10초와 close 대기 3초로 대기 경계를 맞췄다. 운영 Consumer의 300초 poll 설정이나 애플리케이션 처리 로직은 변경하지 않았다. `./gradlew.bat test --offline --tests '*TransferCommandConsumerFailureIntegrationTest.ownershipMovesWhileOldDeliveryWaitsAfterCommitWithoutRepeatingBalanceChange'` 재실행 성공(1분 8초), 1개 통과.
- 최종 `./gradlew.bat clean build --offline` 성공(6분 6초): XML 보고서 35개 클래스·332개 테스트, 실패/오류/건너뜀 모두 0개. Consumer 실패/복구 통합 클래스의 18개도 모두 통과했다. PostgreSQL/Kafka Testcontainers를 실제 실행한 결과이며 애플리케이션 jar 빌드까지 완료했다.
- `docker compose up -d --wait kafka` 성공. Kafka 컨테이너를 설정에 맞게 재생성했으나 volume과 기존 `.env`는 유지했다. 기존 실행 중 Compose 서비스는 없었으며 종료 후 로컬 Kafka는 실행 상태로 남긴다.
- `./scripts/Initialize-KafkaTopics.ps1`로 없는 원본/DLT를 생성한 뒤 동일 명령 재실행 및 `-CheckOnly` 모두 성공. 두 Topic 각각 3 partitions/replication 1, 명시적 cleanup=delete/retention.bytes=-1/7일·14일 보존을 확인했다. 실제 broker 조회에서 `auto.create.topics.enable=false`를 확인했다.
- `kafka-get-offsets.sh`로 두 Topic 6개 파티션 end offset이 초기화 재실행 전후 모두 0임을 확인했고 Consumer group 목록은 비어 있었다. 기존 메시지가 담긴 Topic의 보존 실험이나 실제 로컬 이체 실행으로 확대 해석하지 않는다. 데이터 삭제·기존 Topic alter·offset 변경은 하지 않았다.
- `./scripts/Test-KafkaTopicProvisioning.ps1`: 대역 기반 7개 시나리오 재실행 성공. 새 `STAGE_8_REVIEW.md`에 구현·선택 이유·장애 꼬리 질문·한계·1~2분 설명을 정리했다. 문서 추가와 현재 테스트 통과만으로 미구현 처리권 보호까지 완료했다고 표시하지 않는다.
- `git diff --check` 및 변경 문서 7개의 상대 링크 51개를 확인했다. 커밋·푸시는 하지 않았다. 로컬 Kafka는 실행 중이며 테스트용 PostgreSQL/Kafka는 테스트 종료로 정리한다.

### 2026-09-24 로컬 추가 인수 테스트 보완

- `TransferCommandConsumerFailureIntegrationTest`에 raw key/value·tombstone·빈 입력/헤더 정제, 실제 commit 뒤 응답 불명 주입, 결과 불명/미존재 정지, 실제 requestId UNIQUE rollback 후 같은/다른 payload 재확인, broker pause와 복구, commit 후 이전 Consumer 실행이 남은 상태의 Kafka 소유권 이전을 작성했다. 파라미터 실행 기준 신규 7개이며 실제 실행은 대기 상태다.
- 재할당 테스트는 전용 KafkaConsumer 두 개의 짧은 poll 제한으로 DB commit 후 ACK 전 경계를 검증하도록 작성했다. 미완료 DB 트랜잭션과 실패 결정의 모든 경합, 운영 Spring Listener 전체 rebalance 경로를 검증한 것으로 확대하지 않는다. 실제 UNIQUE 위반은 선행 완료 거래에 충돌하는 삽입이며 동시 winner/loser 경합 실험과 구분한다.
- `TransferRecordProcessorTest`에 제약 이름의 재확인/정지 2개, `CompletedTransferLookupTest`에 완료 상태/금액 scale/계좌·금액 충돌/미존재 4개, `TransferDltPublisherTest`에 Future timeout 뒤 늦은 완료 가능성 1개를 추가했다. 실제 네트워크 commit 응답 유실이나 broker ACK 지연을 단위 테스트로 입증했다고 보지 않는다.
- `./gradlew.bat compileTestJava --offline` 성공(25초). 신규 통합 테스트는 컴파일만 확인했다.
- `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*CompletedTransferLookupTest' --tests '*TransferDltPublisherTest'` 성공(30초): 3개 클래스·46개 단위 테스트, 실패/오류/건너뜀 0개. 모든 테스트 소스 컴파일도 함께 성공했다.
- Docker 조회/시작·Kafka/PostgreSQL 통합 테스트·전체 clean build·Topic 생성·Consumer 활성화는 하지 않았다. 애플리케이션 코드/설정·기존 `.env`도 변경하지 않았다. 커밋·푸시는 하지 않았다.
- `git diff --check`와 변경 문서 상대 링크를 확인했다. 코드 작성·컴파일·단위 성공과 통합 미실행을 [인수 현황](STAGE_8_ACCEPTANCE.md)에 구분했다. 기존 WSL 제약은 원격 작업 PC의 기록이며 이번 PC 상태를 새로 확인했다는 뜻이 아니다.

### 2026-09-24 인수 테스트 보완

- `TransferCommandConsumerFailureIntegrationTest`에 실제 SQL 쓰기 후 rollback 재시도·3회 소진·뒤 레코드 순서, 최초 감사 저장 실패, 복구 후 ACK 실패·재전달, 같은 requestId 새 메시지와 DLT 재발행 등 6개 테스트를 추가했다. SQLState·감사 장애·ACK 장애는 주입한다. 실행 전에 컴파일만 확인했으며 실제 통합 성공을 주장하지 않는다.
- `TransferRecordProcessorTest`에 느린 감사 조회 예산, 결과 불명 조회 실패, 예산 이후 정상 반환, 재전달 시 세션 초기화 등 4개 테스트를 추가했다.
- sandbox에서 첫 Gradle 실행은 캐시 `spring-web` JAR의 AccessDeniedException으로 중단됐다. 권한이 있는 환경에서 다음 명령을 실행해 성공: 22초, 8개 클래스·144개 테스트, 실패·오류·건너뜀 0개.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests '*TransferRecordProcessorTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureClassifierTest' --tests '*TransferRetryPolicyTest' --tests '*AuditLogTest'
```

- 순서 검증 시나리오를 마지막으로 추가한 후 같은 임시 JDK 환경에서 `.\gradlew.bat compileTestJava` 재실행 성공(10초). 이후 테스트 소스 변경 없음.
- `.\scripts\Test-KafkaTopicProvisioning.ps1` 성공: 대역 기반 7개 시나리오이며 실제 Topic 생성은 하지 않았다.
- 사용자별 Docker Desktop을 발견해 시작했으나 `docker version`은 Linux Engine named pipe 미존재로 실패했다. `wsl --status`와 사용자 확인에서 WSL 미설치를 확인했다. PostgreSQL·Kafka 통합 테스트, 전체 `clean build`, 실제 Topic 초기화는 실행하지 않았다. WSL 설치·재부팅·기존 `.env` 변경도 하지 않았다.
- 인수표와 재개 절차는 [STAGE_8_ACCEPTANCE.md](STAGE_8_ACCEPTANCE.md)를 따른다. 기존 1~6단계 복습 문서는 사용자 요청에 따라 그대로 두었다. 8단계 전체 완료 및 Consumer 활성화 판단은 보류한다.

- 2026-09-17 8-2 착수 시 `./gradlew.bat --version`과 아래 범위의 컴파일·테스트 명령은 JAVA_HOME/PATH의 Java 부재로 시작하지 못했다. 추가 탐색에서 CLion 내장 Java 17.0.10을 발견했지만 프로젝트의 Java 21 toolchain 요구와 달랐다.
- 공식 Adoptium API에서 Temurin 21.0.12.1+1 Windows JDK를 받아 제공된 SHA-256과 대조 후 `.gradle/verification-jdk/jdk-21.0.12.1+1`에 준비했다. 이 폴더와 Gradle 캐시는 Git 제외 대상이며 시스템 PATH·영구 JAVA_HOME은 변경하지 않았다. 다른 PC에는 전달되지 않으므로 그 PC의 JDK 21을 사용한다.
- 아래 명령 성공 (2026-09-17, 1분 30초): 컴파일과 5개 클래스·73개 테스트, 실패·오류·건너뜀 0개. 분류기 40개, 정책 8개, Consumer 3개, Account 11개, SettlementService 11개. 최초 실패 뒤 임시 JDK로 재실행한 결과이며 전체 126개 회귀 결과와 구분한다. 기존 deprecated API와 JVM class sharing 경고는 있었지만 빌드는 성공했다.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests com.example.realtime.transfer.messaging.consumer.TransferFailureClassifierTest --tests com.example.realtime.transfer.messaging.consumer.TransferRetryPolicyTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerTest --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.service.SettlementServiceTest
```

- 8-2는 소단계이므로 Docker·Testcontainers·전체 clean build는 실행하지 않았다. 정책이 아직 Consumer에 연결되지 않아 실제 재시도·새 트랜잭션 재확인·DLT·offset 복구를 검증한 결과는 아니다.
- 원격의 2026-09-16 후속 리뷰 보완 커밋과 리베이스한 뒤 같은 명령의 최초 실행은 sandbox에서 Gradle 캐시 JAR 접근이 거부되어 `compileJava` 단계에서 중단됐다. 코드 컴파일 오류로 판정하지 않고 캐시 접근이 가능한 권한으로 아래 선택 검증을 다시 실행했다.
- 아래 명령 성공 (2026-09-17, 45초): 컴파일과 10개 클래스·119개 테스트, 실패·오류·건너뜀 0개. 8-2의 5개 클래스에 정수 ID, MVC 오류, 공유 `.env`, Producer 전체 대기 보완 테스트를 함께 실행해 리베이스 후 호환성을 확인했다.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests com.example.realtime.transfer.messaging.consumer.TransferFailureClassifierTest --tests com.example.realtime.transfer.messaging.consumer.TransferRetryPolicyTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerTest --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.service.SettlementServiceTest --tests com.example.realtime.config.ApplicationProfileConfigurationTest --tests com.example.realtime.config.SharedEnvPropertySourceLoaderTest --tests com.example.realtime.transfer.controller.TransferControllerTest --tests com.example.realtime.transfer.messaging.command.TransferCommandTest --tests com.example.realtime.transfer.messaging.producer.ProducerUnavailableBrokerTest
```

- `git diff --check`와 신규 파일을 포함한 본문 끝 공백 검사 성공 (2026-09-17, 이전 8-1 문서 변경을 포함한 13개 파일). 문서 상대 링크 37개 누락 0개, 다음 단계 8-3 표기 일관성 및 검증용 JDK·Gradle 캐시의 Git 제외 여부 확인.

- 2026-09-17 8-1 문서 작업: 현재 코드·설정과 공식 Spring Kafka 3.3.16 소스·Kafka 3.9 설정 문서를 대조해 설계와 현재 동작을 구분했다. 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않았다.
- `git diff --check` 성공 (2026-09-17). PowerShell `Get-Content -Raw -Encoding UTF8`·정규식·`Test-Path -LiteralPath`로 변경 문서 5개의 상대 파일 링크 31개와 끝 공백을 검사해 오류 0개 확인. `git diff --name-only`로 Markdown만 변경된 것을 확인하고, README·개요·진행 상태의 8-1 설계 완료/8-2 다음 작업 및 API 구현 전 표시를 대조했다.

- `./gradlew.bat clean build` 성공
- `./gradlew.bat build` 성공 (2026-08-10)
- Temurin JDK 21.0.12와 Gradle 8.10.2로 `./gradlew.bat clean build` 성공
- JDK 21에서 애플리케이션 기동 및 health/liveness/readiness `UP` 확인
- `git diff --check` 성공 (Docker Compose 및 문서 변경)
- `docker compose config --quiet` 성공
- `docker compose up -d --wait --wait-timeout 240` 성공
- PostgreSQL, Redis, Kafka, Kafka UI healthcheck 모두 `healthy`
- PostgreSQL `SELECT 1` 성공
- Redis `PING` 응답: `PONG`
- Kafka broker API 응답 및 KRaft metadata quorum 확인 (`LeaderId=1`, follower lag 0)
- Kafka UI health 응답: `UP`, `local` cluster 상태: `online`, broker 1개
- loopback 호스트 연결 성공: PostgreSQL `15432`, Redis `16379`, Kafka `9092`, Kafka UI `8081`
- context-load 테스트 1개 성공
- 로컬 기동 후 `GET /actuator/health` 응답: `UP`
- 생성된 클래스의 Java major version: `65` (Java 21)
- 환경 변수 없이 `./gradlew.bat clean test` 성공 (2026-08-10, Testcontainers PostgreSQL 기동 및 JPA/Flyway 초기화 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 빈 Testcontainers PostgreSQL에 Flyway V1 적용 확인)
- 로컬 애플리케이션 health `UP`, `flyway_schema_history`의 V1 `success=true` 확인
- 로컬 PostgreSQL에서 `account`, `account_transfer`, `fraud_alert`, `audit_log` 테이블 생성 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, enum 컴파일 및 기존 Flyway/Testcontainers 테스트 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 네 Entity와 Flyway V1 스키마의 Hibernate validate 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, Repository 4개 스캔과 파생 쿼리·잠금 JPQL 생성 확인)
- Spring Data JPA 로그에서 `Found 4 JPA repository interfaces` 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, 전체 9개 테스트: 통합 테스트 8개와 context 테스트 1개)
- account_number·request_id·FraudAlert 복합 UNIQUE와 잔액·금액·동일 계좌 CHECK 검증 성공
- FraudAlert JSONB 저장·조회와 `PESSIMISTIC_WRITE` lock mode 검증 성공
- `./gradlew.bat clean test --rerun-tasks` 성공 (2026-08-10, 단위 테스트 4개 포함 전체 13개, 실패 0개)
- 공유 테스트 Context 검증: 종료 시 HikariPool 1개만 생성·종료
- `./gradlew.bat test --tests com.example.realtime.account.dto.CreateAccountRequestTest` 성공 (2026-08-18, DTO validation 테스트 7개)
- Docker가 필요 없는 DTO·Account·AccountTransfer 단위 테스트 11개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 전체 20개 테스트, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-18, Account Service·Controller·전역 예외 처리 추가 후 전체 20개 테스트, 실패 0개)
- Account Service 테스트 5개와 MockMvc API 테스트 9개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 7개 테스트 클래스·전체 34개, 실패·오류·건너뜀 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Spring Kafka 의존성과 프로필 설정 추가 후 전체 34개 테스트, 실패 0개)
- `docker compose up -d --wait kafka kafka-ui` 성공 (2026-08-19, Kafka와 Kafka UI healthcheck `healthy`)
- Kafka 호스트 주소 `127.0.0.1:9092`, Kafka UI `127.0.0.1:8081` 바인딩 확인
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.command.TransferCommandTest` 성공 (2026-08-19, 전체 15개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL 포함 8개 테스트 클래스·전체 49개, 실패·오류·건너뜀 0개)
- 이체 요청 DTO 15개, Producer 6개, Service 3개, MockMvc API 4개 테스트 성공 (2026-08-19, 전체 28개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL 포함 12개 테스트 클래스·전체 77개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.producer.TransferCommandProducerIntegrationTest` 성공 (2026-08-19, Testcontainers Kafka 실제 발행·수신 검증 1개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL·Kafka 포함 13개 테스트 클래스·전체 78개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests 'com.example.realtime.transfer.messaging.consumer.*'` 성공 (2026-08-19, Consumer 단위·통합 테스트 3개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 81개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.account.domain.AccountTest` 성공 (2026-08-20, Account 도메인 테스트 11개, 실패 0개)
- Docker Desktop 정지 상태에서 첫 전체 빌드의 Testcontainers 테스트가 기동되지 않는 것을 확인하고 Docker Engine 시작
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 89개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.domain.AccountTransferTest` 성공 (2026-08-20, 도메인 테스트 15개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 92개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest` 성공 (2026-08-20, 정상 이체·잠금 순서 테스트 2개, 실패 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest` 성공 (2026-08-20, 실제 Settlement Handler 추가 후 테스트 Handler 격리 검증)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 16개 테스트 클래스·전체 94개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest` 성공 (2026-08-20, 정상 이체·멱등성·충돌 단위 테스트 7개, 실패 0개)
- `./gradlew.bat compileTestJava` 성공 (2026-08-20, Mockito 제네릭 unchecked 경고 제거 확인)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 16개 테스트 클래스·전체 99개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest --tests com.example.realtime.transfer.service.SettlementIntegrationTest` 성공 (2026-08-20, 실패 분기와 실제 PostgreSQL rollback 테스트 13개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 17개 테스트 클래스·전체 105개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest` 성공 (2026-08-20, 실제 Kafka→Consumer→Settlement→PostgreSQL과 offset commit 정상 경로 검증 1개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 17개 테스트 클래스·전체 105개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementConcurrencyIntegrationTest` 성공 (2026-08-20, 같은 출금 계좌와 반대 방향 동시 이체 테스트 2개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 18개 테스트 클래스·전체 107개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test` 선택 실행 성공 (2026-08-26, 동시 계좌 생성·동일 requestId 경쟁·실제 row lock·Settlement timeout·Kafka fail-closed 핵심 통합 테스트 9개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, Spring Boot 3.5.16과 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 117개, 실패·오류·건너뜀 0개)
- 전체 테스트에서 Kafka 정상 처리 후 offset commit, Handler·역직렬화 실패 시 Consumer 정지와 offset 미커밋 검증 성공
- 전체 테스트에서 PostgreSQL SQLState `23505` UNIQUE 경쟁 rollback과 잠금 timeout SQLState `57014` 검증 성공
- `git diff --check` 성공 (2026-08-26, 소스·설정·문서 공백 오류 없음)
- `docker compose config --quiet`와 `docker compose up -d --wait --wait-timeout 240` 성공 (2026-08-26)
- Compose PostgreSQL `SELECT 1`, Redis `PING=PONG`, Kafka KRaft `LeaderId=1`·`MaxFollowerLag=0`, Kafka UI health `UP` 확인
- 공유 `.env`를 읽는 기본 `local` 프로필로 `./gradlew.bat bootRun` 성공, HikariPool 시작·PostgreSQL `15432` 연결·Flyway V1 최신 상태 확인
- 로컬 애플리케이션 `health`, `liveness`, `readiness` 응답 모두 `UP` 확인 후 애플리케이션 프로세스 종료
- `./gradlew.bat test --tests com.example.realtime.config.ApplicationProfileConfigurationTest --tests com.example.realtime.transfer.service.SettlementTimeoutIntegrationTest --rerun-tasks` 성공 (2026-08-26, 수정 후 관련 테스트 3개, 실패 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest --rerun-tasks` 성공 (2026-08-26, 7-1 이벤트 발행 포함 단위 테스트 11개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, 7-1 완료 후 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 117개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementIntegrationTest --rerun-tasks` 성공 (2026-08-26, AFTER_COMMIT commit·rollback 경계 포함 통합 테스트 4개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, 7-2 완료 후 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 119개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.event.TransferCompletedEventListenerTest --tests com.example.realtime.transfer.service.TransferPostCommitServiceTest --tests com.example.realtime.transfer.service.SettlementIntegrationTest --rerun-tasks` 성공 (2026-09-08, 7-3 위임·새 트랜잭션 선언·commit/rollback·예외 격리 관련 11개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-09-08, 7-3 완료 후 Testcontainers PostgreSQL·Kafka 포함 24개 테스트 클래스·전체 126개, 실패·오류·건너뜀 0개)
- `./gradlew.bat compileTestJava` 성공 (2026-09-08, 7-4 Kafka Consumer 통합 테스트 변경 컴파일 확인, 39초)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest --rerun-tasks` 성공 (2026-09-09, 후속 처리 예외에도 Settlement 결과와 Kafka offset commit을 유지하는 실제 PostgreSQL·Kafka 통합 테스트 1개, 실패·오류 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-09-09, 7-5 최종 검증, 2분 51초, Testcontainers PostgreSQL·Kafka 포함 24개 테스트 클래스·전체 126개, 실패·오류·건너뜀 0개)
- `git diff --check` 성공 (2026-09-09, 7단계 복습·면접 가이드와 단계 종료 작업 규칙 문서 검사)
- `git diff --check` 성공 (2026-09-11, 문서 7개 변경의 공백 오류 검사)
- PowerShell에서 `Get-Content -Raw -Encoding UTF8`와 정규식으로 Markdown 상대 링크를 추출하고 `Test-Path -LiteralPath`로 검사 성공 (2026-09-11, 문서 7개·내부 파일 링크 29개, 누락 0개)
- `git diff --stat`와 변경 내용 검토 완료 (2026-09-11, Markdown 문서만 변경, 현재 단계 7 완료·다음 작업 8-1·기존 테스트 기록 유지 확인)
- 문서만 변경하여 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않음 (2026-09-11)
- `./gradlew.bat --version` 실패 (2026-09-11, 후속 1~7단계 코드 리뷰 환경에 JAVA_HOME과 PATH의 java가 없어 Gradle 시작 불가). Docker CLI도 현재 환경에서 발견하지 못해 코드 테스트·Testcontainers 재실행은 수행하지 못함; 프로젝트 테스트 실패로 판정하지 않음.
- `git diff --check` 성공 (2026-09-11, 후속 리뷰 기록 포함). 애플리케이션·설정·테스트 코드는 변경하지 않음.
- 문서만 변경하여 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않음 (2026-09-13). 새 가이드의 테스트 설명은 기존 테스트 코드와 과거 실행 기록에 근거하며, 2026-09-11 후속 리뷰 항목의 재현·수정 완료를 뜻하지 않음.
- `git diff --check` 성공 (2026-09-13). 신규 미추적 파일은 이 명령의 검사 대상이 아니므로 PowerShell의 `Get-Content -Raw -Encoding UTF8`·정규식·`Test-Path -LiteralPath`로 변경 문서 8개의 본문도 직접 검사: 끝 공백 오류 0개, 상대 파일 링크 169개 누락 0개, 60개 문항 번호 연속성 정상, 재현 명령의 테스트 클래스 참조 44개 누락 0개.
- 문서와 현재 코드·테스트·기존 실행 기록 대조 완료 (2026-09-13): 최초 단계와 이후 안정화·7단계 변경 구분, 후속 리뷰 미해결 상태와 Consumer 기본 비활성화 유지, 코드·설정·테스트 변경 없음.

## 1~7단계 후속 리뷰 — 2026-09-11

코드·설정·기존 테스트와 공식 라이브러리 동작을 대조한 정적 리뷰다. 아래 항목은 이 환경에서 런타임 재현하거나 수정하지 않았다. 기존 126개 테스트 성공 기록을 이번 재검증 결과로 사용하지 않는다. 현재 단계와 다음 작업은 유지하며, 보완 구현 시에는 별도의 명시적 요청에 따라 범위를 정한다.

위 설명과 아래 표는 9월 11일 당시 기록이다. 9월 16일 사용자 요청에 따른 수정 상태는 다음 보완 절에서 관리한다.

| 보완 항목 | 확인한 근거와 후속 검증 |
| --- | --- |
| 계좌 ID의 소수 입력 | CreateTransferRequest와 TransferCommand의 Long 필드 이전에 Jackson의 기본 float→integer 변환이 적용될 수 있음. JSON의 `targetAccountId: 2.9`를 2로 처리하지 않고 거부하는 HTTP·Kafka 역직렬화 검증 필요. [Jackson 2.21.4 기본값](https://github.com/FasterXML/jackson-databind/blob/jackson-databind-2.21.4/src/main/java/com/fasterxml/jackson/databind/DeserializationFeature.java) 참고. |
| Producer 전체 대기 시간 | TransferCommandProducer의 timeout은 send가 반환한 Future의 get에만 적용됨. metadata·buffer 대기는 Kafka max.block.ms의 별도 한도이며 현재 명시 설정 없음. broker 미접속 상태에서 전체 호출 시간을 검증하고 시간 제한의 의미를 정할 것. [Kafka 3.9 Producer 설정](https://kafka.apache.org/39/configuration/producer-configs/) 참고. |
| HTTP 오류의 500 변환 | GlobalExceptionHandler의 Exception catch-all이 별도 처리하지 않는 MVC 예외까지 500으로 변환함. 지원하지 않는 메서드·Content-Type·존재하지 않는 경로에 대한 405·415·404 응답 검증 필요. |
| 공유 .env의 해석 차이 | application-local.yml은 .env를 Java properties로 읽지만 Compose는 dotenv 문법으로 읽음. 따옴표로 감싼 값과 인라인 주석 등에서 값이 달라질 수 있음. 실제 파일을 읽는 검증과 공통 문법 제한 또는 로딩 방식 정리 필요. 기존 프로필 테스트는 withPropertyValues로 값을 주입하므로 이 차이를 검증하지 않음. |

추가 검증 공백: 7단계의 실제 새 트랜잭션·DB 재조회 성공을 관측하는 통합 검증, DB commit 이후 ACK 이전 중단과 Kafka 재전달을 연결한 검증이 필요하다. 현재 테스트의 annotation 확인·호출 횟수 확인·Settlement 직접 중복 호출 검증과 구분한다. Retry·DLT·FDS·보안의 향후 구현 항목은 이번 1~7단계 결함으로 세지 않았다.

## 후속 리뷰 보완 — 2026-09-16

- HTTP DTO·Kafka 명령의 두 계좌 ID에 `StrictLongDeserializer` 적용. 소수·지수·문자열·Long 범위 초과를 거부하고 HTTP 400 및 Kafka 역직렬화 오류 헤더를 검증한다.
- MVC의 잘못된 경로·메서드·Content-Type에 404·405·415와 공통 오류 형식을 유지한다. 405의 `Allow` 헤더도 유지한다. 알 수 없는 내부 오류의 500 처리에는 변화가 없다.
- Producer `max.block.ms=1000`으로 metadata/buffer 대기를 제한한다. 기존 ACK 대기 5초와 합한 Kafka 대기 예산은 6초이며 절대 HTTP SLA는 아니다. 실제 Kafka 클라이언트를 응답 없는 loopback 포트에 연결하는 테스트를 추가했다. timeout 뒤 전달 여부는 여전히 불확실하므로 동일 requestId 재요청 정책을 유지한다.
- `.env`를 Java properties로 해석하지 않고, `SharedEnvPropertySourceLoader`가 문서화한 공통 문법만 허용한다. 실제 파일 기반 Spring ConfigData 테스트와 같은 합성 fixture의 Compose 값 비교를 추가했다. 사용자의 `.env`는 변경하거나 출력하지 않았다.
- PostgreSQL 실제 `txid_current()` 값 차이와 `transaction_read_only=on`, 실제 후속 서비스의 재조회·검증 정상 반환을 함께 관측하는 테스트를 추가했다. Listener 바깥에서 결과를 assert하므로 예외 격리 때문에 실패가 통과로 보이지 않는다.
- 실제 Kafka 통합 시나리오에서 DB commit 후 ACK 직전에 예외를 주입하고 offset 미진행을 확인한다. Consumer를 재시작해 같은 레코드가 재전달된 뒤 잔액·거래 건수·이벤트 호출이 중복되지 않고 offset만 진행하는지 확인한다. OS 프로세스 강제 종료 실험이나 FDS 복구 보장을 뜻하지 않는다.
- Consumer 기본 비활성화와 임시 fail-closed 정책은 유지한다. Retry·DLT·FDS·미래 API는 추가하지 않는다.

검증 진행 기록:

- 최초 sandbox Gradle 실행은 배포 파일 다운로드 권한 문제로 시작하지 못했다. 사용자 캐시 접근이 가능한 권한으로 실행했다.
- 관련 빠른 테스트 52개 중 51개 통과, 신규 실제 `.env` 로딩 테스트 1개 실패. 확장자 힌트를 `.sharedenv`로 수정한 뒤 해당 클래스 10개 테스트 통과.
- `docker compose config --quiet` 성공. Docker Desktop 시작 후 `docker info`에서 Engine 29.6.2 확인.
- `docker compose --env-file src/test/resources/config/shared.env config --format json` 결과의 DB·사용자·비밀번호를 같은 fixture의 Spring 기대값과 비교해 일치 확인. 실제 비밀값은 사용하지 않았다.
- PostgreSQL·Kafka 포함 `./gradlew.bat clean build` 성공: 2분 23초, 26개 클래스·152개 테스트, 실패·오류·건너뜀 0개. 신규 PostgreSQL 트랜잭션 관측과 Kafka ACK 실패·재전달 시나리오도 통과했다.
- 전체 빌드 후 입력 테스트에서 동일 계좌 검증으로 잘못 통과할 가능성을 제거했다. `./gradlew.bat test --tests '*TransferControllerTest' --tests '*TransferCommandTest'` 재실행 성공: 43초, 2개 클래스·33개 테스트, 실패 0개. 현재 `build/test-results`에는 이 마지막 선택 실행 결과가 남는다.
- `git diff --check`, 신규 파일 포함 끝 공백 검사, 변경 문서 상대 링크 검사 성공. 테스트 컨테이너는 자동 정리되어 `docker ps`에 실행 중 컨테이너가 없다. Docker Desktop 엔진은 켜둔 상태다. 커밋·푸시는 이번 요청 범위에 포함하지 않아 수행하지 않았다.

## 8-1 완료 내용 — 2026-09-17

- 오류를 제한 재시도·업무/입력 실패 이관·정지/조사로 구분하고 requestId UNIQUE 경쟁과 commit 결과 불명 경로를 별도 취급하도록 결정
- 최초 포함 3회·간격 1초, 같은 partition 재시도, 세션별 횟수의 한계와 120초 운영 목표 예산 결정; 실제 반환 상한이나 측정 결과가 아님
- 메시지별 최종 실패 감사 → DLT 성공 확인 → 발행 확인 감사 → offset 순서, 중간 장애와 중복 DLT의 재개 규칙 결정
- 감사 메시지 식별자·이벤트별 UNIQUE, nullable requestId·transfer, 성공 업무 멱등성과 메시지별 실패를 구분하는 계약 결정
- DLT 원문·헤더 범위, 보존·수동 재처리·Topic 준비·활성화 조건 및 실제 PostgreSQL·Kafka로 확인할 인수 기준 정리
- 코드·마이그레이션·설정 변경 없음. 아직 8단계 전체 완료가 아니므로 STAGE_8_REVIEW는 단계 종료 시 작성

## 8-2 완료 내용 — 2026-09-17

- `TransferFailureClassifier`: cause/SQLException nextException 순회, 원인 순환 방어, 알려진 DB 오류와 업무·역직렬화 오류 분류, 기본 STOP, 결과 불명·requestId UNIQUE의 재확인 판단
- `TransferRetryPolicy`: 메시지별 Session, 최초 포함 3회·1초 대기 판단, 예외 종류 변경에도 횟수 유지, 종료한 Session 재사용 거절, interrupt·취소의 전파 판단
- `BalanceLimitExceededException`: 입금 결과 한도 초과만 식별하고 기존 IllegalArgumentException 상속·메시지·실패 시 잔액 유지 보존
- 분류기·정책 테스트 신규 작성, Account와 Consumer 테스트 보강 및 관련 73개 단위 테스트 통과
- 정책은 실제 sleep·트랜잭션 재시작·복구·ACK를 실행하지 않는다. Consumer와 전용 factory는 변경하지 않았으며, 단계 전체 완료는 아님

## 8-3 완료 내용 — 2026-09-21

- 사용자 요청으로 `V2__add_audit_message_identity.sql`만 작성했다. 메시지 식별 컬럼·시도 횟수, 전체 NULL 또는 완전한 메타데이터 CHECK, 원본 식별자·event_type UNIQUE를 추가한다. 기존 V1은 변경하지 않았다.
- 기존 감사 행 보존을 위해 새 컬럼 전체 NULL을 허용한다. 새 메시지 기록은 아래 recordMessage()에서 필수값을 검증하며, 이후 저장 Service도 이 계약을 따라야 한다.
- V2 작성 시에는 파일 내용과 공백만 확인했다. 애플리케이션 시작 시 Flyway가 V2를 적용할 수 있으므로 로컬 기동 전 검증이 필요하다.
- 후속 사용자 요청으로 AuditLog에 V2 대응 필드 5개와 getter를 추가했다. 기존 행의 NULL을 읽도록 Integer·Long과 nullable 매핑을 사용하고, 기존 생성자·record()는 유지했다. setter와 메시지 생성·검증 로직은 아직 추가하지 않았다.
- `./gradlew.bat compileJava compileTestJava` 성공(23초), `git diff --check` 성공. 이번 변경은 필드 매핑과 getter 추가에 한정하며 단위 테스트·DB 적용·PostgreSQL 통합 테스트·전체 빌드는 실행하지 않았다. 컴파일 성공을 스키마 적용 검증으로 보지 않는다.
- 이어서 사용자 요청으로 `AuditLog.recordMessage(...)`를 추가했다. group·topic의 null/공백·255자 초과, partition·offset의 null/음수, 시도 횟수의 null/0 이하를 거부한다. requestId·transfer는 nullable을 유지하며 기존 record() 동작과 생성자의 기본 검증을 보존한다. 원본 식별자는 trim 등으로 바꾸지 않는다.
- `./gradlew.bat test --tests com.example.realtime.audit.domain.AuditLogTest` 성공(19초). 정상·경계값·잘못된 입력·기존 생성 경로의 단위 테스트 22개, 실패·오류·건너뜀 0개. `git diff --check` 성공. 이번에는 객체 생성만 검증했고 DB 적용·Docker·통합 테스트·전체 빌드는 실행하지 않았다.
- `AuditLogRepository`에 원본 식별자·eventType 조회와 이름 있는 UNIQUE 제약을 대상으로 한 `INSERT ... ON CONFLICT DO NOTHING`을 추가했다. `AuditLogService.saveMessage()`는 REQUIRES_NEW·READ_COMMITTED·10초 timeout으로 저장 후 조회하고 동일 내용은 기존 ID·시각을 반환한다. 다른 내용이면 AuditRecordConflictException을 던지고 기존 기록은 유지한다.
- 동일 내용 비교는 requestId·transferId·processingStatus·errorCode·정제된 요약·attemptCount를 포함하며 createdAt·id는 제외한다. 원문/예외 메시지 정제와 감사 이벤트 선택은 후속 Consumer 복구 호출부의 책임이다. 이 Service를 임의 원문 저장 API로 사용하지 않는다.
- `findMessage()`는 별도 읽기 전용 트랜잭션에서 조회한다. DB 오류를 빈 결과나 성공으로 바꾸지 않는다. 기존 메타데이터 없는 record()는 saveMessage()에서 거부한다.
- Docker Desktop이 꺼져 있어 시작한 뒤 `./gradlew.bat test --tests com.example.realtime.audit.domain.AuditLogTest --tests com.example.realtime.audit.service.AuditLogServiceIntegrationTest --tests com.example.realtime.persistence.DatabaseIntegrationTest` 성공(37초): 3개 클래스·45개 테스트, 실패·오류·건너뜀 0개.
- 실제 PostgreSQL에서 V1 기존 행을 보존하는 V2 적용, JPA 초기화, NULL 업무 참조, 이벤트별 표식 저장, 반복 requestId, 중복 저장, 상충 기록 거부, 실제 UNIQUE 경쟁 대기, 바깥 rollback과 별도 감사 commit, FK 실패 전파/rollback, CHECK를 검증했다. 테스트용 격리 DB만 사용했고 로컬 Compose DB에는 V2를 적용하지 않았다.
- 이번 범위는 감사 저장 계층이다. DLT_PUBLISHED 테스트 표식 저장은 Kafka 발행 성공을 검증한 것이 아니다. 실제 재시도·DLT·offset 연결, 전체 clean build, Git 커밋·푸시는 수행하지 않았다.

## 8-4 부분 진행 — 2026-09-21

- `TransferDltPublisher`와 통제된 `TransferDltErrorCode`, 실패 시 `DltPublishException`을 추가했다. 정상 명령은 네 필드 JSON bytes, 역직렬화 실패는 호출부가 제공하는 원본 key/value bytes로 발행한다. raw bytes를 Base64 JSON으로 변환하지 않고 null도 보존한다.
- 원본 consumer group·topic·partition·offset, 오류 코드·메시지 구성 시각과 확인 가능한 requestId만 새 헤더로 만든다. 입력 헤더·직렬화된 예외·stack trace는 복사하지 않는다. 원본 partition 번호로 DLT에 발행한다.
- 기존 ProducerFactory의 접속 설정을 복사하되, 전용 private factory/template에 byte[] serializer·acks=all·idempotence·최대 1초 metadata/buffer 대기를 적용했다. KafkaTemplate Bean을 추가하지 않아 기존 HTTP 명령용 Boot 자동 설정을 유지한다.
- `app.kafka.topics.transfer-command-dlt`와 `app.kafka.dlt.publish-timeout=10s` 설정을 추가했다. 단조 시계로 변환·send 경과 시간을 차감하고 Future는 남은 예산만 기다린다. send 전 metadata 대기 예산 부족·send 후 소진·ACK 실패/timeout을 성공으로 취급하지 않고 interrupt는 복원한다. Producer 초기화·스케줄링까지 강제 중단하는 절대 10초 SLA가 아니며, timeout 뒤 지연 발행·DLT 중복 가능성은 남는다.
- raw bytes 추출, 기존 실패 감사 표식 조회, 오류 분류→오류 코드 매핑, DLT 발행 확인 표식 저장, 재시도 실행·결과 재확인·ACK는 후속 작업이다. 발행기 자체는 DB나 offset을 변경하지 않는다.
- 이번 범위에서는 Docker·Kafka/PostgreSQL 통합 테스트·전체 빌드를 실행하지 않는다. 실제 broker ACK·raw bytes round-trip·broker 장애 시간 측정은 8단계 통합 검증에 남는다.
- `./gradlew.bat test --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest' --tests '*TransferCommandProducerTest' --tests '*ApplicationProfileConfigurationTest'` 재실행 성공(19초): 4개 클래스·27개 테스트, 실패·오류·건너뜀 0개. 첫 실행에서는 테스트 전용 Context의 Duration 변환 설정 부재로 구성 테스트 1개가 실패했고, ApplicationConversionService를 테스트 초기화에 적용한 뒤 같은 범위를 통과했다.
- 정상 JSON·raw bytes/null 보존, 헤더 허용 목록·원본 partition, Future/즉시 실패·serialization 실패, send 경과 시간 차감·예산 소진, interrupt 복원, 기존 Boot KafkaTemplate 유지와 전용 serializer/metadata 한도를 검증했다. 기존 8-3 변경을 보존했으며 커밋·푸시는 하지 않았다.

## 커밋 인수인계 정리 — 2026-09-21

- 사용자 요청으로 8-3 전체 변경과 8-4 DLT 발행기 첫 작업을 함께 커밋할 수 있도록 문서를 정리했다. 코드 변경 없이 기존 45개 PostgreSQL/단위 검증과 27개 빠른 검증 기록을 구분해 유지한다.
- README·프로젝트 개요·진행 상태·설계 결정·API 명세에 구현 범위와 Consumer 미연결 상태를 반영했다. 문서 정리 중 테스트는 재실행하지 않으며 공백·문서 상대 링크·스테이징 파일 목록만 확인한다.
- V2는 테스트용 PostgreSQL에만 적용했다. 로컬 Compose DB·실제 `.env`는 변경하지 않았으며, 새 PC에서는 애플리케이션 실행 시 V2가 적용될 수 있음을 확인한다. 8단계 복습/면접 가이드는 대단계 완료 후 작성한다.

## 8-4 복구 서비스 부분 진행 — 2026-09-23

- `TransferFailureRecoveryService`의 정상 명령/raw bytes 진입점을 추가했다. 이 서비스에는 실패가 확정된 메시지만 전달하며 결과 불명 거래를 최종 실패로 판단하는 기능은 없다.
- 두 표식 조회 → FINAL_FAILURE/FAILED 저장 → DLT 발행 → DLT_PUBLISHED/SENT 저장 순서로 실행한다. 기록 없음/실패만 있음/둘 다 있음/발행 확인만 있음에 대해 신규 처리/이관 재개/발행 생략/중단으로 분기한다. 성공 반환은 ACK를 실행했다는 의미가 아니다.
- 기존 실패의 오류 코드·시도 횟수·requestId를 사용하고 재분류하거나 실패 요약을 덮어쓰지 않는다. 같은 원본에서 확인 가능한 requestId가 다르거나 표식의 식별자·상태·코드·횟수·거래 참조가 맞지 않으면 중단한다. 미지원 저장 오류 코드를 예외 메시지에 그대로 출력하지 않는다.
- 신규 실패 요약은 통제된 오류 코드별 고정 문구만 사용한다. 원문·Throwable·임의 예외 메시지를 감사 기록에 넣지 않는다. 발행 확인 기록은 실패와 같은 코드·횟수·업무 참조를 가지며 errorMessage는 NULL이다.
- 전체 복구를 DB 트랜잭션으로 묶지 않고 `Propagation.NEVER`로 기존 트랜잭션 안의 호출을 금지한다. 실제 감사 저장은 기존 AuditLogService의 REQUIRES_NEW 경계를 사용한다. 이번 단위 테스트의 annotation 확인은 실제 트랜잭션 적용·commit 검증과 구분한다.
- 조회·저장·발행 오류를 삼키지 않으며 단계 사이 interrupt도 중단한다. DLT 발행 후 확인 감사 저장이 실패하면 재개 시 DLT가 중복될 수 있고, 두 기록이 모두 확정된 뒤에는 재발행하지 않는다. 동시 복구 실행 간 DLT exactly-once나 처리권 확보는 보장하지 않는다.
- 이번에는 mock 기반 순서·실패·재개 검증만 수행한다. Docker·DB/Kafka 통합 테스트·전체 빌드·Consumer 활성화·커밋·푸시는 하지 않는다. 두 감사 조회 사이에 동시 변경을 관측해 모순으로 판단한 경우도 보수적으로 중단하며, 실제 재할당·동시 복구는 활성화 전 통합 검증 대상이다.
- `./gradlew.bat test --tests '*TransferFailureRecoveryServiceTest' --tests '*AuditLogTest' --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest'` 재실행 성공(23초): 4개 클래스·72개 테스트(복구 서비스 신규 31개), 실패·오류·건너뜀 0개. 최초 실행의 2개 실패는 Mockito strict stubbing에서 첫 조회의 빈 응답을 명시하지 않은 테스트 설정 문제였고, 이를 보완한 뒤 같은 범위를 통과했다.
- 문서 진행 상태를 갱신하고 `git diff --check`, 신규 파일 포함 끝 공백 및 변경 문서 상대 링크를 확인했다. 실제 트랜잭션/메시지 전달 검증 결과로 확대 해석하지 않는다.

## 8-4 Consumer 연결 및 최소 통합 검증 — 2026-09-23

- `TransferRecordProcessor`가 원본 감사 표식 확인 → 별도 Settlement 트랜잭션 최대 3회/고정 1초 → 완료 재확인 또는 최종 실패 복구를 담당한다. `TransferCommandConsumer`는 처리 정상 반환 후에만 ACK하고, 복구 예외를 재시도 루프로 되돌리지 않는다.
- `CompletedTransferLookup`은 REQUIRES_NEW/readOnly/10초 경계에서 COMPLETED와 payload를 확인한다. 일치하면 중복 성공, 다른 payload이면 충돌 이관, 거래 미존재/예상 밖 상태/조회 오류이면 offset 유지·정지한다.
- 수신을 ByteArrayDeserializer로 바꾸어 key/value 원문을 Processor까지 보존한다. 명시적 JSON·UTF-8 검증 실패와 null/tombstone은 raw DLT로 이관한다. 파서 설정 오류는 정지한다. 예외 상세나 입력 헤더를 감사 기록에 복사하지 않는다.
- 전용 factory에 max.poll.records=1, max.poll.interval.ms=300000, auto commit=false, MANUAL_IMMEDIATE, 동기 commit 대기 10초를 적용했다. Hikari 연결 대기는 5초다. 120초 목표 예산에서 새 시도 여유 15초가 부족하면 정지하며 강제 취소 상한은 아니다.
- `./gradlew.bat compileTestJava --offline` 성공(31초).
- `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferRetryPolicyTest' --tests '*TransferFailureClassifierTest'` 성공(35초): 5개 클래스·98개 테스트.
- 처음 Docker 엔진이 꺼져 있어 `docker desktop start` 후 테스트했다. `./gradlew.bat test --offline --tests '*TransferCommandConsumerIntegrationTest' --tests '*TransferCommandConsumerFailureIntegrationTest'` 성공(2분 24초): 2개 클래스·6개 실제 PostgreSQL/Kafka 테스트.
- 최종 설정·DB 완료 재조회 검증 포함 `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferRetryPolicyTest' --tests '*TransferFailureClassifierTest' --tests '*TransferCommandConsumerIntegrationTest' --tests '*TransferCommandConsumerFailureIntegrationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(2분 40초): 8개 클래스·106개 테스트, 실패/오류/건너뜀 0개.
- 통합 검증: 정상 정산·DB commit 뒤 ACK 전 중단/재전달과 잔액 멱등성, 실제 DB의 완료 일치/충돌/미존재 조회, 계좌 미존재 감사 2건·DLT·offset, 잘못된 JSON 원문 보존, DLT 실패 후 정지/재시작 시 Settlement 생략, 발행 확인 저장 실패 후 허용되는 DLT 중복, 미확인 오류의 감사/DLT/offset 미진행을 확인했다. 장애는 실제 DB/Kafka를 쓰면서 spy로 해당 경계의 예외를 주입했으며 실제 broker 네트워크 장애·commit 응답 유실 재현과 구분한다.
- 마지막 리뷰에서 업무 예외로 감싼 SQL 일시 오류도 분류 우선순위에 맞게 RETRIES_EXHAUSTED로 기록하도록 보완했다. `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest'` 성공(43초): 17개, 실패/오류/건너뜀 0개. 이 매핑 보완 후 전체 통합 범위를 반복하지는 않았다.
- 전체 clean build와 8단계 전체 인수표는 아직 실행하지 않았다. Topic 프로비저닝·기본 활성화·커밋·푸시도 하지 않았다. 테스트용 컨테이너와 애플리케이션 Context는 테스트 종료 시 정리하며 Docker Desktop 엔진은 켜 둔다. 로컬 Compose DB와 `.env`는 변경하지 않았다.
- README·개요·진행 상태·설계 결정·API 명세를 최신 연결 상태로 갱신했다. `git diff --check` 및 문서 상대 링크 37개(오류 0개)를 확인했다.

## 8-5 Topic 준비 — 2026-09-23

- `scripts/Initialize-KafkaTopics.ps1` 작성: 로컬 Compose Kafka에서 기존 대상 Topic을 모두 사전 확인하고 없는 Topic만 생성한 뒤 다시 확인한다. `-CheckOnly`는 조회만 하며, 누락·불일치·CLI 실패 시 중단한다. 기존 Topic 삭제·설정 변경·파티션 증설은 하지 않는다.
- 원본/DLT 각각 파티션 3·복제 1·cleanup.policy=delete·retention.bytes=-1, 보존 기간 7일/14일을 명시한다. 두 생성은 원자적이지 않으며 중간 실패 후 재실행으로 이어갈 수 있다.
- Compose에 auto-create 비활성화 설정을 추가했다. 실행 중 broker에 적용하지 않았으며 실제 반영은 단계 종료 실행 검증에서 확인한다. `.env`·volume·기존 Kafka 데이터는 변경하지 않았다.
- `docs/KAFKA_TOPICS.md`에 로컬 실행·불일치 대응·운영 배포 전 권한/보존/파티션/가용성 체크리스트를 기록했다. Consumer는 기본 비활성화로 유지한다.
- `./scripts/Test-KafkaTopicProvisioning.ps1` 성공: 가짜 Docker 응답을 사용하는 빠른 스크립트 테스트 7개. 실제 Docker/Kafka 프로세스·Topic 생성·통합 테스트·전체 빌드는 실행하지 않았다. Java 변경이 없어 Gradle 컴파일도 실행하지 않았다.
- `git diff --check`와 PowerShell Parser의 스크립트 2개 구문 검사 성공. 변경 문서 링크/상태 일관성도 확인했다. 실제 CLI 출력·broker 설정 반영은 아직 검증하지 않았으며 8단계 전체 종료 때 검증한다. 커밋·푸시는 하지 않았다.

## 다음 작업

**로드맵 15단계까지 완료했다(2026-12-18).** 16단계는 정의하지 않았고 이후 작업은 사용자가 고른다. 후보는 데모 토큰 재발급, shadow 고정 버전 갱신, AWS 계정 정지 사유 확인, GitHub noreply 이메일 설정과 프로필 표시 이름 변경(사용자가 GitHub에서 직접)이다. 저장소는 2026-12-19 공개로 바꿨다. 2026-12-18 AWS 계정이 정지돼 EC2 재배포는 후보에서 뺐다. [데모 UI](DEMO_UI.md)는 로컬 웹 수동 테스트까지 마쳤다. [14단계 운영 기준](STAGE_14_OPERATIONS.md)과 [면접 복습](STAGE_14_REVIEW.md)은 작성 완료이며 추가 EC2 POST/재시작/10분 warmup/전체 회귀/scan을 소단계 때문에 반복하지 않는다. 운영 JSON/project·8거래 원본/7거래 백업·기존 보존 자료를 유지하고 실제 서버 상태는 새 사용자 결과 없이 바꾸어 기록하지 않는다.

이전 DB/volume/S3·구버전 사본 복원은 그 백업/이미지 조건의 근거로 보존한다. 원본 새 버전 적용과 최소 인수는 완료했지만 새 쓰기를 보존하는 무손실 downgrade·독립 재해 복구·metadata 승격은 수행하지 않았다. 보관 일수/예산/lifecycle·삭제·공개 범위 확대는 별도 결정이며 이번 완료를 설정 승인으로 해석하지 않는다. [14단계 상세 상태](STAGE_14_STATUS.md), [격리 인수](DEPLOYMENT_ACCEPTANCE.md)를 따른다. 문서 변경은 미커밋 상태이며 원격 fetch·커밋/푸시는 이번 요청에서 하지 않는다.

- 10단계 자동화·프로세스 인수와 STAGE_10_REVIEW.md를 완료했다. 검증 한계는 [인수 결과](STAGE_10_ACCEPTANCE.md)에 보존하며 모든 운영 장애를 보장한다고 표현하지 않는다.
- [11단계 인수 기록](STAGE_11_ACCEPTANCE.md)에 자동화·프로세스·사용자 실제 Slack 수신/SENT 결과를 구분해 기록했다. 복습/면접 문서도 갱신했다.
- [데모 보안 계약](DEMO_SECURITY.md)의 역할 제어·헤더 Bearer·로컬 바인딩을 구현했다. 웹 실행에는 두 역할 토큰의 해시가 필요하며 실제 `.env`나 토큰은 에이전트가 변경하지 않았다. 소단계 검증은 컴파일·빠른 테스트로 제한했다.
- 12단계 [인수 기록](STAGE_12_ACCEPTANCE.md)·[면접 복습](STAGE_12_REVIEW.md)을 완료했다. 13단계 [이미지 계획](CONTAINER_IMAGE.md)·[격리 실행](CONTAINER_RUN.md)·[CI build/scan](IMAGE_CI.md)을 작성하고 [로컬 인수](STAGE_13_ACCEPTANCE.md)/[면접 복습](STAGE_13_REVIEW.md)을 완료했다. 보안 패치 후 전체 회귀 819개·이미지 실행·Linux HIGH/CRITICAL gate를 통과했다. 코드 커밋 5851f2b의 원격 CI/SHA 산출물도 확인했고, 공개 배포는 별도 14단계다. 소단계는 정적/빠른 검증만 하고 전체 회귀는 단계 종료에 모아서 한다. 외부 TLS/방화벽·백업/복구는 14단계에서 결정·검증하며 기존 MDC/외부 대시보드 장기 목표를 이번 완료로 취급하지 않는다.
- 로컬 이체 데모가 필요하면 V3 적용 전 모든 구버전 Consumer/진행 중 트랜잭션을 종료하고 Topic·기존 offset을 확인한 뒤 명시적으로 Consumer를 활성화한다. 혼합 rolling 배포는 지원하지 않는다.
- V7(2026-12-19, 처리 기록 키에 TopicId 추가)도 같다. 이전 Consumer를 consumer lag 0으로 멈춘 뒤 적용한다. 개발용 DB에는 2026-12-20에 V7·V8을 적용했다([기록](#개발용-db에-v7v8-적용--2026-12-20)). 남아 있는 `fds-quickstart` 볼륨은 다음 기동 때 적용된다. [V7 기록](#처리-기록-키에-kafka-topicid-추가--2026-12-19)
- 커밋·원격 반영 여부는 `git status -sb`와 `git log -1 --oneline`으로 확인한다.

8-1 설계 완료는 Retry·DLT 구현 완료나 새 조회 API 제공을 뜻하지 않는다. 9~15단계의 결정 항목은 [프로젝트 개요](PROJECT_OVERVIEW.md)에 보존하며 지금 선행 구현하지 않는다.

## 알려진 제약

- 로컬 빌드와 실행은 Temurin JDK 21을 사용한다.
- Windows 예약 포트 범위와의 충돌을 피하기 위해 Redis 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 `6379`이다.
- 로컬 PostgreSQL, Redis, Kafka는 각각 단일 인스턴스이며 고가용성을 제공하지 않는다.
- Docker Engine 29와 현재 Testcontainers/docker-java 조합의 자동 API 협상 문제를 피하기 위해 Gradle 테스트 작업에 `api.version=1.44`를 고정한다.
- 애플리케이션에 입력되는 금액은 정수부 최대 17자리, 유효 소수부 최대 2자리로 제한한다.
- Testcontainers의 Kafka 정상 경로는 실제 Settlement까지 연결했지만, 로컬·운영 Consumer는 기본 비활성화 상태다.
- `AFTER_COMMIT` 연결과 10단계 복구 DB·Redis 통합 및 실제 JVM 재시작/타이머 복구를 검증했다. 수동 선점 commit의 실제 TCP 응답 유실도 확인했지만 모든 장애 지점을 망라하지 않는다. 11단계 Slack 구현과 합성 Alert 실발송은 완료했고 기본 비활성화는 유지한다. 13단계 이미지 파이프라인 검증은 완료했다. 14단계는 원격 앱 기동·이체/FDS·정상 재기동 보존·같은 서버의 별도 DB 복원·S3 백업 무결성을 확인했으나 인프라 보안 보완·교체/rollback·전체 종료 인수는 남아 있다.
- 로컬 Topic 생성·반복 실행·설정 반영은 검증했지만 기존 메시지가 있는 Topic의 보존/운영 클러스터 준비를 대신하지 않는다.
- 메시지 행 잠금 보호의 PostgreSQL 통합 검증을 완료했다. 자동 메시지 소비를 피하기 위해 `app.kafka.consumer.transfer-command.enabled` 기본값은 false로 유지하고 실제 실행 시 명시적으로 활성화한다.
- Consumer 활성화 시 알려진 오류는 제한 재시도 또는 감사·DLT 복구 후 ACK한다. 미확인 오류·결과 불명·복구 실패는 offset을 넘기지 않고 정지한다. 2026-12-19부터는 정지 뒤 정해진 간격(기본 30초·2분·10분)으로 몇 번만 자동 재시작하고, 다 쓰면 멈춘 채 운영자를 기다린다. 외부 알림·메트릭은 없다. [기록](#정산-리스너-자동-재시작-추가--2026-12-19)
- 12-3 readiness에 활성 Consumer 부모/자식의 누락·정지·일시정지 상태를 반영했다. 단, 컨테이너 RUNNING은 broker 연결·할당·처리 진전/lag를 증명하지 않으며 readiness 실패 자체가 API 직접 호출을 차단하지 않는다. FDS/알림 진단은 별도 info이며 비활성화는 전체 파이프라인 준비 완료가 아니다.
- Settlement 실패는 트랜잭션 밖으로 전파해 잔액과 거래 저장을 rollback한다. 감사 Service의 별도 트랜잭션을 Consumer 실패 경로에 연결했으며, commit 결과 불명은 먼저 완료 거래를 재확인한다.
- Settlement 트랜잭션 timeout 기본값은 10초이며 배포 환경의 DB 지연 특성에 맞춘 조정과 관측 지표는 12단계에서 보완한다.
- 120초는 처리 목표 예산이지 강제 취소 SLA가 아니다. 감사 표식만으로 이미 진행 중인 다른 실행을 취소하거나 DB/Kafka 원자성을 보장하지 않는다.
- 10-5의 조회 HTTP 계약과 12-2의 READER/OPERATOR 역할 제어를 구현했다. 완료 거래와 메시지 단위 실패(UNKNOWN)를 구분하며 404를 이체 실패로 해석하지 않는다. 합성 데이터 전체 조회 권한이지 고객 계좌 소유권 보호가 아니다. 역할 토큰 만료/개인별 회수는 없으며 원격 TLS/접근 제한은 미검증이다.
- 메시지 처리 기록(`transfer_message_state`)과 메시지 감사의 키에는 2026-12-19부터 Kafka TopicId가 들어간다. 그래서 토픽을 다시 만들어도 새 메시지가 예전 기록과 겹쳐 건너뛰어지지 않는다. [기록](#처리-기록-키에-kafka-topicid-추가--2026-12-19)
  - 남은 한계: 앱이 도는 중에 리밸런스 없이 토픽이 다시 만들어지는 경우는 일부만 막는다. DLT 헤더에는 TopicId가 없다. 사라진 Kafka 데이터 속 처리 전 메시지는 되살리지 못한다.
  - V7은 이전 Consumer를 lag 0으로 멈춘 뒤 적용한다.
  - 개발용·빠른 시작 Compose는 2026-12-19부터 Kafka 데이터를 볼륨(`/var/lib/kafka/data`)에 둔다. [옮긴 기록](#개발용-kafka-데이터를-볼륨으로-옮김--2026-12-19)
- FDS 이력 대조와 복구 후보 조회는 2026-12-19 V8부터 쿼리 모양에 맞춘 인덱스를 쓴다. 측정은 합성 데이터 한 번이고 쓰기 비용은 재지 않았다. V8의 `CREATE INDEX`는 생성 중 `account_transfer` 쓰기를 막으므로 큰 테이블에서는 `CONCURRENTLY`로 먼저 만들어야 한다. [기록](#fds-조회-인덱스-정비--2026-12-19)
- Testcontainers Kafka는 현재 Confluent Platform 7.6.1 이미지를, 로컬 Compose는 Apache Kafka 3.9.0 KRaft 이미지를 사용하므로 배포 이미지 자체의 완전한 동등성은 보장하지 않는다.
