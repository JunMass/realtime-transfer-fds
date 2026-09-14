# 3단계 복습 및 면접 가이드 — DB 스키마와 JPA

- 작성일: 2026-09-13
- 검토 기준 커밋: `34a5869` (`docs: clarify roadmap, handoff, and stage 1-7 review findings`)
- 현재 7단계 완료 및 그 이전 안정화 작업까지 반영된 코드를 3단계 주제별로 복습한 문서다. 현재 Entity의 출금·입금·완료 메서드 등 후속 단계 변경까지 최초 3단계에서 구현했다고 설명하지 않는다.
- 이번 작업은 문서 작성이며 컴파일·단위 테스트·Testcontainers·전체 빌드를 실행하지 않았다. 과거 실행 결과는 [진행 상태](PROGRESS.md)의 최근 검증을 기준으로 한다.

## 1. 목표와 구현 근거

3단계의 목표는 계좌와 거래를 PostgreSQL에 저장할 기반을 만들고, DB 제약조건과 JPA 매핑이 맞는지 확인하는 것이다. 저장 구조를 만들었다는 사실과 그 구조를 사용하는 업무 흐름을 완성했다는 사실을 구분한다.

| 확인할 대상 | 구현 근거 | 핵심 내용 |
| --- | --- | --- |
| 초기 스키마 | [Flyway V1](../src/main/resources/db/migration/V1__create_initial_schema.sql) | 네 테이블, PK·FK·UNIQUE·CHECK와 조회 인덱스 |
| 스키마 관리 | [application.yml](../src/main/resources/application.yml) | Flyway 활성화, Hibernate `ddl-auto=validate`, `open-in-view=false` |
| 계좌와 금액 | [Account](../src/main/java/com/example/realtime/account/domain/Account.java), [MoneyValidator](../src/main/java/com/example/realtime/common/domain/MoneyValidator.java) | `BigDecimal`, 생성 검증, 공개 setter 없는 모델 |
| 거래 | [AccountTransfer](../src/main/java/com/example/realtime/transfer/domain/AccountTransfer.java) | 요청 UUID, 두 계좌 참조, 이체·FDS 상태 분리 |
| 탐지·감사 저장 기반 | [FraudAlert](../src/main/java/com/example/realtime/fraud/domain/FraudAlert.java), [AuditLog](../src/main/java/com/example/realtime/audit/domain/AuditLog.java) | JSONB 판단 근거, 규칙별 UNIQUE, 선택적인 감사 거래 참조 |
| 조회 의도 | [AccountRepository](../src/main/java/com/example/realtime/account/repository/AccountRepository.java), [AccountTransferRepository](../src/main/java/com/example/realtime/transfer/repository/AccountTransferRepository.java), [FraudAlertRepository](../src/main/java/com/example/realtime/fraud/repository/FraudAlertRepository.java) | 일반 조회와 잠금 조회, 업무 식별자 조회 분리 |

`FraudAlert`와 `AuditLog`의 Entity·Repository가 존재하지만 실제 Redis 규칙 평가, Slack 전송, Kafka 실패 감사 기록은 아직 구현하지 않았다. `fdsStatus` 컬럼과 인덱스가 있다고 보정 스케줄러까지 동작하는 것도 아니다.

## 2. 예상 면접 질문과 코드 기반 답변

### 질문 1. 왜 Hibernate 자동 생성 대신 Flyway와 validate를 함께 사용했나요?

모범 답변:

> 테이블 변경을 버전이 있는 SQL로 관리하려고 Flyway를 사용했습니다. V1에는 CHECK, FK 삭제 정책, JSONB처럼 DB에서 중요한 계약을 명시했습니다. Hibernate는 `validate`로 Entity 매핑과 기존 스키마의 불일치를 확인하도록 했습니다. 따라서 애플리케이션 기동이 임의로 스키마를 수정하는 구조는 아닙니다.

꼬리 질문: validate가 성공하면 모든 DB 제약조건도 검증된 건가요?

> 아닙니다. 매핑 검증과 업무 제약의 실제 동작 검증을 구분합니다. UNIQUE·CHECK와 JSONB 왕복 저장은 `DatabaseIntegrationTest`에서 별도로 확인합니다. 이미 적용한 스키마의 후속 변경은 새 마이그레이션으로 관리하는 방향입니다.

근거: [설정](../src/main/resources/application.yml), [V1 SQL](../src/main/resources/db/migration/V1__create_initial_schema.sql), [DB 통합 테스트](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java).

### 질문 2. 금액을 왜 BigDecimal과 NUMERIC(19, 2)로 표현했나요?

모범 답변:

> 금액을 십진수로 계산하고 DB와 같은 범위를 적용하려고 선택했습니다. `NUMERIC(19, 2)`에 맞춰 정수부 17자리와 소수부 2자리를 제한합니다. `MoneyValidator`는 유효 소수 자릿수를 검사하므로 `100.1200`은 허용하고 `100.001`은 거절합니다. 입력을 임의로 반올림해서 이체 금액을 바꾸지는 않습니다.

꼬리 질문: DB 타입만으로 소수 셋째 자리 입력을 막을 수 없나요?

> PostgreSQL의 해당 NUMERIC 타입은 저장할 때 반올림할 수 있어 애플리케이션에서 먼저 거절해야 합니다. 도메인 검증은 값의 변경을 막고, DB 제약조건은 저장 데이터의 최종 경계를 담당합니다. 최소 화폐 단위를 정수로 저장하는 대안도 있지만 단위 변환과 허용 범위를 일관되게 관리해야 합니다.

근거: [금액 검증](../src/main/java/com/example/realtime/common/domain/MoneyValidator.java), [Account 금액 테스트](../src/test/java/com/example/realtime/account/domain/AccountTest.java), [설계 결정](DECISIONS.md)의 초기 데이터베이스 스키마 절.

### 질문 3. 도메인에서 검증하는데 DB CHECK가 또 필요한 이유는 무엇인가요?

모범 답변:

> 도메인 검증은 잘못된 객체가 업무 흐름에 들어오는 것을 빠르게 막습니다. DB CHECK는 직접 SQL이나 다른 저장 경로가 도메인을 우회해도 음수 잔액, 0 이하 이체 금액, 동일 계좌 이체를 저장하지 못하게 합니다. 두 검증은 실행되는 경계가 다릅니다.

꼬리 질문: CHECK 테스트에서 왜 Repository 대신 JdbcTemplate을 사용했나요?

> 잘못된 Entity를 만들 때 이미 예외가 나면 DB 제약조건까지 도달하지 못하기 때문입니다. 음수 잔액과 잘못된 거래를 SQL로 직접 넣어 DB가 거절하는지를 확인합니다. 이 테스트가 모든 CHECK와 FK의 조합을 검증하는 것은 아닙니다.

근거: [V1 제약조건](../src/main/resources/db/migration/V1__create_initial_schema.sql), [DatabaseIntegrationTest](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java)의 `accountBalanceMustNotBeNegative`, `transferAmountMustBePositive`, `sourceAndTargetAccountsMustBeDifferent`.

### 질문 4. requestId와 FraudAlert 복합 UNIQUE는 어떤 문제를 해결하나요?

모범 답변:

> `account_transfer.request_id` UNIQUE는 같은 업무 요청에 여러 거래 행이 생기는 것을 막는 최종 저장 제약입니다. `fraud_alert`의 `(transfer_id, rule_code)` UNIQUE는 한 거래에서 같은 규칙의 탐지 결과가 중복 저장되는 것을 막습니다. 규칙이 다르면 같은 거래에도 여러 탐지 결과를 저장할 수 있습니다.

꼬리 질문: UNIQUE만 있으면 이체와 알림이 모두 한 번만 실행되나요?

> 아닙니다. 잔액 변경까지 한 번만 반영하려면 6단계의 요청 내용 비교, 계좌 잠금, 트랜잭션 rollback이 함께 필요합니다. FraudAlert UNIQUE도 Slack 전송 횟수나 Redis 집계 중복까지 해결하지 않습니다. 해당 업무 흐름은 이후 구현 범위입니다.

근거: [거래 Repository](../src/main/java/com/example/realtime/transfer/repository/AccountTransferRepository.java), [탐지 Repository](../src/main/java/com/example/realtime/fraud/repository/FraudAlertRepository.java), [UNIQUE 통합 테스트](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java).

### 질문 5. 연관관계를 단방향 LAZY로 두고 cascade를 사용하지 않은 이유는 무엇인가요?

모범 답변:

> 거래가 두 계좌를 참조하고 탐지 결과가 거래와 계좌를 참조하는 필요한 방향만 매핑했습니다. 불필요한 연관 데이터 조회를 줄이도록 LAZY를 지정했고, 계좌 삭제가 거래·탐지·감사 기록 삭제로 이어지지 않도록 cascade 삭제를 사용하지 않았습니다. SQL의 FK에도 `ON DELETE RESTRICT`를 명시했습니다.

꼬리 질문: LAZY를 사용하면 N+1 문제가 없어지나요?

> 아닙니다. 목록을 읽으며 연관 객체를 반복 접근하면 추가 조회가 생길 수 있습니다. 현재 목록 조회 API는 없고, 향후 조회 요구에 맞춰 fetch join이나 DTO 조회 등을 검토해야 합니다. LAZY는 필요한 시점에 로딩하도록 정한 선택이지 조회 성능의 검증 결과가 아닙니다.

근거: [AccountTransfer 매핑](../src/main/java/com/example/realtime/transfer/domain/AccountTransfer.java), [FraudAlert 매핑](../src/main/java/com/example/realtime/fraud/domain/FraudAlert.java), [V1 FK](../src/main/resources/db/migration/V1__create_initial_schema.sql).

### 질문 6. 상태를 문자열 enum으로 저장한 이유와 비용은 무엇인가요?

모범 답변:

> Entity는 `EnumType.STRING`, DB는 VARCHAR와 CHECK를 사용합니다. DB에서 상태를 읽기 쉽고 enum 선언 순서를 바꿔도 기존 값의 의미가 바뀌지 않도록 했습니다. 대신 상태 이름 변경이나 추가 시 Java enum과 DB CHECK를 함께 변경해야 합니다.

꼬리 질문: CHECK가 상태 전이까지 보장하나요?

> 현재 CHECK는 허용된 문자열인지만 검사합니다. `REQUESTED`에서만 완료할 수 있다는 전이 규칙은 후속 6단계에서 추가된 `AccountTransfer.complete()`가 담당합니다. DB CHECK만으로 완료 시각과 상태의 모든 조합이나 FDS 전이가 검증되는 것은 아닙니다.

근거: [AccountTransfer](../src/main/java/com/example/realtime/transfer/domain/AccountTransfer.java), [V1 상태 CHECK](../src/main/resources/db/migration/V1__create_initial_schema.sql), [완료 전이 테스트](../src/test/java/com/example/realtime/transfer/domain/AccountTransferTest.java).

### 질문 7. FDS 판단 근거에 JSONB를 선택한 이유는 무엇인가요?

모범 답변:

> 규칙마다 횟수, 금액 합계, 임계값처럼 근거 필드가 달라질 수 있어 구조화된 객체로 저장했습니다. `FraudAlert.evidence`는 `Map<String, Object>`와 Hibernate JSON 타입으로 매핑하고, DB에서는 JSON 객체만 허용하는 CHECK를 둡니다. 거래 ID와 규칙 코드처럼 공통 식별과 제약에 필요한 값은 별도 컬럼으로 유지합니다.

꼬리 질문: JSONB면 판단 근거의 형식 검증도 모두 끝났나요?

> 현재는 객체 형태와 저장·조회가 되는지를 확인했을 뿐입니다. 규칙별 필수 필드와 버전, 민감정보 허용 범위는 실제 FDS 계약에서 정해야 합니다. JSONB 선택만으로 규칙별 스키마나 조회 성능까지 보장하지 않습니다.

근거: [FraudAlert](../src/main/java/com/example/realtime/fraud/domain/FraudAlert.java), [JSONB 왕복 테스트](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java)의 `fraudAlertEvidenceCanBeStoredAndLoadedAsJsonb`.

### 질문 8. 생성·수정 시각과 조회 인덱스는 어떻게 관리하나요?

모범 답변:

> Java에서는 `Instant`, DB에서는 `TIMESTAMP WITH TIME ZONE`으로 시점을 표현합니다. Entity의 `@PrePersist`와 `@PreUpdate`에서 시간을 기록하고, SQL의 생성·수정 시각에는 INSERT 기본값도 있습니다. 인덱스는 계좌별 거래 조회, FDS 복구 후보, 감사 요청 식별자처럼 예상 조회 조건에 맞춰 구성했습니다.

꼬리 질문: 직접 SQL로 수정해도 updatedAt이 자동 갱신되고 인덱스 성능도 보장되나요?

> 아닙니다. 현재 갱신 트리거는 없으므로 직접 SQL UPDATE는 JPA 콜백을 실행하지 않습니다. 인덱스 역시 존재 사실과 효과 측정은 다릅니다. 실제 조회 조건과 데이터 규모가 정해지면 실행 계획과 쓰기 비용을 함께 확인해야 합니다.

근거: [Account 콜백](../src/main/java/com/example/realtime/account/domain/Account.java), [V1 기본값과 인덱스](../src/main/resources/db/migration/V1__create_initial_schema.sql).

### 질문 9. 일반 findById와 findByIdForUpdate를 분리한 이유는 무엇인가요?

모범 답변:

> 단순 조회와 잔액 변경을 위한 잠금 조회의 의도를 명시하기 위해 분리했습니다. `findByIdForUpdate`에만 `PESSIMISTIC_WRITE`를 적용하고 이체의 활성 트랜잭션 안에서 사용합니다. 일반 계좌 조회까지 쓰기 잠금을 잡아 불필요하게 요청을 직렬화하지 않습니다.

꼬리 질문: lock mode 테스트가 통과하면 동시성 문제가 해결됐다고 말할 수 있나요?

> 해당 테스트는 잠금 조회가 기대한 모드로 실행되는지 확인합니다. 실제 두 트랜잭션의 경쟁, 잔액 보존, 반대 방향 이체는 후속 6단계 동시성 테스트의 근거를 따로 제시해야 합니다. 잠금 획득 순서와 대기 시간도 함께 설계해야 합니다.

근거: [AccountRepository](../src/main/java/com/example/realtime/account/repository/AccountRepository.java), [잠금 모드 테스트](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java), [후속 동시성 테스트](../src/test/java/com/example/realtime/transfer/service/SettlementConcurrencyIntegrationTest.java).

### 질문 10. DB 테스트에서 H2 대신 PostgreSQL Testcontainers를 사용한 이유는 무엇인가요?

모범 답변:

> 이 프로젝트는 PostgreSQL JSONB, 실제 제약조건, 비관적 잠금에 의존합니다. 운영 대상으로 정한 DB의 동작을 확인하기 위해 실제 PostgreSQL 컨테이너를 사용했습니다. JSONB 테스트는 저장 후 영속성 컨텍스트를 비워 객체 재사용이 아니라 DB 재조회 결과를 확인합니다.

꼬리 질문: 실제 DB를 사용하면 운영환경과 같은 검증인가요?

> 검증한 스키마와 시나리오에 대해서만 근거가 됩니다. 데이터 규모, 장애 복구, 운영 설정과 성능까지 동일하다고 주장하지 않습니다. 컨테이너 시작 비용과 Docker 의존성이 있으므로 순수 도메인 규칙은 빠른 단위 테스트로 분리합니다.

근거: [PostgreSQL 테스트 구성](../src/test/java/com/example/realtime/support/PostgreSqlTestcontainersConfiguration.java), [DatabaseIntegrationTest](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java).

## 3. 테스트 근거와 재현 방법

| 테스트 | 확인하는 사실 | 이 테스트만으로 말할 수 없는 것 |
| --- | --- | --- |
| [DatabaseIntegrationTest](../src/test/java/com/example/realtime/persistence/DatabaseIntegrationTest.java) | 계좌·요청·규칙 UNIQUE, 일부 CHECK, JSONB 왕복, 잠금 모드 | 모든 제약조건 조합, 전체 이체의 원자성, 운영 부하 성능 |
| [AccountTest](../src/test/java/com/example/realtime/account/domain/AccountTest.java) | 금액 자릿수와 후속 단계 잔액 변경 규칙 | DB rollback과 동시 업데이트 |
| [AccountTransferTest](../src/test/java/com/example/realtime/transfer/domain/AccountTransferTest.java) | 금액 정밀도와 후속 단계 완료 전이 | Kafka 재전달, FDS 상태 전이 |

JDK 21 환경에서 빠른 도메인 검증을 재현하는 명령이다. 현재 도메인 테스트에는 6단계에서 추가한 규칙도 포함되어 있다.

```powershell
.\gradlew.bat test --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.domain.AccountTransferTest
```

Docker Engine이 준비된 환경에서 DB 검증을 재현하는 명령이다.

```powershell
.\gradlew.bat test --tests com.example.realtime.persistence.DatabaseIntegrationTest
```

위 명령은 이번 문서 작성에서 실행하지 않았다. [진행 상태](PROGRESS.md)에는 과거 PostgreSQL 제약·JSONB·잠금 검증과 2026-09-09 전체 126개 테스트 통과 기록이 있다. 그 기록을 2026-09-13의 재검증으로 표현하지 않는다.

## 4. 대안·선택 비용과 현재 한계

| 결정 | 선택 이유 | 대안과 비용 |
| --- | --- | --- |
| Flyway SQL + Hibernate validate | 명시적인 DB 계약과 매핑 확인 | 자동 DDL은 초기 개발이 간단하지만 마이그레이션 검토·이력 관리 방식이 달라짐 |
| BigDecimal + NUMERIC | 십진 금액과 저장 범위 일치 | 최소 단위 정수는 단순 계산이 가능하지만 단위·변환 정책이 필요 |
| 문자열 상태 + CHECK | DB 가독성과 허용 값 제한 | enum 이름 변경 시 Java와 SQL을 함께 변경해야 함 |
| JSONB evidence | 규칙별 근거 구조 수용 | 정규화 컬럼보다 규칙별 형식 검증 책임이 애플리케이션에 더 남음 |
| 실제 PostgreSQL 테스트 | 사용 DB의 제약과 매핑 확인 | Docker 의존성과 시작 비용 때문에 모든 규칙을 통합 테스트로 만들지는 않음 |

아직 FDS 처리·실패 감사·보정 기능은 없다. 스키마의 상태와 복구 인덱스는 기반이며 완료된 기능의 증거가 아니다. 현재 스키마는 모든 상태·시각 조합을 CHECK로 강제하지 않으며, 모든 FK 삭제 동작이나 JSONB의 잘못된 형태를 회귀 테스트가 각각 검증하는 것도 아니다. 향후 상태 전이·조회 기능을 구현할 때 관련 검증을 추가한다.

## 5. 1~2분 설명 예시

> 3단계에서는 계좌 이체와 사후 탐지 기능의 저장 기반을 만들었습니다. Flyway SQL로 계좌, 거래, 탐지 결과, 감사 로그 테이블을 정의하고 Hibernate는 스키마를 변경하지 않고 매핑을 검증하도록 했습니다. 금액은 BigDecimal과 NUMERIC(19, 2)를 사용합니다. DB 반올림으로 요청 금액이 바뀌지 않도록 도메인에서 유효 소수 자릿수와 정수부 범위를 먼저 검사하고, 음수 잔액이나 동일 계좌 이체는 DB CHECK로도 막았습니다.
>
> 중복 요청에 대한 최종 저장 방어는 거래 requestId UNIQUE, 규칙별 탐지 중복은 거래 ID와 규칙 코드의 복합 UNIQUE로 구성했습니다. 다만 이 제약만으로 잔액 변경과 외부 알림이 모두 한 번만 실행되는 것은 아닙니다. 실제 이체 트랜잭션과 멱등 처리는 6단계에서 연결했습니다. 연관관계는 필요한 방향의 LAZY 참조로 한정하고 FK 삭제 정책은 RESTRICT로 두었습니다.
>
> 검증 코드는 실제 PostgreSQL Testcontainers에서 UNIQUE와 CHECK, JSONB 저장 후 재조회, 잠금 조회 모드를 확인합니다. 과거 실행 결과는 진행 문서에 기록되어 있고 이번에는 문서만 정리했습니다. FraudAlert와 AuditLog는 저장 기반이 있을 뿐 실제 FDS와 실패 감사 기능이 완료된 상태는 아니라는 점을 구분해서 설명하겠습니다.
