# 격리 이미지 실행 안내 — 13-3

2026-10-04: 아래 설정을 이용한 [13-5 실제 인수](STAGE_13_ACCEPTANCE.md)에서 기동·HTTP·DB·종료를 확인했다. 반복 실행은 [전용 스크립트](../scripts/Test-ContainerImage.ps1)로 수행했으며 수동 예제 블록 전체를 그대로 실행한 것은 아니다. **보안 패치 후 로컬 Linux gate도 통과했지만 공개 배포 승인은 아니다.** 이 문서는 운영 배포나 이체/FDS 종단 데모가 아니라 이미지 기동·인증 확인용이다.

## 기존 환경과 분리

- [전용 Compose](../compose.image-smoke.yml)를 단독 `-f`로 사용한다. 기존 `docker-compose.yml`과 merge하지 않는다. 프로젝트 이름은 명령에도 `-p fds-image-smoke`로 지정한다.
- 앱·PostgreSQL·Redis·Kafka는 별도 Compose 네트워크에서 통신한다. 기존 DB/volume/network를 참조하지 않으며 Flyway는 전용 `image_smoke` DB에만 적용된다.
- 호스트에는 앱의 `127.0.0.1:18080`만 공개한다. 인프라 포트와 Kafka UI는 공개하지 않는다. 이 네트워크 분리는 호스트/Docker 관리자에 대한 보안 경계나 완전한 외부 통신 차단을 의미하지 않는다.
- [비밀 없는 변수 파일](../compose.image-smoke.env)을 `--env-file`로 명시하여 기존 `.env` 자동 로드를 피한다. 이 파일에 비밀을 저장하지 않는다. [Compose 변수 규칙](https://docs.docker.com/compose/how-tos/environment-variables/variable-interpolation/)상 같은 이름의 셸 변수가 우선한다.
- 앱의 prod 프로필·내부 DNS·기능 비활성화 값을 명시한다. 호스트의 기존 DB/Slack/Consumer 환경변수를 통째로 전달하지 않는다. `IMAGE_SMOKE_*`만 이 안내에서 사용한다.
- 앱은 non-root, read-only root filesystem, 128MiB `/tmp`, capability 제거로 실행하도록 설정했다. 메모리 한도는 앱 1GiB/DB 512MiB/Redis 128MiB/Kafka 1GiB이며 앱 heap은 512MiB다. 실제 자원 여유·기동 가능 여부는 종료 인수에서 확인한다.

## 13-5에서 실행할 순서 (PowerShell 5.1 이상)

저장소 루트에서 실행한다. Docker CLI가 PATH에 없으면 Docker Desktop의 `docker.exe` 위치를 확인해 PATH를 준비한다. 실제 토큰/URL을 채팅에 붙이지 않는다.

### 1. 일회용 자격 증명 준비

[데모 보안 문서](DEMO_SECURITY.md)의 `New-DemoCredential` **함수 정의만** 먼저 실행한다. 그 문서의 `bootRun`은 실행하지 않는다. 이어 아래를 같은 PowerShell 창에서 실행한다. 값이 화면에 출력되지 않도록 변수 할당 형태를 유지한다.

```powershell
$imageReader = New-DemoCredential
$imageOperator = New-DemoCredential
$imageDb = New-DemoCredential
$env:IMAGE_SMOKE_READER_HASH = $imageReader.Hash
$env:IMAGE_SMOKE_OPERATOR_HASH = $imageOperator.Hash
$env:IMAGE_SMOKE_DB_PASSWORD = $imageDb.Token
$smokeCompose = @('compose', '--env-file', 'compose.image-smoke.env', '-p', 'fds-image-smoke', '-f', 'compose.image-smoke.yml')
docker @smokeCompose config --quiet
if ($LASTEXITCODE -ne 0) { throw 'Compose 설정 확인 실패' }
```

`config`/`config --environment` 전체 출력이나 `docker inspect`의 Env 출력은 비밀번호/해시를 노출할 수 있으므로 공유하지 않는다. 필수 변수가 비어 있으면 Compose가 거절하며 해시의 형식·중복 검증은 앱 기동 때 수행한다.

### 2. 이미지 준비와 기동

기존 미커밋 작업을 commit SHA 산출물로 표시하지 않도록 `local-dirty`를 사용한다. 별도 CI 이미지 사용 때는 `IMAGE_SMOKE_APP_IMAGE`를 로컬에 있는 검증 대상 태그로 지정한다. 앱은 `pull_policy: never`이고 자동 build도 없으므로 이미지가 없으면 기동에 실패한다.

```powershell
docker build --platform linux/amd64 --build-arg VCS_REF=local-dirty -t realtime-transfer-fds:local-dirty .
if ($LASTEXITCODE -ne 0) { throw '이미지 빌드 실패' }
docker @smokeCompose ps -a
```

기존 `fds-image-smoke` 작업이 보이면 소유자를 확인하고 재사용/정리 여부를 먼저 결정한다. 오래된 DB volume을 보존했다면 비밀번호도 기존 값이 필요하다. PostgreSQL 초기 비밀번호는 기존 volume의 비밀번호를 자동 변경하지 않는다. loopback 18080이 사용 중이면 기존 프로세스를 끄지 말고 비어 있는 포트를 `IMAGE_SMOKE_HTTP_PORT`에 설정한다.

```powershell
docker @smokeCompose up -d --wait --wait-timeout 180
if ($LASTEXITCODE -ne 0) { throw '기동 실패: 전용 스택 로그 확인 후 중단' }
docker @smokeCompose logs --tail 80 app
```

인프라에는 healthcheck가 있지만 앱에는 별도 Docker healthcheck를 추가하지 않았다. 따라서 `up --wait` 성공은 앱 HTTP 준비 완료의 증거가 아니다. 앱 로그에서 `Started RealtimeTransferApplication`을 확인하고 아래 HTTP를 확인한다. 60초 안에 준비되지 않으면 반복 재시작하지 말고 전용 로그로 원인을 확인한다.

### 3. 최소 HTTP 확인

```powershell
$smokePort = if ($env:IMAGE_SMOKE_HTTP_PORT) { $env:IMAGE_SMOKE_HTTP_PORT } else { '18080' }
$smokeBase = "http://127.0.0.1:$smokePort"
Invoke-RestMethod "$smokeBase/actuator/health" -TimeoutSec 5
Invoke-RestMethod "$smokeBase/actuator/health/readiness" -TimeoutSec 5 `
    -Headers @{ Authorization = "Bearer $($imageReader.Token)" }
```

정상 준비 시 `UP`을 기대한다. 보호 경로를 토큰 없이 요청하면 401, 새 DB에서 READER로 계좌 1을 조회하면 404 `ACCOUNT_NOT_FOUND`가 예상된다. 404는 인증 실패나 기동 실패가 아니다. Consumer/FDS/Slack은 모두 꺼져 있고 Topic도 만들지 않는다. 이 설정으로 이체 요청·실제 Slack 발송을 시험하지 않는다. 역할별 403/400 등 상세 인수는 13-5에서 기록한다.

### 4. 종료와 데이터 보존

```powershell
docker @smokeCompose stop
if ($LASTEXITCODE -ne 0) { throw '전용 스택 종료 실패' }
```

앱 종료 대기는 최대 30초이며 실제 SIGTERM 수신/정상 종료는 인수에서 확인한다. 일반 `stop`은 전용 DB volume을 보존한다. **시험 데이터를 폐기하기로 확인한 경우에만** 아래 명령을 실행한다. `fds-image-smoke`의 컨테이너/네트워크와 `fds-image-smoke_smoke-postgres` 및 이 스택의 익명 volume이 제거되며 백업 없이는 복구할 수 없다. 다른 프로젝트를 대상으로 바꾸거나 `docker system prune`을 실행하지 않는다.

```powershell
docker @smokeCompose down --volumes
if ($LASTEXITCODE -ne 0) { throw '전용 스택 정리 실패' }
```

정리 후에는 위에서 만든 셸의 `IMAGE_SMOKE_*`와 `$imageReader`, `$imageOperator`, `$imageDb` 변수를 삭제하거나 창을 닫는다. DB를 보존했다면 비밀번호를 안전하게 보관해야 재사용할 수 있다. 13-4 [CI 연결](IMAGE_CI.md)은 작성했고 13-5 실제 빌드·실행은 확인했다. 보안 패치 후 Linux gate 재검증도 통과했다. 원격 CI 실제 확인도 완료했으며 공개 배포는 별도 14단계다.
