# FDS 수동 복구 운영 안내

10-6 구현·인수: 2026-09-28. **격리 DB 통합과 실제 가상 콘솔/JVM 인수를 통과했다. 아래 명령은 운영 승인된 데이터에만 사용한다.** HTTP 재처리 API는 없다. 검증 환경·결과·한계는 [인수 결과](STAGE_10_ACCEPTANCE.md)를 따른다. 로컬 DB에 자동 적용하거나 운영 실행 권한을 부여한 것은 아니다.

## 대상과 한도

- 이체는 COMPLETED, FDS는 FAILED이며 FDS_REDIS_UNAVAILABLE 또는 FDS_DB_TRANSIENT인 거래만 가능하다.
- 현재 자동 최대 횟수를 소진했고 nextRetryAt이 없어야 한다. 시작/기한 metadata가 없는 기존 행은 제외한다.
- 완료 시각 기준 allowed-lateness(기본 5분) 안이어야 한다. 이력 부족/유실/기간 초과/원인 미확인/처리 중/완료 FDS는 대상이 아니다.
- 거래마다 평생 한 번이다. V5의 fds_manual_used와 transfer_id PK 감사가 사용 여부를 보존한다. 시도 번호를 증가시키며 초기화하지 않는다. 이후 자동 한도를 올려도 수동 사용 거래에 새 자동 예산을 주지 않는다.
- 선점 commit 순간 수동 기회를 사용한다. Redis 호출 전 JVM이 종료돼도 자동 환불하지 않는다. 이전 실행을 취소하거나 이체 잔액을 다시 변경하지 않는다.

## 접근 권한과 비밀값

관리자가 접근을 제한한 호스트/OS 계정에서만 실행한다. JAR·설정·DB 자격증명을 바꿀 수 있는 호스트 관리자를 이 기능이 차단하지는 못한다. 원격 HTTP/무인 파이프라인/IDE 실행이 아니라 System.console()이 있는 대화형 터미널을 사용한다. 콘솔이 없으면 거절한다.

관리자는 암호학적으로 임의 생성한 충분히 긴 공유 비밀값(예: 32바이트 난수의 hex 문자열)을 별도 비밀 저장소로 전달하고, 그 UTF-8 SHA-256 hex 64자를 `FDS_MANUAL_TOKEN_SHA256` 환경변수로 주입한다. 원문 비밀값은 실행 시 숨김 프롬프트에 입력하며 CLI 인자·.env·Git·로그에 넣지 않는다. 코드의 최소 32문자 검사는 엔트로피 검증이 아니다. 해시 설정도 권한 있는 관리자만 수정할 수 있어야 한다.

공유 비밀값 검증은 추가 실행 게이트이지 사용자별 인증/RBAC/부인 방지 감사가 아니다. operator-id는 운영자가 기입한 식별 라벨이다. 실제 개인 책임은 OS 접근 기록과 작업 승인 기록으로 보완한다. 비밀값은 고정 시간 비교하며 입력 배열은 지우지만 JVM 메모리에서 모든 복사본의 완전 삭제를 보장하지 않는다.

## 실행 전

1. 작업 승인과 장애 복구 근거를 확인한다. 조회 API로 이체 ID/상태/실패 코드/횟수를 확인한다.
2. 구버전 작성자·진행 중 작업을 종료하고 V4/V5를 검증된 절차로 적용한다. 기존 migration을 편집하거나 기존 상태/횟수를 직접 수정하지 않는다.
3. 아래 프로세스에서는 웹 서버·Kafka Consumer·자동 복구를 모두 끈다. 동일 DB 행 잠금과 잠금 안의 상태 재검사로 경합을 제어한다. 실제 DB 선점 경쟁은 검증했지만 복수 수동 CLI 프로세스의 동시 실행을 검증한 것은 아니다.
4. 앱 시작 중 Flyway/DB 연결은 비밀값 프롬프트 **이전**에 일어난다. 프롬프트는 수동 FDS 선점만 보호하며 앱 시작이나 migration 권한을 대신하지 않는다. 승인된 스키마/설정/DB 자격증명으로만 실행한다.

## 일회 실행 예시

PowerShell의 승인된 터미널에서 검증된 bootJar를 사용한다. 아래 123과 ops01은 실제 승인된 대상과 식별 라벨로 바꾼다. 원문 비밀값은 명령에 넣지 않는다.

```powershell
java -jar .\build\libs\realtime-transfer-fds-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.fds.manual.enabled=true --app.fds.aggregation.enabled=true --app.fds.recovery.enabled=false --app.kafka.consumer.transfer-command.enabled=false --app.fds.manual.transfer-id=123 --app.fds.manual.confirm-transfer-id=123 --app.fds.manual.operator-id=ops01 --app.fds.manual.reason=REDIS_RESTORED
```

사유는 REDIS_RESTORED 또는 DATABASE_RESTORED만 허용한다. 계좌번호/비밀번호/장애 원문을 라벨이나 사유로 넣지 않는다. ID를 두 번 지정해 일치 여부를 확인한다. 실행 또는 거절 후 앱 context를 닫는다. 일반 앱의 manual.enabled 기본값은 false다.

## 결과와 장애 대응

- `executed=true`는 실행 경로를 호출했다는 뜻이지 FDS COMPLETED를 뜻하지 않는다. DB 대조 뒤에도 WARMING_UP이면 FAILED/이력 부족일 수 있다.
- `executed=false`는 조건 불충족이다. 상태/횟수를 바꿔 우회하지 않는다. 실패 종료도 선점 commit이나 Redis 미실행의 증거가 아니다.
- `fds_manual_recovery`는 같은 선점 트랜잭션에서 operator_id/고정 reason/시도 번호/PROCESSING/시작 시각을 저장한다. 정상 finish/fail은 FDS 상태·Alert와 같은 트랜잭션에서 outcome/failure_code/종료 시각을 기록한다. 감사 쓰기 실패는 해당 트랜잭션 실패로 전파한다.
- JVM 종료·DB 장애·commit 불명으로 PROCESSING이 남으면 조회로 확인한다. 기한 만료 후 승인된 일반 복구 스케줄러가 상태와 감사를 FAILED/FDS_LEASE_EXPIRED로 마감할 수 있지만 **다시 실행하지 않는다**. 스케줄러가 꺼져 있으면 자동 마감도 하지 않는다.
- 거래 결과 조회 API와 승인된 DB 읽기 절차로 상태 및 감사를 확인한다. 감사 테이블/사용 표식을 삭제하거나 수동 기회를 재부여하지 않는다. 감사의 결과는 완전한 외부 부수 효과 이력이나 변조 방지 저장소가 아니다.

## 검증 결과와 한계

V5 적용/기존 행 보존, 수동 기회 소진/재요청 거절, 감사 시작 충돌/종료 누락 시 rollback, 기한 만료 감사 마감을 격리 DB에서 검증했다. 전체 build 563개 통과에 포함된다. 별도 스크립트로 실제 Windows 가상 콘솔/JVM의 숨김 입력·잘못된 비밀값 거절·프로세스 종료, 새 JVM의 기회 보존, 수동 선점 commit 응답 TCP 유실과 재시작 마감도 확인했다. 이는 모든 터미널·모든 네트워크 장애·여러 수동 CLI 동시 실행을 망라한 검증이 아니다.
