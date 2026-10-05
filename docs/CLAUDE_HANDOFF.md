# Claude/Codex 작업 인수인계

기준일: **2026-10-05**. 이 문서는 다른 PC나 Claude에서 14단계를 안전하게 이어가기 위한 현재 상태 요약이다. 실제 완료 여부의 상세 근거는 [진행 상태](PROGRESS.md), 배포/복귀 조건은 [교체 안내](DEPLOYMENT_REPLACEMENT.md), 전체 배포 현황은 [14단계 상태](STAGE_14_STATUS.md)를 우선한다.

## 시작 전 읽을 순서

1. [README](../README.md)
2. [작업 규칙](../AGENTS.md)
3. [프로젝트 개요](PROJECT_OVERVIEW.md)
4. [진행 상태](PROGRESS.md)
5. [설계 결정](DECISIONS.md)
6. [API 명세](API_SPEC.md)
7. 이 문서

명령 실행 전에는 `git status --short`, `git log -1 --oneline`으로 현재 작업 트리와 기준 커밋을 확인한다. 비밀값, 토큰, Slack Webhook URL, presigned S3 URL, AWS 자격 증명은 채팅·Git·로그에 넣지 않는다.

## 저장소와 구현 상태

- 프로젝트는 Java 21 / Spring Boot 3.5.16 기반의 Kafka 비동기 이체·PostgreSQL 정산·Redis 규칙 기반 FDS 데모다.
- 1~13단계는 완료했다. 13단계의 전체 회귀는 819개 테스트 성공 기록이 있으며, 14단계는 진행 중이다.
- 앱/CI의 clean 기준 커밋은 `5851f2bb8b93180757467459dbf5a69f33ac4238`이다.
- 14단계 배포 후보와 소스 연결 기준은 `758726d3d2cde61f924cc40c1d59033f81f2039e`이며, 이후 백업·전달 준비 기록 커밋은 `d105433`이다.
- 이번 인수인계 문서를 포함한 변경은 커밋·푸시 후 다른 PC에서 사용한다. Git이 `.env`, `deploy/deployment.env`, `deploy/secrets/`, `deploy/credentials/`, `build/`를 전달하지 않는다는 점을 유의한다.

## EC2의 현재 상태 — 원본은 보호 대상

- 서울 리전의 단일 Ubuntu 24.04 amd64 EC2를 SSM으로만 관리한다. 배포 루트는 `/opt/realtime-transfer-fds`, Compose 프로젝트는 `fds-demo`다.
- 원본 5개 컨테이너(app, nginx, postgres, redis, kafka)는 마지막 확인 시 모두 **중지 상태**다. PostgreSQL/Redis/Nginx는 exit 0, app/Kafka는 정상 종료에 해당하는 exit 143 기록이며 OOM은 확인되지 않았다.
- 원본 데이터·설정·이미지는 검증 사본과 공유하지 않는다. 원본 서비스를 시작하거나 원본 volume/설정에 후보 이미지를 연결하는 것은 이번 인수인계의 승인 범위가 아니다.
- 외부 공개 포트는 없고, 필요할 때만 PC의 SSM 포트 포워딩으로 EC2 loopback Nginx에 접속한다. 공개 HTTPS 배포나 도메인 연결은 완료되지 않았다.

## 보존한 증거와 사본

원본을 멈춘 같은 시점에 다음을 사용자 SSM/CloudShell 작업으로 생성·확인했다.

| 대상 | 위치/결과 | 의미와 한계 |
| --- | --- | --- |
| PostgreSQL·Redis·Kafka 데이터 | EC2 root 전용 volume archive 4개 및 비공개 S3 복사본 | archive·S3 재다운로드·내부 checksum은 확인했지만 실제 서비스 복원은 아직 아님 |
| 기존 설정·비밀·토큰 파일 사본 | EC2 `/var/backups/fds-rollback-IkCTX2h5`의 root 전용 archive | 호스트 내부 보관일 뿐, 호스트 소실에 대비한 외부 비밀 보관은 아님 |
| 구버전 이미지 5개 | 같은 경로의 `old-images.tar` | 저장 및 checksum만 확인했으며 재load/실제 rollback은 아직 아님 |
| 후보 이미지 5개 | EC2 `/opt/fds-candidate-6tocAQfy` 아래 추출 자료와 Docker load | archive checksum·Linux amd64 native ID 대조는 완료, 실제 기존 데이터 호환성은 미검증 |
| 격리 복원용 파일 사본 | EC2 `/opt/fds-acceptance-kk6PL8oa` | data 4개와 설정 사본을 분리해 준비했으며 컨테이너는 아직 만들지 않음 |

격리 사본의 Compose 구문은 별도 프로젝트 `fds-acceptance-kk6pl8oa`, `127.0.0.1:19080`, 사본 bind mount, 처리 기능 비활성화 조건으로 `ISOLATION_CONFIG_OK`를 확인했다. 당시 override는 표준입력으로만 전달했으므로 재사용 가능한 파일은 아직 저장되지 않았다.

## 이미 확인한 운영 시나리오

- 원본 구성에서 Flyway V1~V6, Topic 2개 각각 3 partitions, 인증/인가, health/readiness, 정상 이체·동일 요청 재처리, FDS 이력 부족/빈도 Alert, FDS 완료, 정상 재기동 후 데이터 보존을 확인했다.
- 기준 데이터의 마지막 주요 값은 계좌 1/2 잔액 984,000.00 / 16,000.00, 완료 이체 7건, `HIGH_FREQUENCY` Alert 1건(PENDING)이었다. 이는 사본 복원 후 비교할 기준이며 새로운 운영 데이터가 아니다.
- Redis는 `fds:{1}:transfers`의 ZCARD 7과 시작 시각 metadata를, Kafka는 `transfer-command` 끝 offset 9/0/0 및 DLT 0/0/0을 마지막 기준으로 기록했다. **끝 offset과 consumer group committed offset은 서로 다르므로 같은 의미로 취급하지 않는다.**
- 후보 Nginx·PostgreSQL·Redis·Kafka 이미지 4개와 clean 앱 후보는 로컬 scan 기준 Critical/High 0/0 기록이 있다. 이 결과는 라이선스 최종 인수, 새 보안 scan, 실제 서비스 호환성 또는 인터넷 공개 승인이 아니다.

## 다음 작업 — 14단계 종료 검증 묶음

다음 작업은 이미 준비된 격리 사본만 대상으로 한다. 원본 EC2 서비스 교체나 Kafka metadata/features 승격은 별도의 명시적 승인 없이는 하지 않는다.

1. 저장소에 재사용 가능한 격리 Compose override를 작성한다. 원본과 다른 프로젝트명·loopback `19080`·사본의 네 데이터 bind·사본 secret/Nginx 설정·`pull_policy: never`·`restart: "no"`를 강제한다. 기존 named volume과 host `8080` 포트가 합쳐지지 않아야 한다.
2. 이 파일로 `config --quiet`를 다시 확인하고, 구버전 이미지와 사본 저장소를 먼저 기동한다. 시작 전에 원본 5개 컨테이너가 exited인지 재확인한다.
3. PostgreSQL(Flyway·잔액·이체·Alert), Redis(ZSET·metadata), Kafka(topic·**`kafka-features.sh ... describe`**의 finalized version·`settlement` consumer group offset)을 읽기 전용으로 수집해 구버전 사본 기준값을 확인한다.
4. 같은 사본을 이용해 후보 이미지의 기동·health/readiness·데이터 읽기 호환성을 확인한다. Kafka는 broker 교체와 metadata/features 승격을 절대 묶지 않으며 `storage format`, `upgrade`, `downgrade`, dynamic quorum 작업을 실행하지 않는다.
5. 후보 검증 뒤 구버전 이미지로 사본을 다시 기동하고 기준값과 health를 재확인한다. 이는 사본에서의 복귀 연습이며 원본의 rollback이 아니다.
6. 위 원격 사본 검증이 끝난 뒤에만 14단계 종료용 전체 회귀를 한 번 수행한다. `clean build` 전에는 Git 제외 `build/`의 후보 archive/report 증거를 별도 보존한다. 현재 개발 PC에서는 Docker CLI 위치를 확인하지 못해 로컬 Docker/Testcontainers 실행이 막힌 상태였으므로, Docker Desktop을 정상화한 뒤 수행 여부와 결과를 기록한다.

각 단계는 실제 명령·결과·실패 원인을 [PROGRESS.md](PROGRESS.md)에 갱신한다. 통과하지 않은 항목을 완료라고 쓰지 않는다.

## 절대 하지 말 것

- `docker compose down -v`, 원본 volume 삭제·덮어쓰기, `docker system prune`, Kafka 재format/metadata 승격, 기존 S3 백업 삭제
- 원본 `/opt/realtime-transfer-fds`의 `fds-demo`에 후보 Compose를 바로 적용하거나 원본 데이터를 사본과 공유하는 작업
- `docker inspect`의 `Config.Env`, 실제 `deployment.env`, token/secret 파일 본문을 출력·기록하는 작업
- 후보 scan 결과만으로 라이선스 적합성·보안 완결·실제 rollback·고가용성·공개 서비스 준비 완료를 주장하는 작업

## Claude에 바로 붙여넣을 시작 문구

```text
GitHub의 realtime-transfer-fds 저장소를 열고 README.md, AGENTS.md,
docs/PROJECT_OVERVIEW.md, docs/PROGRESS.md, docs/DECISIONS.md,
docs/API_SPEC.md, docs/CLAUDE_HANDOFF.md 순서로 읽어줘.
현재는 14단계 종료 검증 전이며, EC2 원본 fds-demo 서비스와 데이터는 건드리지 말고
/opt/fds-acceptance-kk6PL8oa 사본만 사용해. 먼저 재사용 가능한 격리 Compose override를
작성하고 구문을 검증한 뒤, 구버전 사본 기준 확인 → 후보 호환성 → 사본 복귀 → 단계 종료 회귀
순서로 진행해. 토큰·비밀번호·presigned URL·AWS 자격 증명은 절대 출력하거나 커밋하지 마.
Kafka metadata/features 승격과 원본 EC2 교체는 내 별도 승인 전에는 하지 마.
```

## 인수인계 후 확인 명령

다른 PC에서 저장소를 받은 직후에는 다음만 실행한다. 원격 서비스나 로컬 Docker를 변경하지 않는다.

```powershell
git status --short
git log -1 --oneline
git remote -v
```

출력이 깨끗하고 최신 커밋이 보이면, 위 시작 문구와 함께 Claude에게 작업을 요청한다. EC2의 실제 상태는 Git에 저장되지 않으므로 SSM에 연결하기 전 이 문서의 원본 보호 조건을 다시 확인한다.
