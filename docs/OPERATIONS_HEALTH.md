# 운영 상태와 readiness — 12-3

2026-10-01. 현재 설정에서 요청 처리 준비 여부와 후속 작업 상태를 구분한다. health 조회는 이체·복구·알림 발송을 수행하지 않는다. 이 문서는 구현 계약이며 실제 장애/네트워크 인수나 처리 성능 보장은 아니다.

## HTTP 계약

| 경로 | 권한 | 의미 |
| --- | --- | --- |
| GET `/actuator/health` | 익명 | 등록된 health indicator의 종합 상태. liveness와 같은 뜻이 아님 |
| GET `/actuator/health/liveness` | 익명 | Boot `livenessState`만 포함. DB/Kafka/Slack 장애로 자동 실패시키지 않음 |
| GET `/actuator/health/readiness` | READER/OPERATOR | `readinessState`, `db`, `transferConsumer`의 종합 상태 |
| GET `/actuator/info` | READER/OPERATOR | 아래 `operations` 진단 정보 |

health 응답은 구성요소/상세를 숨긴다(`show-details=never`, `show-components=never`). readiness의 UP은 200, DOWN/OUT_OF_SERVICE는 Boot 기본 매핑에 따라 503이다. 인증 오류는 먼저 401/403으로 처리된다. 기존 allowlist 밖의 Actuator 경로/메서드는 계속 거절한다. 관리 endpoint를 추가 공개하지 않았다.

**readiness 실패는 상태 신호이지 API/Consumer 자동 차단 기능이 아니다.** 로컬 실행에는 readiness에 따라 트래픽을 차단하는 프록시가 없다. 이후 배포에서 연결해야 하며 이 단계에서 Kubernetes/로드밸런서를 만들지 않는다. 특히 API 직접 호출은 readiness 503만으로 거절되지 않는다.

## readiness 구성

- Boot의 시작/종료 준비 상태를 유지한다.
- DB는 기존 DataSource HealthIndicator를 사용한다. DB 조회/저장이 필요한 API에 필수 의존성으로 포함하며 공유 DB 장애에는 모든 인스턴스가 unready가 될 수 있다.
- Consumer의 설정이 false면 `DISABLED`로 표시하고 health에는 UP으로 중립 처리한다. 이는 **접수 전용 구성**이 정상이라는 의미이며 이체 실행 가능/전체 파이프라인 준비를 보장하지 않는다.
- Consumer가 활성화됐는데 registry/container가 없으면 `MISSING`, 정지면 `STOPPED`, 일시정지 요청/완료면 `PAUSED`, 관측 실패면 `UNKNOWN`이며 DOWN이다. 부모가 살아 있어도 자식 컨테이너가 없거나 하나라도 정지/일시정지면 DOWN이다. 정상 관측은 `RUNNING`/UP이다. 관측 코드가 start/stop/resume을 호출하지 않는다.
- `RUNNING`은 로컬 컨테이너 생명주기 관측뿐이다. broker 연결, 파티션 할당, poll 진행, lag, 메시지 처리 성공은 확인하지 않는다. 실제 Kafka 장애 판별·지연/적체 관측은 후속 작업이다.
- FDS/Slack 후속 장애는 이 readiness 그룹에 포함하지 않는다. 별도로 운영자에게 드러내되 이미 commit된 이체를 rollback하거나 Slack 장애 때문에 이체 API를 정지하지 않는다. root health에는 Redis 등 다른 기본 indicator도 있으므로 readiness와 결과가 다를 수 있다.

## 인증된 `/actuator/info`의 operations

기본 비활성화 구성의 예시:

```json
{
  "operations": {
    "transferConsumer": { "state": "DISABLED" },
    "fds": {
      "aggregationEnabled": false,
      "recoveryEnabled": false,
      "recoveryState": "DISABLED"
    },
    "notification": {
      "enabled": false,
      "dispatchEnabled": false,
      "workerState": "DISABLED",
      "destinationState": "NOT_CHECKED"
    }
  }
}
```

### 정산 리스너

- `state`는 readiness와 같은 컨테이너 상태다. Consumer가 꺼져 있으면 `{"state": "DISABLED"}`만 나온다.
- 켜져 있으면 `restart`도 나온다. 알 수 없는 오류로 멈춘 리스너가 스스로 다시 켜질지, 운영자가 봐야 하는지를 알려 준다([결정](DECISIONS.md#알-수-없는-오류로-멈춘-정산-리스너를-몇-번만-자동으로-다시-켠다--2026-12-19)).

```json
"transferConsumer": {
  "state": "STOPPED",
  "restart": { "status": "SCHEDULED", "used": 1, "limit": 3, "nextAt": "2026-12-19T12:55:56.150166960Z" }
}
```

| status | 뜻 |
| --- | --- |
| `IDLE` | 기다리는 재시작이 없다. 정상 동작 중이거나, 멈춘 적이 없거나, 이미 다시 켜졌다 |
| `SCHEDULED` | 정지 뒤 재시작이 `nextAt`(UTC)을 기다린다. 이때만 `nextAt`이 나온다 |
| `EXHAUSTED` | 재시작을 다 썼다. 원인을 확인한 뒤 앱을 재시작한다 |
| `DISABLED` | `restart-delays`가 비어 있어 자동 재시작이 꺼져 있다. 멈추면 운영자가 다시 켠다 |
| `UNKNOWN` | 상태를 읽지 못했다 |

- `used`는 아직 해소하지 못한 중단에 쓴 재시작 횟수이고 `limit`은 설정한 간격 수다. 레코드 처리 중 멈추면 해당 토픽·파티션의 실패 offset 이상에서 ACK가 돌아와야 한다. 여러 파티션이 막히면 모두 진행한 뒤 초기화한다. 재시작 대기 중이거나 중단 전 실행에서 시작한 작업의 ACK는 예약과 재시작 횟수를 바꾸지 않는다. 레코드 정보가 없는 중단은 대기가 끝난 후 새로 처리한 레코드의 ACK에서 초기화한다. 재시작 예산은 프로세스 내부에서 관리하며 토픽을 교체할 때는 앱도 재시작한다.
- 횟수는 프로세스 메모리에만 있어서 앱을 재시작하면 초기화된다. 재시작이 기다리는 동안에도 리스너는 멈춰 있으므로 readiness는 DOWN이다.

### FDS

- aggregation/recovery가 둘 다 true일 때만 복구 스케줄러를 관측한다. false는 DISABLED, 필요한 Bean이 없으면 MISSING, 관측 예외는 UNKNOWN이다. 각 설정값을 함께 표시해 복구만 끈 경우와 FDS 전체를 끈 경우를 구분한다.
- 실제 스캔 관측 상태는 NEVER_RUN / RUNNING / COMPLETED / FAILED / INTERRUPTED다. 최근 시작·종료·예외 없이 한 바퀴 마친 시각을 UTC로 제공한다. 아직 해당 기록이 없으면 null이다.
- COMPLETED는 후보 스캔/호출이 예외 없이 끝났다는 뜻이다. 후보가 0건이어도 COMPLETED이며 모든 거래의 FDS 성공, 재시도 대기 없음, Redis 정상이라는 뜻이 아니다. 개별 recover 내부에서 처리된 업무 실패도 여기에서 성공 건수로 추정하지 않는다.
- 조회 실패/개별 호출 예외는 FAILED로 관측하지만 기존처럼 다음 스캔을 계속 시도한다. 한 건 실패가 나머지 후보 처리를 막지 않는다. interrupt 플래그와 기존 배치 상한·트랜잭션 경계는 보존한다.
- 불변 snapshot 하나를 volatile로 게시한다. 프로세스 재시작 시 초기화되며 DB 이력·지연 임계값·고착 판정·전체 FDS 상태 집계가 아니다. 최근 시각이 오래됐다고 자동 복구/재시작하지 않는다.

### 알림

- 자동 발송이 꺼져 있으면 workerState=DISABLED, 켜져 있는데 Bean이 없으면 MISSING이다. `isHalted()`가 true이면 HALTED, false이면 NOT_HALTED다. NOT_HALTED는 살아 있는 스케줄링/전송 성공의 증명이 아니다. 관측 예외는 UNKNOWN이다.
- notification 자체가 꺼져 있으면 목적지 DB 조회 없이 NOT_CHECKED다. 켜져 있으면 `notification_destination`의 SLACK 한 행을 읽어 STOPPED / COOLDOWN / OPEN으로 표시한다. workerState와 별도로 표시해 재시작으로 사라진 메모리 정지와 DB에 남은 중단을 구분한다.
- 목적지 행 누락은 MISSING, 조회 실패/알 수 없는 결과는 UNKNOWN이다. 행 생성·FOR UPDATE·만료 복구·전송은 하지 않는다. 쿨다운은 DB 시각으로 판단하며 중단이 대기보다 우선한다. 사유 원문/예외/URL/계좌/거래 데이터는 반환하지 않는다.
- OPEN은 **목적지 중단/시간 대기 조건만 해제됨**을 뜻한다. 미해결 PROCESSING, 후보 부족, 시도 횟수 등 다른 발송 제한은 검사하지 않으므로 즉시 발송 가능/Slack 정상으로 설명하지 않는다.
- 목적지 조회 전용 JdbcTemplate의 SQL timeout은 2초이고 공용 template은 수정하지 않는다. connection 획득은 기존 Hikari timeout(기본 5초)을 따르므로 전체 HTTP 2초 deadline 보장은 아니다. 매 info 요청에 최대 한 행을 조회하고 전체 Alert count/무제한 스캔은 하지 않는다.

## 빠른 확인 및 검증 범위

기존 토큰을 보유한 PowerShell에서 다음과 같이 조회한다. 서버가 새 코드로 재기동된 뒤에 적용되며 에이전트는 실행 중인 서버를 중단/재기동하지 않았다.

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/info' `
    -Headers @{ Authorization = "Bearer $($readerCredential.Token)" } |
    ConvertTo-Json -Depth 6
```

새 PC/터미널은 [데모 토큰 준비](DEMO_SECURITY.md)를 먼저 따른다. 토큰/헤더를 채팅·로그에 공유하지 않는다. 일부러 운영 Consumer/DB를 멈추는 실험은 이번 소단계에 하지 않는다.

소단계의 대역 상태/설정 검증 뒤 12단계 종료에 실제 관리 HTTP·DB 응답 정지/복원·SQL timeout을 확인했다. 정확한 검증 범위와 Kafka 연결/readiness의 한계는 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따른다. 12-4에서 [호출 결과·시간 지표](PROCESSING_METRICS.md), 12-5에서 [PENDING 관측](PENDING_BACKLOG.md)을 추가했다. 후자는 별도 `backlog`이며 처리 비활성화 중에도 제한된 적체 조회를 수행하므로 목적지 조회 생략이 info 전체의 DB 접근 생략을 뜻하지 않는다. 전체 build/통합 테스트는 소단계가 아닌 단계 종료에 수행했다. Prometheus/Grafana는 설치하지 않았다.

근거: Boot health 그룹으로 준비 상태와 선택한 의존성을 결합하고, 외부 의존성을 liveness에서 제외하며, InfoContributor로 진단 정보를 제공한다. [Spring Boot 3.5 Actuator 공식 문서](https://docs.spring.io/spring-boot/3.5/reference/actuator/endpoints.html). 이 프로젝트의 실제 관측 범위와 제외 조건은 위 계약이 우선한다.
