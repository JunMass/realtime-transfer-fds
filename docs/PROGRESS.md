# 진행 상태

최종 갱신: 2026-08-10

## 현재 단계

2단계: Docker Compose 기반 로컬 인프라 구성 — 기동 검증 대기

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
- PostgreSQL, Redis, Kafka KRaft, Kafka UI용 Docker Compose 및 `.env.example` 추가
- 명시적인 구현 요청이 없으면 가이드와 리뷰만 제공하는 학습 우선 작업 규칙 추가

## 최근 검증

- `./gradlew.bat clean build` 성공
- `./gradlew.bat build` 성공 (2026-08-10)
- `git diff --check` 성공 (Docker Compose 및 문서 변경)
- Docker CLI 미설치로 `docker compose config`와 실제 컨테이너 기동 검증은 보류
- context-load 테스트 1개 성공
- 로컬 기동 후 `GET /actuator/health` 응답: `UP`
- 생성된 클래스의 Java major version: `65` (Java 21)

## 다음 작업

2단계: Docker Compose 실제 기동 검증

- Docker Desktop 실행 후 `docker compose up -d` 실행
- 모든 서비스의 healthcheck 및 `docker compose ps` 상태 확인
- PostgreSQL, Redis, Kafka, Kafka UI 접속 확인

## 알려진 제약

- 현재 검증 PC에는 JDK 26만 설치되어 있어, Java 21 타깃으로 컴파일·실행했다.
- 이 PC에는 Docker Desktop/CLI가 설치되어 있지 않아 Compose 정적 검증 및 실제 컨테이너 기동을 아직 실행하지 못했다.
- 계좌, 이체, Settlement, FDS, Slack, CI/CD 및 배포 기능은 아직 구현하지 않았다.
