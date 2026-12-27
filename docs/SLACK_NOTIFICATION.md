# Slack 알림 정책 — 11-1

2026-10-01. **11단계 완료**. DB·loopback HTTP·운영 CLI·전체 빌드·복습에 이어 사용자가 합성 Alert 한 건의 실제 Slack 수신과 DB SENT/시도 1회를 확인했다. [인수 기록](STAGE_11_ACCEPTANCE.md)에 726개 전체 테스트와 실발송 범위/한계를, [복구 운영 안내](NOTIFICATION_OPERATIONS.md)에 명령을 기록했다. 이하 이전 소단계의 검증 예정 표현은 당시 이력이며 최신 근거는 인수 기록을 따른다.

## 1. 대상과 메시지

2026-09-29: SlackMessageFormatter는 아래 필드와 허용된 규칙/이력 상태만 출력한다. SlackWebhookClient는 이 문자열을 JSON으로 직렬화하고 한 번의 전송 결과를 반환한다. 워커/DB 호출부는 연결했으며 실제 DB/Slack 채널 확인은 후속이다.

- commit된 FraudAlert 한 건당 논리 알림 하나. 같은 거래의 여러 규칙은 각각 알린다. 기존 `(transfer_id, rule_code)` UNIQUE는 Alert 중복만 막으며 외부 메시지 중복을 막지 않는다.
- FDS가 이력 부족으로 FAILED여도 이미 저장된 MATCHED Alert는 대상이다. 문구는 사기 확정이 아닌 규칙 탐지이며, 이력 상태를 저장된 evidence에서 표시한다(AVAILABLE, `DATABASE_VERIFIED (DB 대조 확인)`, `DATABASE_REBUILT (DB 집계 보완)`, `INCOMPLETE (이력 확인 불가)`, `WARMING_UP (이력 부족)`, 그 밖에는 UNKNOWN).
- 메시지는 alertId, transferId, 규칙 코드, 위험 점수, Alert 생성 시각과 이력 상태만 포함한다. 점수를 사기 확률로 표현하지 않는다. 계좌번호·잔액·전체 evidence·예외 원문·Webhook URL은 보내지 않는다.
- 저장된 Alert를 정본으로 고정 형식을 만든다. 임의 문자열/사용자 입력의 Slack 멘션·링크 삽입을 허용하지 않는다. 재전송에도 같은 alertId를 표시하지만 수신 측 멱등 키라는 뜻은 아니다.
- 단일 테스트 채널/Incoming Webhook부터 지원한다. 다중 채널 라우팅·메시지 수정/삭제·외부 알림 전용 Kafka는 이번 범위에서 제외한다.

## 2. 실행과 저장 경계

Alert commit → DB 후보 조회 → 짧은 트랜잭션에서 선점/횟수/기한 저장 → 트랜잭션 밖 HTTP → 새 트랜잭션에서 결과 저장.

- 메모리 이벤트만으로 전송하지 않는다. DB의 영속 알림 상태를 주기적으로 조회하여 재시작 뒤 미완료 작업을 찾는다. 기존 FraudAlert 행을 작업의 정본으로 사용하고 별도의 범용 Outbox 프레임워크는 추가하지 않는다.
- 이체/FDS/Alert 저장 경로에서는 Slack을 호출하지 않는다. Slack 실패 때문에 이체·Alert·FDS 결과를 rollback하거나 FDS를 재평가하지 않는다.
- 11-2 V6에서 PROCESSING과 시도 횟수·시작/기한·다음 시도·안전한 오류 코드·전송 확인 시각·수동 사용 표식을 추가했다. 기존 V1~V5와 Alert 상태/evidence를 수정하지 않는다. 기존 SENT의 확인 시각을 추측하지 않아 null로 보존한다.
- 행 잠금과 최신 조건 재검사로 선점하고 시작 시 횟수를 증가시킨다. 결과 쓰기는 같은 시도 번호와 유효 기한을 검사한다. 만료한 작업의 늦은 쓰기는 거절하지만 이미 실행 중인 HTTP를 취소하거나 Slack 중복을 막지는 못한다.
- 선점 commit 결과가 불명이면 그 호출에서 HTTP를 실행하지 않는다. 결과 저장 commit이 불명이면 새 조회로 확인하되 SENT를 되돌리거나 실패를 추측하지 않는다. 확인 불가 시 저장된 상태와 기한을 복구 기준으로 남긴다.

### 현재 실행 범위 (11-5 반영)

- 자동 전송은 `app.notification.enabled=true`와 `app.notification.dispatch.enabled=true`가 모두 필요하다. 두 값 모두 기본 false다. 클라이언트만 활성화하면 스케줄러는 만들어지지 않는다.
- 목적지 → Alert 잠금 순서를 고정한다. 선점/결과는 각각 별도 트랜잭션이며 HTTP는 그 밖에서 실행한다. 결과 기록 오류는 새 읽기 트랜잭션으로 상태를 확인한 뒤에도 스케줄러를 정지시킨다. 임의 상태 변경/재전송은 하지 않는다.
- 미해결 PROCESSING이 하나라도 있으면 새 선점을 차단한다. 스캔은 만료 행을 FAILED로 정리하지만 미기록 Retry-After 가능성 때문에 목적지를 중단한다. 만료 시 남은 예산의 재시도 시각은 예약하되 발송은 운영자의 명시적 재개 이후에만 가능하다.
- 목적지 최소 간격을 선점 시점과 응답 이후 모두 연장한다. batch는 후보 수 상한이지 한 스캔에 그만큼 발송한다는 뜻이 아니다. 기본 5초 스캔/1초 간격에서는 뒤따르는 후보가 cooldown으로 건너뛰어질 수 있다.
- 단위 검증 132개 통과는 실제 SQL 잠금·commit·V6 적용·Slack 연결 성공의 증거가 아니다. 11-6 전까지 자동 발송을 켜지 않는다.

## 3. 상태와 초기 실행 한도

| 상태 | 의미와 후속 행동 |
| --- | --- |
| PENDING | 아직 선점하지 않은 전송 대상 |
| PROCESSING | 기한을 가진 시도가 진행 중. 기한 전 다른 시도 금지 |
| SENT | 성공 응답을 확인하고 DB에 기록함. 사람의 열람이나 exactly-once 보장은 아님 |
| FAILED | 실패 또는 결과 불명. 안전한 원인·다음 시도 시각·횟수로 재시도 가능 여부 구분 |

초기값은 학습용 한도이며 부하 측정 결과가 아니다.

- 기본 비활성화. 단일 활성 알림 작업자, 순차 전송. 복수 활성 인스턴스의 전역 rate limit은 이번 지원 범위가 아니다.
- 스캔 fixed delay 5초, 회당 최대 10건. 미리 전체 배치를 선점하지 않고 전송 직전에 한 건씩 선점한다.
- 최초 포함 자동 최대 3회, 실패 후 기본 30초/120초 지연. 앱 재시작으로 횟수를 초기화하지 않는다.
- 선점 기한 30초, 연결 timeout 2초, HTTP 요청 timeout 5초. DB 접근도 유한 timeout을 사용한다. 이는 전체 시스템의 강제 실시간 SLA가 아니다.
- 같은 목적지 전송 시작 간격은 최소 1초, 병렬/버스트 전송하지 않는다. 429가 오면 해당 항목뿐 아니라 목적지 전체를 일시 중지하고 전송 재개 시각을 DB에 보존한다. 재시작해도 남은 대기를 지킨다.
- 만료 PROCESSING은 결과 불명으로 처리한다. 남은 자동 예산이 있으면 재시도 시각을 예약하고, 소진했으면 FAILED로 마감한다. 무한 PROCESSING을 남기지 않는다.
- 재시도 시각 없는 기존 FAILED를 자동 일시 장애로 추정하지 않는다. 기존 SENT를 보존한다. 기존 PENDING도 명시적 활성화 시 대상이므로 활성화 전 적체량·대상·채널을 확인해야 한다. 과거 알림을 조용히 삭제하거나 임의 SENT 처리하지 않는다.

## 4. 응답과 오류 정책

| 관측 | 정책 |
| --- | --- |
| HTTP 200 + 본문 `ok` | 성공 확인 후 SENT 기록 |
| 429 + 유효한 Retry-After | 해당 초수보다 이르지 않게 재시도/목적지 재개. 기본 backoff와 비교해 늦은 쪽 적용 |
| 429의 Retry-After 누락/잘못된 값 | 임의 즉시 재전송 금지. 목적지 전송을 중단하고 운영 확인 |
| 5xx·연결 장애·timeout | 제한 재시도. 응답을 못 받았다고 Slack 미수신으로 확정하지 않음 |
| 그 밖의 4xx·redirect·예상 밖 성공 응답 | 자동 재시도하지 않고 안전한 분류 코드로 기록. redirect는 따라가지 않음 |
| 인증/채널/정책 설정 거절 | 해당 항목 실패와 함께 목적지 작업 중단, 설정 수정 후 명시적 재개 |

Retry-After를 overflow 없이 검증하고 DB에 표현할 수 없는 값이면 중단한다. 최대값으로 잘라 원래 지시보다 일찍 보내지 않는다. 영구 입력 오류를 동일 payload로 반복하지 않는다. 원문 응답/URL/예외 메시지는 로그·DB에 남기지 않고 알려진 코드만 사용한다. 목적지 제어의 V6 테이블은 아래와 같으며 HTTP 결과의 영속 서비스 연결을 구현했다.

### 11-2 저장 구조와 전이 범위

- `fraud_alert`: `notification_attempt_count`, `notification_started_at`, `notification_lease_until`, `notification_next_retry_at`, `notification_failure_code`, `notification_sent_at`, `notification_manual_used`. CHECK로 기한 쌍·횟수·PROCESSING metadata·재시도 가능 코드/상태·수동 후 재시도 금지를 제한한다. 기존 행은 상태 보존/횟수 0/새 nullable 열 null/수동 false다.
- `notification_destination`: 단일 `SLACK` 키, `stopped`, `stop_reason`, `next_allowed_at`. URL은 없다. 재개 시각은 뒤로만 미루고 중단을 해제해도 기존 cooldown은 유지한다. V6가 초기 한 행을 만들지만 전송 기능을 켜지는 않는다.
- FraudAlert 전이는 자동/수동 claim·현재 시도 결과·만료 마감을 제공한다. 만료 시 먼저 OUTCOME_UNKNOWN/FAILED와 가능한 다음 시각을 기록하고 같은 호출에서 재선점하지 않는다. 수동 사용 뒤에는 자동/수동 기회를 재부여하지 않는다.
- 서비스는 DB 행 잠금·DB 시각·목적지 확인 아래 선점/결과 전이를 호출한다. Repository/스케줄러/운영 resume을 구현했지만 현재 단위 테스트는 대역 기반이며 실제 DB 잠금·재시작 영속성을 입증하지 않는다.
- `app.notification`은 기본 false, 초기값은 위 정책과 같다. 양수 밀리초~1일, 배치 1~1000, 횟수 1~10/지연 목록 길이, 최소 전송 간격 1초, 요청 timeout≥연결 timeout 및 lease>두 timeout 합을 검증한다. HTTP 구현/URL 필수 검증은 11-3에서 연결한다.
- V6 배포 전 구버전 Alert 작성자를 종료한다. 이전 Entity가 PROCESSING을 해석하지 못하므로 혼합 버전 알림 처리는 지원하지 않는다. 실제 데이터 적용/보존·CHECK·매핑 검증은 11-6에 남는다.

**선택한 절충:** 응답 유실·만료 후에는 제한적으로 다시 보내므로 중복 가능성을 받아들인다. 반대로 제한 횟수 소진 후에는 자동 전달을 포기하고 운영 확인 대상으로 남긴다. 무조건 전달 보장도 exactly-once도 아니다. Slack 전송 성공과 DB SENT 저장 사이에는 원자적 commit이 없다.

### 11-3 클라이언트 구현과 분류

- 알림 false일 때 비밀값 없이 시작하고 클라이언트를 만들지 않는다. true이면 `SLACK_WEBHOOK_URL`을 읽어 정확한 HTTPS Slack 호스트·services 세 경로 조각을 검증한다. 값 자체나 URI 파싱 원인은 오류에 싣지 않는다. 설정은 비밀값을 노출하는 record/자동 toString으로 보관하지 않는다.
- HTTP redirect를 따르지 않는다. JSON은 Jackson으로 직렬화하고 `mrkdwn=false`, 링크/미디어 펼치기 false를 지정한다. 메시지는 Formatter 출력이어야 하며 null/공백/4000자 초과를 거부한다.
- 응답 본문은 최대 4096바이트이며 초과 시 수신 취소·UNEXPECTED_RESPONSE/목적지 중단 결과를 반환한다. 요청 timeout 외에 비동기 응답 전체 완료 대기도 같은 설정 시간으로 제한한다. JDK 내부 HTTP debug 로그를 활성화하거나 HttpRequest/URI를 출력하지 않는다.
- 성공은 200과 공백 제거 후 정확한 `ok`다. 429는 단일 Retry-After 헤더의 음이 아닌 정수 초만 허용한다. 누락·중복·부호·소수·overflow·재개 시각이 9999년을 넘는 값은 INVALID_RETRY_AFTER/중단이다. 이 상한은 프로젝트 지원 날짜 범위이며 Slack 규정이 아니다. 값을 잘라 조기 전송하지 않는다.
- 5xx는 REMOTE_SERVER_ERROR다. 4xx 중 알려진 목적지/권한 거절 또는 401/403/404/410은 DESTINATION_REJECTED/중단, 알려진 입력 오류 또는 400/413/422는 INVALID_REQUEST/재시도 없음이다. 그 밖의 응답과 redirect·예상 밖 성공은 UNEXPECTED_RESPONSE/중단으로 보수적으로 처리한다. 공식 고정 오류 문자열만 비교하고 원문을 반환하지 않는다.
- 연결 거절/연결 timeout은 TRANSPORT_UNAVAILABLE, 나머지 비동기 전송 오류/전체 대기 timeout은 OUTCOME_UNKNOWN이다. 전송된 뒤 실패했을 가능성을 배제하지 않는다. interrupt는 플래그를 유지한 안전한 예외로 작업 중단을 요청하며 자동 재시도를 직접 수행하지 않는다.
- 11-4 결과 트랜잭션이 `stopDestination`과 `retryAfter`를 목적지에 반영한다. Alert 횟수 소진/기한 만료에도 목적지 제한은 보존한다. 한 호출에서 애플리케이션 수준의 sendAsync는 한 번이며 네트워크 패킷/Slack 메시지 exactly-once 보장은 아니다.
- 단위 테스트는 HttpClient/응답 대역과 본문 Subscriber 직접 호출이다. 실제 TLS·redirect·서버 속도·가짜 서버·실제 Slack 연결 검증은 아직 하지 않았다.

## 5. 제한된 수동 복구

- 자동 예산 소진 또는 수정 가능한 원인으로 멈춘 FAILED만 운영 승인 후 대상이 된다. SENT·기한 내 PROCESSING은 재전송하지 않는다.
- 원인을 해결하고 중복 가능성을 명시적으로 확인한 뒤, Alert당 추가 한 번만 허용한다. 실패 여부/불명 결과에 따라 기회를 환불하거나 횟수를 초기화하지 않는다.
- 비공개 일회 운영 명령을 사용하고 일반 알림 작업자를 정지한 상태에서 실행한다. 목적지 cooldown도 우회하지 않는다. HTTP 재처리 API는 추가하지 않는다.
- 대상 ID 재확인, 운영자 라벨, 고정 사유, 시도와 결과 감사를 저장한다. 선점/사용 표식/시작 감사 및 결과/종료 감사는 각각 같은 DB 트랜잭션이다. 수동 시도 만료 후에는 다시 보내지 않고 결과 불명으로 마감한다.
- 호스트 접근 제한과 별도 비밀값 검증을 전제로 한다. 공유 비밀값과 자기 신고 라벨이 개인 인증/RBAC를 대신하지 않는다는 10단계 한계를 유지한다. 11-5에서 명령/검증 코드를 구현했고 실제 프로세스 인수는 11-6에 수행한다. [운영 안내](NOTIFICATION_OPERATIONS.md)를 따른다.

## 6. 비밀값과 활성화

Webhook은 환경변수로만 주입하고 채팅·Git·DB·로그에 저장하지 않는다. 활성화할 때만 설정을 필수 검증한다. 일반 Slack HTTPS 호스트와 정해진 Webhook 경로만 허용하고 redirect/사용자 임의 목적지는 거부한다. 테스트의 loopback 가짜 서버는 테스트 전용 주입으로 분리하고 운영 URL 검증을 느슨하게 만들지 않는다.

실제 Slack 연결은 2026-10-01 사용자 테스트 채널과 격리 DB의 합성 Alert 한 건으로 확인했다. 일반 자동 테스트는 계속 전송 대역/loopback 서버만 사용한다. 실제 발송은 별도 승인 후 수행하며, 활성화 전 기존 PENDING 적체량을 확인하고 단일 작업자·승인된 합성 데이터로 범위를 제한한다.

## 7. 소단계와 완료 증거

1. 11-1: 이 정책 문서 — 완료. 코드/DB/실제 연결 검증은 아님.
2. 11-2: 알림/목적지 상태·migration·Entity 전이·설정 — 구현 완료, 실제 DB 검증은 단계 종료에 수행.
3. 11-3: 고정 메시지와 HTTP 클라이언트, 응답/오류 분류·비밀값 보호 — 구현/단위 검증 완료. 실제 네트워크 검증은 11-6.
4. 11-4: DB 선점·순차 전송·결과 기록·목적지 cooldown 연결 — 구현/단위 검증 완료.
5. 11-5: 만료/재시작 복구·소진 처리·제한된 수동 실행과 운영 안내 — 구현/빠른 단위 검증 완료, 실제 원자성/프로세스 검증은 11-6.
6. 11-6: 통합 검증·복습/면접 문서 및 사용자 실제 Slack 테스트 채널 확인 완료.

소단계는 컴파일·빠른 단위 테스트만 한다. Docker/DB/가짜 HTTP 서버를 연결한 통합 테스트와 전체 clean build는 11단계 종료에 모아서 수행한다. 정상 성공, 429 대기/재시작, 영구 실패, 횟수 소진, 동시 선점, HTTP 성공 후 DB 실패, 만료 후 늦은 작업, 재시작, 수동 한도/감사 rollback, 비밀값 비노출, 이체/Alert 보존을 포함한다. 실제 Slack 확인이 없으면 실제 연동 완료라고 표현하지 않는다.

## 근거와 범위

공식 문서 확인: 2026-09-28. Incoming Webhook의 JSON POST·성공 응답·오류와 비밀 URL 취급은 [Slack Incoming Webhooks](https://docs.slack.dev/messaging/sending-messages-using-incoming-webhooks/), 채널별 일반 전송 한도와 429/Retry-After는 [Slack Rate limits](https://docs.slack.dev/apis/web-api/rate-limits/)를 따른다. 자동 횟수/기한/스캔/수동 한도는 Slack 규정이 아니라 이 프로젝트의 초기 정책이다.
