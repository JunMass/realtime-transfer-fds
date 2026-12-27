# 웹 데모 전체 테스트 가이드

작성: 2026-10-26 · Windows PowerShell · PC 로컬 전용

이 문서는 **직접 따라 할 테스트 절차와 예상 결과**다. 체크박스가 있다고 테스트를 이미 수행한 것은 아니다. EC2는 켜지 않아도 되며 실제 돈/은행 계좌와 연결되지 않는다. 기존 전체 자동화 테스트를 다시 실행하는 문서도 아니다.

## 0. 오늘의 시작점과 전체 순서

2026-12-18에 이 가이드 전체(선택 항목 포함)를 실행했고 결과는 [15단계 웹 수동 테스트 결과](STAGE_15_MANUAL_TEST.md)에 있다. 그 뒤 로컬 DB에는 계좌 11개(ID 1~11, 계좌번호 접미사 `20261218`)·거래 13건·경고 3건, `transfer-command-dlt`에 메시지 1건이 남아 있다. 거래 13은 같은 날 [화면 캡처](STAGE_15_MANUAL_TEST.md#화면-캡처) 때 보낸 A→B 1,000원이다. 다시 할 때는 계좌번호 접미사를 바꾸고, 1-3의 offset은 0이 아니라 LAG 0인지로 확인한다.

2026-10-26 요청에 따라 로컬 계좌 3개를 초기화했다. 당시 계좌·거래·경고·감사 기록은 0건, Kafka 두 토픽과 Redis도 비어 있었다. 토큰과 DB 구조는 보존했고 웹 서버를 **자동 처리 비활성**으로 다시 켰다. 이 기록은 당시 상태이므로 이후 만든 데이터가 있다면 현재 상태가 우선한다.

진행 순서:

1. Docker/서버 준비 및 처리 활성화
2. OPERATOR 토큰으로 연결
3. 계좌 A/B 생성
4. 정상 이체 → 동일 요청 중복 테스트 → 잔액 부족 테스트
5. 잘못된 입력 및 READER 권한 확인
6. 별도 계좌로 FDS 빈도 탐지 → 관측 이력 준비 후 새 거래 평가
7. 선택: 고액·다수 수취인 탐지, 데이터 보존 확인
8. 기록 보관과 안전한 종료

기본 이체/권한 테스트는 대략 10~15분, FDS 관측 이력 확인까지 하면 추가 대기 약 11분이 필요하다. PC 기동 속도나 오류 확인 시간은 별도다. 시간이 없으면 5번까지 하고 FDS는 다음에 해도 된다.

**주의:** 계좌 ID/거래 ID를 임의로 1·2라고 가정하지 않는다. 화면에 나온 값을 기록한다. 202 응답만 보고 성공으로 판단하지 않는다. 접수 결과가 불명확하면 새 요청을 반복해서 보내지 않는다.

## 1. PC 준비

### 1-1. 터미널 위치와 Docker

저장소 안에서 PowerShell을 연다. 과거 실행 기록의 건수는 해당 PC에서만 관측한 값이다. 기존 Kafka의 로그가 컨테이너 내부에만 남아 있으면 재생성 전에 정상 종료 후 로그를 백업하고 이관한다. [Kafka 볼륨 이관 기록](DECISIONS.md#개발용-kafka-데이터는-버리지-않고-볼륨으로-옮긴다--2026-12-19)을 참고한다.

```powershell
Set-Location -LiteralPath (git rev-parse --show-toplevel)
docker ps -a --format 'table {{.Names}}\t{{.Status}}'
```

Docker Desktop을 켠 상태여야 한다. 아래 명령은 현재 Compose와 동일한 경로를 사용하는 기존 컨테이너에만 적용한다. Kafka 컨테이너의 저장 위치가 예전 경로라면 복사본 검증 후 최신 Compose로 전환하기 전까지 예전 브로커에서 새 이체를 처리하지 않는다. 이름이 다르거나 없으면 임의로 새 환경을 만들지 말고 먼저 확인한다.

먼저 `docker inspect realtime-transfer-fds-kafka-1 --format '{{range .Mounts}}{{.Name}} {{.Destination}}{{println}}{{end}}'`로 `realtime-transfer-fds_kafka-data`의 경로를 확인한다. `/tmp/kraft-combined-logs`이면 예전 구성이다. 브로커를 중지한 채 실제 `/tmp/kafka-logs` 백업과 새 볼륨의 대조가 끝났고 이후 쓰기가 없을 때만 저장소 루트에서 `docker compose up -d --wait postgres redis kafka`로 전환한다. 기존 컨테이너가 교체될 수 있다. 이전 TopicId와 offset을 대조하고, V7 적용 전에는 구버전 Consumer가 중지되고 lag과 미확인 작업이 없는지 확인한다.

이미 해당 볼륨이 `/var/lib/kafka/data`에 연결된 최신 구성이라면 다음처럼 시작한다.

```powershell
docker start realtime-transfer-fds-postgres-1 realtime-transfer-fds-redis-1 realtime-transfer-fds-kafka-1
docker ps --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}'
```

세 컨테이너가 `healthy`가 될 때까지 기다린다. EC2 `fds-demo`나 격리 인수 환경을 조작하는 명령은 이 문서에 없다. `down -v`, volume 삭제, `prune`, DB 초기화 명령은 실행하지 않는다.

### 1-2. 웹 서버를 중복 실행하지 않기

이미 화면이 열려도 Consumer가 비활성이면 이체가 처리되지 않는다. 현재 `Start-LocalDemo.ps1`은 **연결 확인용으로 자동 처리를 끄는 실행기**다. `-EnableProcessing` 같은 옵션은 구현돼 있지 않다.

처리 활성 서버로 바꾸기 전에 기존 앱을 종료한다.

- 직접 실행한 서버: 그 터미널에서 `Ctrl+C`를 누르고 종료를 기다린다.
- 에이전트가 실행해 터미널을 찾지 못한 서버: 이 대화에서 **“로컬 데모 서버만 종료해줘”**라고 요청한다. Docker/DB는 그대로 둔다.
- 8080 사용 중 오류가 나면 새 서버를 반복 실행하거나 모든 Java 프로세스를 강제 종료하지 않는다.

### 1-3. 예전 요청이 남아 있는지 확인

서버를 켜기 전에 실행한다. 조회만 하는 명령이다.

```powershell
docker exec realtime-transfer-fds-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic 'transfer-command(-dlt)?' --time latest
docker exec realtime-transfer-fds-kafka-1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group settlement
```

- 이번 초기화 직후 첫 시작: 두 토픽의 모든 partition 끝 offset이 `0`, `settlement` 그룹 없음은 자연스럽다.
- 이미 직접 테스트한 뒤 재개: offset이 증가해 있는 것이 정상이다. 끝 offset은 메시지 개수와 항상 같지 않다. `CURRENT-OFFSET`과 `LOG-END-OFFSET` 및 LAG를 비교한다.
- **기억나지 않는 메시지/lag, 메시지가 있는데 소비자 그룹 없음, 이전 FDS 대기 작업이 있으면 여기서 멈추고 확인한다.** Consumer/복구를 켜면 과거 작업도 실행될 수 있다. offset reset이나 메시지 삭제로 우회하지 않는다.

### 1-4. 로컬 이체·FDS 활성 서버 실행

처음 초기화 상태이거나 기존 대기 작업을 확인한 뒤에만 실행한다. 이 코드는 **Consumer·FDS 집계·자동 복구만 활성화**한다. Slack과 수동 복구는 계속 끈다. `.env`/토큰 파일/EC2 설정은 바꾸지 않고 현재 프로세스 환경을 사용한 뒤 복원한다.

아래 블록 전체를 PowerShell에 한 번 붙여넣는다. 원문 토큰/해시를 화면에 출력하지 않는다. 별도로 켜진 JVM 옵션이나 테스트 환경이 아니라 이 프로젝트의 로컬 데모 환경에서 실행한다.

```powershell
& {
    $ErrorActionPreference = 'Stop'
    Set-Location -LiteralPath (git rev-parse --show-toplevel)
    if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
        throw '기존 8080 서버를 먼저 종료하세요.'
    }
    .\scripts\Start-LocalDemo.ps1 -PrepareOnly
    $fdsSaved = @{}
    $fdsSha = [Security.Cryptography.SHA256]::Create()
    try {
        foreach ($fdsRole in @('reader', 'operator')) {
            $fdsName = 'DEMO_' + $fdsRole.ToUpperInvariant() + '_TOKEN_SHA256'
            $fdsSaved[$fdsName] = [Environment]::GetEnvironmentVariable($fdsName, 'Process')
            $fdsPath = Join-Path ((Get-Location).Path + '-cache/local-demo-credentials') ($fdsRole + '.token')
            $fdsToken = [IO.File]::ReadAllText($fdsPath).Trim()
            if ($fdsToken -cnotmatch '^[a-f0-9]{64}$') { throw '로컬 토큰 형식을 확인하세요.' }
            $fdsHash = [BitConverter]::ToString($fdsSha.ComputeHash([Text.Encoding]::ASCII.GetBytes($fdsToken))).Replace('-', '').ToLowerInvariant()
            [Environment]::SetEnvironmentVariable($fdsName, $fdsHash, 'Process')
        }
        $fdsToken = $null
        $fdsArgs = '--spring.profiles.active=local --server.address=127.0.0.1 --server.port=8080 ' +
            '--app.kafka.consumer.transfer-command.enabled=true --app.fds.aggregation.enabled=true ' +
            '--app.fds.recovery.enabled=true --app.fds.manual.enabled=false ' +
            '--app.notification.enabled=false --app.notification.dispatch.enabled=false --app.notification.manual.enabled=false'
        .\scripts\Invoke-LocalGradle.ps1 bootRun "--args=$fdsArgs" --console=plain
    } finally {
        foreach ($fdsName in $fdsSaved.Keys) {
            [Environment]::SetEnvironmentVariable($fdsName, $fdsSaved[$fdsName], 'Process')
        }
        $fdsSha.Dispose()
        $fdsToken = $null
        $fdsHash = $null
    }
}
```

`Started RealtimeTransferApplication`이 뜨면 시작 완료다. `bootRun`이 계속 EXECUTING인 것은 서버가 요청을 기다리기 때문이며 끝날 때까지 기다리는 작업이 아니다. 이 터미널은 켜두고 나머지 명령은 **다른 PowerShell 터미널**에서 실행한다.

## 2. 화면 열기와 인증

브라우저에서 [로컬 데모 화면](http://127.0.0.1:8080/demo/index.html)을 연다. 새로고침은 로그인 토큰·조회 목록을 지우지만 DB 데이터를 삭제하지 않는다.

두 번째 PowerShell에서 OPERATOR 토큰을 복사한다.

```powershell
$fdsRoot = git rev-parse --show-toplevel
Get-Content -Raw -LiteralPath (Join-Path "$fdsRoot-cache" 'local-demo-credentials/operator.token') | Set-Clipboard
```

화면 토큰 칸에 붙여넣고 **연결하기**를 누른다. 토큰은 AWS/Slack 토큰이 아닌 이 데모의 비밀번호 같은 값이다. 채팅·스크린샷·Git에는 넣지 않는다. 붙여넣은 뒤 클립보드를 비울 수 있다.

```powershell
Set-Clipboard -Value ''
```

확인할 표시:

| 항목 | 이체 테스트를 시작할 상태 |
| --- | --- |
| 연결 | 인증 연결됨 |
| 서버 준비 상태 | 준비 완료 |
| 이체 Consumer | 실행 중 |
| FDS 집계 | 활성 |
| FDS 처리 대기 | 초기 상태는 0; 조회 실패는 미확인이지 0이 아님 |

Consumer가 비활성이면 **이체를 보내지 않는다**. 새로고침/상태 갱신 뒤에도 같으면 1-4 대신 연결 확인용 실행기로 켠 것은 아닌지 확인한다.

## 3. 기본 테스트 계좌 만들기

‘새 테스트 계좌 만들기’에서 다음 두 계좌를 각각 생성한다.

| 구분 | 계좌번호 예시 | 초기 잔액 | 생성된 ID 기록 |
| --- | --- | ---: | --- |
| A: 출금 | DEMO-A-20261026 | 100000 | ______ |
| B: 입금 | DEMO-B-20261026 | 0 | ______ |

계좌번호는 설명용 문자열, **계좌 ID는 서버가 발급하는 숫자**다. 이미 존재한다면 기존 ID로 조회하거나 날짜/접미사를 바꾼 별도 계좌를 만든다. 생성 버튼을 반복 클릭하지 않는다. 초기화 후 첫 ID는 1부터 시작하지만 중간 실패나 다른 요청이 있었다면 연속 번호를 보장하지 않는다.

- [ ] A 잔액 100,000원, B 잔액 0원
- [ ] 각 계좌 ID를 기록
- [ ] A의 ‘출금으로’, B의 ‘입금으로’를 선택

## 4. 정상 이체

1. 출금 A → 입금 B, 금액 `1000` 입력.
2. **새 이체 요청 보내기**를 한 번 누른다.
3. requestId를 메모한다. 거래 ID가 나오면 함께 기록한다.
4. 이체 상태가 ‘이체 완료’인지 보고 계좌 잔액을 확인한다. 필요하면 ‘상태·잔액 새로고침’을 누른다.

| 확인 대상 | 예상 결과 |
| --- | --- |
| 접수 | 202, 아직 완료를 의미하지 않음 |
| 이체 상태 | 이체 완료 / `COMPLETED` |
| A 잔액 | 99,000원 |
| B 잔액 | 1,000원 |
| A+B 합계 | 100,000원으로 유지 |
| 첫 FDS | 보통 `COMPLETED`. Redis 관측 이력은 짧지만 PostgreSQL에 A의 다른 완료 거래가 없음을 확인했기 때문이다. 누락된 완료 거래가 있으면 DB에서 집계를 보완한다 |

`FAILED / FDS_INSUFFICIENT_HISTORY`가 나와도 **이체 완료 + FDS 평가 실패는 모순이 아니다.** 이체는 완료됐고 후속 분석에 필요한 시간 이력이 아직 부족한 것이다. 전체 처리 실패나 잔액 rollback으로 해석하지 않는다.

## 5. 중복 이체 방어

정상 이체 직후 다른 새 요청을 보내기 전에 한다.

1. 현재 requestId, 거래 ID, A/B 잔액을 기록한다.
2. **같은 요청 다시 보내기**를 한 번 누른다.
3. 조회 결과와 잔액을 다시 비교한다.

- [ ] requestId가 이전과 같다.
- [ ] 거래 ID가 이전과 같다.
- [ ] A 99,000원 / B 1,000원 그대로다.
- [ ] 돈이 두 번 빠지지 않는다.

‘새 이체 요청 보내기’는 새 UUID를 만들어 **다른 거래**를 요청하므로 중복 테스트 버튼이 아니다. 입력란을 수정해도 ‘같은 요청 다시 보내기’는 마지막 제출 때 고정한 계좌/금액을 사용한다. 화면 새로고침 후에는 마지막 요청 정보가 사라진다. 단순히 두 202만 보고 중복 방어 성공으로 판단하지 말고 거래 ID·잔액까지 비교한다.

## 6. 잔액 부족 실패

1. 출금 A → 입금 B 그대로, 금액을 `1000000`으로 바꾼다.
2. **새 이체 요청 보내기**를 한 번 누른다.
3. requestId를 기록하고 ‘API 응답 보기’를 펼친다.

예상 결과:

```json
{
  "transferId": null,
  "transferStatus": "UNKNOWN",
  "messageFailure": {
    "scope": "MESSAGE",
    "code": "INSUFFICIENT_BALANCE"
  }
}
```

실제 응답에는 requestId와 추가 필드가 포함된다. UI의 이체 상태는 ‘이체 안 됨 · 잔액 부족’이고, 설명에 이체하지 않은 이유와 `INSUFFICIENT_BALANCE`가 나온다(2026-12-19 이전 화면은 ‘거래 미확정’). 접수 단계에서는 잔액을 확인하지 않으므로 202 후 비동기 실패가 기록되는 흐름이다.

- [ ] A 99,000원 / B 1,000원 유지
- [ ] 해당 요청의 신규 거래 ID 없음
- [ ] `INSUFFICIENT_BALANCE` 확인

이것은 해당 메시지 시도의 실패 기록이지 requestId 전체가 앞으로 영원히 실패한다는 뜻은 아니다. 여기서는 같은 실패 요청을 다시 보내거나 잔액을 바꿔 재시도하지 않는다.

## 7. 잘못된 입력과 권한

### 7-1. 입력 검증

다음은 각각 입력 후 한 번 눌러 확인한다. 정상 거래가 만들어져서는 안 된다.

| 입력 | 예상 결과 |
| --- | --- |
| 출금·입금 ID 동일 | 동일 계좌 오류 |
| 금액 0 또는 -1 | 금액 검증 오류 |
| 금액 1.001 | 소수 자릿수 오류 |
| 계좌 ID 1.5 | ID 검증 오류 |
| 같은 계좌번호 다시 생성 | 중복 계좌번호 오류 |

일부는 브라우저/JS에서 먼저 막으므로 HTTP 400이 반드시 발생하는 것은 아니다. 이 수동 확인이 서버 검증 테스트 전체를 대신하지 않는다. 완료 후 A/B 조회로 잔액 변화가 없는지 확인한다.

### 7-2. READER 토큰

1. A/B ID와 필요한 requestId를 먼저 메모한다.
2. ‘연결 해제’를 누른다. 기존 화면 목록이 지워지는 것은 정상이다.
3. 아래 명령으로 READER 토큰을 복사해 다시 연결한다.

```powershell
$fdsRoot = git rev-parse --show-toplevel
Get-Content -Raw -LiteralPath (Join-Path "$fdsRoot-cache" 'local-demo-credentials/reader.token') | Set-Clipboard
```

4. A/B ID로 계좌 조회 → 성공해야 한다.
5. 새 계좌번호 `READER-DENIED-20261026`, 잔액 `0`으로 생성 시도 → 권한 오류/403이어야 한다. 계좌가 생성되면 안 된다.
6. 이후 FDS 테스트 전에는 연결 해제 → OPERATOR 토큰으로 다시 연결한다.

화면 연결 성공은 OPERATOR 역할을 뜻하지 않는다. READER도 연결은 되며 쓰기 요청을 서버가 거절한다. 토큰을 틀리게 입력하면 형식 오류 또는 401이 나와야 한다.

## 8. FDS 빈도 탐지 — 별도 계좌로 진행

앞선 A의 거래 시간에 영향을 받지 않도록 **새 출금 계좌**를 사용한다.

| 구분 | 계좌번호 예시 | 초기 잔액 |
| --- | --- | ---: |
| C | FDS-C-20261026 | 100000 |
| D | FDS-D-20261026 | 0 |

1. 생성된 C/D ID를 기록하고 C → D, 1,000원으로 설정한다.
2. **‘새 이체 요청 보내기’를 총 5번** 누른다. 매번 직전 요청의 결과를 확인하고 다음 요청을 보낸다. **5건 모두 5분 안에** 완료되게 한다.
3. ‘같은 요청 다시 보내기’를 5번 누르는 것이 아니다. 중복은 새로운 이체 이력으로 세지 않는다.
4. 다섯 번째 요청의 requestId를 기록하고 결과를 확인한다.

예상 결과(다른 거래가 없다면):

- C 95,000원 / D 5,000원
- 다섯 번째 거래의 탐지 경고 **1건 이상**
- 기본 빈도 규칙은 **5분 동안 5건 이상**, 코드명 `HIGH_FREQUENCY`
- 직전 결과를 확인하고 보냈다면 다섯 번째 거래의 FDS도 보통 `COMPLETED`이고, 경고 evidence의 history_status는 `DATABASE_VERIFIED`다. 앞선 거래가 모두 Redis에 기록됐음을 PostgreSQL 대조로 확인했다는 뜻이다. Redis에 빠진 완료 거래가 있으면 `DATABASE_REBUILT`로 집계한다. 한도를 넘으면 `INCOMPLETE`로 남긴다.

현재 화면은 경고 건수만 보여준다. 규칙 이름/evidence는 아래 선택 SQL로 확인한다. Alert를 임의로 추가/수정하지 않는다.

```powershell
docker exec realtime-transfer-fds-postgres-1 psql -X -U realtime_transfer -d realtime_transfer -c "SELECT transfer_id, rule_code, evidence->>'observedValue' AS observed_value, evidence->>'threshold' AS threshold, evidence->>'historyStatus' AS history_status, notification_status FROM fraud_alert ORDER BY id;"
```

FDS는 사후 탐지이므로 경고가 생겨도 이미 완료한 이체를 자동 취소하지 않는다. Slack을 끈 이번 테스트에서는 알림 상태 PENDING이 남을 수 있다.

## 9. FDS 관측 이력 준비 후 새 거래

1. C의 **첫 이체 시각부터 약 11분** 기다린다. 서버를 켠 시각이 기준이 아니다.
2. 그동안 서버/Redis를 유지하고 C에서 추가 이체하지 않는다. 이력이 한 시간 이상 방치돼 만료됐다면 다시 준비해야 한다.
3. C → D, 1,000원을 **새 이체 요청**으로 한 번 더 보낸다.

예상 결과:

- 새 거래의 이체 `COMPLETED`
- 새 거래의 FDS `COMPLETED`, 정상 조건이면 `failureCode=null`
- C 94,000원 / D 6,000원
- 이번 새 거래의 경고 0건(기본 설정, 다른 거래가 없고 이전 빈도 구간이 지난 경우)

이전 이력 부족 거래를 계속 조회한다고 자동으로 COMPLETED로 바뀌는 것은 아니다. **이력 준비 후 새 거래**로 확인한다. FDS COMPLETED는 평가를 마쳤다는 뜻이며 “무조건 안전한 거래” 판정이 아니다.

## 10. 추가 규칙 확인 — 선택

기본 규칙 설정을 바꾸지 않았을 때의 절차다. 앞선 계좌의 합계를 바꾸지 않도록 별도 계좌로 한다.

### 고액 이체 합계

- 새 E 계좌 초기 10,000,000원, 새 F 계좌 초기 0원.
- E → F로 5,000,000원을 새 요청 한 번으로 이체.
- 기본 규칙은 10분 합계 5,000,000원 이상이므로 `HIGH_AMOUNT_SUM` 경고를 예상한다.
- 이체 후 E/F 각각 5,000,000원. 이력이 짧으면 경고와 FDS 전체 FAILED가 함께 나올 수 있다.

### 여러 수취인

- 새 G 계좌 초기 100,000원, 새 수취인 H/I/J/K 각각 0원.
- G에서 서로 다른 수취인 4명에게 각 1,000원을 **10분 안에** 새 요청으로 보낸다.
- 네 번째 거래에서 `MANY_DISTINCT_RECIPIENTS` 경고를 예상한다. 실제 rule_code는 위의 읽기 전용 SQL로 확인할 수 있다.
- G 96,000원, H/I/J/K 각각 1,000원.

전체 시나리오를 반드시 한 번에 할 필요는 없다. 기본 이체·중복·실패·빈도 확인 후 선택해서 진행한다.

## 11. 재시작 후 데이터 보존 — 선택

먼저 모든 요청 결과를 확인하고 새 요청을 멈춘다. 계좌 ID·잔액·대표 requestId를 기록한다.

1. 서버 터미널에서 `Ctrl+C`로 앱을 종료한다.
2. 아래 명령으로 기존 로컬 저장소 3개를 중지했다 다시 켠다. 삭제/재생성이 아니다.

```powershell
docker stop --timeout 60 realtime-transfer-fds-kafka-1 realtime-transfer-fds-redis-1 realtime-transfer-fds-postgres-1
docker start realtime-transfer-fds-postgres-1 realtime-transfer-fds-redis-1 realtime-transfer-fds-kafka-1
```

3. healthy를 확인한 뒤 먼저 연결 확인용으로 `Start-LocalDemo.ps1`을 실행한다.
4. 화면 새로고침 → OPERATOR 토큰 재연결 → 기록한 계좌 ID/UUID로 조회한다.
5. 잔액과 과거 이체 결과가 보존됐는지 비교한다. 화면 목록이 비어 있는 것과 DB가 비어 있는 것은 다르다.

이 재시작에서는 Consumer/FDS가 다시 비활성이다. 이체를 이어 하려면 1-3~1-4 절차를 따른다. Redis 관측 이력은 TTL이 있어 장시간 종료 후 사라질 수 있으며 이를 PostgreSQL 거래 유실로 해석하지 않는다. 정상 재시작 확인은 강제 장애/디스크 손상 복구 보장이 아니다.

## 12. 자주 만나는 상황

| 화면/현상 | 의미와 조치 |
| --- | --- |
| 페이지 연결 안 됨 | Docker와 Spring Boot 서버 실행부터 확인. EC2를 켤 필요 없음 |
| 토큰 연결 401 | OPERATOR/READER 원문 파일을 다시 복사. Bearer 접두사·해시를 입력하지 않음 |
| 쓰기 403 | READER로 연결했는지 확인 |
| 조회 목록 없음 | 새로고침/연결 해제로 탭 목록만 초기화됐을 수 있음. 기존 ID 조회 |
| 202 후 결과가 안 나옴 | Consumer 실행 상태 확인. 새 요청을 반복 전송하지 않음 |
| 404 / 결과 미확인 | 실패 확정이 아님. 같은 UUID로 결과 조회 |
| 503 / 응답 불명 | 접수됐을 가능성이 있음. 새 UUID로 다시 보내지 말고 기존 UUID부터 확인 |
| 자동 조회 종료 | 약 60초 조회 제한. requestId를 보존하고 결과 조회 재실행 |
| 이체 완료 + FDS 평가 실패 | 실패 코드 확인. 이력 부족이면 9절의 새 거래로 평가 확인 |
| 경고가 있는데 Slack 안 옴 | 이 문서는 알림을 끄고 테스트하므로 정상 |
| 80% EXECUTING / bootRun | 서버가 실행 중이라 정상. 테스트가 끝나면 Ctrl+C |
| Ctrl+C 뒤 "일괄 작업을 끝내시겠습니까 (Y/N)?" | `gradlew.bat`의 질문이다. `Y`를 누르면 프롬프트로 돌아온다. 앱 종료는 8080 해제로 확인한다 |

원인을 모르겠으면 **토큰은 빼고** requestId·이체/FDS 상태·오류 코드·계좌 잔액·시간만 기록한다. 미확정 요청을 새 UUID로 반복 발행하거나 DB를 수동으로 고쳐 통과시키지 않는다.

## 13. 결과 기록표

아래 표를 복사해 본인 결과를 채운다. 토큰은 기록하지 않는다. ‘선택’ 항목은 안 했다면 미실행으로 남긴다.

| 항목 | 실제 결과 / requestId / 잔액 | 판정 |
| --- | --- | --- |
| 인증 및 Consumer/FDS 활성 | | 미실행 |
| A/B 계좌 생성 | A ID: / B ID: | 미실행 |
| 정상 1,000원 이체 | | 미실행 |
| 같은 요청 중복 방어 | | 미실행 |
| 잔액 부족 | | 미실행 |
| 잘못된 입력 | | 미실행 |
| READER 조회/쓰기 거절 | | 미실행 |
| C/D 5회 빈도 탐지 | | 미실행 |
| 11분 이후 새 거래 평가 | | 미실행 |
| 선택: 고액/다수 수취인 | | 미실행 |
| 선택: 재시작 보존 | | 미실행 |

## 14. 종료와 다음 재개

1. 마지막 요청 결과를 확인하고 ID/결과를 메모한다.
2. 웹의 ‘연결 해제’를 누른다. 이미 보낸 이체를 취소하는 기능은 아니다.
3. 서버 실행 터미널에서 `Ctrl+C` 후 종료를 기다린다.
4. `docker stop --timeout 60 realtime-transfer-fds-kafka-1 realtime-transfer-fds-redis-1 realtime-transfer-fds-postgres-1`을 실행한다.
5. Docker Desktop을 종료하고 PC를 정상 종료해도 된다. 볼륨/토큰 파일을 삭제하지 않는다.

다음에 이어 할 때는 기존 계좌를 ID로 조회한다. 전체 데이터를 지우고 싶으면 삭제 대상을 확인하고 백업한 뒤 별도 초기화해야 한다. 브라우저 새로고침이나 Docker 재시작은 초기화 방법이 아니다.

## 범위와 참고

이번 문서는 웹에서 할 수 있는 기능 시연 절차다. 실제 Slack 발송/재시도·수동 복구·강제 장애·동시성 부하·EC2 배포·전체 Testcontainers suite는 포함하지 않는다. 별도 단계별 인수 문서를 따른다.

- [화면 사용법·보안·현재 검증 범위](DEMO_UI.md)
- [API 응답 계약](API_SPEC.md)
- [데모 권한과 토큰](DEMO_SECURITY.md)
- [규칙 설정](../src/main/resources/application.yml)
- [규칙 평가 구현](../src/main/java/com/example/realtime/fraud/rule/FdsRuleEvaluator.java)
- [현재 진행 상황](PROGRESS.md)
