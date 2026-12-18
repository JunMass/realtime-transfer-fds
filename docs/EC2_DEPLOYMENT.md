# EC2 접근 제한 데모 배포 — 14단계

> **2026-12-18 AWS 계정 정지:** 사용자 보고로 AWS 계정이 정지돼 이 문서의 EC2·SSM·S3 절차를 지금은 실행할 수 없다. 아래 내용은 정지 전 기록이다. 정지 사유와 인스턴스·볼륨·S3 객체가 남아 있는지는 확인하지 않았다. 지금 확인할 수 있는 데모는 [로컬 실행](LOCAL_DEMO_TEST_GUIDE.md)뿐이다.

## 현재 운영 기준 — 2026-10-21

**합의한 개인 비공개 단일 EC2/SSM 데모의 14단계 구현·인수와 문서 마무리를 완료했다.** [수동 운영·보관 기준](STAGE_14_OPERATIONS.md)에 재개/중지·관측·장애 대응과 백업/비용 경계를, [단계 복습](STAGE_14_REVIEW.md)에 구현·검증 설명·예상 면접 질문·한계를 정리했다. 이번 마무리는 문서 작업이며 추가 EC2 실험·전체 테스트·scan·AWS 설정 변경·서버 중지를 실행한 결과가 아니다.

**원본 `fds-demo`는 검증한 새 이미지 5개로 교체되어 실행 중이다. 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`이다.** 기존 6개 volume과 원본 자격 증명을 이 설정에 명시적으로 연결했다. 앱은 `sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`, 인프라는 최종 OpenSSL/zlib/LZ4 보완 후보이며 정확한 식별값과 근거는 [교체 기록](DEPLOYMENT_REPLACEMENT.md), [최신 진행](PROGRESS.md)을 따른다. Nginx host bind는 `127.0.0.1:8080`이고 저장소 포트는 외부에 공개하지 않았다.

최초 비활성 기동의 health·인증 readiness/info HTTP 200, 원본 계좌 2개/거래 7건/Alert 1건·잔액 984000/16000 및 Kafka finalized metadata `3.9-IV0`/kraft `0`·기존 TopicId·3개 partition을 확인했다. 이후 앱만 재생성해 Consumer·FDS 집계·자동 복구 3개를 true로 켰고 수동 FDS·알림·dispatch·수동 알림 4개는 false로 유지했다. 이 값은 위 JSON에 고정돼 있으므로 과거 `deploy/deployment.env`를 수정하는 것만으로 현재 실행 구성이 바뀌지 않는다.

사용자 실행 `ORIGINAL_DUPLICATE_RESULTS_COLLECTED`(UTC 06:18:45 무렵): 동일 requestId `fd500014-0021-4000-8000-000000000001`의 1,000원 POST 두 번 모두 202였고 신규 거래는 id 8 한 건만 저장됐다. 거래 합계 8건·잔액 983000/17000·기존 Alert 1건을 확인했다. Kafka source end는 9→11, group committed/end=11/11·LAG=0, DLT=0이다. 원본 거래의 이체는 COMPLETED이고 FDS는 `FAILED/FDS_INSUFFICIENT_HISTORY`·시도 1회·다음 재시도 없음이다. 복구 스캔 COMPLETED·FDS PENDING 0·알림 PENDING 1/비활성도 관측했다. FDS 준비 후 완료·빈도·DLT·정상 재기동은 같은 최종 후보의 앞선 격리 인수 근거와 구분하며 원본에서 다시 반복하지 않는다.

교체 전 `/var/backups/fds-preupgrade-uDX706BL`의 6개 volume/설정 등 11개 파일 checksum OK·표시 사용량 77M를 보존했다. 이는 교체 전 7거래 복구 경계로 현재 8거래까지의 쓰기나 무손실 downgrade를 포함하지 않는다. 기존 S3 백업도 과거 경계이며 이번 private 설정 백업을 S3에 올렸다는 뜻이 아니다. 운영·유지보수/고지 경계는 위 연결 문서에 정리했으며 독립 호스트 DR·공개 배포·법적 적합성 승인까지 완료한 것은 아니다. 보관 일수·삭제·비용 알림/lifecycle의 실제 설정은 별도 사용자 결정으로 남기고 임의 실행하지 않았다.

**아래 base Compose `up`·env 변경·이미지 준비/백업 예시는 2026-10-04 최초 배포의 이력이다. 현재 재기동이나 rollback에 그대로 실행하지 않는다.** 재개할 때는 현재 JSON·고정 이미지·기존 volume과 실제 서버 상태를 먼저 확인한다. 과거 설정으로 태그만 되돌리는 것은 데이터 rollback이 아니다.

현재 구성의 중지 안내만 아래에 둔다. **문서화한 명령이며 아직 실행한 결과는 아니다.** 컨테이너/volume을 삭제하지 않는다.

```bash
sudo env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin COMPOSE_DISABLE_ENV_FILE=1 \
  docker compose --project-directory /opt/fds-promote-kgeh6psb \
  -p fds-demo -f /opt/fds-promote-kgeh6psb/compose.promotion.json stop --timeout 60
```

SSM 터널/브라우저 종료나 위 컨테이너 중지는 EC2 인스턴스 중지가 아니다. 실습 종료 시 사용자가 AWS 콘솔에서 EC2 Stop을 별도로 수행하고 중지 상태를 확인한다. 현재 실행 상태를 중지 완료로 기록하지 않으며, 예산 알림·S3 lifecycle·보관 파일 삭제를 새로 설정하거나 실행한 것은 아니다.

## 최초 배포와 이전 준비 기록 — 2026-10-04~05

2026-10-05 후보 구성 준비: [별도 override·식별값 확인·교체/복귀 기준](DEPLOYMENT_REPLACEMENT.md)을 추가했다. 기존 Compose와 아래 과거 export는 보존했다. 새 후보/clean 앱 전달 묶음은 아직 없으며 EC2에서 override를 사용해 `up`하지 않는다. 실제 원본 데이터/metadata 변경 없이 로컬 구문/증거만 확인했다.

2026-10-05 Kafka 추가 보완: 개발 PC에서 별도 4.2.2 후보 strict build/짧은 확인·high gate를 통과했다(Critical/High 0/0). 유지보수 인수·최종 이미지/커밋 연결·실제 교체/데이터 및 앱 호환성·rollback은 후속이다. EC2 Kafka 3.9.0/데이터는 변경하지 않았다. [최신 결과](STAGE_14_IMAGE_SCAN.md), [후보 범위](../deploy/images/kafka4.README.md)를 따른다.

2026-10-05 추가: Nginx·Redis·PostgreSQL zlib backport 후보는 개발 PC에서 build/짧은 검증·scan exit 0을 확인했다. 자체 패키지 인식/유지보수 인수와 Kafka 대응은 남으며 실제 EC2 이미지/데이터는 변경하지 않았다. [최신 근거와 한계](STAGE_14_IMAGE_SCAN.md)를 확인한다.

현재 완료/미완료의 통합 요약은 **[14단계 상세 진행 정리·남은 작업](STAGE_14_STATUS.md)**를 먼저 확인한다. 아래 실행 절차와 날짜별 결과에는 당시의 “다음 작업/미확인” 표현이 남아 있다. 후속 결과가 있는 항목은 후속 기록과 상세 정리의 현재 상태를 우선한다.

2026-10-04: 사용자 EC2/SSM에서 기동·역할 접근·Flyway V1~V6·Topic 준비·Consumer/FDS/자동 복구 활성화·실제 이체/중복·빈도 Alert·이력 준비 후 FDS 완료·정상 재기동 보존·DB 백업/별도 DB 복원을 확인했다. PC SSM 터널/익명 health와 비공개 S3 백업의 암호화·재다운로드 무결성/형식도 사용자 결과로 확인했다. 에이전트의 직접 AWS/EC2 인수 결과가 아니며 보관/정리 정책·이미지/운영 보완·단계 종료의 전체 검증/면접 복습은 남아 있다.

## 최초 배포 범위와 당시 서버 정보 — 2026-10-04

아래 크레딧·요금·사양은 2026-10-04의 표시/확인 이력이며 현재 잔액·요금·플랜을 재조회한 값이 아니다. 사용자 확인: 무료 플랜, 크레딧 $128.25/플랜 잔여 약 65일, 도메인 없음. 서울 리전 Ubuntu 24.04 x86_64 / m7i-flex.large(2 vCPU, 8 GiB)를 생성하고 SSM 터미널에서 Compose v5.6.0 및 `hello-world` 실행을 확인했다. OS·사양·디스크·보안 그룹은 사용자가 설정한 내용이며 에이전트가 AWS API로 재조회한 결과는 아니다. 디스크 목표는 암호화한 gp3 30 GiB, 역할은 `fds-demo-ec2-role` + `AmazonSSMManagedInstanceCore`, 인바운드는 없다.

표시 요금 기준 EC2 $0.11771/h + 공인 IPv4 $0.005/h, 디스크·스냅샷·전송 등은 별도다. 항상 켜 두지 않고 실습 종료 후 EC2 **중지**를 사용한다. 브라우저 종료는 서버 중지가 아니다. 중지 중에도 EBS 보관 비용은 발생한다. 크레딧 만료와 무료 플랜 종료를 구분하고 비용 화면의 실제 사용량을 확인한다. 예산 알림 설정은 아직 실행하지 않았다.

이번 배포는 Session Manager 터널로만 접근한다. [Compose](../compose.deploy.yml)는 Nginx의 `127.0.0.1:8080`만 호스트에 공개한다. 앱·DB·Redis·Kafka는 같은 Docker 네트워크의 내부 DNS로 통신하며 외부 포트와 Kafka UI가 없다. 퍼블릭 IP는 패키지/이미지/SSM 아웃바운드에 사용한다. 기본 VPC의 인터넷 경로와 아웃바운드 연결을 전제로 한다.

외부 구간은 SSM의 암호화된 연결을 사용하지만 **Nginx HTTPS 인증서·공개 도메인 배포를 완료한 것은 아니다**. 인터넷에 HTTP/8080을 열거나 토큰을 평문 HTTP로 전송하지 않는다. 공개 데모 URL과 TLS는 별도 결정·검증 대상으로 남긴다. 단일 EC2/DB/broker라 장애 시 전체 서비스가 중단되며 금융 운영 시스템 수준의 가용성을 제공하지 않는다.

## 파일과 이미지 준비

EC2의 배포 루트는 `/opt/realtime-transfer-fds`로 정한다. 아래 파일은 같은 상대 구조로 전달한다.

- `compose.deploy.yml`
- `deploy/nginx.conf`
- `deploy/deployment.env.example`
- 이 안내

앱은 서버에서 자동 빌드하거나 최신 태그를 자동 pull하지 않는다. `DEPLOY_APP_IMAGE`는 서버에 미리 로드한 **검증된 이미지의 정확한 태그/참조**로 설정한다(`pull_policy: never`). 코드 SHA/revision, image ID와 [13단계 인수 결과](STAGE_13_ACCEPTANCE.md)의 대응을 확인한다. 기존 CI는 이미지 게시를 하지 않는다. 아래 export는 인수한 **로컬 `local-dirty` 이미지**를 사용하며 clean SHA의 CI 이미지와 동일하다고 주장하지 않는다. 아직 미전달 이미지가 있는 것처럼 `up`을 실행하지 않는다. 이미지가 같아도 새 배포 구성은 기존 smoke 결과만으로 검증되지 않는다.

Nginx는 공식 `1.30.5-alpine`을 사용하고 다른 인프라는 기존 버전을 유지한다. 이 태그들은 digest 고정이 아니며 **인프라 이미지 보안 검사 통과를 주장하지 않는다**. 배포할 실제 digest 고정과 이미지 검사/필요한 보완을 종료 인수에 포함한다. 앱 코드와 기존 Dockerfile/CI/로컬 Compose는 변경하지 않는다.

non-root/read-only Nginx는 client/proxy뿐 아니라 fastcgi/uwsgi/scgi의 임시 경로도 `/tmp`로 설정한다. [NGINX 유지보수자의 안내](https://github.com/nginx/docker-nginx-unprivileged#troubleshooting-tips)를 대조하여 누락된 3개 경로를 첫 기동 전 보완했다. 최초 전달 묶음에는 이 보완이 없으므로 이미 전달한 EC2의 `deploy/nginx.conf`에도 `http` 블록 안에 `fastcgi_temp_path /tmp/fastcgi;`, `uwsgi_temp_path /tmp/uwsgi;`, `scgi_temp_path /tmp/scgi;`를 추가한다. 묶음 자체와 앱 이미지를 재생성하거나 비밀 파일을 덮어쓰지 않는다. 설정 보완 후 서버 파일의 checksum은 최초 전달 묶음의 값과 달라지므로 전송 당시 검증과 후속 변경을 구분한다.

## 전달 묶음과 비공개 S3

로컬 PowerShell에서 [export 스크립트](../scripts/Export-DeploymentBundle.ps1)를 실행한다. Docker Desktop이 필요하지만 컨테이너를 기동하거나 이미지를 재빌드하지 않는다.

```powershell
.\scripts\Export-DeploymentBundle.ps1
```

`build/deployment/<시각-고유값>/fds-deployment.tar.gz`와 별도 SHA-256 파일을 생성한다. 기존 출력은 덮어쓰지 않는다. 묶음에는 위 네 파일·`app-image.tar`·`bundle-manifest.json`·`SHA256SUMS`만 포함한다. 실제 `.env`, DB 비밀번호, Slack URL, AWS 자격 증명, 토큰은 복사하지 않는다. 이미지의 모든 내용에 대한 새로운 secret scan을 수행했다는 뜻은 아니다.

기준은 로컬 image index `sha256:64e6b87d5c418e21202472038eda9d483be0aa89689c26405723742b489f7804`, 실제 config digest `sha256:0a37489beadaa777095b4da6c99763acce1f639935ef14a279ff7ef9b81cb97e`다. export된 config 바이트의 SHA-256을 직접 확인하고 기존 Linux 보고서의 image ID/Critical 0/High 0과 대조한다. **이전 인수 증거 재사용이며 새 보안 검사나 clean 커밋 재현 빌드가 아니다.** Docker Desktop의 index ID와 Linux 엔진의 config ID를 혼동하지 않는다. 재빌드/다른 이미지에는 이 고정 기준을 재사용하지 않고 새 인수를 진행한다.

사용자 EC2의 load 뒤 inspect ID는 `sha256:23c5c923fc3c0d603b787971e928620ba2b3f7172e0294b85335b2c68b05ad1f`였다. 이 값은 export된 OCI index가 참조하는 Linux amd64 **manifest digest**와 정확히 일치하며, 해당 manifest가 가리키는 config는 위 `0a37489b...`다. 에이전트는 전달 archive의 manifest 바이트를 메모리로 읽어 SHA-256까지 대조했다. index/manifest/config의 서로 다른 digest를 같은 종류의 ID로 비교하지 않는다. EC2 실제 load/platform/revision 결과는 사용자 출력으로 확인했으며 에이전트가 AWS/EC2 API로 직접 조회한 것은 아니다.

사용자가 AWS 콘솔에서 전달한다. 에이전트가 S3를 생성하거나 업로드한 결과가 아니다.

1. 서울 리전의 **일반용 S3 버킷**을 만든다. 예: `fds-demo-artifacts-<고유접미사>`. 모든 퍼블릭 액세스 차단 ON, ACL 비활성화, 기본 SSE-S3 암호화, 버전 관리 OFF를 유지한다. 별도 KMS 키/웹사이트/공개 정책을 추가하지 않는다. 저장·요청 비용도 크레딧을 사용하므로 전달 후 해당 객체만 정리한다.
2. 생성한 `.tar.gz` 한 개를 업로드한다. IAM 권한 오류가 나면 공개 설정으로 해결하거나 관리 권한을 무작정 추가하지 않고 오류를 확인한다.
3. 객체 선택 → **객체 작업 → 미리 서명된 URL로 공유** → 약 15분을 지정한다. [AWS 공식 절차](https://docs.aws.amazon.com/AmazonS3/latest/userguide/ShareObjectPreSignedURL.html)를 따른다. 이 URL은 다운로드 권한이므로 채팅·Git·로그에 붙이지 않는다. EC2 역할은 SSM 전용으로 유지하며 SSH 포트/장기 access key를 추가하지 않는다.
4. SSM 터미널에서 `bash`를 실행한 뒤 URL을 화면에 표시하지 않고 입력한다. 한 명령씩 실행한다. `set -x`가 켜진 환경에서는 실행하지 않는다.

```bash
set +x
fdsTransferDir=$(mktemp -d /tmp/fds-transfer.XXXXXXXX)
read -r -s -p 'S3 download URL: ' fdsBundleUrl
printf '\n'
```

AWS 콘솔에서 복사한 HTTPS S3 URL만 입력한다. 다음 명령은 따옴표·역슬래시·제어 문자가 섞인 입력을 거절하고 URL을 curl 명령 인자/셸 이력에 남기지 않는다. 실패하면 다음 추출 단계로 진행하지 않는다.

```bash
if [[ "$fdsBundleUrl" =~ ^https://[A-Za-z0-9.-]+\.amazonaws\.com/[^\"\\[:space:]]+$ ]]; then printf 'url = "%s"\n' "$fdsBundleUrl" | curl --config - --proto '=https' --fail --silent --show-error --output "$fdsTransferDir/fds-deployment.tar.gz"; else printf 'Invalid S3 URL\n'; fi
unset fdsBundleUrl
sha256sum "$fdsTransferDir/fds-deployment.tar.gz"
```

출력 SHA-256을 **로컬 export 출력/sidecar 파일과 직접 비교**한다. 다르면 중단한다. 일치한 다음에만 새 빈 `/opt/realtime-transfer-fds`에 추출한다. 기존 배포 경로가 있으면 덮어쓰지 않는다. `SHA256SUMS`로 내부 파일을 확인하고 `sudo docker image load -i app-image.tar` 후 `bundle-manifest.json`의 config digest·revision과 실제 이미지 정보를 대조한다. 확인 전 앱을 기동하지 않는다. 구체적인 서버 추출·load 작업은 사용자 업로드 완료 후 함께 진행한다. 전송 체크섬은 변조 탐지를 위한 대조이며 서명된 공급망 증명을 대체하지 않는다.

## 설정과 비밀 파일

서버에 파일과 이미지가 전달된 다음, 배포 루트에서 실행한다. 기존 파일이 있으면 복사/생성으로 덮어쓰지 않는다.

```bash
cd /opt/realtime-transfer-fds
sudo cp -n deploy/deployment.env.example deploy/deployment.env
```

`deploy/deployment.env`에는 비밀을 넣지 않는다. `DEPLOY_APP_IMAGE`와 Kafka `kafka-storage.sh random-uuid`로 생성한 `DEPLOY_KAFKA_CLUSTER_ID`를 입력한다. cluster ID는 공개 가능한 식별자지만 **데이터 volume이 존재하는 동안 동일하게 유지**한다. 생성용 도구 실행과 이미지 전달은 다음 작업에서 안내한다. 첫 기동의 Consumer/FDS/자동 복구 설정은 모두 false다. 같은 이름의 셸 환경변수가 파일보다 우선하므로 기동 환경에 과거 DEPLOY_* 설정이 남지 않았는지 확인한다.

비밀번호와 토큰 해시는 [Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/)의 파일 mount로 전달하고, 앱은 [Spring configtree](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.files.configtree)를 읽는다. `DB_PASSWORD`는 prod의 기존 placeholder에 사용한다. 실제 `.env`를 복사하지 않고 EC2 전용 자격 증명을 사용한다. 파일 이름은 Compose와 정확히 같아야 한다.

| 파일 | 사용하는 서비스 | 내용 |
| --- | --- | --- |
| `deploy/secrets/DB_PASSWORD` | 앱·PostgreSQL | 별도 무작위 DB 비밀번호 |
| `deploy/secrets/DEMO_READER_TOKEN_SHA256` | 앱 | 조회용 토큰의 SHA-256 hex |
| `deploy/secrets/DEMO_OPERATOR_TOKEN_SHA256` | 앱 | 서로 다른 실행용 토큰의 SHA-256 hex |
| `deploy/credentials/reader.token`, `operator.token` | 컨테이너에 전달하지 않음 | 사용자 보관용 실제 토큰 |

**아래는 아직 파일이 없는 새 배포에서 사용자가 EC2에서 직접 실행할 생성 절차**다. 에이전트가 실제 비밀값을 생성하거나 읽은 결과가 아니다. 디렉터리가 이미 있으면 실행하지 않고 기존 자격 증명을 확인한다. 터미널에서 `set -x`를 켜지 않는다.

```bash
sudo install -d -m 0700 deploy/secrets deploy/credentials
openssl rand -hex 32 | tr -d '\n' | sudo tee deploy/secrets/DB_PASSWORD >/dev/null
openssl rand -hex 32 | tr -d '\n' | sudo tee deploy/credentials/reader.token >/dev/null
openssl rand -hex 32 | tr -d '\n' | sudo tee deploy/credentials/operator.token >/dev/null
sudo cat deploy/credentials/reader.token | sha256sum | cut -d ' ' -f 1 | tr -d '\n' | sudo tee deploy/secrets/DEMO_READER_TOKEN_SHA256 >/dev/null
sudo cat deploy/credentials/operator.token | sha256sum | cut -d ' ' -f 1 | tr -d '\n' | sudo tee deploy/secrets/DEMO_OPERATOR_TOKEN_SHA256 >/dev/null
sudo chown 10001:10001 deploy/secrets/DB_PASSWORD deploy/secrets/DEMO_READER_TOKEN_SHA256 deploy/secrets/DEMO_OPERATOR_TOKEN_SHA256
sudo chmod 0400 deploy/secrets/DB_PASSWORD deploy/secrets/DEMO_READER_TOKEN_SHA256 deploy/secrets/DEMO_OPERATOR_TOKEN_SHA256
sudo chmod 0600 deploy/credentials/reader.token deploy/credentials/operator.token
```

부모 디렉터리는 root만 접근하고, 개별 mount 파일은 앱의 UID 10001이 읽는다. 파일 기반 Compose는 bind mount이므로 `uid`/`mode` 선언만으로 호스트 소유권이 변경된다고 가정하지 않는다. Docker/root 관리자는 비밀 파일과 DB를 읽을 수 있다. 토큰 파일을 화면에 출력하거나 Git·채팅·로그에 저장하지 않고 안전한 사용자 보관 경로로 전달하는 방법은 후속 접속 작업에서 정한다. 자격 증명 디렉터리는 Git 제외다.

PostgreSQL의 최초 비밀번호 파일을 변경하는 것만으로 기존 DB 비밀번호가 변경되지는 않는다. 기존 volume이 있으면 자격 증명을 재생성하거나 DB를 초기화하지 않는다. 현재 DB 사용자는 이미지가 초기 생성하는 데모 관리자이며 최소 권한 DB 역할 분리는 아직 하지 않았다. Redis/Kafka의 통신은 내부 평문/인증 없음이다. 호스트 관리 권한이나 같은 네트워크에 들어온 악성 컨테이너까지 격리한다는 보장은 없다.

## 첫 기동과 활성화 순서

아래 `--env-file`, `-p`, `-f`를 생략하지 않는다. 기본 `.env`와 로컬 Compose를 혼합하지 않는다. 설정 값 자체를 출력하는 `config`, `inspect` 전체 결과는 공유하지 않는다.

### 새 Kafka volume의 쓰기 권한 준비

실제 첫 기동에서 Kafka UID/GID `1000:1000`이 `/tmp/kraft-combined-logs/bootstrap.checkpoint.tmp`를 쓰지 못해 재시작했다. named volume 생성만으로 애플리케이션 사용자의 쓰기 권한이 준비된다고 가정하지 않는다. **새 배포에서는 config 검사 후, 시작하지 않는 [create](https://docs.docker.com/reference/cli/docker/compose/create/)로 컨테이너/volume을 준비**한다. 기존 컨테이너를 재생성하지 않는다.

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml config --quiet
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml create --no-recreate
sudo docker inspect fds-demo-kafka-1 --format '{{range .Mounts}}{{if eq .Destination "/tmp/kraft-combined-logs"}}{{.Type}} {{.Name}} RW={{.RW}}{{end}}{{end}}'
```

정확히 `volume fds-demo_kafka-data RW=true`일 때만 다음 작업을 한다. 다르면 중단한다. Kafka가 이미 실행 중이거나 재시작 중이면 먼저 해당 Kafka만 `stop kafka`로 중지한다. 기존 cluster의 파일/하위 디렉터리 권한 문제를 자동 재귀 수정하거나 데이터를 초기화하지 않는다.

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml stop kafka
sudo docker run --rm --network none --read-only --user 0:0 --cap-drop ALL --cap-add CHOWN --cap-add FOWNER --security-opt no-new-privileges --entrypoint /bin/sh --mount type=volume,source=fds-demo_kafka-data,target=/data,volume-nocopy apache/kafka:3.9.0 -c 'stat -c "before: %a %u:%g %n" /data && chown 1000:1000 /data && chmod 0750 /data && stat -c "after: %a %u:%g %n" /data'
```

`after: 750 1000:1000 /data`와 명령 성공을 확인한다. 일회성 root 도구는 지정한 volume 최상위 폴더만 변경하고 종료하며 broker 자체는 기존 일반 사용자로 실행한다. `volume-nocopy`로 도구 이미지의 데이터를 복사하지 않는다. [Docker volume 안내](https://docs.docker.com/engine/storage/volumes/)를 따른다. 기존 사용자 EC2는 이 복구를 수행하고 Kafka healthy를 확인했으므로 **지금 다시 실행할 필요가 없다**. `create --no-recreate`를 포함한 새로운 순서 전체를 별도 새 EC2에서 재현한 결과는 아니며, 권한 복구와 실제 첫 기동만 사용자 결과로 확인했다.

### 서비스 기동과 관측

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml config --quiet
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml up -d --wait --wait-timeout 240
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml ps
curl --fail --silent --show-error http://127.0.0.1:8080/actuator/health
```

사용자 첫 기동 결과: health `HTTP 200`/`UP`, 앱 Up, Kafka·PostgreSQL·Redis·Nginx healthy. 출력 JSON에는 마지막 줄바꿈이 없어 셸 프롬프트와 붙어 보일 수 있다. 필요하면 `curl --connect-timeout 5 --max-time 15 --silent --show-error --write-out '\nHTTP=%{http_code}\n' http://127.0.0.1:8080/actuator/health`로 상태를 명시한다. Compose의 `80/tcp` 같은 EXPOSE 표시는 호스트에 그 포트를 공개한 증거가 아니다.

이 과정에서 env 주석의 `i#`, 이미지 값에 중복된 `IMAGE=`, Nginx 첫 줄의 `iworker_processes` 편집 오타를 정정했다. nano는 별도의 `i` 입력 없이 편집하고 `Ctrl+O → Enter → Ctrl+X`로 저장/종료한다. Nginx 파일을 수정한 뒤에는 필요 시 `up -d --no-deps --force-recreate --wait --wait-timeout 120 nginx`로 프록시만 새 bind 파일을 읽도록 재생성한다. 정상 첫 줄은 `worker_processes 1;`이다. 다른 서비스/volume·자격 증명은 재생성하지 않는다.

`up --wait`는 DB/Redis/Kafka healthcheck와 Nginx를 통한 익명 허용 `/actuator/health` 응답을 기다린다. 마지막 명령으로 사람이 HTTP 상태를 다시 확인한다. **readiness는 READER/OPERATOR 인증이 필요**하므로 무인 probe에 토큰을 넣거나 인증 정책을 완화하지 않는다. 역할별 토큰 전달을 준비한 다음 인증 헤더로 readiness/info를 별도 확인하며 health 성공만으로 Consumer 준비/종단 성공을 보장하지 않는다. Nginx는 앱 재생성 뒤 Docker DNS를 다시 조회하며 프록시에서 POST를 자동 재전송하지 않는다. access log는 끄고 컨테이너 로그는 서비스별 10MiB × 3개로 제한한다. 이 설정이 모든 애플리케이션 로그에서 민감정보를 제거한다는 뜻은 아니다.

첫 기동으로 V1~V6·역할 접근 제어를 확인하고 Consumer/FDS를 비활성 상태로 유지한 채, 새 데모 Kafka에 `transfer-command`/`transfer-command-dlt`를 각각 3 partitions/RF 1로 명시적으로 준비한다. 보존은 원본 7일/DLT 14일, `cleanup.policy=delete`, **`retention.bytes=268435456`(partition당 256MiB)**로 한다. broker 기본값만 믿지 않고 topic override를 생성·조회한다. 기존 topic의 설정이 다르면 자동 변경/삭제하지 않고 중단한다.

2026-10-04 사용자 확인: Topic 목록 조회는 성공했고 목록은 비어 있었다(`TOPIC_LIST_OK`만 출력). 아래는 **그 새 EC2 broker에서 사용자가 실행할 생성·조회 절차**이며 아직 생성 결과를 확인한 것은 아니다. 한 명령이라도 실패하면 다음 생성 작업을 중단하고 오류를 확인한다. 이미 존재한다는 오류가 나도 삭제/alter하지 않고 기존 설정부터 조회한다. 두 Topic 생성은 원자적이지 않아 하나만 생성된 상태가 남을 수 있다.

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --topic transfer-command --partitions 3 --replication-factor 1 --config cleanup.policy=delete --config retention.ms=604800000 --config retention.bytes=268435456
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --topic transfer-command-dlt --partitions 3 --replication-factor 1 --config cleanup.policy=delete --config retention.ms=1209600000 --config retention.bytes=268435456
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic transfer-command
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic transfer-command-dlt
```

두 Topic의 `PartitionCount: 3`, `ReplicationFactor: 1`, 위 명시적 config와 각 partition의 Leader/Replicas/Isr가 broker `1`인지 확인한다. 생성 확인 전에 Consumer/FDS를 활성화하지 않는다. [Kafka 3.9 생성 안내](https://kafka.apache.org/39/operations/basic-kafka-operations/)와 [Topic 설정](https://kafka.apache.org/39/configuration/topic-level-configs/)을 따른다. 로컬 계약의 무제한 `retention.bytes=-1`과 배포 계약을 혼합하지 않는다.

후속 사용자 출력으로 두 Topic의 생성·위 설정 일치와 partition 0~2의 Leader/Replicas/Isr=1을 확인했다. segment.bytes=67108864이며 TopicId는 원본 `ue79pGQhQ3m3QmK736xo8Q`, DLT `yBi_SAihQ9usbx6IOmPyXQ`다. 현재 설정/리더 확인이지 메시지 처리·보존 시간·고가용성 검증은 아니다. 이후 사용자 처리 활성화 결과는 아래를 따른다.

용량 제한 때문에 메시지는 시간 보존 기한보다 일찍 삭제될 수 있다. 전체 디스크의 hard quota는 아니며 DB·Redis·내부 topic·segment 여유를 별도로 관측한다. RF 1은 broker 장애에 대한 복제를 제공하지 않는다.

그 후 새로운 합성 데이터에 한해 `DEPLOY_CONSUMER_ENABLED`, `DEPLOY_FDS_ENABLED`, `DEPLOY_FDS_RECOVERY_ENABLED`를 명시적으로 true로 바꾸고 앱을 재생성한다. [FDS 집계](FDS_AGGREGATION.md)의 최초 이력 부족/WARMING_UP 정책을 반영하고 readiness UP을 이체/FDS 종단 성공으로 오해하지 않는다. **Slack 및 수동 명령은 이 구성에서 항상 비활성화**다. 실제 Slack 자격 증명과 실발송은 별도 연결·사용자 확인 후 진행한다.

### 사용자 처리 활성화 결과

사용자가 초기 info의 Consumer DISABLED·FDS/복구 false·알림 false를 확인한 뒤 배포 env의 Consumer/FDS/자동 복구 세 설정을 true로 변경하고 앱만 재생성했다. 후속 인증된 info는 HTTP 200, Consumer RUNNING, aggregationEnabled/recoveryEnabled=true, recoveryState=COMPLETED와 최근 스캔 시각이다. 알림 enabled/dispatchEnabled=false·workerState=DISABLED를 유지했다. FDS/알림 PENDING 관측은 AVAILABLE/count=0이고 인증된 readiness는 HTTP 200/UP이다.

Listener 실행 상태·설정 반영·스캔 완료와 관측 시점 적체만 확인한 것이며 실제 이체/FDS 평가·장애 복구 성공은 다음 합성 데이터 인수에서 확인한다. 브라우저 주소창 요청에는 토큰이 없어 UNAUTHORIZED가 예상되며 인증된 EC2 curl 결과와 혼합하지 않는다. PC loopback은 SSM 포워딩 없이 EC2가 아니다.

### 사용자 합성 계좌 생성 결과

OPERATOR의 계좌 생성 두 건이 HTTP 201로 성공했다. `EC2-DEMO-A-20261004`는 ID 1/잔액 1000000, `EC2-DEMO-B-20261004`는 ID 2/잔액 0이다. 사용자 EC2 응답을 근거로 기록하며 에이전트가 직접 호출하지 않았다. 다음은 A→B 10000 이체를 고정 requestId `fd500014-0001-4000-8000-000000000001`로 요청하고 결과/잔액을 확인하는 작업이다. 아직 이체 접수/완료 성공으로 처리하지 않는다.

### 사용자 최초 이체 결과

고정 requestId `fd500014-0001-4000-8000-000000000001`의 A→B 10000 요청은 사용자 확인 HTTP 202이고, 후속 실제 결과 출력은 HTTP 200/transferId=1/COMPLETED다. 두 계좌 조회에서 A=990000.00/B=10000.00으로 합계 1000000을 유지했다.

FDS는 FAILED/FDS_INSUFFICIENT_HISTORY·시도 1회·nextRetryAt=null·alertCount=0이다. 새 Redis 계좌 관측의 WARMING_UP 정책에 따른 평가 불가 결과이며 이체 rollback이나 안전 판정이 아니다. 이력 부족은 자동 재시도하지 않고 과거 거래의 시각/상태를 수정하지 않는다. 동일 요청 재전송에 대한 중복 방어와 이력 준비 후 새 거래의 평가/규칙 탐지는 후속 인수로 남는다.

### 사용자 동일 요청 재처리 결과

사용자 동일 요청 재전송은 HTTP 202였으며 완료 상태 Consumer 지표 COUNT=3/HTTP 200을 확인했다. 조회 거래는 transferId=1/COMPLETED, A=990000.00/B=10000.00과 updatedAt 모두 그대로다. FDS 시도 1회·초기 이력 부족·Alert 0도 유지했다. COUNT는 새 이체 수가 아니고 3회가 된 전달 원인은 지표만으로 확정하지 않는다. 해당 실행의 추가 잔액 변경 방지 확인이며 모든 경합/offset commit/종단 exactly-once의 검증은 아니다.

다음은 서로 다른 requestId 끝 번호 2~6으로 A→B 각 1000씩 5건을 요청해 빈도 규칙을 확인한다. 아직 이 요청들의 접수/처리/Alert 결과는 미확인이다. 5분 내 5건 기준은 현재 거래를 포함하며 WARMING_UP에서도 이미 기준을 넘으면 Alert를 저장할 수 있다. 전체 평가 상태는 이력 부족으로 FAILED일 수 있으므로 Alert 생성과 FDS COMPLETED를 구분한다.

### 사용자 연속 이체·Alert 저장 결과

후속 사용자 출력: requestId 끝 번호 2~6 모두 HTTP 202 접수 후 HTTP 200/COMPLETED, transferId 2~6이다. 각 1000씩 이체되어 A=985000.00/B=15000.00·합계 1000000을 유지했다. 거래 2~5의 Alert는 0, 거래 6의 Alert는 1이다. FDS는 아직 모두 FAILED/FDS_INSUFFICIENT_HISTORY·시도 1회·nextRetryAt=null이다. 경고의 정확한 규칙/evidence는 다음 읽기 전용 조회로 확인하며 FDS 전체 평가 완료로 처리하지 않는다.

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T postgres psql -U fds_demo -d fds_demo -c "SELECT id, transfer_id, rule_code, evidence->>'observedValue' AS observed_value, evidence->>'threshold' AS threshold, evidence->>'historyStatus' AS history_status, evidence->>'historyStartedAt' AS history_started_at, notification_status FROM fraud_alert WHERE transfer_id = 6 ORDER BY id;"
```

사용자 후속 조회 결과: Alert ID 1/transferId 6/HIGH_FREQUENCY, observedValue=5/threshold=5, historyStatus=WARMING_UP, historyStartedAt=2026-10-04T11:55:29.853Z, notification_status=PENDING이다. EC2 UTC 시각 2026-10-04 12:06:45로 관측 시작부터 약 11분 15초가 경과했다. 다음은 끝 번호 7의 새 requestId로 A→B 1000을 요청하여 FDS COMPLETED를 확인한다. 새 거래의 기대 잔액은 A=984000/B=16000이며 아직 접수/처리 결과는 미확인이다. 이미 이력 부족으로 FAILED인 거래를 자동 재평가하거나 완료 시각/Redis 자료를 고치지 않는다. Alert의 알림 PENDING은 자동 알림이 비활성화된 현재 설정과 구분한다.

### 사용자 이력 준비 후 FDS 완료

끝 번호 7의 새 requestId로 A→B 1000을 요청한 사용자 결과는 HTTP 202 접수 후 HTTP 200/transferId=7/transferStatus=COMPLETED다. FDS도 COMPLETED·failureCode=null·시도 1회·nextRetryAt=null·Alert 0이며 A=984000.00/B=16000.00으로 합계 1000000을 유지했다. 거래 완료 시각은 2026-10-04T12:08:46Z 무렵이다. 과거 이력 부족 거래의 상태/완료 시각/Redis를 수정하지 않았다. 규칙 평가 완료는 실제 안전성 판정이 아니다.

## 보존·중지·갱신

DB·Redis·Kafka는 각각 `fds-demo` 프로젝트의 named volume을 사용한다. Redis는 AOF/everysec와 noeviction을 선택했지만 마지막 약 1초의 유실·이력 부족·OOM을 없애는 보장은 없다. 영속 volume도 백업이 아니다. Kafka cluster ID와 Compose 프로젝트 이름/volume 이름을 바꾸면 기존 저장소와 다르게 연결될 수 있다.

2026-10-04 사용자 재기동 전 읽기 전용 기준값: 계좌 1=984000.00/2=16000.00, 거래 7행/Alert 1행. Redis 집계 ZCARD=7/meta.started=1791114929853. Kafka 원본 latest offset은 partition 0=9/1=0/2=0, DLT partition 0~2 모두 0이다. 아래 정상 종료/기동 후 같은 조회를 비교할 예정이며 아직 재기동 결과는 미확인이다. 추가 이체/키 수정/Topic 변경을 섞지 않는다. 시간 창/TTL에 따른 만료와 저장 실패를 구분한다. 정상 종료 보존은 강제 전원 유실·백업 복원 인수가 아니다.

```bash
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml stop
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml up -d --wait --wait-timeout 240
```

위 stop/up은 최초 배포의 재기동 이력이며 **현재 원본 재개에는 사용하지 않는다.** `stop`은 컨테이너/volume을 보존하지만 EC2 인스턴스 중지가 아니므로 실습 종료에는 AWS 콘솔 Stop도 별도로 확인한다. `unless-stopped`는 수동 stop한 컨테이너를 자동으로 다시 시작하지 않는다. 현재 기준은 이 문서 상단의 promotion JSON이며 `down -v`, volume 삭제, cluster 재format은 사용하지 않는다.

사용자 정상 stop/up 후 5개 서비스가 Healthy였으며 후속 DB 잔액/거래·Alert 수, Redis 집계/관측 시작, Kafka latest offset은 위 기준과 모두 같았다. 인증된 info/readiness HTTP 200, Consumer RUNNING/FDS·복구 true·스캔 COMPLETED/readiness UP을 확인했다. FDS PENDING=0, 알림 PENDING=1이며 알림 비활성화를 유지했다. 정상 종료 재기동 보존 확인이지 호스트 reboot/전원 유실/디스크 장애/백업 복원 검증은 아니다.

업데이트 전 현재 image ID/revision과 DB migration 버전을 기록하고 별도 백업/복원 절차를 검증한다. 새 이미지의 gate를 통과한 뒤 구버전 앱·Consumer와 진행 중 트랜잭션을 종료하고 업데이트한다. [배포 주의](DECISIONS.md)의 V3/V4/V5 혼합 버전 제한 때문에 무조건 rolling/구버전 태그 복귀를 하지 않는다. 변경하지 않은 스키마에 대한 앱 복귀와 DB schema 복원을 구분한다. rollback 실행 절차·실제 재현은 남아 있으며 백업 생성만으로 완료 처리하지 않는다.

## DB 백업·별도 복원 준비

아래는 사용자가 EC2 배포 루트에서 다음에 실행할 백업 절차다. 에이전트의 원격 실행 결과가 아니다. [PostgreSQL 16 pg_dump](https://www.postgresql.org/docs/16/app-pgdump.html)의 custom 형식은 일관된 단일 DB 논리 백업이며 [pg_restore](https://www.postgresql.org/docs/16/app-pgrestore.html)로 복원한다. role/서버 설정·배포 비밀·Redis/Kafka와 일관된 전체 시스템 스냅샷은 포함하지 않는다. 백업 중 새 데모 요청/스키마 변경을 진행하지 않는다.

```bash
sudo bash -c '
set +x
set -euo pipefail
umask 077
fdsBackupDir=$(mktemp -d /var/backups/fds-demo-XXXXXXXX)
docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T postgres pg_dump -U fds_demo -d fds_demo --format=custom > "$fdsBackupDir/fds-demo.dump"
test -s "$fdsBackupDir/fds-demo.dump"
docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml exec -T postgres pg_restore --list < "$fdsBackupDir/fds-demo.dump" > "$fdsBackupDir/restore-list.txt"
(
  cd "$fdsBackupDir"
  sha256sum fds-demo.dump > SHA256SUMS
  sha256sum --check SHA256SUMS
)
stat -c "DUMP_BYTES=%s MODE=%a" "$fdsBackupDir/fds-demo.dump"
printf "BACKUP_DIR=%s\nBACKUP_OK\n" "$fdsBackupDir"
'
```

기존 파일을 덮어쓰지 않고 root 전용 새 디렉터리/파일을 생성한다. 실패하면 BACKUP_OK가 나오지 않으며 부분 산출물은 자동 삭제하지 않는다. checksum/list 성공도 전체 복원 성공을 증명하지 않는다. 원본 DB에 restore/clean을 하지 않고 별도 새 DB의 행·잔액·migration/제약조건을 확인하는 절차가 다음 작업이다. 현재 백업은 같은 EC2 디스크에 있으므로 EC2/볼륨 유실을 대비한 외부 보관·보관 기간·삭제 정책은 별도로 정한다. 백업 원문을 채팅/Git에 올리지 않는다.

### 사용자 백업 결과와 별도 DB 복원

사용자 확인: /var/backups/fds-demo-QUkBjWqu/fds-demo.dump, 28237바이트/mode 600, checksum check OK와 BACKUP_OK다. digest/백업 내용 자체는 공유하지 않았다. 다음 절차는 같은 PostgreSQL 서버에 다른 이름의 새 DB를 만들어 복원하며 아직 실행 결과는 미확인이다. 새 AWS 서비스/별도 서버를 만드는 절차가 아니다. 원본 DB·앱 연결은 유지하며 기존 DB overwrite/clean/create 복원 옵션은 사용하지 않는다.

```bash
sudo bash -c '
set +x
set -euo pipefail
fdsBackupDir=/var/backups/fds-demo-QUkBjWqu
test -s "$fdsBackupDir/fds-demo.dump"
(
  cd "$fdsBackupDir"
  sha256sum --check SHA256SUMS
)
fdsCompose() {
  docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml "$@"
}
fdsRestoreDb="fds_restore_$(date -u +%Y%m%d%H%M%S)"
printf "RESTORE_DB=%s\n" "$fdsRestoreDb"
fdsCompose exec -T postgres createdb -U fds_demo --template=template0 "$fdsRestoreDb"
fdsCompose exec -T postgres pg_restore -U fds_demo -d "$fdsRestoreDb" \
  --single-transaction --exit-on-error --no-owner --no-acl \
  < "$fdsBackupDir/fds-demo.dump"
fdsCompose exec -T postgres psql -U fds_demo -d "$fdsRestoreDb" -v ON_ERROR_STOP=1 -c "
SELECT id, balance FROM account ORDER BY id;
SELECT count(*) AS transfer_count FROM account_transfer;
SELECT count(*) AS alert_count FROM fraud_alert;
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT id, transfer_id, rule_code, notification_status FROM fraud_alert ORDER BY id;
SELECT id, status, fds_status FROM account_transfer WHERE id = 7;
SELECT count(*) FILTER (WHERE NOT convalidated) AS unvalidated_constraints FROM pg_constraint;
"
printf "RESTORE_COMMAND_OK\n"
'
```

createdb는 기존 이름이 있으면 거절하며, 복원 실패 시 새 DB는 남겨 두고 오류를 확인한다. --single-transaction은 새 DB 내부 복원을 한 트랜잭션으로 묶는다. --no-owner/--no-acl로 role/소유권/권한 복원은 제외하므로 최소 권한 DB 운영 인수로 주장하지 않는다. RESTORE_COMMAND_OK는 명령 성공이며 사용자 조회 결과와 기준값 비교가 별도로 필요하다. 기대값은 계좌 1=984000.00/2=16000.00·거래 7/Alert 1·V1~V6 모두 성공·HIGH_FREQUENCY/PENDING Alert·거래 7의 COMPLETED/COMPLETED·unvalidated_constraints=0이다. 새 DB 이름은 후속 제한된 정리에 필요하며 원본/백업을 자동 삭제하지 않는다. 별도 디스크/서버 유실·PITR·외부 백업 보관·Redis/Kafka 동시 복원·앱을 복원 DB에 연결한 인수는 미완료다.

### 사용자 별도 DB 복원 결과

사용자 출력의 새 DB 이름은 fds_restore_20261004123101이다. checksum check OK 뒤 복원 DB에서 계좌 1=984000.00/2=16000.00·거래 7행/Alert 1행, V1~V6 모두 success=t, Alert 1/거래 6/HIGH_FREQUENCY/PENDING, 거래 7의 COMPLETED/COMPLETED, unvalidated_constraints=0을 확인했다. 위 선택한 조회 기준과 일치한다. 동일 서버 내 새 DB의 논리 복원이며 역할/ACL·독립 서버/디스크 유실 복구·전체 row hash/제약 위반 행동·복원 DB를 앱에 연결한 인수는 아니다. 원본 DB·백업과 임시 DB는 보존하며 임시 DB의 제한된 정리는 후속으로 별도 안내한다.

## PC의 SSM 포워딩 준비

로컬 PC의 기본 경로 AWS CLI는 2.35.21로 확인했다. PATH에서 바로 실행되지 않아 필요하면 절대 경로를 사용한다. 최초 Session Manager plugin은 PATH/기본 설치 경로에서 찾지 못했으며 다른 사용자 지정 경로까지 조사한 것은 아니다. 이후 사용자가 [AWS Windows plugin 안내](https://docs.aws.amazon.com/systems-manager/latest/userguide/install-plugin-windows.html)에 따라 준비하고 PC PowerShell에서 기본 경로 plugin 버전 1.2.835.0을 제공했다. 로그인/포워딩은 아직 완료되지 않았다.

[SSM 포워딩](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-sessions-start.html#sessions-start-port-forwarding)은 PC의 AWS CLI/plugin과 호출자의 허용 권한이 필요하다. EC2의 인스턴스 역할과 PC 사용자의 StartSession 권한을 혼동하지 않는다. [AWS CLI aws login](https://docs.aws.amazon.com/cli/latest/userguide/cli-configure-sign-in.html)으로 IAM 사용자 브라우저 임시 로그인을 안내한다. 제안한 프로필 이름은 fds-demo-ssm/리전 ap-northeast-2이며 동일 이름의 기존 프로필이 있거나 전환/덮어쓰기 질문이 나오면 중단하고 새 이름을 정한다. 사용자 로그인과 필요한 권한은 별도 확인하며 로그인 URL/인증 코드/자격 증명을 채팅에 공유하지 않는다. 기존 프로필을 덮어쓰거나 root/장기 Access Key로 우회하지 않는다. 보안 그룹의 인바운드 HTTP/SSH를 열지 않고 로컬 포트 충돌을 피해 별도 포트를 정한다. 실제 instance ID/프로필·토큰 안전 전달과 health/API 인수는 후속이다.

### 사용자 PC 포워딩 결과 — 2026-10-04

사용자가 IAM 사용자 임시 로그인(fds-demo-ssm/ap-northeast-2) 후 대상 i-0f6f1baf5e90a11f3을 조회했다. 에이전트 환경에서는 해당 프로필을 찾지 못했으므로 사용자 PC에서 진행했으며 AWS 자격 증명 파일을 조사하거나 IAM 정책을 바꾸지 않았다. 설치된 plugin을 현재 PowerShell PATH에 추가한 뒤 실행한 명령은 다음과 같다.

```powershell
& 'C:\Program Files\Amazon\AWSCLIV2\aws.exe' ssm start-session `
  --profile fds-demo-ssm `
  --region ap-northeast-2 `
  --target i-0f6f1baf5e90a11f3 `
  --document-name AWS-StartPortForwardingSession `
  --parameters 'portNumber=8080,localPortNumber=18080'
```

사용자 Port 18080 opened/Waiting for connections 출력과 PC 브라우저 http://127.0.0.1:18080/actuator/health의 status=UP, groups=liveness/readiness 응답을 확인했다. PC 18080 → SSM → EC2 loopback 8080/Nginx → 앱의 익명 health 경로 확인이다. authenticated readiness/API는 앞의 EC2 호출 결과와 구분하며 PC에서 별도로 확인하지 않았다. HTTP/SSH 인바운드나 공개 HTTPS 인증서를 추가하지 않았다. 창은 연결 동안 유지하고 Ctrl+C는 터널만 종료한다. EC2 요금 종료에는 별도 인스턴스 중지가 필요하다.

외부 백업은 사용자가 제공한 기존 버킷 fds-demo-artifacts-0의 backups/ 접두사 사용을 제안했다. 사용자 PC 조회 결과로 버킷 공개 차단 4개 모두 true와 기본 SSEAlgorithm=AES256을 확인했다. 객체 업로드/실제 객체 암호화/재다운로드·복원 확인은 아직 하지 않았다. 다음은 CloudShell의 기존 SDK로 새 객체에 한정된 짧은 수명 PUT presigned URL을 준비하는 방법이다. EC2 역할 권한 확대·장기 키·공개 설정 없이 진행하며 URL은 채팅/Git/로그에 저장하지 않는다. 원본 백업·복원 시험 DB를 유지한다.

### 사용자 S3 백업 업로드 결과 — 2026-10-04

사용자가 CloudShell의 SDK로 새 backups/ 객체의 900초 PUT presigned URL을 생성하고 EC2 SSM에서 기존 백업 체크섬을 확인한 뒤 HTTPS curl 업로드를 수행했다. 실제 출력은 fds-demo.dump: OK, HTTP=200, UPLOAD_OK다. 저장 대상은 s3://fds-demo-artifacts-0/backups/2026-10-04/fds-demo-f901d47c379f46feb649123abb039263.dump다. URL은 숨김 입력/표준 입력 curl config로 전달하고 명령 인자/문서에 넣지 않았다. AES256 헤더와 If-None-Match=*로 암호화 지정/기존 객체 덮어쓰기 거절을 요청했다. 에이전트의 직접 업로드 결과가 아니다.

객체 메타데이터의 ContentLength=28237/ServerSideEncryption=AES256과 재다운로드 체크섬/복원 가능성은 아직 미확인이다. PUT 성공을 전체 복구 인수로 취급하지 않는다. 원본 EC2 백업과 시험 DB는 유지하며 버킷 공개 설정·EC2 역할 권한 확대·객체 삭제는 하지 않았다. 보관 기간/정리 정책은 남는다.

사용자가 PC head-object 결과가 기대값과 같다고 확인했다(ContentLength=28237/ServerSideEncryption=AES256). 전체 출력 대신 사용자 일치 확인에 근거한다. 다음은 해당 객체의 900초 GET presigned URL로 EC2의 새 root 전용 임시 경로에 내려받아 원본 체크섬과 비교하고 pg_restore --list로 형식을 확인한다. 아직 다운로드 무결성/형식 확인은 수행하지 않았으며 기존 DB/백업/시험 복원 DB를 변경하지 않는다.

### 사용자 S3 백업 재다운로드 확인 — 2026-10-04

후속 사용자 GET 다운로드 결과: 새 경로 /var/backups/fds-s3-verify-2yHvmZRQ/fds-demo.dump, 28237바이트/mode 600, 원본 SHA256SUMS 기준 fds-demo.dump: OK 및 pg_restore --list 정상 종료 뒤 S3_BACKUP_VERIFY_OK다. SHA-256은 d7a20af56d99ac857a6f7efe72e50ce1affca66a2c755f930155b1d7c11e9a93이다. 위 S3 객체의 바이트가 이전 별도 DB 복원에서 선택한 조회 기준을 확인한 원본 백업과 같음을 확인했다. 다운로드 파일로 새 DB 복원을 재실행하거나 독립 서버·전체 시스템 재해 복구를 검증한 것은 아니다.

원본 DB·원본 백업·재다운로드 검증 경로·시험 DB·S3 객체는 유지한다. backup role/ACL·Redis/Kafka·배포 비밀은 DB dump의 범위 밖이며 암호화도 IAM 관리자/허용된 호출자의 접근을 차단하지 않는다. 보관 기간/정리 정책과 디스크·파일 권한·이미지/운영 보완은 남는다. GET URL을 저장소/채팅/로그에 기록하지 않는다.

## 사용자 역할 접근·migration 확인 — 2026-10-04

사용자가 EC2/SSM에서 확인한 결과다. 토큰 원문은 공유하지 않았으며 에이전트가 원격 API/DB에 직접 접속한 결과는 아니다.

| 요청 | 역할 | 결과 |
| --- | --- | --- |
| `GET /api/accounts/1` | 익명 | 401, 인증 필요 |
| `GET /actuator/health/readiness` | READER | 200/UP |
| `POST /api/accounts`, 본문 `{}` | READER | 403, 실행 권한 없음 |
| `POST /api/accounts`, 본문 `{}` | OPERATOR | 400/INVALID_REQUEST, 계좌번호·초기 잔액 필수 |

앞의 세 결과는 사용자 확인 응답, 마지막 결과는 실제 HTTP 출력으로 확인했다. OPERATOR 요청은 입력 검증까지 도달했으며 계좌를 생성하지 않았다. 전체 인증/인가 조합이나 Consumer/FDS 처리 성공을 보장하는 검사는 아니다.

사용자가 `flyway_schema_history`의 version/description/success를 조회한 실제 출력에서 V1~V6 모두 `success=t`를 확인했다. 이후 Topic 준비·운영 정보/처리 활성화도 위 사용자 결과로 확인했으며 종단 처리 인수는 남아 있다.

## 사용자 디스크·비밀 파일 권한 확인 — 2026-10-04

사용자 실제 df 결과는 /dev/root 29G/Used 4.6G/Avail 24G/17%다. docker system df는 image 6개(active 5)/1.729GB, container 5개(active 5)/655.4kB, volume 6개(active 6)/1.27GB, build cache 0이다. 조회 시점의 여유 확인이며 장기 용량 증가/최대 부하/volume 전체 용도까지 확인한 것은 아니다. 정리/prune/삭제를 진행하지 않았다.

stat 결과는 두 비밀/자격 증명 디렉터리 700/root(0:0), 비밀 파일 3개 400/10001:10001, 실제 reader/operator 토큰 파일 2개 600/root(0:0)로 위 계획과 일치한다. 내용은 조회/공유하지 않았으며 권한을 다시 바꾸지 않았다. root/Docker 관리자에 대한 비밀 격리 보장은 아니다. 다음은 실행 이미지의 제한된 식별값 조회와 보안 검사 준비다.

## 사용자 실행 이미지 식별 확인 — 2026-10-04

실행 컨테이너의 .Image에서 조회한 아래 값은 모두 사용자 EC2 출력이다. 모든 플랫폼은 linux/amd64이며 각 RepoDigests는 아래 repository@sha256:digest와 같다. 앱의 OCI manifest/image ID와 config digest를 혼동하지 않는다. 앱 revision은 local-dirty이며 나머지 이미지의 앱 revision은 없거나 Labels 필드 자체가 없다.

| 서비스 | Repository | 실제 image ID/RepoDigest의 SHA-256 |
| --- | --- | --- |
| app | realtime-transfer-fds | 23c5c923fc3c0d603b787971e928620ba2b3f7172e0294b85335b2c68b05ad1f |
| nginx | nginx | 0985e772fb9f729e6fa0980da05fca5d9c468e870eed43071545afa9d2e27d94 |
| postgres | postgres | 5660c2cbfea50c7a9127d17dc4e48543eedd3d7a41a595a2dfa572471e37e64c |
| redis | redis | 02419de7eddf55aa5bcf49efb74e88fa8d931b4d77c07eff8a6b2144472b6952 |
| kafka | apache/kafka | fbc7d7c428e3755cf36518d4976596002477e4c052d1f80b5b9eafd06d0fff2f |

최초 .Config.Labels 조회 서식은 PostgreSQL/Redis에서 필드 부재로 template parsing error가 났다. 서비스/이미지 오류가 아니며 Labels를 참조하지 않는 서식으로 두 이미지만 재조회해 위 값을 확인했다. 서비스 설정이나 컨테이너를 변경하지 않았다. 전체 inspect 결과/비밀 환경변수는 출력하지 않는다.

식별값 확보와 보안 gate 통과는 별개다. 실제 배포 인프라의 digest를 기록했으나 Compose의 태그를 digest 참조로 고정하거나 registry의 같은 digest와 대조한 것은 아니다. 앱은 이전 인수 이미지이며 clean CI SHA 이미지 전달·새 앱/인프라 보안 확인은 남는다. 업데이트가 필요하면 DB/Redis/Kafka 데이터·호환성과 복귀 제한을 먼저 검토하며 무조건 최신 major로 교체하지 않는다.

## 보안 검사 실행 중 PC Docker 오류 — 2026-10-04

에이전트가 공식 Grype 0.118.0/Linux amd64 manifest 461c87fefcd20d133f4d99db4623608637eecb439045f9fc8d6eebbb4149e766으로 scanner를 실행했다. 원본 전달 묶음 checksum을 재확인한 뒤 앱 archive만 새 Git 제외 검사 경로에 추출했다. ignore 없음/only-fixed false/최신 DB 확인 필수/high gate를 유지하고 Docker 소켓·AWS/앱 비밀을 mount하지 않았다. 실제 scanner 실행이며 앱 통합 테스트/재빌드/EC2 실행과 구분한다.

최초 Windows 공유 캐시 DB 준비가 지연되어 새 검사 전용 Linux volume을 준비했으나 DB activation에서 SQLite disk I/O error (778)/read-only file system이 발생했다. Docker의 /var/lib/desktop-containerd/daemon/io.containerd.metadata.v1.bolt/meta.db도 read-only file system을 보고했다. 앱 scanner 호출 exit 125/완료 보고서 없음, native DB update exit 1이다. 인프라 4개 scanner는 실행 전 중단됐다. 취약점 발견 0개/보안 통과로 기록하지 않으며 모든 이미지의 새 판정은 미확인이다.

새 자료는 build/stage14-evidence/20261004-f11b72d8, 검사 전용 cache volume은 fds-stage14-grype-db-f11b72d8이다. 전용 scanner 2개만 stop 요청했으나 엔진 ps의 Up 상태가 남아 전체 정상 종료를 확정하지 않는다. 사용자 PC Docker 전체 재시작은 다른 로컬 컨테이너에 영향을 줄 수 있어 직접 실행하지 않았다. EC2 서비스·사용자 volume·S3/원본 백업은 변경하지 않았으며 prune/삭제/DB validation 비활성화로 우회하지 않는다. PC Docker 저장소의 근본 원인은 미확정이고 사용자 재시작 후 재진단/같은 이미지 재검사가 다음 작업이다.

## 남은 완료 증거

- 2026-10-05 후속으로 Nginx pcre2/Redis OpenSSL 수정 후보를 별도 작성·빌드·검사했다. 각 후보의 Critical/High는 0/1이고 zlib가 남아 gate는 실패다. zlib의 공식 소스 수정은 확인했지만 배포판 backport는 확인하지 못했다. [최신 보완 결과](STAGE_14_IMAGE_SCAN.md)를 따르며 실제 EC2는 아직 기존 이미지를 사용한다. zlib 패키징/검증과 Kafka OS/JRE·Java 의존성 보완이 다음 작업이다.

현재 순서와 항목별 완료 기준은 [상세 정리의 남은 작업](STAGE_14_STATUS.md#9-앞으로-진행할-순서와-각-작업의-완료-기준)을 따른다. 아래에는 완료 증거와 장애 해결 경과도 함께 남겨 두었다. PC Docker 공간 문제와 기존 이미지/공식 후보 검사는 후속 결과까지 확인했으며, 지금의 미해결 항목은 인프라 보안 대응과 실제 교체/rollback·운영 마무리·종료 인수다.

- 후속 공식 패치 후보 7개도 같은 high gate로 검사했지만 모두 실패했다. Alpine 최신 후보의 Critical/High는 Nginx slim 0/2·PostgreSQL 0/1·Redis 0/7이며 Kafka 3.9.2도 내부 Java/OS 매칭이 남는다. PostgreSQL의 남은 zlib 항목에는 보고서의 수정 버전이 없다. [후보 비교와 대응 선택](STAGE_14_IMAGE_SCAN.md)을 먼저 확인한다. 자체 패치 이미지/major 전환/정책 예외는 결정하거나 구현하지 않았고 EC2와 데이터는 그대로다.
- Docker 데이터 이동 이후 취약점 DB update와 5개 배포 이미지 검사를 완료했다. 앱 Critical/High=0/0으로 통과했고, Nginx=0/5·PostgreSQL=6/65·Redis=12/51·Kafka=10/109로 인프라 4개는 high gate 실패다. 같은 최신 DB/ignore 없음 정책의 매칭 수이며 실제 공격 경로 수를 뜻하지 않는다. [새 검사 결과](STAGE_14_IMAGE_SCAN.md)에 원본 증거·한계를 기록했다. 이후 공식 후보 7개 검사도 완료했지만 통과 후보는 없으며, 자체 패치 이미지 작성과 EC2 교체는 아직 하지 않았다.
- 이전 저장소 오류 후 사용자가 Docker 공식 데이터 이동을 수행했다. D:/DockerData/DockerDesktopWSL에 VHD가 있으며 기존 C 데이터 VHD 경로는 없고 이동 직후 C 여유 11.82GiB/D 여유 641.00GiB였다. Server 29.6.2 응답 및 기존 프로젝트 named volume 목록을 확인한 뒤 위 DB update/보안 검사를 재개했다. 로컬 Compose 컨테이너는 중지 상태로 두었으며 EC2와 백업에는 변경이 없다.
- PC Docker 재시작 후 엔진 버전은 응답했으나 전용 Linux 캐시 DB update에서도 read-only file system/meta.db 쓰기 오류가 재발했다. PC C 드라이브 여유 0.00GiB와 C의 Docker 가상 디스크 위치를 읽기 전용으로 확인했다. 공간 부족이 유력한 원인이며 파일시스템 손상까지 확정하지 않는다. 사용자 공간 확보/재시작 후 재진단이 필요하고 추가 검사·임의 삭제/prune/초기화는 중단한다. EC2와 백업은 변경하지 않았다.
- 로컬 인수 이미지/파일 전달·첫 기동·실행 중인 5개 이미지 식별값은 사용자 결과로 확인했다. clean CI SHA 이미지 전달·인프라 Compose digest 고정과 gate를 통과할 인프라 후보 보완은 남는다. 위 고정 registry 입력/Linux amd64 검사 성공과 EC2의 새 이미지 적용을 구분한다.
- 최소 역할 접근·EC2의 인증된 readiness·Flyway V1~V6·운영 정보/실제 처리 설정·PC SSM 터널/익명 health·비밀 파일 mode/소유권은 위 사용자 결과로 확인했다. 나머지 인수는 별도 확인한다.
- 원본/DLT Topic 준비·처리 활성화·정상/동일 요청 재처리 이체·빈도 Alert 근거·이력 준비 후 신규 거래 FDS 완료는 위 사용자 출력으로 확인했다. 장애/재시작 보존 인수는 별도이며 알림은 비활성화 상태다.
- 정상 종료/재기동 후 DB/Redis/Kafka 보존과 현재 디스크/Docker 사용량은 위 사용자 결과로 확인했다. 호스트 중지/비용 종료·장기 용량 증가와 강제 장애 내성은 별도다.
- custom DB 백업과 동일 PostgreSQL 서버의 별도 새 DB 복원/선택한 조회 기준 비교, 비공개 S3 업로드/AES256/크기·재다운로드 체크섬/형식 확인은 위 사용자 결과로 확인했다. 독립 서버 복구·rollback 재현·보관 기간·비용 알림과 종료/정리 절차는 남는다.
- 전체 단계 종료의 회귀/인수와 `STAGE_14_REVIEW.md`. 에이전트는 로컬 컨테이너/통합 테스트·전체 빌드를 실행하지 않았으며 사용자가 수행한 EC2 첫 기동과 구분한다.
