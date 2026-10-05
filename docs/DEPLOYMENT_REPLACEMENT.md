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

실제 env는 작성/수정하지 않았다. 최초 구성 확인에서는 example와 메모리 가짜 설정만 사용했다. 이후 기존 검증 커밋의 사본에서 새 clean 앱을 build/scan하고 [새 전달 후보](CANDIDATE_BUNDLE.md)를 이미지 5개·구성/문서·checksum과 함께 생성했다. 배포 전체 소스의 최종 커밋 및 native Linux load/서비스 인수는 미완료다. [기존 export](../scripts/Export-DeploymentBundle.ps1)는 과거 앱과 네 파일만 대상으로 하며 새 후보를 포함하지 않으므로 **그 결과를 새 배포 묶음으로 사용하지 않는다.** 새 exporter도 승인된 서버 교체가 아니라 전달 후보 준비다.

## 교체 전 백업 준비 체크리스트 — 아직 실행하지 않음

다음 원격 작업에서는 기존 base Compose만 사용한다. EC2를 켜거나 후보를 적용하기 전에 유지보수 시간과 아래 보존 대상을 확인한다. 현재 실행/중지 상태는 AWS에서 재조회하지 않았다.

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

확인할 목적지는 PostgreSQL `/var/lib/postgresql/data`, Redis `/data`, Kafka `/tmp/kraft-combined-logs`다. 이름은 Compose 프로젝트와 실제 inspect로 확정하며 추정한 volume 이름으로 백업하지 않는다. 모든 쓰기/API·비동기 작업을 끝낸 뒤 앱 먼저, 저장소 다음 순서로 정상 중지하고 종료 상태를 확인해야 한다. **실제 stop·백업/copy·S3 전송·복원 명령은 이번 작업에서 실행하거나 자동화하지 않았다.** 현재 S3 dump만으로 세 저장소의 같은 시점 복원이 가능하다고 표시하지 않는다. 실서비스 사본 호환성/복귀 검증은 14단계 종료 묶음으로 수행한다.

## 실제 교체 전 필수 기준

1. 후보 유지보수/라이선스와 backport 수동 advisory 추적을 인수한다. 최종 소스 커밋·앱 이미지·인프라 archive·보안 보고서를 서로 연결하고 전달 전 재검사한다. 현재 scanner 통과가 데이터 호환성이나 인터넷 공개 승인이 아니다.
2. EC2의 실제 이미지 종류별 digest와 설정, cluster ID/node ID/log dir, Kafka finalized features/metadata.version·topic 설정·파티션 offset·consumer group offset을 읽기 전용으로 기록한다. 출력에 비밀/토큰을 남기지 않는다. 현재 metadata 값은 조회하지 않았으므로 추정하지 않는다.
3. 쓰기 요청과 비동기 작업을 중지하고 진행 중 트랜잭션/발행을 종료한 유지보수 시점을 정한다. 앱을 먼저 멈추고 DB·Redis·Kafka를 정상 종료한 뒤 **같은 중단 시점의** PG/Redis AOF·RDB/Kafka log·KRaft metadata/offset 전체를 별도 백업한다. volume 이름·소유권·checksum·복원 절차를 기록한다. 실행 중 volume의 파일 복사는 일관된 백업으로 취급하지 않는다.
4. 기존 S3 PostgreSQL dump는 보존하지만 Kafka/Redis 백업으로 간주하지 않는다. 현재 백업은 이 조건을 충족하지 않는다. Kafka 별도 백업 및 격리 사본 복원, 구버전으로 되돌리는 연습은 후속이다. 사본에는 새 프로젝트/volume/포트를 사용하고 원본 volume을 공유하지 않는다.
5. 단계 종료에 선정한 **실제 Kafka 4.2.2 후보**에서 기존 3.9 데이터 사본 기동과 앱 producer/consumer/admin·중복/DLT/복구를 검증한다. PostgreSQL 16.15·Redis 7.4.11의 기존 데이터·권한/경로·AOF·collation 및 Nginx non-root/proxy도 확인한다. 기존 cp-kafka 테스트 통과를 4.2.2 인수로 대체하지 않는다.
6. 기존 정적 quorum/cluster ID/node ID/log dir를 유지한다. Kafka broker software 교체와 metadata/features 승격은 분리한다. `storage format`, metadata 상향, dynamic quorum/새 그룹 기능 전환을 자동 실행하지 않는다. 현재 유지된 버전에서의 기동·복귀 가능 여부를 실제 격리 사본으로 확인하기 전 EC2 원본에는 적용하지 않는다. [Kafka 공식 upgrade 절차](https://kafka.apache.org/42/getting-started/upgrade/)

## 복귀 판단과 금지 사항

- 기동·인증·잔액 정합성·중복 처리·DLT/FDS/백로그 인수 실패 시 공개/쓰기 재개를 보류하고 복귀한다. 단일 broker이므로 무중단 업그레이드나 HA라고 설명하지 않는다.
- 교체 전 원본 이미지/archive·설정·일관된 데이터 백업을 모두 보존한다. 단순히 override를 빼는 것은 **구성 선택 복귀**일 뿐 데이터 rollback이 아니다.
- 새 broker/DB가 데이터를 기록하거나 metadata/schema를 변경했다면 이미지 태그만 되돌리는 것을 안전하다고 가정하지 않는다. 승인된 기존 이미지와 **교체 직전의 전체 일관된 데이터 사본**을 별도 복원하고 검증한다. 사본 복원은 백업 이후의 쓰기를 잃을 수 있으므로 복귀 판단이 끝날 때까지 쓰기를 재개하지 않는다.
- `down -v`, 원본 volume 삭제/덮어쓰기, `docker system prune`, cluster 재포맷, S3 기존 백업 삭제는 이 준비 작업에 포함하지 않는다. 현재 EC2·비밀·사용자 데이터·backup은 변경하지 않았다.

이번 확인 결과와 다음 작업은 [PROGRESS](PROGRESS.md), 전체 종료 기준은 [14단계 상태](STAGE_14_STATUS.md)를 따른다. 소단계에서는 구문/식별값만 확인하고 서비스 통합·전체 회귀는 14단계 종료에 모아 수행한다.
