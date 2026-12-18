# 14단계 상세 진행 정리와 남은 작업

> **2026-12-18 AWS 계정 정지:** 사용자 보고로 AWS 계정이 정지돼 이 문서의 EC2·SSM·S3 절차를 지금은 실행할 수 없다. 아래 내용은 정지 전 기록이다. 정지 사유와 인스턴스·볼륨·S3 객체가 남아 있는지는 확인하지 않았다. 지금 확인할 수 있는 데모는 [로컬 실행](LOCAL_DEMO_TEST_GUIDE.md)뿐이다.

## 최종 상태 — 합의한 개인 비공개 데모 범위 완료, 2026-10-21

원본 새 이미지 적용·선택 기준값·정상/중복 최소 인수와 같은 최종 후보의 격리 FDS/DLT/정상 재기동 근거를 연결하고, [수동 운영·보관 기준](STAGE_14_OPERATIONS.md)과 [면접 복습](STAGE_14_REVIEW.md)을 작성했다. 14단계는 이 접근 제한 학습 범위에서 마무리했고 다음은 15단계 전달 자료 정리(미착수)다. 로컬 XML 833개·정확한 코드 CI·20일 동일 DB high gate는 기존 검증이며 이번 문서 작업에서 반복하지 않았다.

현재 원본 8거래와 검증 백업 7거래를 구분한다. 보존 자료는 유지하며 숫자 보관 일수·자동 백업/삭제·S3 lifecycle·예산 알림을 새로 선택/설정하지 않았다. 독립 재해 복구·PITR/HA·무손실 downgrade·공개 HTTPS·전체 구성 법률 검토/공개 재배포 승인은 제외한다. 서버/원본 5개는 마지막 관측에서 실행 중이다. 추가 EC2 작업·앱 테스트/build/scan·커밋/푸시를 하지 않았다. 아래 날짜별 대기는 과거 이력이고, 현재 상태표와 9절은 이 종료 범위에 맞춰 갱신했다.

## 종료 전 관측 이력

## 원본 교체·정상/중복 최소 인수 완료 — 2026-10-21

UTC 06:18:45 새 UUID/동일 1,000원 두 POST 모두 202, 신규 거래 1건(실제 8/총 8/UUID 1)·잔액 983000/17000의 한 번 변경, source 11/DLT 0·group 11/11·lag 0을 확인했다. 계좌 2/Alert 총 1·신규 0/FDS 작업 0이다. 거래 8 이체는 COMPLETED, FDS는 초기 이력 부족 FAILED·시도 1·retry 없음이며 FDS 완료로 표시하지 않는다. Consumer RUNNING·집계/복구 true·복구 스캔 COMPLETED(last 06:18:37.077009317Z)·FDS PENDING 0/알림 PENDING 1·알림 false다. 빈 스캔 완료를 새 장애 복구 실험으로 확대하지 않는다.

원본 교체/선택 데이터·metadata/처리 활성화/정상·중복 최소 인수는 완료했다. 동일 최종 후보의 격리 FDS 완료·빈도/DLT/재시작과 기존 833개/CI/scan 근거를 재사용해 추가 EC2 POST/10분 warmup/전체 검증을 반복하지 않는다. 남은 것은 운영/보관·고지 범위·면접 복습/인계 문서다. 현재 원본 8거래와 교체 직전 77M/기존 외부 백업 7거래를 구분하며 새 백업·삭제·예산 알림/lifecycle·14단계 전체 완료·커밋/푸시를 수행한 것으로 기록하지 않는다. 서버/원본 5개는 마지막 관측에서 실행 중이다. 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/프로젝트 `fds-demo`다. 아래 기동/활성화/발행 대기는 이전 이력이다.

## 원본 새 이미지 적용·비활성 웹 준비 완료 — 2026-10-21

후속 처리 활성화(UTC06:05:38)도 앱만 재생성해 확인했다. readiness/info200/UP·Consumer RUNNING·FDS집계/자동복구true·알림/dispatchfalse, FDS PENDING0/알림 PENDING1이다. 복구 NEVER_RUN은 아직 첫스캔 미실행이다. 다음은 새로운 동일1000원2POST의 단일거래/잔액1회변경 최소 인수이며 아직 발행 결과는 없다. 발행 전 현재 DB/Kafka/실제 설정을 확인하고 POST자동재시도·전체/10분warmup 반복은 하지 않는다. 저장소/Nginx/metadata·알림false를 유지하며 운영정책/복습/14단계종료가 남는다. 아래 활성화대기는 이전 이력이다.

후속 선택 조회 UTC05:51:53: 원본 계좌2·잔액984000/16000·거래7·Alert1·V1~V6/거래7 이체/FDS COMPLETED가 과거원본 기록과 일치했다. Redis AOF정상·Kafka finalizedmetadata3.9-IV0/kraft0/기존TopicId·3partition 및 earliest/latest source9/DLT0, 다른3개사본중지도 확인했다. 다음은 Consumer/FDS집계/자동복구3개만true로 앱 단독 재생성하고 알림/수동4개false를 유지하는 일이다. 아직 활성화/새POST결과는 없으며 저장소/Nginx·metadata는 건드리지 않는다. 이후 정상/중복 최소인수·운영정책/복습/단계종료가 남는다. sourceend9는 현재보관메시지9개를 뜻하지 않고 교체직전SQL전수비교로 확대하지 않는다. 아래 선택 조회 대기는 이전 이력이다.

원본 연결 확인·현재6volume/설정77M snapshot(`/var/backups/fds-preupgrade-uDX706BL`,11checksum OK)·`/opt/fds-promote-kgeh6psb` staging 검사를 거쳐 원본 `fds-demo`5개를 승인 새 이미지로 재생성/기동했다. 사용자 결과 UTC05:46:58의 health·인증 readiness/info 모두200·UP, Consumer/FDS/복구/알림 비활성, FDS PENDING0/알림 PENDING1이다. app은 Docker healthcheck가 없어 실제HTTP로 판정했고 host공개는127.0.0.1:8080뿐이다. 기존volume/설정과백업은 보존했으며 사본14거래를 가져오거나 metadata를 승격하지 않았다.

다음은 원본 선택 DB/Redis/Kafka 기동 후 관측과 처리 활성화/최소 인수다. 교체 직전 SQL을 직접 수집하지 않았으므로 과거 원본7거래 기록과의 대조를 교체 직전 전수 일치 증거로 확대하지 않는다. 새 POST·처리 활성화는 아직이며 운영정책/고지·면접복습과14단계 종료도 남는다. 운영 기준 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`과 `-p fds-demo`다. 아래 조회/기동 미완료 문구는 이전 시점 이력이다.

## 원본 새 버전 적용 승인 — 2026-10-21

사용자가 원본 `fds-demo` 적용을 명시적으로 승인했다. 다음은 원본의 실제 이미지/mount/설정 metadata 조회, 현재 원본의 일관된 백업 확보, 검증한 공개 구성과 고정 앱/인프라 식별을 연결한 처리 비활성 기동 및 최소 인수다. 아직 원본 조회 결과나 실제 설정/이미지 교체·기동 결과는 없다. 기존 데이터와백업을 보존하고 검증 사본의14거래를 원본으로 복사하지 않는다. metadata승격·volume삭제/재format·실제Slack·외부공개 확대는 포함하지 않는다. 운영정책/복습과14단계완료 판단은 남는다. 아래 승인 대기는 이전 시점의 기록이다.

## 복귀 파일 확인 완료·실제 적용 선택 대기 — 2026-10-21

원본/기존 두 사본/새 후보20개 모두 Exited와 교체 전 데이터4개·설정/이미지목록/구버전이미지 총7개 모두 보관 checksum OK·600/root:root를 확인했다. 보관 디렉터리2개도 realpath/비링크/700/root 검사를 통과했다. 오늘 기동·새POST·추출/재load/새복원·전체테스트/scan·원본교체는 하지 않았다. 기존7거래 스냅샷의 선택 복원 근거 재사용과 새 후보14거래 쓰기의 무손실 downgrade는 다르다. 다음은 **원본에 새 버전을 적용할지 사용자 선택**, 유지보수/고지·운영정책·단계복습이다. 교체 승인과14단계완료는 아직 아니다. 아래 대기 문구는 각 이전 시점의 이력이다.

## 최신 재시작·선택 데이터 보존 인수 완료 — 2026-10-20

UTC13:14:31 사용자 재개 결과로 익명health·인증readiness/info 모두200·UP, DB거래14/Alert3/잔액977000·23000 및 거래14 이체/FDS COMPLETED 유지, Redis 중지전후 count7/started1792500333149 동일을 확인했다. Kafka source18/0/0·DLT1/0/0·group18/18 lag0, finalized metadata3.9-IV0/kraft0(epoch54057), 실제Consumer RUNNING·집계/복구true·복구스캔COMPLETED·FDS PENDING0/알림 PENDING3·알림false다. app은 Docker healthcheck가 없어 running과HTTP로 판정했고 전체재시작을 반복하지 않았다.

새 후보의 대표 기능·정상 컨테이너 재시작 인수는 선택 범위에서 완료다. 복귀 근거 재사용 범위 확인·실제원본교체 여부 결정·유지보수/고지·운영정책/단계복습이 남고, 14단계 완료/원본교체/호스트장애내성/무중단을 선언하지 않는다. 이전 로컬833개/CI/이미지검사를 문서 갱신 때문에 반복하지 않는다.

### 이전 재시작 대기 안내 오류 — 수정 후 위 결과로 확인

중지 전 Redis7/started1792500333149와 새 후보5개 stop·저장소3개 재시작 Healthy를 확인했다. 앱 시작 뒤 `HEALTH_TIMEOUT ... running NONE`에서 안내가 종료돼 Nginx 시작과 이후 비교는 아직이다. app에는 Docker healthcheck가 없으므로 이 timeout은 대기 조건 오류이며 앱 실제 준비/장애는 HTTP 확인 전 미확정이다. 전체 재시작을 반복하지 않고 앱 running 확인→새 Nginx만 시작→health/readiness/info와 DB·Redis 전후·Kafka 비교를 이어간다. 코드/healthcheck 추가·재빌드·새 POST는 하지 않는다. 원본교체·14단계완료도 아니다. 아래 성공은 각 이전 관측 시점의 기록이다.

## 최신 대표 기능 인수 완료 — 2026-10-20

UTC13:00:21 사용자 출력으로 끝번호8의 새 정상 요청202/조회200, 실제 거래14 이체/FDS COMPLETED·실패코드null·시도1·신규경고0을 확인했다. SQL 거래총14·경고총3·잔액977000/23000, group18/18·lag0, info Consumer RUNNING·FDS 집계/복구true·복구스캔COMPLETED·FDS backlog0/알림backlog3·알림false다. 동일 started와 실제610초 경과 검사를 통과했으며 과거FAILED 거래 재평가나 전체안전성 보장은 아니다. 다음은 새 후보5개 정상 stop/start와 DB·Redis 전후·Kafka/설정 보존 확인이다. 아직 재시작 결과는 없고 원본교체/복귀판단·운영정책/복습·14단계종료는 남는다. 기존 로컬833개/CI/이미지검사를 이유 없이 재실행하지 않는다.

## 직전 DLT 인수 완료 — 2026-10-20

UTC12:54:39 결과로 끝번호7의 단일 잔액부족 요청202/조회200·MESSAGE/INSUFFICIENT_BALANCE, 실패요청 거래0·전체13·Alert3·잔액978000/22000 불변을 확인했다. 동일 source offset16의 실패/발행 감사 두 행·시도1, source17/DLT1·group17/17 lag0·Redis started 유지도 일치했다. 다음은 실제10분 관측 뒤 정상 새 요청(끝번호8·1000.00·started+610초 이후)의 FDS 완료, 남은 재시작/복귀·실제 교체 판단·운영 정책/단계 복습이다. 아직 후속 요청 결과는 없다. 원본/metadata/실제Slack은 변경하지 않으며 14단계 완료도 아니다. 이하 기록은 이전 관측 이력이다.

## 최신 원격 인수 — 대표 빈도 탐지 통과, 2026-10-20

UTC12:49:56 사용자 결과로 새 후보의 요청 끝번호2~6 모두202·source committed/end16/16·lag0, 거래13건·잔액978000/22000을 확인했다. 거래12/13에 HIGH_FREQUENCY가 관측5/6·임계5·PT5M·WARMING_UP으로 각각 저장돼 Alert총3건이며 알림은 비활성/PENDING이다. 전체 FDS의 이력부족FAILED와 이체COMPLETED를 구분한다. Redis started1792500333149 / UTC12:45:33.149 유지, 복구스캔COMPLETED·FDS backlog0/알림backlog3도 확인했다.

다음은 잔액부족/DLT 인수(끝번호7·1000000.00·한 번만 발행), 실제10분 관측 뒤 새 정상 거래의 FDS 완료(끝번호8), 남은 재시작/복귀·실제 교체 판단·운영 정책/최종 복습이다. 아직 이 후속 결과는 없다. 기존 원본과 과거 사본은 보호하며 실제Slack/metadata승격/14단계종료로 확대하지 않는다. 아래는 각 이전 시점의 이력이며 이 결과가 우선한다.

## 현재 상태 — clean 출처·CI·최신 검사·로컬 전달 후보 완료, 2026-10-20

**새 앱은 코드 커밋 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`의 정확한 git archive 입력으로 다시 빌드했고, 코드 푸시와 [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)의 build·이미지 build/scan 성공을 확인했다. 새 전달 후보/설정 6개 source receipt도 완료했다. EC2 새 이미지 인수와 14단계 종료는 아직 아니다.** local-dirty 재태그가 아니며 공개 앱 입력 132개/SHA-256 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`를 사용했다. 기존 테스트 입력과 7개 CRLF만 달랐고 내용 변경은 없다. 로컬 전체 테스트는 재실행하지 않았으며 19일 최종 XML 833개와 그 전체 명령 종료 증거 부재를 구분한다.

20일 clean 앱 검사 때 DB가 built `2026-10-19T06:39:15Z`로 갱신돼 기존 인프라 보고서와의 혼합 검증이 정상적으로 exit 1로 차단됐다. 해당 receipt를 보존하고 인프라 4개도 같은 archive/config로 **실제 재검사**해 5개 모두 같은 새 DB에서 C/H=0/0·exit 0을 확인했다. `fresh-five-summary.json`은 errors=0/blocked=0/sameDatabaseForAllFive=true다. Grype 0.118.0·정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`·only-fixed=false·high gate·ignored match 0·VEX 없음은 유지했다. M/L/N은 앱 79/25/3, Nginx 3/0/0, PG 4/0/0, Redis 3/2/0, Kafka 79/25/3이다. 아래 19일의 보고서 재사용과 이번 20일 새 DB 재검사는 다른 회차다.

현재 앱은 `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`다. 새 묶음은 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`(599,356,233 bytes, SHA-256 `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`)이며 내부 checksum 22개/총 23개 member를 확인했다. 배포 설정 소스 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`와 tar의 실제 설정 6개 source receipt 일치도 확인했다. 앱 코드 CI와 앱 불변 metadata-only 커밋의 CI 경로 제외를 구분한다. [정확한 식별값·원시 보고서 hash](STAGE_14_IMAGE_SCAN.md), [묶음/출처](CANDIDATE_BUNDLE.md)를 따른다. 상태는 **`TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`**다.

남은 것은 새 후보 EC2 격리 runtime/기존 데이터·복귀 인수, 실제 교체 결정·운영 보관/비용 정책·단계 복습이다. 사용자 ps에서 원본·기존 후보·복귀 사본 총 15개 Exited를 확인했고 컨테이너/데이터는 변경하지 않았다. 새 묶음은 `/opt/fds-candidate-hfWWRgmF`에 신뢰 SHA OK·599356233 bytes/mode 600으로 다운로드됐으며, 실제 payload **`payload-IQLG6eqX` 내부 checksum 22개 모두 OK / FILES=23**도 확인했다.

후속 사용자 SSM 출력으로 **5개 이미지 native ID·linux/amd64와 앱 revision c382011 대조 성공 / `CANDIDATE_IMAGES_READY`**를 확인했다. 4개 이미지는 load했고 같은 ID의 Redis는 재사용했다. 실제 native ID는 [진행 기록](PROGRESS.md)에 남긴다. 이어 `BACKUP_PREFLIGHT_OK`로 세 기존 프로젝트 중지, 데이터 4개/설정·inventory 2개/격리 override checksum 일치·보관 경로/권한 검사를 확인했다. root 디스크는 19G 여유/34% 사용이다.

새 **`/opt/fds-acceptance-qCnwbng3` / `fds-acceptance-qcnwbng3`**에 네 데이터 사본과 설정을 준비한 `ISOLATED_COPY_PREPARED`, 부모 700/root:root도 확인했다. 실제 env·비밀/저장소 권한을 보존하고 이 사본의 공개 Compose/Nginx는 이번 payload로 맞췄다. 기존 후보/복귀 사본이나 원본을 덮지 않았다. 이어 사용자 **`ISOLATION_CONFIG_OK`**로 새 resolved config의 이미지/플랫폼·사본 전용 bind/secret·network/포트·pull/restart·처리 7개 false까지 확인했다. 기대 DB 기준값은 백업의 거래 7건/Alert 1건·잔액 984000/16000이며 실제 조회는 아직이다. 다음은 저장소 3개만 기동하고 DB/Redis AOF/Kafka finalized feature·Topic/offset을 확인하는 일이다. 앱/Nginx는 아직 기동하지 않았고 서비스 호환성 통과도 아니다. 구버전 전용 helper는 새 후보에 사용하지 않고 URL/자격 증명도 기록하지 않는다.

최신 사용자 기동 시도에서 **Kafka exit 1로 `up --wait`가 실패**했다. 새 network 생성과 PostgreSQL/Redis Waiting만 관측됐고 Healthy·저장소 기준값은 미확인이다. 앱/Nginx·처리 기능은 기동하지 않았다. 사용자의 오늘 종료 범위에 맞춰 다음은 새 Kafka의 제한 로그/종료 상태 확인과 새 사본 저장소 3개만 정상 정지하는 것이다. 원인과 실제 정지 결과는 아직 대기이며 데이터 삭제/원본 교체·추가 장시간 검증은 하지 않는다.

후속 로그에서 Kafka UID/GID 1000:1000의 기존 meta.properties 읽기가 AccessDeniedException으로 실패했음을 확인했다. 이어 새 사본 저장소 3개 `docker stop` 성공 응답을 확인했다. `--time` 경고는 `--timeout` 옵션 안내다. 경로별 소유권/권한은 실제 stat 행을 아직 받지 못해 미확인이다. 다음은 정지한 사본 Kafka bind 디렉터리/metadata 파일의 선택 stat 조회이며 재format·데이터 삭제·재귀 권한 변경은 하지 않는다.

최신 stat에서 새 사본의 두 Kafka bind 루트가 700/root:root, metadata 파일은 644/1000:1000임을 확인했다. UID 1000의 디렉터리 접근 거부가 원인이며 복원 절차의 최종 소유권 대조가 누락됐다. 다음은 정지한 새 사본의 두 디렉터리만 비재귀 chown 1000:1000으로 보완하고 mode 700/하위 파일은 유지하는 일이다. 실제 수정 결과와 재기동/기준값 확인은 아직 없으며 오늘은 수정 확인까지만 한다. 원본/기존 사본/백업은 보존한다.

이후 사용자가 남은 작업 재개를 요청해 앞선 오늘 종료 제한은 해제됐다. 후속 stat으로 **두 Kafka 디렉터리 700/1000:1000과 metadata 644/1000:1000 유지**를 확인했고, 기존 컨테이너 3개 재시작 뒤 **모두 running/healthy / CANDIDATE_STORES_READY**도 확인했다. 이어 UTC **2026-10-20 12:17:32** 조회에서 DB 계좌 2개·잔액 984000/16000·거래 7건·Alert 1건·V1~V6 성공, Redis loading0/AOF1/write·rewrite ok와 Kafka finalized metadata3.9-IV0/kraft0/epoch47119·기존 TopicId/설정 일치를 확인했다. earliest/latest 모두 source9/0/0·DLT0/0/0이며 메시지/그룹 offset 영구 보존은 아니다. 저장소 기동/선택 데이터 호환성을 확인했지만 앱 인수는 아직이다. 다음은 최신 앱/Nginx만 처리 비활성으로 기동하고 health/인증 GET을 확인하는 일이다. 원본/기존 사본 보호와 metadata 승격 금지·실 Slack 비활성은 유지한다.

최신 웹 인수: 앱/Nginx 기동과 익명 health·인증 readiness/info·계좌/백업 거래 GET 모두 HTTP200, 잔액 984000/16000·거래7 이체/FDS COMPLETED 유지를 확인했다. info UTC **2026-10-20T12:23:50.252980032Z**에서 처리/알림은 비활성이고 FDS PENDING0/알림 PENDING1이었다.

후속 처리 활성화도 사용자 **`PROCESSING_CONFIG_OK` / `PROCESSING_STATE_COLLECTED`**로 확인했다. 앱/Nginx Healthy, readiness UP·info HTTP200이며 UTC **2026-10-20T12:36:06.413469562Z**의 Consumer RUNNING·FDS 집계/복구 true·recovery NEVER_RUN, 알림/dispatch false·worker DISABLED·destination NOT_CHECKED였다. 새 사본에만 stdin override로 처리3true/수동·알림4false를 선택했고 기본 파일/원본/저장소는 변경하지 않았다.

최신 대표 멱등성 인수도 통과했다. requestId `fd500014-0020-4000-8000-000000000001`의 동일1000.00 두 POST 모두202, group partition0 committed/end11/11·lag0이고 DB는 거래8 한 건 증가·총8·잔액983000/17000·Alert총1이다. 거래8은 이체COMPLETED/FDS FAILED·FDS_INSUFFICIENT_HISTORY(시도1/retry없음/alert0)로 초기 관측 이력 부족과 일치한다. Redis started는1792500333149 / UTC2026-10-20T12:45:33.149Z, info12:45:35에서 복구 스캔COMPLETED(lastScanCompletedAt12:45:31.868453256Z)와 FDS PENDING0/알림 PENDING1을 확인했다. 이력 부족 실패 거래의 복구나 전체 exactly-once 보장은 아니다. 다음은 끝번호2~6의 새1000.00 요청5개로 빈도 경고를 확인하고 실제10분 관측 뒤 새 거래의 FDS 완료를 검증하는 일이다. 아직 이 후속 결과/실제Slack/metadata승격/14단계완료는 아니다.

## 직전 로컬 결과 — 실제 실행 2026-10-19

**Boot 4.0.8 / Framework 7.0.9 / Gradle 8.14.6 / Java 21 이관과 로컬 검증을 마쳤다. 최종 패치 구성의 JUnit XML은 90개 클래스·833개 테스트/실패·오류·건너뜀 0이고, 최종 후보 이미지 5개는 같은 DB·변경 없는 정책으로 Critical/High 0/0이다. 14단계는 아직 완료하지 않았다.** [이관 기록](BOOT_4_MIGRATION.md), [이미지 검사 원본·hash·한계](STAGE_14_IMAGE_SCAN.md), [현재 진행](PROGRESS.md)을 따른다.

첫 Boot 4 앱(Tomcat 11.0.24 / Jackson 3.1.5)은 C/H=3/5로 실패했다. 실패 archive·보고서를 보존한 채 Tomcat 11.0.27 / Jackson 3.1.8 BOM의 같은 계열 수정으로 앱을 다시 빌드·검사했다. Hibernate JSONB/Flyway 호환용 Jackson 2.21.7과 LZ4 1.11.4는 유지했다. 최종 앱 C/H/M/L/N=0/0/79/25/3, Nginx 0/0/3/0/0, PostgreSQL 0/0/4/0/0, Redis 0/0/3/2/0, Kafka 0/0/79/25/3이며 모두 exit 0이다. Grype 0.118.0 / DB built `2026-10-18T06:27:17Z` / 기존 정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d` / only-fixed=false / high gate / ignore 0·VEX 없음은 그대로다. 인프라 보고서는 같은 실제 DB의 10월 19일 첫 검사 증거를 archive/report hash·config ID까지 대조해 재사용했으며 앱 패치 후 두 번째로 검사하지 않았다.

최종 833개는 XML 집계 근거다. 최종 전체 명령의 종료 코드·완전한 로그·소요 시간은 보존 증거로 확인하지 못해 전체 `BUILD SUCCESSFUL`·분 단위 시간을 확정하지 않는다. 패치 전 전체 build의 7분 45초 성공을 최종 결과로 옮기지 않는다. 앱 Docker build/오프라인 확인과 Kafka strict build/smoke·30개 artifact 확인, 이미지 scan은 별도 완료했다. 기존 819개는 Boot 3 결과다.

현재 앱은 `boot4-patched-local-dirty-20261019-a94221d0`, Kafka는 `candidate-20261019-lz4-a94221d0`이며 이전 clean 후보/EC2 이미지와 다르다. 증거는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`에 있다. **새 clean 출처/커밋 연결·새 전달 묶음, 새 이미지의 EC2 격리 runtime/데이터·복귀 인수, 실제 교체 결정·운영 보관/비용 정책·단계 복습이 남는다.** 커밋/푸시 후속 진행에는 동의했지만 아직 완료로 기록하지 않는다. 원본/기존 후보/복귀 사본은 마지막 사용자 수동 확인에서 중지·보존됐고 현재 AWS 조회·원격 작업은 하지 않았다. Medium 이하 매칭·자체 패키지 식별 한계는 남으며 예외·유료 지원을 추가하지 않았다.

## 이전 시점 기록

아래 날짜별 “새 이미지/scan 대기”, “후보 실행 중”, “다음 회귀”는 당시 관측과 계획이다. 현재 상태와 남은 작업은 위 요약 및 1·9절을 우선한다.

최신 보완(2026-10-15): LZ4 1.11.4 앱/Kafka resolver·lock/checksum 수정과 빠른 단위 테스트 29개를 통과했다. Nginx/PostgreSQL은 OpenSSL 3.5.9-r0 새 로컬 후보 build/오프라인 확인까지 진행했다. 새 앱/Kafka 이미지·broker strict build/최신 scan과 Spring MVC 처리 결정은 남았다. EC2·배포 manifest·기존 이미지/데이터·예외는 그대로다. 아래 전체 819개/scan 결과는 이번 수정 전 기록이며 14단계 완료/원본 교체를 계속 보류한다. [최신 범위](PROGRESS.md)를 우선한다.

최신 결과(2026-10-15): EC2 후보 대표 기능·별도 복원 사본의 구버전 기동/인증 조회/정상 중지와 로컬 전체 clean build 819개/실패·오류·건너뜀 0을 확인했다. 최신 DB Grype 검사는 앱 C/H=2/1, Nginx 0/8, PostgreSQL 0/8, Redis 0/0, Kafka 0/1로 4개 gate 실패다. Spring MVC/LZ4/OpenSSL의 조건·수정 경로를 확인했지만 구현·예외·원본 승격은 하지 않았다. 따라서 14단계 최종 종료는 보류다. 원본/후보/복원 사본은 중지·보존했고 오늘 결과 213개와 과거 증거 464개도 D 드라이브 별도 경로에 SHA 검증해 보존했다. [최신 검사](STAGE_14_IMAGE_SCAN.md)와 [진행 기록](PROGRESS.md)이 아래 과거 대기/0건 요약보다 우선한다.

최신 상태(2026-10-15): 후보 5개를 기존 설정으로 다시 시작하고 readiness UP/info HTTP 200, Consumer RUNNING·FDS 집계/복구 true를 확인했다. 잔액 983000.00/17000.00·거래 8건·Alert 1건도 보존됐다. Redis 계좌 1 이력은 ZCARD=0·started 없음·PTTL=-2로 만료돼 새 관측이 필요하다. 오늘 첫 조회의 복구 스캔은 NEVER_RUN이며 전일 COMPLETED와 구분한다. 알림/dispatch false, FDS backlog 0·알림 backlog 1이다. 전일 이체·중복/ACK 검증은 통과했고 다음은 새 합성 거래의 대표 빈도 경고와 실제 10분 관측 후 FDS 완료 검증이다. 별도 복귀 인수·원본 교체·단계 종료는 미완료다. 아래 대기/중단 기록은 당시 이력이며 [현재 진행](PROGRESS.md)을 우선한다.

오늘 종료(2026-10-14): 사용자 요청으로 처리 활성화 확인까지 마무리하고 후속 검증을 미뤘다. 신규 요청 2회 발행 명령은 안내했지만 결과를 받지 않았다. 다음은 현재 상태·해당 requestId 처리 여부와 잔액을 확인한 뒤 멱등성 테스트를 이어가는 일이다. 사본 컨테이너 stop/EC2 Stop 완료는 아직 확인하지 않았다. 후속 문서/도구 변경은 미커밋/미푸시다.

현재 상태(2026-10-14): 사본 DB 기준값(984000.00/16000.00·거래 7건·Alert 1건)과 과거 Topic 메시지 만료를 확인했다. 후보 5개가 실행 중이며 Consumer RUNNING·FDS/복구 활성·readiness/info HTTP 200이다. 알림은 비활성이고 다음은 신규 동일 요청 2회 발행의 멱등성 및 실제 FDS 검증이다. 신규 요청의 결과는 아직 대기다. 아래 분석/대기 기록은 이전 관측 시점에 따른다.

최신 분석(2026-10-14): 후보 Kafka 정상 기동 후 내부 offset 로그에서 기존 commit 9·빈 그룹·삭제 표식을 확인했다. 삭제는 UTC 10월 12일 06:41:07.638로 후보 기동 06:45:09.458 이전이며 실제 7일 보존 기간 만료와 일치한다. 아래의 그룹 원인 미확정은 이전 기록이다. 다음은 후보 사본 DB 기준값·현재 Topic 범위 확인 후 재소비 멱등성/새 합성 이체·FDS 검증이다. 이 후속 처리와 복귀 인수·원본 교체·단계 종료는 미완료다.

최신 후속 결과(2026-10-12 UTC 06:55:41): 후보 DB 선택 기준값·토픽 끝 offset 일치, 앱/Nginx Healthy, health/readiness/info HTTP 200까지 확인했다. 후보 5개가 기동됐고 처리 기능은 비활성이다. `settlement` 그룹 조회는 실패했으며 보존 기간 만료 가능성을 포함해 원인 확인이 필요하다. 그룹 committed offset 보존 인수는 통과하지 못했다. 오늘은 중단하고 다음 재개 때 이 항목부터 확인한다. 사본 stop/EC2 중지 결과는 아직 받지 않았다. 아래 재개 상태는 이 출력 이전 기록이다.

이전 정리 기준일: **2026-10-12**. 이 문서는 단계 완료 보고서나 `STAGE_14_REVIEW.md`를 대신하지 않는다. 다른 PC/Claude에서 이어갈 때는 [인수인계](CLAUDE_HANDOFF.md)를 먼저 읽고, 이 문서와 [진행 상태](PROGRESS.md)에서 상세 근거를 확인한다.

재개 상태: 구버전 사본 Healthy·선택 기준값 확인 뒤 후보 저장소 3개도 Healthy다. 후보의 finalized metadata.version=3.9-IV0/kraft.version=0 유지와 다른 표시 feature 0을 확인했다. 다음은 후보 DB/offset 재비교와 처리 비활성화 상태의 앱/Nginx 기동이다. Redis 키 부재(PTTL=-2)는 idle TTL 1시간/일주일 경과와 일치하며 원래 집계 보존의 증거로 쓰지 않는다. 도구 경로는 `/opt/fds-acceptance-tools-RUq4bs5q`이며 상세 수치와 남은 앱/복귀 검증은 [현재 실행 안내](DEPLOYMENT_ACCEPTANCE.md)를 따른다. 아래 10월 5일 기록은 당시 결과이며 새 후보를 원본에 적용하지 않았다.

최신 백업 결과: 사용자 SSM/CloudShell 실행으로 중지된 PG/Redis/Kafka 데이터 archive 4개를 생성하고 비공개 S3에 보관했다. 공개 차단 4개·크기/AES256·재다운로드 묶음/내부 checksum까지 확인했다. 원본은 중지 상태 그대로 보존하며 실제 저장소 격리 복원·후보 호환성/rollback은 아직 실행하지 않았다. 정확한 경로·객체 key·SHA는 [진행 기록](PROGRESS.md)의 교체 전 데이터 volume 백업 절을 따른다.

후속 복귀 자료: 기존 설정/비밀 archive와 기존 이미지 5개 `old-images.tar`를 EC2 root 전용 디렉터리에 보관하고 checksum을 확인했다. 이미지 archive는 548,211,712 bytes/mode 600이다. 실제 복원/rollback이나 호스트 밖 비밀 보관 인수는 아니다. 다음은 새 후보의 비공개 전달/별도 staging 준비이며 현재 서비스 이미지는 교체하지 않았다.

최신 후보 전달: 사용자 S3 업로드 후 EC2 `/opt/fds-candidate-6tocAQfy`에 다운로드했고 고정 SHA-256/gzip 확인과 588,033,997 bytes/mode 600, `CANDIDATE_DOWNLOAD_OK`를 확인했다. 후속으로 `/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm`에만 추출해 내부 checksum 22개/파일 23개와 `CANDIDATE_EXTRACT_OK`를 확인했다. native 이미지 import·서비스 인수는 아직 하지 않았으며 실제 비밀/기존 배포 설정은 변경하지 않았다.

후속 native 등록: 사용자 EC2에서 후보 5개 load/Linux amd64를 확인하고, 보고한 ID를 개발 PC 원본 archive의 Linux manifest/config와 대조해 모두 일치했다. 선택한 zlib 변경 고지와 Kafka LICENSE/NOTICE·29 JAR inventory/고지 파일 존재도 오프라인으로 확인했다. 전체 라이선스 인수·서비스 기동/호환성/rollback 완료는 아니며 다음은 원본과 분리한 파일 사본 구성이다. 구체 ID/범위는 [최신 진행 기록](PROGRESS.md)을 따른다.

최신 사본 준비: 사용자 실행으로 `/opt/fds-acceptance-kk6PL8oa`에 데이터 4개와 설정 사본을 풀고 디렉터리 700/root 및 `ISOLATED_FILES_PREPARED`를 확인했다. 원본을 변경하거나 사본의 서비스를 기동하지 않았다. 다음은 별도 프로젝트/포트·사본 bind/비밀·비활성 처리 설정의 구문 확인이며 실제 복원/호환성/rollback 인수는 여전히 미완료다.

후속 격리 구문 확인: 사용자 응답으로 `ISOLATION_CONFIG_OK`를 확인했다. 메모리 override/별도 프로젝트/포트 19080을 사용한 `config --quiet`만 수행했으며 실행 설정 파일 저장·컨테이너 생성/기동·실제 복원 인수는 하지 않았다. 다음은 재사용 가능한 격리 설정 파일 정리와 14단계 종료 검증 묶음의 진행 범위 확인이다.

최신 준비: clean 앱/이미지 5개 후보에 이어 배포 소스를 로컬 커밋 `758726d`로 기록하고 기존 묶음 구성 6개를 커밋과 hash 대조한 별도 receipt를 생성했다. [출처·한계](CANDIDATE_BUNDLE.md), [백업 체크리스트](DEPLOYMENT_REPLACEMENT.md)를 따른다. GitHub 푸시·관리 책임 인수, native Linux import·실제 백업/복원·호환성/rollback·EC2 적용은 남으며 원격 서버는 변경하지 않았다.

최신 구성 준비: 후보 4개를 [별도 Compose override](../compose.deploy.candidate.yml)에 연결하고 [manifest](../deploy/candidate-images.json)/읽기 전용 Desktop preflight·빠른 구문 확인을 추가했다. 기존 배포와 실제 EC2는 변경하지 않았다. [교체·복귀 선행 기준](DEPLOYMENT_REPLACEMENT.md)을 정리했으며 백업/사본 복원·clean commit 앱/새 전달 묶음·실제 전환은 아직 미완료다.

**EC2 배포·이체/FDS·재기동 보존·DB 복원/S3 백업을 확인했다. Nginx·Redis·PostgreSQL backport 및 별도 Kafka 4.2.2 보완 후보는 각각 scanner Critical/High 0/0이다. Kafka strict build/짧은 offline 확인도 통과했다. Medium 이하 경고·유지보수/라이선스 인수·최종 이미지/커밋 연결·서비스/기존 KRaft 데이터·교체/rollback·운영 마무리·단계 종료는 여전히 남는다. EC2는 변경하지 않았다.**

추가 구현(2026-10-05): 사용자 진행 요청으로 [Kafka 4.2.2 후보](../deploy/images/kafka4.README.md)를 별도 작성하고 Jetty 12.0.38/Jackson 2.21.7·SLF4J2/Log4j2 binding을 정렬했다. strict build/짧은 확인·scan exit 0을 확인했으나 실제 전환은 하지 않았다. 기존 정적 quorum/데이터·metadata를 보존하는 단계적 인수와 별도 Kafka 백업이 필요하다. [근거·변경 범위·검증 계획](PROGRESS.md)을 따른다.

최신 backport의 출처·원본 실패/수정본 통과·검사 checksum·보장하지 않는 범위는 [검사 기록의 최신 절](STAGE_14_IMAGE_SCAN.md)과 [패키징 설명](../deploy/images/zlib/README.md)을 따른다. 아래 날짜별 후보 수치는 당시 기록이며, 아직 EC2에서 후보 이미지를 실행한 결과가 아니다.

아래 EC2 결과는 사용자가 SSM/PC에서 실행하고 공유한 출력 또는 확인 응답에 근거한다. 이미지 검사는 개발 PC에서 실행했다. 이 문서를 작성하면서 서버나 검사를 다시 실행하지 않았으므로, 기록된 서버 상태·잔액·디스크 여유는 마지막 확인 시점의 값이다.

## 1. 14단계의 목적과 완료 상태

13단계가 애플리케이션을 Docker 이미지로 만들고 CI에서 검사하는 단계였다면, 14단계는 그 이미지를 실제 AWS 서버에 올려 실행·접근 제어·저장·복구까지 확인하는 단계다.

프로젝트 전체로는 1~13단계의 기반·스키마/API·Kafka 이체/멱등성·FDS/복구·Slack·보안/관측·이미지/CI 구현과 각 단계 인수를 완료했고, 14단계도 개인 비공개 단일 EC2/SSM 범위로 마무리했다. 15단계의 포트폴리오 전달 자료는 다음 작업이며 미착수다. 단계별 코드 기반 설명/면접 복습은 [README의 단계별 가이드](../README.md), 전체 로드맵은 [프로젝트 개요](PROJECT_OVERVIEW.md)를 따른다.

| 작업 | 현재 상태 | 확인한 내용 / 남은 부분 |
| --- | --- | --- |
| EC2와 Docker 준비 | 완료 | Ubuntu 서버, SSM 접속, Docker/Compose 실행 |
| 배포 Compose·Nginx 작성 | 작성·기동 확인 | 5개 서비스, 내부 통신, loopback 접속, 리소스 제한 |
| 이미지·파일 전달 | 완료 | 비공개 S3 전달, checksum, Docker load, 이미지 식별 |
| 비밀 파일과 접근 제어 | 기본 확인 완료 | 파일 소유권/권한, 역할별 API 거절·허용 사례 |
| Flyway·Kafka Topic | 완료 | V1~V6, 원본/DLT 각각 3 partitions |
| 이체·멱등성·FDS | 선택한 시나리오 완료 | 최종 후보 격리 14거래/Alert 3·FDS 완료와 원본 8거래/Alert 1·중복 1회 반영을 구분. 새 원본 FDS는 이력 부족 FAILED |
| 정상 재기동 보존 | 완료 | Compose stop/up 전후 DB·Redis·Kafka 기준값 일치 |
| DB 백업·별도 DB 복원 | 선택한 기준 확인 완료 | 같은 PostgreSQL 서버의 새 DB에서 잔액·행 수 등 일치 |
| 외부 S3 백업 | 완료 | 비공개·AES256·업로드·재다운로드 checksum/형식 확인 |
| PC에서 SSM 터널 접속 | 기본 확인 완료 | PC 18080에서 health UP; 인증 API는 EC2에서 확인 |
| 기존 배포본 보안 검사 | 과거 기준 실패 보존 | 당시 인프라 4개 실패. 이후 보완 후보를 인수해 원본에 교체 적용 |
| 보안 보완 후보 이미지 | build/동일 DB 검사·native 인수 완료 | 20일 clean 앱·인프라 4개 C/H 0/0. Medium 이하·자체 식별 한계 유지; 전체 법률 검토는 제외 |
| 후보 Compose 연결·식별값 확인 | 로컬 및 EC2 인수 완료 | Desktop/config/native 식별 종류 구분·실제 고정 이미지 5개·기존 volume 연결 확인 |
| clean 앱 이미지·전달 후보 묶음 | 전달/load·격리/원본 선택 인수 완료 | c382011 clean 앱·묶음 checksum 22개/23 members·출처 연결. 서명 attestation은 아님 |
| 배포 소스의 커밋 연결 | 새 source receipt 완료 | 앱 c382011 원격 푸시/CI 성공, 배포 설정 b9fe7dd와 실제 tar 설정 6개 일치. 서명 provenance/원격 인수와 구분 |
| Kafka/Redis 포함 교체 전 데이터 백업 | 과거 데이터 외부 보관·선택 복원 확인 | 4개 data archive 비공개 S3/AES256·재다운로드 hash. 신규 77M/6volume snapshot은 같은 서버·미재복원 |
| 기존 설정/비밀·구버전 이미지 보관 | 로컬 보관·무결성/과거 복원 근거 | private 설정과 구이미지 5개 archive 보존. 비밀 외부 보관·독립 서버 전체 복구 미인수 |
| 교체 전 백업의 격리 사본 복원 | 7거래 snapshot 선택 복원 완료 | 구버전 사본 기동/인증 조회와 새 최종 후보 격리 인수를 별도로 확인. 무손실 downgrade 아님 |
| 격리 실행 설정 | 최종 후보 격리 선택 인수 완료 | 원본과 별도 프로젝트/경로·처리/알림 경계·이체/FDS/DLT/정상 재기동 확인 |
| 교체·rollback | 원본 교체·최소 인수 완료 | 6개 volume 유지, 실제 원본 8거래. 복귀 시점은 7거래로 새 쓰기 손실 가능 |
| 운영 정책 | 수동 기준 문서화 완료 | 보존·재개/중지·관측/장애 대응. 숫자 기간·삭제·예산/lifecycle 자동화는 별도 미결정/미실행 |
| 로컬 최종 회귀·14단계 종료 | XML 833개/코드 CI·합의 범위 종료 | 로컬 최종 전체 exit·완전한 로그/시간 미보존 한계 유지. 추가 테스트 없이 기존 인수·운영/복습 연결 |

기동·보안 검사·데이터 복원은 별개 근거다. “14단계 완료”는 위 개인 비공개 학습 범위이며 인터넷 공개 준비·모든 운영 장애/법률 검토까지 완료했다는 뜻이 아니다.

## 2. 현재 배포 구조와 선택 이유

```mermaid
flowchart LR
    PC["개발 PC: 127.0.0.1:18080"] --> SSM["AWS SSM 포트 포워딩"]
    SSM --> Nginx["EC2 loopback 8080 / Nginx"]
    subgraph EC2["단일 EC2 / Docker Compose fds-demo"]
        Nginx --> App["Spring Boot app:8080"]
        App --> PG[("PostgreSQL")]
        App --> Kafka["Kafka KRaft"]
        Kafka --> App
        App --> Redis[("Redis FDS 집계")]
    end
    PG -. "사용자가 DB dump 업로드" .-> S3["비공개 S3 백업"]
```

| 항목 | 마지막 확인한 구성 |
| --- | --- |
| 리전 | 서울 `ap-northeast-2` |
| OS / 아키텍처 | Ubuntu 24.04 LTS / linux amd64 |
| 인스턴스 | `m7i-flex.large`, 2 vCPU / 8 GiB |
| 인스턴스 ID | `i-0f6f1baf5e90a11f3` |
| 디스크 | 암호화 gp3 30 GiB로 준비; 파일시스템 조회 29G |
| 배포 경로 | `/opt/realtime-transfer-fds` |
| Compose 프로젝트 | `fds-demo` |
| EC2 DB / 사용자 | `fds_demo` / `fds_demo` |
| EC2 관리 계정 | SSM 세션의 `ssm-user` |
| 접속 | SSM 터널, 보안 그룹 인바운드 없음 |
| PC 포트 → 서버 포트 | `127.0.0.1:18080` → EC2 `127.0.0.1:8080` |

도메인을 구매하지 않고 승인된 사용자만 SSM으로 접속하는 데모 범위를 선택했다. Nginx만 호스트 loopback에 연결하고 앱·PostgreSQL·Redis·Kafka 포트는 Docker 내부에서 사용한다. Kafka UI는 이 배포에 포함하지 않았다.

SSM 외부 연결은 암호화되지만 Nginx에 공개 HTTPS 인증서를 설치한 구성은 아니다. 도메인·공개 HTTPS·로드밸런서를 현재 완료 조건에 자동으로 추가하지 않는다. 공개 서비스로 전환하려면 별도 접근 정책과 TLS 검증이 필요하다.

단일 서버에 모두 올려 비용과 운영 복잡도를 줄였으므로 EC2가 중단되면 전체 서비스도 중단된다. DB/broker 복제나 고가용성을 구현한 배포가 아니다.

## 3. 작성한 파일과 각 파일이 하는 일

| 파일 | 역할과 중요한 설정 |
| --- | --- |
| [compose.deploy.yml](../compose.deploy.yml) | 배포용 5개 서비스·네트워크·volume·파일 secrets·기동 순서·healthcheck·리소스 제한 |
| [deploy/nginx.conf](../deploy/nginx.conf) | 요청을 app:8080으로 전달, Docker DNS 재조회, 16KiB 요청 제한, timeout, POST 자동 재전송 방지 |
| [deploy/deployment.env.example](../deploy/deployment.env.example) | 이미지 참조·Kafka cluster ID·기능 활성화의 비밀 없는 설정 양식 |
| [scripts/Export-DeploymentBundle.ps1](../scripts/Export-DeploymentBundle.ps1) | 과거 앱과 배포 파일 네 개의 전달용; 새 인프라 후보/override를 포함하는 최종 exporter 아님 |
| [scripts/Export-CandidateDeploymentBundle.ps1](../scripts/Export-CandidateDeploymentBundle.ps1) | 새 clean 앱과 후보 4개·scan 보고서/배포 허용 파일을 검증해 새 묶음으로 생성; AWS/Docker 실행 없음 |
| [CANDIDATE_BUNDLE.md](CANDIDATE_BUNDLE.md) | 새 앱 clean 출처·hash·묶음 생성법·최종 배포 인수가 아닌 범위 |
| [deploy/images/README.md](../deploy/images/README.md) | Nginx/Redis/PG 보완 후보 구성·빌드·판정과 한계 |
| [deploy/images/zlib/README.md](../deploy/images/zlib/README.md) | zlib backport 출처·서명 패키징·원본 실패/수정본 회귀 확인 |
| [deploy/images/kafka4.README.md](../deploy/images/kafka4.README.md) | Kafka 4.2.2·Jetty/Jackson/로그 의존성 정렬, strict lock/checksum·빠른 확인 |
| [compose.deploy.candidate.yml](../compose.deploy.candidate.yml) | 검사한 인프라 4개 이미지/pull 금지만 opt-in으로 교체; 기존 설정 상속 |
| [deploy/candidate-images.json](../deploy/candidate-images.json) | 후보 태그·Desktop ID·config ID·archive/report hash 기록 |
| [scripts/Test-DeploymentCandidateImages.ps1](../scripts/Test-DeploymentCandidateImages.ps1) | 현재 Desktop 이미지/플랫폼·검사 증거 무결성의 읽기 전용 대조 |
| [scripts/Test-DeploymentCandidateImages.Unit.ps1](../scripts/Test-DeploymentCandidateImages.Unit.ps1) | Docker 없이 정상/실패 경로 8개를 확인하는 빠른 단위 테스트 |
| [DEPLOYMENT_REPLACEMENT.md](DEPLOYMENT_REPLACEMENT.md) | 실제 교체 선행 조건·일관된 백업·격리 사본/복귀·금지 사항 |
| [EC2_DEPLOYMENT.md](EC2_DEPLOYMENT.md) | 준비·기동·사용자 실행 명령·장애 수정·백업/복원 절차와 시간순 결과 |
| [STAGE_14_IMAGE_SCAN.md](STAGE_14_IMAGE_SCAN.md) | 실제 배포 이미지와 후보 이미지 검사, digest·보고서 hash·취약점 대응 근거 |
| 이 문서 | 완료/미완료의 통합 정리와 다음 작업 순서 |

앱과 Nginx는 non-root/read-only root filesystem으로 실행하며 쓰기가 필요한 임시 경로만 `/tmp`에 둔다. 앱 JVM heap은 최대 512MiB, 컨테이너 메모리 제한은 1GiB다. Nginx 128MiB, PostgreSQL 1GiB, Redis 256MiB, Kafka 1536MiB로 제한하고 컨테이너 로그도 파일당 10MB·3개로 제한한다. 이 설정은 자원 무한 증가를 줄이는 장치이며 최대 부하를 견딘다는 측정 결과는 아니다.

Nginx는 앱 컨테이너 재생성 후 주소 변경에 대응하도록 Docker DNS를 다시 조회한다. 요청 실패 시 POST를 자동 재전송하지 않는다. 인증 헤더는 앱에 전달하지만 access log는 남기지 않도록 했다. 컨테이너 probe에는 토큰을 넣지 않고 익명 health를 사용하며, 인증이 필요한 readiness는 별도로 확인한다.

배포 양식의 Consumer/FDS 기본값은 계속 false다. 실제 EC2에서는 Topic 준비 후 다음 세 설정만 명시적으로 true로 바꿨다.

```text
DEPLOY_CONSUMER_ENABLED=true
DEPLOY_FDS_ENABLED=true
DEPLOY_FDS_RECOVERY_ENABLED=true
```

Slack 알림·자동 발송·수동 운영 명령은 현재 EC2에서 비활성화 상태다. 이전 11단계의 Slack 실발송 성공을 이번 EC2의 발송 검증으로 사용하지 않는다.

## 4. 이미지 전달과 비밀 관리

앱 이미지를 PC에서 export하고 비공개 S3로 전달한 뒤 EC2에서 다운로드·checksum 대조·`docker image load`를 수행했다. EC2에서 임의로 새 앱을 빌드하지 않았다. 전달 묶음에는 배포 파일, `app-image.tar`, `bundle-manifest.json`, `SHA256SUMS`가 포함되며 실제 비밀번호·토큰·AWS 자격 증명은 포함하지 않았다.

현재 앱은 `realtime-transfer-fds:local-dirty`다. 전달 archive와 image config의 대응은 확인했지만 특정 clean Git 커밋의 CI 산출물이라고 주장할 수는 없다. 최종 배포본에는 소스 커밋·이미지 digest·검사 결과를 연결하는 작업이 남아 있다. index/플랫폼 manifest/config/archive checksum은 서로 다른 대상을 식별하므로 문자열이 다르다는 이유만으로 전달 실패로 보지 않는다. 상세 값은 [배포 기록](EC2_DEPLOYMENT.md)에 있다.

DB 비밀번호와 READER/OPERATOR 토큰 해시는 파일 secrets로 전달하고 Spring은 `/run/secrets/`의 configtree에서 읽는다. 실제 토큰은 서버의 별도 credentials 디렉터리에 보관한다.

| 대상 | 확인한 권한 / 소유자 |
| --- | --- |
| `deploy/secrets`, `deploy/credentials` | 700 / root |
| DB 비밀번호·역할 해시 파일 3개 | 400 / UID:GID 10001:10001 |
| `reader.token`, `operator.token` | 600 / root |

일반 Compose의 파일 secrets는 호스트 파일 mount이므로 root/Docker 관리자에게까지 비밀을 숨기는 장치는 아니다. DB는 초기 데모 관리자 역할을 사용하고 Redis/Kafka는 내부 평문·인증 없는 구성이므로, 고객 정보를 다루는 금융 운영 환경 수준으로 설명하지 않는다.

## 5. 실제로 확인한 기능과 결과 해석

### 5.1 기동·접근 제어·스키마

EC2에서 health/readiness 200/UP, Consumer RUNNING, FDS aggregation/recovery 활성화와 복구 스캔 COMPLETED를 확인했다. PC에서도 SSM 포워딩을 통해 health UP을 확인했다.

| 요청 | 결과 | 확인한 의미 |
| --- | --- | --- |
| 익명 계좌 조회 | 401 | 인증 없는 보호 API 접근 거절 |
| READER의 계좌 생성 요청 | 403 | 조회 역할의 쓰기 거절 |
| OPERATOR의 빈 계좌 생성 본문 | 400 / INVALID_REQUEST | 권한 검사를 통과한 뒤 필수 입력 검증 |
| OPERATOR의 유효한 계좌 생성 | 201 | 합성 계좌 생성 성공 |
| 인증된 readiness/info | 200 | 준비 상태와 운영 상태 조회 |

Flyway V1~V6 모두 `success=t`였다. 브라우저 주소창으로 보호 API에 접속해 401이 나오는 것은 Bearer 헤더가 없는 요청의 정상적인 거절이다. health UP만으로 Kafka 처리·FDS·알림까지 모두 성공한다고 해석하지 않는다.

### 5.2 Kafka Topic

| Topic | Partitions / Replication | 보존 설정 |
| --- | --- | --- |
| `transfer-command` | 3 / 1 | 7일, partition당 256MiB |
| `transfer-command-dlt` | 3 / 1 | 14일, partition당 256MiB |

cleanup.policy=delete, segment.bytes=64MiB를 확인했다. 용량 조건에 먼저 도달하면 표시한 일수보다 일찍 삭제될 수 있다. Topic 준비 뒤 Consumer를 활성화했으며 replication factor 1이므로 broker 장애 내성을 확보한 것은 아니다.

### 5.3 정상 이체와 같은 요청 재처리

합성 계좌 A(ID 1)에 1,000,000, B(ID 2)에 0을 생성했다. A→B 10,000 요청은 202로 접수된 뒤 조회에서 transferId=1/COMPLETED가 됐다. 잔액은 A=990,000/B=10,000이었다.

같은 requestId와 같은 payload로 다시 요청한 뒤에도 거래 ID·잔액·updatedAt이 유지됐다. Consumer의 COMPLETED_STATE 지표 COUNT=3은 처리 경로 호출 수이지 서로 다른 거래 3건이라는 뜻이 아니다. 이 시나리오에서 중복 출금을 막았음을 확인했지만 모든 장애·경합에서 종단 exactly-once를 입증한 것은 아니다.

### 5.4 FDS 이력 부족과 빈도 경고

신규 계좌의 Redis 관측 이력이 부족하여 첫 거래의 FDS는 `FAILED / FDS_INSUFFICIENT_HISTORY`였다. 이체는 이미 완료됐으며 FDS 평가 불가 때문에 출금·입금이 취소되지는 않았다.

서로 다른 requestId로 1,000씩 5건을 더 보냈다. 거래 2~6은 모두 COMPLETED였고 거래 6에서 다음 Alert를 확인했다.

| 항목 | 결과 |
| --- | --- |
| Alert / 거래 ID | 1 / 6 |
| 규칙 | HIGH_FREQUENCY |
| observedValue / threshold | 5 / 5 |
| historyStatus | WARMING_UP |
| notification_status | PENDING |

관측 이력이 전체 규칙 평가에 충분하지 않아도 이미 빈도 임계값에 도달한 사실은 확인할 수 있다. 따라서 Alert가 존재하면서 FDS 전체 상태가 이력 부족 FAILED인 결과는 모순이 아니다. 알림 PENDING은 발송 기능이 비활성화된 현재 설정과 일치한다.

관측 준비 시간이 지난 후 새 requestId의 7번 거래 1,000을 처리했고, 이체와 FDS 모두 COMPLETED·failureCode=null·Alert 0을 확인했다. 과거 이력 부족 거래를 강제로 재평가하거나 시간을 수정하지 않았다. FDS COMPLETED는 규칙 평가를 마쳤다는 뜻이지 실제 사기가 아니라는 보증이 아니다.

최종 확인 기준은 **이체 7건, Alert 1건, A=984,000/B=16,000, 합계 1,000,000 유지**다.

## 6. 저장 보존과 백업/복원에서 확인한 범위

### 6.1 정상 컨테이너 재기동

Compose `stop` 후 동일 프로젝트·설정으로 `up -d --wait`를 수행했다. 다음 값이 재기동 전후 일치했다.

| 대상 | 기준값 |
| --- | --- |
| PostgreSQL | A 984,000 / B 16,000, 거래 7행 / Alert 1행 |
| Redis | `ZCARD fds:{1}:transfers` = 7 |
| Redis 관측 시작 | `HGET fds:{1}:meta started` = 1791114929853 |
| Kafka 원본 latest offsets | partition 0:9 / 1:0 / 2:0 |
| Kafka DLT latest offsets | partition 0~2 모두 0 |
| 운영 상태 | Consumer RUNNING, FDS 복구 COMPLETED, readiness UP |
| PENDING 관측 | FDS 0 / 알림 1 |

Kafka 값은 로그의 end offset이며 Consumer committed offset/lag와 같지 않다. Redis 수치는 관측 시점의 값이고 이후 시간 창 정리·TTL 때문에 달라질 수 있다. 이번 검증은 정상 종료 후 재기동이며 강제 전원 유실·EC2 호스트 재부팅·디스크 손실 시험은 아니다.

### 6.2 DB dump와 같은 서버의 별도 DB 복원

`pg_dump` custom 형식으로 백업을 만들고 파일 크기·권한·checksum·`pg_restore --list`를 확인했다. 원본 `fds_demo`를 덮어쓰지 않고 같은 PostgreSQL 서버에 새 DB를 만들어 복원했다.

| 항목 | 기록 |
| --- | --- |
| 원본 백업 | `/var/backups/fds-demo-QUkBjWqu/fds-demo.dump` |
| 크기 / mode | 28,237 bytes / 600 |
| 복원 시험 DB | `fds_restore_20261004123101` |
| 비교 결과 | 두 계좌 잔액, 거래 7행, Alert 1행 일치 |
| 추가 비교 | Flyway V1~V6 성공, Alert 규칙/PENDING, 거래 7의 이체·FDS COMPLETED |
| unvalidated_constraints | 0 |

복원은 `--no-owner/--no-acl` 범위였으며 서버 역할·권한까지 동일하게 복구한 것이 아니다. 선택한 조회 기준을 비교했고 전체 행 hash·제약 위반 행동·복원 DB를 연결한 앱 기동은 검증하지 않았다.

### 6.3 S3 외부 백업

기존 비공개 버킷 `fds-demo-artifacts-0`에서 퍼블릭 액세스 차단 4개가 모두 true이고 기본 암호화 AES256임을 확인했다. 짧은 수명 presigned URL로 새 객체에 업로드한 뒤 메타데이터와 재다운로드 결과를 대조했다.

```text
객체: backups/2026-10-04/fds-demo-f901d47c379f46feb649123abb039263.dump
SHA-256: d7a20af56d99ac857a6f7efe72e50ce1affca66a2c755f930155b1d7c11e9a93
재다운로드: /var/backups/fds-s3-verify-2yHvmZRQ/fds-demo.dump
결과: HTTP 200 업로드, 28,237 bytes / AES256, checksum 일치, S3_BACKUP_VERIFY_OK
```

S3에서 받은 바이트가 앞서 별도 DB로 복원한 원본과 같음을 확인했다. 다운로드 파일로 또 다른 복원을 실행하거나 독립 서버 재해 복구를 완료한 것은 아니다. DB dump에는 Redis/Kafka 데이터·배포 비밀·호스트 설정을 포함하지 않는다. named volume, DB dump, 전체 시스템 복구는 서로 다른 범위다.

원본 DB·백업·시험 복원 DB·재다운로드 파일·S3 객체는 보존 중이다. 보관 기간과 정리 시점은 아직 정하지 않았다.

## 7. 진행 중 만난 오류와 해결 상태

| 문제 | 확인한 원인·조치 | 현재 의미 |
| --- | --- | --- |
| Docker apt 저장소 NO_PUBKEY | 키/저장소 설정 보완 후 apt update·설치 성공 | EC2 Docker 실행과 hello-world 확인 |
| env 첫 줄 `i#`, 이미지 값 `IMAGE=...` 혼입 | 편집 중 들어간 문자·잘못된 값 수정 | Compose 설정 파싱·기동 성공 |
| Kafka unhealthy | 새 volume의 쓰기 권한 준비 누락, 최상위 디렉터리 1000:1000/750 준비 | broker를 상시 root로 바꾸지 않고 기동 |
| Nginx `iworker_processes` 오류 | 첫 줄 오타 수정; non-root 임시 경로 설정 보완 | Nginx와 프록시 health 정상 |
| image inspect Labels 오류 | 일부 이미지에 Labels 필드 없음; 식별값 조회 형식 수정 | 이미지 자체 고장이 아님 |
| PC Docker timeout·read-only 오류 | C 여유 0GiB와 C의 Docker VHD 확인, 사용자가 공식 UI로 D로 이동 | 이동 후 DB 갱신·12개 이미지 검사 완료 |

개발 PC Docker 데이터는 `D:\DockerData\DockerDesktopWSL`로 이동했고 직후 C 여유 11.82GiB를 확인했다. 기존 프로젝트 named volume은 유지했다. Windows pagefile을 D로 설정한 것과 Docker VHD 위치는 별개여서, pagefile이 D에 있어도 Docker가 C 공간을 사용할 수 있었다.

PC 저장소 장애와 EC2 저장소 상태를 혼동하지 않는다. EC2 마지막 `df`는 29G 중 4.6G 사용·24G 여유·17%였으며 PC 문제 해결 때문에 EC2 데이터를 삭제하지 않았다.

## 8. 이미지 보안: 기존 배포본 실패와 로컬 후보 통과의 구분

### 8.1 이전 배포본 검사 결과 — 2026-10-04

Grype 0.118.0의 Linux/amd64 검사로 실제 배포 앱 archive와 인프라 digest를 검사했다. 검사 DB는 2026-10-04 생성본/valid=true였고 High 이상 실패, ignore 없음, 수정본 없는 항목도 포함하는 기존 정책을 유지했다.

| 배포 이미지 | Critical | High | 판정 |
| --- | ---: | ---: | --- |
| 앱 local-dirty | 0 | 0 | high gate 통과 |
| Nginx 1.30.5-alpine | 0 | 5 | 실패 |
| PostgreSQL 16.4-alpine | 6 | 65 | 실패 |
| Redis 7.4.2-alpine | 12 | 51 | 실패 |
| Kafka 3.9.0 | 10 | 109 | 실패 |

앱에도 Medium 이하 매칭이 남는다. 표의 숫자는 패키지별 매칭 수이며 독립 CVE 수나 실제 공격 경로 수가 아니다. 검사 exit 2는 “검사 완료 후 정책 실패”이며 앞서 Docker 장애 때의 exit 125/빈 보고서와 구분한다.

### 8.2 공식 패치 후보도 검사한 결과

| 후보 | Critical | High | 판정 |
| --- | ---: | ---: | --- |
| Nginx 1.30.5 Debian | 18 | 115 | 실패 |
| PostgreSQL 16.15 bookworm | 28 | 105 | 실패 |
| Redis 7.4.11 bookworm | 8 | 63 | 실패 |
| Kafka 3.9.2 | 15 | 108 | 실패 |
| Nginx 1.30.5 Alpine slim | 0 | 2 | 실패 |
| PostgreSQL 16.15 Alpine 3.24 | 0 | 1 | 실패 |
| Redis 7.4.11 Alpine | 0 | 7 | 실패 |

일곱 공식 후보는 검사만 수행했고 EC2에 적용하지 않았다. 이후 두 별도 보완 후보의 build/검사 결과는 아래 8.3절을 따른다. 최신 공식 이미지로 바꾸는 것만으로 현재 정책을 통과하지 못했다.

남은 작업이 단순 버전 숫자 변경으로 끝나지 않는 이유는 다음과 같다.

- Nginx의 pcre2, Redis의 OpenSSL처럼 보고서에 수정 버전이 제시된 OS 패키지가 있다. 실제 패치 이미지에서 수정 여부와 기능을 확인해야 한다.
- PostgreSQL Alpine에 남은 zlib 항목은 검사 당시 보고서에 수정 버전이 없었다. 실제 호출 경로·공식 수정 상태·완화책을 검토해야 하며 경고를 그냥 지울 근거는 없다.
- Kafka는 기반 OS뿐 아니라 내부 Netty 등 Java JAR에도 매칭이 남는다. OS만 갱신하거나 JAR 하나를 임의 교체해 호환성을 가정할 수 없다.
- Debian의 배포판 판단과 scanner 심각도가 다른 항목도 있다. 모든 결과를 오탐으로 일괄 분류하지 않았다.

상세 CVE·공식 근거·digest·원본 보고서 hash는 [이미지 검사 기록](STAGE_14_IMAGE_SCAN.md)에 있다. 이 절은 당시 결과 요약이며 새 취약점 DB로 재검사한 결과가 아니다.

### 8.3 이전 결과: 수정 가능한 패키지 보완

후속 작업에서 [Nginx·Redis 후보 Dockerfile](../deploy/images/README.md)을 작성하고 build/취약점 검사까지 수행했다. Nginx slim의 pcre2는 10.49-r0로, Redis의 libcrypto3/libssl3는 3.3.7-r2로 정확한 공식 수정 revision을 설치했다. Nginx의 pcre2 High 1매칭과 Redis의 OpenSSL High 6매칭은 제거됐고, 각각 Critical 0 / High 1(zlib)로 gate 실패가 유지된다.

추가 공식 조회에서는 zlib CVE-2026-85091을 해결하는 upstream 커밋을 확인했다. “보고서에 수정 버전 없음”을 “수정 코드 없음”으로 해석하지 않는다. Alpine stable 패키지의 해당 backport는 확인하지 못해 패키징/검증이 다음 작업이다. Kafka도 공식 3.9.2 source의 Java 의존성이 오래된 매칭 버전과 일치하므로 OS/JRE와 라이브러리를 함께 보완해야 한다. [공식 zlib 수정](https://github.com/madler/zlib/commit/df84af25dc1942490e1d1c899a07619152a46148)

후보 build/검사는 개발 PC에서 수행했고 원본은 Git 제외 `build/stage14-evidence/20261005-os-patches/`에 보존했다. EC2 교체·데이터 연결·서비스 통합 테스트·전체 회귀·정책 예외는 수행하지 않았다.

### 8.4 이전 결과: zlib backport·Kafka 4.2.2 보완 — 2026-10-05

이전 후보에서 남았던 zlib와 Kafka 의존성을 후속으로 보완했다. 아래는 개발 PC의 **후보 이미지** 결과이며 현재 EC2 실행 이미지의 새 판정이 아니다.

| 현재 후보 | 작성한 보완 | 검사 결과 C/H/M/L | 빠른 확인 / 아직 안 한 것 |
| --- | --- | --- | --- |
| Nginx 1.30.5 | pcre2 10.49-r0 + fds-zlib 1.3.2-r0 backport | 0 / 0 / 3 / 0 | zlib 회귀·build 성공 / 실제 proxy·서비스 호환성 미확인 |
| Redis 7.4.11 | OpenSSL 3.3.7-r2 + 같은 zlib backport | 0 / 0 / 3 / 2 | zlib 회귀·build 성공 / 기존 AOF·서비스 호환성 미확인 |
| PostgreSQL 16.15 | 같은 zlib backport | 0 / 0 / 3 / 0 | zlib 회귀·build 성공 / 기존 데이터·collation·복귀 미확인 |
| Kafka 4.2.2 | Temurin 21 Noble·Jetty 12.0.38·Jackson 2.21.7 계열·SLF4J2/Log4j2 정렬 | 0 / 0 / 71 / 16 | strict build·오프라인 라이브러리/압축·CLI 성공 / broker 기동·3.9 KRaft 데이터·앱 경로 미확인 |

C/H/M/L은 Grype 매칭의 Critical/High/Medium/Low 수이며 독립 CVE 개수나 실제 공격 가능성의 측정값이 아니다. Kafka에는 Negligible 3매칭도 있다. 동일한 빈 ignore/only-fixed=false/high gate에서 후보 4개 모두 exit 0이었다. 검사 DB와 config/archive/report의 정확한 hash는 [원본 검사 기록](STAGE_14_IMAGE_SCAN.md), 선택한 태그는 [manifest](../deploy/candidate-images.json)에 있다. 이번 문서 작성 때 새로 스캔한 결과가 아니다.

zlib는 업스트림 patch·자체 Linux 보완·APK 소유권과 서명 검증을 유지했고, 원본 nonblocking 회귀 실패/수정본 성공 및 upstream make check를 확인했다. 다만 `fds-zlib`라는 자체 패키지명이 vendor advisory/CPE 매칭의 사각지대를 만들 수 있으므로 High 0만으로 수정의 정확성·전체 보안을 증명하지 않는다. 공식 패치/수동 advisory 추적·향후 vendor 패키지 복귀 책임을 인수해야 한다.

Kafka는 3.9.2의 OS/JRE-only 보완에서 C/H 1/20, Java 정렬 후 0/2가 남았다. Jetty 9.4의 공개 수정 artifact/지원 종료 문제 때문에 별도 4.2.2 후보로 진행했다. Jetty의 SLF4J2와 원본 legacy binding 불일치는 첫 빠른 확인에서 발견해 API/binding을 함께 보완했다. strict lock/checksum·29개 JAR inventory·라이선스 보존은 확인했지만 최초 HTTPS checksum은 독립 서명 검증이 아니다. 재배포 라이선스와 major 전환 호환성 인수는 남아 있다. 이전 후보/실패 증거는 보존한다.

### 8.5 이전 결과: 로컬 배포 구성 연결·교체 계획 — 2026-10-05

- 별도 override는 후보 4개 이미지와 `pull_policy: never`만 바꾼다. 기존 Compose/앱·포트·secrets·volume·cluster ID/정적 quorum·features는 유지한다. 기존 EC2 env나 앱 client/Testcontainers 설정은 바꾸지 않았다.
- 실제 Desktop preflight는 4개 태그 ID/플랫폼과 archive·보고서 hash, 보고서 config/DB valid/Critical·High 0을 대조해 통과했다. 태그는 mutable이므로 “immutable registry 배포 참조 확정”과 구분한다. Desktop index·Linux manifest·config ID를 혼동하지 않으며 EC2 load 후 식별 대조는 아직 안 했다.
- example env와 메모리 가짜 설정만으로 base/override Compose를 파싱했다. image/pull 외 설정 일치, 필수 앱 참조·cluster ID 누락 거부를 확인했다. 실제 비밀값 조회·컨테이너 기동은 하지 않았다.
- 빠른 단위 확인은 정상/태그 변경/다른 플랫폼/이미지 없음/hash 불일치/report config 불일치/High 경고/DB invalid의 8개를 통과했다. PowerShell parser 오류 0이었다. 앱 통합/전체 회귀를 실행한 것이 아니다.
- 교체·복귀 계획은 작성했지만 백업 생성·격리 사본 복원·rollback을 실행하지 않았다. override 제거는 구성 선택 복귀일 뿐 데이터 rollback이 아니다. 새 기록/metadata 변경 후 단순 구버전 태그 복귀가 안전하다고 가정하지 않는다.

### 8.6 현재 보안 판정 — clean 앱·동일 새 DB, 실제 검사 2026-10-20

이 문서 상단의 clean 앱·최종 5개 후보가 현재 로컬 판정이다. 10월 5일·15일·19일 표는 해당 이미지/DB/정책 조합의 이력으로 유지한다. 최초 Boot 4 앱 C/H=3/5 실패·같은 계열 패치와 20일 clean 앱 재빌드·혼합 DB 차단/동일 새 DB 검사까지 함께 기록한다. 보고서·archive hash와 Linux manifest/config/Desktop index 구분은 [최신 검사 기록](STAGE_14_IMAGE_SCAN.md)을 따른다. 이전 EC2 격리 인수가 새 앱·OpenSSL·LZ4 후보를 검증한 것은 아니다.

## 9. 앞으로 진행할 순서와 각 작업의 완료 기준

아래 A~F는 기존 진행 묶음의 종료 결과다. clean 출처·전달/검사, 격리 선택 인수, 7거래 snapshot 복귀 범위 확인, 원본 교체/활성화/최소 인수와 운영·복습 연결을 마쳤다. 기존 833개 XML/코드 CI/20일 high gate와 동일 후보 인수를 활용해 추가 EC2 POST·10분 warmup·전체 테스트/scan을 반복하지 않았다. 공개 재배포·법률/상시 운영 인수는 별도 범위다.

### A. 최종 후보 유지보수·고지 경계 연결 완료

새 5개 후보와 [유지보수 기준](CANDIDATE_MAINTENANCE.md)의 자체 패치/JAR 추적·수동 advisory 매핑·공식 이미지 복귀 조건을 연결했다. 최종 Kafka inventory는 30 JAR이고 10월 5일 선택 archive의 29 JAR/30개 고지 파일 확인은 별도 역사다. 현재 recipe의 고지/출처 보존을 검토했지만 최종 archive 5개 전체 고지를 다시 검사하거나 OS/JRE/JAR의 전체 법률 검토를 한 것은 아니다. Redis 조건 선택·공개 이미지 재배포·상용 이용 승인은 하지 않는다.

완료 기준은 서비스별 후보와 고정 digest, 해결한 항목, 남은 항목의 근거가 정리되는 것이다. 현재 정책에서 Critical/High가 남으면 gate 실패를 유지한다. 예외가 필요하다면 대상·도달 가능성·완화책·근거·승인·만료일을 명시하는 별도 결정을 남겨야 하며, 지금 승인된 예외는 없다.

### B. 새 수정 소스의 clean 출처·최종 이미지 연결·로컬 전달 묶음 완료

이전 `758726d`/receipt/묶음과 새 Boot 4/OpenSSL/LZ4 후보를 구분한다. 새 앱은 원격 푸시·CI 성공 코드 `c382011`의 git archive로 별도 빌드했고 기존 local-dirty 재태그가 아니다. 배포 설정 `b9fe7dd`와 묶음 실제 설정 6개 일치의 별도 source receipt도 완료했다. 전체 SHA·입력/이미지/묶음 hash는 상단·연결 문서를 따른다. 이전 archive/실패 보고서는 그대로 보존한다.

로컬 완료 기준인 소스·설정·이미지/증거 식별과 새 묶음을 확보했다. 앱 소스 커밋과 설정 source receipt 커밋을 구분하고 native ID/config/Desktop index·같은 DB 판정을 대조한다. 이는 서명된 provenance나 EC2 배포 인수가 아니며 비밀·Git 제외 증거는 커밋에 넣지 않는다.

### C. 격리 호환성·복귀 범위 확인과 원본 적용/최소 인수 완료

새 최종 후보의 격리 정상/중복·FDS 빈도/이력 준비 후 완료·DLT·정상 재시작과 기존 7거래 snapshot의 구버전 사본 기동/선택 조회 근거를 확보했다. 21일에는 중지된 현재 원본의 6개 volume/설정·연결 기록 77M snapshot(11개 checksum OK)을 보존하고, 고정 이미지·기존 volume/secret/cluster ID·loopback/비활성 설정을 검증한 staging에서 원본을 실제 교체했다. 처리 활성화 뒤 새 동일 1,000원 두 요청으로 총 8거래·해당 UUID 1건·잔액 983000/17000·source 11/DLT 0·group 11/11·lag 0을 확인했다.

현재 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`과 `-p fds-demo`다. [교체 기록](DEPLOYMENT_REPLACEMENT.md), [격리 인수](DEPLOYMENT_ACCEPTANCE.md), [진행 기록](PROGRESS.md)을 따른다. 원본 6개 volume을 그대로 재사용했고 다른 사본 3개는 마지막 확인에서 중지 상태다. Kafka finalized metadata.version=3.9-IV0/kraft.version=0을 유지했으며 feature 승격/format이나 사본 데이터 복사는 하지 않았다.

원본의 이번 거래 FDS는 초기 이력 부족 FAILED이고 격리 최종 후보의 warmup 뒤 COMPLETED와 구분한다. 선택 데이터·기동 성공이 libc/collation의 모든 차이·전체 데이터·모든 장애의 전수 검증은 아니다. 교체 직전 SQL을 직접 수집하지 않았으므로 기동 후 7거래 관측과 과거 기록 일치를 교체 직전 전수 무손실 비교로 확대하지 않는다. 새 요청의 SQL 전후·소비 결과는 별도로 확인했다.

복귀 근거는 기존 보관 자료의 7거래 snapshot을 별도 구버전 프로젝트에서 기동한 범위이며, 현재 8거래의 무손실 live downgrade를 재현한 것이 아니다. 현재 77M/기존 외부 백업에 이번 신규 거래까지 포함됐다고 표현하지 않고 기존 설정·이미지·백업을 보존한다. 실패 시 구버전 태그만 붙여 재기동하지 않는다.

### D. 수동 운영·보관·중지 기준 문서화 완료

[운영 기준](STAGE_14_OPERATIONS.md)에 기존 복구 자료 보존·삭제 전 별도 대상/대체 복원 검토·현재 JSON의 재개/중지·관측/장애 대응을 정리했다. 숫자 백업 주기/보관 기간·예산 알림·S3 lifecycle·삭제 시점은 임의 확정하지 않았고 AWS 자동 설정도 하지 않았다. 이는 개인 데모의 수동 최소 기준이며 운영 자동화 완료가 아니다.

브라우저·SSM 터널 종료나 Compose stop은 EC2 인스턴스 중지가 아니다. 이번 문서 작성 시점에는 현재 AWS 실행 상태·요금·크레딧 잔액을 재조회하지 않았다. 과거 크레딧 $128.25/약 65일 표시는 당시 값이며 지금 잔액으로 사용하지 않는다.

독립 서버에서의 전체 복구, 상시 백업 자동화, Redis/Kafka까지 일관된 재해 복구가 추가로 필요하다면 범위를 정한다. 현재 수행한 동일 서버 DB 복원보다 큰 범위이므로 완료했다고 표시하거나 무조건 추가 구현하지 않는다.

### E. 확보한 최종 검증 근거 연결 완료

최종 패치의 로컬 JUnit XML 90개 클래스·833개(실패/오류/건너뜀 0), 정확한 코드 커밋의 원격 CI, 최종 5개 이미지의 같은 새 DB high gate 통과를 확보했다. 로컬 최종 전체 명령의 종료 코드/완전한 로그/시간이 없는 제한을 숨기거나 서로 다른 회차 결과를 합치지 않는다. 앱 이미지 build·XML·보안 gate·EC2 인수는 서로 다른 증거다.

동일 최종 후보의 Kafka 4.2.2 격리 FDS/빈도/DLT/재시작, 원본의 인증 HTTP·정상/중복·선택 데이터와 metadata, 기존 7거래 snapshot의 복귀 범위를 종료 문서에 연결한다. 추가 전체 테스트/scan·EC2 POST/재시작은 요구하지 않으며 코드/구성 변경으로 근거가 무효화될 때만 재검증 범위를 정한다. 과거 PC 터널 익명 health와 SSM 내 인증 API를 구분하고 PC 터널 인증 API를 이번에 재실행했다고 쓰지 않는다.

항목별 기대값·실제 결과·실패/보완·한계를 기존 인수 기록과 [면접 복습](STAGE_14_REVIEW.md)에 연결했다. 누락된 최종 로컬 exit를 추정하거나 문서 작업 때문에 전체 검증을 다시 실행하지 않았다.

### F. 단계 복습·현재 상태·인수인계 정리 완료

종료 결과를 진행 기록·README·프로젝트 개요·인수인계에 반영하고 [복습 문서](STAGE_14_REVIEW.md)를 작성했다. 단일 EC2/SSM·secrets·health/readiness·데이터/백업·복귀·보안 수정의 대안/이유와 예상 면접 질문 11개·답변·꼬리 질문·1~2분 설명을 포함한다.

다음은 15단계 포트폴리오 README·구조도·대표 장애 사례·재현 자료 정리이며 아직 착수하지 않았다. 새 기능이나 대형 프런트엔드를 미리 추가하지 않는다.

## 10. 다음 작업 때 읽을 문서와 보존할 자료

처음에는 [README](../README.md) → [작업 규칙](../AGENTS.md) → [프로젝트 개요](PROJECT_OVERVIEW.md) → [진행 상태](PROGRESS.md) → [설계 결정](DECISIONS.md) → [API 명세](API_SPEC.md)를 읽는다. 14단계 재개 시에는 이 문서와 [이미지 검사](STAGE_14_IMAGE_SCAN.md), [배포 절차](EC2_DEPLOYMENT.md)를 함께 확인한다.

| 위치 | 보존 목적 |
| --- | --- |
| PC `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0` | 현재 Boot 4 공개 입력·최종 JUnit XML·처음 실패 앱/최종 패치 앱·새 Kafka archive·동일 DB scan 보고서·combined summary |
| PC `build/stage14-evidence/20261004-f11b72d8/` | 앱 archive·실패 자료·완료 검사 원본 보고서 |
| PC `build/stage14-evidence/20261005-os-patches/` | Nginx/Redis 보완 후보 archive·검사 보고서 |
| PC `build/stage14-evidence/20261005-zlib-backport/` | 최신 Nginx/Redis/PG backport archive·검사 보고서 |
| PC `build/stage14-evidence/20261005-kafka-os-jre/`·`20261005-kafka-java/` | 이전 Kafka 후보와 실패 gate의 근거; 삭제하지 않음 |
| PC `build/stage14-evidence/20261005-kafka4/` | 최신 4.2.2 보완 후보 archive·검사 보고서 |
| PC `build/stage14-evidence/20261005-clean-app-e1f1a33b/` | 새 clean 앱의 커밋 입력 tar/격리 context·Docker archive·새 검사 보고서 |
| PC `build/deployment/candidate-*/` | 새 이미지 5개 전달 후보·파일별 checksum·manifest; 이전 출력도 보존 |
| PC `build/deployment/20261004-192842-3f5dd84d/` | 최초 배포 전달 묶음 |
| PC Docker volume `fds-stage14-grype-db-f11b72d8` | 검사 도구 DB 캐시; 서비스 DB 아님 |
| EC2 `/var/backups/fds-demo-QUkBjWqu/` | 원본 DB 백업 |
| EC2 `/var/backups/fds-s3-verify-2yHvmZRQ/` | S3 재다운로드 검증본 |
| EC2 DB `fds_restore_20261004123101` | 복원 시험 결과 |
| 비공개 S3의 위 backups 객체 | EC2 외부 백업 |

**PC의 `build/` 증거는 Git에서 제외되며 `clean`으로 삭제될 수 있다. 다음 전체 빌드 전에 별도 위치에 보존하고 hash를 확인해야 한다.** 이번 문서 작업에서는 파일을 이동·삭제하지 않았다. 다른 PC에서 Git 문서를 받아도 이미지 archive·보고서 원본·토큰·DB 데이터·AWS 로그인은 자동 전달되지 않는다.

기존 배포 DB를 처음부터 다시 만들거나 Topic을 삭제·재생성하지 않는다. 최종 확인 수치는 재개 시의 읽기 전용 조회와 비교하며, 이후 발생한 정상 거래·TTL 정리를 무조건 장애로 판단하지 않는다.

## 11. 최초 문서 정리와 후속 보완의 검증 범위

기존 사용자 실행 결과·진행 기록·배포 Compose/Nginx·이미지 검사 기록을 대조해 작성했다. README와 현재 진행 요약의 오래된 “첫 기동 대기” 표시는 실제 완료 상태에 맞췄다. 과거 날짜별 기록은 당시 상황을 보존하고 현재 요약과 구분한다.

최초 문서 정리에서는 `git diff --check`와 관련 문서 8개의 상대 파일 링크 203개/누락 0개를 확인했다. 당시 앱 코드·이미지·EC2·DB·S3·보안 예외 정책 변경이나 통합 테스트·전체 빌드는 수행하지 않았다.

후속 보안 보완에서는 8.3절의 Nginx/Redis 후보 build·취약점 검사를 수행했다. 문서 동기화 뒤 `git diff --check` 및 관련 문서 9개 상대 파일 링크 219개/누락 0개를 확인했다. 외부 URL 응답이나 Markdown anchor 자동 검증은 포함하지 않는다. EC2 적용·서비스 통합 테스트·전체 회귀·보안 정책 예외는 여전히 미실행이며 [진행 상태](PROGRESS.md)에 실제 결과를 기록했다.

2026-10-05 이번 상태 통합에서는 8.4~8.5의 기존 build/scan·구성/preflight/빠른 단위 확인 결과를 문서로 정리하고 완료표·파일 역할·후속 순서·증거 보존 위치를 갱신했다. 문서 확인만 수행하며 앱 코드/설정·이미지·EC2·데이터는 바꾸지 않는다. 14단계 종료/복습 문서는 아직 완료하지 않았고 커밋/푸시도 이 요청에 포함하지 않는다.

이번 문서 검증은 변경 문서 4개의 상대 파일 링크 188개/누락 0과 `git diff --check` 통과다. 외부 URL 응답/Markdown anchor 자동 검증은 포함하지 않는다. build/scan·빠른 단위 테스트·통합/전체 회귀는 이번에 재실행하지 않았다.
