# 진행 상태

최종 갱신: 2026-08-10

## 현재 단계

2단계: Docker Compose 기반 로컬 인프라 구성 — 완료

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
- PostgreSQL, Redis, Kafka KRaft, Kafka UI 실제 기동 및 연결 검증 완료
- Temurin JDK 21 설치 및 Java 21 Gradle toolchain 적용
- Spring Boot 3.3.13 공식 지원 범위에 맞춰 Gradle Wrapper를 8.x로 조정
- Docker Compose 호스트 포트를 `127.0.0.1`로 제한
- 프로젝트 목적, 최종 아키텍처, 핵심 설계와 단계별 로드맵을 정리한 `PROJECT_OVERVIEW.md` 추가

## 최근 검증

- `./gradlew.bat clean build` 성공
- `./gradlew.bat build` 성공 (2026-08-10)
- Temurin JDK 21.0.12와 Gradle 8.10.2로 `./gradlew.bat clean build` 성공
- JDK 21에서 애플리케이션 기동 및 health/liveness/readiness `UP` 확인
- `git diff --check` 성공 (Docker Compose 및 문서 변경)
- `docker compose config --quiet` 성공
- `docker compose up -d --wait --wait-timeout 240` 성공
- PostgreSQL, Redis, Kafka, Kafka UI healthcheck 모두 `healthy`
- PostgreSQL `SELECT 1` 성공
- Redis `PING` 응답: `PONG`
- Kafka broker API 응답 및 KRaft metadata quorum 확인 (`LeaderId=1`, follower lag 0)
- Kafka UI health 응답: `UP`, `local` cluster 상태: `online`, broker 1개
- loopback 호스트 연결 성공: PostgreSQL `15432`, Redis `16379`, Kafka `9092`, Kafka UI `8081`
- context-load 테스트 1개 성공
- 로컬 기동 후 `GET /actuator/health` 응답: `UP`
- 생성된 클래스의 Java major version: `65` (Java 21)

## 다음 작업

3단계: DB 기반 구성

- Spring Data JPA, PostgreSQL Driver, Flyway 의존성 추가
- Account, AccountTransfer, FraudAlert, AuditLog 스키마와 Entity 구성
- UNIQUE, CHECK, FK 및 필요한 인덱스 구성
- Repository와 기본 JPA 통합 테스트 작성

## 알려진 제약

- 로컬 빌드와 실행은 Temurin JDK 21을 사용한다.
- Windows 예약 포트 범위와의 충돌을 피하기 위해 Redis 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 `6379`이다.
- 로컬 PostgreSQL, Redis, Kafka는 각각 단일 인스턴스이며 고가용성을 제공하지 않는다.
- 계좌, 이체, Settlement, FDS, Slack, CI/CD 및 배포 기능은 아직 구현하지 않았다.
