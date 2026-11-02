# 접근 제한 데모 보안 — 12-1 정책 / 12-2 구현

2026-10-01. 사용자가 선택한 운영 모델은 **승인된 사람이 합성 데이터로 실행하는 포트폴리오 데모**다. 12-2에서 헤더 기반 Bearer 인증과 아래 권한을 구현했다. 원격 TLS/접근 제한·실제 서버 인수는 아직 검증하지 않았으므로 인터넷에 공개하지 않는다. 검증 결과는 [진행 상태](PROGRESS.md)를 따른다.

## 1. 범위와 제외

2026-10-22 로컬 준비: 사용자의 새 토큰 생성 승인으로 [로컬 데모 실행기](../scripts/Start-LocalDemo.ps1)를 추가했다. 저장소 밖 D 캐시의 접근 제한 파일에 두 원문을 보관하고 서버 프로세스에 해시만 주입한다. `.env`나 EC2 자격 증명은 수정하지 않는다. 아래 12단계 당시의 “에이전트가 실제 토큰을 만들지 않았다” 기록과 구분하며 [현재 사용 방법](DEMO_UI.md)을 따른다.

- 데모 참가자는 고객이 아니라 승인된 조회자 또는 실행자다. 계좌·거래·금액은 합성 데이터이며 실제 금융기관/실자금과 연결하지 않는다.
- 회원가입, 고객 로그인 화면, 사용자 Entity/계좌 소유권, 비밀번호 찾기, JWT 발급/refresh, 외부 Identity Provider는 이번 범위에서 만들지 않는다.
- 조회자는 데모 데이터 전체를 조회할 수 있다. 실행자는 데모 계좌 생성·초기 잔액 지정·이체 요청을 수행할 수 있다. 이를 고객의 본인 계좌 권한으로 설명하지 않는다.
- 이체 멱등성·잠금·FDS·복구·알림 계약은 유지한다. 접근 제한만으로 중복 메시지/계좌 동시성 문제가 해결되는 것은 아니다.

## 2. 구현된 권한 계약

HTTP 권한 이름은 READER(조회), OPERATOR(조회+실행)로 구분한다. 개인별 고객 계정이 아니라 외부에서 주입하는 데모 자격 증명의 권한이다. 호스트 운영 권한은 이 역할과 별개다.

| 경로/작업 | 미인증 | READER | OPERATOR |
| --- | --- | --- | --- |
| GET `/demo/index.html`, `/demo/demo.css`, `/demo/demo-core.js`, `/demo/demo.js` | 빈 UI/코드만 허용 | 동일 | 동일 |
| GET `/api/accounts/{accountId}` | 거절 | 허용 | 허용 |
| GET `/api/transfers/requests/{requestId}` | 거절 | 허용 | 허용 |
| POST `/api/accounts` (초기 잔액 포함) | 거절 | 거절 | 허용 |
| POST `/api/transfers` | 거절 | 거절 | 허용 |
| GET `/actuator/health`, `/actuator/health/liveness` | 최소 상태만 허용 | 동일 | 동일 |
| GET `/actuator/health/readiness`, `/actuator/info` | 거절 | 허용 | 허용 |
| GET `/actuator/metrics/fds.transfer.request`, `/actuator/metrics/fds.transfer.consume`, `/actuator/metrics/fds.processing`, `/actuator/metrics/fds.transfer.retry` | 거절 | 허용 | 허용 |
| 그 밖의 Actuator/미등록 경로·메서드 | 기본 거절 | 기본 거절 | 기본 거절 |

보호 경로의 미인증/잘못된 자격 증명은 `401 UNAUTHORIZED`, 인증됐으나 역할 부족 또는 미등록 경로/메서드는 `403 FORBIDDEN`이다. 고정 JSON code/message와 `Cache-Control: no-store`, 401에는 `WWW-Authenticate: Bearer`를 반환한다. 보안 필터가 MVC보다 먼저 실행되므로 미등록 경로/메서드의 기존 404/405보다 우선한다. 허용된 API 내부의 400/404/409/415/503 계약은 유지한다. 내부 ERROR dispatch만 허용하며 직접 `/error` 요청은 거절한다. CORS 거절은 Spring의 고정 문자열 403, HTTP firewall 거절은 프레임워크의 400이며 업무 오류 JSON과 구분한다. 자격 증명·계좌 존재 여부·내부 예외는 인증 오류에 노출하지 않는다.

상태 점검의 익명 허용은 지정된 GET 경로만 허용한다는 뜻이다. `/actuator/**` 전체를 공개하지 않는다. health 상세/구성요소는 계속 숨긴다. 12-3에서 readiness에 DB·활성 Consumer 상태를 포함하고 FDS/알림은 인증된 info의 별도 진단으로 분리했다. [운영 상태 계약](OPERATIONS_HEALTH.md)을 따른다.

2026-10-21 추가한 [브라우저 UI](DEMO_UI.md)는 위 4개 정적 GET만 공개한다. `/demo/**` 와일드카드나 루트/다른 메서드는 허용하지 않으며 모든 데이터 API는 여전히 인증을 요구한다. 토큰은 탭 메모리에서 헤더로만 전달하고 연결 해제/새로고침에 지운다. CSP로 외부/인라인 리소스와 frame을 제한하고 no-referrer를 적용한다. 이 변경은 로컬 소스이며 기존 EC2에는 아직 배포하지 않았다.

FDS/알림 재처리·목적지 재개는 기존 non-web 운영 CLI만 유지한다. OPERATOR 자격 증명만으로 CLI 접근 권한을 얻지 못한다. OS 접근 제한·각 CLI의 별도 비밀 확인·대상 확인·감사·횟수 한도를 유지한다. 기존 공유 비밀과 자기 신고 operator 라벨이 개인 인증/책임 추적을 완전히 제공하지는 않는다.

## 3. 네트워크와 자격 증명

- `application-local.yml`의 `server.address=127.0.0.1`과 Compose의 DB/Redis/Kafka/Kafka UI 호스트 포트 바인딩으로 로컬 접속을 기본으로 한다. 실제 소켓/방화벽 검증은 대단계 인수에 남으며 운영체제 환경변수로 설정을 바꿀 수 있다는 점을 주의한다.
- 원격 데모는 네트워크 접근 제한과 암호화된 전송을 함께 갖춘 뒤 허용한다. 평문 HTTP로 자격 증명을 전송하지 않는다. 실제 방화벽/TLS/프록시 구성은 배포 단계에서 별도 검증하며 지금 인프라를 변경하지 않는다.
- 데모 비밀값에 소스코드/기본 비밀번호를 두지 않는다. 웹 보안 설정 누락 시 무인증으로 시작하는 우회 옵션을 만들지 않고 안전하게 기동을 거절한다. non-web CLI와 테스트의 설정 경계는 별도로 검증한다.
- READER/OPERATOR 자격 증명은 분리하고 필요 시 회수·교체한다. 외부 설정으로 역할을 정하며 요청의 role 파라미터를 신뢰하지 않는다. URL/query에 자격 증명을 넣지 않는다.
- Spring Security Resource Server의 Bearer 필터와 `OpaqueTokenIntrospector` 확장점을 사용한다. 외부 introspection 서버 호출 없이 로컬 SHA-256 검증만 수행한다. OAuth 토큰 발급 서버/JWT를 구현한 것이 아니다. 32바이트 이상 암호학적 난수로 생성한 토큰을 사용한다. 비밀번호 해싱 방식이 아니라 고엔트로피 토큰 검증이므로 사람이 고른 비밀번호에 이 방식을 재사용하지 않는다.
- 서버에는 `DEMO_READER_TOKEN_SHA256`, `DEMO_OPERATOR_TOKEN_SHA256` 두 개의 서로 다른 SHA-256 hex(64자리)만 주입한다. YAML은 이를 `app.security.reader-token-sha256`, `app.security.operator-token-sha256`으로 연결한다. 누락/형식 오류/동일 값은 웹 기동 실패다. 원문은 43~128자의 영숫자/`_`/`-`만 허용하고 양 역할의 digest를 constant-time 비교한다. 형식 검사로 실제 난수 강도를 증명할 수는 없다.
- 토큰은 `Authorization: Bearer <token>`에만 보낸다. query/form/cookie는 인증 수단이 아니며 form login·HTTP Basic·세션 인증 저장·request cache를 사용하지 않는다. 브라우저 자동 전송 자격 증명이 없다는 조건에서 CSRF를 비활성화했다. 향후 cookie/Basic 인증을 추가하면 CSRF 정책을 다시 설계한다. CORS는 모든 cross-origin 요청을 거절한다(동일 origin/CLI 호출은 가능). CORS만으로 접근 제어를 대신하지 않는다.
- 토큰 만료/개인별 신원/자동 교체는 없다. 유출되면 해당 역할의 새 난수·해시를 설정하고 모든 웹 프로세스를 재시작해 구 토큰을 폐기한다. 역할 공유 토큰이라 개인별 추적/회수는 지원하지 않는다. non-web CLI는 웹 설정을 만들지 않으므로 이 두 해시가 없어도 기존 별도 운영 검증을 유지한다.

### 로컬 자격 증명 준비 (PowerShell 5.1 이상)

아래 코드는 사용자가 직접 실행한다. 에이전트는 실제 토큰을 만들거나 `.env`를 읽고 바꾸지 않았다. 터미널 녹화/공유 중에는 실행하지 말고 토큰 원문은 비밀번호 관리자 등 로컬 안전한 곳에 보관한다. 두 토큰은 서로 다르게 생성한다.

```powershell
function New-DemoCredential {
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        $bytes = New-Object byte[] 32
        $random.GetBytes($bytes)
        $token = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
        $digest = $sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($token))
        [PSCustomObject]@{
            Token = $token
            Hash = [BitConverter]::ToString($digest).Replace('-', '').ToLowerInvariant()
        }
    } finally {
        $random.Dispose()
        $sha.Dispose()
    }
}
$readerCredential = New-DemoCredential
$operatorCredential = New-DemoCredential
$env:DEMO_READER_TOKEN_SHA256 = $readerCredential.Hash
$env:DEMO_OPERATOR_TOKEN_SHA256 = $operatorCredential.Hash
.\gradlew.bat bootRun
```

같은 터미널에서 서버 종료 후에도 토큰 변수는 남지만, 터미널을 닫으면 사라진다. 다른 터미널에서 요청하려면 안전하게 보관한 토큰을 `Read-Host -AsSecureString`으로 읽는다. 인증 헤더/토큰은 로그나 채팅에 붙이지 않는다.

```powershell
$demoSecret = Read-Host 'READER 또는 OPERATOR 토큰' -AsSecureString
$demoToken = ([System.Net.NetworkCredential]::new('', $demoSecret)).Password
try {
    Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/accounts/1' `
        -Headers @{ Authorization = "Bearer $demoToken" }
} finally {
    Remove-Variable demoToken, demoSecret -ErrorAction SilentlyContinue
}
```

재기동용 `.env`에는 **Hash 값만** `DEMO_READER_TOKEN_SHA256=...`, `DEMO_OPERATOR_TOKEN_SHA256=...`로 저장할 수 있다. 기존 `.env`를 예제 파일로 덮어쓰지 않는다. PowerShell 환경변수가 `.env`보다 우선하므로 교체 때 오래된 환경변수도 함께 갱신한다. 해시로 API 인증할 수는 없지만 해시도 공개 저장소에 넣지 않는다. 원문을 잃었으면 새 토큰/해시를 만들고 서버를 재시작한다. 개인 메모리의 완전한 삭제를 보장하지는 않는다.

## 4. 데이터·로그·운영 안전

- 계좌 생성의 initialBalance는 데모 데이터 준비 기능이지 실제 입금 API가 아니다. 제한된 OPERATOR에게만 허용한다. 공개 사용자가 잔액을 만들 수 있는 서비스로 배포하지 않는다.
- 허용된 조회 응답에는 현재 계약의 합성 계좌번호/잔액이 포함될 수 있다. 로그·알림·감사에 전체 계좌번호, 비밀값, Authorization 헤더, Webhook, 원문 요청/예외를 무분별하게 기록하지 않는다.
- 문서/화면 공유에는 비밀값을 가린다. 노출되면 새 값 추가만 하지 말고 구 값을 폐기한다. `.env`는 Git 제외 상태를 유지하며 교체는 해당 PC/프로세스에 별도 반영한다.
- Consumer/FDS/알림 기본 false, 실제 Slack 승인, 단일 활성 작업자, 수동 한도를 유지한다. 성능/장애 검증은 격리 데이터와 전송 대역을 사용하고 실제 Slack을 부하 대상으로 삼지 않는다.
- 접근 제한 데모는 무제한 요청/자원 고갈 방어가 완료됐다는 뜻이 아니다. 요청 한도·타임아웃·자원 지표는 이후 관측/성능 검증에서 측정하고 필요한 보완을 정한다.

## 5. 12-2 완료 기준

1. 구체 인증 방식과 비밀 주입/교체·CSRF·CORS·세션 정책을 설명하고 위 역할 계약을 구현한다.
2. 자격 증명 없음/잘못됨/조회자 쓰기/실행자 쓰기, Actuator 정확한 경로·메서드, 미등록 경로 거절을 빠른 테스트로 검증한다.
3. 권한 없는 요청은 Controller/서비스·DB/Kafka 부수 효과에 도달하지 않는지 확인한다. 오류 응답/로그에 비밀값이 없어야 한다.
4. 설정 누락 시 안전한 실패, non-web CLI 유지, 로컬 바인딩과 기존 API 계약 변경을 문서화한다.
5. 소단계는 컴파일·빠른 단위/필터 테스트만 실행한다. DB/Kafka/Redis 통합·전체 build는 12단계 종료에 모아 실행한다.

12단계의 나머지 큰 범위는 운영 상태/지연 지표·readiness, 재현 가능한 부하·장애 검증, 인수/면접 복습이다. 지금 별도 모니터링 인프라나 성능 수치를 선행 추가하지 않는다.

## 근거

- 비공개 API도 endpoint별 접근 제어와 암호화 전송이 필요하다: [OWASP REST Security](https://cheatsheetseries.owasp.org/cheatsheets/REST_Security_Cheat_Sheet.html).
- 기본 거절과 요청별 권한 검증 원칙: [OWASP Authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).
- Basic 등 브라우저 자동 자격 전송과 CSRF의 관계: [Spring Security CSRF](https://docs.spring.io/spring-security/reference/features/exploits/csrf.html).

- Bearer 필터와 사용자 정의 검증 확장점: [Spring Security 6.5 Opaque Token](https://docs.spring.io/spring-security/reference/6.5/servlet/oauth2/resource-server/opaque-token.html).

자료 확인일 2026-10-01. 공식 자료는 정책/구현 선택의 근거이지 이 프로젝트의 보안 감사 완료 증거가 아니다.
