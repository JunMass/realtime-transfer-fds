# Realtime Transfer FDS

Kafka 기반 비동기 이체 처리와 규칙 기반 이상거래 탐지(FDS)를 목표로 하는 Spring Boot 백엔드 프로젝트입니다.

현재는 1단계인 프로젝트 기반 구성만 완료되었습니다. 계좌, 이체, Kafka Consumer/Producer, PostgreSQL, Redis FDS 기능은 아직 구현하지 않았습니다.

## 시작하기

```powershell
.\gradlew.bat build
.\gradlew.bat bootRun
```

애플리케이션 기동 후 health endpoint는 다음 주소에서 확인할 수 있습니다.

```text
http://localhost:8080/actuator/health
```

## 작업 인수인계

다른 PC 또는 새 Codex 작업에서 이어갈 때는 아래 순서로 읽습니다.

1. [AGENTS.md](AGENTS.md)
2. [현재 진행 상태](docs/PROGRESS.md)
3. [설계 결정](docs/DECISIONS.md)

작업을 완료할 때마다 `docs/PROGRESS.md`를 실제 결과로 갱신합니다. 상세 아키텍처와 운영 문서는 기능 구현이 완료되는 단계에서 확장합니다.
