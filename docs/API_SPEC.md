# API 명세

이 문서는 현재 구현 단계에서 확정한 HTTP API 계약을 기록한다. Entity는 API에 직접 노출하지 않으며 요청과 응답은 별도의 DTO를 사용한다.

## 공통 규칙

- 요청과 응답의 미디어 타입은 `application/json`이다.
- 시간은 UTC 기준 ISO 8601 문자열로 표현한다.
- 금액은 JSON number로 표현하며 정수부 최대 17자리, 소수부 최대 2자리로 제한한다.
- 오류 응답은 `code`와 `message`를 포함한다.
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

## 4단계 범위 제외

- 계좌 목록 조회
- 계좌 수정과 삭제
- 잔액 직접 변경, 입금과 출금
- 이체 요청과 Kafka 처리
- 인증과 인가
