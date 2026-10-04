# 12-6 성능·장애 검증 계획

작성: 2026-10-02. 이 문서는 실행 전 계획이다. 12-7에서 [최소 도구와 격리 fixture](STAGE_12_TOOLS.md)를 준비했고, 이후 종료 검증을 수행했다. **실제 결과·계획과 달라진 주입 방식·재검증·제약은 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따른다.** 아래 NOT_RUN은 결과 양식의 초깃값이지 현재 미실행 상태가 아니다.

## 1. 범위와 안전 조건

- 목적: 접근 제한 데모의 이체 정합성, 실패 격리·복구, 운영 관측의 의미를 실제 동작과 대조한다. 최대 처리량 인증이나 금융기관 수준의 가용성을 주장하지 않는다.
- 전용 DB/Redis/Kafka와 테스트 JVM, 합성 계좌만 사용한다. 실행별 식별자·컨테이너/포트·DB·topic/group·Redis 키 영역을 기록하고 격리가 확인되지 않으면 시작하지 않는다. 기존 Compose 리소스를 이름만 바꿔 재사용하지 않는다.
- 실제 `.env`, 사용자 서버·DB/volume·offset·Redis 키·Slack 채널은 변경하지 않는다. `.env` 자동 import와 실발송 설정이 유입되지 않도록 테스트 프로필/명시적 설정을 점검한다. 역할 토큰은 실행 시 임시 생성하고 헤더·해시·비밀 URL을 결과물에 저장하지 않는다.
- 알림/dispatch/수동 명령은 기본 false를 유지한다. 알림 전달 회귀가 필요하면 기존 loopback HTTP 대역과 Notification 통합 테스트를 사용하며 실제 Slack은 호출하지 않는다.
- 장애 주입 전 소유 리소스의 정확한 ID와 복구 방법을 기록한다. 한 번에 한 의존성만 중단하고, 매 시나리오 종료/예외 때 복원한다. 기존 전체 컨테이너 종료, `down -v`, `FLUSHALL`, 광범위한 데이터 삭제는 사용하지 않는다. 정리는 이번 실행이 생성한 검증된 대상만 한다.
- 요청 폭주/무한 재시도를 피한다. 일반 부하 회차는 최대 120초, 장애 주입은 최대 15초, 복구 관찰은 복원 후 최대 120초를 초깃값으로 둔다. 시간 초과는 **관측 기한 초과/미해결**이지 자동 rollback·실패 확정이 아니다. 정합성 불일치, 격리 오류, 비밀 노출, 복원 실패 발견 시 새 입력을 중단하고 증거를 보존한다.

## 2. 공통 입력과 관측

### 재현 조건

실행 시 commit과 미커밋 변경 식별, JDK/애플리케이션/DB/Kafka/Redis 버전, OS, CPU/RAM, Docker 자원, JVM heap, DB pool, topic 파티션/Consumer concurrency, 활성 플래그, 초기 행 수·인덱스·Redis 이력 상태를 기록한다. 버전/리소스를 이 문서에 추측해서 채우지 않는다.

각 회차에 새 합성 계좌 20개(10쌍), 초기 잔액 각각 100,000.00, 금액 1.00의 유효 요청 200개를 사용한다. 집중 부하는 첫 쌍만 사용하고 분산 부하는 10쌍에 균등 분배한다. 모두 출금 잔액이 충분하며 외부 계좌 생성/입출금 작업이 섞이지 않게 한다. 동일 requestId의 정상 재시도는 원래 payload를 유지한다.

부하 생성기는 고정 동시성의 closed-loop 방식으로 요청 응답 후 다음 요청을 보낸다. 접수 동시성은 1과 8, 패턴은 집중/분산의 네 조건이다. 각 조건에서 별도 warm-up 계좌로 20건(측정 제외)을 완료한 뒤 본 회차 200건을 3회 반복한다. 본 회차의 20개 계좌에는 warm-up 이체가 섞이지 않는다. 반복마다 새 데이터와 동일 기동/예열 절차를 적용하고 집중/분산 실행 순서를 번갈아 배치한다. 자원 한계로 축소하면 변경 조건을 기록하고 다른 규모의 결과를 직접 비교하지 않는다.

기본 부하는 Consumer만 활성화하고 FDS/복구/알림은 비활성화하여 이체 기준선을 측정한다. FDS 활성화의 영향은 별도 20건 시나리오에서 관측한다. 집중 key는 Kafka 파티션 분배에도 영향을 주므로 패턴 차이를 DB 잠금 효과 하나로 설명하지 않는다. Consumer concurrency와 실제 분배도 함께 기록한다.

### 판정에 쓰는 값

- **접수:** 클라이언트 단조 clock으로 HTTP 왕복 시간을 기록한다. 전체 시도 수와 HTTP 상태별 수·timeout을 분리하고, 202 응답 표본의 p50/p95/p99와 표본 수를 보고한다. 정렬한 N개 표본에서 `ceil(p*N)`번째 값(nearest-rank)을 사용한다. 200건의 p99는 표본이 적은 참고값이며 SLO/최대 처리량 증명이 아니다. 고정 동시성 결과를 고정 도착률 부하로 해석하지 않는다.
- **완료:** 202 건수가 아니라 DB의 해당 실행 고유 requestId별 COMPLETED와 정확한 payload를 정본으로 대조한다. 전체 잔액뿐 아니라 각 계좌의 `초기 잔액 + 완료 입금 합 - 완료 출금 합`을 확인한다. 금액 계산은 decimal로 하고 중복 ID는 한 번만 합산한다.
- **처리량:** 접수 건수/접수 구간과 고유 완료 건수/입력 시작부터 drain 종료까지를 별도로 보고한다. 종료 조건은 모든 대상의 결과 대조 또는 관측 기한 만료다. 미완료 수를 분모에서 몰래 제외하지 않는다.
- **완료 관측 지연:** 같은 측정 프로세스가 격리 DB에서 해당 requestId 집합의 완료를 제한된 일괄 조회로 확인한다. `최초 완료 관측 - 최초 요청 시작`을 기록한다. 구현은 조회 후 500ms 대기이며 조회 소요·실제 polling 간격의 원시 표본은 아직 저장하지 않는다. polling/DB 대기를 포함한 상한 성격의 관측 지연이지 정확한 commit 시각의 지연이 아니다. 테스트 도구에만 구현했고 운영 API에는 추가하지 않는다.
- **오류/불명:** 접수 timeout/503도 저장되지 않았음을 보장하지 않는다. 복구 후 동일 requestId와 payload로 재확인한다. 결과 GET의 404는 `TRANSFER_RESULT_NOT_AVAILABLE`, 감사만 있는 200/UNKNOWN은 메시지 실패 근거이지 요청 전체 FAILED가 아니다. 관측 기한 초과 항목을 성공 분포에서 제외했다면 개수와 제외 이유를 반드시 병기한다.
- **운영 지표:** 회차 전후 네 [처리 지표](PROCESSING_METRICS.md)의 차이, [운영 상태](OPERATIONS_HEALTH.md), [PENDING 관측](PENDING_BACKLOG.md)을 수집한다. 미등록 지표 404를 0으로 채우지 않는다. Consumer/FDS Timer를 더해 종단 지연으로 만들거나 Timer count를 고유 거래 수로 쓰지 않는다. info는 평상시 10초 이상 간격으로 읽고 캐시 경계 실험만 별도로 한다.

## 3. 최소 시나리오와 성공 기준

아래 ID는 결과 기록에 그대로 사용한다. 각 행의 사전 조건 → 주입 → 관측 → 복원 → 대조를 순서대로 수행한다. 모든 결과 칸의 초깃값은 NOT_RUN이다.

| ID | 입력·실험 | 성공 기준 / 해석 제한 |
| --- | --- | --- |
| S1 보안·정상 경로 | 실제 HTTP에서 health/liveness, 보호 조회, 두 역할, 금지 경로를 확인. 정상 이체 1건을 접수하고 결과 GET/DB 대조 | 공개 최소 health만 익명 허용, 보호 경로 익명 401, READER 쓰기 403, OPERATOR 정상 입력 접수 202. info/readiness와 네 metrics GET은 두 역할만 허용. 목록/다른 metrics는 차단. 완료 거래/잔액 일치, 응답에 비밀 없음. 기동 직후 probe 상태와 정상 준비 완료를 구별 |
| S2 집중·분산 기준선 | 위 네 부하 조건 × 3회. Consumer 활성, FDS/알림 비활성 | 유효 고유 입력 200건 모두 관측 기한 내 완료, 음수 잔액/중복 거래 없음, 계좌별 및 전체 잔액 일치. 오류·timeout·미완료는 별도 보고. 속도 우열이나 임의 TPS 목표를 합격 기준으로 만들지 않음 |
| S3 멱등성·업무 실패 | 동일 ID/동일 payload 1.00 요청 20번을 동시성 8로 전송. 별도 ID의 잔액 초과 요청 1건도 전송 | 중복은 거래 1건·잔액 변경 1회. 잔액 부족은 완료 거래/잔액 변경 없음, 정책에 맞는 메시지 실패 감사/DLT 근거. 202만으로 업무 성공 판정 금지. 감사·DLT 재전달 중복 가능성은 기존 계약 적용 |
| S4 DB 단절 | 정상 완료 후 격리 DB만 최대 15초 단절. 보호 결과 GET/readiness/info 관측 후 복원. 입력은 최대 5건의 고정 ID로 제한 | DB 단절 확인 시 readiness DB DOWN, liveness는 JVM이 살아 있으면 UP. 결과 조회 장애는 503, 새 backlog 갱신 실패는 UNKNOWN/null(캐시 TTL 이전 성공값은 허용). 복원 후 정본을 재대조하고 중복 잔액 변경 없음. DB commit 유실의 정밀 주입은 기존 회귀와 구분 |
| S5 Kafka 단절 | 격리 broker만 최대 15초 중단, 고정 ID 5건 이내 접수 시도, 복원 후 결과/offset 확인 | 발행 확인 실패는 제한된 오류 경로로 반환. timeout 뒤 실제 저장 가능성 때문에 미저장 단정 금지. 복원 후 같은 ID/payload의 재시도에도 중복 변경 없음. readiness는 로컬 컨테이너 상태만 보므로 broker 단절 자체에 반드시 DOWN을 요구하지 않음 |
| S6 FDS 실패 격리·복구 | Consumer/FDS 활성, 알림 false. 기준 20건 관측 뒤 별도 격리 fixture에서 Redis 단절 중 이체 1건 완료, Redis 복원 후 정책상 가능한 복구 관측 | 이체는 COMPLETED와 잔액 변경을 유지. FDS에 안전한 실패 코드/횟수/예약 또는 결과 불명 보호가 남음. 복구 시 Alert 중복 없음. 이력 부족이면 FAILED/FDS_INSUFFICIENT_HISTORY도 올바른 결과이며 무조건 COMPLETED를 요구하지 않음 |
| S7 PENDING와 쿼리 비용 | 격리 fixture에 대상별 PENDING 0/1/1000/1001건 및 제외 상태 혼합. 비활성 설정·캐시 전후·한쪽 SQL 오류·복구 관측. 별도 10만 행 배경 데이터에서 실행 계획 확인 | 상한/하한 여부/최장 대기/DB 시각 정확, UNKNOWN은 null, FAILED/PROCESSING 제외. 동시 info 요청은 같은 갱신 공유. timeout 뒤 연결 재사용 확인. 조회로 업무 행 변경 없음. 실행 계획/시간/스캔·정렬/버퍼 비용을 기록하고 필요 시 인덱스 보완 후 재검증 |

S4~S6에서 오류 처리 후 Consumer가 정책에 따라 정지할 수 있다. 의존성 복원만으로 자동 재개했다고 가정하지 않는다. 상태·감사·DLT·offset을 확인하고 필요한 명시적 재기동을 기록한다. 미확인 상태에서 offset을 넘기거나 DB 상태/시도 횟수를 수정하지 않는다.

S6은 두 조건을 구분한다. 빈 Redis의 WARMING_UP은 실제 계약을 그대로 확인한다. 정상 평가·복구 성공을 확인하는 조건은 기존 Redis 통합 테스트의 **격리 이력 fixture**를 재사용한다. 이를 실제 10분 연속 관측과 동일한 증거로 제시하지 않는다. 완료 시각을 과거/현재로 덮어써 5분 제한을 우회하거나 실제 거래를 재평가하지 않는다.

S7은 SQL timeout 2초와 connection 획득 대기를 구분한다. 테스트 전용 잠금/연결 제한 등 실패 주입을 택하고 복원 가능한 범위로 한정한다. info HTTP 전체가 2초 안에 끝나야 한다는 잘못된 합격 기준은 두지 않는다. 실행 계획/대량 fixture는 이번 문서 작성에서 실행하지 않는다.

## 4. 실행 순서와 필요한 최소 도구

1. 12-7에서 S2 전용 격리 실행 진입점과 고정 수 입력·deadline·안전한 결과 파일을 준비했다. 가짜 HTTP/DB로 입력 생성·percentile·기한 종료·비밀 제외를 확인했으며 실제 프로세스/DB는 시작하지 않았다. 모든 S1~S7 자동화를 만들지는 않았다. 적용 범위와 증거 수집 한계는 [도구 안내](STAGE_12_TOOLS.md)를 따른다.
2. 단계 종료 때 환경/데이터/활성 플래그를 검토한 뒤 기존 PostgreSQL/Kafka/Redis/Slack 대역 통합 회귀와 전체 `clean build`를 실행한다. 인증·실제 info 연결과 PENDING SQL 검증을 누락 없이 포함한다. 기존 성공 기록을 현재 코드의 검증으로 대체하지 않는다.
3. 격리 웹 프로세스에서 S1 → S2 → S3을 실행한다. S2 결과가 확정되기 전 부하 최적화·비동기 실행기·추가 대시보드를 선행 도입하지 않는다.
4. S4 → 복원·대조 → S5 → 복원·대조 → S6 → 복원·대조 → S7을 실행한다. 장애가 다음 실험의 전제가 되지 않도록 매번 복원 확인한다. 5분 FDS 허용 기간과 복구 scan/backoff를 고려하고 실험 만료를 정책 실패로 바꾸지 않는다.
5. `STAGE_12_ACCEPTANCE.md`에 실제 결과를 작성한다(아직 생성하지 않음). 발견한 필수 오류를 수정하면 해당 검증과 필요한 회귀를 다시 수행한다. 마지막에 `STAGE_12_REVIEW.md`로 구현 설명·예상 면접 질문을 정리한다(아직 생성하지 않음).

기존 `DatabaseIntegrationTest`, Consumer/메시지 트랜잭션 통합 테스트, `RedisFdsWindowIntegrationTest`, `FdsIntegrationTest`/`FdsRecoveryIntegrationTest`, `NotificationIntegrationTest`/`SlackHttpIntegrationTest`와 단계 10/11 운영 인수 도구를 참고한다. 기존 도구를 확인 없이 그대로 재실행하거나 이미 검증한 모든 장애를 새 도구에 중복 구현하지 않는다.

MDC/구조화 로그·Prometheus/Grafana·상시 Kafka lag exporter·고객 인증·배포 TLS는 이번 준비 범위가 아니다. 개요의 장기 목표를 구현 완료로 바꾸지 않는다. Kafka lag는 격리 broker의 group/partition별 offset 진단값으로 필요 시 기록하고 API 지표와 구별한다.

## 5. 결과 기록 양식과 종료 기준

회차별로 다음 항목을 남긴다. 아직 측정값은 없다.

```text
scenario / run ID / status: NOT_RUN | PASS | FAIL | BLOCKED
commit + working-tree identification / environment / flags / fixture
start / fault start / restored / finished timestamps
submitted / accepted / HTTP errors / transport unknown / unique completed / unresolved
HTTP sample count + p50/p95/p99 / completion observation delay + polling interval
accepted rate / completion-drain rate / per-account and total balance checks
operations + backlog + metric deltas / final state + audit + DLT/offset evidence
query plan/cost (S7) / recovery action / cleanup scope / evidence file paths
limitations / reason for FAIL or BLOCKED / required follow-up
```

모든 필수 시나리오와 최신 전체 회귀의 결과가 있어야 12단계 인수를 판단한다. FAIL/미해결 정합성 오류/복원 실패를 숨기고 완료 처리하지 않는다. 환경 문제로 못 한 검증은 BLOCKED와 후속 조건을 기록하고 사용자와 범위를 재합의한다. 속도 수치만 낮은 경우에는 측정 조건·병목·한계를 보고하며, 증거 없이 최적화 성공이나 대기업 수준의 성능을 주장하지 않는다.

관련 계약: [API](API_SPEC.md), [보안](DEMO_SECURITY.md), [FDS 집계](FDS_AGGREGATION.md), [복구](FDS_RECOVERY.md), [진행 상태](PROGRESS.md).
