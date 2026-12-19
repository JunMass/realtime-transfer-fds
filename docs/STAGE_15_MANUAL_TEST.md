# 15단계 웹 수동 테스트 결과

2026-12-18 21:00~(KST). [웹 데모 전체 테스트 가이드](LOCAL_DEMO_TEST_GUIDE.md)의 절차를 순서대로 실행한 기록이다. 15단계 종료 체크리스트의 "실제 웹 시나리오 결과 기록" 항목에 해당한다. 단계 종료 검증(전체 `clean build`·통합 테스트)은 별도이며 이 문서에 포함하지 않는다. 같은 날 따로 실행한 결과는 [PROGRESS](PROGRESS.md)에 있다.

## 실행 방식과 환경

- **실행 주체:** 사용자 요청으로 Claude가 Claude 데스크톱 앱의 내장 브라우저에서 화면을 조작했다. 값 입력은 입력 칸 채우기, 버튼은 클릭으로 했다. 결과는 화면 문구, 화면의 "API 응답 보기" JSON, 읽기 전용 SQL로 확인했다. 사람이 직접 클릭한 테스트는 아니다.
- **토큰 입력:** 내장 브라우저가 클립보드 읽기를 막아, 사용자 선택에 따라 Claude가 로컬 토큰 파일을 읽어 입력 칸에 넣었다. 토큰 값은 이 문서와 Git에 기록하지 않는다.
- **코드:** main `67e77e4`(작업 트리 변경 없음). Spring Boot 4.0.8, 로컬 Java 21.0.12, `bootRun`(D 캐시 실행기).
- **서버:** 가이드 1-4의 처리 활성 실행. `127.0.0.1:8080`, `local` 프로필. Consumer·FDS 집계·FDS 자동 복구는 켜고, Slack 알림·발송·수동 명령은 껐다.
- **저장소:** 기존 로컬 컨테이너 `realtime-transfer-fds-postgres-1`·`-redis-1`·`-kafka-1`(재생성·볼륨 삭제 없음).
- **시작 상태(가이드 1-3):** `transfer-command`·`transfer-command-dlt`의 모든 partition 끝 offset 0, `settlement` 그룹 없음. DB 사용자 테이블 0건, Redis 키 0개. 2026-10-26 초기화 이후 남은 요청이나 데이터가 없었다.

## 결과 요약(가이드 13절 기록표)

| 항목 | 실제 결과 / requestId / 잔액 | 판정 |
| --- | --- | --- |
| 인증 및 Consumer/FDS 활성 | 인증 연결됨, 서버 준비 완료, 이체 Consumer 실행 중, FDS 집계 활성, FDS 처리 대기 0 | 통과 |
| A/B 계좌 생성 | A ID: 1(`DEMO-A-20261218`, 100,000원) / B ID: 2(`DEMO-B-20261218`, 0원) | 통과 |
| 정상 1,000원 이체 | `f3295f1c-a77a-4e7b-9178-bed7accbf730`, 거래 1, 이체 `COMPLETED`, **FDS `COMPLETED`**(failureCode null), 경고 0. A 99,000 / B 1,000 | 통과 |
| 같은 요청 중복 방어 | 같은 requestId·거래 ID 1, A 99,000 / B 1,000 유지, DB 거래 1건 | 통과 |
| 잔액 부족 | `684c97b6-451c-4c5d-9a02-e56ad48a1fcc`, `transferId` null, `UNKNOWN`, `MESSAGE`/`INSUFFICIENT_BALANCE`, 화면 "거래 미확정". 잔액 유지 | 통과 |
| 잘못된 입력 | 5개 모두 거절. 거래·계좌 추가 없음(아래 표) | 통과 |
| READER 조회/쓰기 거절 | 계좌 1·2 조회 200, 계좌 생성 403, 계좌 미생성 | 통과 |
| C/D 5회 빈도 탐지 | 거래 2~6 모두 이체·FDS `COMPLETED`. 거래 6에 `HIGH_FREQUENCY`(5/5, `DATABASE_VERIFIED`). C 95,000 / D 5,000 | 통과 |
| 11분 이후 새 거래 평가 | C 첫 이체 13분 뒤 `411be8b4-1874-4a0c-8b9a-7cdfd524bdf6`, 거래 12, 이체·FDS `COMPLETED`(failureCode null), 경고 0. C 94,000 / D 6,000 | 통과 |
| 선택: 고액/다수 수취인 | 거래 7 `HIGH_AMOUNT_SUM`(5,000,000/5,000,000), 거래 11 `MANY_DISTINCT_RECIPIENTS`(4/4), 모두 `DATABASE_VERIFIED`. 잔액 예상과 일치 | 통과 |
| 선택: 재시작 보존 | 앱 종료, 컨테이너 3개 중지·시작 뒤 연결 확인용 서버로 계좌 11개 잔액과 대표 requestId 4개 결과가 재시작 전과 같음 | 통과 |

## 세부 기록

### 정상 이체와 첫 거래의 FDS

A(ID 1) → B(ID 2) 1,000원을 새 요청으로 한 번 보냈다. 접수 202 뒤 결과 조회는 처음 404(아직 처리 기록 없음), 다음 200이었다.

```json
{"requestId":"f3295f1c-a77a-4e7b-9178-bed7accbf730","transferId":1,"transferStatus":"COMPLETED","fds":{"status":"COMPLETED","failureCode":null,"attemptCount":1,"nextRetryAt":null},"alertCount":0,"messageFailure":null}
```

계좌 A의 첫 거래인데도 FDS가 `FDS_INSUFFICIENT_HISTORY`가 아니라 `COMPLETED`로 끝났다. Redis 관측 이력은 짧지만 PostgreSQL에 A의 다른 완료 거래가 없음을 확인했기 때문이다([사례 5](PORTFOLIO_CASES.md#사례-5-짧은-관측-이력의-db-대조-확인)). 2026-12-16 변경이 실제 화면에서 의도대로 동작함을 확인한 첫 기록이다.

### 중복 요청

"같은 요청 다시 보내기"를 한 번 눌렀다. 두 번째 POST도 202였고 화면은 "중복 요청이 접수됐습니다"를 표시했다. 결과는 같은 requestId·거래 ID 1·`COMPLETED`였다. 잔액 새로고침 뒤 A 99,000원 / B 1,000원, DB `account_transfer` 1건으로 돈이 두 번 빠지지 않았다.

### 잔액 부족

A → B 1,000,000원을 새 요청으로 보냈다. 접수 202 뒤 결과는 아래와 같다. 화면은 이체 처리 "거래 미확정"과 "메시지 처리 실패 기록: INSUFFICIENT_BALANCE"를 표시했다.

```json
{"requestId":"684c97b6-451c-4c5d-9a02-e56ad48a1fcc","transferId":null,"transferStatus":"UNKNOWN","fds":null,"alertCount":null,"messageFailure":{"scope":"MESSAGE","code":"INSUFFICIENT_BALANCE"}}
```

같은 실패 요청은 다시 보내지 않았다.

### 잘못된 입력

| 입력 | 화면 문구 | 거절 위치 |
| --- | --- | --- |
| 출금·입금 ID 동일(1 → 1) | 출금·입금 계좌는 달라야 합니다. | 브라우저(요청 미전송) |
| 금액 0 | 이체 금액은 0보다 커야 합니다. | 브라우저(요청 미전송) |
| 금액 -1 | 금액은 정수부 17자리·소수부 2자리 이내로 입력하세요. 쉼표나 지수 표기는 사용할 수 없습니다. | 브라우저(요청 미전송) |
| 금액 1.001 | 위와 같은 형식 오류 | 브라우저(요청 미전송) |
| 계좌 ID 1.5 | 계좌 ID는 Long 범위의 양의 정수로 입력하세요. | 브라우저(요청 미전송) |
| 같은 계좌번호 다시 생성(`DEMO-A-20261218`) | 이미 사용 중인 계좌번호입니다. 다른 번호를 입력하세요. | 서버 409 |

브라우저 네트워크 기록에서 위 이체 입력 4종은 `POST /api/transfers`가 나가지 않았음을 확인했다. 따라서 이 표는 화면 검증만 확인한 것이며 서버의 같은 검증을 대신하지 않는다. 확인 후 DB는 계좌 2개, 잔액 합계 100,000원, 거래 1건 그대로였다.

### READER 토큰

연결 해제 뒤 READER 토큰으로 연결했다. 화면은 "인증 연결됨"을 표시했다. 계좌 1·2 조회는 200으로 99,000원·1,000원을 보여 줬다. `READER-DENIED-20261218`(0원) 생성은 403이었고 화면은 "이 작업의 권한이 없습니다. 생성·이체에는 OPERATOR 토큰이 필요합니다."를 표시했다. DB에 `READER%` 계좌는 없었다. 이후 OPERATOR로 다시 연결했다.

### FDS 빈도 탐지

C(ID 3, `FDS-C-20261218`, 100,000원), D(ID 4, `FDS-D-20261218`, 0원)를 만들고 C → D 1,000원을 새 요청으로 5번 보냈다. 각 요청은 직전 요청의 이체·FDS 결과가 나온 것을 확인한 뒤 보냈다. 5건의 완료 시각은 21:03:34~21:03:44로 5분 안이다.

| 순서 | requestId | 거래 ID | FDS | 경고 |
| --- | --- | --- | --- | --- |
| 1 | `21134e9c-c7bd-4d02-849e-533fab2c5dbc` | 2 | `COMPLETED` | 0 |
| 2 | `cde1af7f-799c-4913-b296-5aedaf0b18cc` | 3 | `COMPLETED` | 0 |
| 3 | `503ef9e1-0b6b-4740-b46d-b9cf9c893309` | 4 | `COMPLETED` | 0 |
| 4 | `31bd3492-c21d-4a7e-8a0a-f15718da6f06` | 5 | `COMPLETED` | 0 |
| 5 | `8a57f091-db30-43e6-896e-5f444276392e` | 6 | `COMPLETED` | 1 |

가이드 8절의 읽기 전용 SQL 결과: 거래 6, `HIGH_FREQUENCY`, observedValue 5, threshold 5, historyStatus `DATABASE_VERIFIED`, 알림 `PENDING`(Slack 꺼짐). C 95,000원 / D 5,000원.

### FDS 관측 이력 준비 후 새 거래

C의 첫 이체 완료(21:03:34)부터 13분 뒤인 21:17:08에 C → D 1,000원을 새 요청으로 한 번 보냈다. 그동안 서버와 Redis를 유지했고 C에서 추가 이체하지 않았다.

```json
{"requestId":"411be8b4-1874-4a0c-8b9a-7cdfd524bdf6","transferId":12,"transferStatus":"COMPLETED","fds":{"status":"COMPLETED","failureCode":null,"attemptCount":1,"nextRetryAt":null},"alertCount":0,"messageFailure":null}
```

C 94,000원 / D 6,000원. 경고는 전체 3건 그대로이고 거래 12의 경고는 0건이다. 이전 빈도 구간(5분)이 지나 새 경고가 생기지 않았다.

### 추가 규칙(선택)

- **고액 합계:** E(ID 5, 10,000,000원) → F(ID 6, 0원) 5,000,000원을 새 요청 한 번으로 보냈다. `6b6da288-add1-4847-a5b1-b79b6cde8347`, 거래 7, 이체·FDS `COMPLETED`. 경고 `HIGH_AMOUNT_SUM`(observedValue 5000000.00, threshold 5000000.00, `DATABASE_VERIFIED`). E·F 각각 5,000,000원.
- **여러 수취인:** G(ID 7, 100,000원)에서 H·I·J·K(ID 8~11, 각 0원)에게 1,000원씩 새 요청으로 보냈다. 거래 8~10은 경고 0, 4번째 거래 11(`59f5cae9-795c-45c3-9990-95b035f56093`)에 `MANY_DISTINCT_RECIPIENTS`(4/4, `DATABASE_VERIFIED`). G 96,000원, H~K 각 1,000원.

이 시점 DB는 계좌 11개, 거래 11건, 경고 3건이었다. 계좌 잔액 합계는 초기 잔액 합계 10,300,000원과 같았다.

### 재시작 후 데이터 보존(선택)

1. 종료 전 확인: FDS 미완료 거래 0건, `settlement` 그룹 lag 0, 계좌 잔액 합계 10,300,000원.
2. 처리 활성 서버를 Ctrl+C로 종료했다. 앱 프로세스가 끝나고 8080이 해제된 것을 확인했다.
3. 가이드 11절 명령으로 컨테이너 3개를 중지했다가 다시 시작했다(삭제·재생성 없음). 세 컨테이너 모두 healthy.
4. `Start-LocalDemo.ps1`(Consumer·FDS 비활성 확인용)로 다시 켰다. Flyway는 6개 migration 검증, 변경 없음. 화면은 Consumer·FDS 집계 "비활성", FDS 처리 대기 0을 표시했다.
5. 페이지를 새로고침해 목록이 비었음을 확인하고 OPERATOR로 다시 연결했다. 계좌 ID 1~11과 requestId 4개를 조회했다. 이 조회는 페이지 스크립트로 입력 칸에 값을 넣고 조회 버튼을 순서대로 눌러 실행했다.

| 대상 | 재시작 후 결과 |
| --- | --- |
| 계좌 1~11 | 99,000 / 1,000 / 94,000 / 6,000 / 5,000,000 / 5,000,000 / 96,000 / 1,000 / 1,000 / 1,000 / 1,000원(재시작 전과 같음) |
| `f3295f1c…`(정상 이체) | 거래 1, `COMPLETED`, FDS `COMPLETED`, 경고 0 |
| `684c97b6…`(잔액 부족) | `transferId` null, `UNKNOWN`, `INSUFFICIENT_BALANCE` |
| `8a57f091…`(빈도 경고) | 거래 6, `COMPLETED`, FDS `COMPLETED`, 경고 1 |
| `411be8b4…`(대기 후 새 거래) | 거래 12, `COMPLETED`, FDS `COMPLETED`, 경고 0 |

DB는 계좌 11개·잔액 합계 10,300,000원·거래 12건·경고 3건·메시지 처리 기록 14건이었다. Redis 키 16개, Kafka `transfer-command` 끝 offset 합계 14(partition 0: 8, 2: 6)도 그대로였다. 확인 후 서버를 종료했다. 컨테이너는 테스트 전처럼 켜 둔 상태다.

## 화면 캡처

2026-12-18 22:19~22:20(KST)에 테스트와 따로 찍었다. 코드는 main `620560c`이며, 테스트 때(`67e77e4`) 이후 바뀐 것은 문서뿐이다.

- **방법:** 사용자 요청으로 Claude가 Node 22 스크립트로 헤드리스 Edge를 조작해 찍었다(Chrome DevTools Protocol). 서버는 가이드 1-4와 같은 처리 활성 실행이다. 앱 안 내장 브라우저는 화면을 파일로 저장하지 못해 쓰지 않았다. 캡처 스크립트는 저장소에 넣지 않았다.
- **토큰:** OPERATOR 토큰은 스크립트가 로컬 토큰 파일에서 읽어 페이지에 넘겼다. 연결하면 화면이 입력 칸을 비우므로 캡처에는 토큰이 보이지 않는다. 저장한 이미지는 모두 열어 비밀값이 없는지 확인했다.
- **새로 만든 데이터:** 중복 방어 화면을 찍으려고 A(1)→B(2) 1,000원을 새로 보냈다. 거래 13(`6078d155-ca5f-4c47-ad32-705471e7632f`)이 이체·FDS `COMPLETED`, 경고 0으로 끝났다. 같은 요청을 한 번 더 보내 같은 거래 ID 13과 A 98,000 / B 2,000 유지를 확인했다. 캡처 뒤 DB는 거래 13건·경고 3건·메시지 처리 기록 16건, 계좌 잔액 합계 10,300,000원이다.
- **기존 요청:** 잔액 부족과 FDS 경고는 위 테스트의 요청을 requestId로 다시 조회한 화면이다.
- **2026-12-19 다시 찍은 화면:** 잔액 부족 화면은 화면 문구를 바꾼 뒤(main `f2b3adc`) 같은 요청 `684c97b6…`을 다시 조회해 찍었다. 새 이체는 보내지 않았다. 예전 화면("거래 미확정")은 `realtime-transfer-fds-evidence/demo-ui-20261218`에, 새 화면은 `demo-ui-20261219`에 있다([진행 기록](PROGRESS.md#잔액-부족-캡처와-pdf-갱신--2026-12-19)).

| 화면 | 내용 |
| --- | --- |
| [정상 이체](images/stage15/02-transfer-completed.png) | 거래 13. 이체 완료, FDS 평가 완료, 탐지 경고 0건. A 98,000 / B 2,000 |
| [같은 요청 재전송](images/stage15/03-duplicate-request.png) | "중복 요청이 접수됐습니다" 안내, 같은 거래 ID 13, 잔액 변화 없음 |
| [잔액 부족](images/stage15/04-insufficient-balance.png) | `684c97b6…`. 이체 안 됨 · 잔액 부족, 잔액 그대로, `INSUFFICIENT_BALANCE`(2026-12-19 다시 찍음) |
| [FDS 경고](images/stage15/05-fds-high-frequency.png) | 거래 6. 이체·FDS 완료, 탐지 경고 1건 |
| [모바일 폭 390px](images/stage15/08-mobile.png) | 같은 상태의 좁은 화면 배치 |

![정상 이체: 거래 13, 이체 완료, FDS 평가 완료, 경고 0건](images/stage15/02-transfer-completed.png)

![잔액 부족: 이체 안 됨 · 잔액 부족, INSUFFICIENT_BALANCE](images/stage15/04-insufficient-balance.png)

![FDS 경고: 거래 6, 탐지 경고 1건](images/stage15/05-fds-high-frequency.png)

결과 조회 API는 경고 수만 주고 규칙 코드는 주지 않는다. 그래서 화면만으로는 어떤 규칙인지 알 수 없다. 거래 6의 `HIGH_FREQUENCY`는 DB `fraud_alert`로 확인했다. 연결 직후 화면과 거래 7(`HIGH_AMOUNT_SUM`)·거래 11(`MANY_DISTINCT_RECIPIENTS`) 조회 화면은 위와 같은 형태라 저장소에 넣지 않았다. D 드라이브 `realtime-transfer-fds-evidence/demo-ui-20261218`에 8장 모두 보관했다.

## 관찰한 점

- **DLT 메시지 1건:** `transfer-command-dlt` partition 0에 잔액 부족 요청 `684c97b6…`가 있다(`dlt-error-code: INSUFFICIENT_BALANCE`). 잔액 부족은 자동 재시도 없이 실패 기록과 DLT로 보내는 설계([설계 결정](DECISIONS.md))대로다.
- **서버 종료 시 질문:** 터미널에서 Ctrl+C를 누르면 앱이 끝난 뒤 `gradlew.bat`이 "일괄 작업을 끝내시겠습니까 (Y/N)?"를 묻는다. 앱 종료 여부는 8080 해제로 확인했다. 가이드 12절에 이 상황을 추가했다.
- **화면 오류 문구:** 금액 -1은 "0보다 커야 합니다"가 아니라 형식 오류 문구로 거절된다. 가이드의 "금액 검증 오류" 기대와 어긋나지 않아 그대로 둔다.
- 기능 결함은 발견하지 못했다.

## 확인하지 않은 범위

- 사람이 직접 보고 조작한 테스트가 아니다. 화면 배치·가독성·반응 속도 같은 사용 경험은 판단하지 않았다.
- 캡처는 테스트를 하는 동안 찍지 않았다. 같은 날 따로 찍었고, 잔액 부족과 FDS 경고는 기존 요청을 다시 조회한 화면이다([화면 캡처](#화면-캡처)).
- Slack 발송·재시도, FDS 수동 복구, 강제 장애, 동시성 부하, EC2 배포는 가이드 범위 밖이라 실행하지 않았다.
- 이 수동 테스트는 자동 회귀 테스트를 대신하지 않는다. 이 테스트를 하는 동안에는 단계 종료 검증(전체 `clean build`, PostgreSQL·Kafka Testcontainers 통합 테스트)을 실행하지 않았다. 그 검증은 같은 날 따로 실행했다([PROGRESS](PROGRESS.md)).
