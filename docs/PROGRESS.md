# 진행 상태

최종 갱신: 2026-08-18

## 현재 단계

4단계: Account 생성·조회 API — 완료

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
- Spring Data JPA, PostgreSQL Driver, Flyway 의존성 및 기본 설정 추가
- Testcontainers PostgreSQL과 `@ServiceConnection`을 사용한 context-load 통합 테스트 구성
- Docker Engine 29와 기존 Testcontainers 간 호환성을 위해 테스트 JVM의 Docker API 버전을 `1.44`로 지정
- Flyway `V1__create_initial_schema.sql`로 Account, AccountTransfer, FraudAlert, AuditLog 테이블 구성
- 잔액·금액·동일 계좌·상태값 CHECK, requestId 및 FDS 탐지 결과 UNIQUE, FK와 조회 인덱스 구성
- FraudAlert 판단 근거를 PostgreSQL JSONB 객체로 저장하도록 스키마 구성
- TransferStatus, FdsStatus, AlertStatus, NotificationStatus 문자열 enum 작성
- Account, AccountTransfer, FraudAlert, AuditLog Entity와 V1 컬럼 매핑 작성
- 연관관계를 단방향 LAZY로 구성하고 cascade를 사용하지 않도록 제한
- FraudAlert의 `evidence`를 Hibernate JSON 타입으로 PostgreSQL JSONB에 매핑
- Account, AccountTransfer, FraudAlert, AuditLog Spring Data JPA Repository 작성
- Account 일반 조회와 구분되는 `PESSIMISTIC_WRITE` 전용 조회 메서드 구성
- requestId 및 `(transferId, ruleCode)` 조회 메서드로 멱등성 확인 기반 구성
- Testcontainers PostgreSQL에서 UNIQUE·CHECK 제약조건 통합 테스트 작성
- FraudAlert JSONB 왕복 저장·조회와 Account 비관적 쓰기 잠금 조회 테스트 작성
- DB의 `NUMERIC(19, 2)` 반올림에 의한 금액 변경을 막도록 도메인에서 정수부 17자리·소수부 2자리 검증 추가
- 두 Spring 테스트 클래스가 하나의 Spring 관리 PostgreSQL Testcontainer와 Context를 공유하도록 테스트 구성 통합
- Account 생성·단건 조회의 엔드포인트, 요청·응답, validation, HTTP 상태와 오류 형식을 `API_SPEC.md`에 정의
- `CreateAccountRequest` record에 계좌번호와 초기 잔액 Bean Validation 구성
- Entity를 직접 노출하지 않도록 `AccountResponse` record와 Entity 변환 팩터리 구성
- Account 생성 요청의 정상값, 필수값, 길이, 음수, 금액 정밀도 validation 단위 테스트 작성
- `AccountService`에 계좌 생성·단건 조회 트랜잭션과 응답 변환 구현
- 계좌번호 앞뒤 공백 정규화와 사전 중복 조회·DB UNIQUE 위반의 이중 방어 구현
- 중복 계좌번호와 존재하지 않는 계좌를 나타내는 업무 예외 구현
- `AccountController`에 `POST /api/accounts`, `GET /api/accounts/{accountId}` 구현
- 공통 오류 응답과 전역 예외 처리로 validation `400`, 미존재 `404`, 중복 `409`, 예상하지 못한 오류 `500` 매핑
- Mockito 기반 Account Service 단위 테스트로 생성·정규화·중복 이중 방어·조회·미존재 예외 검증
- MockMvc API 슬라이스 테스트로 생성·조회 응답, Location 헤더, validation, 잘못된 JSON·경로 변수와 `400`·`404`·`409`·`500` 오류 형식 검증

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
- 환경 변수 없이 `./gradlew.bat clean test` 성공 (2026-08-10, Testcontainers PostgreSQL 기동 및 JPA/Flyway 초기화 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 빈 Testcontainers PostgreSQL에 Flyway V1 적용 확인)
- 로컬 애플리케이션 health `UP`, `flyway_schema_history`의 V1 `success=true` 확인
- 로컬 PostgreSQL에서 `account`, `account_transfer`, `fraud_alert`, `audit_log` 테이블 생성 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, enum 컴파일 및 기존 Flyway/Testcontainers 테스트 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 네 Entity와 Flyway V1 스키마의 Hibernate validate 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, Repository 4개 스캔과 파생 쿼리·잠금 JPQL 생성 확인)
- Spring Data JPA 로그에서 `Found 4 JPA repository interfaces` 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, 전체 9개 테스트: 통합 테스트 8개와 context 테스트 1개)
- account_number·request_id·FraudAlert 복합 UNIQUE와 잔액·금액·동일 계좌 CHECK 검증 성공
- FraudAlert JSONB 저장·조회와 `PESSIMISTIC_WRITE` lock mode 검증 성공
- `./gradlew.bat clean test --rerun-tasks` 성공 (2026-08-10, 단위 테스트 4개 포함 전체 13개, 실패 0개)
- 공유 테스트 Context 검증: 종료 시 HikariPool 1개만 생성·종료
- `./gradlew.bat test --tests com.example.realtime.account.dto.CreateAccountRequestTest` 성공 (2026-08-18, DTO validation 테스트 7개)
- Docker가 필요 없는 DTO·Account·AccountTransfer 단위 테스트 11개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 전체 20개 테스트, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-18, Account Service·Controller·전역 예외 처리 추가 후 전체 20개 테스트, 실패 0개)
- Account Service 테스트 5개와 MockMvc API 테스트 9개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 7개 테스트 클래스·전체 34개, 실패·오류·건너뜀 0개)

## 다음 작업

5단계: Kafka 이체 명령 기반 구성

- TransferCommand 메시지 계약 설계
- Kafka Producer·Consumer와 manual ack 설계 및 구현
- 재전달을 고려한 Consumer 처리 경계 테스트

## 알려진 제약

- 로컬 빌드와 실행은 Temurin JDK 21을 사용한다.
- Windows 예약 포트 범위와의 충돌을 피하기 위해 Redis 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 `6379`이다.
- 로컬 PostgreSQL, Redis, Kafka는 각각 단일 인스턴스이며 고가용성을 제공하지 않는다.
- Docker Engine 29의 최소 API 요구사항과 호환되도록 Gradle 테스트 작업에 Docker API `1.44`를 전달한다.
- 애플리케이션에 입력되는 금액은 정수부 최대 17자리, 유효 소수부 최대 2자리로 제한한다.
- 실제 동시 트랜잭션 간 잠금 대기와 두 계좌 잠금 순서 검증은 Settlement 단계에서 구현한다.
- 이체, Settlement, FDS, Slack, CI/CD 및 배포 기능은 아직 구현하지 않았다.
