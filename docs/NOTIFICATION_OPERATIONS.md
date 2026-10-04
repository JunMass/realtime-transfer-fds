# Slack 알림 복구 운영 — 11-5

11-6에서 실제 DB/loopback HTTP와 별도 JVM 운영 명령을 검증했다. 2026-10-01 사용자는 격리 DB의 합성 Alert 한 건으로 실제 Slack 수신과 DB SENT를 확인했다. [인수 기록](STAGE_11_ACCEPTANCE.md)을 따르며, 추가 실발송은 별도 승인과 대상 확인 없이 실행하지 않는다. 기본 비활성화는 유지한다.

## 자동 복구와 소진

스캔은 전송 후보 조회 전에 DB 시각으로 만료 PROCESSING을 최대 batch 크기만큼 정리한다. OUTCOME_UNKNOWN/FAILED로 닫고 자동 예산이 남으면 backoff를 예약한다. 소진했거나 수동 사용 표식이 있으면 다음 시각 없이 마감한다. SENT는 변경하지 않는다.

만료는 미기록 429를 포함할 수 있으므로 목적지도 OUTCOME_UNKNOWN으로 중단한다. 예약 시각 도달만으로 발송하지 않는다. 운영 확인 후 명시적으로 재개해야 한다. 이는 가용성보다 미확인 제한의 자동 우회 방지를 선택한 정책이다. 단순 timeout이 정상적으로 저장된 경우에는 기존 제한 재시도 정책이 적용된다.

결과 commit 오류에는 새 읽기 트랜잭션으로 같은 시도 상태를 확인하지만 HTTP를 반복하거나 FAILED를 추측하지 않는다. 조회가 SENT여도 현재 스케줄러는 보수적으로 정지한다. 재시작 전 저장 상태를 점검한다. 메모리 정지 플래그만으로 다른 JVM을 멈추지는 못한다.

## 수동 명령 전제

1. 모든 알림 작업자/이전 수동 JVM을 실제로 종료한다. 확인 옵션은 자기 신고이며 프로세스 종료를 자동 검증하지 않는다. HTTP가 뒤늦게 도착할 수 있고 exactly-once는 아니다.
2. DB의 대상 ID·시도·상태·목적지 중단 사유·next_allowed_at을 확인한다. 미기록 Retry-After가 의심되면 채널/설정/제한을 확인하고, 안전한 재개 시점을 판단할 수 없으면 중단을 유지한다.
3. OS 접근이 제한된 대화형 콘솔에서 실행한다. 검증할 공유 비밀값의 SHA-256 hex를 `NOTIFICATION_MANUAL_TOKEN_SHA256` 환경변수로 안전하게 주입한다. 입력 비밀값은 32자 이상이며 충분히 무작위인 값을 사용한다. 평문 비밀은 콘솔의 숨김 입력으로만 전달하고 인자/채팅/Git에 넣지 않는다. Webhook은 별도 `SLACK_WEBHOOK_URL`이다.
4. 공유 비밀 검증은 개인 인증/RBAC가 아니다. operator-id는 민감정보가 아닌 영문·숫자·`_.-` 1~80자 라벨이다. 명령은 HTTP 서버 없이 한 번 실행하고 Context를 닫는다.

11-6에서 생성·검증한 실행 JAR의 실제 경로를 사용한다. 아래는 PowerShell 형식 예시이며 JAR 이름과 Alert ID를 확인해 바꾼다. `bootRun`은 대화형 콘솔이 없을 수 있으므로 직접 `java -jar`를 사용한다.

```powershell
java -jar <검증한-실행-JAR-경로> `
  --spring.profiles.active=local `
  --spring.main.web-application-type=none `
  --app.kafka.consumer.transfer-command.enabled=false `
  --app.fds.recovery.enabled=false `
  --app.fds.manual.enabled=false `
  --app.notification.enabled=true `
  --app.notification.dispatch.enabled=false `
  --app.notification.manual.enabled=true `
  --app.notification.manual.workers-stopped=true `
  --app.notification.manual.duplicate-risk-accepted=true `
  --app.notification.manual.action=RECOVER `
  --app.notification.manual.alert-id=123 `
  --app.notification.manual.confirm-alert-id=123 `
  --app.notification.manual.operator-id=operator-1 `
  --app.notification.manual.reason=DELIVERY_REVIEWED
```

- `RECOVER`: 지정한 만료 PROCESSING만 FAILED로 정리하고 목적지를 중단한다. 전송하지 않으며 기존 SENT/기한 내 PROCESSING은 거절한다.
- `RESUME`: 검토 근거인 Alert ID를 확인하고 목적지 중단만 해제한다. 모든 PROCESSING이 정리되어야 한다. `--app.notification.manual.cooldown-reviewed=true`를 추가해야 한다. 저장된 next_allowed_at은 단축/삭제하지 않는다. 명령 자체는 전송하지 않는다.
- `RETRY`: 자동 재시도 예약이 없는 FAILED에 한해 Alert당 추가 한 번 선점하고 전송한다. 목적지 중단/cooldown, 다른 PROCESSING이 있으면 거절한다. 아직 자동 예산/예약이 있는 작업을 수동으로 앞당기지 않는다. 원인에 따라 reason은 `DELIVERY_REVIEWED` 또는 `DESTINATION_REPAIRED`다.

RESUME 뒤에도 일반 작업자는 별도로 명시적으로 시작해야 한다. 복구로 자동 재시도가 예약되었다면 RETRY가 아니라 일반 작업자 재개 대상이다. 현재 지원은 단일 활성 전송 작업자이며 복수 JVM 동시 수동 운영을 지원하지 않는다.

## 감사와 실패 확인

수동 선점·manual_used·STARTED 감사는 같은 DB 트랜잭션, 결과·FINISHED 감사도 같은 트랜잭션이다. 만료 종료에는 EXPIRED, 목적지 재개에는 DESTINATION_RESUMED 감사를 남긴다. 기존 audit_log의 event_type/status/정제된 요약을 사용하며 요약의 alertId/attempt로 시작·결과를 연결한다. 시작/운영 감사에는 operator/reason이 포함된다. Webhook·원문 예외·응답·전체 evidence는 기록하지 않는다.

감사 실패는 예외로 전파해 해당 트랜잭션을 rollback하도록 구성했고 실제 PostgreSQL의 감사 CHECK 실패 주입으로 선점/결과 rollback을 확인했다. 선점 commit 결과 불명에는 HTTP를 실행하지 않고 DB를 확인한다. 이미 수동 표식이 commit되었다면 전송 실패/중단/만료에도 추가 기회를 환불하지 않는다. 수동 만료는 재시도 없이 결과 불명으로 마감한다.

## 직접 실행 결과를 보는 방법

자동화 검증은 Windows 가상 콘솔에서 JVM을 띄우므로 별도 Java 창은 표시되지 않는다. IntelliJ/PowerShell 터미널에서 아래 스크립트를 실행하면 검증별 PASS를 직접 볼 수 있다. Python/pywinpty·Docker·최신 실행 JAR가 필요하며 임시 DB를 생성/정리한다. 실제 Slack에는 보내지 않는다.

```powershell
python scripts/verify_stage11_smoke.py --docker '<Docker CLI 전체 경로>'
```

비밀 입력부터 로그를 직접 보려면 위 `java -jar` 명령을 일반 PowerShell에서 실행한다. 이 경우 기존 DB를 건드리지 않도록 별도 연습 DB를 먼저 준비하고 datasource를 명시한다. 다른 터미널에서 대상 Alert의 notification_status/attempt_count/manual_used와 notification_destination, audit_log를 전후 비교한다. 아직 승인하지 않은 실제 Webhook으로 RETRY를 실행하지 않는다. 인수 스크립트는 비밀 입력을 자동화하고 종료 시 임시 DB를 정리하므로 실행 후 해당 JVM/DB를 계속 관찰할 수는 없다.

명령 완료 로그는 Slack 전달 성공이 아니다. SENT/FAILED/PROCESSING과 목적지·감사를 직접 확인한다. 상태를 임의 SQL로 SENT 처리하거나 횟수/manual_used를 초기화하지 않는다. 종료/늦은 HTTP/미기록 rate limit 등 모든 운영 장애를 자동 해결하지 않는다.
