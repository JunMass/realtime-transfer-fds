# API 명세

이 문서는 구현된 HTTP API 계약과 명시적으로 구분한 미구현 계획을 기록한다. Entity는 API에 직접 노출하지 않으며 요청과 응답은 별도의 DTO를 사용한다.

조회 계약은 10단계, Bearer 인증과 역할별 접근 제어는 2026-10-01 12-2에서 구현했다. [접근 제한 데모 보안 계약](DEMO_SECURITY.md)에 자격 증명 준비·교체와 검증 한계를 기록한다. 원격 공개 배포 승인을 뜻하지 않는다.

## 공통 규칙

- 요청과 응답의 미디어 타입은 `application/json`이다.
- 시간은 UTC 기준 ISO 8601 문자열로 표현한다.
- 계좌번호는 JSON 문자열만 받는다. 요청 ID는 본문과 조회 경로에서 하이픈을 포함한 8-4-4-4-12자리 16진수 UUID만 허용한다.
- 금액과 초기 잔액은 JSON number만 허용한다. 숫자로 보이는 문자열도 400으로 거절한다. 금액은 정수부 최대 17자리, 소수부 최대 2자리로 제한한다.
- 오류 응답은 `code`와 `message`를 포함한다.
- 보안 allowlist 밖의 경로/메서드는 MVC의 404/405보다 앞서 미인증 `401`, 인증 사용자 `403`으로 거절한다. 허용된 API 내부의 리소스 미존재 `404`와 잘못된 Content-Type `415 UNSUPPORTED_MEDIA_TYPE` 등 업무 계약은 유지한다.
- 이체 요청의 계좌 ID는 Long 범위의 양수 JSON 정수다. `2.9`, `2.0`, `2e0`, 문자열 `"2"`는 자동 변환하지 않고 `400 INVALID_REQUEST`로 거부한다.
- 보호 API는 `Authorization: Bearer <token>` 헤더가 필요하다. URL/query/form/cookie로 토큰을 전달하지 않는다.

### 접근 제어 — 12-2 구현

- 합성 데이터만 다루는 승인된 데모 참가자 대상이다. 고객별 계좌 소유권/회원가입 API는 추가하지 않는다.
- 계좌/이체 결과 GET은 READER 또는 OPERATOR, 계좌 생성/이체 POST는 OPERATOR에게만 허용한다.
- 보호 경로의 미인증/잘못된 토큰은 `401 UNAUTHORIZED`, 역할 부족/미등록 경로·메서드는 `403 FORBIDDEN`이다. JSON은 각각 `{"code":"UNAUTHORIZED","message":"인증이 필요합니다."}`, `{"code":"FORBIDDEN","message":"접근 권한이 없습니다."}`다. 모두 no-store, 401에는 `WWW-Authenticate: Bearer`를 포함한다. CORS 거절은 프레임워크의 고정 문자열 403, firewall 거절은 400으로 구분한다.
- 최소 health/liveness GET 이외 Actuator는 제한하며 FDS/알림 수동 처리는 기존 non-web CLI로 유지한다.
- health/liveness는 정확한 GET만 익명 허용하며 readiness/info GET은 두 역할에 허용한다. 15단계 UI의 `/demo/index.html`, `/demo/demo.css`, `/demo/demo-core.js`, `/demo/demo.js` GET도 빈 화면/코드 제공에 한해 익명 허용한다(JSON 업무 API가 아닌 정적 리소스). 나머지는 기본 거절한다. 전체 표와 로컬 바인딩·원격 TLS 전제는 [DEMO_SECURITY](DEMO_SECURITY.md), 화면 사용법은 [DEMO_UI](DEMO_UI.md)를 따른다. 이 문서의 아래 요청 본문 예시에는 별도로 인증 헤더를 붙여야 한다.

## 운영 상태 API

운영 상태 API는 [12-3 운영 상태 계약](OPERATIONS_HEALTH.md)을 따른다. `/actuator/health/readiness`는 Boot 준비 상태·DB·활성 Consumer 생명주기를 반영하며 DOWN/OUT_OF_SERVICE면 503이다. `/actuator/info`의 `operations`에 Consumer/FDS 복구 스캔/알림 작업자·목적지 상태를 제공한다. 두 경로는 READER/OPERATOR 전용이고 health 상세는 숨긴다. 준비 신호는 API 직접 호출을 자동 차단하지 않으며 전체 이체·FDS·Slack 성공 보장도 아니다.

### 최초 처리 대기 관측 — 12-5

기존 `GET /actuator/info`에 `backlog`를 추가한다. FDS 완료 거래와 알림의 PENDING만 관측하며 각 대상에 상태·최대 1,000건/하한 여부·최장 대기 초·DB 관측 시각을 제공한다. 처리 활성화 설정도 별도 표시한다. 조회 실패는 UNKNOWN/null이고 0건으로 표시하지 않는다. 결과는 JVM별 10초 캐시이며 비활성 기능의 적체도 조회한다. 필드·비용·제외 범위는 [PENDING 관측 계약](PENDING_BACKLOG.md)을 따른다. 추가 권한/공개 경로/자동 복구는 없고 FAILED·PROCESSING·Kafka lag를 포함하지 않는다.

### 처리 지표 — 12-4

READER/OPERATOR에게 `GET /actuator/metrics/fds.transfer.request`, `GET /actuator/metrics/fds.transfer.consume`, `GET /actuator/metrics/fds.processing`, `GET /actuator/metrics/fds.transfer.retry`만 허용한다. 익명 401, 인증 후 다른 메서드·전체 지표 목록·다른 metric 경로는 403이다. 아직 등록되지 않은 지표/필터에 맞는 지표가 없으면 허용된 경로에서도 404일 수 있다. Timer의 count/time과 Counter를 반환하며 예시·결과별 의미·한계는 [처리 지표 계약](PROCESSING_METRICS.md)을 따른다. 호출 수를 고유 거래 수나 DB 확정 성공 수로 해석하지 않는다.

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

따라서 접수 직후 DB에 거래 행이 존재한다는 보장은 없다. Settlement 실패 시에도 신규 거래 저장은 rollback되므로 거래 행이 없다는 사실만으로 처리 전·미확인·실패를 구분할 수 없다. 메시지별 AuditLog 저장과 DLT 복구는 8-4에서 Consumer에 연결했으며, 조회 응답은 10단계에서 확정한다. 실패 시도 기록이 생기더라도 같은 requestId 전체의 영구 실패를 뜻하지 않는다는 설계 기준은 [설계 결정](DECISIONS.md)을 따른다. 현재 HTTP 응답 계약과 로컬·운영 Consumer 기본 비활성화 상태는 유지한다.

#### 오류 응답

| 상황 | HTTP 상태 | 오류 코드 |
| --- | --- | --- |
| 필수값 누락 또는 검증 실패 | `400 Bad Request` | `INVALID_REQUEST` |
| Kafka 발행 실패 또는 제한 시간 초과 | `503 Service Unavailable` | `TRANSFER_REQUEST_UNAVAILABLE` |

Kafka 발행 제한 시간이 지난 뒤 메시지가 뒤늦게 저장될 가능성이 있으므로 클라이언트는 재시도할 때 동일한 `requestId`를 사용해야 한다.

## 이체 결과 조회 — 10-5 구현

`GET /api/transfers/requests/{requestId}`. READER/OPERATOR 인증 후 UUID 형식 오류는 400 INVALID_REQUEST로 한다. 고객 계좌 소유권 검증이 아닌 합성 데이터 데모 역할 제어이며 공개 운영 API로 제공하지 않는다. 2026-09-28 MockMvc 계약 테스트와 실제 DB 감사 정렬·완료 우선·UNKNOWN·조회 스냅샷 검증을 통과했다. 최신 검증 근거는 [PROGRESS](PROGRESS.md)를 따른다.

| 조회 근거 | HTTP | 응답 의미 |
| --- | --- | --- |
| COMPLETED 거래 존재 | 200 | requestId, transferId, transferStatus=COMPLETED, fds 결과, alertCount |
| 거래 없음 + FINAL_FAILURE 감사 존재 | 200 | transferStatus=UNKNOWN, transferId/fds=null, alertCount=null, messageFailure에 scope=MESSAGE와 안전한 code |
| 거래/해당 실패 감사 모두 없음 | 404 | code=TRANSFER_RESULT_NOT_AVAILABLE; 접수 전/대기/진행/실패를 확정하지 않음 |
| 저장소 조회 장애 | 503 | code=TRANSFER_RESULT_UNAVAILABLE; 미존재나 실패로 바꾸지 않음 |

현재 정상 저장 경로와 다른 REQUESTED/FAILED 거래 행 등 예상 밖 상태를 발견해도 완료/미존재로 해석하지 않는다. 503 TRANSFER_RESULT_UNAVAILABLE로 응답하고 운영 확인 대상으로 기록한다.

fds 객체는 status, failureCode(없으면 null), attemptCount, nextRetryAt(없으면 null)을 포함한다. COMPLETED는 FDS 평가 완료이지 안전한 거래 판정이 아니다. UNKNOWN은 응답의 결과 표현이며 기존 TransferStatus Entity enum에 추가한다는 뜻이 아니다. messageFailure는 완료 거래 응답에서는 null로 두고, 거래가 없을 때 가장 최근의 해당 FINAL_FAILURE 감사에서 안전한 코드만 제공한다. 원문 메시지/예외·계좌번호·Kafka 내부 위치·인증정보는 반환하지 않는다.

완료 거래가 있으면 다른 payload 충돌의 실패 감사보다 우선한다. requestId 단독 조회는 호출자가 보낸 payload와 완료 거래의 동일성을 증명하지 않는다. 메시지 실패 감사도 요청 전체의 최종 FAILED 근거가 아니다. 404는 이체 실패나 취소를 뜻하지 않으며 재전송한다면 같은 requestId와 같은 payload를 사용해야 한다. 조회는 부수 효과 없이 한 시점의 결과만 반환한다.

복구 정책과 구현 순서는 [FDS_RECOVERY](FDS_RECOVERY.md)를 따른다. Alert 상세/evidence와 공개 재처리 endpoint는 이번 최소 조회 계약에 포함하지 않는다.

조회는 REQUIRES_NEW/readOnly/REPEATABLE_READ/10초 트랜잭션으로 한 DB 스냅샷을 사용한다. 감사는 FINAL_FAILURE와 processingStatus=FAILED로 제한하고 createdAt 내림차순, 동률이면 id 내림차순의 첫 행을 선택한다. 저장된 코드가 허용 목록 밖이면 FDS_PROCESSING_FAILED 또는 MESSAGE_PROCESSING_FAILED로 치환한다. 성공·결과 미확인·조회 불가 응답은 Cache-Control: no-store를 사용한다. 12-2 역할 접근 제어는 적용하지만 고객별 계좌 소유권 검증을 제공하지는 않는다.

완료 응답 예시:

```json
{
  "requestId": "6a8f4bd1-4c37-4b45-87fd-0de43e0bc190",
  "transferId": 1,
  "transferStatus": "COMPLETED",
  "fds": {"status": "PENDING", "failureCode": null, "attemptCount": 0, "nextRetryAt": null},
  "alertCount": 0,
  "messageFailure": null
}
```

## 현재 API 범위 제외

10-6 수동 FDS 실행은 [대화형 운영 명령](FDS_MANUAL_RECOVERY.md)으로만 제공한다. HTTP 재처리 endpoint는 없다. 조회 API가 이를 호출하거나 실행 기회를 부여하지 않는다.

- 계좌 목록 조회
- 계좌 수정과 삭제
- 잔액 직접 변경, 입금과 출금
- 이체 취소
- 고객별 인증 및 계좌 소유권 인가(데모 역할별 접근 제어는 12-2에 구현)
