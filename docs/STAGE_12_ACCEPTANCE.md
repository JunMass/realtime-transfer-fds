# 12단계 인수 기록

2026-10-02. **12단계의 합의된 최소 보안·관측·검증 범위 인수 완료.** S1~S7은 아래의 분리된 실행/회귀 근거로 확인했다. 합성 데이터의 접근 제한 데모 범위이며 고객 인증/고가용성/최대 TPS 인증이 아니다.

## 환경과 식별

- 기반 commit: `43c0388` + 미커밋 11/12단계 변경. 커밋/푸시는 하지 않았다.
- 전체 회귀 당시 bootJar SHA-256: `B220C61D809C39A922B6DE98BD23929DE24F7E25ED7ED0975AF32EBD26F4209D`. null 직렬화 보완 후 다시 만든 bootJar: `AA7324CDEF39D19CDD786529265D1BA97D07978B78C0ACFC152DC523940D1215`.
- OS API 보고: Microsoft Windows 10.0.26200. Java Temurin 21.0.12, 테스트 JVM heap 상한 512MiB, 논리 CPU 16.
- Docker Engine 29.6.2, Docker 자원 CPU 16 / RAM 8,097,722,368 bytes. PostgreSQL `16.4-alpine`, Kafka 테스트 이미지 `confluentinc/cp-kafka:7.6.1`, Redis `7.4.2-alpine`.
- S2는 Consumer concurrency=1 / topic 파티션 3 / HTTP 동시성 1 또는 8 / 완료 polling 대기 500ms. JVM/DB/broker를 공유하고 회차별 합성 계좌는 새로 생성한다. 데이터 누적과 JVM 예열 때문에 cold-start 비교가 아니다.
- 기존 Compose 컨테이너 4개와 사용자 DB/서버·`.env`·실제 Slack은 대상이 아니다. Testcontainers가 생성한 자원만 사용하며 별도 HTTP 서버도 임시 loopback 포트다.

## 실행 결과

| 검증 | 명령 / 근거 | 결과 |
| --- | --- | --- |
| 최신 업무 코드 전체 회귀 | `.\gradlew.bat clean build --offline` | **8분 6초, 87개 클래스·819개 테스트, 실패/오류/건너뜀 0** |
| 1차 별도 인수 | `.\gradlew.bat stage12Load --offline` | 4분 26초, 6개 중 S1/S2/S3 통과. S4/S5/S6 실패를 아래와 같이 분리해 보완 |
| null 응답 보완 범위 | `.\gradlew.bat test --offline --tests '*PendingBacklogInfoContributorTest' --tests '*PendingBacklogIntegrationTest'` | **1분 8초, 2개 클래스·11개 테스트 통과**. 전체 819개 결과와 구분 |
| 2차 장애 인수 | `.\gradlew.bat stage12Load --tests '*Stage12FdsFaultIntegrationTest' --tests '*Stage12LoadIntegrationTest.owned*' bootJar --offline` | 2분 19초, S5 Kafka/S6 Redis 통과. S4는 복원 watchdog과 pool 검증 대기 조건 보완 후 한 항목만 재확인 |
| 최종 DB 장애 인수 | `.\gradlew.bat stage12Load --tests '*Stage12LoadIntegrationTest.ownedDatabaseOutageAndRecovery' --offline` | **59초, S4 1개 테스트 통과**. UNKNOWN의 명시적 null·readiness/liveness·결과 조회 실패와 복원 후 완료 확인 |
| 실제 PENDING SQL | `PendingBacklogIntegrationTest` (위 전체 회귀에 포함) | 7개 테스트 통과: 0/1/1000/1001 경계·상태 제외·실제 SQL timeout/독립 조회/회복·10만 배경 데이터 실행 계획 |

전체 build는 의도적으로 `stage12-load` 태그를 제외하므로 별도 인수 결과와 합쳐 판단한다. 전체 회귀 뒤 아래 null 응답 보완을 했으며 전체 819개를 다시 돌렸다고 표현하지 않는다. 보완 범위 11개와 실제 HTTP 장애 응답으로 재검증한다.

### 인수 중 발견·보완

- **운영 응답 계약:** Actuator mapper가 null을 생략해 UNKNOWN의 count가 누락됐다. `Measurement`에 `@JsonInclude(ALWAYS)`를 붙이고 NON_NULL mapper 단위 테스트 및 실제 HTTP로 명시적 null을 확인한다. 업무 처리·잔액·DB 스키마 변경은 없다.
- **Redis 테스트 설정:** `recovery.enabled=false`에서 복구를 요구했다. 테스트만 true로 수정하고 자동 scan initial delay는 1시간으로 두어 명시적 recover를 확인한다. 운영 기본 false는 유지한다.
- **장애 주입 격리:** DB 컨테이너 stop/start 직후 다음 Kafka 테스트의 준비 조회도 연결에 실패했다. 포트/재기동 준비를 섞지 않고 응답 중단만 주입하도록 pause/unpause로 전환했다. S5까지 같은 테스트 DB에 부수 영향을 남기지 않도록 분리했다.
- **DB 시간 예산:** pool 유효성 검사 기본 대기 약 5초가 누적되면서 15초 복원 watchdog이 먼저 해제되어 info가 AVAILABLE을 관측했다. 테스트 pool connection=1초/validation=0.5초/socket read=2초를 명시하고 실제 설정값도 assert한다. 전체 HTTP가 SQL timeout과 같지 않음을 보여주는 테스트 환경 문제이며 운영 pool 값을 임의로 튜닝하지 않았다.

## 시나리오 범위

- S1: 실제 loopback HTTP로 health/liveness·readiness/info·역할별 거절·metric allowlist 및 정상 이체 결과 조회를 확인한다. 고객 소유권/배포 TLS 검증은 아니다.
- S2: 12개 본 측정 회차(각 200건)와 별도 warm-up(각 20건). payload·계좌별 잔액을 대조한다. 결과값은 아래 최종 기록으로 확정한다.
- S3: 같은 ID/내용 20번을 동시성 8로 접수하고 한 번의 잔액 변경을 확인한다. 잔액 초과는 202 뒤 DLT_PUBLISHED 감사와 거래 미생성·잔액 보존을 대조한다. 물리 DLT/offset 상세는 기존 Consumer 통합 회귀도 함께 근거로 삼는다.
- S4: 테스트 DB 컨테이너만 pause/unpause하고 readiness 503, liveness 200, 조회 503, TTL이 지난 backlog UNKNOWN/null을 확인한다. 복원 후 새 이체 완료를 확인한다. in-flight COMMIT 응답 유실을 이번 HTTP 실험에서 주입한 것은 아니다.
- S5: 테스트 Kafka 컨테이너만 pause/unpause하고 발행 503·liveness를 확인한다. 복원 후 같은 requestId/payload 재시도와 단일 잔액 변경을 확인한다. broker 단절에 readiness DOWN을 강제하지 않는다.
- S6: 실제 Redis 컨테이너 pause/unpause로 응답 지연을 유발한다. 20건 기준 처리 이후 한 건의 이체 COMPLETED/잔액을 유지하고 FDS 실패/복구/Alert 중복 방지를 확인한다. Settlement→AFTER_COMMIT 경로를 직접 호출하며 Kafka/HTTP를 거치는 단일 종단 장애 실험은 아니다. 정상 평가를 위한 Redis 이력 metadata fixture를 사용하며 실제 20분 연속 관측 증거는 아니다.
- S7: 실패 시 UNKNOWN/null, SQL timeout 후 독립 알림 조회와 연결 재사용, 상태 필터·상한·DB 시각을 실제 PostgreSQL에서 확인한다. 캐시 동시 갱신/TTL의 자세한 분기는 빠른 테스트, HTTP에서의 TTL 만료/실패 표시는 S4를 함께 근거로 삼는다.

S4/S5 복원 watchdog은 15초, S6 unpause watchdog은 10초다. 정상 종료 경로도 finally에서 복원한다. 운영 리소스를 중단하거나 전역 데이터 삭제 명령을 실행하지 않는다.

## 조회 비용

각 테이블에 처리 완료 배경 100,000건 + PENDING 1,001건을 넣고 ANALYZE 뒤 `EXPLAIN (ANALYZE, BUFFERS)`를 수집했다.

| 쿼리 | 실제 실행 시간 | 접근 경로 |
| --- | --- | --- |
| FDS PENDING | 0.594ms | `idx_account_transfer_fds_recovery` Index Scan → 1,001행 정렬/집계 |
| 알림 PENDING | 0.565ms | `idx_notification_candidates` Bitmap Index/Heap Scan → 1,001행 정렬/집계 |

위 수치는 최초 전체 회귀에서 측정했다. 보완 범위 재검증에서는 각각 0.575ms/0.754ms였다. 현재 fixture에서는 기존 인덱스로 충분했으므로 새 migration/인덱스는 추가하지 않았다. 이는 해당 실행의 warm buffer·선택도 조건이다. 10만 건 전체가 PENDING인 경우, 동시 쓰기·디스크 압박·실제 운영 규모까지의 비용 상한을 증명하지 않는다. LIMIT가 스캔/정렬 비용을 항상 제한한다는 주장은 하지 않는다.

원본 계획: `build/stage12-evidence/pending-query-plans.txt`. 2초 query timeout 검증은 별도 연결의 ACCESS EXCLUSIVE 잠금으로 수행하고 rollback으로 해제했다. HTTP 전체 2초 deadline 검증이 아니다.

## S2 부하 측정 결과

실행 ID: `6248b0de-e45a-4d56-841c-57ee8753aeb1`. 본 측정 **12회·2,400건 모두 PASS**, warm-up 12회·240건도 PASS다. 모든 본 회차에서 계좌별 잔액 대조 성공, 미해결/응답 불명/DB 관측 오류 0이다.

아래는 조건별 **3회 결과의 최솟값~최댓값**이다. p95/p99를 합치거나 평균 내어 전체 분포라고 표시한 것이 아니다. 시간 단위는 ms, 완료 처리율은 input 시작부터 drain 종료까지의 고유 완료 건/초다.

| HTTP 동시성 / 패턴 | 본 측정 건수 | HTTP p95 범위 | HTTP p99 범위 | 완료 처리율 범위 |
| --- | --- | --- | --- | --- |
| 1 / 집중 | 600 | 8.11~14.62 | 11.50~18.87 | 19.27~25.73 |
| 1 / 분산 | 600 | 8.46~12.24 | 9.63~26.73 | 22.58~25.70 |
| 8 / 집중 | 600 | 14.81~30.58 | 24.56~37.56 | 23.44~27.55 |
| 8 / 분산 | 600 | 18.16~28.35 | 24.03~36.94 | 22.35~29.57 |

HTTP 접수 속도와 DB 완료 처리율은 다르다. 단일 Consumer·로컬 Docker·기존 Compose가 켜진 PC·공유 JVM/누적 데이터 조건의 측정값이며 최대 TPS, 운영 SLO, 집중/분산의 일반적인 우열을 증명하지 않는다. 동시성을 올려도 완료 처리율이 비례 증가하지 않았지만 이 자료만으로 원인을 특정하거나 비동기화/인덱스 개선 필요성을 단정하지 않는다. 튜닝이나 업무 처리 구조 변경은 하지 않았다.

## 보존할 증거와 한계

- 전체 회귀 원본 XML: `build/stage12-evidence/full-regression`. 마지막 보완 11개 XML/HTML: `build/test-results/test`, `build/reports/tests/test`.
- 1차/2차 인수 XML: `build/stage12-evidence/first-acceptance`, `build/stage12-evidence/second-acceptance`. 마지막 인수 XML/HTML: `build/test-results/stage12Load`, `build/reports/tests/stage12Load`.
- 부하 원본: `build/stage12-load/<UUID>/`의 허용된 환경 요약·합성 fixture·result JSON. build/는 Git 제외이므로 주요 수치는 이 문서에 보존한다.
- 이번에는 이전 Windows 대화형 CLI 인수 스크립트를 재실행하지 않았다. 현재 Python에 pywinpty가 없으며 별도 설치하지 않았다. non-web 컨텍스트/명령의 자동 회귀와 과거 [10단계](STAGE_10_ACCEPTANCE.md)·[11단계](STAGE_11_ACCEPTANCE.md) 프로세스 증거를 구분한다.
- 실제 Slack 재발송·원격 공개 접근·TLS/방화벽·다중 인스턴스·상시 Kafka lag·MDC/구조화 로그·Prometheus/Grafana는 이번 완료 범위가 아니다. [계획](STAGE_12_VALIDATION_PLAN.md)과 [도구 안내](STAGE_12_TOOLS.md)의 측정 한계도 유지한다.

남은 필수 인수 실패는 없다. 기존 Compose 컨테이너 ID는 유지했고 검증 컨테이너는 Testcontainers가 정리했다. 다음은 13-1 이미지 빌드 범위 설계이며 [면접 복습](STAGE_12_REVIEW.md)에 구현 이유·근거·한계를 정리했다. 커밋/푸시는 별도 요청 전 수행하지 않는다.
