# 설계 결정

## 문서 기반 작업 인수인계

프로젝트의 현재 상태는 `docs/PROGRESS.md`에서 관리한다. 다른 PC나 새 Codex 작업은 `AGENTS.md`에 정의된 순서로 문서를 읽고, 작업 완료 시 실제 검증 결과와 다음 작업을 갱신한다.

## 학습 중심 협업

기본 동작은 구현이 아니라 가이드 제공이다. 사용자가 파일 변경을 명시적으로 요청하지 않으면 설계 이유, 구현 순서, 선택지와 trade-off를 설명하고 코드는 수정하지 않는다. 명시적인 구현 요청이 있을 때만 현재 단계에 맞춰 최소 범위를 변경한다.

## 단계별 구현

기능을 한 번에 만들지 않는다. 현재 단계에 필요한 코드와 의존성만 추가하고, 다음 단계의 빈 클래스·인터페이스·TODO 파일을 만들지 않는다.

## Java 버전

프로젝트는 Java 21 toolchain을 사용해 컴파일러와 사용 가능한 JDK API를 Java 21로 고정한다. Spring Boot 3.3.13의 공식 지원 범위에 맞춰 Gradle 8.x를 사용한다.

## 로컬 인프라

로컬 개발 환경은 Docker Compose로 PostgreSQL, Redis, 단일 Kafka KRaft broker, Kafka UI를 제공한다. 각 저장소 서비스는 named volume을 사용하고, 애플리케이션이 구현되기 전에는 Compose에 Spring Boot 컨테이너를 포함하지 않는다. Kafka는 컨테이너 내부 연결용 `kafka:9092`와 호스트 개발 도구 연결용 `localhost:9092`를 분리한다.

개발 PC의 Windows 예약 포트 범위에 `6379`가 포함되어 있어 Redis의 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 표준 `6379`를 유지한다.

개발 PC에서 실행 중인 PostgreSQL과의 충돌을 피하기 위해 Compose PostgreSQL의 호스트 포트는 `15432`를 사용한다. 컨테이너 내부 포트는 표준 `5432`를 유지한다.

로컬 인프라 포트는 `127.0.0.1`에만 바인딩해 같은 네트워크의 다른 장치에 PostgreSQL, Redis, Kafka, Kafka UI가 노출되지 않도록 한다.

## Testcontainers Docker API 호환성

Spring Boot 3.3.13이 관리하는 Testcontainers/docker-java와 Docker Engine 29의 API 호환성을 위해 Gradle `test` 작업에 `api.version=1.44` 시스템 속성을 전달한다. 개발자별 환경 변수에 의존하지 않아 다른 PC에서도 동일한 테스트 설정을 사용하도록 한다.

## 초기 데이터베이스 스키마

금액과 잔액은 `NUMERIC(19, 2)`, 외부 요청 식별자는 PostgreSQL `UUID`, 시간은 `TIMESTAMP WITH TIME ZONE`으로 저장한다. 상태값은 JPA 문자열 enum과 대응할 수 있도록 `VARCHAR`와 CHECK 제약조건을 사용한다. FDS 판단 근거는 구조화된 조회와 확장을 위해 JSONB 객체로 저장한다.

PostgreSQL `NUMERIC(19, 2)`는 소수 셋째 자리 이하를 오류로 거절하지 않고 반올림하므로, 도메인 생성 시 정수부 최대 17자리와 유효 소수부 최대 2자리를 검증한다. 향후 API DTO에도 동일한 `@Digits(integer = 17, fraction = 2)` 검증을 적용해 입력 경계와 도메인 경계를 함께 보호한다.

금융·감사 기록이 계좌나 거래 삭제에 따라 연쇄 삭제되지 않도록 FK는 `ON DELETE RESTRICT`를 사용한다. Kafka 중복 처리는 `account_transfer.request_id` UNIQUE, FDS 재처리 중복은 `(fraud_alert.transfer_id, fraud_alert.rule_code)` UNIQUE로 방어한다.

## JPA Entity 매핑

Entity 연관관계는 필요한 방향에서만 참조하는 단방향 `ManyToOne LAZY`로 구성하고 cascade 삭제를 사용하지 않는다. 상태값은 `EnumType.STRING`, 금액은 `BigDecimal`, 시간은 `Instant`, FDS 판단 근거는 Hibernate JSON 타입을 사용해 PostgreSQL JSONB에 매핑한다. Entity는 protected 기본 생성자와 명시적인 정적 팩터리를 사용하고 공개 setter는 제공하지 않는다.

## Repository 조회와 잠금

일반 계좌 조회와 잠금 조회의 의도를 구분하기 위해 `findByIdForUpdate`에만 `PESSIMISTIC_WRITE`를 적용한다. 이 메서드는 활성 트랜잭션 안에서 사용하고, 실제 이체 단계에서는 두 계좌 ID를 정렬한 뒤 같은 순서로 호출한다. requestId와 FDS 규칙 중복은 Repository 사전 조회를 제공하되 최종 동시성 방어는 DB UNIQUE 제약조건에 맡긴다.

## Account API 경계

JPA Entity를 HTTP 요청과 응답에 직접 사용하지 않고 Java record DTO로 API 계약을 분리한다. 계좌 생성 요청은 Bean Validation으로 필수값, 계좌번호 최대 50자, 잔액 0 이상, 정수부 최대 17자리와 소수부 최대 2자리를 검증한다. 응답 DTO는 식별자, 계좌번호, 잔액, 생성·수정 시각만 노출한다.

계좌번호는 앞뒤 공백을 제거한 값을 저장하고 중복 확인에도 같은 값을 사용한다. 생성은 쓰기 트랜잭션, 단건 조회는 읽기 전용 트랜잭션으로 처리하며 일반 조회에는 비관적 잠금을 사용하지 않는다. 중복 계좌번호는 사전 조회로 빠르게 안내하되 동시 요청의 최종 방어는 DB UNIQUE 제약에 맡기고, insert를 `saveAndFlush`로 실행해 제약 위반을 명시적인 업무 예외로 변환한다.

Controller는 HTTP 요청 검증과 상태 코드 조립만 담당하고 업무 처리는 Service에 위임한다. 전역 예외 처리는 입력 오류, 계좌 미존재, 계좌번호 중복과 예상하지 못한 오류를 공통 `code`·`message` 형식으로 변환하며, 내부 예외 정보는 API 응답에 노출하지 않는다.

Account Service의 분기와 Repository 상호작용은 Mockito 단위 테스트로 확인하고, HTTP 계약과 validation·오류 변환은 `@WebMvcTest` MockMvc 슬라이스 테스트로 확인한다. 실제 Repository와 PostgreSQL 제약조건은 기존 Testcontainers 통합 테스트가 담당해 각 계층의 책임을 중복 없이 검증한다.

## PostgreSQL 통합 테스트

H2로 대체하지 않고 Testcontainers PostgreSQL에서 Flyway, Hibernate schema validate, UNIQUE·CHECK, JSONB와 비관적 잠금 조회를 검증한다. Entity 생성 검증이 잘못된 값을 먼저 차단하는 DB CHECK 테스트는 `JdbcTemplate`로 SQL을 직접 실행해 데이터베이스 제약 자체를 확인한다. 실제 두 트랜잭션의 잠금 대기와 동시성은 Settlement 단계에서 별도로 검증한다.

테스트 클래스마다 별도 컨테이너를 만들지 않고 Spring 테스트 Bean으로 PostgreSQL Container를 관리해 동일한 Context를 사용하는 테스트가 컨테이너와 커넥션 풀을 공유하도록 한다.

## 향후 핵심 설계 원칙

아래 원칙은 이후 기능 구현 시 유지한다.

- 이체의 원자성은 동일 PostgreSQL 데이터베이스의 트랜잭션과 비관적 잠금으로 보장한다.
- Kafka는 비동기 이체 명령 수신 경계에 사용하며, at-least-once 전달을 `requestId` UNIQUE 제약 기반 멱등성으로 처리한다.
- Settlement와 동일 JVM의 FDS 연결에는 DB commit 이후 Spring `AFTER_COMMIT` 이벤트를 사용한다.
- Redis는 분산 락이 아니라 FDS Sliding Window 집계에만 사용한다.
