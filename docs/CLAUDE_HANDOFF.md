# Claude/Codex 작업 인수인계

## 현재 재개 지점 — 2026-10-26

14단계는 합의한 개인 비공개 EC2/SSM 데모 범위로 종료됐으며 15단계 자료 정리를 진행했다. README를 요약하고 [구조도/경계](ARCHITECTURE.md), [대표 사례](PORTFOLIO_CASES.md), [면접 설명 초안](STAGE_15_REVIEW.md)을 추가했다. 이전 README는 [보존 문서](README_HISTORY.md)로 이동했고 기존 더티 작업을 보존했다.

다음은 사용자가 [로컬 수동 테스트 가이드](LOCAL_DEMO_TEST_GUIDE.md)를 따라 실행하고 결과표를 남기는 일이다. 전체 업무 데이터 초기화는 10월 26일 요청으로 이미 수행했으므로 다시 삭제하지 않는다. 가이드의 테스트 값은 예상 결과이지 현재 데이터가 아니다. 기본 Start-LocalDemo는 자동 처리 비활성이며 실제 이체 시연은 가이드의 활성화 절차가 필요하다. 토큰/덤프는 Git 밖 D 캐시에 있고 읽어 출력하지 않는다.

15단계 전체 완료가 아니다. 실제 웹 결과 반영·발견 이슈 대응·단계 종료 시 변경 범위에 맞는 최종 검증이 남는다. 사용자가 수동 테스트를 맡는다고 자동 회귀 검증을 생략하는 뜻은 아니다. 이번 작업은 문서만 변경했고 서버/데이터/EC2·테스트/build·커밋/푸시를 실행하지 않았다. 기존 833개 결과를 새 UI 변경의 전체 검증으로 사용하지 않는다. EC2 c382011 이미지에는 로컬 UI가 없다. 상세 실제 점검은 PROGRESS 최상단을 따른다.

아래 10월 21일의 현재/다음 표현은 당시 인수인계 이력이다. 최신 실행 상태는 이번 문서 작업에서 조회하지 않았다.

## 현재 재개 지점 — 2026-10-21

**15단계의 작은 데모 UI를 사용자 요청으로 로컬 구현했다.** `src/main/resources/static/demo`의 HTML/CSS/JS와 정확한 정적 GET allowlist만 추가했다. 사용법은 [DEMO_UI](DEMO_UI.md), 최신 검증은 [PROGRESS](PROGRESS.md)를 따른다. 핵심 JS 8개·선택 MVC/보안 31개 성공, 합성 HTTP fixture의 Chromium 검사/화면 확인을 마쳤다. Docker/전체 테스트/실제 API 요청·새 이미지/배포·커밋/푸시는 하지 않았다. EC2 c382011 이미지에 이 화면이 있다고 안내하지 않는다. 다음은 사용자 로컬 화면 확인과 포트폴리오 전달 자료 정리다.

14단계는 합의한 개인 비공개 단일 EC2/SSM 데모 범위로 마무리했다. [운영·보관 기준](STAGE_14_OPERATIONS.md), [유지보수·고지 경계](CANDIDATE_MAINTENANCE.md), [면접 복습](STAGE_14_REVIEW.md)을 따른다. 추가 EC2 POST/10분 warmup/전체 테스트/scan은 반복하지 않는다.

운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/프로젝트 `fds-demo`다. 원본 8거래·잔액 983000/17000·Alert 1, 검증 백업은 7거래 경계이며 신규 거래까지 외부 백업됐다고 주장하지 않는다. 서버/원본 5개는 마지막 사용자 관측에서 실행 중이다. 실제 stop/EC2 Stop 결과는 받지 않았고 이번 문서 작업으로 중지·기동·AWS 변경·커밋/푸시를 하지 않았다. 기존 더티 변경과 백업·D 드라이브 증거를 보존한다.

숫자 보관 일수·자동 백업/삭제·예산 알림·S3 lifecycle은 미결정/미실행이며, 현재는 자료 보존과 삭제/다음 변경 전 사용자 별도 검토의 수동 기준만 문서화했다. 독립 새 호스트 전체 복구·PITR/HA·무손실 downgrade·공개 HTTPS·전체 법률/공개 재배포 승인은 제외다. 로컬 최종 XML 90클래스/833개 성공과 코드 CI를 구분하고, 최종 로컬 전체 exit·완전한 로그/시간 미보존 한계를 유지한다. 아래 날짜별 대기·미완료 표시는 당시 이력이다.

## 종료 전 관측 이력 — 2026-10-21

최신 원본 최소 인수(UTC 06:18:45): 동일 1,000원 두 POST 모두 202, 실제 거래 8/총 거래 8/해당 UUID 1·계좌 1→2·금액 1000·COMPLETED, 잔액 984000/16000→983000/17000을 확인했다. source 9→11/DLT 0, group partition 0 committed/end 11/11·lag 0/다른 partition end 0이다. 전체 Alert 1/신규 0/FDS 작업 0이며 거래 8 FDS는 초기 이력 부족 FAILED·시도 1·retry 없음이다. 이체 실패나 FDS 평가 완료로 확대하지 않는다. Consumer RUNNING·집계/복구 true·복구 스캔 COMPLETED(last 06:18:37.077009317Z)·FDS PENDING 0/알림 PENDING 1·알림 false를 확인했다. 빈 스캔 완료와 실제 장애 복구는 구분한다.

원본 교체/선택 관측/처리 활성화/정상·중복 최소 인수는 완료다. 원본 8거래와 교체 직전 77M/기존 외부 백업 7거래를 구분한다. 구버전 base Compose의 up을 사용하지 않으며 현재 운영/복습·다음 작업은 최상단 종료 기록을 우선한다. 아래 발행 대기는 이전 이력이다.

최신 실제 활성화(UTC06:05:38): 앱만 재생성/Started, `PROCESSING_ENABLE_RESULTS_COLLECTED`, 인증 readiness/info200/UP, Consumer RUNNING·FDS집계/자동복구true·알림/dispatchfalse·FDS PENDING0/알림 PENDING1을 확인했다. recovery NEVER_RUN은 첫 스캔 미실행이며 성공/오류로 확대하지 않는다. 비활성config 사본의 구체파일명은 사용자 결과에 포함되지 않았다. 저장소/Nginx 재시작·offsetreset·metadata승격·새POST는 하지 않았다.

다음은 새UUID `fd500014-0021-4000-8000-000000000001`/1→2/1000원 동일payload의 POST2개로 원본 정상/중복 최소 인수다. 아직 발행 결과는 없다. 직전 readonly SQL의 계좌2·잔액984000/16000·총거래7·Alert1·UUID0, 최신Kafkaend source9/DLT0 및 actual 활성화/알림false를 확인해 다르면 발행하지 않는다. POST 자동재시도 금지·각202/동일UUID 확인 뒤 다음 의도된POST만 수행하고 GET만 boundedpoll한다. 이후 총8/UUID1/잔액983000·17000/해당금액계좌상태와group관측을 확인한다. 초기FDS이력부족은 별도로 판단하고10분warmup/전체suite는 반복하지 않는다. 로컬 준비 helper는 `D:\Project\realtime-transfer-fds-evidence\promotion-20261021\smoke_original.py`이며 서버 실행 결과와 구분한다. 오류/timeout/응답불명 때 재POST하지 말고GET/DB로 확인한다. 아래 활성화 대기는 이전 이력이다.

최신 실제 원본 조회(UTC05:51:53): `ORIGINAL_BASELINE_COLLECTED`, 계좌2·잔액984000/16000·거래7·Alert1·V1~V6 성공·거래7/기존UUID 이체/FDS COMPLETED, Redis AOF/loading/rewrite/write정상, Kafka finalizedmetadata3.9-IV0/kraft0(epoch47244)·기존 두 TopicId/3partition·earliest=latest source9/0/0·DLT0/0/0, 기존3사본 모두중지를 확인했다. 과거 원본 관측과 일치하지만 교체 직전 SQL 전수 비교는 아니며 source end9를 현재레코드9개로 설명하지 않는다.

다음은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`의 Consumer/FDS집계/자동복구3개만true, 나머지알림/수동4개false로 바꾸는 앱 단독 재생성이다. 아직 실행 결과는 없다. 모든7개false 사전조건·전후 resolved Compose차이3개값만 허용·고유600 비활성config사본·atomic replace를 거쳐 actual 인증readiness/info로 관측한다. 저장소/Nginx 재시작·offsetreset·metadata승격·새POST는 포함하지 않는다. 활성화 즉시 원본 쓰기가 가능하며 실패 시 자동 flagrollback/구버전기동으로 돌리지 않는다. 이후 새정상/중복 최소인수·운영정책/면접복습과14단계종료가 남는다. 아래 조회 대기는 이전 시점 이력이다.

최신 실제 원본 적용 결과(UTC05:46:58): `ORIGINAL_START_RESULTS_COLLECTED`, `fds-demo`5개가 승인 새 이미지로 재생성/기동됐고 익명 health·인증 readiness/info 모두200/UP다. 앱 ps는 Up(healthcheck없음), Kafka/PG/Redis/Nginx는Healthy, host는127.0.0.1:8080만 매핑이다. Consumer/FDS/복구/알림은 비활성·FDS PENDING0/알림 PENDING1이다. 원본 이미지 적용/비활성 웹 준비는 완료이며 아래 기동 미실행 문구는 과거 이력이다. 원본6volume·설정파일과77M snapshot은 보존했으나 서비스 시작에 따른 내부 쓰기까지 없다는 뜻은 아니다.

다음은 PostgreSQL 잔액·건수/V1~V6/거래7, Redis AOF 상태, Kafka finalized metadata/토픽/earliest/latest와 다른3개 사본 중지를 읽기 전용으로 조회하는 일이다. 결과는 아직 없다. 과거 원본 기준은7거래/잔액984000·16000/Alert1이며 교체 직전 SQL을 직접 수집하지 않았으므로 기동 후 관측을 교체 직전 전수 일치 증거로 확대하지 않는다. 사본14거래를 요구/복사하거나 만료그룹을 reset하지 않는다. 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`, 프로젝트 `fds-demo`를 유지한다. 이후 처리 활성화/최소 인수·운영정책/면접복습과14단계 종료가 남는다.

최신 실제 staging 결과: `/opt/fds-promote-kgeh6psb`, 5이미지(native ID/앱revision) 일치·기존6volume external 고정·7기능false·원본 무수정·`STAGING_CONFIG_OK`를 확인했다. 운영 대상은 이 디렉터리의 standalone `compose.promotion.json`과 프로젝트 `fds-demo`다. 원본 env/base Compose나 격리 acceptance override를 다시 기준으로 쓰지 않는다. 다음 안내는 sanitized 환경·pull/build 금지로 이 구성의 실제 원본5개 재생성/기동과 익명 health·인증 readiness/info 확인이다. 아직 원격 기동 결과는 없다. Docker healthcheck 없는 앱은 actual HTTP로 판정하며, 이후 선택 원본 데이터 기준값/처리 활성화·운영 정책/복습을 이어간다. 기존6volume·77M 현재원본 백업·과거 복귀 이미지 자료를 보존하며 metadata 승격/format·사본14거래 복사·실제Slack·원본 데이터 삭제는 하지 않는다. 아래 staging 대기 문구는 이전 시점 이력이다.

최신 후속 결과 `CURRENT_ORIGINAL_BACKUP_OK`에서 `/var/backups/fds-preupgrade-uDX706BL`의 원본6volume archive와 private-config/연결/참조 기록 총11개 checksum OK·77M를 확인했다. 재개 명령의 원본 중지/volume 미사용·root700·파일600 조건도 통과했다. 아래 변수 충돌에 따른 부분 백업은 이제 완료로 갱신하되, 외부 보관/새 복원이나 교체 이후 쓰기의 무손실 복귀 증거로 확대하지 않는다. 다음은 새 `/opt/fds-promote-*` private staging에서 payload Compose/Nginx·env 사본, 정확한5이미지 ID/revision·기존6volume external·원본 secrets/cluster ID·loopback8080·7기능false를 검사하는 일이다. staging 경로/결과는 아직 없고 원본 기동/교체도 미실행이다. app에는 Docker healthcheck가 없으므로 이후 actualHTTP로 판정한다. 로컬 준비 helper는 저장소 밖 `D:\Project\realtime-transfer-fds-evidence\promotion-20261021\prepare_original.py`이며 서버 실행 결과와 구분한다.

최신 백업 시도는 `/var/backups/fds-preupgrade-uDX706BL` 생성 뒤 `VOLUME_NAME_MISMATCH=postgres`로 중단됐다. 에이전트 Bash 안내의 `fdsCheckStopped`가 비local `fdsService`를 반복변수로 써 호출자의 local 서비스 값을 kafka로 덮은 것이 원인이다. 실제 원본 volume 이름 변경이 확인된 것은 아니다. 첫 volume archive 전에 멈췄고 설정/식별 파일 단계까지만 지나갔으며 원본 기동/권한/데이터 변경은 없다. snapshot 완료/무결성을 통과로 기록하지 않는다. 반복변수를 별도 local `fdsCheckService`로 고치고 명시 실패 전파 후 같은 경로의 기존 private 파일 조건과 미작성 출력 경로를 검사해 volume 단계만 이어간다. 원격 재개 결과는 아직 없고 아래 경로 미생성 대기는 이전 이력이다. 로컬 무Docker/무파일 Bash 예제에서 수정 전 kafka/수정 후 postgres를 확인했다.

사용자가 작업을 재개했고 **EC2 ON·SSM 접속 가능**을 확인했다. 오늘 사용자 `docker ps -a` 결과로 원본 `fds-demo`, 이전 후보 `fds-acceptance-kk6pl8oa`, 구버전 복귀 `fds-acceptance-hcjepyoh`, 새 후보 `fds-acceptance-qcnwbng3`의 **20개 컨테이너 모두 Exited**를 확인했다. 각 프로젝트의 app/Kafka는 exit 143, 나머지는 exit 0이다. 새 후보 5개는 약 16시간 전, 이전 후보/복귀 사본은 약 5일 전, 원본은 약 2주 전 중지 표시다. 전일 나머지 저장소 중지 미확정은 현재 컨테이너 상태에 한해 해소됐으며, 과거 EC2 Stop 실행 여부나 중지 원인은 이 조회만으로 확정하지 않는다.

새 후보 표시 이미지도 전달한 참조와 일치한다. 앱 `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`, Nginx `realtime-transfer-fds/nginx:candidate-20261015-openssl`, PostgreSQL `realtime-transfer-fds/postgres:candidate-20261015-openssl`, Redis `realtime-transfer-fds/redis:candidate-20261005-zlib`, Kafka `realtime-transfer-fds/kafka:candidate-20261019-lz4-a94221d0`다. 이는 이름/태그 표시 확인이며 오늘 native image ID나 실제 data volume을 다시 대조한 결과는 아니다. 컨테이너 start/Compose up·새 POST·테스트/scan·원본 교체는 하지 않았다.

후속 사용자 결과 **`ROLLBACK_BACKUP_CHECKS_COLLECTED`**로 기존 복귀 자료의 읽기 전용 재검사도 통과했다. `/var/backups/fds-volumes-PHl2UdiL/SHA256SUMS`의 데이터 archive 4개, `/var/backups/fds-rollback-IkCTX2h5/SHA256SUMS`의 `private-config.tar.gz`/`old-images.txt`, 같은 디렉터리의 `OLD_IMAGE_SHA256SUMS`에 기록한 `old-images.tar`까지 **7개 모두 보관된 checksum 목록과 일치**했다. 두 보관 디렉터리의 실제 경로·700/root:root와 각 대상의 일반 파일·비링크·600/root:root 조건을 통과했다. 실제 크기는 PostgreSQL 74,823,680 / Redis 10,240 / Kafka 3,655,680 / Kafka 추가 data 10,240 / 비밀 포함 설정 3,206 / 이미지 inventory 599 / 구버전 이미지 archive 548,211,712 bytes다. 외부의 독립된 신뢰 기준이나 현재 원본 volume 내용과 대조한 검사는 아니며 비밀 본문 출력·추출·load·기동은 하지 않았다.

이 교체 전 자료와 기존 인수의 연결을 유지하는 범위에서 **7거래 스냅샷의 선택 구버전 복원 근거를 조건부 재사용**할 수 있다. 이번 checksum 확인 자체가 새 복원 실행이거나 현재 원본 volume 내용의 동일성·새 후보 14거래 쓰기의 무손실 downgrade 증거는 아니다.

사용자가 **“원래 배포 버전 적용하자”라고 명시적으로 승인**했다. 승인 범위는 검증한 후보를 원본 프로젝트 `fds-demo`에 적용하는 것이며 아직 실제 교체를 실행하지 않았다. 후속 원본 읽기 전용 조회로 5개 컨테이너가 모두 Exited이며 이미지 ID가 기존 구버전 기록과 일치함을 확인했다. Nginx bind는 `/opt/realtime-transfer-fds/deploy/nginx.conf`, PostgreSQL의 DB_PASSWORD bind도 기존 원본 secret 경로다. 실제 env·비밀 본문이나 `Config.Env`는 출력하지 않았다.

원본 영속 연결은 다음 6개 volume이며 각 source는 `/var/lib/docker/volumes/<아래 이름>/_data`다. 격리 사본 bind와 공유하지 않는다.

| 원본 volume 이름 | 컨테이너 목적지 |
| --- | --- |
| `fds-demo_postgres-data` | `/var/lib/postgresql/data` |
| `fds-demo_redis-data` | `/data` |
| `fds-demo_kafka-data` | `/tmp/kraft-combined-logs` |
| `a729e4bb679e186d8e5e19c4df1e5e2487d4a4115c1cd21e6840c6867b470adc` | Kafka `/etc/kafka/secrets` |
| `4b0c79e48b1f1050f997757fe215bc7b58571a7bc83f93aa75c8e16b40e7f221` | Kafka `/mnt/shared/config` |
| `9686ab01429418532137dc874e5255aebf4c8d3c55df6017e63c89b2b9aed5a1` | Kafka `/var/lib/kafka/data` |

원본 metadata 조회도 확인했다. `/opt/realtime-transfer-fds`는 mode755/root:root/4096 bytes, `compose.deploy.yml`은 mode644/root:root/5214 bytes, `deploy/nginx.conf`는 mode644/root:root/1300 bytes, `deploy/deployment.env`는 mode644/root:root/509 bytes다. 파일 크기/권한 확인일 뿐 env 내용이나 데이터 volume 내용·최신 백업 완료를 뜻하지 않는다.

다음은 중지된 **실제 원본 6개 volume**(Kafka 보조 secrets/shared-config 포함)의 일관된 최신 archive와 지정한 설정 8개 파일(base Compose·Nginx·실제 env·secret 3개·역할 token 2개)/부모 디렉터리 metadata를 별도 새 snapshot에 보존하는 일이다. 새 보관 경로는 `mktemp`로 만드는 `/var/backups/fds-preupgrade-*`를 계획하며 아직 경로 생성/복사 결과는 없다. `umask 077`, root 전용 mode700 디렉터리·mode600 archive, 숫자 UID/GID와 volume 최상위 디렉터리 metadata를 보존하고 원본 권한은 바꾸지 않는다. 원본 컨테이너 중지·실제 mount와 실행 중 사용 부재를 재검사한다. 현재 구버전 5개 이미지 ID/reference가 이미 검증한 구버전 inventory와 일치하면 새 snapshot에는 그 식별/기존 archive 연결을 남기고 548MB 이미지 묶음을 무조건 중복 저장하지 않는다. 앞선 backup checksum만으로 현재 원본 내용이 같다고 가정하지 않는다.

그 뒤 최신 공개 설정은 별도 staging에 준비하고 검증한 5개 후보의 native 이미지 ID·플랫폼과 앱 revision을 대조한다. 기존 실제 env/secret·cluster ID와 원본 저장소 연결을 보존하며 최초 원본 후보 기동은 처리/알림을 비활성화한 채 저장소 기준값과 실제 HTTP를 최소 확인한 뒤 처리 활성화를 이어간다. 격리 사본의 14거래 데이터를 원본으로 복사하거나 원본 backup/설정을 덮지 않으며 Kafka format·metadata/features 승격·새 공개 포트/IAM/유료 자원·실제 Slack 발송은 승인 범위에 추가하지 않는다. 새 전체 복원·833개 회귀·이미지 scan을 자동으로 반복하지 않는다.

유지보수/고지·최소 보관/비용 정책·최종 복습과 14단계 완료 판단은 여전히 남는다. 로컬 문서 5개의 미커밋 변경을 보존했고 커밋/푸시는 하지 않았다. 아래 승인 대기·종료/조회 대기 문구는 각 이전 시점의 이력이며 이 재개 지점을 우선한다.

## 사용자 요청으로 오늘 종료 — 2026-10-20

오늘 추가 작업은 중단한다. 아래 새 후보 대표 기능·정상 재시작 인수는 완료했고 **실제 원본 교체는 아직 선택/승인되지 않았다.** 다음은 실제 EC2/새 후보/원본·기존 사본 상태 확인 뒤 복귀 자료 재사용 범위·원본 적용 여부 결정, 운영 정책·최종 복습이다. 마지막 확인에서 새 후보는 실행 중이었고 이후 컨테이너 stop/EC2 Stop 완료 결과는 아직 없다. 안내한 종료 명령을 실제 실행 완료로 간주하지 않는다. 추가 테스트·배포·커밋/푸시는 하지 않았다.

## 가장 최근 실행 지점 — 새 후보 정상 재시작 보존 확인, 2026-10-20

새 사본 `/opt/fds-acceptance-qCnwbng3` / `fds-acceptance-qcnwbng3` / loopback 19080의 정상 stop/start 후 보존을 확인했다(UTC 13:14:31). DB 잔액 977000/23000·거래 14건·Alert 3건, requestId `fd500014-0020-4000-8000-000000000008`의 거래 14 이체/FDS COMPLETED가 유지됐다. Redis는 재시작 전후 ZCARD 7·started `1792500333149`가 같고, Kafka source end 18/0/0·DLT end 1/0/0·settlement partition 0 committed/end 18/18·lag 0이다. finalized metadata `3.9-IV0`·kraft `0`도 유지됐다(epoch 54057). 익명 health와 인증 readiness는 UP/HTTP 200, 인증 info도 HTTP 200이다. Consumer RUNNING·FDS 집계/복구 true·복구 스캔 COMPLETED(UTC 13:14:22.413)·FDS PENDING 0/알림 PENDING 3·알림/dispatch false를 확인했다. 앱은 running과 실제 HTTP 결과로 판정했으며 Docker Healthy라고 해석하지 않는다.

중간에 새 컨테이너 5개 stop 응답과 저장소 3개 running/healthy 후 앱의 `HEALTH_TIMEOUT` / `running NONE`에서 안내가 멈췄다. **앱에는 Docker healthcheck가 없어 NONE은 probe 부재이며, Healthy를 기다린 안내 조건이 잘못됐다.** 전체 재시작을 반복하지 않고 기존 새 Nginx만 시작해 위 HTTP·데이터 비교를 마쳤다. 이 과정에서 새 POST·Compose 재생성/pull·구버전 helper·healthcheck 추가/코드 수정/재빌드는 하지 않았다.

직전 실제 10분 관측 인수(UTC 13:00:21)도 통과했다. 끝번호 8의 정상 1000.00 요청 202/조회 200, 거래 14의 이체/FDS 모두 COMPLETED·failureCode=null·시도 1·retry 없음·신규 경고 0이었다. 당시 복구 스캔 완료 시각은 `2026-10-20T13:00:01.952309159Z`다. 위 재시작 후 관측과 구분한다.

다음은 **기존 복귀 근거의 재사용 범위와 원본 교체 여부를 정하고 운영 정책·최종 복습을 마무리**하는 일이다. 기존 백업/구버전 복원 인수는 교체 전 스냅샷의 선택 복원 근거이지 새 후보의 쓰기를 보존하는 무손실 downgrade 증거가 아니다. 새 복원·전체 테스트를 무조건 반복하거나 후보 데이터에 구버전 이미지를 바로 연결하지 않는다. 원본 `fds-demo`와 기존 후보/복귀 사본 15개는 중지·보존했고 변경하지 않았다. 원본 기동/실제 교체는 사용자 선택 전 진행하지 않으며 Kafka metadata 승격·실제 Slack 전송도 하지 않는다. 운영 보관/비용 정책·단계 복습과 14단계 완료 판단은 아직 남아 있다. 이하 기록은 이전 시점의 이력이며 이 실행 지점을 우선한다.

## 최신 실행 지점 — 새 후보 빈도 탐지 통과, 2026-10-20

새 사본 **`/opt/fds-acceptance-qCnwbng3` / `fds-acceptance-qcnwbng3` / loopback19080**에서 끝번호2~6의 1000.00 요청 5개 모두202, source partition0 committed/end16/16·lag0을 확인했다(UTC12:49:56). DB 거래13·잔액978000/22000, 새 거래9~13 이체COMPLETED/FDS 이력부족FAILED다. 거래12/13의 HIGH_FREQUENCY evidence는 PT5M·임계5·관측5/6·MATCHED·WARMING_UP이며 경고총3(기존1+신규2)·알림PENDING이다. Redis started1792500333149 / UTC12:45:33.149가 유지됐고 info는 Consumer RUNNING·집계/복구true·스캔COMPLETED·FDS PENDING0/알림 PENDING3·알림false다.

다음은 끝번호7의 1000000.00 잔액부족 요청을 한 번만 발행해 source commit/end17/17, DLT end1, 실패요청 거래0건·전체13·Alert3·잔액978000/22000 불변과 실패/DLT 감사 두 행을 확인하는 일이다. 아직 발행 결과는 없다. 이후 끝번호8의 정상1000.00 새 요청으로 실제10분 관측 후 FDS 완료를 확인한다(기준UTC12:55:33.149, started 재조회). 다음 성공 거래ID를14로 고정하지 않는다. POST 자동재시도/전체재실행·기본Compose로 앱재생성·원본기동·metadata승격·실제Slack은 하지 않는다. 토큰은 새 사본 파일→메모리→curl stdin 헤더만 사용한다. 아래는 이전 관측 이력이며 이 실행 지점을 우선한다.

## 현재 인수인계 — clean 앱·코드 CI·최신 검사·전달 후보 완료, 2026-10-20

**앱 코드 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` 푸시와 [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)의 build·이미지 build/scan 성공 완료를 확인했다. 해당 git archive 입력 132개로 새 앱을 빌드했으며 local-dirty 재태그가 아니다. 새 전달 묶음·실제 설정 6개 source receipt도 완료했지만 새 이미지 EC2 인수와 14단계 종료는 미완료다.** 앱 입력 archive SHA-256은 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`이며 기존 테스트한 작업 트리와 7개 CRLF만 달랐고 내용 변경은 없다. 로컬 전체 테스트를 재실행하지 않았다. 19일 최종 XML 833개와 최종 전체 명령 종료/시간 증거 부재는 아래 기록대로 유지하며 코드 CI의 실제 성공과 구별한다.

새 앱 태그는 `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`다. 검사 중 DB가 built `2026-10-19T06:39:15Z`로 갱신돼 과거 인프라 보고서와 혼합한 검증이 exit 1로 차단됐고 그 실패 receipt를 보존했다. 이어 같은 archive/config·참조의 인프라 4개도 **실제 재검사**해 5개 모두 같은 새 DB에서 C/H 0/0/exit 0으로 통과했다. `fresh-five-summary.json`은 errors=0/blocked=0/sameDatabaseForAllFive=true다. Grype 0.118.0·정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`·only-fixed=false·high gate·ignored match 0·VEX 없음은 그대로다. M/L/N은 앱 79/25/3, Nginx 3/0/0, PG 4/0/0, Redis 3/2/0, Kafka 79/25/3이다. 19일의 인프라 재사용 기록과 혼동하지 않는다.

새 묶음은 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`(599,356,233 bytes / 571.6 MiB, SHA-256 `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`)다. checksum 22개/총 member 23개와 배포 소스 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`의 실제 tar 설정 6개 일치를 검증했다. receipt SHA-256은 `0c009332d74eff6f8103334cee639b59f20436183d851730ec381d114dbd792f`다. 앱 소스 c382011과 앱 불변 metadata-only 배포 설정 커밋 b9fe7dd를 구분하고 후자의 CI 경로 제외를 코드 CI 실패로 해석하지 않는다. [묶음·출처/보존 안내](CANDIDATE_BUNDLE.md), [검사 식별값·hash](STAGE_14_IMAGE_SCAN.md)를 따른다. 현재 상태는 **`TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`**이며 서명 provenance·원격 배포 인수가 아니다.

현재 증거 루트 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`의 `fresh-five-summary.json`, `clean-app-final-20261020-c382011/reports/`, `infra-final-20261020-c382011/reports/`가 최신 검사 근거다. 기존 증거와 백업은 보존한다. 사용자 ps에서 원본·기존 후보·복귀 사본 총 15개 Exited를 확인했고 컨테이너/데이터는 변경하지 않았다.

새 묶음 다운로드·신뢰 SHA OK·599356233 bytes/mode 600과 실제 **`/opt/fds-candidate-hfWWRgmF/payload-IQLG6eqX`의 checksum 22개 모두 OK / FILES=23**도 확인했다. 예시 문구를 명령으로 입력한 `not found` 오류와 실제 검증 출력을 구분했고 불필요한 재압축 해제는 하지 않았다. URL은 기록하지 않는다.

사용자 SSM 결과로 이미지 5개 모두 native ID·linux/amd64 일치와 앱 revision c382011 대조를 통과해 `CANDIDATE_IMAGES_READY`를 확인했다. 앱/Nginx/PostgreSQL/Kafka는 load, 같은 ID의 Redis는 재사용했다. 정확한 실제 ID는 [진행 기록](PROGRESS.md)에 보존한다. 아직 새 후보 컨테이너를 시작하지 않았다.

후속 `BACKUP_PREFLIGHT_OK`에서 세 프로젝트 전체 중지, 데이터 4개/설정·inventory 2개/격리 override checksum 일치와 보관 경로 권한·Python 3 존재를 확인했다. root 디스크는 19G 여유/34% 사용이다. 이어 새 **`/opt/fds-acceptance-qCnwbng3` / `fds-acceptance-qcnwbng3`**의 데이터 네 사본 복원과 부모 700/root:root·`ISOLATED_COPY_PREPARED`를 확인했다. 공개 Compose/Nginx만 이번 payload로 맞추고 실제 env·비밀과 데이터 UID/권한은 복원 사본을 유지했다. 새 resolved JSON의 이미지/플랫폼·bind/secret·network/포트·pull/restart·처리 7개 false 검사도 사용자 `ISOLATION_CONFIG_OK`로 통과했다. 기대 DB 기준값은 백업의 거래 7건/Alert 1건·잔액 984000/16000이며 실제 기동/조회 결과는 아직 없다. 다음은 새 사본의 저장소 3개만 기동하고 DB/AOF/Kafka finalized feature·Topic/offset을 확인하는 일이다. 앱/Nginx·Consumer/FDS/알림은 켜지 않고 구버전 전용 helper도 호출하지 않는다. 기존 사본/원본을 덮거나 데이터 공유하지 않는다. 격리/복귀 인수·실제 교체 결정·운영 정책·최종 복습은 남는다.

최신 기동 시도는 **새 프로젝트 Kafka exit 1로 실패**했다. network는 생성됐지만 PostgreSQL/Redis는 Waiting 출력뿐이며 Healthy를 아직 확인하지 않았다. readiness/DB·AOF/feature·Topic/offset 기준값은 조회되지 않았고 앱/Nginx도 시작하지 않았다. 사용자는 이번 오류 확인까지만 하고 종료하길 원한다. 다음은 새 Kafka의 제한 로그/종료 상태를 읽고 새 사본 저장소 3개만 정상 stop하는 것이다. 원인은 아직 미확정이며 재빌드·추가 테스트로 확대하거나 데이터/volume을 지우지 않는다. 실제 정지 결과도 아직 대기다.

후속 로그에서 UID/GID 1000:1000이 기존 `/tmp/kraft-combined-logs/meta.properties`를 읽을 때 AccessDeniedException이 발생했다. 이어 `docker stop`의 새 저장소 컨테이너 3개 이름 반환을 확인해 정지 성공 응답을 받았다. `--time` 경고는 `--timeout` 옵션 안내다. 어느 bind 경로 구성요소의 권한 문제인지는 아직 stat 결과가 없다. 사용자 출력에는 조회 명령만 있어 한 줄로 다시 안내한다. 손상/비호환으로 단정하거나 storage format·재귀 chown/chmod를 하지 않는다. 다음은 사본 Kafka 두 bind 디렉터리/meta.properties의 UID/GID/mode를 조회한 뒤 최소 범위 권한 보완 여부를 판단하는 것이다.

최신 stat은 새 사본 `data/kafka`와 `data/kafka-extra-data`가 700/0:0, meta.properties는 644/1000:1000이다. UID 1000이 bind 루트에 접근하지 못하는 원인을 확인했다. 앞선 복원 절차에서 Kafka 디렉터리의 최종 소유권 대조가 빠졌으며 파일/부모 권한 보존을 모두 통과한 것으로 해석하지 않는다. 다음은 정지한 새 사본의 두 디렉터리만 비재귀 chown 1000:1000으로 맞추고 mode 700은 유지하는 것이다. 하위 파일/metadata는 바꾸지 않는다. 실제 수정 출력은 아직 대기이며 재기동·기준값 확인은 다음에 한다. 오늘 종료 범위를 지키고 EC2 Stop은 사용자가 콘솔에서 수행하며 아직 완료로 기록하지 않는다.

사용자가 이후 남은 작업 재개를 요청했다. 앞선 오늘 종료 제한은 이후 진행에 적용하지 않는다. 후속 stat에서 **새 사본의 두 Kafka 디렉터리 모두 700/1000:1000, meta.properties 644/1000:1000 그대로**를 확인했고, 기존 저장소 3개 docker start 뒤 **모두 running/healthy / CANDIDATE_STORES_READY**도 확인했다. 파일 복사/이미지 load·pull/recreate는 반복하지 않았다. 이어 UTC **2026-10-20 12:17:32** 기준값에서 DB 계좌 2개·잔액 984000/16000·거래 7건·Alert 1건·V1~V6 성공, Redis loading0/AOF1/status ok, Kafka finalized metadata3.9-IV0/kraft0/epoch47119·기존 TopicId/3partition·source/DLT 보존 설정 일치를 확인했다. earliest/latest 모두 source9/0/0·DLT0/0/0이며 과거 메시지/committed offset 영구 보존을 뜻하지 않는다. 다음은 같은 새 사본의 최신 앱/Nginx만 처리 비활성으로 기동하고 health·인증 GET 5개를 조회하는 일이다. 실제 앱 기동/조회 결과는 아직 없다. 원본/기존 사본 보호·metadata 승격 금지·실 Slack 비활성을 유지한다.

최신 사용자 결과 `CANDIDATE_WEB_READY`: 새 앱/Nginx 기동과 익명 health·인증 readiness/info·계좌 1/2·백업 거래 7 GET 모두 HTTP200이다. 잔액 984000/16000, 거래7 이체/FDS COMPLETED가 유지됐다. info UTC **2026-10-20T12:23:50.252980032Z**는 Consumer/FDS/복구/알림 비활성, FDS PENDING0/알림 PENDING1이었다.

후속 **`PROCESSING_CONFIG_OK` / `PROCESSING_STATE_COLLECTED`**로 처리 활성화도 확인했다. 앱/Nginx Healthy, readiness UP·info HTTP200, UTC **2026-10-20T12:36:06.413469562Z**의 Consumer RUNNING·FDS 집계/복구 true·recovery NEVER_RUN, 알림/dispatch false·worker DISABLED·destination NOT_CHECKED이며 FDS PENDING0/알림 PENDING1이었다. stdin 마지막 override의 처리3true/수동·알림4false를 사용했고 실제 env/격리 파일은 그대로다. 기존 컨테이너 start는 이 설정을 유지하지만 기본 Compose만으로 앱을 재생성하면 false로 돌아갈 수 있다.

최신 중복 인수는 통과했다. **새 사본 `fds-acceptance-qcnwbng3` / loopback19080**의 requestId `fd500014-0020-4000-8000-000000000001`, 1→2/1000.00 두 POST 모두202이고 source partition0 group committed/end11/11·lag0다. DB거래8 한 건만 증가해 총8·잔액983000/17000·Alert총1이며 거래8은 이체COMPLETED/FDS FAILED·FDS_INSUFFICIENT_HISTORY·시도1·retry없음·alert0이다. Redis started **1792500333149 / UTC2026-10-20T12:45:33.149Z**. info UTC12:45:35에서 복구COMPLETED(lastScanCompletedAt=12:45:31.868453256Z)·FDS PENDING0/알림 PENDING1, Consumer RUNNING·집계/복구true·알림false를 확인했다. 이전 NEVER_RUN은 이 관측으로 갱신하며 실패 거래 복구 완료로 확대하지 않는다. 마지막 수집 표식이 잘렸어도 실제 결과로 판정했다. 다음은 끝번호2~6의 서로 다른1000.00 요청5개로 빈도 경고를 확인하는 일이며 아직 결과는 없다. 기대 총거래13·잔액978000/22000, Alert총수는 첫 이벤트의5분 창 포함 여부에 따라 달라 고정하지 않는다. 이어 started부터 실제10분 뒤 신규 거래로 FDS 완료를 확인한다. POST 자동재시도/전체재실행·실제Slack/원본교체/metadata승격은 하지 않는다.

## 직전 인수인계 — 실제 로컬 실행 2026-10-19

**Boot 4.0.8 / Framework 7.0.9 / Gradle 8.14.6 / Java 21 이관 후 최종 패치 구성의 JUnit XML 90개 클래스·833개 테스트(실패/오류/건너뜀 0)와 후보 5개 high gate 통과를 확인했다. 14단계는 진행 중이다.** [이관 기록](BOOT_4_MIGRATION.md), [현재 진행](PROGRESS.md), [검사 원본·hash](STAGE_14_IMAGE_SCAN.md), [남은 작업](STAGE_14_STATUS.md)을 먼저 읽는다. 최종 전체 명령의 종료 코드·완전한 로그·소요 시간은 보존 증거로 확인하지 못하므로 최종 전체 `BUILD SUCCESSFUL`·분 단위 시간을 확정하지 않는다. 최초 패치 전 7분 45초 build 성공과 구별한다.

첫 Boot 4 앱의 Tomcat 11.0.24 / Jackson 3.1.5는 C/H=3/5로 실패했다. 실패 archive/report를 보존하고 Tomcat 11.0.27 / Jackson 3.1.8 BOM의 같은 계열 패치를 적용해 별도 앱을 빌드·재검사했다. API/Kafka는 Jackson 3, Hibernate JSONB/Flyway 호환은 Jackson 2.21.7 runtime(앱 Bean 없음), LZ4는 1.11.4다. 최종 앱 C/H/M/L/N=0/0/79/25/3, Nginx 0/0/3/0/0, PostgreSQL 0/0/4/0/0, Redis 0/0/3/2/0, Kafka 0/0/79/25/3이며 모두 exit 0이다. Grype 0.118.0 / 동일 실제 DB built `2026-10-18T06:27:17Z` / 기존 정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d` / only-fixed=false / high gate / ignored match 0·VEX 없음을 유지했다. 인프라 4개는 10월 19일 첫 검사의 archive/report hash·config ID·동일 DB를 대조해 재사용했으며 앱 패치 후 두 번째로 검사하지 않았다.

앱은 `boot4-patched-local-dirty-20261019-a94221d0`, Kafka는 `candidate-20261019-lz4-a94221d0`이다. Kafka strict build·오프라인 smoke·30개 artifact inventory도 통과했다. 이전 clean 후보·EC2 load/격리 인수와 다른 새 산출물이며 clean 출처/커밋 연결·새 전달 묶음·새 이미지 EC2 runtime/데이터·복귀 인수는 남는다. 앱/이미지 scan은 모든 취약점 제거·인터넷 공개·단계 완료를 보장하지 않는다.

현재 증거 루트는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`이다. 최종 XML은 `full-test-final-results`, 최종 앱 보고서/합계는 `app-patch-final/reports/app.json` / `app-patch-final/combined-scan-summary.json`, 같은 DB 인프라 보고서는 루트 `reports/`에 있다. Git으로 자동 전달되지 않으며 기존 증거·비밀·백업을 삭제하거나 덮어쓰지 않는다.

사용자는 남은 후속 작업과 커밋/푸시 진행에 동의했다. 아직 완료되지 않은 커밋 SHA·푸시 성공·원격 인수를 기록하지 않는다. 원본/기존 후보/복귀 사본은 마지막 사용자 수동 확인에서 중지·보존됐고 이번 로컬 검증에서 AWS 현재 상태 조회·원격 작업은 하지 않았다. 실제 원본 교체 결정·보관/비용 정책·최종 복습도 남는다.

## 이전 시점 기록

아래 날짜별 “scan/전체 회귀 대기”, “Boot 4 미승인”, “후보 실행 중”은 당시 관측·계획이다. 현재 진행 방향은 위 요약과 아래 최신 다음 작업을 우선한다.

Spring MVC 검토 후속(2026-10-15): [영향 검토서](SPRING_MVC_SECURITY_ASSESSMENT.md)와 [새 테스트](../src/test/java/com/example/realtime/security/MvcSecuritySurfaceTest.java)를 먼저 읽는다. 사용자 승인으로 선별 MVC/기본 오류 자동 설정·실제 Controller/보안·mock 서비스의 단위 테스트 6개를 추가해 통과했다(40초, 본체 4.3초, 실패/오류/건너뜀 0). DB/Docker/서버·전체 build/scan은 하지 않았다. 배포 전체 비영향·예외/VEX·유료 지원·Boot 4 이관·원본 적용은 승인하지 않았으며 원시 scan 실패/14단계 보류는 그대로다. C 여유 0.13GiB가 관측됐지만 원인은 미확인이다. D 빌드 설정과 별개로 큰 작업 전 확인이 필요하며 파일 삭제/Windows 전역 변경은 하지 않는다.

빌드 저장 위치 후속(2026-10-15): Windows Gradle은 `scripts/Invoke-LocalGradle.ps1`에 인자를 전달한다. 현재 캐시/임시 경로는 `D:\Project\realtime-transfer-fds-cache\gradle`·`tmp`이며 실제 Gradle/JVM 경로와 help·성공/실패 후 환경 원복을 확인했다. 실행기 호출에만 적용되고 IDE/직접 Wrapper·다른 터미널/프로젝트는 자동 변경하지 않는다. C 원본 캐시는 삭제하지 않았으며 Docker도 이미 D 저장 설정이다. C 여유만으로 Docker 빌드가 불가능하다고 단정하지 않는다. 경로 확인으로 앱/전체 테스트·이미지 검사·AWS 작업을 재실행하지 않았다. [현재 진행](PROGRESS.md)을 따른다.

최신 보완(2026-10-15): LZ4 1.11.4 앱 dependency management/Kafka resolver·lock/checksum과 빠른 단위 테스트 29개를 완료했다. Nginx/PostgreSQL 새 태그 `candidate-20261015-openssl`는 3.5.9-r0 설치·build/오프라인 확인까지 통과했다. 새 앱/Kafka 이미지·broker strict build/최신 scan은 미실행이다. 배포 manifest/이전 archive는 갱신하지 않았으며 새 태그를 승인 후보로 혼동하지 않는다. C 여유 약 5GiB여서 대용량 검사는 추가하지 않았다. Spring MVC 지원/계열/영향 판정은 사용자 결정이 필요하고 14단계 완료는 보류다. EC2 Stop 완료는 미확인이며 재시작/원본 적용·major 변경·유료 지원·ignore/VEX는 하지 않는다. 아래 819개/scan은 수정 전 결과다. [현재 진행](PROGRESS.md), [이미지 구성/식별값](../deploy/images/README.md)을 먼저 확인한다.

최신 상태(2026-10-15): 후보 대표 기능·별도 복원/구버전 인증 GET/정상 중지와 전체 clean build 819개(오류/실패/건너뜀 0, 7분 15초), PowerShell fixture 22개를 통과했다. 하지만 최신 DB high gate는 앱 2/1·Nginx 0/8·PostgreSQL 0/8·Redis 0/0·Kafka 0/1(C/H)로 4개 실패다. 14단계 완료는 보류하며 다음은 Spring MVC/LZ4/OpenSSL 처리 방향의 사용자 확인이다. major 변경·유료 지원·ignore/VEX·원본 적용은 승인하지 않았다. 원본/후보는 중지, 복원 `/opt/fds-acceptance-HCjEpYoH`도 인증 조회 후 정상 중지됐다. 옛 증거 464개는 `D:\Project\realtime-transfer-fds-evidence\stage14-preclean-20261015-69b16bd6`, 오늘 결과 213개는 `D:\Project\realtime-transfer-fds-evidence\stage14-results-20261015-e2ade5b3`에 SHA 대조해 보존했다. 최종 JSON은 후자의 scan-reports이며 source archive는 전자의 stage14-evidence 아래에 있다. 실행 컨테이너는 최종 조회에서 없고 유효한 전용 Grype cache volume은 남겼다. [검사 근거](STAGE_14_IMAGE_SCAN.md)와 [현재 진행](PROGRESS.md)을 우선하고 원본/후보/복원 경로를 혼동하지 않는다.

기준일: **2026-10-15**. 14단계 진행 중이다. 전일 실제 이체·중복 방지에 이어 오늘 후보 5개 재시작과 DB 잔액 983000.00/17000.00·거래 8건·Alert 1건 보존을 확인했다. readiness UP/info HTTP 200, Consumer RUNNING·FDS 집계/복구 true, 알림/dispatch false다. Redis 계좌 1 키는 만료돼 ZCARD=0·started 없음·PTTL=-2다. 오늘 스캔 NEVER_RUN과 전일 COMPLETED를 구분한다. 다음은 새 requestId 5개로 대표 빈도 경고를 확인하고 실제 10분 관측 뒤 새 거래의 FDS 완료를 검증하는 일이며 아직 새 발행 결과는 없다. 원본 서비스 기동/교체나 metadata 승격은 승인 범위에 추가하지 않는다. 상세 근거는 [진행 상태](PROGRESS.md), 명령은 [격리 실행 안내](DEPLOYMENT_ACCEPTANCE.md), 복귀 조건은 [교체 안내](DEPLOYMENT_REPLACEMENT.md)를 따른다. 후속 변경은 미커밋/미푸시다.

최신 결과가 아래 전일 중단 시점의 “결과 대기” 기록보다 우선한다. requestId `fd500014-0014-4000-8000-000000000001`의 두 POST 모두 202, 거래 8 한 건만 완료됐고 전일 Kafka partition 0 committed/end=11/11·LAG=0을 확인했다. 오늘 원본/후보 중지를 조회한 뒤 기존 후보를 저장소 → 앱 → Nginx 순서로 `docker start`해 `CANDIDATE_RESUMED`를 확인했다(UTC 05:18:02 info). 구버전 기준값 도구의 `stores-up`으로 후보를 재생성하지 않는다. 새 검증 요청은 `fd500014-0015-4000-8000-000000000001`~`000000000005`, source=1/target=2/amount=1000.00으로 고정하며 재시도에도 같은 payload를 유지한다. EC2 Stop 실행 이력은 미확인이다.

오늘 작업 종료(2026-10-14): 사용자 요청으로 이후 검증을 미뤘다. 마지막 확인 상태는 후보 5개 실행·처리 기능 활성이다. 동일 신규 요청 2회 발행 명령은 안내했지만 실행 결과를 받지 않아 멱등성 검증은 대기다. 다음 재개 때 현재 컨테이너/실제 기능 설정과 requestId `fd500014-0014-4000-8000-000000000001`의 처리 결과·잔액부터 확인하고 동일 payload로 이어간다. 사본 stop/EC2 Stop 완료는 아직 확인하지 않았다. 커밋/푸시는 하지 않았으며 종료 정리 중 추가 테스트/발행은 실행하지 않는다.

이전 결과(UTC 2026-10-12 06:55:41): 후보 DB 선택 기준값·토픽 끝 offset 일치와 앱/Nginx Healthy, health/readiness/info HTTP 200을 확인했다. 당시 후보 5개 서비스가 기동됐으며 처리 기능은 모두 비활성이다. 단, `settlement` 조회가 `GroupIdNotFoundException`으로 실패했다. 기본 7일 offset 보존 기간 만료 가능성은 있으나 원인은 미확정이다. earliest 정책에 따른 과거 메시지 재소비 가능성을 확인하기 전 Consumer 활성화/offset reset을 하지 않는다. `CANDIDATE_WEB_READY`는 그룹 보존 통과를 뜻하지 않는다.

10월 12일 사용자 요청으로 위 확인 지점에서 작업을 마쳤고 10월 14일 재개했다. 원본/후보 5개씩 중지된 것을 확인한 뒤 후보 Kafka만 다시 기동했다. 사용자 출력에서 `KAFKA_READY`와 `settlement` 그룹 부재를 재확인했다. 원본과 나머지 후보 서비스는 추가 기동하지 않았다. EC2 Stop 실행 이력은 미확인이다. 후보 Kafka 로그에서 실제 offset 보존 10080분/정리 주기 600000ms를 확인했지만 그룹 만료/삭제를 직접 보여주는 로그는 없다. 다음은 `__consumer_offsets`의 settlement 내부 기록을 읽어 commit·삭제 표식과 시각을 비교하는 일이다. 이 조회 결과는 아직 받지 않았으며 원인은 미확정이다. 후속 파일/기록은 미커밋/미푸시이므로 다른 PC에 자동 반영되지 않는다. 앱 테스트/전체 회귀는 재실행하지 않았다.

### 2026-10-14 당시 상세 기록

최신 활성화 결과(UTC 2026-10-14 06:47:29, 위 활성화 대기 기록보다 우선): 후보 앱/Nginx까지 Healthy, Consumer RUNNING·FDS 집계/복구 true, readiness/info HTTP 200이다. 알림은 비활성이고 FDS 복구 스캔은 당시 NEVER_RUN이다. 현재 후보 5개가 실행 중이다. 다음은 새 requestId `fd500014-0014-4000-8000-000000000001`로 1→2 계좌에 1000.00을 같은 payload로 두 번 보내 잔액 983000.00/17000.00·총 거래 8건을 검증한다. 아직 신규 요청 결과는 없다. 초기 이력 부족에 따른 FDS FAILED와 이체 실패를 구분한다. 다음 운영 info에서 실제 복구 스캔 완료도 확인한다.

가장 최근 사용자 결과: 후보 PostgreSQL/Redis도 Healthy이며 저장소 3개가 실행 중이다. DB 기준값(984000.00/16000.00·거래 7건·Alert 1건)이 일치한다. source partition 0의 earliest/latest가 모두 9, 나머지 source/DLT는 모두 0이므로 현재 과거 업무 메시지는 없다. 다음은 stdin 마지막 override로 사본 앱의 Consumer/FDS/복구를 활성화한 뒤 새 합성 요청의 중복 처리를 검증한다. 아직 앱 활성화 결과는 받지 않았다. 알림/수동 기능은 비활성이다. 기본 파일만으로 앱을 다시 생성하면 처리 false로 되돌아갈 수 있다.

최신 확인(2026-10-14, 위 미확정 기록보다 우선): 내부 offset 로그의 빈 그룹 timestamp는 UTC 10월 4일 17:36:17.330, offset·그룹 삭제 표식은 10월 12일 06:41:07.638이다. 실제 7일 보존 기간을 넘었고 후보 broker 시작 06:45:09.458보다 삭제가 먼저였다. 실행 이력과 함께 보존 기간 만료에 따른 삭제로 판단한다. 후보 전환에서 offset이 유실됐다는 근거로 삼지 않으며 만료된 그룹 offset 보존 성공으로 표시하지 않는다. 현재 후보 Kafka만 실행 중이다. 다음은 후보 PostgreSQL/Redis 기동 및 DB 선택 기준값·현재 Topic earliest/latest 확인 후 사본 Consumer/FDS/복구 활성화와 재소비 멱등성/새 합성 이체 검증이다. 이 후속 실행은 아직 대기이며 원본 서비스 기동·offset reset·metadata 승격은 하지 않는다.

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

- 프로젝트는 Java 21 / Spring Boot 4.0.8 기반의 Kafka 비동기 이체·PostgreSQL 정산·Redis 규칙 기반 FDS 데모다.
- 1~13단계는 완료했다. 13단계의 819개는 Boot 3 과거 결과이며 현재 Boot 4 최종 XML은 833개다. 14단계는 진행 중이다.
- 현재 앱 소스는 원격 푸시·CI 성공 코드 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`다. 해당 git archive clean 입력으로 새 앱을 빌드했다. 과거 `5851f2b`나 19일 local-dirty 태그와 구분한다.
- 현재 배포 설정/source receipt는 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`와 묶음 실제 설정 6개 일치다. 과거 `758726d`/receipt와 `d105433`은 이전 묶음 근거로 보존한다.
- 이번 인수인계 문서를 포함한 변경은 커밋·푸시 후 다른 PC에서 사용한다. Git이 `.env`, `deploy/deployment.env`, `deploy/secrets/`, `deploy/credentials/`, `build/`를 전달하지 않는다는 점을 유의한다.

## EC2의 마지막 사용자 확인 상태 — 원본은 보호 대상

- 서울 리전의 단일 Ubuntu 24.04 amd64 EC2를 SSM으로만 관리한다. 배포 루트는 `/opt/realtime-transfer-fds`, Compose 프로젝트는 `fds-demo`다.
- 원본 5개 컨테이너(app, nginx, postgres, redis, kafka)는 마지막 확인 시 모두 **중지 상태**다. PostgreSQL/Redis/Nginx는 exit 0, app/Kafka는 정상 종료에 해당하는 exit 143 기록이며 OOM은 확인되지 않았다.
- 이전 후보 `fds-acceptance-kk6pl8oa`와 별도 복귀 `fds-acceptance-hcjepyoh`도 마지막 컨테이너 확인에서 중지됐다. 20일 사용자는 EC2 ON/SSM 가능을 확인했지만 현재 컨테이너 ps는 대기다. 과거 날짜별 실행/중지 문장을 현재 상태로 단정하지 않는다.
- 원본 데이터·설정·이미지는 검증 사본과 공유하지 않는다. 원본 서비스를 시작하거나 원본 volume/설정에 후보 이미지를 연결하는 것은 이번 인수인계의 승인 범위가 아니다.
- 외부 공개 포트는 없고, 필요할 때만 PC의 SSM 포트 포워딩으로 EC2 loopback Nginx에 접속한다. 공개 HTTPS 배포나 도메인 연결은 완료되지 않았다.

## 보존한 증거와 사본

원본을 멈춘 같은 시점에 다음을 사용자 SSM/CloudShell 작업으로 생성·확인했다.

| 대상 | 위치/결과 | 의미와 한계 |
| --- | --- | --- |
| PostgreSQL·Redis·Kafka 데이터 | EC2 root 전용 volume archive 4개 및 비공개 S3 복사본 | archive·재다운로드 checksum 및 이전 이미지의 격리 사본/별도 구버전 복귀 조회 확인. 새 이미지 인수·독립 호스트 복구는 아님 |
| 기존 설정·비밀·토큰 파일 사본 | EC2 `/var/backups/fds-rollback-IkCTX2h5`의 root 전용 archive | 호스트 내부 보관일 뿐, 호스트 소실에 대비한 외부 비밀 보관은 아님 |
| 구버전 이미지 5개 | 같은 경로의 `old-images.tar` | 저장/checksum과 이미 등록된 구버전으로 별도 복귀 사본 기동·인증 조회·정상 중지 확인. archive 재load는 별도 미검증 |
| 이전 후보 이미지 5개 | EC2 `/opt/fds-candidate-6tocAQfy` 아래 추출 자료와 Docker load | checksum/native ID·이전 후보의 대표 이체/FDS/중복·DLT/ACK 확인. 새 Boot 4/OpenSSL/LZ4 후보는 아직 전달/실행하지 않음 |
| 이전 격리 사본 | EC2 `/opt/fds-acceptance-kk6PL8oa` | 구버전 기준값과 이전 후보 실행 인수 후 중지·보존. 원본 데이터와 비공유 |
| 별도 구버전 복귀 사본 | EC2 `/opt/fds-acceptance-HCjEpYoH` | 교체 전 archive를 새 경로에 복원, 구버전 저장소/인증 GET 및 정상 중지 확인 |
| 현재 로컬 검증 증거 | PC `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0` | Boot 4 최종 XML·최초 실패 앱/패치 앱·새 Kafka 입력/archive·raw/combined scan 보고서; Git 제외 |

격리 사본은 별도 프로젝트·loopback `19080`·사본 bind/secret·`pull_policy: never`·`restart: "no"` 경계를 사용했다. 재사용 가능한 [격리 override](../compose.deploy.acceptance.yml)와 [기준값 도구](../scripts/Run-DeploymentAcceptance.sh)는 전달/config와 이전 인수에 사용했다. 새 후보로 재개할 때 경로/식별값·원본 비공유를 다시 확인하며 구버전 `stores-up`으로 기존 후보를 재생성하지 않는다.

## 이미 확인한 운영 시나리오

- 원본 구성에서 Flyway V1~V6, Topic 2개 각각 3 partitions, 인증/인가, health/readiness, 정상 이체·동일 요청 재처리, FDS 이력 부족/빈도 Alert, FDS 완료, 정상 재기동 후 데이터 보존을 확인했다.
- 기준 데이터의 마지막 주요 값은 계좌 1/2 잔액 984,000.00 / 16,000.00, 완료 이체 7건, `HIGH_FREQUENCY` Alert 1건(PENDING)이었다. 이는 사본 복원 후 비교할 기준이며 새로운 운영 데이터가 아니다.
- Redis는 `fds:{1}:transfers`의 ZCARD 7과 시작 시각 metadata를, Kafka는 `transfer-command` 끝 offset 9/0/0 및 DLT 0/0/0을 마지막 기준으로 기록했다. **끝 offset과 consumer group committed offset은 서로 다르므로 같은 의미로 취급하지 않는다.**
- 10월 15일 이전 후보의 대표 이체/FDS·중복·업무 실패/DLT/ACK와 별도 구버전 복귀 사본의 인증 조회/정상 중지도 확인했다. 새 Boot 4/OpenSSL/LZ4 이미지의 runtime 인수로 재사용하지 않는다.
- 현재 로컬 후보 5개 high gate는 모두 Critical/High 0/0이지만 Medium 이하·자체 패키지 식별 한계·유지보수/라이선스 인수는 남는다. 인터넷 공개 또는 보안 완결 승인이 아니다.

## 다음 작업 — 15단계 포트폴리오 전달 자료, 미착수

14단계의 로컬 XML/코드 CI·동일 DB 이미지 scan·clean 소스/receipt·최종 후보 격리 인수·원본 교체/최소 인수·운영/복습 연결은 완료했다. 원본 실험을 더 반복할 단계가 아니다. 다음 요청에서 README 첫 화면·구조도·대표 문제/대안/선택/검증/한계와 기존 데모 재현 자료를 정리한다. 새 기능·대형 프런트엔드나 AWS 자동화를 미리 구현하지 않는다.

1. 앱 코드 c382011과 배포 설정 b9fe7dd·source receipt, 원본/격리/복귀의 서로 다른 데이터 경계를 근거로 사용한다. generated manifest/scan/receipt를 배포 완료에 맞춰 소급 수정하지 않는다.
2. 실제 기능·성능·장애 증거와 검증하지 않은 범위를 짧게 전달한다. 과거 819개/7분 45초를 최종 833개 전체 명령의 exit·시간으로 옮기지 않는다.
3. 검증 증거와 실제 비밀은 분리한다. 로컬 증거/새 작업 캐시·임시 파일은 D 드라이브를 사용하고 백업/격리 사본/구이미지를 임의 정리하지 않는다.
4. 이후 실제 기동·추가 쓰기·새 백업·공개 범위 확대가 필요하면 현재 상태와 운영 기준을 먼저 확인한다. 단계 종료 문서만으로 원격 기동·삭제·새 유료 자원·라이선스 선택을 승인하지 않는다.

현재 문서 변경은 미커밋이며 이번에는 fetch/커밋/푸시하지 않았다. 사용자 요청 시 Git 상태부터 확인한다. 실제 명령·결과·실패 원인은 [진행 기록](PROGRESS.md)에 남기고 안내만 한 명령을 수행 결과로 기록하지 않는다.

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
현재 Boot 4 최종 패치 XML 833개와 로컬 후보 5개 high gate를 확보했지만 14단계는 진행 중이야.
최종 전체 build 종료 코드/완전한 로그/시간은 미확인이며 패치 전 7분 45초를 재사용하지 마.
코드 c382011 푸시·CI 성공, 정확한 git archive clean 앱과 새 묶음/설정6개 source receipt를 확인하고,
현재 원격 컨테이너 상태 확인 → 새 묶음 전달/이미지의 격리 runtime·기존 데이터/복귀 인수 → 운영 정책·종료 복습
순서로 진행해. 이전 후보 인수를 새 Boot 4/OpenSSL/LZ4 후보의 결과로 사용하지 마.
EC2 원본 fds-demo 서비스/데이터와 기존 사본·백업은 보호하고,
토큰·비밀번호·presigned URL·AWS 자격 증명은 절대 출력하거나 커밋하지 마.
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
