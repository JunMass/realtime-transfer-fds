# 14단계 clean 앱과 후보 전달 묶음

## 전달 이후의 현재 상태 — 2026-10-21

아래 2026-10-20 묶음은 이후 사용자 EC2에서 23개 파일/checksum·native 이미지 5개 식별을 대조했고, 최종 후보의 격리 FDS/빈도/DLT/정상 재기동과 원본 `fds-demo` 교체·정상/중복 최소 인수까지 연결했다. 합의한 개인 비공개 단일 EC2/SSM 데모의 14단계 구현·인수와 [수동 운영·보관 기준](STAGE_14_OPERATIONS.md)·[면접 복습](STAGE_14_REVIEW.md) 정리를 완료했다. 실제 조건과 제한은 [교체 기록](DEPLOYMENT_REPLACEMENT.md), [격리 인수](DEPLOYMENT_ACCEPTANCE.md), [현재 진행](PROGRESS.md)을 따른다.

**묶음 hash·manifest·내부 문서는 생성 시점의 불변 스냅샷으로 보존한다.** 아래 “전달 후보/미인수”는 10월 20일 패키징 당시 상태이며 이 후속 인수 때문에 원본 tar/receipt를 고치거나 재생성하지 않았다. 현재 운영 JSON `/opt/fds-promote-kgeh6psb/compose.promotion.json`은 원본의 기존 6개 volume/자격 증명을 고정한 별도 서버 설정이며 전달 묶음에 비밀값을 추가하지 않는다.

현재 원본 8거래·잔액 983000/17000·실행 중과 교체 전/외부 백업 7거래 경계를 구분한다. 무손실 downgrade·독립 DR·공개 이미지/서비스 배포·상용 이용/법률 승인은 포함하지 않으며 문서 마무리에서 추가 테스트·scan·AWS 변경을 실행하지 않았다.

## 최신 전달 후보와 출처 기록 — 2026-10-20

새 clean 앱과 인프라 네 후보를 **갱신된 같은 DB**로 검사하고 별도 전달 묶음을 생성했다. 아래 10월 5일 묶음·출처 receipt·원격 사본은 보존한다. 이전 앱을 재태그하거나 exporter의 출처/보안 조건을 완화하지 않았다. [현재 진행](PROGRESS.md), [검사 기준·한계](STAGE_14_IMAGE_SCAN.md)를 따른다.

| 항목 | 현재 결과 |
| --- | --- |
| 앱 소스/태그 | `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` / `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` |
| 앱 공개 source tar SHA-256 | `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4` |
| 배포 구성 source commit | `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d` |
| 새 묶음 | `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz` |
| 묶음 크기/SHA-256 | 599,356,233 bytes (571.6 MiB) / `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9` |
| 실제 구성 대조 | source receipt에서 tar 구성 6개와 배포 커밋 바이트 일치 |
| receipt SHA-256 | `0c009332d74eff6f8103334cee639b59f20436183d851730ec381d114dbd792f` |

receipt 원본은 `build/stage14-evidence/source-link-aa41743c0e614b2c969422ead8eba732/source-receipt.json`이다. 묶음·checksum·앱/배포 source tar·receipt·build 로그/metadata는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0\delivery-20261020`에도 복사·SHA 대조해 `clean`으로 사라지지 않게 보존했다. Git에는 실제 이미지/보고서/비밀이 전달되지 않는다. 묶음은 **전달 후보**이며 EC2 업로드·native load·격리 기동·데이터/복귀·원본 교체 인수는 아직이다. 내부 문서는 생성 시점 스냅샷이므로 이 저장소의 최신 진행/인수 기록을 우선한다.

## 이전 전달 묶음 — 2026-10-05

2026-10-05. **개발 PC의 전달 후보 준비이며 EC2 교체·14단계 종료가 아니다.** 실제 env/secrets·원격 서버·사용자 volume·기존 백업을 변경하지 않는다. 서비스/데이터 호환성·복귀는 단계 종료 인수에서 확인한다.

## 이번에 준비한 것

- 앱은 테스트/CI를 완료했던 커밋 `5851f2bb8b93180757467459dbf5a69f33ac4238`의 필요한 파일만 `git archive`로 추출한 사본에서 빌드했다. 현재 작업 트리의 앱 빌드 입력도 이 커밋과 같음을 확인했으며 실제 `.env`나 미커밋 deploy 파일을 context로 넣지 않았다. 기존 `local-dirty` 이미지를 재태그한 것이 아니다.
- 새 태그는 `realtime-transfer-fds:sha-5851f2bb8b93180757467459dbf5a69f33ac4238`이며 revision label도 같은 전체 SHA다. Linux/amd64·UID 10001:10001을 확인했다. 기존 Dockerfile의 `bootJar`만 실행했으며 전체 `build`/테스트·서비스 기동은 하지 않았다.
- 새 앱 archive를 Grype 0.118.0·기존 high gate/only-fixed=false·빈 정책 ignore로 검사해 exit 0/Critical 0·High 0·Medium 73·Low 16·Negligible 3을 확인했다. DB v6.1.10, built `2026-10-04T08:11:47Z`, valid=true다. 이전 CI와 **같은 소스**지만 같은 image bytes나 새 CI 실행이라고 주장하지 않는다.
- [새 exporter](../scripts/Export-CandidateDeploymentBundle.ps1)는 앱·검사한 인프라 후보 4개·명시한 비밀 없는 배포 파일/문서만 새 고유 디렉터리로 복사해 검증·압축한다. 기존 앱 전용 exporter는 보존한다.

## 앱 출처와 식별값

| 대상 | SHA-256 |
| --- | --- |
| clean 입력 archive | `f6392b43b0cc48db92f282e463518da45c708e09073f00551e39fd0d0309bc68` |
| Desktop image index | `570c44ffee89ce90bc2e151de5e12ebd0d534c55b1c8012da7a5e6076aa1a3d3` |
| Linux amd64 manifest | `fefc82864bd8fdcd51603ac92a1f5ab44bf5a99a6e9c0d1ed9d6c95822123775` |
| 실제 config | `1c2a0f205718f2f0698316411fd1da8137b34bb6de0080aa2170a06598c855bd` |
| 앱 Docker archive | `287f853a799f3616dad0ecacac6234ddd57bef98721100d3e1586f6d202b270f` |
| 새 앱 보고서 | `22a81a8621fcb2c883fd17f74e256154214ac32cec6f2fb21bdd7b1d4e238dea` |

Git 제외 증거는 `build/stage14-evidence/20261005-clean-app-e1f1a33b/`의 `source-commit.tar`, `source/app.tar`, `reports/app.json`과 `clean-source/`다. 다음 `clean` 전에 기존 인프라 증거와 함께 별도 보존한다. 이 파일들·이미지·자격 증명은 Git으로 다른 PC에 자동 전달되지 않는다.

## 새 묶음의 내용과 재생성

```powershell
.\scripts\Export-CandidateDeploymentBundle.Unit.ps1
.\scripts\Export-CandidateDeploymentBundle.ps1 `
  -AppImageArchive "$PWD/build/stage14-evidence/20261005-clean-app-e1f1a33b/source/app.tar" `
  -AppScanReport "$PWD/build/stage14-evidence/20261005-clean-app-e1f1a33b/reports/app.json" `
  -AppSourceArchive "$PWD/build/stage14-evidence/20261005-clean-app-e1f1a33b/source-commit.tar" `
  -AppSourceCommit '5851f2bb8b93180757467459dbf5a69f33ac4238'
```

단위 확인은 실제 Docker/파일을 변경하지 않는다. exporter 본체는 Git/tar/기존 archive와 보고서만 사용하고 Docker나 AWS를 호출하지 않는다. 원본이 없는 다른 PC에서는 생성할 수 없다. 출력은 `build/deployment/candidate-<생성 식별자>/fds-candidate-deployment.tar.gz`와 별도 SHA-256 파일이다. 실패한 중간 출력이나 이전 묶음을 덮어쓰거나 삭제하지 않는다.

내용은 `images/{app,nginx,postgres,redis,kafka}.tar`, 대응하는 `reports/*.json`, clean 앱 입력 archive, base/후보 Compose, Nginx 설정, env example, 후보 manifest, scan policy와 관련 문서, `bundle-manifest.json`, `SHA256SUMS`다. **실제 deployment.env·secrets·credentials·AWS 로그인·DB 데이터는 포함하지 않는다.** 이미지 전체 내용의 새로운 secret scan을 완료했다는 의미는 아니다.

묶음 문서는 생성 시점의 저장소 문서 스냅샷이다. 저장소 전체/PowerShell 스크립트를 포함하지 않으므로 일부 상대 링크와 재생성 명령은 원본 Git 저장소에서 확인한다. 기존 서버 파일에 자동으로 덮어쓰는 설치 프로그램이 아니며, 실제 적용 명령은 백업/교체 인수 후 별도로 정한다.

생성 전에 후보 archive/report hash·report config/DB valid·도구/검사 정책/high gate와 앱 archive의 실제 config/platform/user/revision을 대조한다. 앱 입력 archive는 같은 Git 커밋에서 재생성해 hash를 비교한다. 복사 후에도 원본/출력 hash를 비교하고 묶음 전체 파일에 checksum을 붙인다. JSON의 Grype `ignore`에는 도구 자체의 `exact-indirect-match` 기본 규칙이 들어 있어 정책 파일의 빈 ignore와 구분한다. 프로젝트 예외/VEX나 gate 완화를 추가한 것이 아니다.

## 최종 배포본이 아니라 후보인 이유

`bundle-manifest.json`의 상태는 `TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`다. **앱은 clean 커밋에서 만들었지만 deploy/인프라 recipe/이 exporter와 문서는 아직 미커밋**이므로 전체 배포를 하나의 확정 커밋에서 만들었다고 기록하지 않는다. 각 파일의 hash는 기록한다. 커밋/푸시는 이번 구현 요청에서 하지 않는다.

인프라 4개는 기존 검사 archive/report를 그대로 사용한다. 이번에 인프라를 재빌드/재검사하지 않았다. scanner 통과·서명 APK/lock/checksum과 서비스·기존 데이터/라이선스/유지보수 인수는 별개다. 최종 커밋 연결, 유지보수/라이선스 책임, native Linux load 후 식별 대조, 일관된 DB/Redis/Kafka 백업, 격리 사본 복원·호환성/rollback·단계 종료 전체 회귀, EC2 교체 인수가 남는다. [교체·복귀 조건](DEPLOYMENT_REPLACEMENT.md), [진행 상태](PROGRESS.md)를 따른다.

현재 이 묶음을 S3/EC2에 전송하거나 원본 volume에 새 Compose를 `up`하지 않는다. 다음은 유지보수/최종 소스의 인수 경계를 정리하고 기존 데이터를 지키는 백업·단계 종료 검증을 준비하는 일이다. 큰 새 기능이나 공개 네트워크 구성을 추가하지 않는다.

## 후속: 로컬 소스 커밋 연결

위 미커밋 설명은 묶음을 생성했던 시점의 기록이다. 후속 작업에서는 배포 소스를 로컬 커밋한 뒤 [출처 기록 스크립트](../scripts/Export-DeploymentSourceReceipt.ps1)를 실행한다. 기존 560.8 MiB 묶음을 다시 압축하거나 덮어쓰지 않고, 그 archive SHA-256과 배포 source commit을 별도 receipt로 연결한다.

```powershell
.\scripts\Export-DeploymentSourceReceipt.ps1 -BundleDirectory "$PWD/build/deployment/candidate-20261005-091404-6cb40a8e"
```

HEAD의 tracked source와 작업 파일이 같고 필요한 파일이 모두 커밋되어 있어야 한다. 실제 tar에서 구성 6개만 추출해 Git 커밋에서 추출한 구성의 SHA-256과 대조하고, recipe/lock/patch/exporter를 포함하는 명시적 source 입력을 `git archive`로 보존한다. 실제 env·secrets·credentials는 목록에 없다. 출력은 Git 제외 `build/stage14-evidence/source-link-*/`의 `source-receipt.json`과 `deployment-inputs.tar`다. 원본 묶음의 문서·manifest는 당시 스냅샷을 그대로 유지한다.

이것은 **후속 커밋과 후보 구성의 바이트 연결**이다. 커밋 전에 만든 인프라를 해당 커밋의 CI에서 빌드했다는 서명 증명, 최신 scan, 라이선스/유지보수 인수, native Linux import나 실제 배포 인수로 보지 않는다. GitHub 푸시는 별도 요청으로 진행한다. 백업 준비와 미실행 작업은 [교체 준비](DEPLOYMENT_REPLACEMENT.md)를 따른다.
