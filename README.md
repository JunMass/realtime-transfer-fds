# Realtime Transfer FDS

Kafka 기반 비동기 이체 처리와 이체 완료 후 규칙 기반 이상거래 탐지(FDS)를 목표로 하는 Spring Boot 백엔드 프로젝트입니다. 사후 탐지와 알림을 다루며, 이체 실행 전 차단이나 실제 금융기관 수준의 탐지 정확도를 보장하는 프로젝트는 아닙니다.

현재 메시지 처리 흐름은 7단계 거래 완료 이벤트 경계까지 구현했습니다. 이후 8-1 오류 정책, 8-2 오류 분류·재시도 판단 코드, 8-3 AuditLog 메시지 식별자·멱등 저장/조회 계층을 작성했습니다. 8-3 관련 단위·PostgreSQL 테스트 45개가 통과했습니다. 아직 Consumer에 연결하지 않아 실제 Retry·DLT 전송·자동 실패 감사 기록은 동작하지 않습니다. 다음은 8-4 DLT 발행·복구 연결 작업입니다. 전체 목표는 [프로젝트 개요](docs/PROJECT_OVERVIEW.md), 실제 진행·검증 상태는 [진행 상태](docs/PROGRESS.md), 8단계 정책과 코드 적용 범위는 [설계 결정](docs/DECISIONS.md), 확정된 HTTP 계약은 [API 명세](docs/API_SPEC.md)에서 확인할 수 있습니다.

8-4는 DLT 전용 발행기까지 작성했고 관련 빠른 테스트 27개가 통과했습니다. 다음 작업은 실패 감사 저장 → DLT 발행 → 발행 확인 감사 저장의 복구 경계 연결입니다. 아직 Consumer 연결과 실제 Kafka 통합 검증 전이므로 자동 DLT 처리가 제공되는 것은 아닙니다.

## 시작하기

다음 도구가 필요합니다.

- JDK 21
- Docker Desktop과 Docker Engine
- Docker Engine API 1.44 이상

Gradle 빌드에는 PostgreSQL과 Kafka Testcontainers 테스트가 포함됩니다. 먼저 Docker Desktop을 실행하고 Docker Engine이 준비될 때까지 기다린 뒤 JDK와 Docker API 버전을 확인합니다.

```powershell
java -version
docker version
.\gradlew.bat clean build
```

`java -version`에는 21이, `docker version`에는 `Client`와 `Server` 정보가 모두 표시되어야 합니다. Server가 API 1.44 이상을 지원해야 하며, Gradle 테스트는 재현성을 위해 Docker API 1.44를 사용합니다. `build`는 Testcontainers가 격리된 PostgreSQL과 Kafka를 직접 기동하므로 프로젝트의 로컬 Compose 인프라가 먼저 실행 중일 필요는 없습니다.

이 문서의 실행 예시는 Windows PowerShell 기준입니다. Linux와 macOS에서는 `.\gradlew.bat` 대신 `./gradlew`, `Copy-Item .env.example .env` 대신 `cp .env.example .env`를 사용합니다. Gradle 배포 파일은 Wrapper에 기록한 SHA-256 checksum으로 검증합니다.

빌드가 성공하면 로컬 실행용 `.env`와 Compose 인프라를 준비한 뒤 애플리케이션을 실행합니다.

```powershell
Copy-Item .env.example .env
docker compose up -d --wait
.\gradlew.bat bootRun
```

Compose와 `local` 프로필은 프로젝트 루트의 같은 `.env` 파일을 읽습니다. 따라서 `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_PORT`, `KAFKA_EXTERNAL_PORT`를 변경하면 컨테이너와 애플리케이션 접속 정보가 함께 바뀝니다. 운영체제 환경변수는 `.env`보다 우선합니다.

공유 `.env`는 `.env.example`처럼 따옴표 없는 `KEY=value` 형식만 사용합니다. 값에는 영문·숫자와 `_ . / : @ % + , = ! ? -`를 사용할 수 있습니다. 빈 줄과 줄 전체 `#` 주석은 허용하지만 공백·따옴표·인라인 주석·`$` 치환·역슬래시·중복 키는 허용하지 않습니다. Spring은 두 환경에서 다르게 해석될 문법을 발견하면 값 자체를 출력하지 않고 시작을 중단합니다. 이 제한은 로컬 공유 파일에만 적용하며 운영 비밀번호의 문자 제한은 아닙니다.

Kafka Consumer는 Retry와 DLT를 구현하는 8단계 전까지 기본적으로 비활성화되어 있습니다. 따라서 애플리케이션을 실행하고 이체 요청 API가 `202 Accepted`를 반환해도 로컬 Consumer가 해당 명령을 처리하지 않습니다. 정상 Kafka→Settlement 경로는 Consumer를 테스트 범위에서만 활성화하는 통합 테스트로 검증합니다. 테스트에서 Consumer를 활성화했을 때 처리 또는 역직렬화에 실패하면 현재의 임시 fail-closed 오류 처리기가 offset을 넘기지 않고 Consumer를 정지합니다. 8단계에서는 이를 정식 Retry·DLT 정책으로 교체한 뒤 Consumer를 활성화합니다.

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

`prod` 프로필은 비밀값이나 접속 주소의 기본값을 저장소에 두지 않습니다. DB와 Kafka 접속 변수는 모두 필수이며, 애플리케이션 포트와 Settlement timeout은 필요할 때 기본값을 덮어씁니다.

| Variable | Required | Description |
| --- | --- | --- |
| `DB_URL` | 예 | PostgreSQL JDBC URL |
| `DB_USERNAME` | 예 | PostgreSQL 사용자 |
| `DB_PASSWORD` | 예 | PostgreSQL 비밀번호 |
| `KAFKA_BOOTSTRAP_SERVERS` | 예 | 운영 Kafka bootstrap server 목록 |
| `SERVER_PORT` | 아니요 | 애플리케이션 포트, 기본값 `8080` |
| `APP_SETTLEMENT_TRANSACTION_TIMEOUT_SECONDS` | 아니요 | Settlement 트랜잭션 timeout(초), 기본값 `10` |

예시는 다음과 같습니다.

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:DB_URL = "jdbc:postgresql://db.example:5432/realtime_transfer"
$env:DB_USERNAME = "realtime_transfer"
$env:DB_PASSWORD = "<secret>"
$env:KAFKA_BOOTSTRAP_SERVERS = "kafka.example:9092"
.\gradlew.bat bootRun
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

1~6단계 가이드는 2026-09-13 기준 코드로 작성한 복습 자료이며, 단계 이후 안정화와 7단계에서 추가된 부분을 구분합니다. 이후 후속 리뷰 항목의 수정·검증 상태는 [진행 상태의 후속 리뷰 보완](docs/PROGRESS.md)을 함께 확인합니다.

## 문서 역할과 동기화

문서의 역할은 다음과 같이 구분합니다.

| 문서 | 확인할 내용 |
| --- | --- |
| `PROGRESS.md` | 실제 완료 상태, 다음 작업, 최근 검증과 인수인계 요약 |
| `PROJECT_OVERVIEW.md` 10.1~10.8절 | 8~15단계에서 결정할 사항과 완료 증거; 아직 구현되거나 확정된 정책이 아님 |
| `DECISIONS.md` | 확정된 설계·적용 상태·선택 이유; 8-2 분류·판단과 8-3 감사 저장 구현, Consumer 미연결 |
| `API_SPEC.md` | 현재 확정된 HTTP 계약; 미래 API는 해당 단계에서 확정 |
| `STAGE_1_REVIEW.md`~`STAGE_7_REVIEW.md` | 단계별 질문·답변, 코드·테스트 근거와 한계; 7단계 예외 전파 설명 정정 포함 |

작업을 완료할 때마다 `docs/PROGRESS.md`를 실제 결과로 갱신합니다. 다른 PC에서는 변경 문서가 포함된 커밋을 가져온 뒤 `git status --short`와 `git log -1 --oneline`으로 작업 상태와 기준 커밋을 확인합니다. 로컬 문서 변경만으로 다른 PC에 자동 동기화되지는 않습니다. `.env`와 컨테이너 데이터도 Git으로 전달되지 않으므로 해당 PC에서 별도로 준비합니다. 기존 `.env`가 있으면 복사 명령으로 덮어쓰지 않고 필요한 값만 확인합니다.
