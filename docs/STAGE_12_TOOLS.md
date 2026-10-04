# 12-7 최소 검증 도구

2026-10-02. 12-7에서 테스트 전용 코드와 격리 데이터를 준비했고 이후 단계 종료 검증까지 수행했다. **최종 실행 결과·보완·한계는 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따른다.** 아래 소단계 미실행 설명은 12-7 당시 기록이다. 종료 인수에서 같은 task에 실제 HTTP/S3 및 DB/Kafka 장애 4개 테스트, 별도 `Stage12FdsFaultIntegrationTest`를 추가했다. S7 실제 SQL은 일반 전체 회귀의 `PendingBacklogIntegrationTest`에 포함한다.

## 추가한 구성

- `src/test/java/com/example/realtime/operations/Stage12Workload.java`: 실행 UUID와 계좌 ID로 재현 가능한 requestId/집중·분산 입력 생성, 최대 200건, 합성 초기 잔액 100,000.00/이체 1.00. DB payload·각 계좌 잔액 대조와 nearest-rank p50/p95/p99 계산. 빈 표본은 null이다.
- `Stage12LoadRunner.java`: 최대 동시성 8의 closed-loop 전송과 500ms 간격의 DB 완료 관측. 202/HTTP 오류/응답 불명·완료/미해결·관측 오류를 분리한다. 표본/건수/잔액을 대조하고 PASS/FAIL/BLOCKED 요약만 반환한다. Gateway 대역으로 Docker 없이 검증할 수 있다.
- `Stage12LoadIntegrationTest.java`: **S2 집중·분산 기준선용 실행 진입점**이다. Spring Boot 임시 loopback 포트 + 새 PostgreSQL/Kafka Testcontainers를 사용한다. 외부 URL/DB 입력을 받지 않고 실제 DataSource URL이 생성한 DB와 같은지 확인한 뒤 fixture를 삽입한다. READ_ONLY/REPEATABLE_READ로 한 회차의 거래·잔액 스냅샷을 읽는다.
- `Stage12WorkloadTest`/`Stage12LoadRunnerTest`: 실제 소켓/DB 없는 12개 테스트다. 생성 상한·분배·UUID·금액·분위수·계좌별 정합성·응답 불명·관측 기한·비밀 제외 등을 확인한다.

업무 코드·의존성·migration은 추가/변경하지 않았다. 이번 build.gradle 변경은 `stage12-load` 태그의 일반 test 제외와 별도 `stage12Load` 작업뿐이다. 이전 단계의 build.gradle 변경은 보존했다.

## 실행 구분

이번 소단계에서 실행한 빠른 검증:

```powershell
.\gradlew.bat test --offline --tests '*Stage12WorkloadTest' --tests '*Stage12LoadRunnerTest'
.\gradlew.bat stage12Load --dry-run --offline
```

첫 명령은 테스트 소스 전체를 컴파일하지만 위 단위 테스트만 실행한다. 두 번째는 task 연결만 확인하며 출력의 SKIPPED는 dry-run 표시다. Docker를 사용한 성공 기록이 아니다.

**아래 명령은 실제 통합·부하·장애 인수를 실행한다. 일상적인 소단계 검증에서는 실행하지 않는다.** Docker/격리 환경과 자원 여유를 먼저 확인한다. 12단계 종료 실행과 항목별 재검증 기록은 인수 문서에 있다.

```powershell
.\gradlew.bat stage12Load --offline
```

일반 `test`/`clean build`에는 부하 태그를 제외했다. 전체 build 성공만으로 S2 완료라고 표시하면 안 된다. `stage12Load`는 별도 명령이며 결과 캐시로 부하 실행을 건너뛰지 않는다. Testcontainers 이미지가 없으면 외부 이미지 다운로드가 필요할 수 있다. Gradle offline이 Docker 이미지 다운로드까지 막지는 않는다.

## 범위·격리·결과 해석

- 동시성 1/8 × 집중/분산 × 3회, 본 측정 200건 전에 별도 계좌의 warm-up 20건을 실행한다. 준비 SQL의 계좌 생성 시간은 측정에 포함하지 않는다. 회차별 20개 계좌와 requestId를 새로 생성하고 다른 회차 데이터를 삭제하지 않는다. 첫 non-PASS에서 중단한다.
- 한 테스트 JVM/DB/broker를 공유한다. 회차가 진행되면 테이블·Kafka 데이터가 늘고 JVM도 예열되며, 홀수/짝수 반복의 집중/분산 순서를 번갈아 둔다. 완전히 동일한 초기 DB 크기·cold-start 반복 실험은 아니다. 결과 해석 때 이 한계를 보존한다.
- Consumer concurrency=1, topic partitions=3. HTTP 동시성 8은 Consumer 8개가 아니다. Kafka 이미지는 기존 테스트와 같은 `confluentinc/cp-kafka:7.6.1`이며 Compose broker와 버전/환경이 다를 수 있다. 결과를 운영 최대 처리량으로 일반화하지 않는다.
- test 프로필과 명시적 설정으로 local `.env` import를 사용하지 않고 FDS·복구·알림·수동 명령을 끈다. 임시 역할 토큰을 JVM 메모리에서 생성하며 실제 자격 증명을 읽거나 문서/JSON에 넣지 않는다. HTTP redirect도 따르지 않는다. Redis/실제 Slack은 사용하지 않는다.
- 실제 DB/Kafka는 Testcontainers 생명주기로 정리한다. 기존 컨테이너 이름이나 volume을 받아 삭제하지 않는다. 현재 사용자 서버와 Docker 상태는 이번 구현에서 조회/변경하지 않았다.
- `build/stage12-load/<UUID>/`에 환경 요약, 각 회차의 합성 fixture와 result JSON을 기록한다. Gradle HTML/XML은 `build/reports/tests/stage12Load`와 `build/test-results/stage12Load`다. build/는 Git 제외 대상이므로 인수 시 필요한 비밀 없는 요약을 문서에 옮긴다. `clean` 전에 증거 보존 여부를 확인한다.
- 결과는 전체 HTTP 상태별 건수, 응답 불명 수, 미제출 수, 고유 완료/미해결 수, 관측 오류, 잔액 대조, 접수/완료 관측 지연 분위수와 처리율이다. HTTP 지연 분포는 202 표본만 포함하며 나머지 건수를 따로 제공한다. 현재 요약은 개별 지연 원시 표본이나 실제 polling 간격 분포를 저장하지 않는다. 요청 ID/명령은 합성 fixture에서만 제공하며 예외/응답 원문·헤더는 결과에 없다.
- 500ms는 조회 후 대기 간격으로 DB 조회 시간·스케줄링에 따라 관측 간격이 더 길어진다. 완료 지연은 관측 상한 성격이다. 120초는 새 입력/관측 중단 기준이며 진행 중 HTTP(요청별 최대 10초), DB connection 획득/SQL의 초 단위 timeout과 worker 종료 대기 때문에 프로세스 전체의 엄격한 120초 deadline은 아니다. 기한 초과는 BLOCKED/미해결로 남기고 실패 확정·취소로 바꾸지 않는다.
- DB 관측 오류가 있었으면 이후 회복해도 이번 결과는 BLOCKED로 두어 조용히 성공으로 바꾸지 않는다. HTTP 응답을 잃었어도 DB 완료를 찾을 수 있으며 접수 성공 실험으로는 PASS가 아니다. 임의 payload/잔액 불일치는 FAIL이다. 이 실행기는 고유 요청의 S2 전용이며 중복 요청의 통계에 재사용하지 않는다.

## 아직 남은 종료 검증

S1 실제 HTTP 보안/운영 endpoint, S3 중복/업무 실패, S4~S6 장애·복구, S7 PENDING SQL/실행 계획/timeout은 이 부하 진입점에 섞지 않았다. 기존 통합 테스트·운영 인수 도구를 활용하고 부족한 실제 endpoint/SQL 검증을 단계 종료 작업에서 보완한다. 실제 장애 주입이나 모든 시나리오용 새 자동화 엔진을 선행 작성하지 않는다.

실행 전 commit/미커밋 상태, OS·Docker 자원·실제 pool/버전, 초기 데이터 크기 등 [검증 계획](STAGE_12_VALIDATION_PLAN.md)의 환경 증거를 추가로 기록해야 한다. 운영 지표 전후 비교·실제 polling 간격이 필요한 정밀 측정은 별도로 수집한다. 이번 환경 JSON만으로 모든 재현 조건이 충족된다고 하지 않는다.

종료 검증에서 최신 전체 회귀 + 별도 S2 부하 + 필요한 장애 인수와 null 응답 보완을 수행했다. 현재 명령 `stage12Load`는 S1~S6의 6개 인수 테스트를 실행하므로 더 이상 S2 전용 실행 명령이 아니다. 상세 측정값·각 실행의 실패/통과·재실행 범위는 [인수 기록](STAGE_12_ACCEPTANCE.md), 코드 기반 설명은 [면접 복습](STAGE_12_REVIEW.md)을 따른다.
