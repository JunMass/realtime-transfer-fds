# 브라우저 데모 화면

처음부터 순서대로 직접 테스트하려면 **[로컬 웹 데모 전체 테스트 가이드](LOCAL_DEMO_TEST_GUIDE.md)**를 따른다. 아래는 화면 기능과 보안/실행 경계에 대한 참고 설명이다.

2026-10-21 사용자 요청으로 추가한 15단계의 작은 데모 UI다. 기존 API를 호출하는 순수 HTML/CSS/JavaScript이며 별도 Node 서버·프런트엔드 빌드·CDN은 필요 없다. 고객 인터넷 뱅킹이나 실제 금융 계좌 서비스가 아니다.

## 실행

### 이 PC에 준비한 로컬 토큰 사용 (2026-10-22)

사용자 승인으로 READER/OPERATOR 난수 토큰을 저장소 옆 `<저장소명>-cache/local-demo-credentials`에 만들었다. 파일은 현재 Windows 사용자와 SYSTEM에만 허용하고 Git 저장소 밖에 둔다. 기존 `.env`/EC2 자격 증명은 변경하지 않았다. 다음 실행부터는 프로젝트에서 아래 실행기를 사용한다.

```powershell
.\scripts\Start-LocalDemo.ps1
```

실행기는 저장된 토큰을 재사용하고 해시만 자식 서버 환경변수로 전달하며 종료 시 기존 프로세스 환경값을 복원한다. Consumer/FDS/Slack/수동 작업은 명시적으로 비활성화한다. 화면은 비활성 상태에서 이체를 막는다. API 쓰기는 가능하므로 연결 확인 중에는 이체 POST를 보내지 않는다. 실제 이체 처리 활성화는 대기 메시지 확인 후 별도 진행한다. 기존 서버가 8080을 사용 중이면 중복 실행하지 않는다.

화면 입력용 OPERATOR 토큰을 터미널에 노출하지 않고 복사하려면 본인 PowerShell에서 실행한다. 이후 데모 화면 토큰 칸에 붙여넣고 연결하기를 누른다. 채팅에 붙이지 않는다.

```powershell
$fdsRoot = git rev-parse --show-toplevel
Get-Content -Raw -LiteralPath (Join-Path "$fdsRoot-cache" 'local-demo-credentials/operator.token') | Set-Clipboard
```

클립보드도 비밀을 포함하므로 공유/동기화에 주의하고 사용 후 비운다. 현재 사용자 계정의 다른 프로세스나 관리자에 대한 완전한 비밀 보호를 보장하지 않는다. 새 PC의 최초 생성은 `Start-LocalDemo.ps1 -CreateCredentials`, 서버를 띄우지 않는 준비는 추가 `-PrepareOnly`이며 기존 토큰을 덮어쓰지 않는다.

### 이미 별도로 설정한 토큰을 사용하는 일반 실행

기존 로컬 PostgreSQL/Kafka/Redis와 데모 토큰 설정을 준비한 상태에서 프로젝트 터미널로 실행한다. 기존 서버가 실행 중이었다면 새 정적 파일과 보안 설정을 읽도록 재시작한다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 bootRun
```

브라우저에서 `http://127.0.0.1:8080/demo/index.html`을 연다. `/` 또는 `/demo/`가 아니라 전체 경로를 사용한다. 화면은 인증 없이 열리지만 데이터 조회/쓰기는 기존 Bearer 인증을 통과해야 한다. 서버가 시작되지 않으면 DB 연결/기존 환경 설정부터 확인하며 이 페이지가 백엔드를 대신 실행하지 않는다.

1. 화면의 서버 연결에 원문 데모 토큰을 입력한다. `Bearer ` 접두사나 SHA-256 해시는 넣지 않는다. 토큰을 채팅·문서에 붙이지 않는다.
2. READER는 기존 계좌 ID 조회와 이체 결과 조회가 가능하다. OPERATOR는 계좌 생성과 이체 요청도 가능하다. 화면은 토큰 역할을 추정하지 않으며 실제 권한은 서버가 판단한다.
3. 합성 계좌 두 개를 생성하거나 기존 ID로 조회한다. 출금 계좌에 잔액을 준비한다. 이번 탭에서 조회한 계좌만 모아 보여주며 전체 계좌 목록 API는 추가하지 않았다.
4. 출금·입금 ID와 금액으로 **새 이체 요청 보내기**를 누른다. 새 UUID를 생성하고 202 이후 결과를 조회한다.
5. **같은 요청 다시 보내기**는 마지막 제출의 UUID·출금·입금·금액을 고정해 한 번 더 보낸다. 입력란을 수정해도 이전 요청 내용은 바뀌지 않는다. 거래 ID와 잔액을 비교한다.
6. 과거 UUID는 처리 결과 입력란으로 조회한다. 처리 결과 확인 뒤 화면에 있는 계좌의 잔액을 갱신한다. 별도로 상태·잔액 새로고침을 사용할 수 있다.

Consumer/FDS가 비활성이면 화면에 표시한다. 이 화면은 운영 설정을 켜거나 Kafka offset을 변경하지 않는다. 계좌 생성/이체는 연결된 서버에 실제 합성 데이터를 저장하므로 운영 데모 데이터를 임의로 초기화하거나 반복 생성하지 않는다.

## 응답 해석과 안전 경계

- Consumer 상태가 RUNNING일 때에만 이체와 재전송 버튼을 켠다. 상태가 바뀌면 새로고침한다. API 접수 정책은 유지한다.
- 결과 카드의 읽기 전용 요청 ID와 재전송 버튼 아래 고정 ID를 확인한다. 조회 입력란은 다음 검색에 쓸 값이다. 연결 해제는 계좌 입력값과 고정 요청 안내도 초기화한다.
- 같은 세션에서 재전송한 요청의 MESSAGE 실패 기록은 이전 전송의 것일 수 있다. 완료를 확인할 때까지 최대 60초 동안 GET만 반복하고 이후 미확정으로 남긴다. 재연결 뒤에는 재전송 이력이 없으므로 거래별 실패 안내를 보고 새 UUID로 자동 재전송하지 않는다.
- 같은 계좌의 오래된 성공과 실패는 잔액·안내·전체 갱신 실패 건수에 반영하지 않는다.

- 202는 접수이며 이체 완료가 아니다. 결과는 2초 간격으로 순차 조회하고 약 60초 후 중단한다(진행 중인 개별 요청 제한 12초). POST는 자동 재시도하지 않는다.
- POST 503/응답 유실은 실패 확정이 아니다. 동일 UUID로 GET만 진행한다. GET 404는 결과 미확인, 503은 조회 일시 불가이며 잔액 0이나 이체 실패로 표시하지 않는다.
- 이체 COMPLETED와 FDS 상태를 분리한다. `FDS_INSUFFICIENT_HISTORY`는 관측 이력 부족이며 이미 완료한 이체의 rollback이나 해당 거래의 자동 재평가를 뜻하지 않는다. FDS COMPLETED도 안전한 거래 판정과 다르다.
- `messageFailure`는 MESSAGE 범위 기록이며 requestId 전체의 영구 실패로 확대하지 않는다. 허용 목록의 실패 코드 6개는 사유로 보여 준다(예: "이체 안 됨 · 잔액 부족"). 설명에는 조회 시점에 처리된 이체가 없어 잔액이 바뀌지 않았다는 사실과, 같은 requestId로 다시 보낸 요청의 결과까지 정하지 않는다는 점을 함께 쓴다. 목록 밖 코드는 "처리 실패 기록"으로만 보여 준다(2026-12-19, [설계 결정](DECISIONS.md#잔액-부족은-화면에서-사유로-보여-주고-api의-unknown은-그대로-둔다--2026-12-19)). 현재 API에는 경고 상세/증거 조회가 없어 경고 **건수**와 FDS 상태만 표시한다.
- 금액·64비트 계좌 ID는 JavaScript Number를 거치지 않고 검증된 숫자 문자열로 JSON을 작성·해석한다. 서버와 같은 Long/금액 자릿수 제한을 사용한다.
- 토큰은 탭 메모리에만 보관하며 연결 해제/새로고침 때 지운다. localStorage/sessionStorage/cookie/URL에 저장하지 않는다. 새로고침 후 조회 계좌 목록과 마지막 요청도 사라지므로 필요한 requestId는 따로 보관한다. 연결 해제는 이미 접수된 이체를 취소하지 않는다.
- 같은 서버에만 요청하며 localhost/SSM 로컬 포워딩 또는 HTTPS를 사용한다. 외부 CDN·분석 코드·글꼴 요청이 없다. UI 파일 4개의 GET만 추가 공개하며 API 권한/CORS 기본 거절은 그대로다. CSP로 인라인 실행·외부 리소스·프레임 포함을 제한한다.

## 확인한 범위

- Node 순수 로직 테스트 8개: Long/금액 정밀도, 입력 검증, JSON escaping, 이체/FDS 독립 해석. 2026-11-30에 계좌별 요청 순번 테스트 1개를 추가해 9개다.
- 2026-11-30 화면 로직 테스트 3개(`scripts/demo-ui.test.cjs`): 실제 `demo.js`를 Node VM의 합성 DOM/응답 순서 제어 fetch로 실행해, 같은 계좌의 이전 조회 응답이나 늦은 실패가 최신 잔액을 덮어쓰거나 갱신 실패로 바꾸지 않는지 확인한다. 브라우저·서버·네트워크를 쓰지 않는다.
- 두 Node 테스트 파일은 GitHub Actions `demo-js` job에서도 실행되며 이미지 검사는 이 job과 Java build가 모두 성공해야 시작한다.
- 빠른 Spring MVC/보안 테스트 31개: 공개 정적 파일, CSP, 나머지 경로/메서드 거절, 기존 API 역할 계약. Docker/Testcontainers는 실행하지 않았다.
- 설치된 Chromium + 로컬 **합성 HTTP 응답** 브라우저 검사: 계좌 생성/조회, 고정 중복 본문, 503→404→완료 조회(자동 POST 없음), 조회 중단, 미확인 상태, READER 쓰기 거절, 토큰 비저장, 390px 모바일 가로 넘침 없음. 1440px/390px 스크린샷도 확인했다. 실제 DB/Kafka/Slack end-to-end 증거는 아니다.

```powershell
node --test scripts/demo-core.test.cjs scripts/demo-ui.test.cjs
.\scripts\Invoke-LocalGradle.ps1 test --tests 'com.example.realtime.security.DemoSecurityMvcTest' --tests 'com.example.realtime.security.MvcSecuritySurfaceTest' --tests 'com.example.realtime.security.DemoSecurityConfigurationTest' --console=plain
```

선택 브라우저 검사는 설치된 Puppeteer 모듈 경로 `PUPPETEER_MODULE`, 브라우저 실행 경로 `BROWSER_EXECUTABLE`, D 드라이브 증거 폴더 `DEMO_TEST_OUTPUT`를 현재 프로세스 환경변수로 설정한 뒤 `node scripts/demo-browser.test.cjs`를 실행한다. 스크립트는 임시 로컬 fixture 서버와 별도 브라우저 프로필을 사용하고 종료 시 둘 다 닫는다. 실서버를 호출하지 않는다.

이번 변경은 **로컬 소스만 반영**했다. 현재 EC2의 `sha-c382011...` 이미지에는 이 화면이 없다. EC2/SSM `18080`에서 보려면 추후 별도 새 이미지 빌드·검증·승인 배포가 필요하며 이번에는 하지 않았다. 2026-12-18 AWS 계정이 정지돼 EC2에서 이 화면을 볼 방법은 현재 없다. 15단계 전체 포트폴리오/면접 문서 완료도 아직 아니다.
