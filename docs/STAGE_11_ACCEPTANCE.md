# 11단계 인수 검증

2026-10-01. **11단계 완료**. 9월 30일 자동화·프로세스 검증에 이어, 사용자가 격리 DB의 합성 Alert를 애플리케이션으로 발송해 실제 Slack 수신과 DB SENT를 확인했다. 아래 실발송 기록은 사용자 제공 결과에 근거하며 에이전트가 재발송/DB 재조회한 결과는 아니다.

## 2026-09-30 자동 검증 실행 범위

- 기존 Compose DB/volume/실제 알림 적체/.env를 변경하지 않는다.
- Testcontainers의 격리 PostgreSQL과 loopback HTTP 서버를 사용한다.
- 별도 CLI 스크립트도 이번 실행이 만든 PostgreSQL 컨테이너만 사용하고 종료 시 제거한다.
- 알림/Consumer/FDS 기본 활성화 값을 바꾸지 않는다. 커밋/푸시는 요청되지 않아 수행하지 않는다.

## 실행 기록

1. `gradlew.bat test --offline --tests '*NotificationIntegrationTest' --tests '*SlackHttpIntegrationTest'`: 최초 DB 8개 + HTTP 7개, 총 15개 통과(51초).
2. `gradlew.bat clean build --offline`: **7분 30초 성공, XML 기준 73개 클래스·726개 테스트, 실패/오류/건너뜀 0**. 추가 V5→V6 보존/후보 SQL을 포함해 새 DB 10개·HTTP 7개를 확인했고 기존 PostgreSQL/Kafka/Redis/FDS 회귀도 통과했다. 상속 테스트 재실행도 집계에 포함되며 모두 서로 다른 시나리오 726개라는 뜻은 아니다.
3. `python scripts/verify_stage11_smoke.py --docker '<Docker CLI 경로>'`: **4개 프로세스 인수 묶음 통과**. 잘못된 비밀/대상 확인 거절, 새 JVM의 수동 만료 복구, 검토 없는 재개 거절과 검토된 재개의 cooldown 보존을 확인했다. 입력 비밀/Webhook의 출력 비노출도 검사했다. 실행 종료 후 해당 임시 DB 컨테이너를 제거했다.

## 2026-10-01 사용자 직접 실발송

- PowerShell에서 Webhook 직접 전송/채널 수신을 먼저 확인했다. 이 확인은 프로젝트 DB 상태 변경과 구분했다.
- 사용자 생성 `fds-slack-test-db` 컨테이너의 `localhost:25432/slack_test`에 실행 JAR로 V1~V6 테이블을 준비했다. 기존 Compose DB와 분리했으며 `.env`의 DB 설정을 바꾸지 않고 명령행 datasource로 덮어썼다. 사용자는 새 Webhook을 `.env`에 저장했다고 확인했다. 비밀 URL은 이 문서에 기록하지 않는다.
- 합성 계좌·완료 거래·PENDING Alert를 SQL로 직접 생성했다. alertId=1, transferId=1이며 실제 이체/Kafka/FDS 탐지부터 수행한 시나리오는 아니다.
- non-web 실행에서 notification/dispatch를 켜고 batch-size=1, max-attempts=1, 빈 retry-delays로 자동 재시도를 끈 상태로 발송했다. Consumer·FDS·수동 명령은 비활성화했다. 기본 설정 파일의 false는 유지했다.
- 사용자가 실제 Slack 알림 수신과 아래 DB 출력을 제공했다.

| id | notification_status | notification_attempt_count | notification_failure_code | notification_sent_at (UTC) |
| --- | --- | --- | --- | --- |
| 1 | SENT | 1 | NULL | 2026-10-01 07:37:38.019147+00 |

한국 시간 2026-10-01 16:37:38에 성공 기록이 저장됐다. 이후 16:40:27 JPA/HikariPool 정상 종료 로그를 제공했다. 테스트 DB 컨테이너 삭제는 확인하지 않았으며 그대로 두었다. `--rm` 컨테이너이므로 중지하면 해당 테스트 데이터가 사라진다.

입력 과정에서 노출된 구 Webhook의 폐기와 새 값 사용을 안내했다. 사용자는 새 URL 저장을 확인했지만 구 URL 폐기 여부를 API로 별도 검증하지는 않았다. 비밀값 자체는 인수 증거에 포함하지 않는다.

## 검증과 한계

| 대상 | 증거 / 제한 |
| --- | --- |
| 선점 commit 후 HTTP, HTTP 밖 트랜잭션 | 실제 DB와 Spring proxy + HTTP 호출부 대역에서 확인 |
| 동시 선점 | 두 스레드·실제 DB에서 한 소유자만 획득 |
| 429/소진/새 서비스 조회 | 예산 소진에도 목적지 대기 유지. 새 서비스 객체 검증은 JVM 재시작과 다름 |
| 만료·늦은 결과 | FAILED 유지, 목적지 대기/중단 반영 |
| 수동 한도/감사 | 감사 CHECK 실패 주입으로 claim/result rollback, 한 번의 수동 성공/반복 차단 |
| migration/후보 SQL | V5 기존 PENDING/SENT/FAILED·evidence·과거 SENT 시각 null 보존, V6 매핑/CHECK, DB 시각/예산 기반 후보 조회 |
| HTTP | 실제 loopback 서버로 JSON POST/429/redirect/503/느린 본문/본문 크기 검증. Slack TLS는 미검증 |
| 운영 CLI / JVM 경계 | 실제 콘솔 비밀 입력·종료 코드·ID 재확인·수동 만료/재개를 독립 JVM으로 검증. 성공한 RETRY 발송은 하지 않음 |
| 실제 Slack | 사용자 직접 합성 Alert 1건 발송·채널 수신·DB SENT/시도 1회 확인. 이체/FDS부터의 전체 실발송 검증과 구분 |

테스트용 CHECK 실패는 실제 네트워크 commit 응답 유실 실험이 아니다. 프로세스 스크립트는 성공한 RETRY/외부 발송을 하지 않는다. 모든 네트워크·중단 시점을 망라하거나 운영 exactly-once/무손실 전달을 보장하지 않는다.
