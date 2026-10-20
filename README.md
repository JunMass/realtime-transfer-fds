# Realtime Transfer FDS

2026-10-20: **Boot 4.0.8 / Gradle 8.14.6 이관과 Tomcat 11.0.27·Jackson 3.1.8 보안 패치 후 로컬 테스트 90개 클래스·833개를 통과**했습니다(Java 21 유지, 실패/오류/건너뜀 0, 로컬 회귀 10월 19일). 코드 커밋 `c382011`의 [원격 CI](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)도 전체 build/test·앱 이미지 검사에 성공했습니다. 정확한 커밋에서 만든 clean 앱과 인프라 4개는 10월 20일 갱신 DB로 **Critical/High 0/0**이며 [새 전달 묶음·출처 연결](docs/CANDIDATE_BUNDLE.md)까지 준비했습니다. [최초 실패·이관 근거](docs/BOOT_4_MIGRATION.md), [검사 식별값과 하위 경고](docs/STAGE_14_IMAGE_SCAN.md)를 확인합니다. 새 이미지의 EC2 인수와 14단계 완료는 아직이며 보안 예외는 추가하지 않았습니다.

14단계 최신 보완(2026-10-15): 앱/Kafka 후보의 LZ4 1.11.4 설정·lock/checksum을 보완하고 **빠른 단위 테스트 29개**를 통과했습니다. Nginx·PostgreSQL의 OpenSSL 3.5.9-r0 새 로컬 후보도 빌드·오프라인 확인을 통과했습니다. 새 앱/Kafka 이미지·최신 scan과 Spring MVC 처리 결정은 남아 있어 **14단계 완료와 원본 교체는 보류**합니다. 앞선 전체 819개 성공은 이 수정 전 결과입니다. EC2·기존 이미지/데이터·보안 예외는 변경하지 않았습니다. [최신 검사/보완 범위](docs/STAGE_14_IMAGE_SCAN.md)와 [진행 기록](docs/PROGRESS.md)을 우선합니다.

Spring MVC 후속: [선별 MVC 구성 단위 테스트](src/test/java/com/example/realtime/security/MvcSecuritySurfaceTest.java) 6개도 통과했습니다. 실제 Controller·보안·기본 오류/뷰 자동 구성과 JSON/HTML/SSE 요청을 DB/Docker 없이 확인했습니다. [영향 검토와 한계](docs/SPRING_MVC_SECURITY_ASSESSMENT.md)를 따르며 배포 전체 비영향 확정이나 보안 검사 예외 승인은 아닙니다.

14단계 재개(2026-10-15): 후보 환경의 동일 요청 중복 방지에 이어 재시작 후 잔액 983,000/17,000·거래 8건·경고 1건 보존과 Consumer RUNNING·readiness/info HTTP 200을 확인했습니다. Redis 집계 키는 만료돼 새 이력을 쌓아 FDS 빈도 경고와 10분 관측 후 완료를 검증합니다. 전일 Kafka committed/end=11/11·LAG=0 및 복구 스캔 완료는 당시 결과이며 오늘 첫 스캔은 아직 미관측입니다. [최신 기록](docs/PROGRESS.md)이 아래 대기 기록보다 우선합니다.

14단계 재개(2026-10-14): `settlement` 삭제는 후보 전환 전의 7일 offset 보존 기간 만료와 일치합니다. 사본 DB 기준값 유지와 과거 메시지 만료를 확인한 뒤 후보 5개 기동·Consumer RUNNING·FDS/복구 활성화·readiness/info HTTP 200을 확인했습니다. 다음은 새 합성 요청의 중복 이체·FDS 검증입니다. [근거와 다음 작업](docs/PROGRESS.md)을 따르며 아래 10월 12일 미확정 기록은 당시 결과입니다.

14단계 재개(2026-10-12): [후보 DB 선택 기준값·토픽 끝 offset 일치 및 앱/Nginx HTTP 준비](docs/DEPLOYMENT_ACCEPTANCE.md)를 확인했습니다. 다만 기존 `settlement` 소비자 그룹 조회가 실패해 committed offset 보존은 미확인입니다. 처리 기능은 비활성 상태이며 그룹 소실 원인 확인·실제 처리 경로·별도 새 복귀 사본·단계 종료 회귀는 남았습니다. 오늘은 여기서 중단하며 아래 10월 5일 기록은 당시 결과입니다.

14단계 최신 백업(2026-10-05): 중지된 PostgreSQL·Redis·Kafka 데이터 archive 4개를 보존하고 비공개 S3/AES256·재다운로드 및 내부 checksum 일치까지 확인했습니다. [실제 결과와 다음 작업](docs/PROGRESS.md)을 따릅니다. 저장소 격리 복원·새 이미지 호환성/rollback·EC2 교체는 미완료입니다.

14단계 후속 준비(2026-10-05): [후보 이미지 유지보수 기준](docs/CANDIDATE_MAINTENANCE.md)을 작성했습니다. 자체 패치/JAR 추적과 라이선스 확인 경계를 정리했으며, 다음은 서버 상태를 확인한 뒤 교체 전 백업 준비입니다. 실제 백업·교체나 이미지 공개 재배포 승인은 아닙니다.

14단계 최신 준비(2026-10-05): clean 앱/이미지 5개 후보에 이어 배포 소스를 로컬 커밋 `758726d`로 기록하고 기존 묶음 구성 6개의 SHA-256을 대조한 [별도 출처 receipt](docs/CANDIDATE_BUNDLE.md)를 생성했습니다. [백업 체크리스트](docs/DEPLOYMENT_REPLACEMENT.md)도 준비했습니다. GitHub 푸시·실제 백업/복원·유지보수/호환성/rollback·EC2 교체 인수는 남았습니다. 원격 서버는 변경하지 않았습니다.

14단계 최신 구성 준비(2026-10-05): 검사한 인프라 후보 4개를 별도 Compose override에 연결하고 식별값/증거 확인과 [교체·복귀 기준](docs/DEPLOYMENT_REPLACEMENT.md)을 작성했습니다. 실제 EC2는 그대로이며 clean 앱/새 전달 묶음·데이터 호환성·rollback 및 단계 종료 검증은 남았습니다.

Kafka 최신 보완(2026-10-05): 별도 4.2.2 후보의 strict build·짧은 확인과 high gate를 통과했습니다(Critical/High 0/0). Medium 이하 경고와 유지보수·서비스/기존 KRaft 데이터·rollback 인수는 남았습니다. EC2는 변경하지 않았습니다. [최신 근거](docs/STAGE_14_IMAGE_SCAN.md), [후보 범위](deploy/images/kafka4.README.md)를 확인합니다.

14단계 최신 보안 작업(2026-10-05): Nginx·Redis·PostgreSQL zlib backport 후보 build/짧은 검증·scan exit 0을 확인했습니다. Kafka도 위 4.2.2 후보까지 보완했으며 자체 패키지 식별 한계와 유지보수 인수·서비스 호환성·EC2 교체는 남았습니다. 과거 요약보다 [최신 상세 기록](docs/STAGE_14_IMAGE_SCAN.md)을 우선합니다.

Kafka 기반 비동기 이체 처리와 이체 완료 후 규칙 기반 이상거래 탐지(FDS)를 목표로 하는 Spring Boot 백엔드 프로젝트입니다. 사후 탐지와 알림을 다루며, 이체 실행 전 차단이나 실제 금융기관 수준의 탐지 정확도를 보장하는 프로젝트는 아닙니다.

2026-09-28 **10단계 구현·검증·복습을 완료했습니다.** 전체 빌드의 **58개 클래스·563개 테스트**를 통과했습니다(실패/오류/건너뜀 0, 8분 28초). 별도로 실제 CLI·JVM 재시작·수동 선점 commit의 TCP 응답 유실 등 4개 인수 묶음도 통과했습니다. [10단계 복습](docs/STAGE_10_REVIEW.md), [인수 결과와 한계](docs/STAGE_10_ACCEPTANCE.md)를 확인합니다. 로컬 DB 이관이나 운영 활성화는 하지 않았습니다. Consumer와 FDS/자동·수동 복구 기본값은 false로 유지합니다. V3 적용 전 구버전 Consumer와 진행 중 트랜잭션을, V4/V5 배포 전 구버전 FDS 작업을 종료해야 합니다. [프로젝트 개요](docs/PROJECT_OVERVIEW.md), [진행 상태](docs/PROGRESS.md), [설계 결정](docs/DECISIONS.md), [API 명세](docs/API_SPEC.md)에서 근거와 한계를 확인합니다.

처리 흐름은 감사 표식 조회 → Settlement(최대 3회) → 성공 ACK 또는 실패 감사 저장 → DLT broker ACK → 발행 확인 감사 저장 → 원본 ACK입니다. 결과 불명·복구 장애는 offset을 넘기지 않고 정지합니다. DLT 발행과 DB 기록 사이 장애에는 DLT 중복이 가능하며 exactly-once를 보장하지 않습니다.

이체 commit 뒤 Redis 이동 시간 창 집계·규칙 평가·멱등 Alert 저장·FDS 상태 전이를 실행합니다. 실제 Redis/Lua와 PostgreSQL에서 중복·동시성·이력 부족·rollback·이체 실패 격리와 10단계 복구 경로를 검증했습니다. [FDS 집계 계약](docs/FDS_AGGREGATION.md)에 시간·이력·저장 정책과 검증 한계를 기록했습니다. 자동 스캔은 실제 DB 경로와 타이머 호출을 별도로 검증했으며 로컬/운영 환경에 활성화하지 않았습니다.

## 시작하기

2026-10-02 **12단계의 합의된 최소 보안·운영 관측·성능/장애 검증 범위를 완료했습니다.** 전체 회귀 **87개 클래스·819개 테스트(8분 6초)**를 통과했고, 실제 HTTP에서 발견한 null 응답 보완 뒤 관련 11개 및 장애 인수를 재검증했습니다. 부하 본 회차 **2,400건 모두 완료·계좌별 잔액 일치**를 확인했습니다. 최초 실패·보완·측정 조건·한계는 [12단계 인수 기록](docs/STAGE_12_ACCEPTANCE.md), 설계 이유와 예상 질문은 [면접 복습](docs/STAGE_12_REVIEW.md)에 있습니다. 2026-10-04 **13단계를 완료했습니다.** 보안 패치 후 전체 회귀 **819개(7분 31초)**·격리 이미지 실행·Linux Grype gate(**Critical 0/High 0**)를 통과했습니다. [GitHub CI](https://github.com/JunMass/realtime-transfer-fds/actions/runs/37190222044)의 전체 테스트·이미지 빌드·보안 검사와 커밋 SHA 산출물 확인도 완료했습니다. Medium 이하 매칭은 남아 있습니다. [13단계 인수 결과](docs/STAGE_13_ACCEPTANCE.md)와 [면접 복습](docs/STAGE_13_REVIEW.md)에 최초 실패·보완·한계를 기록했습니다. 공개 배포는 아직 하지 않았습니다.

**14단계 진행 중:** 사용자 EC2/SSM에서 실제 이체·동일 요청 재처리 후 잔액 유지·빈도 경고·이력 준비 후 FDS 완료·정상 재기동의 DB/Redis/Kafka 보존·DB 백업과 같은 서버의 별도 DB 복원 기준값 일치를 확인했습니다. PC SSM 포워딩/익명 health와 비공개 S3 백업의 암호화·재다운로드 체크섬/형식도 확인했습니다. 알림은 비활성화 상태입니다. [배포 안내](docs/EC2_DEPLOYMENT.md)에 실제 결과와 미검증 항목을 기록했습니다. 이미지/운영 보완·보관/정리 정책·종료 인수는 아직 남아 있습니다.

14단계의 [이미지 검사](docs/STAGE_14_IMAGE_SCAN.md)에서 기존 배포 인프라 4개는 high gate에 실패했습니다. 이후 zlib backport·Kafka 4.2.2 의존성 보완을 구현해 **현재 로컬 후보 4개는 Critical/High 0/0으로 통과**했습니다. 별도 Compose 연결·식별값 대조·빠른 단위 확인도 완료했습니다. 기존 EC2는 그대로이며 다음은 후보 유지보수/라이선스 인수·clean 앱과 새 전달 묶음, 그 뒤 백업/격리 사본·복귀·실제 교체와 단계 종료 검증입니다. 자체 패키지 인식 한계와 Medium 이하 경고는 남습니다.

**[14단계 상세 진행 정리·남은 작업](docs/STAGE_14_STATUS.md)**에서 배포 구조와 파일별 역할, 실제 이체/FDS·재기동·백업 수치, 해결한 오류, 보안 미해결 사항과 앞으로의 작업 순서·완료 기준을 한 번에 확인할 수 있습니다.

[데모 보안](docs/DEMO_SECURITY.md)의 역할별 Bearer·로컬 접속을 기본으로 하며 [운영 상태](docs/OPERATIONS_HEALTH.md), [처리 지표](docs/PROCESSING_METRICS.md), [PENDING 관측](docs/PENDING_BACKLOG.md)을 구분합니다. 원격 TLS/접근 제한 검증 전 인터넷에 공개하지 않습니다. 11단계의 사용자 실제 Slack 확인은 [기존 인수](docs/STAGE_11_ACCEPTANCE.md)와 [알림 운영 안내](docs/NOTIFICATION_OPERATIONS.md)를 참고하며 이번 테스트에서 실제 Slack을 재발송하지 않았습니다. 기본 알림/자동·수동 명령 비활성화와 기존 데이터는 유지합니다. 비밀값은 채팅/Git/로그에 올리지 않습니다.

10단계 자동화·프로세스 인수·면접 복습을 완료했고 [복구·조회 정책](docs/FDS_RECOVERY.md)에 따라 자동 스캔·결과 조회·[수동 실행](docs/FDS_MANUAL_RECOVERY.md)을 구현했습니다. 조회는 READER/OPERATOR 인증이 필요한 합성 데이터 데모 범위이고 수동 실행은 별도 OS 접근 제한·공유 비밀값 검증을 전제로 합니다. 기존 데이터는 보존하고 기한 없는 기존 PROCESSING의 일괄 이관은 하지 않습니다.

다음 도구가 필요합니다.

- JDK 21
- Docker Desktop과 Docker Engine
- Docker Engine API 1.44 이상

Gradle 빌드에는 PostgreSQL과 Kafka Testcontainers 테스트가 포함됩니다. 먼저 Docker Desktop을 실행하고 Docker Engine이 준비될 때까지 기다린 뒤 JDK와 Docker API 버전을 확인합니다.

```powershell
java -version
docker version
.\scripts\Invoke-LocalGradle.ps1 clean build
```

`java -version`에는 21이, `docker version`에는 `Client`와 `Server` 정보가 모두 표시되어야 합니다. Server가 API 1.44 이상을 지원해야 하며, Gradle 테스트는 재현성을 위해 Docker API 1.44를 사용합니다. `build`는 Testcontainers가 격리된 PostgreSQL과 Kafka를 직접 기동하므로 프로젝트의 로컬 Compose 인프라가 먼저 실행 중일 필요는 없습니다.

이 문서의 실행 예시는 Windows PowerShell 기준입니다. Linux와 macOS에서는 Windows 전용 실행기 대신 `./gradlew`, `Copy-Item .env.example .env` 대신 `cp .env.example .env`를 사용합니다. Gradle 배포 파일은 Wrapper에 기록한 SHA-256 checksum으로 검증합니다.

### Windows 빌드 캐시·임시 파일

[로컬 Gradle 실행기](scripts/Invoke-LocalGradle.ps1)는 이 프로젝트 명령에만 저장소 옆 캐시 폴더를 사용합니다. 현재 PC의 Gradle 캐시는 `D:\Project\realtime-transfer-fds-cache\gradle`, JVM/작업 임시 파일은 같은 폴더의 `tmp`입니다. 다음처럼 기존 Gradle 인자를 그대로 전달합니다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 --version
.\scripts\Invoke-LocalGradle.ps1 compileJava
```

명령이 끝나면 환경변수와 작업 디렉터리를 원복하므로 다른 터미널/프로젝트의 설정은 바꾸지 않습니다. 직접 `.\gradlew.bat`를 호출하거나 IDE가 자체 Gradle을 실행하면 이 설정이 자동 적용되지는 않습니다. Windows 전체 TEMP·사용자 환경변수·표준 Wrapper·CI는 변경하지 않았습니다. 기존 C 캐시는 보존했으므로 C 여유 공간이 늘어난 것은 아닙니다. Docker 데이터도 별도 설정에 따라 이미 D에 있으며 이 실행기가 Docker 저장 위치를 바꾸지는 않습니다.

### 로컬 애플리케이션 실행

빌드가 성공하면 로컬 실행용 `.env`와 Compose 인프라를 준비합니다. 기존 `.env`는 덮어쓰지 않습니다. **웹 기동 전 [데모 토큰 준비](docs/DEMO_SECURITY.md)의 두 역할 해시를 환경변수 또는 `.env`에 설정해야 합니다.** 누락 시 의도적으로 기동을 거절합니다. 기존 non-web 운영 CLI에는 이 웹 토큰 설정이 필요 없습니다.

```powershell
Copy-Item .env.example .env
docker compose up -d --wait
.\scripts\Initialize-KafkaTopics.ps1
.\scripts\Invoke-LocalGradle.ps1 bootRun
```

Compose와 `local` 프로필은 프로젝트 루트의 같은 `.env` 파일을 읽습니다. 따라서 `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`, `KAFKA_EXTERNAL_PORT`를 변경하면 컨테이너와 애플리케이션 접속 정보가 함께 바뀝니다. 운영체제 환경변수는 `.env`보다 우선합니다.

공유 `.env`는 `.env.example`처럼 따옴표 없는 `KEY=value` 형식만 사용합니다. 값에는 영문·숫자와 `_ . / : @ % + , = ! ? -`를 사용할 수 있습니다. 빈 줄과 줄 전체 `#` 주석은 허용하지만 공백·따옴표·인라인 주석·`$` 치환·역슬래시·중복 키는 허용하지 않습니다. Spring은 두 환경에서 다르게 해석될 문법을 발견하면 값 자체를 출력하지 않고 시작을 중단합니다. 이 제한은 로컬 공유 파일에만 적용하며 운영 비밀번호의 문자 제한은 아닙니다.

Kafka Consumer는 명시적으로 활성화해야 합니다(기본 false). 따라서 기본 설정으로 실행한 API의 `202 Accepted`는 요청 저장만 의미하고 Consumer가 이체를 처리하지 않습니다. 8단계 전체 검증은 완료했으며, 실제 실행 전 Topic·V3 적용·기존 메시지를 확인한 뒤 `APP_KAFKA_CONSUMER_TRANSFER_COMMAND_ENABLED=true`로 활성화합니다. 알려진 실패는 감사/DLT 복구 후 ACK하고 미확인 오류·복구 실패·메시지 잠금 경합은 offset을 넘기지 않고 정지합니다. [Topic 준비 안내](docs/KAFKA_TOPICS.md)를 따릅니다.

애플리케이션 기동 후 health endpoint는 다음 주소에서 확인할 수 있습니다.

```text
http://localhost:8080/actuator/health
```

## 로컬 인프라

Docker Desktop을 실행한 뒤 아래 명령으로 PostgreSQL, Redis, Kafka KRaft, Kafka UI를 기동합니다.

```powershell
Copy-Item .env.example .env
docker compose up -d
docker compose ps
```

개발 PC에서 사용하는 기본 접속 주소는 다음과 같습니다. `.env`에서 포트를 변경하면 실제 주소도 달라집니다.

| Service | Address |
| --- | --- |
| PostgreSQL | `localhost:15432` |
| Redis | `localhost:16379` |
| Kafka | `localhost:9092` |
| Kafka UI | `http://localhost:8081` |

정리할 때는 `docker compose down`을 사용합니다. 데이터를 함께 지우려는 경우에만 명시적으로 `docker compose down -v`를 사용합니다.

## 운영 프로필 환경변수

14단계의 EC2 데모 설정은 [배포 안내](docs/EC2_DEPLOYMENT.md)를 따릅니다. 로컬 Compose와 별도이며, 도메인 없이 SSM 터널로 접근하는 구성입니다. 사용자 이미지 전달·EC2 기동·역할 접근·migration·Topic·실제 이체/FDS·정상 재기동 보존·같은 서버의 DB 백업/별도 복원·PC 터널 health·S3 백업 재다운로드 무결성을 확인했습니다. 보관/정리 정책·이미지/운영 보완·전체 종료 인수는 남아 있습니다.

`prod` 프로필은 비밀값이나 접속 주소의 기본값을 저장소에 두지 않습니다. DB와 Kafka 접속 변수는 모두 필수이며, 애플리케이션 포트와 Settlement timeout은 필요할 때 기본값을 덮어씁니다.

| Variable | Required | Description |
| --- | --- | --- |
| `DB_URL` | 예 | PostgreSQL JDBC URL |
| `DB_USERNAME` | 예 | PostgreSQL 사용자 |
| `DB_PASSWORD` | 예 | PostgreSQL 비밀번호 |
| `KAFKA_BOOTSTRAP_SERVERS` | 예 | 운영 Kafka bootstrap server 목록 |
| `REDIS_URL` | 예 | 운영 Redis 접속 URL. 인증정보는 환경에서 주입하고 Git에 저장하지 않음 |
| `SERVER_PORT` | 아니요 | 애플리케이션 포트, 기본값 `8080` |
| `DEMO_READER_TOKEN_SHA256` | 웹 실행 시 | 조회용 고엔트로피 토큰의 SHA-256 hex, 기본값 없음 |
| `DEMO_OPERATOR_TOKEN_SHA256` | 웹 실행 시 | 실행용 별도 토큰의 SHA-256 hex, 기본값 없음 |
| `APP_SETTLEMENT_TRANSACTION_TIMEOUT_SECONDS` | 아니요 | Settlement 트랜잭션 timeout(초), 기본값 `10` |

예시는 다음과 같습니다.

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:postgresql://db.example:5432/realtime_transfer"
$env:DB_USERNAME = "realtime_transfer"
$env:DB_PASSWORD = "<secret>"
$env:KAFKA_BOOTSTRAP_SERVERS = "kafka.example:9092"
$env:REDIS_URL = "redis://redis.example:6379"
.\scripts\Invoke-LocalGradle.ps1 bootRun
```

## 작업 인수인계

다른 PC 또는 새 Codex 작업에서 이어갈 때는 현재 README를 포함해 아래 순서로 읽습니다.

1. [README.md](README.md)
2. [AGENTS.md](AGENTS.md)
3. [프로젝트 개요](docs/PROJECT_OVERVIEW.md)
4. [현재 진행 상태](docs/PROGRESS.md)
5. [설계 결정](docs/DECISIONS.md)
6. [API 명세](docs/API_SPEC.md)
7. 아래 표에서 복습할 단계의 면접 가이드

14단계의 EC2 사본 검증을 다른 PC나 Claude에서 이어갈 때는 위 문서 뒤에 [Claude/Codex 인수인계](docs/CLAUDE_HANDOFF.md)를 읽습니다. 이 문서는 원본 EC2 보호 범위, 보존한 백업·사본, 실제 완료/미완료와 다음 검증 순서를 구분합니다.

## 단계별 복습 및 면접 질문

각 가이드에는 예상 질문과 코드 기반 답변, 선택 이유와 한계, 테스트 근거, 1~2분 설명 예시가 있습니다. 먼저 질문만 보고 답한 뒤 모범 답변과 연결된 코드를 확인합니다. 테스트 근거는 기존 코드·실행 기록이며, 문서 작성 때 재실행한 결과와 구분합니다.

| 단계 | 가이드 | 주요 질문 주제 |
| --- | --- | --- |
| 1 | [프로젝트 기반](docs/STAGE_1_REVIEW.md) | Java·Gradle 버전, 프로필, Actuator, 테스트 범위 |
| 2 | [로컬 인프라](docs/STAGE_2_REVIEW.md) | Compose, Kafka 접속 주소, volume, healthcheck, `.env` |
| 3 | [스키마와 JPA](docs/STAGE_3_REVIEW.md) | Flyway, 금액 정밀도, DB 제약, Entity 매핑, PostgreSQL 테스트 |
| 4 | [Account API](docs/STAGE_4_REVIEW.md) | DTO 검증, 계층 책임, 중복 계좌 경쟁, HTTP 오류 |
| 5 | [Kafka 명령 경계](docs/STAGE_5_REVIEW.md) | `202`, 메시지 key, 발행 timeout, manual ack, 오류 처리 |
| 6 | [Settlement](docs/STAGE_6_REVIEW.md) | 원자성, 잠금 순서, 멱등성, rollback, 동시성 검증 |
| 7 | [완료 이벤트 경계](docs/STAGE_7_REVIEW.md) | `AFTER_COMMIT`, `REQUIRES_NEW`, 후속 실패와 복구 한계 |
| 8 | [Retry·DLT·감사 복구](docs/STAGE_8_REVIEW.md) | 재시도 분류, 실패 표식, DLT 중복, ACK 순서, 메시지 잠금과 재할당 한계 |
| 9 | [Redis 집계·FDS](docs/STAGE_9_REVIEW.md) | 이동 시간 창, Lua, 금액 정밀도, 이력 부족, 멱등 Alert, 상태와 트랜잭션 |
| 10 | [FDS 복구·조회](docs/STAGE_10_REVIEW.md) | 기한/시도 번호, 재시도 분류, 조회 스냅샷, 수동 1회·감사; [인수 결과와 한계](docs/STAGE_10_ACCEPTANCE.md) 별도 확인 |

1~6단계 가이드는 2026-09-13 기준 코드로 작성한 복습 자료이며, 단계 이후 안정화와 7단계에서 추가된 부분을 구분합니다. 이후 후속 리뷰 항목의 수정·검증 상태는 [진행 상태의 후속 리뷰 보완](docs/PROGRESS.md)을 함께 확인합니다.

## 문서 역할과 동기화

문서의 역할은 다음과 같이 구분합니다.

| 문서 | 확인할 내용 |
| --- | --- |
| `PROGRESS.md` | 실제 완료 상태, 다음 작업, 최근 검증과 인수인계 요약 |
| `PROJECT_OVERVIEW.md` 10.1~10.8절 | 8~15단계에서 결정할 사항과 완료 증거; 아직 구현되거나 확정된 정책이 아님 |
| `DECISIONS.md` | 확정된 설계·적용 상태·선택 이유; 8-4 Consumer 복구 연결과 보장 한계 |
| `API_SPEC.md` | 현재 확정된 HTTP 계약; 미래 API는 해당 단계에서 확정 |
| `STAGE_1_REVIEW.md`~`STAGE_8_REVIEW.md` | 단계별 질문·답변, 코드·테스트 근거와 한계; 8단계는 명시적 활성화와 배포 주의사항도 명시 |

작업을 완료할 때마다 `docs/PROGRESS.md`를 실제 결과로 갱신합니다. 다른 PC에서는 변경 문서가 포함된 커밋을 가져온 뒤 `git status --short`와 `git log -1 --oneline`으로 작업 상태와 기준 커밋을 확인합니다. 로컬 문서 변경만으로 다른 PC에 자동 동기화되지는 않습니다. `.env`와 컨테이너 데이터도 Git으로 전달되지 않으므로 해당 PC에서 별도로 준비합니다. 기존 `.env`가 있으면 복사 명령으로 덮어쓰지 않고 필요한 값만 확인합니다.
