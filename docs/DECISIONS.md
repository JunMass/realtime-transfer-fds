# 설계 결정

## 문서 기반 작업 인수인계

프로젝트의 현재 상태는 `docs/PROGRESS.md`에서 관리한다. 다른 PC나 새 Codex 작업은 `AGENTS.md`에 정의된 순서로 문서를 읽고, 작업 완료 시 실제 검증 결과와 다음 작업을 갱신한다.

이 문서는 확정된 선택과 현재 동작을 기록한다. 이후 단계의 미결정 항목과 완료 기준은 [프로젝트 개요 10절](PROJECT_OVERVIEW.md)에 두고, 해당 단계에서 정책이 확정되면 선택 이유와 함께 이 문서에 반영한다. 문서 검토만으로 현재 단계를 완료하거나 미래 기능을 구현한 것으로 표시하지 않는다.

## 학습 중심 협업

기본 동작은 구현이 아니라 가이드 제공이다. 사용자가 파일 변경을 명시적으로 요청하지 않으면 설계 이유, 구현 순서, 선택지와 trade-off를 설명하고 코드는 수정하지 않는다. 명시적인 구현 요청이 있을 때만 현재 단계에 맞춰 최소 범위를 변경한다.

## 단계별 구현

기능을 한 번에 만들지 않는다. 현재 단계에 필요한 코드와 의존성만 추가하고, 다음 단계의 빈 클래스·인터페이스·TODO 파일을 만들지 않는다.

## Java 버전

프로젝트는 Java 21 toolchain을 사용해 컴파일러와 사용 가능한 JDK API를 Java 21로 고정한다. 7단계 착수 전 지원 중인 Spring Boot 3.5.16으로 업그레이드했으며, 호환 범위에 있는 기존 Gradle Wrapper 8.10.2는 유지한다.

Gradle Wrapper 배포 파일에는 공식 SHA-256 checksum을 고정해 다른 PC나 CI에서 내려받은 Gradle 바이너리의 무결성을 검증한다. Windows에서는 `gradlew.bat`, Linux와 macOS에서는 실행 권한이 기록된 `gradlew`를 사용한다.

## 로컬 인프라

로컬 개발 환경은 Docker Compose로 PostgreSQL, Redis, 단일 Kafka KRaft broker, Kafka UI를 제공한다. 각 저장소 서비스는 named volume을 사용하고, 애플리케이션이 구현되기 전에는 Compose에 Spring Boot 컨테이너를 포함하지 않는다. Kafka는 컨테이너 내부 연결용 `kafka:9092`와 호스트 개발 도구 연결용 `localhost:9092`를 분리한다.

개발 PC의 Windows 예약 포트 범위에 `6379`가 포함되어 있어 Redis의 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 표준 `6379`를 유지한다.

개발 PC에서 실행 중인 PostgreSQL과의 충돌을 피하기 위해 Compose PostgreSQL의 호스트 포트는 `15432`를 사용한다. 컨테이너 내부 포트는 표준 `5432`를 유지한다.

로컬 인프라 포트는 `127.0.0.1`에만 바인딩해 같은 네트워크의 다른 장치에 PostgreSQL, Redis, Kafka, Kafka UI가 노출되지 않도록 한다.

프로젝트 루트의 `.env`를 Docker Compose와 Spring `local` 프로필이 함께 읽는다. PostgreSQL 데이터베이스·사용자·비밀번호·호스트 포트와 Kafka 외부 포트를 한 계약으로 관리해 컨테이너 설정과 애플리케이션 접속 정보가 어긋나지 않게 한다. `prod` 프로필은 저장소 기본 비밀값을 사용하지 않고 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`를 실행 환경에서 명시적으로 받는다.

로컬 `.env`는 `SharedEnvPropertySourceLoader`와 `.sharedenv` 확장자 힌트로 읽는다. 별도의 dotenv 라이브러리 대신 Compose와 동일한 의미를 갖는 작은 공통 문법만 허용한다. 따옴표 없는 `KEY=value`, ASCII 영문·숫자와 `_ . / : @ % + , = ! ? -`, 빈 값·빈 줄·줄 전체 주석만 허용한다. 공백·인라인 주석·따옴표·치환·escape·중복 키는 값 노출 없이 줄 번호와 함께 시작 오류로 처리한다. 운영환경 변수의 문자 집합은 제한하지 않는다.

## Testcontainers Docker API 호환성

Spring Boot 3.5.16 업그레이드 후에도 Docker Engine 29 환경에서 재현 가능한 Testcontainers 연결을 위해 Gradle `test` 작업에 `api.version=1.44` 시스템 속성을 전달한다. 개발자별 환경 변수에 의존하지 않아 다른 PC에서도 동일한 테스트 설정을 사용하도록 한다.

## Kafka 클라이언트 기본 설정

### Kafka를 선택한 이유와 비용

동기 HTTP 요청 안에서 이체 트랜잭션을 처리하는 구조도 가능하다. 이 프로젝트는 요청 접수와 실제 처리를 분리하고, 큐를 통한 부하 흡수와 장애 후 재전달·멱등 처리를 학습하기 위해 Kafka를 선택했다. 그 대가로 처리 완료 지연, 결과 조회, 중복 전달과 실패 추적·운영 복잡성이 생긴다. Kafka를 사용한다는 사실만으로 동기 방식보다 빠르거나 고가용성이라고 주장하지 않는다. 요청 접수 시간과 완료 시간, 특정 계좌 집중 부하·장애 복구는 12단계에서 측정한다.

### Producer와 접속 설정

Spring Kafka 버전은 Spring Boot dependency management에 맡긴다. Producer는 `acks=all`과 Kafka idempotence를 활성화해 Producer 재시도 과정의 중복 가능성을 줄인다. 이는 Consumer의 중복 처리까지 해결하지 않으므로 비즈니스 멱등성은 계속 `requestId`와 DB UNIQUE 제약조건으로 보장한다.

로컬 Kafka는 `localhost:9092`를 기본값으로 사용하고 운영환경은 `KAFKA_BOOTSTRAP_SERVERS` 환경변수를 필수로 받는다. Topic 이름은 Java 코드에 반복하지 않고 `app.kafka.topics.transfer-command` 사용자 정의 설정에서 관리한다. 현재 메시지 계약과 직렬화, Producer·Consumer 설정은 아래 절에 기록한다.

## TransferCommand 메시지 계약

이체 명령은 Java record로 만들고 JSON payload에는 `requestId`, `sourceAccountId`, `targetAccountId`, `amount` 네 필드만 포함한다. 재시도 시 같은 비즈니스 요청임을 식별할 수 있도록 `requestId`는 외부 요청에서 전달받은 UUID를 유지하며, 전체 계좌번호나 Entity·상태값은 메시지에 포함하지 않는다.

메시지 생성 시 필수값, 양수 계좌 ID, 서로 다른 출금·입금 계좌, 양수 금액과 정수부 최대 17자리·유효 소수부 최대 2자리를 검증한다. Producer는 출금 계좌 ID의 문자열을 Kafka key로 사용해 같은 출금 계좌의 명령이 같은 partition으로 전달되도록 한다. 입금 계좌까지 포함한 전체 동시성 정합성은 Kafka key에 의존하지 않고 Settlement의 PostgreSQL 비관적 잠금으로 보장한다.

JSON payload를 Java 클래스 경로에 종속시키지 않고 네 필드의 계약으로 다룬다. 실제 Kafka Serializer 헤더와 전송 결과는 Producer 통합 테스트로 검증했다.

HTTP DTO와 Kafka 명령의 두 계좌 ID에는 공통 `StrictLongDeserializer`를 적용한다. 양수 검증 전에 `2.9`가 `2`로 잘리는 일을 막기 위해 JSON 정수 토큰과 Long 범위만 허용한다. `2.0`, `2e0`, 문자열 `"2"`도 거부하며, HTTP에서는 400, Kafka에서는 기존 ErrorHandlingDeserializer와 fail-closed 정책으로 처리한다. Spring MVC ObjectMapper 설정만 변경하면 Kafka의 독립 mapper에 적용되지 않으므로 필드 계약으로 고정한다.

## 이체 요청 API와 Kafka 발행 경계

이체 요청 API는 PostgreSQL에 `AccountTransfer`를 저장하거나 계좌 존재 여부를 조회하지 않고 TransferCommand 발행만 담당한다. DB 저장과 Kafka 발행을 한 요청에서 함께 수행하는 dual-write를 피하고, 실제 계좌 조회·잠금·상태 저장은 Settlement Consumer의 단일 DB 트랜잭션에서 처리한다.

Producer는 String으로 변환한 출금 계좌 ID를 key, TransferCommand JSON을 value로 발행한다. Java 클래스 경로가 포함된 타입 헤더는 비활성화한다. HTTP API는 Broker ack를 최대 5초 기다린 뒤 성공한 경우에만 `202 Accepted`를 반환하며 이 응답은 이체 완료가 아니라 처리 요청 접수를 의미한다.

`send-timeout=5s`는 `send()`가 반환한 Future의 ACK 대기 한도다. 그 전의 metadata·buffer 대기는 `spring.kafka.producer.properties.max.block.ms=1000`으로 별도 제한한다. 기본 Kafka 대기 예산의 합은 최대 6초이며 직렬화·Producer 초기화·스레드 스케줄링과 HTTP 처리 시간까지 포함한 절대 6초 응답 SLA는 아니다. 응답 후에도 Kafka 내부 전송이 완료될 수 있으므로 timeout을 확정 미접수로 해석하지 않는다.

발행 실패나 시간 초과는 `503 TRANSFER_REQUEST_UNAVAILABLE`로 변환하고 Kafka 같은 내부 기술과 예외 상세를 클라이언트에 노출하지 않는다. 제한 시간 이후 메시지가 뒤늦게 저장될 수 있으므로 클라이언트는 동일한 `requestId`로 재시도해야 하며, 최종 중복 이체 방어는 Settlement의 requestId 조회와 DB UNIQUE 제약조건이 담당한다.

## Kafka Producer 통합 테스트

Producer 통합 테스트는 로컬 Docker Compose Kafka에 의존하지 않고 Testcontainers Kafka와 `@ServiceConnection`을 사용한다. 테스트마다 재현 가능한 Topic 상태를 확보하기 위해 `transfer-command` Topic을 Spring Kafka `NewTopic`으로 명시적으로 생성하며, 실제 Producer가 Broker ack를 받은 뒤 문자열 Consumer로 레코드를 읽는다.

Consumer는 payload를 특정 Java 타입으로 역직렬화하지 않고 raw JSON 문자열로 받아 메시지 key, 네 필드 JSON 계약과 `__TypeId__` 헤더 부재를 검증한다. 이를 통해 Producer와 같은 타입 설정을 공유해 생길 수 있는 거짓 양성을 피한다. 이 테스트용 Consumer는 검증 도구이며, 애플리케이션 Consumer의 manual ack와 Settlement 처리는 별도 Consumer 통합 테스트에서 검증한다.

## Kafka Consumer와 offset commit 경계

애플리케이션 Consumer는 `settlement` Group에서 Kafka auto commit을 끄고 `MANUAL_IMMEDIATE` ack mode를 사용한다. Producer가 Java 타입 헤더를 보내지 않으므로 Consumer는 제한된 trusted package의 `TransferCommand`를 기본 역직렬화 타입으로 사용하며 타입 헤더를 신뢰하지 않는다.

Kafka Listener는 `TransferCommandHandler`가 정상 반환한 다음에만 `Acknowledgment.acknowledge()`를 호출한다. 현재 구현인 SettlementService는 Spring 트랜잭션 proxy의 DB commit과 동기 후속 콜백 처리가 끝난 뒤 반환한다. 그 다음 Listener 내부에서 ACK하고 Listener가 반환하므로 DB commit 이후 offset commit 순서를 유지한다. Handler가 예외를 던지면 acknowledge하지 않아 재전달 가능성을 남긴다.

Settlement가 없는 Consumer가 메시지를 정상 처리한 것처럼 acknowledge하면 이체 명령이 유실되므로 Consumer 활성화 설정의 기본값은 `false`로 시작했다. 현재 Testcontainers 통합 테스트에서는 Consumer를 활성화하고 실제 SettlementService로 PostgreSQL 잔액과 완료 거래를 반영한 뒤 committed offset이 증가하는 정상 경로를 검증한다. 로컬·운영 기본값은 Retry와 DLT 정책이 없는 실패 명령의 반복 처리를 피하기 위해 계속 `false`로 유지하며, Retry와 DLT는 8단계까지 미리 구현하지 않는다.

Consumer를 명시적으로 활성화한 환경에서 Handler 처리 실패나 JSON 역직렬화 실패가 발생하면 임시 fail-closed 오류 처리기가 listener container를 정지하고 해당 offset을 commit하지 않는다. 역직렬화 오류도 Container 오류 처리 경계까지 전달되도록 key와 value에 `ErrorHandlingDeserializer`를 사용한다. 오류 처리기는 고정 ID를 가진 이체 Consumer 전용 Listener factory에만 적용해 향후 추가될 다른 Listener까지 함께 멈추지 않게 한다. 이는 메시지를 조용히 건너뛰거나 무한 반복하는 것보다 안전한 6단계 임시 정책이며, 8단계에서 오류 분류·제한 재시도·DLT·감사 기록을 포함한 정식 정책으로 교체한다.

## 초기 데이터베이스 스키마

금액과 잔액은 `NUMERIC(19, 2)`, 외부 요청 식별자는 PostgreSQL `UUID`, 시간은 `TIMESTAMP WITH TIME ZONE`으로 저장한다. 상태값은 JPA 문자열 enum과 대응할 수 있도록 `VARCHAR`와 CHECK 제약조건을 사용한다. FDS 판단 근거는 구조화된 조회와 확장을 위해 JSONB 객체로 저장한다.

PostgreSQL `NUMERIC(19, 2)`는 소수 셋째 자리 이하를 오류로 거절하지 않고 반올림하므로, 도메인 생성 시 정수부 최대 17자리와 유효 소수부 최대 2자리를 검증한다. 현재 Account·Transfer 요청 DTO에도 `@Digits(integer = 17, fraction = 2)` 검증을 적용해 입력 경계와 도메인 경계를 함께 보호한다.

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

`saveAndFlush`에서 발생한 모든 `DataIntegrityViolationException`을 계좌번호 중복으로 오인하지 않는다. Hibernate 예외 원인에서 실제 제약 이름이 `uk_account_account_number`인 경우에만 `DuplicateAccountNumberException`으로 변환하고, 잔액 CHECK 등 다른 무결성 위반은 원래 예외로 전파한다. 통합 테스트는 PostgreSQL `SHARE` 테이블 잠금으로 두 동시 요청이 사전 중복 조회를 모두 통과하고 INSERT에서 대기한 상태를 만든 뒤, 실제 UNIQUE 제약에서 진 요청이 이 업무 예외로 변환되는지 검증한다.

## Account 잔액 변경 도메인 규칙

계좌 잔액은 공개 setter나 Service의 직접 계산으로 변경하지 않고 `Account.withdraw()`와 `Account.deposit()`을 통해서만 변경한다. 두 메서드는 공통으로 양수 금액과 `NUMERIC(19, 2)` 정밀도를 검증하며, 출금은 잔액 부족을 별도 비즈니스 예외로 구분한다.

입금은 현재 잔액과 입금액을 더한 임시 결과에 금액 범위 검증을 완료한 뒤에만 Entity 상태에 대입한다. 따라서 최대 잔액 초과나 잘못된 금액으로 예외가 발생해도 기존 잔액을 유지한다. Settlement가 비관적 잠금으로 조회한 영속 Account에 이 도메인 메서드를 호출하면 별도의 `save()` 없이 트랜잭션 commit 시 JPA dirty checking으로 잔액이 반영된다.

## AccountTransfer 완료 상태 전이

새 AccountTransfer는 `REQUESTED`, FDS 상태 `PENDING`, FDS 시도 횟수 0으로 시작한다. 정상 Settlement가 출금과 입금을 반영한 뒤 `complete()`를 호출하면 이체 상태를 `COMPLETED`로 변경하고 완료 시각을 기록하며, FDS 상태는 이후 단계에서 처리할 수 있도록 `PENDING`으로 유지한다.

Entity는 `REQUESTED → COMPLETED` 전이만 허용하고 이미 완료된 Entity의 반복 완료는 상태 전이 예외로 거절한다. Kafka 중복 명령에 대한 멱등성은 Entity 메서드를 반복 호출해서 처리하지 않고 Settlement Service가 requestId로 기존 완료 거래를 조회해 변경 없이 정상 반환하는 방식으로 분리한다.

## Settlement 정상 이체 트랜잭션

SettlementService는 `TransferCommandHandler`를 구현하고 공개 `handle()` 메서드 전체를 하나의 Spring 쓰기 트랜잭션으로 실행한다. 두 계좌는 이체 방향과 무관하게 ID 오름차순으로 `findByIdForUpdate`를 호출해 잠금 순서를 통일하고 교착상태 가능성을 줄인 뒤, 명령의 ID를 기준으로 출금·입금 역할을 다시 매핑한다.

잠긴 영속 Account에는 `withdraw()`와 `deposit()`만 호출하고 별도 `save()`를 사용하지 않으며, 새 AccountTransfer를 생성해 완료 전이한 뒤 `saveAndFlush()`한다. 잔액 변경이나 거래 저장 중 예외가 발생하면 같은 트랜잭션에서 모두 rollback된다. Testcontainers 통합 테스트에서는 실제 Consumer와 연결했으며, 로컬·운영 Consumer는 Retry·DLT가 추가되기 전까지 기본 비활성화 상태를 유지한다.

잠금 대기나 비정상적으로 긴 DB 작업이 Consumer 스레드를 무기한 점유하지 않도록 Settlement 트랜잭션 timeout을 설정으로 관리하며 기본값은 10초다. timeout으로 실패한 처리도 정상 완료로 간주하지 않고 전체 rollback한 뒤 Consumer 오류 경계로 전파한다.

## TransferCompletedEvent 계약과 발행 경계

완료 이벤트는 JPA Entity를 직접 전달하지 않고 `eventId`, `eventVersion=1`, `transferId`, `requestId`, 두 계좌 ID, 금액과 완료 시각만 담는 불변 record로 정의한다. 정상 신규 이체는 완료 거래를 `saveAndFlush()`한 뒤 같은 Settlement 트랜잭션 안에서 이벤트를 한 번 발행하며, 완료된 중복 명령과 발행 이전 실패에서는 이벤트를 발행하지 않는다.

`ApplicationEventPublisher.publishEvent()` 호출 자체는 DB commit 완료를 의미하지 않는다. Listener는 `@TransactionalEventListener(phase = AFTER_COMMIT)`를 사용하고 트랜잭션 밖 발행에는 실행되지 않는 기본 `fallbackExecution=false`를 유지한다. 따라서 Settlement 트랜잭션 안에서는 실행되지 않고 commit 성공 후에만 실행되며 rollback 시에는 실행되지 않는다.

7-3에서는 Listener가 별도 Bean인 `TransferPostCommitService`로 위임한다. 서비스의 공개 진입점은 `REQUIRES_NEW`, `readOnly=true` 트랜잭션을 시작하고 commit된 AccountTransfer를 ID로 재조회한다. 거래가 완료 상태이고 완료 시각이 있으며 요청 ID·두 계좌 ID·금액이 이벤트와 같은지 확인하므로, 새 트랜잭션 경계만 선언한 의미 없는 placeholder가 아니라 이후 FDS가 사용할 commit 결과를 검증하는 역할을 갖는다.

후속 처리에서 `RuntimeException`이 발생하면 Listener는 eventId와 transferId를 문맥으로 추가하고 예외를 기록한 뒤 다시 던지지 않는다. 서비스 트랜잭션 밖에서 잡으므로 새 트랜잭션의 rollback이 먼저 끝난다. 이 catch의 목적은 업무 식별자를 포함한 실패 기록과 애플리케이션 차원의 후속 실패 처리 책임을 명시하는 것이다. 현재는 실패 상태를 저장하거나 재시도하지 않는다.

2026-09-11 정정: 현재 Spring의 일반 트랜잭션 경로에서 `@TransactionalEventListener(AFTER_COMMIT)`는 `TransactionSynchronization.afterCompletion(STATUS_COMMITTED)`으로 실행된다. 그 호출 경계는 예외를 잡아 로그로 기록한다. 직접 등록한 `TransactionSynchronization.afterCommit()`의 예외 전파와 혼동해, Listener catch가 없으면 반드시 Consumer까지 예외가 전파되어 ACK가 실패한다고 설명하지 않는다. 동기 Listener의 지연이 ACK와 다음 메시지 처리를 늦추는 문제는 별도로 남는다.

확인 근거는 프로젝트가 사용하는 Spring Boot 3.5.16의 기본 Spring Framework 6.2.19 소스다.

- [Spring Boot 3.5.16 버전 정의](https://github.com/spring-projects/spring-boot/blob/v3.5.16/gradle.properties): `springFrameworkVersion=6.2.19`
- [TransactionalApplicationListenerSynchronization](https://github.com/spring-projects/spring-framework/blob/v6.2.19/spring-tx/src/main/java/org/springframework/transaction/event/TransactionalApplicationListenerSynchronization.java): 일반 트랜잭션용 `PlatformSynchronization.afterCompletion`에서 AFTER_COMMIT 이벤트 실행
- [TransactionSynchronizationUtils](https://github.com/spring-projects/spring-framework/blob/v6.2.19/spring-tx/src/main/java/org/springframework/transaction/support/TransactionSynchronizationUtils.java): `invokeAfterCompletion`에서 콜백 예외를 잡아 기록

7-4에서는 별도의 유사 테스트를 늘리지 않고 기존 실제 Kafka Consumer 정상 경로 테스트를 후속 처리 실패 시나리오로 강화한다. `TransferPostCommitService` mock이 예외를 던지게 한 뒤에도 AccountTransfer가 `COMPLETED`·FDS `PENDING`이고 출금·입금 잔액이 반영되며, `settlement` Consumer Group의 committed offset이 `1`이고 후속 서비스가 정확히 한 번 호출되는지 한 흐름에서 확인한다. 운영 코드는 바꾸지 않는다. 7-5에서 이 통합 테스트와 전체 회귀 빌드가 모두 통과한 뒤 7단계를 완료로 판단했다.

이 테스트는 현재 구성의 최종 결과를 검증한다. catch를 제거한 비교 실험이 아니므로 catch가 ACK 유지의 필수 조건임을 입증하지 않는다. 위 정정은 구현 실패나 기존 테스트 실패를 뜻하지 않으며, 테스트가 보장하는 사실과 설계 이유의 인과 설명을 구분하기 위한 것이다.

현재 후속 처리는 읽기와 이벤트 일치 검증만 수행하며 FDS 상태를 변경하지 않는다. Redis 규칙·FraudAlert 저장과 FDS 처리 상태 전이는 해당 기능 단계에서 구현하고, 그때 필요한 PostgreSQL 쓰기는 Settlement 트랜잭션에 기대지 않고 별도의 새 쓰기 트랜잭션으로 실행한다. Redis와 PostgreSQL 작업을 하나의 원자적 트랜잭션이라고 간주하지 않는다.

## Settlement requestId 멱등성

Settlement는 처리 시작 전 requestId로 기존 거래를 조회하고, 기존 거래가 있으면 출금 계좌·입금 계좌·금액을 모두 비교한다. 동일 payload의 `COMPLETED` 거래는 Kafka 재전달로 간주해 계좌 잠금과 잔액 변경 없이 정상 반환하고, 같은 requestId에 다른 payload가 연결되면 충돌 예외로 거절한다. 동일 payload라도 완료되지 않은 상태를 성공 중복으로 취급하지 않는다.

동시에 조회한 두 트랜잭션이 모두 기존 거래가 없다고 판단할 수 있으므로, 계좌 잠금을 획득한 뒤 requestId를 다시 조회해 잠금 대기 중 먼저 완료된 거래를 확인한다. 서로 다른 계좌를 사용하는 동일 requestId 경쟁처럼 계좌 잠금으로 직렬화되지 않는 경우의 최종 방어는 DB `account_transfer.request_id` UNIQUE 제약에 맡기며, 제약 위반 트랜잭션의 잔액 변경도 함께 rollback된다.

## Settlement 실패와 rollback

계좌 미존재, 잔액 부족, 입금 검증 실패와 저장 실패는 Settlement 트랜잭션 안에서 잡아 정상 반환하지 않고 호출 경계로 전파한다. Spring의 기본 rollback 대상인 런타임 예외가 밖으로 전달되어야 출금·입금과 AccountTransfer 저장이 모두 원자적으로 취소되고, Kafka Consumer도 실패 명령의 offset을 성공으로 acknowledge하지 않는다.

실패한 AccountTransfer나 AuditLog를 같은 트랜잭션 안에 기록하면 원래 변경과 함께 rollback된다. 반대로 예외를 잡고 정상 반환하면 부분 출금이 commit될 위험이 있으므로 현재 단계에서는 실패 이력을 저장하지 않는다. 영구 비즈니스 오류 분류, 별도 트랜잭션의 감사 기록, 재시도와 DLT 이동 및 최종 acknowledge 정책은 8단계에서 하나의 실패 처리 경계로 설계한다.

단위 테스트는 계좌 미존재·잔액 부족·입금 실패 시 후속 호출과 거래 저장이 중단되는지 확인한다. Testcontainers PostgreSQL 통합 테스트는 잔액 부족과 출금 후 입금 실패 모두에서 두 계좌 잔액이 원래 값으로 유지되고 거래가 생성되지 않는지 재조회해 실제 rollback을 검증한다.

## Settlement 동시성 검증

동시성 테스트는 테스트 메서드의 단일 트랜잭션을 사용하지 않고 고정 크기 스레드 풀에서 SettlementService를 동시에 호출해 각 작업이 독립된 Spring 트랜잭션으로 실행되도록 한다. 두 작업은 CountDownLatch로 시작 시점을 맞추고 Future에 제한 시간을 적용해 교착상태가 무한 대기로 숨지 않게 한다.

같은 출금 계좌에서 서로 다른 대상 계좌로 동시에 이체한 결과 출금 잔액이 두 금액을 모두 반영하고 전체 잔액과 완료 거래 두 건이 보존됨을 확인했다. 반대 방향 이체도 두 트랜잭션이 모두 작은 계좌 ID부터 잠그므로 제한 시간 안에 교착상태 없이 끝나며, 최종 잔액 합계가 유지됨을 실제 PostgreSQL에서 검증했다.

추가로 동일 requestId·동일 payload를 동시에 처리해 잔액과 거래가 한 번만 반영되는지 확인한다. 서로 겹치지 않는 계좌 쌍이 같은 requestId에 서로 다른 payload로 경쟁하는 경우에는 `account_transfer`의 PostgreSQL `SHARE` 테이블 잠금으로 두 트랜잭션이 INSERT까지 도달했음을 강제한 뒤, DB UNIQUE 제약에서 패한 트랜잭션의 잔액까지 rollback되는지 검증한다. 비관적 잠금 테스트는 단순한 시작 시점 동기화에 그치지 않고 PostgreSQL `pg_blocking_pids`로 한 트랜잭션이 실제 row lock을 기다리는 상태임을 확인한다.

## PostgreSQL 통합 테스트

H2로 대체하지 않고 Testcontainers PostgreSQL에서 Flyway, Hibernate schema validate, UNIQUE·CHECK, JSONB와 비관적 잠금 조회를 검증한다. Entity 생성 검증이 잘못된 값을 먼저 차단하는 DB CHECK 테스트는 `JdbcTemplate`로 SQL을 직접 실행해 데이터베이스 제약 자체를 확인한다. 실제 두 트랜잭션의 잠금 직렬화, lost update 방지와 반대 방향 이체의 교착상태 회피도 Settlement 동시성 통합 테스트로 검증한다.

테스트 클래스마다 별도 컨테이너를 만들지 않고 Spring 테스트 Bean으로 PostgreSQL Container를 관리해 동일한 Context를 사용하는 테스트가 컨테이너와 커넥션 풀을 공유하도록 한다.

통합 테스트의 KafkaContainer는 코드에서 명시한 `confluentinc/cp-kafka:7.6.1` 이미지를 사용하고, 로컬 Compose는 Apache Kafka 3.9.0 KRaft를 사용한다. 테스트는 메시지 계약·offset·Consumer와 Settlement 경계를 검증하지만 두 배포 이미지의 완전한 동일성을 보장하지 않으므로, 향후 Apache Kafka Testcontainer 전환을 별도로 검토한다.

## 향후 핵심 설계 원칙

아래 원칙은 이후 기능 구현 시 유지한다.

- 이체의 원자성은 동일 PostgreSQL 데이터베이스의 트랜잭션과 비관적 잠금으로 보장한다.
- Kafka는 비동기 이체 명령 수신 경계에 사용하며, at-least-once 전달을 `requestId` UNIQUE 제약 기반 멱등성으로 처리한다.
- Settlement와 동일 JVM의 FDS 연결에는 DB commit 이후 Spring `AFTER_COMMIT` 이벤트를 사용한다.
- Redis는 분산 락이 아니라 FDS Sliding Window 집계에만 사용한다.
