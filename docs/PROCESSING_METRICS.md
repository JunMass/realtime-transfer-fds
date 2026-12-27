# 최소 처리 지표 — 12-4

2026-10-02. 기존 Actuator/Micrometer를 사용해 호출 횟수·처리 시간·재시도 결정을 기록한다. DB 스키마/이체 트랜잭션/재시도 정책/ACK 순서는 변경하지 않는다. 새 모니터링 서버나 외부 전송을 추가하지 않는다.

## 지표와 정확한 의미

| 이름 | 종류 | 태그 | 측정 구간 |
| --- | --- | --- | --- |
| `fds.transfer.request` | Timer | outcome=ACCEPTED/ERROR | TransferRequestService 진입 → Kafka publish 반환 또는 예외 |
| `fds.transfer.consume` | Timer | outcome=COMPLETED_STATE/RECOVERY_RETURNED/ERROR | TransferRecordProcessor 진입 → 반환 또는 예외. 내부 재시도/대기/복구 포함 |
| `fds.processing` | Timer | source=EVENT/RECOVERY/MANUAL, outcome=SKIPPED/FINISH_RETURNED/INSUFFICIENT_HISTORY/ERROR | FDS 선점 시도 전 → 처리/상태 저장 반환 또는 예외 |
| `fds.transfer.retry` | Counter | 없음 | Consumer 내부 정책이 RETRY를 선택한 횟수. 대기/다음 시도 전에 증가 |

Timer는 COUNT와 TOTAL_TIME 등을 제공하므로 호출 건수를 별도 Counter로 중복 등록하지 않는다. duration은 System.nanoTime 기반이며 업무 시간 예산용 clock/DB 시각과 독립이다. 지표는 메모리 관측이며 프로세스 재시작·종료·기록 실패 시 소실될 수 있다. 감사 원장이나 DB의 고유 거래 건수로 사용하지 않는다.

### 요청 접수

- ACCEPTED는 publish가 정상 반환하고 접수 응답 객체를 만든 호출이다. 실제 이체 완료/클라이언트 응답 수신을 뜻하지 않는다.
- ERROR는 서비스 호출이 예외로 끝났다는 의미다. broker ACK/응답 유실 같은 경우 발행 실패를 확정하지 않는다.
- Controller 이전 인증/입력 검증에서 거절된 요청은 이 서비스 Timer에 포함되지 않는다. 따라서 전체 HTTP 요청 수나 브라우저 체감 지연이 아니다.

### Consumer

- COMPLETED_STATE는 Settlement 또는 완료 재확인에서 메시지 COMPLETED 상태를 반환한 호출이다. 이미 처리된 재전달도 포함하며 새 이체/고유 requestId 건수를 의미하지 않는다.
- RECOVERY_RETURNED는 복구 경로가 예외 없이 반환했다는 의미다. 기존 실패 재처리, 잘못된 메시지, 영구 실패/재시도 소진 등이 포함된다. 복구 내부의 완료 경합 처리도 있을 수 있으므로 이체 실패 확정 건수나 새 DLT 발행 건수로 읽지 않는다.
- ERROR는 처리 호출에서 예외가 전파된 관측이다. commit 결과 불명도 포함하므로 rollback 또는 잔액 미변경을 확정하지 않는다.
- Timer는 processor 바깥의 Kafka ACK/offset commit을 포함하지 않는다. 동기 AFTER_COMMIT 후속 FDS가 실행되면 그 지연이 Consumer 호출 시간에도 포함될 수 있으므로 순수 이체 DB 시간으로 설명하지 않는다.
- 내부 재시도는 최종 Consumer Timer를 여러 번 만들지 않는다. Kafka가 재전달해 processor를 다시 호출하면 호출당 새 표본을 기록한다. RETRY Counter는 다음 시도 전 interrupt가 발생해도 이미 증가할 수 있으므로 실제 재시도 실행 횟수와 구분한다.

비동기 FDS를 켜면 Consumer 시간에는 이벤트 전달과 대기열 포화 시의 대기가 포함된다. 작업자의 FDS Timer는 대기열에서 꺼낸 뒤부터 기록한다. 두 실행이 겹치므로 시간을 단순 합산하지 않는다. 정산 후 FDS 완료까지의 지연 및 미처리 건수를 별도로 확인한다.

### FDS

- source는 이벤트 처리/자동 복구/수동 복구 진입 경로다. 권한 검사·스케줄러 스캔 등 FdsProcessingService 밖의 시간은 포함하지 않는다.
- SKIPPED는 선점을 얻지 못한 호출이다. 중복뿐 아니라 처리 중/기한 초과/정책 제한 등 다양한 이유가 있으므로 중복 건수라고 부르지 않는다.
- FINISH_RETURNED는 상태 마무리 메서드가 정상 반환한 관측이다. 이력 충분/불충분 구분은 반환된 snapshot을 사용하며 성공 거래 수 또는 Alert 생성 건수가 아니다.
- INSUFFICIENT_HISTORY는 WARMING_UP 또는 INCOMPLETE로 finish가 정상 반환한 경우다. DATABASE_VERIFIED와 DATABASE_REBUILT는 FINISH_RETURNED로 센다. 예외가 없어도 탐지 성공으로 집계하지 않는다.
- ERROR에는 선점/Redis/finish/실패 기록 관련 예외가 포함되며 DB 최종 상태를 추정하지 않는다. 수동 메서드의 boolean 반환(실행 여부), 원본 예외와 suppressed 예외, 실패 기록 순서는 유지한다.

## 기록 실패와 데이터 보호

- request/Consumer/FDS의 측정 호출은 finally에서 한 번만 수행한다. 등록/기록의 일반 RuntimeException은 업무 결과를 바꾸지 않고 고정 경고를 프로세스당 한 번만 남긴다. 원문 예외·태그 값을 경고에 넣지 않는다. JVM 치명 오류/OOM까지 복구한다는 뜻은 아니다.
- 태그는 코드 enum으로 제한한다. requestId/transferId/계좌/금액/원문 예외/사용자 입력/토큰/URL은 태그가 아니다. 이 지표 전용 조합은 최대 18개다(요청 2 + Consumer 3 + FDS 12 + retry 1).
- 기본 등록은 첫 기록 때 이루어진다. 아직 호출하지 않은 이름/태그는 존재하지 않을 수 있으며 이를 0건 또는 고장으로 단정하지 않는다. 공개 metrics 목록을 제공하지 않는다.
- MeterRegistry를 주입하는 Spring 생성자/Bean 경로에서 측정한다. 이전 직접 생성 테스트 호환용 생성자는 noop 측정을 사용한다. 운영 Spring 경로가 noop 생성자를 선택하지 않도록 요청/Consumer 주입 생성자를 명시했다.

## 조회 권한과 예시

exposure에 metrics를 추가했지만 Security allowlist는 **다음 네 GET 경로만** READER/OPERATOR에게 허용한다.

- `/actuator/metrics/fds.transfer.request`
- `/actuator/metrics/fds.transfer.consume`
- `/actuator/metrics/fds.processing`
- `/actuator/metrics/fds.transfer.retry`

익명은 401, 위 경로의 다른 메서드는 인증 후 403이다. `/actuator/metrics` 목록, 다른 JVM/시스템 지표와 `/actuator/prometheus`는 계속 차단한다. 지표가 아직 등록되지 않았거나 tag 필터와 일치하는 표본이 없으면 허용된 경로에서도 Actuator의 404가 나올 수 있다. 다른 health/info 권한은 유지한다.

서버가 새 코드로 재기동되고 요청 지표가 생긴 뒤 기존 토큰이 있는 PowerShell에서 조회한다. 이 명령 자체는 이체 요청/DB 쓰기/Slack 발송을 하지 않는다.

```powershell
Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/metrics/fds.transfer.request?tag=outcome:ACCEPTED' `
    -Headers @{ Authorization = "Bearer $($readerCredential.Token)" } |
    ConvertTo-Json -Depth 6
```

표시된 baseUnit을 확인한다. COUNT와 TOTAL_TIME으로 해당 표본의 평균은 구할 수 있지만 기본 설정에서 p95/p99를 측정했다고 주장하지 않는다. 서로 겹치는 Consumer/FDS 시간을 합산해 종단 지연으로 사용하지 않는다.

## 검증과 다음 범위

빠른 테스트는 SimpleMeterRegistry와 서비스 대역으로 호출당 집계, 재전달/재시도, 복구 반환/오류, FDS 건너뜀/이력 부족/마무리 반환/오류, registry 기록 실패의 업무 예외 보존을 확인한다. 보안은 대역 endpoint의 실제 필터 체인으로 네 경로/두 역할/메서드/다른 metrics 거절을 확인한다. 실제 DB/Kafka/Redis/관리 HTTP endpoint·commit 이벤트 순서·부하 성능의 증명은 아니며 12단계 종료 인수에 남긴다.

12-4 자체에는 DB 적체/Kafka lag/지연 히스토그램·외부 대시보드를 추가하지 않았다. 이후 12-5에서 [PENDING](PENDING_BACKLOG.md)을 추가했고 12단계 종료에 실제 metric HTTP와 별도 클라이언트 부하 측정을 확인했다. p95/p99는 기본 Timer가 아니라 부하 도구의 HTTP 표본에서 계산한 값이다. 결과와 측정 한계는 [인수 기록](STAGE_12_ACCEPTANCE.md)을 따른다.

근거: Timer의 호출 수·시간 기록은 [Micrometer Timers](https://docs.micrometer.io/micrometer/reference/concepts/timers.html), Actuator 지표 조회는 [Spring Boot 3.5 Metrics](https://docs.spring.io/spring-boot/3.5/reference/actuator/metrics.html)를 따른다. 프레임워크 기능과 이번 프로젝트에서 실제 측정한 범위를 구분한다.
