# 설계 결정

## 문서 기반 작업 인수인계

프로젝트의 현재 상태는 `docs/PROGRESS.md`에서 관리한다. 다른 PC나 새 Codex 작업은 `AGENTS.md`에 정의된 순서로 문서를 읽고, 작업 완료 시 실제 검증 결과와 다음 작업을 갱신한다.

## 학습 중심 협업

기본 동작은 구현이 아니라 가이드 제공이다. 사용자가 파일 변경을 명시적으로 요청하지 않으면 설계 이유, 구현 순서, 선택지와 trade-off를 설명하고 코드는 수정하지 않는다. 명시적인 구현 요청이 있을 때만 현재 단계에 맞춰 최소 범위를 변경한다.

## 단계별 구현

기능을 한 번에 만들지 않는다. 현재 단계에 필요한 코드와 의존성만 추가하고, 다음 단계의 빈 클래스·인터페이스·TODO 파일을 만들지 않는다.

## Java 버전

프로젝트의 컴파일 타깃은 Java 21이다. 개발 환경의 실행 JDK는 달라질 수 있으나, CI와 배포 환경에서는 JDK 21을 사용한다.

## 로컬 인프라

로컬 개발 환경은 Docker Compose로 PostgreSQL, Redis, 단일 Kafka KRaft broker, Kafka UI를 제공한다. 각 저장소 서비스는 named volume을 사용하고, 애플리케이션이 구현되기 전에는 Compose에 Spring Boot 컨테이너를 포함하지 않는다. Kafka는 컨테이너 내부 연결용 `kafka:9092`와 호스트 개발 도구 연결용 `localhost:9092`를 분리한다.

개발 PC의 Windows 예약 포트 범위에 `6379`가 포함되어 있어 Redis의 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 표준 `6379`를 유지한다.

## 향후 핵심 설계 원칙

아래 원칙은 이후 기능 구현 시 유지한다.

- 이체의 원자성은 동일 PostgreSQL 데이터베이스의 트랜잭션과 비관적 잠금으로 보장한다.
- Kafka는 비동기 이체 명령 수신 경계에 사용하며, at-least-once 전달을 `requestId` UNIQUE 제약 기반 멱등성으로 처리한다.
- Settlement와 동일 JVM의 FDS 연결에는 DB commit 이후 Spring `AFTER_COMMIT` 이벤트를 사용한다.
- Redis는 분산 락이 아니라 FDS Sliding Window 집계에만 사용한다.
