# 최초 처리 대기 관측 — 12-5

2026-10-02. 인증된 `GET /actuator/info`의 `backlog`로 FDS·알림 PENDING 요약을 제공한다. 기존 READER/OPERATOR 권한을 사용하며 새 endpoint나 공개 health 정보는 추가하지 않는다. 관측은 SELECT만 수행하며 선점·복구·재시도·Slack 발송을 하지 않는다.

## 집계 범위

| 항목 | 대상 | 가장 오래된 대기 시간의 시작 |
| --- | --- | --- |
| `snapshot.fds` | `account_transfer.status=COMPLETED AND fds_status=PENDING` | `completed_at` |
| `snapshot.notification` | `fraud_alert.notification_status=PENDING` | `created_at` |

FAILED 재시도·PROCESSING 임대 만료·Kafka lag·전체 이체 종단 지연은 포함하지 않는다. grace/시도 횟수/수동 사용 여부 등 실행 후보 필터도 적용하지 않는다. 따라서 **PENDING 건수는 즉시 처리 가능한 후보 건수가 아니다.** FDS 최초 선점 뒤 다시 PENDING이 된 데이터가 있다면 역시 현재 상태 기준으로 포함한다.

`processingConfiguration`은 `fdsAggregationEnabled`, `fdsRecoveryEnabled`, `notificationEnabled`, `notificationDispatchEnabled` 설정을 각각 제공한다. 비활성화 상태에서도 적체는 조회한다. 설정 true가 작업자 정상 실행/즉시 처리 가능을 뜻하지는 않으며, 작업자·목적지 진단은 기존 `operations`를 함께 확인한다. 12-3의 비활성 목적지 조회 생략과 달리 **전체 info는 이 PENDING 관측 때문에 DB에 접근할 수 있다.**

## 응답 읽기

각 측정에 다음 필드를 제공한다.

- `status`: 성공은 `AVAILABLE`, DB 없음/접속·SQL 오류/시간 초과 등 관측 실패는 `UNKNOWN`이다. 업무 정상/장애 판정이 아니다.
- `count`: 최대 1,000. 시간순으로 최대 1,001행을 골라 집계하여 정확히 1,000건과 초과를 구분한다.
- `countIsLowerBound`: true라면 **최소 1,000건**으로 읽는다. false라면 해당 SELECT 시점의 정확한 대상 건수다. 전체 테이블의 정확한 큰 count를 따로 구하지 않는다.
- `oldestPendingAgeSeconds`: 해당 관측 시점에서 가장 오래된 대상의 대기 초(소수 버림). DB `statement_timestamp()`를 사용하고 미래 시각의 음수 결과는 0으로 제한한다. 대기 행이 없으면 null이다. 예외적인 완료 시각 누락 행도 건수에는 포함하되, 유효 시각이 전혀 없으면 대기 시간은 null이다.
- `observedAt`: 성공한 SELECT의 DB 시각(UTC). 두 대상은 독립 SELECT이므로 같은 트랜잭션 스냅샷이 아니다.

UNKNOWN이면 count·하한 여부·대기 시간·observedAt이 모두 null이다. 실패를 빈 적체로 표현하거나 이전 성공 값을 새 결과인 것처럼 재사용하지 않는다. 한쪽 조회 실패가 다른 쪽 성공을 가리지 않는다. DB 연결 문자열/SQL 오류 원문/계좌·거래 ID/Slack URL은 응답에 넣지 않는다.

`snapshot.attemptedAt`은 두 조회를 시작한 JVM UTC 시각이다. `countCap=1000`, `cacheTtlSeconds=10`도 제공한다. 예를 들어 `status=AVAILABLE, count=0, countIsLowerBound=false, oldestPendingAgeSeconds=null`은 정상 조회된 빈 적체다. UNKNOWN/null과 구별한다. 실패해도 info HTTP 자체를 503으로 바꾸거나 readiness/liveness를 변경하지 않는다.

## 비용과 캐시

- 최초 info 요청에서 조회하고 완료 후 10초 동안 성공/실패 snapshot 모두 재사용한다. JVM별 캐시이며 재시작 시 사라진다. 서버 기동·non-web CLI Bean 생성만으로 조회하거나 새 스케줄러를 시작하지 않는다.
- TTL은 단조 증가 clock으로 계산한다. 같은 JVM의 동시 조회는 하나의 갱신을 공유한다. 갱신 중 요청은 기다릴 수 있다. 캐시된 대기 시간은 관측 당시 값으로 고정되므로 `observedAt`과 함께 읽는다. 실시간 증가 카운터가 아니다.
- 대상별 전용 JdbcTemplate에 SQL timeout 2초를 설정한다. 공용 template은 바꾸지 않는다. connection 획득(기본 Hikari 5초), 두 순차 조회, 기존 operations 목적지 조회, 캐시 갱신 대기는 별도이므로 **HTTP 전체 2초 deadline이 아니다.**
- LIMIT는 집계에 넘기는 행 수를 제한하지만 조건 검색/정렬을 포함한 DB 작업량을 보장하지 않는다. 12단계 종료에 배경 10만 건 + PENDING 1,001건의 실행 계획/비용을 확인했다. 해당 조건에서는 기존 인덱스를 사용해 새 migration은 추가하지 않았다. 더 큰 적체/다른 선택도까지의 보장은 아니며 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따른다. 2026-12-19 V8부터 FDS 조회는 FDS 작업이 남은 행만 담은 부분 인덱스 `idx_account_transfer_fds_unfinished`를 쓴다([결정](DECISIONS.md#fds-이력-대조와-복구-조회의-인덱스를-쿼리-모양에-맞춘다--2026-12-19)).
- 전체 count 재조회·개별 원장 데이터 반환·Prometheus/Grafana 설치·자동 장애 판정은 추가하지 않는다.

## 직접 확인과 검증 한계

새 코드로 서버를 재시작한 뒤 기존 조회자 토큰으로 확인할 수 있다. 이번 구현 작업에서 실제 서버를 재시작하거나 HTTP 호출하지 않았다.

```powershell
$info = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/info' `
    -Headers @{ Authorization = "Bearer $($readerCredential.Token)" }
$info.backlog | ConvertTo-Json -Depth 6
```

토큰 준비는 [데모 보안](DEMO_SECURITY.md), worker 진단은 [운영 상태](OPERATIONS_HEALTH.md), 호출 시간은 [처리 지표](PROCESSING_METRICS.md)를 따른다. 비밀값이나 Authorization 헤더를 공유하지 않는다.

소단계에서는 빠른 테스트만 수행했다. 이후 실제 PostgreSQL 경계·timeout/회복·실행 계획과 info HTTP·DB 응답 정지/복원을 확인했다. Actuator가 UNKNOWN의 null을 생략하던 문제는 `Measurement @JsonInclude(ALWAYS)`로 보완하고 실제 HTTP까지 재검증했다. 성공/실패 모두 같은 필드를 유지한다. 검증 근거와 한계는 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따르며 SQL 문자열 검사만을 실제 실행 성공으로 취급하지 않는다.
