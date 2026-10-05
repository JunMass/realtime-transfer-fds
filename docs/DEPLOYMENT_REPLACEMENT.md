# 14단계 후보 연결과 교체·복귀 준비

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
