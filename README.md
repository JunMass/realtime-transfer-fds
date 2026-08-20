# Realtime Transfer FDS

Kafka 기반 비동기 이체 처리와 규칙 기반 이상거래 탐지(FDS)를 목표로 하는 Spring Boot 백엔드 프로젝트입니다.

현재는 1단계 프로젝트 기반부터 6단계 Settlement까지 완료했습니다. 정상 이체, requestId 기반 멱등성, 실패 rollback, 실제 Kafka Consumer 정상 경로와 PostgreSQL 동시성까지 검증했습니다. 다음은 완료된 이체를 FDS 후속 처리로 전달하는 `TransferCompletedEvent`와 `AFTER_COMMIT` 경계를 구현하는 단계입니다. 전체 목표와 최종 설계는 [프로젝트 개요](docs/PROJECT_OVERVIEW.md), 실제 진행 상태는 [진행 상태](docs/PROGRESS.md), 확정된 HTTP 계약은 [API 명세](docs/API_SPEC.md)에서 확인할 수 있습니다.

## 시작하기

Gradle 빌드에는 PostgreSQL과 Kafka Testcontainers 테스트가 포함되므로 Docker Desktop을 먼저 실행하고 Docker Engine이 준비될 때까지 기다립니다.

```powershell
docker version
Copy-Item .env.example .env
docker compose up -d --wait
.\gradlew.bat build
.\gradlew.bat bootRun
```

`docker version` 출력에 `Client`뿐 아니라 `Server` 정보도 표시되어야 테스트를 실행할 수 있습니다. `build`의 테스트는 Testcontainers PostgreSQL과 Kafka를 사용하고, `bootRun`은 Compose의 로컬 PostgreSQL과 Kafka에 연결합니다.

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

개발 PC에서 접속하는 주소는 다음과 같습니다.

| Service | Address |
| --- | --- |
| PostgreSQL | `localhost:15432` |
| Redis | `localhost:16379` |
| Kafka | `localhost:9092` |
| Kafka UI | `http://localhost:8081` |

정리할 때는 `docker compose down`을 사용합니다. 데이터를 함께 지우려는 경우에만 명시적으로 `docker compose down -v`를 사용합니다.

## 작업 인수인계

다른 PC 또는 새 Codex 작업에서 이어갈 때는 아래 순서로 읽습니다.

1. [AGENTS.md](AGENTS.md)
2. [프로젝트 개요](docs/PROJECT_OVERVIEW.md)
3. [현재 진행 상태](docs/PROGRESS.md)
4. [설계 결정](docs/DECISIONS.md)

작업을 완료할 때마다 `docs/PROGRESS.md`를 실제 결과로 갱신합니다. 상세 아키텍처와 운영 문서는 기능 구현이 완료되는 단계에서 확장합니다.
