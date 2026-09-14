# 4단계 복습 및 면접 가이드 — Account API

- 작성일: 2026-09-13
- 검토 기준 커밋: `34a5869` (`docs: clarify roadmap, handoff, and stage 1-7 review findings`)
- 현재 7단계 완료 시점 코드로 4단계 주제를 복습한다. 계좌번호 UNIQUE 예외의 세분화와 실제 동시 생성 테스트 등 후속 안정화 변경도 포함하며, 모두 최초 4단계 구현이었다고 설명하지 않는다.
- 이번 작업은 문서 작성이며 컴파일·단위 테스트·Testcontainers·전체 빌드를 실행하지 않았다. 실행 이력은 [진행 상태](PROGRESS.md)를 따른다.

## 1. 목표와 현재 API 흐름

4단계는 계좌 생성과 단건 조회를 HTTP 계약으로 제공하고, 입력 검증·업무 처리·응답 변환의 책임을 나누는 단계다.

```text
POST /api/accounts
→ CreateAccountRequest 검증
→ AccountService 쓰기 트랜잭션
→ 계좌번호 정규화·도메인 검증·중복 사전 조회
→ saveAndFlush·AccountResponse 변환
→ 트랜잭션 commit 이후 Controller에 반환
→ 201 Created + Location

GET /api/accounts/{accountId}
→ 경로 형식·양수 검증
→ 읽기 전용 Service에서 일반 findById
→ AccountResponse 또는 계좌 미존재 예외
```

계약은 [API 명세](API_SPEC.md), HTTP 처리는 [AccountController](../src/main/java/com/example/realtime/account/controller/AccountController.java), 업무 경계는 [AccountService](../src/main/java/com/example/realtime/account/service/AccountService.java)에서 확인한다. 현재 조회 대상 계좌의 소유자를 인증·인가하지 않는다.

## 2. 예상 면접 질문과 코드 기반 답변

### 질문 1. 요청과 응답에 Entity 대신 DTO record를 사용한 이유는 무엇인가요?

모범 답변:

> 저장 모델과 공개 API 계약을 분리하려고 `CreateAccountRequest`와 `AccountResponse`를 사용했습니다. 요청에는 계좌번호와 초기 잔액만 받고 응답에는 ID, 계좌번호, 잔액과 시각만 담습니다. Entity의 필드나 연관관계를 바꾸더라도 API 노출 여부를 별도로 결정할 수 있습니다.

꼬리 질문: record를 사용하면 입력 검증도 자동으로 되는 건가요?

> 아닙니다. record는 값 전달 구조이고 Bean Validation 실행은 별개입니다. Controller의 `@Valid @RequestBody`가 DTO 제약을 검사하며, DTO 테스트도 Validator를 명시적으로 호출합니다. 서비스에서 직접 생성한 DTO가 자동 검증된다고 가정하지 않습니다.

근거: [CreateAccountRequest](../src/main/java/com/example/realtime/account/dto/CreateAccountRequest.java), [AccountResponse](../src/main/java/com/example/realtime/account/dto/AccountResponse.java), [AccountController](../src/main/java/com/example/realtime/account/controller/AccountController.java).

### 질문 2. Controller와 Service는 어떤 책임을 나누나요?

모범 답변:

> Controller는 요청 검증, 경로와 상태 코드, Location 헤더를 다룹니다. Service는 계좌번호 정규화, 중복 확인, 저장·조회와 트랜잭션을 담당합니다. 계좌 생성 불변식은 다시 `Account.create()`에서 검사합니다. 그래서 HTTP 코드에 업무 처리가 몰리지 않도록 했습니다.

꼬리 질문: 예외를 Controller마다 처리하지 않은 이유는 무엇인가요?

> 공통 오류 형식을 유지하려고 전역 예외 처리기로 모았습니다. 다만 공통화만으로 모든 HTTP 예외가 올바르게 처리되는 것은 아닙니다. 현재 넓은 catch-all의 MVC 오류 변환 문제는 후속 리뷰에 미해결로 기록되어 있습니다.

근거: [AccountController](../src/main/java/com/example/realtime/account/controller/AccountController.java), [AccountService](../src/main/java/com/example/realtime/account/service/AccountService.java), [GlobalExceptionHandler](../src/main/java/com/example/realtime/common/web/GlobalExceptionHandler.java).

### 질문 3. 생성 응답을 왜 201과 Location으로 반환하나요?

모범 답변:

> 계좌 생성은 Service의 저장 트랜잭션이 성공한 뒤 생성된 계좌를 반환하는 동기 API입니다. Controller는 `ResponseEntity.created(location)`으로 `201 Created`와 `/api/accounts/{id}`를 반환합니다. 클라이언트는 그 주소로 단건 조회할 수 있습니다.

꼬리 질문: 이체 API의 202와 무엇이 다른가요?

> 계좌 생성은 계좌가 DB에 생성된 결과입니다. 이체 요청의 `202 Accepted`는 Kafka가 명령 접수를 확인한 결과이고 이체 완료는 아닙니다. 처리 시점과 보장 범위가 달라 성공 상태도 구분합니다.

근거: [AccountController](../src/main/java/com/example/realtime/account/controller/AccountController.java), [Location 검증 테스트](../src/test/java/com/example/realtime/account/controller/AccountControllerTest.java)의 `createsAccount`, [API 명세](API_SPEC.md).

### 질문 4. 계좌번호의 공백 제거와 검증 순서는 어떻게 되나요?

모범 답변:

> HTTP 경계에서 공백 문자열과 50자를 넘는 입력을 먼저 검사합니다. Service는 `strip()`으로 앞뒤 공백을 제거하고 그 값을 Entity 생성, 사전 중복 조회와 저장에 동일하게 사용합니다. 그래서 앞뒤 공백 유무만 다른 계좌번호가 별도 계좌로 생성되는 것을 방지합니다.

꼬리 질문: 공백을 빼면 50자인 입력은 모두 허용되나요?

> HTTP의 `@Size`는 정규화 전 DTO를 검사하므로 원문이 50자를 넘으면 거절됩니다. 현재는 은행별 번호 길이나 하이픈 형식까지 강제하지 않습니다. 정규화 범위를 바꾸려면 API 계약과 검증 순서를 함께 수정해야 합니다.

근거: [요청 제약](../src/main/java/com/example/realtime/account/dto/CreateAccountRequest.java), [정규화 코드](../src/main/java/com/example/realtime/account/service/AccountService.java), [정규화 테스트](../src/test/java/com/example/realtime/account/service/AccountServiceTest.java)의 `createsAccountWithNormalizedAccountNumber`.

### 질문 5. 중복 사전 조회가 있는데도 DB UNIQUE가 필요한 이유는 무엇인가요?

모범 답변:

> 동시에 들어온 두 요청이 모두 중복 사전 조회를 통과할 수 있기 때문입니다. 사전 조회는 이미 존재하는 계좌를 빠르게 업무 오류로 안내하고, 최종 중복 방어는 DB의 `uk_account_account_number` UNIQUE가 맡습니다. 조회와 INSERT 사이의 경쟁을 사전 조회만으로 없앨 수는 없습니다.

꼬리 질문: 실제 경쟁이 있었다는 것을 테스트에서 어떻게 확인했나요?

> 후속 안정화 통합 테스트는 PostgreSQL SHARE 테이블 잠금으로 두 INSERT를 대기시키고 `pg_blocking_pids`로 두 요청이 대기하는 것을 확인한 뒤 잠금을 풉니다. 결과가 계좌 하나, 성공 하나와 중복 예외 하나인지 확인하고 패자의 SQLState `23505`와 제약 이름도 검사합니다.

근거: [AccountService](../src/main/java/com/example/realtime/account/service/AccountService.java), [AccountServiceConcurrencyIntegrationTest](../src/test/java/com/example/realtime/account/service/AccountServiceConcurrencyIntegrationTest.java).

### 질문 6. save 대신 saveAndFlush를 사용한 이유는 무엇인가요?

모범 답변:

> 저장 SQL과 제약조건 위반을 Service의 예외 변환 구간에서 확인하려고 사용했습니다. 계좌번호 UNIQUE 위반이면 업무 예외로 바꿉니다. `saveAndFlush()`가 반환됐다고 commit된 것은 아니고 Service의 트랜잭션이 성공적으로 종료되어야 결과가 확정됩니다.

꼬리 질문: ID를 받으려면 반드시 saveAndFlush여야 하나요?

> 그렇게 단정하지 않습니다. 현재는 IDENTITY 전략이라 ID 확보와 INSERT 시점에도 그 전략이 영향을 줍니다. 여기서는 flush를 명시해 저장 경계를 드러내는 선택을 했다고 설명합니다. 모든 저장에 반복 flush를 사용하면 묶음 처리의 이점을 줄일 수 있습니다.

근거: [AccountService 저장 구간](../src/main/java/com/example/realtime/account/service/AccountService.java), [Account IDENTITY 매핑](../src/main/java/com/example/realtime/account/domain/Account.java).

### 질문 7. DataIntegrityViolationException을 모두 중복 오류로 바꾸면 안 되나요?

모범 답변:

> 해당 예외에는 UNIQUE뿐 아니라 CHECK 등 다른 무결성 위반도 포함될 수 있습니다. 현재 Service는 원인 체인에서 Hibernate의 제약 이름이 `uk_account_account_number`인 경우에만 중복 업무 예외로 바꿉니다. 나머지는 원래 예외를 전파해 잘못된 `409`로 원인을 숨기지 않습니다.

꼬리 질문: 이 방식의 비용은 무엇인가요?

> DB 제약 이름과 Hibernate 예외 구조에 의존합니다. 마이그레이션에서 제약 이름을 바꾸면 변환 코드와 테스트도 확인해야 합니다. 그래서 단위 테스트의 다른 제약 위반 보존과 실제 PostgreSQL 경쟁에서의 변환을 함께 검증합니다.

근거: [AccountService 예외 분류](../src/main/java/com/example/realtime/account/service/AccountService.java), [AccountServiceTest](../src/test/java/com/example/realtime/account/service/AccountServiceTest.java)의 `convertsDatabaseUniqueViolationToDuplicateAccountNumberException`, `propagatesOtherDatabaseIntegrityViolationWithoutConvertingIt`.

### 질문 8. 단건 조회에 readOnly를 사용하고 비관적 잠금은 사용하지 않은 이유는 무엇인가요?

모범 답변:

> 조회 메서드는 값을 변경하지 않는다는 의도를 `@Transactional(readOnly = true)`로 표현하고 일반 `findById`를 호출합니다. 단순 조회마다 쓰기 잠금을 잡으면 다른 요청의 잔액 변경을 불필요하게 기다리게 만들 수 있습니다. 실제 이체는 별도의 `findByIdForUpdate`와 쓰기 트랜잭션을 사용합니다.

꼬리 질문: 조회한 잔액이 이후 이체에서도 그대로 유지되나요?

> 아닙니다. 응답은 조회 당시의 상태이며 이후 동시 이체로 바뀔 수 있습니다. 잔액 충분 여부와 변경은 Settlement의 잠금 트랜잭션 안에서 다시 판단해야 합니다. readOnly를 사용했다는 사실만으로 잔액 예약이나 이후 시점의 값까지 보장하지 않습니다.

근거: [AccountService.getAccount](../src/main/java/com/example/realtime/account/service/AccountService.java), [AccountRepository](../src/main/java/com/example/realtime/account/repository/AccountRepository.java).

### 질문 9. 전역 예외 처리의 현재 보장 범위와 남은 문제는 무엇인가요?

모범 답변:

> 명시적으로 처리한 입력 오류는 400, 계좌 미존재는 404, 계좌번호 중복은 409로 응답합니다. 예상하지 못한 오류는 내부 상세를 숨긴 500으로 반환합니다. 다만 현재 `@ExceptionHandler(Exception.class)`가 별도 분류하지 않은 MVC 예외도 잡을 수 있어 지원하지 않는 메서드·Content-Type·존재하지 않는 경로의 405·415·404가 500으로 변환되는 문제가 후속 리뷰에 남아 있습니다.

꼬리 질문: 어떻게 보완하고 검증할 계획인가요?

> 프레임워크의 HTTP 상태와 필요한 헤더를 유지하도록 예외 경계를 정리하고, 실제 잘못된 메서드·미디어 타입·경로 요청을 MockMvc로 재현해야 합니다. 업무상 계좌 미존재 404 테스트가 통과한 것과 모든 미존재 경로의 404가 보장되는 것은 다릅니다. 이번 문서 작업에서 이 문제를 수정하거나 재현하지는 않았습니다.

근거: [GlobalExceptionHandler](../src/main/java/com/example/realtime/common/web/GlobalExceptionHandler.java), [현재 HTTP 테스트](../src/test/java/com/example/realtime/account/controller/AccountControllerTest.java), [후속 리뷰](PROGRESS.md)의 1~7단계 후속 리뷰 절.

### 질문 10. DTO·Service·Controller·통합 테스트는 무엇을 나눠 검증하나요?

모범 답변:

> DTO 테스트는 Validator로 입력 제약을 검사합니다. Service 테스트는 Repository를 mock하여 정규화·업무 분기·예외 변환을 확인합니다. MockMvc 테스트는 Service를 mock하고 JSON, validation, 상태와 Location을 확인합니다. 실제 DB 제약과 동시 중복 생성은 PostgreSQL 통합 테스트에서 검증합니다.

꼬리 질문: 단위 테스트에서 saveAndFlush 호출을 확인하면 commit도 검증된 건가요?

> 아닙니다. mock은 DB나 Spring 트랜잭션을 실행하지 않습니다. HTTP 슬라이스 역시 Service가 mock이므로 실제 저장 성공의 증거가 아닙니다. 테스트별로 확인하는 경계를 설명하고 실제 DB 결과가 필요한 주장은 통합 테스트를 근거로 제시합니다.

근거: [DTO 테스트](../src/test/java/com/example/realtime/account/dto/CreateAccountRequestTest.java), [Service 테스트](../src/test/java/com/example/realtime/account/service/AccountServiceTest.java), [Controller 테스트](../src/test/java/com/example/realtime/account/controller/AccountControllerTest.java), [동시 생성 통합 테스트](../src/test/java/com/example/realtime/account/service/AccountServiceConcurrencyIntegrationTest.java).

## 3. 검증 근거와 재현 방법

| 검증 계층 | 현재 코드에서 확인하는 시나리오 | 보장하지 않는 범위 |
| --- | --- | --- |
| DTO | 정상값, 공백·길이, 잔액 null·음수·정밀도 | 모든 raw JSON 역직렬화 동작 |
| Service 단위 | 정규화, 사전 중복, 제약 이름별 예외, 조회·미존재 | 실제 SQL과 commit |
| MockMvc | 201·Location, 정상 조회, 입력 400, 업무 404·409, 내부 상세 없는 500 | 실제 DB 저장, 현재 누락된 405·415·경로 404 |
| PostgreSQL 통합 | 동시 생성 한 건 성공, 실제 UNIQUE 패자의 중복 예외 변환 | 운영 부하 처리량, 모든 DB 장애와 네트워크 실패 |

JDK 21 환경에서 관련 빠른 테스트를 재현하는 명령이다.

```powershell
.\gradlew.bat test --tests com.example.realtime.account.dto.CreateAccountRequestTest --tests com.example.realtime.account.service.AccountServiceTest --tests com.example.realtime.account.controller.AccountControllerTest
```

실제 DB 경쟁을 확인하려면 Docker Engine이 준비된 환경에서 다음 명령을 사용한다.

```powershell
.\gradlew.bat test --tests com.example.realtime.account.service.AccountServiceConcurrencyIntegrationTest
```

위 명령은 이번 문서 작성에서 실행하지 않았다. [진행 상태](PROGRESS.md)에는 Account 단위·HTTP 테스트, 후속 동시 생성 검증과 2026-09-09 전체 126개 테스트 통과 기록이 있다. 현재 테스트 소스와 당시 실행 결과를 이번 작업의 통과 결과로 바꾸어 기록하지 않는다.

## 4. 대안·선택 비용과 현재 한계

| 결정 | 선택 이유 | 비용과 대안 |
| --- | --- | --- |
| DTO로 계약 분리 | API 필드 노출과 저장 모델 변경을 구분 | 변환 코드가 추가됨; Entity 직접 응답은 간단하지만 계약이 저장 모델에 결합됨 |
| 사전 조회 + DB UNIQUE | 이미 있는 중복을 빠르게 안내하고 동시 경쟁도 방어 | 추가 SELECT 비용; INSERT 후 UNIQUE 변환만 사용하는 대안도 가능 |
| 제약 이름별 예외 변환 | 다른 무결성 오류를 중복으로 오인하지 않음 | 스키마 이름·예외 구조와의 결합을 테스트로 관리해야 함 |
| 전역 오류 DTO | HTTP 오류 응답 형식 일관성 | MVC 기본 상태까지 덮어쓰지 않도록 예외 분류 보완 필요 |
| 읽기와 잠금 조회 분리 | 단건 조회의 불필요한 쓰기 잠금 방지 | 조회 후 값이 바뀔 수 있음을 계약과 업무 처리에서 고려해야 함 |

현재 범위는 계좌 생성·단건 조회다. 목록·수정·삭제·잔액 직접 변경 API와 인증·인가는 구현하지 않았다. 초기 잔액을 입력받는 학습 API이며 실제 금융기관의 계좌 개설·자금 유입 검증을 재현했다고 설명하지 않는다. 응답에서 내부 예외를 숨긴다는 사실도 로그의 모든 민감정보가 제거됐다는 증거는 아니다.

현재 HTTP 예외의 catch-all 문제는 미해결이다. 보완할 때 입력 계약뿐 아니라 지원하지 않는 HTTP 요청의 상태와 헤더까지 검증해야 한다. 보안·관측성 등 향후 결정 사항은 [프로젝트 개요](PROJECT_OVERVIEW.md)의 단계별 완료 기준을 따른다.

## 5. 1~2분 설명 예시

> 4단계에서는 계좌 생성과 단건 조회 API를 구현했습니다. 요청·응답은 Entity와 분리한 record DTO로 정의했고 Controller는 HTTP 검증과 상태 조립, Service는 정규화와 저장·조회, Account는 생성 불변식을 담당하도록 나눴습니다. 생성이 성공하면 201과 조회 가능한 Location을 반환합니다.
>
> 중복 계좌번호는 앞뒤 공백을 제거한 값으로 먼저 조회하지만 동시 요청 두 건이 모두 통과할 수 있습니다. 그래서 DB UNIQUE를 최종 방어로 사용하고 saveAndFlush 구간에서 그 제약 위반만 중복 업무 예외로 변환합니다. 후속 안정화에서는 모든 무결성 예외를 중복으로 취급하지 않도록 제약 이름을 확인했고, 실제 PostgreSQL에서 두 요청이 사전 조회를 통과한 경쟁 상황도 테스트하도록 보완했습니다.
>
> DTO validation, Service 분기와 HTTP 응답은 각각 빠른 테스트로 나누고 DB 경쟁은 통합 테스트로 확인합니다. 단위 테스트의 mock 호출을 실제 commit의 증거로 제시하지는 않습니다. 현재는 인증·인가가 없는 학습용 API이고, 전역 예외 처리기가 일부 MVC의 4xx를 500으로 바꿀 수 있다는 후속 리뷰도 미해결로 남아 있습니다. 이 한계까지 포함해 현재 구현과 향후 보완을 구분해서 설명하겠습니다.
