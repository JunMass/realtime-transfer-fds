# 진행 상태

최종 갱신: 2026-08-10

## 현재 단계

1단계: 프로젝트 기반 구성 — 완료

## 완료한 작업

- Spring Boot 3.3.13 기반 Gradle 프로젝트 구성
- Java 21 컴파일 타깃 설정
- Gradle Wrapper 추가
- Web, Validation, Actuator, 테스트 기본 의존성 추가
- `local`, `test`, `prod` 프로필 구성
- Actuator health 및 liveness/readiness probe 설정
- Spring context-load 테스트 작성
- GitHub 원격 저장소 연결 및 `main` 브랜치 푸시
- 다른 PC 작업 인수인계를 위한 `AGENTS.md`, 진행 상태, 설계 결정 문서 추가

## 최근 검증

- `./gradlew.bat clean build` 성공
- `./gradlew.bat build` 성공 (2026-08-10)
- context-load 테스트 1개 성공
- 로컬 기동 후 `GET /actuator/health` 응답: `UP`
- 생성된 클래스의 Java major version: `65` (Java 21)

## 다음 작업

2단계: Docker Compose 기반 로컬 인프라 구성

- PostgreSQL
- Redis
- Kafka KRaft (single broker)
- Kafka UI
- healthcheck, volume, environment variable 및 `.env.example`

## 알려진 제약

- 현재 검증 PC에는 JDK 26만 설치되어 있어, Java 21 타깃으로 컴파일·실행했다.
- PostgreSQL, Redis, Kafka, Docker Compose는 아직 추가하지 않았다.
- 계좌, 이체, Settlement, FDS, Slack, CI/CD 및 배포 기능은 아직 구현하지 않았다.
