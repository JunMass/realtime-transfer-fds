# 14단계 후보 연결과 교체·복귀 준비

## 현재 교체·복귀 판정 — 2026-10-21

**합의한 개인 비공개 단일 EC2/SSM 데모의 원본 교체·선택 인수와 14단계 문서 마무리를 완료했다.** 검증한 새 이미지 5개를 기존 6개 volume/자격 증명에 연결하고, 실제 readiness·선택 DB/Kafka 기준값과 정상/중복 최소 이체를 확인했다. 이전 사본의 선택 복원과 최종 후보 격리 인수는 각각 해당 데이터/이미지 조건의 근거다. [운영·보관 기준](STAGE_14_OPERATIONS.md), [구현·검증·면접 복습](STAGE_14_REVIEW.md)을 따른다.

현재 원본은 8거래·잔액 983000/17000·Alert 1건이며 실행 중이다. 교체 전 77M snapshot/기존 외부 백업은 7거래 경계이므로 새 쓰기를 보존하는 무손실 downgrade나 독립 호스트 DR을 보장하지 않는다. 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/`-p fds-demo`이고 Consumer·FDS 집계/복구만 true, 알림/수동 4개는 false다. 문서 마무리에서 추가 runtime/테스트/scan·AWS 설정·중지·삭제를 실행하지 않았으며 공개 배포·법률 승인·숫자 보관 주기/금액 확정은 범위 밖이다.

## 교체·복귀의 관측 이력

아래 날짜·시각별 대기/미완료 문구는 당시 결과로 보존한다. 현재 판정은 위 요약을 우선하며 오래된 base Compose/격리 override를 원본 운영 명령으로 사용하지 않는다.

## 원본 교체·정상/중복 최소 인수 완료 — 2026-10-21

UTC 06:18:45 동일 1,000원 두 POST 모두 202였지만 신규 거래는 1건(총 8/해당 UUID 1), 잔액은 983000/17000으로 한 번만 변경됐다. source 11/DLT 0·group 11/11·lag 0을 확인했다. 거래 8 이체 COMPLETED/FDS 이력 부족 FAILED·시도 1·retry 없음, Alert 총 1/신규 0을 구분한다. Consumer RUNNING·집계/복구 true·복구 스캔 COMPLETED·알림 false, FDS PENDING 0/알림 PENDING 1이다. 원본 교체와 최소 인수는 완료했고 동일 최종 후보의 격리 FDS/빈도/DLT/재시작 근거를 활용해 추가 테스트를 반복하지 않는다. 현재 원본 8거래와 교체 직전 77M/기존 외부 백업 7거래 경계를 구분한다. 다음은 운영/보관·고지·복습/인계 마무리이며 14단계 전체 완료는 아직이다. 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/`-p fds-demo`다. 아래 최소 인수 대기는 이전 이력이다.

## 원본 새 이미지 적용·비활성 웹 기동 완료 — 2026-10-21

후속 앱 단독 활성화도 UTC06:05:38 실제 확인했다. 인증readiness/info200/UP·Consumer RUNNING·FDS집계/자동복구true·알림/dispatchfalse이며 FDS PENDING0/알림 PENDING1, 복구NEVER_RUN은 첫스캔미실행이다. 새POST는 아직이며 다음은 새UUID의 동일1000원2POST/DB1거래·잔액1회변경 최소 인수다. 발행 직전 DB/Kafka/실제운영상태를 확인하고 POST자동재시도는 하지 않는다. 저장소/Nginx/metadata는 유지하며 아래 활성화대기는 이전 이력이다.

후속 UTC05:51:53 선택 조회도 통과했다. 계좌2·잔액984000/16000·거래7·Alert1·V1~V6/거래7 양쪽COMPLETED가 과거원본 기록과 일치하고 Redis AOF정상, Kafka finalized3.9-IV0/kraft0·기존TopicId/3partition·earliest/latest source9·DLT0을 확인했다. 다른3개사본도 중지다. 다음은 비활성config를 private 고유사본으로 보존한 뒤 resolved구성 차이3개값만 허용해 Consumer/FDS집계/복구를 true로 바꾸는 앱 단독 재생성이다. 알림/수동4개false·저장소/Nginx·metadata를 유지한다. 활성화결과/새POST는 아직 없고 실패 시 자동rollback하지 않는다. 아래 선택 조회 대기는 이전 이력이다.

사용자 실제 `ORIGINAL_START_RESULTS_COLLECTED`(UTC05:46:58)에서 원본5개가 승인 새 이미지로 재생성/기동됐고 health·인증 readiness/info 모두200·UP이다. Nginx loopback8080, Consumer/FDS/복구/알림 비활성·FDS PENDING0/알림 PENDING1을 확인했다. app에는 Docker healthcheck가 없어 actualHTTP로 판정했다. 기존6volume/원본 설정과77M snapshot은 보존했다. 다음은 기동 후 선택 DB/Redis/Kafka 관측과 처리 활성화/최소 인수이며 결과는 아직 없다. 과거 원본7거래 기준과 대조하되 교체 직전 SQL 전수 일치나 격리14거래 복사·무손실 downgrade로 해석하지 않는다. 실제 이미지 적용은 완료지만14단계 전체 완료는 아니다. 아래 기동 미실행 문구는 이전 준비 이력이다.

최신 staging 검사는 `/opt/fds-promote-kgeh6psb`에서 `IMAGES_MATCH=5`·`EXISTING_VOLUMES_FIXED=6`·`PROCESSING_FLAGS_FALSE=7`·`ORIGINAL_FILES_UNCHANGED`·`STAGING_CONFIG_OK`로 통과했다. 이후 실제 원본 적용은 이곳의 standalone `compose.promotion.json`과 `-p fds-demo`를 기준으로만 진행한다. 기존 원본/acceptance Compose를 섞거나 기존 env 변경만으로 활성화하지 않는다. 자동 pull/build 없이 5개를 재생성/기동하고 익명 health·인증 readiness/info를 실제 확인할 예정이며, 아직 결과는 없다. 기존6volume와 백업을 보존하며 앱에 Docker Healthy를 요구하지 않는다. 아래 staging 미실행 문구는 이 결과 이전의 이력이다.

최신 결과: `/var/backups/fds-preupgrade-uDX706BL`의 현재 원본6volume·private 설정/연결/참조 기록 총11개 checksum OK·77M, `CURRENT_ORIGINAL_BACKUP_OK`를 확인했다. 새 백업은 root700/파일600이며 원본은 중지·무수정 상태다. 초기 안내의 Bash 변수 충돌을 수정해 같은 private 경로의 volume 단계부터 이어 완료했다. 다음은 새 staging의5이미지/native ID·원본6volume external 연결·기존 secret/cluster ID·loopback8080·처리/알림/수동7개false 구성 검사이며 아직 실행 결과가 없다. 원본 이미지 교체/기동·metadata 승격·새 외부 백업/복원은 미실행이다. 아래 새 백업 미실행 문구는 이 결과 이전의 준비 이력이다.

사용자가 원본 `fds-demo`에 검증한 새 버전 적용을 명시적으로 승인했다. 원본 데이터·기존 설정/이미지·백업은 보존하고 새 후보 사본의14거래를 가져오지 않는다. 사용자 결과 `ORIGINAL_LAYOUT_COLLECTED`에서 원본5개 exited·기존 이미지 ref/ID 일치, Nginx/DB secret bind와 저장소6개 volume의 정확한 연결 및 설정 metadata를 확인했다. 기존 보관 파일7개 checksum OK는 현재 원본 volume과 동일함의 증거가 아니므로 쓰기 직전의 일관된 원본 백업을 새 private directory에 확보한다. 새 백업은 아직 미실행이며 경로/완료 결과도 없다. 전체 복원/회귀를 무조건 반복하지는 않는다.

백업 예정 범위는 PostgreSQL/Redis/Kafka main/추가 data와 Kafka shared-config/secrets volume 총6개, 명시한 Compose/Nginx/env·DB password/인증 hash·원문 token 파일8개와 부모 directory metadata다. 중지/실제 mount/volume 미사용을 검사하고 numeric UID/GID·최상위 directory metadata를 보존하며 원본 권한을 바꾸지 않는다. 새 보관 경로700/root·파일600/root, 기존 백업 비덮어쓰기를 유지한다. 검증한 구버전 image archive는 현재 ref/ID와 inventory 대조 후 참조만 남겨548MB를 다시 저장하지 않는다. 이는 교체 전 복구 경계이며 교체 이후 쓰기까지 포함하는 무손실 복귀를 뜻하지 않는다. private archive는 비밀을 포함하므로 Git/공개 artifact에 올리지 않는다.

기존 named/익명 volume을 재사용하는 경로와 secret/Nginx 상대 경로를 고정하고, 새 공개 설정은 별도 staging에서 검증한다. candidate override는 인프라4개만 선택하므로 앱은 DEPLOY_APP_IMAGE로 따로 고정한다. 격리 acceptance override·그 사본 데이터를 원본에 사용하지 않는다. 첫 원본 기동은 Consumer/FDS/알림을 비활성화하고 실제HTTP/선택 데이터/Topic 확인 뒤 처리만 활성화한다. Docker healthcheck가 없는 app에 Healthy 대기를 요구하지 않는다. metadata승격/format·volume갱신/삭제·실제Slack·외부접근/IAM 확대는 하지 않는다. 아직 원본 설정/이미지/데이터를 변경하거나 서비스를 시작하지 않았으며 아래 승인 대기는 이전 이력이다.

## 복귀 파일 재확인 완료·원본 적용 선택 대기 — 2026-10-21

사용자 조회로 네 프로젝트20개 모두 Exited를 확인했다. 이어 교체 전 데이터4개·설정archive·이미지목록·구버전이미지archive 총7개가 **보관 checksum OK·600/root:root**다. 고정 보관 디렉터리2개의 realpath/700/root·비링크 조건도 통과했다. 정확한7개 크기는 [진행 기록](PROGRESS.md)에 남겼으며 내용/비밀 출력·추출·재load·기동은 하지 않았다.

이전7거래 스냅샷의 선택 복원 근거는 동일 보관 자료의 범위에서 활용하며 새 후보14거래 쓰기의 무손실 downgrade나 오늘 새 복원 성공으로 확대하지 않는다. 다음은 원본 `fds-demo` 적용과 격리 검증 상태 유지 중 사용자 선택이며 **아직 실제 교체 승인은 없다**. 원본/후보를 기동하거나 데이터·metadata·설정을 바꾸지 않았다. 유지보수/고지·운영정책·복습과 단계종료 판단은 별도다. 아래 대기 문구는 각 이전 시점의 이력이다.

## 현재 판정 — 새 후보 격리 인수 완료, 원본 교체는 별도 결정 (2026-10-20)

앱 소스 c382011의 새 전달 후보는 별도 사본 `/opt/fds-acceptance-qCnwbng3` / 프로젝트 `fds-acceptance-qcnwbng3`에서 기존 데이터/metadata 읽기, 선택한 정상·중복 이체/FDS·빈도 경고·잔액부족/DLT 및 정상 컨테이너 재시작을 통과했다. 최종 사용자 결과는 UTC13:14:31이며 DB거래14/Alert3/잔액977000·23000, Redis중지전후7/동일started, Kafka source18/DLT1·group18/18 lag0·finalized metadata3.9-IV0/kraft0과 HTTP200을 확인했다. 상세 결과와 보장 한계는 [진행 기록](PROGRESS.md), [격리 인수](DEPLOYMENT_ACCEPTANCE.md)를 따른다. app에는 Docker healthcheck가 없으므로 실제 HTTP 준비 상태로 판정했다.

**이 결과는 원본 `fds-demo`의 이미지/데이터를 교체한 결과가 아니다.** 원본과 기존 두 사본은 마지막 검사에서 중지 상태였고 이번 안내는 새 후보만 stop/start했다. 원본 교체 여부는 별도 사용자 결정이며 새 요청을 계속 받기 전에 일관된 백업·유지보수 경계·복귀 시점/쓰기 손실 범위를 다시 확정해야 한다. 교체 전 archive/config/구버전 이미지와 이전 선택 복원 근거가 같으면 그 범위의 근거는 재사용할 수 있으나 새 후보 쓰기의 무손실 downgrade나 호스트 소실 복구를 증명하지 않는다. 후보가 기록한 데이터에 구버전 태그만 붙이거나 원본에 재format하지 않는다. 현재는 원본 교체·새 복귀 실행·운영정책/단계종료를 완료로 표시하지 않는다. 아래 날짜별 미실행/대기 문구는 각 이전 시점의 이력이다.

2026-10-05. **로컬 구성 준비이며 EC2 교체 완료가 아니다.** 현재 서버는 기존 Kafka 3.9.0/인프라 그대로다. 새 서비스 기동·기존 데이터 호환성·백업 복원/rollback 인수는 아직 하지 않았다.

## 후보 선택과 짧은 확인

[기존 Compose](../compose.deploy.yml)는 보존했다. [별도 후보 override](../compose.deploy.candidate.yml)는 Nginx·PostgreSQL·Redis·Kafka의 이미지와 `pull_policy: never`만 바꾼다. 앱·비밀·외부 포트·리소스 제한·volume·cluster ID·정적 quorum·feature 설정은 기존 파일에서 그대로 상속한다. override를 생략하면 기존 이미지 설정을 사용한다. **실제 서버에 두 파일을 합쳐 `up`하지 않는다.** 아래 인수 기준을 먼저 충족해야 한다.

[후보 식별 기록](../deploy/candidate-images.json)은 태그, Docker Desktop image index ID, 실제 config ID, 검사한 archive/보고서 SHA-256을 구분한다. 태그는 mutable하며 registry immutable 참조라고 주장하지 않는다. Desktop index·Linux manifest·config는 서로 다른 객체다. EC2 import 후 어떤 종류의 ID가 반환되는지 실제 archive manifest/config와 대조해야 하며 Desktop ID를 그대로 EC2의 기대값으로 쓰지 않는다.

프로젝트 루트의 PowerShell에서 다음은 **읽기 전용** 확인이다.

```powershell
.\scripts\Test-DeploymentCandidateImages.ps1
.\scripts\Test-DeploymentCandidateImages.Unit.ps1
```

현재 Desktop 태그 ID/플랫폼, archive/report checksum, 과거 보고서 config ID·DB valid·Critical/High 0을 대조한다. 비밀이나 Docker Config.Env를 읽지 않으며 컨테이너를 만들지 않는다. 원본 증거가 없는 다른 PC/EC2에서는 실패하는 것이 정상이다. 새 DB로 scan을 다시 실행하는 명령도 아니므로 보고서 날짜·정책과 [자체 패키지 인식 한계](STAGE_14_IMAGE_SCAN.md)를 함께 확인한다. 이미지를 재빌드했으면 기록을 무작정 고치지 말고 새 archive와 검사를 인수한다.

첫 명령은 실제 로컬 이미지/증거를 대조한다. 두 번째는 정상/실패 경로 8개를 fake Docker와 메모리 fixture로 확인하므로 실제 Docker/백업/서비스를 호출하지 않는다.

Compose 구문만 확인할 때는 기존 배포 환경 파일과 두 `-f`를 명시한다. `config --quiet`는 기동/이관이 아니며 `config` 전체 출력에는 설정이 포함되므로 공유하지 않는다.

```text
docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml -f compose.deploy.candidate.yml config --quiet
```

실제 env는 작성/수정하지 않았다. 최초 구성 확인에서는 example와 메모리 가짜 설정만 사용했다. 이후 clean 앱과 [새 전달 후보](CANDIDATE_BUNDLE.md)를 생성했고 로컬 배포 소스 커밋 `758726d`/별도 receipt로 구성 6개의 바이트를 대조했다. [유지보수 기준](CANDIDATE_MAINTENANCE.md)은 작성했지만 최종 라이선스/고지 검토·native Linux load/서비스 인수는 미완료다. [기존 export](../scripts/Export-DeploymentBundle.ps1)는 과거 앱과 네 파일만 대상으로 하며 새 후보를 포함하지 않으므로 **그 결과를 새 배포 묶음으로 사용하지 않는다.** 새 exporter도 승인된 서버 교체가 아니라 전달 후보 준비다.

## 교체 전 백업 체크리스트 — 데이터 보존 확인, 실제 복원 미완료

원격 상태 확인에서는 기존 base Compose만 사용했다. 후속 사용자 실행으로 기존 5개 서비스가 중지된 상태에서 주 data volume 3개와 추가 Kafka data volume을 백업했다. 비공개 S3 새 객체의 크기/AES256·공개 차단 4개·재다운로드/내부 checksum 확인도 완료했다. 경로와 고정 SHA는 [진행 기록](PROGRESS.md)에 있으며 에이전트의 직접 AWS 조회 결과는 아니다. 아래 복원/설정/이미지 보존 조건은 여전히 남는다.

| 보존 대상 | 준비할 기록 | 완료 판정 |
| --- | --- | --- |
| 기존 이미지·설정 | 실제 이미지 종류별 ID, base Compose, 비밀 없는 설정, 기능 활성화 상태 | 구버전 이미지와 설정을 다시 사용할 수 있음 |
| PostgreSQL | Flyway/거래/Alert/잔액 기준값, 기존 dump, 중단 시점 volume 전체 | 별도 volume/DB 복원 후 기준값 일치 |
| Redis | AOF/RDB·metadata·현재 집계 기준값, volume 전체 | 별도 volume 복원 후 집계와 시작 기준 비교 |
| Kafka | 실제 cluster/node ID, finalized features, topic 및 consumer group offset, log/KRaft volume 전체 | 격리 사본에서 기존 broker 복원 및 offset/metadata 비교 |
| 백업 묶음 | 동일 중단 시점, volume 이름/경로·소유권, 크기·SHA-256, 비공개 외부 보관 | 무결성 확인과 별도 복원 결과 기록 |

재개 후 다음 명령은 **volume 위치·상태·이미지 식별만 읽는다.** `Config.Env`나 실제 env/secrets를 출력하지 않으며, `Mounts`의 원본 경로를 임의 복사/삭제 대상으로 바로 사용하지 않는다. 예상 컨테이너/프로젝트가 다르면 중단하고 확인한다.

```bash
cd /opt/realtime-transfer-fds
sudo docker compose --env-file deploy/deployment.env -p fds-demo -f compose.deploy.yml ps -a
for fdsContainer in fds-demo-postgres-1 fds-demo-redis-1 fds-demo-kafka-1; do
  sudo docker inspect --format 'CONTAINER={{.Name}} PROJECT={{index .Config.Labels "com.docker.compose.project"}} STATE={{.State.Status}} IMAGE={{.Image}}' "$fdsContainer"
  sudo docker inspect --format '{{range .Mounts}}TYPE={{.Type}} NAME={{.Name}} SOURCE={{.Source}} DESTINATION={{.Destination}}{{println}}{{end}}' "$fdsContainer"
done
```

확인한 주 목적지는 PostgreSQL `/var/lib/postgresql/data`, Redis `/data`, Kafka `/tmp/kraft-combined-logs`다. 추가 Kafka `/var/lib/kafka/data`도 별도 archive로 보존했다. 실제 inspect로 이름을 확정했고 중지 상태/다른 실행 컨테이너의 사용 부재를 확인하는 명령으로 데이터를 복사했다. 원본/이전 백업은 변경하지 않았으며 DB_PASSWORD bind와 Kafka secrets/config volume은 이 데이터 archive에 포함하지 않는다. **S3 보관과 checksum 확인을 실제 저장소 복원/설정·이미지/비밀까지 포함한 전체 복귀 인수로 표시하지 않는다.** 실서비스 사본 호환성/복귀 검증은 14단계 종료 묶음으로 수행한다.

## 실제 교체 전 필수 기준

### 기존 설정·이미지 복귀 자료 — 2026-10-05, EC2 로컬 보관 완료

다음 보존 범위는 현재 EC2의 base Compose, 실제 Nginx 설정/배포 env, DB_PASSWORD·역할 토큰 hash 2개·로컬 역할 토큰 2개 및 기존 컨테이너의 image reference/ID다. 서비스 exited 상태를 먼저 확인하고 경로를 고정해 root 전용 새 디렉터리에만 보존한다. 원본 설정·비밀·컨테이너/volume은 변경하지 않는다. 파일 부재/링크/다른 경로이면 중단하고 확인하며, 실제 env/비밀/토큰 본문이나 Docker Config.Env를 출력하지 않는다.

**이 설정 archive에는 실제 비밀이 포함되므로 앞서 만든 S3 데이터 묶음과 구분한다.** 생성 파일은 mode 600/root 전용 디렉터리에 두고 채팅·Git·일반 S3 전달 후보에 포함하지 않는다. 이 사본은 같은 EC2에 있으므로 호스트 소실까지 대비한 별도 암호화/키 보관을 완료한 것으로 취급하지 않는다. 원격 비밀의 안전한 외부 보관은 별도 범위/방법을 결정한 뒤 진행한다.

사용자 실행 결과로 `/var/backups/fds-rollback-IkCTX2h5`의 설정 archive 3,206 bytes와 기존 이미지 5개 archive `old-images.tar` 548,211,712 bytes, 모두 mode 600 및 checksum OK를 확인했다. 이미지 저장 전 inventory와 현재 태그/컨테이너 이미지 ID·중지 상태를 대조했다. 실제 설정/비밀 본문은 받거나 출력하지 않았다. 두 archive는 EC2 로컬 사본이며 외부 비밀 보관·호스트 소실 복구나 재load·실제 rollback 인수는 아니다. 후보/구버전의 격리 사본 서비스 검증은 14단계 종료에 모아 수행한다.

다음은 [새 전달 후보](CANDIDATE_BUNDLE.md)를 비공개 S3의 새 객체로 전달하고 EC2의 별도 staging 디렉터리에서 checksum/native 식별·실제 고지를 확인하는 준비다. 설정 archive/실제 비밀을 그 묶음에 추가하거나 원본 배포 디렉터리에 바로 풀지 않는다. 후보 전달·이미지 import 자체가 서비스 교체/원본 데이터 연결 승인은 아니다.

후속 사용자 결과로 후보 archive의 EC2 `/opt/fds-candidate-6tocAQfy` 다운로드·고정 SHA-256/gzip 무결성 확인을 완료했다(588,033,997 bytes/mode 600). 다음 추출은 그 아래 새 payload 디렉터리에만 수행하고 원본 `/opt/realtime-transfer-fds`에 덮어쓰지 않는다. 내부 checksum/native 식별·고지·격리 복원/서비스 인수는 여전히 별도이며 현재 서비스 이미지를 교체하지 않았다.

추가 사용자 실행으로 별도 payload 추출/checksum 22개·후보 이미지 5개 load/Linux amd64 확인까지 완료했다. 사용자 보고 EC2 ID를 원본 archive의 Linux manifest/config와 대조해 모두 일치했다. 실제 native ID 표와 선택 고지 파일의 오프라인 확인 범위는 [진행 기록](PROGRESS.md)을 따른다. 기존 서비스 기동/교체·원본 데이터 연결은 하지 않았으며 다음은 새 root 전용 디렉터리에서 데이터/설정 파일 사본 준비다.

후속으로 `/opt/fds-acceptance-kk6PL8oa`의 `data/` 아래 저장소 4개와 `config/`에 설정 사본을 준비했다. 부모는 root 소유/mode 700이다. 실제 비밀 본문을 받지 않았으며 서비스 기동/복원 인수는 하지 않았다. 다음 구문 확인은 copied base Compose + 메모리 override, 별도 프로젝트명 `fds-acceptance-kk6pl8oa`, `127.0.0.1:19080`을 사용한다. 저장소는 새 사본 bind만 사용하고 secrets/Nginx 설정도 이 사본의 경로로 고정한다. 기존 named volume 선언을 제거하고 pull/restart·Consumer/FDS/알림을 비활성화한다. `!override`로 기존 8080 포트의 병합을 방지한다. 이 단계는 `config --quiet`만 수행하며 override 저장·새 컨테이너 생성/기동이나 실제 원본 전환은 아니다. [Compose merge의 override 규칙](https://docs.docker.com/reference/compose-file/merge/)

사용자가 위 구문 확인의 OK 결과를 확인했다. 이 override는 표준입력으로 전달해 저장한 파일이 없으며, 실제 실행 전 재사용 가능한 격리 설정을 별도로 정리하고 같은 사본/프로젝트/비활성화 경계를 확인해야 한다. 다음 종료 검증은 구버전 사본의 metadata/offset·기준값 확인, 후보 호환성, 복귀 및 앱 전체 회귀를 묶는 범위다. 실제 사본 서비스 검증과 원본 EC2 교체·metadata 승격 승인은 구분한다.

1. 후보 유지보수/라이선스와 backport 수동 advisory 추적을 인수한다. 최종 소스 커밋·앱 이미지·인프라 archive·보안 보고서를 서로 연결하고 전달 전 재검사한다. 현재 scanner 통과가 데이터 호환성이나 인터넷 공개 승인이 아니다.
2. EC2의 실제 이미지 종류별 digest와 설정, cluster ID/node ID/log dir, Kafka finalized features/metadata.version·topic 설정·파티션 offset·consumer group offset을 읽기 전용으로 기록한다. 출력에 비밀/토큰을 남기지 않는다. 현재 metadata 값은 조회하지 않았으므로 추정하지 않는다.
3. 쓰기 요청과 비동기 작업을 중지하고 진행 중 트랜잭션/발행을 종료한 유지보수 시점을 정한다. 앱을 먼저 멈추고 DB·Redis·Kafka를 정상 종료한 뒤 **같은 중단 시점의** PG/Redis AOF·RDB/Kafka log·KRaft metadata/offset 전체를 별도 백업한다. volume 이름·소유권·checksum·복원 절차를 기록한다. 실행 중 volume의 파일 복사는 일관된 백업으로 취급하지 않는다.
4. 기존 S3 PostgreSQL dump는 보존하지만 Kafka/Redis 백업으로 간주하지 않는다. 후속 생성한 4개 data archive/S3 묶음은 별도 증거다. 실제 격리 사본 복원과 구버전 복귀 연습은 아직 후속이며, 사본에는 새 프로젝트/volume/포트를 사용하고 원본 volume을 공유하지 않는다.
5. 단계 종료에 선정한 **실제 Kafka 4.2.2 후보**에서 기존 3.9 데이터 사본 기동과 앱 producer/consumer/admin·중복/DLT/복구를 검증한다. PostgreSQL 16.15·Redis 7.4.11의 기존 데이터·권한/경로·AOF·collation 및 Nginx non-root/proxy도 확인한다. 기존 cp-kafka 테스트 통과를 4.2.2 인수로 대체하지 않는다.
6. 기존 정적 quorum/cluster ID/node ID/log dir를 유지한다. Kafka broker software 교체와 metadata/features 승격은 분리한다. `storage format`, metadata 상향, dynamic quorum/새 그룹 기능 전환을 자동 실행하지 않는다. 현재 유지된 버전에서의 기동·복귀 가능 여부를 실제 격리 사본으로 확인하기 전 EC2 원본에는 적용하지 않는다. [Kafka 공식 upgrade 절차](https://kafka.apache.org/42/getting-started/upgrade/)

## 복귀 판단과 금지 사항

- 기동·인증·잔액 정합성·중복 처리·DLT/FDS/백로그 인수 실패 시 공개/쓰기 재개를 보류하고 복귀한다. 단일 broker이므로 무중단 업그레이드나 HA라고 설명하지 않는다.
- 교체 전 원본 이미지/archive·설정·일관된 데이터 백업을 모두 보존한다. 단순히 override를 빼는 것은 **구성 선택 복귀**일 뿐 데이터 rollback이 아니다.
- 새 broker/DB가 데이터를 기록하거나 metadata/schema를 변경했다면 이미지 태그만 되돌리는 것을 안전하다고 가정하지 않는다. 승인된 기존 이미지와 **교체 직전의 전체 일관된 데이터 사본**을 별도 복원하고 검증한다. 사본 복원은 백업 이후의 쓰기를 잃을 수 있으므로 복귀 판단이 끝날 때까지 쓰기를 재개하지 않는다.
- `down -v`, 원본 volume 삭제/덮어쓰기, `docker system prune`, cluster 재포맷, S3 기존 백업 삭제는 이 준비 작업에 포함하지 않는다. 현재 EC2·비밀·사용자 데이터·backup은 변경하지 않았다.

이번 확인 결과와 다음 작업은 [PROGRESS](PROGRESS.md), 전체 종료 기준은 [14단계 상태](STAGE_14_STATUS.md)를 따른다. 소단계에서는 구문/식별값만 확인하고 서비스 통합·전체 회귀는 14단계 종료에 모아 수행한다.
