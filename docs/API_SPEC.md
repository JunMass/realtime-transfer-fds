# API 명세

이 문서는 현재 구현 단계에서 확정한 HTTP API 계약을 기록한다. Entity는 API에 직접 노출하지 않으며 요청과 응답은 별도의 DTO를 사용한다.

이체 결과 조회와 보안의 미결정 사항은 [프로젝트 개요 10절](PROJECT_OVERVIEW.md)에서 관리한다. 조회 계약은 10단계, 보안 범위는 12단계에서 결정 후 반영한다. 로드맵의 목표를 현재 제공되는 API로 해석하지 않는다.

## 공통 규칙

- 요청과 응답의 미디어 타입은 `application/json`이다.
- 시간은 UTC 기준 ISO 8601 문자열로 표현한다.
- 금액은 JSON number로 표현하며 정수부 최대 17자리, 소수부 최대 2자리로 제한한다.
- 오류 응답은 `code`와 `message`를 포함한다.
- 존재하지 않는 경로는 `404 NOT_FOUND`, 지원하지 않는 메서드는 `405 METHOD_NOT_ALLOWED`(`Allow` 헤더 유지), 지원하지 않는 요청 Content-Type은 `415 UNSUPPORTED_MEDIA_TYPE`를 반환한다. 내부 오류 500으로 바꾸지 않는다.
- 이체 요청의 계좌 ID는 Long 범위의 양수 JSON 정수다. `2.9`, `2.0`, `2e0`, 문자열 `"2"`는 자동 변환하지 않고 `400 INVALID_REQUEST`로 거부한다.
- 아직 인증과 인가를 적용하지 않는다.

## Account API

### 계좌 생성

`POST /api/accounts`

#### 요청

```json
{
  "accountNumber": "110-123-456789",
  "initialBalance": 100000.00
}
```

| 필드 | 타입 | 필수 | 제약조건 |
| --- | --- | --- | --- |
| `accountNumber` | string | 예 | 공백 문자열 불가, 최대 50자, 앞뒤 공백 제거 후 저장 |
| `initialBalance` | number | 예 | 0 이상, 정수부 최대 17자리, 소수부 최대 2자리 |

계좌번호에 은행별 숫자 길이나 하이픈 형식은 아직 강제하지 않는다. 동일한 `accountNumber`는 하나만 생성할 수 있다.

#### 성공 응답

`201 Created`

```http
Location: /api/accounts/1
```

```json
{
  "id": 1,
  "accountNumber": "110-123-456789",
  "balance": 100000.00,
  "createdAt": "2026-08-18T10:00:00Z",
  "updatedAt": "2026-08-18T10:00:00Z"
}
```

#### 오류 응답

| 상황 | HTTP 상태 | 오류 코드 |
| --- | --- | --- |
| 필수값 누락 또는 검증 실패 | `400 Bad Request` | `INVALID_REQUEST` |
| 이미 존재하는 계좌번호 | `409 Conflict` | `DUPLICATE_ACCOUNT_NUMBER` |

### 계좌 단건 조회

`GET /api/accounts/{accountId}`

`accountId`는 1 이상의 정수여야 한다.

#### 성공 응답

`200 OK`

```json
{
  "id": 1,
  "accountNumber": "110-123-456789",
  "balance": 100000.00,
  "createdAt": "2026-08-18T10:00:00Z",
  "updatedAt": "2026-08-18T10:00:00Z"
}
```

#### 오류 응답

| 상황 | HTTP 상태 | 오류 코드 |
| --- | --- | --- |
| `accountId` 형식 또는 범위 오류 | `400 Bad Request` | `INVALID_REQUEST` |
| 계좌가 존재하지 않음 | `404 Not Found` | `ACCOUNT_NOT_FOUND` |

## 공통 오류 형식

일반 오류:

```json
{
  "code": "ACCOUNT_NOT_FOUND",
  "message": "계좌를 찾을 수 없습니다."
}
```

요청 필드 검증 오류는 잘못된 필드를 확인할 수 있도록 `fieldErrors`를 추가한다.

```json
{
  "code": "INVALID_REQUEST",
  "message": "요청 값이 올바르지 않습니다.",
  "fieldErrors": [
    {
      "field": "initialBalance",
      "message": "0 이상의 금액이어야 합니다."
    }
  ]
}
```

`fieldErrors`는 필드 검증 오류에만 포함한다.

예상하지 못한 서버 오류는 내부 예외 정보를 노출하지 않는다.

```json
{
  "code": "INTERNAL_SERVER_ERROR",
  "message": "서버 내부 오류가 발생했습니다."
}
```

## Transfer API

### 이체 요청 접수

`POST /api/transfers`

#### 요청

```json
{
  "requestId": "6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
  "sourceAccountId": 1,
  "targetAccountId": 2,
  "amount": 50000.00
}
```

| 필드 | 타입 | 필수 | 제약조건 |
| --- | --- | --- | --- |
| `requestId` | UUID string | 예 | 클라이언트 재시도에서도 같은 값을 사용 |
| `sourceAccountId` | integer | 예 | 1 이상 |
| `targetAccountId` | integer | 예 | 1 이상, 출금 계좌와 달라야 함 |
| `amount` | number | 예 | 0 초과, 정수부 최대 17자리, 소수부 최대 2자리 |

#### 성공 응답

Kafka Broker가 이체 명령 저장을 확인하면 `202 Accepted`를 반환한다.

```json
{
  "requestId": "6a8f4bd1-4c37-4b45-87fd-0de43e0bc190"
}
```

`202 Accepted`는 이체 완료가 아니라 비동기 처리 요청이 접수됐다는 의미다. API는 이 단계에서 계좌 존재 여부를 조회하거나 `AccountTransfer`를 DB에 저장하지 않는다.

따라서 접수 직후 DB에 거래 행이 존재한다는 보장은 없다. Settlement 실패 시에도 신규 거래 저장은 rollback되므로 거래 행이 없다는 사실만으로 처리 전·미확인·실패를 구분할 수 없다. 메시지별 AuditLog 저장 계층은 8-3에서 구현했지만 아직 Consumer에 연결하지 않았고, 조회 응답은 10단계에서 확정한다. 실패 시도 기록이 생기더라도 같은 requestId 전체의 영구 실패를 뜻하지 않는다는 설계 기준은 [설계 결정](DECISIONS.md)을 따른다. 현재 HTTP 응답 계약과 로컬·운영 Consumer 기본 비활성화 상태는 유지한다.

#### 오류 응답

| 상황 | HTTP 상태 | 오류 코드 |
| --- | --- | --- |
| 필수값 누락 또는 검증 실패 | `400 Bad Request` | `INVALID_REQUEST` |
| Kafka 발행 실패 또는 제한 시간 초과 | `503 Service Unavailable` | `TRANSFER_REQUEST_UNAVAILABLE` |

Kafka 발행 제한 시간이 지난 뒤 메시지가 뒤늦게 저장될 가능성이 있으므로 클라이언트는 재시도할 때 동일한 `requestId`를 사용해야 한다.

## 현재 API 범위 제외

- 계좌 목록 조회
- 계좌 수정과 삭제
- 잔액 직접 변경, 입금과 출금
- 이체 처리 결과 조회와 취소
- 인증과 인가
