# 14단계 격리 사본 검증

## 현재 인수 판정 — 2026-10-21

**합의한 개인 비공개 단일 EC2/SSM 데모의 14단계 구현·인수와 문서 마무리를 완료했다.** 같은 최종 후보의 native 이미지 대조·격리 FDS/빈도/DLT·정상 재기동, 별도 구버전 사본의 선택 복원, 원본 교체와 정상/중복 최소 인수의 증거를 구분해 보존한다. [수동 운영·보관 기준](STAGE_14_OPERATIONS.md)과 [단계 복습·면접 질문](STAGE_14_REVIEW.md)을 연결하며 문서 마무리를 위해 추가 EC2 POST·전체 테스트·scan·AWS 변경을 실행하지 않았다.

현재 원본은 8거래·잔액 983000/17000·Alert 1건이고, 교체 전 77M snapshot과 검증된 기존 외부 백업은 7거래 경계다. 최신 쓰기 무손실 downgrade·독립 호스트 DR·공개 배포·법적 적합성 승인은 완료 범위가 아니다. 서버는 마지막 사용자 출력에서 실행 중이며, 보관 숫자/삭제·예산 알림/lifecycle은 새로 확정하거나 실행하지 않았다. 현재 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`, 프로젝트는 `fds-demo`다.

## 원본·격리 인수의 관측 이력

아래 날짜·시각별 “다음/대기/미완료”는 해당 관측 당시의 기록이다. 현재 판정은 위 요약을 우선하며 최초 실패·안내 정정·제한을 삭제하지 않는다.

원본 정상/중복 최소 인수 통과(2026-10-21 UTC 06:18:45): 동일 1,000원 두 POST 모두 202 뒤 거래 7→8/UUID 1·실제 8/source 1→target 2/금액 1000/COMPLETED, 잔액 984000·16000→983000·17000으로 한 번만 이동했다. source 9→11/DLT 0, settlement partition 0 committed/end 11/11·lag 0/나머지 end 0이다. Alert 총 1/신규 0/FDS 작업 0이며 FDS는 초기 이력 부족 FAILED·시도 1·nextRetry=null이다. 격리 환경 warmup 뒤 FDS 완료와 구분한다. Consumer RUNNING·집계/복구 true·복구 스캔 COMPLETED(last 06:18:37.077009317Z)·FDS PENDING 0/알림 PENDING 1·알림 false다. 원본 교체와 최소 인수는 완료했고 추가 EC2 POST/10분 warmup/전체 suite를 반복하지 않는다. 현재 원본 8거래와 교체 직전 77M/기존 외부 백업 7거래 경계를 구분하며 운영정책/고지·복습/인계·14단계 전체 완료는 남는다. 운영 기준은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/프로젝트 `fds-demo`다. 아래 발행 대기는 이전 이력이다.

원본 처리 활성화 확인(2026-10-21 UTC06:05:38): 앱만 재생성/Started 뒤 readiness/info200/UP·Consumer RUNNING·FDS집계/복구true·알림/dispatchfalse, FDS PENDING0/알림 PENDING1을 확인했다. recovery NEVER_RUN은 첫 스캔 미실행이며 복구 성공/오류로 확대하지 않는다. 다음은 새UUID/동일1000원2POST·DB1거래/잔액1회변경 최소 인수다. 아직 발행 결과는 없고 직전 DB/Kafka/실제설정 확인·자동POST재시도 금지·GET bounded조회로 진행한다. 저장소/Nginx/metadata·알림false를 유지하며 전체/10분warmup검증을 반복하지 않는다. 아래 활성화대기는 이전 이력이다.

원본 선택 관측 완료(2026-10-21 UTC05:51:53): 계좌2·잔액984000/16000·거래7·Alert1·V1~V6/기존거래7의 양쪽COMPLETED가 과거원본 관측과 일치했다. Redis AOF/loading/rewrite/write정상, Kafka finalized3.9-IV0/kraft0·기존TopicId/3partition·earliest/latest source9/0/0·DLT0/0/0, 다른3개사본중지를 확인했다. 교체직전SQL전수비교/격리14거래복사가 아니며 end9를 현재메시지9개로 설명하지 않는다. 다음은 Consumer/FDS집계/복구3개만true로 앱 단독 재생성하고 알림/수동4개false·저장소/Nginx/metadata를 유지하는 일이다. 활성화/새POST결과와14단계전체완료는 아직이다. 아래 선택조회 대기는 이전 이력이다.

원본 적용 후 비활성 웹 준비(2026-10-21 UTC05:46:58): 원본의77M 일관 snapshot/별도 staging 검사 뒤 `fds-demo`5개를 승인 새 이미지로 재생성·기동했다. health·인증 readiness/info 모두200/UP, Consumer/FDS/복구/알림 비활성·FDS PENDING0/알림 PENDING1, loopback8080을 확인했다. 이는 아래 격리 사본 인수와 별도 원본 실행 결과다. 원본6volume·설정/backup은 보존했지만 내부 저장소 시작 쓰기까지 없다는 뜻은 아니다. 다음은 원본 선택 DB/Redis/Kafka 기동 후 관측과 처리 활성화/최소 인수이며 아직 결과는 없다. 교체 직전 SQL 기준값이 없어 과거 원본7거래 대조를 교체 직전 전수 일치로 확대하지 않으며 사본14거래를 요구/복사하지 않는다. 운영 파일은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`, 프로젝트 `fds-demo`다. 14단계 전체 완료는 아직이며 아래 원본 미기동 문구는 이전 이력이다.

원본 적용 승인(2026-10-21): 사용자 요청으로 검증한 후보를 `fds-demo`에 적용하는 작업을 진행한다. 이는 격리 인수 결과와 별도 실행 기록이며 원본의 실제 이미지/mount/설정 metadata 조회부터 시작한다. 아직 원본 설정/이미지 교체·기동은 하지 않았다. 원본 데이터·백업을 보존하고 사본14거래를 복사하지 않으며 metadata승격·재format·실제Slack·외부공개 확대는 포함하지 않는다. 아래 승인 대기 문구는 이전 시점의 이력이다.

복귀 파일 확인 완료(2026-10-21): 네 프로젝트20개 모두 Exited를 확인한 뒤 교체 전 데이터4개·설정archive·이미지목록·구버전이미지archive 총7개를 읽기 전용으로 대조해 모두 보관 checksum OK·600/root:root를 확인했다. 보관 디렉터리2개의 realpath/비링크/700/root 조건도 통과했고 marker는 `ROLLBACK_BACKUP_CHECKS_COLLECTED`다. 실제 비밀/내용 출력·추출·기동·재복원·재load는 하지 않았다. 같은 자료의 기존7거래 스냅샷 선택 복원 근거를 활용할 수 있지만 새 후보14거래 쓰기의 무손실 downgrade나 오늘 새 복원 성공은 아니다. 다음은 원본 교체 여부 선택이며 아직 승인/실행하지 않았다. 정확한 파일 크기는 [현재 기록](PROGRESS.md)을 따른다. 아래 대기 문구는 각 이전 관측 시점의 이력이다.

최신 정상 재시작 결과(2026-10-20 UTC13:14:31): 새 Nginx 시작 뒤 익명health·인증readiness/info 모두200·UP이다. Redis 중지전후 count7/started1792500333149, DB거래14/Alert3/잔액977000·23000과 거래14 이체/FDS COMPLETED가 유지됐다. source18/0/0·DLT1/0/0·group18/18 lag0, finalized metadata3.9-IV0/kraft0(epoch54057), Consumer RUNNING·집계/복구true·복구스캔COMPLETED·FDS PENDING0/알림 PENDING3·알림false도 확인했다. app은 Docker healthcheck가 없으므로 running과실제HTTP로 판정했다. 전체재시작·새POST·코드/이미지변경은 반복하지 않았다. 새 후보의 대표 기능·정상 재시작 선택 인수는 완료이나 원본교체/무손실downgrade/14단계완료는 아니다. 아래 부분진행/대기 문구는 각 이전 관측 시점의 이력이다.

재시작 안내 정정(2026-10-20): 중지 전 Redis count7/started1792500333149, 새5개 stop, 저장소3개 Healthy 뒤 앱 `running NONE`을 확인했다. app에는 Docker healthcheck가 없는데 에이전트 대기가 Healthy를 요구해 timeout이 났고 Nginx/이후 비교는 미실행이다. NONE을 앱 장애로 단정하거나 과거 Compose 진행 표시를 Docker healthcheck 존재 근거로 쓰지 않는다. 현재 앱 running 확인 후 새 Nginx만 시작하고 HTTP health·인증 readiness/info 및 기록한 Redis 전후/DB14·Alert3·잔액977000/23000/Kafka source18·DLT1·group18·finalized metadata3.9/kraft0을 비교한다. 아직 후속 결과는 없으며 전체재시작/Compose재생성·healthcheck구현/재빌드·새POST로 확대하지 않는다.

최신 FDS 완료 결과(2026-10-20 UTC13:00:21): 끝번호8 요청202/조회200, 거래14의 이체/FDS COMPLETED·failureCode=null·시도1·신규경고0, SQL 거래총14·경고총3·잔액977000/23000, group18/18·lag0을 확인했다. info는 Consumer RUNNING·집계/복구true·복구스캔COMPLETED·FDS PENDING0/알림 PENDING3·알림false다. 동일 Redis started와610초 경과 검사 뒤 새 거래의 결과이며 과거FAILED 재평가가 아니다. 다음은 새 프로젝트5개만 정상 stop/start해 DB·중지전후 Redis·Kafka offset/metadata 및 실제 활성화 설정 보존을 확인하는 일이다. 아직 결과는 없다. 기본Compose 재생성/구버전helper/원본기동/metadata승격/실제Slack은 하지 않는다. 아래 대기 문구는 각 이전 관측 시점의 이력이다.

후속 DLT 결과(2026-10-20 UTC12:54:39): 새 사본의 끝번호7·1000000.00 단일 POST202 뒤 조회200/UNKNOWN·transferId=null·MESSAGE/INSUFFICIENT_BALANCE를 확인했다. 실패요청 거래0·전체13·Alert3·잔액978000/22000 불변, 동일 source partition0 offset16의 FINAL_FAILURE/FAILED·DLT_PUBLISHED/SENT 감사 시도1, source17/DLT1 및 group17/17·lag0이다. Redis started1792500333149도 유지됐다. 다음은 끝번호8의 정상1000.00 새 요청으로 started+610초(UTC12:55:43.149) 이후 FDS 완료를 확인하는 일이며 아직 발행 결과는 없다. WAIT_SECONDS만 나오면 대기 뒤 재실행할 수 있지만202 이후 전체재실행은 하지 않는다. 아래 빈도 결과와 과거 경로 명령은 각 이전 관측 시점의 이력이다.

최신 결과(2026-10-20 UTC12:49:56): 새 사본 `fds-acceptance-qcnwbng3`의 서로 다른1000.00 요청5개 모두202, source committed/end16/16·lag0, 거래13·잔액978000/22000을 확인했다. 거래12/13에 HIGH_FREQUENCY 관측5/6·임계5·PT5M·WARMING_UP 경고가 저장돼 Alert총3이며 이체는COMPLETED/전체FDS는이력부족FAILED다. Redis started1792500333149 / UTC12:45:33.149 유지, 복구스캔COMPLETED·FDS PENDING0/알림 PENDING3·알림false다. 다음은 끝번호7의1000000.00 잔액부족 요청을 한 번 발행해 DLT/감사/ACK·잔액 불변을 확인하고, 실제10분 관측 뒤 끝번호8의 정상 새 거래로 FDS 완료를 확인하는 일이다. 아직 후속 발행 결과는 없다. 아래 하드코딩 명령은 과거 사본 이력으로 실행하지 않으며 [최신 진행](PROGRESS.md)·[인수인계](CLAUDE_HANDOFF.md)의 새 경로/요청ID를 우선한다.

2026-10-20 후속: [새 clean 앱/전달 묶음](CANDIDATE_BUNDLE.md)과 [갱신 DB의 5개 이미지 gate](STAGE_14_IMAGE_SCAN.md), 코드 커밋의 원격 CI는 통과했다. **아래 하드코딩된 경로·이미지·기준값은 과거 사본의 실행 이력이며 새 후보를 기동하는 명령이 아니다.** 새 사본 `/opt/fds-acceptance-qCnwbng3`의 전달/native 식별·파일/격리 config、Kafka 권한 보완·저장소/선택 데이터・비활성 웹/인증 조회와 처리 활성화까지 통과했다. 실제 기본 파일/원본/저장소는 변경하지 않았다. 이어 requestId `fd500014-0020-4000-8000-000000000001`의 동일1000.00 두 POST 모두202, source partition0 group committed/end11/11·lag0·DB거래8 한 건/총8·잔액983000/17000·Alert총1을 확인했다. 거래8의 FDS는 초기 이력 부족 FAILED이며 이체는COMPLETED다. Redis started1792500333149 / UTC12:45:33.149Z, info12:45:35에서 Consumer RUNNING·FDS집계/복구true·복구COMPLETED·알림false·backlog FDS0/알림1이다. 다음은 새 요청 끝번호2~6의1000.00 이체5개로 빈도 경고를 확인한 뒤 실제10분 관측 후 신규 거래의 FDS 완료를 검증하는 일이다. 아직 후속 결과는 없다. 원본/기존 volume 재사용·구버전 helper 호출·POST전체재실행·실제Slack·metadata승격은 하지 않는다. 상세 값/보장 한계는 [현재 결과](PROGRESS.md)를 우선한다.

복원 권한 주의(2026-10-20 실제 실패): 새 사본 `/opt/fds-acceptance-qCnwbng3`의 Kafka bind 루트 두 개가 700/root:root로 남아 UID 1000의 meta.properties 읽기가 AccessDeniedException으로 실패했다. metadata 파일은 644/1000:1000으로 읽을 수 있지만 부모 디렉터리를 통과하지 못했다. archive 옵션/파일 존재/Compose 경로 일치만으로 복원 디렉터리의 UID와 mode까지 검증됐다고 보장하지 않는다. 기동 전 서비스 실행 UID와 실제 bind 루트 권한을 대조한다. 저장소를 정지한 뒤 **이 새 사본의 두 Kafka 디렉터리 소유자만 1000:1000으로 비재귀 변경하고 mode 700과 하위 파일을 유지**했다. 사용자 후속 stat에서 두 폴더 700/1000:1000·metadata 644/1000:1000 유지를 확인했고, 기존 컨테이너만 재시작해 PostgreSQL·Redis·Kafka 모두 running/healthy / CANDIDATE_STORES_READY를 확인했다. 데이터/metadata 기준값 인수는 다음이다. 원본/이전 사본에 적용하거나 재format·재귀 권한 변경으로 확대하지 않는다. [현재 결과](PROGRESS.md)를 우선한다.

최신 결과(2026-10-15): 후보 대표 기능과 별도 복원 사본의 구버전 저장소/앱/Nginx 기동·인증 조회·정상 중지는 선택 범위에서 통과했다. 로컬 전체 clean build도 819개/실패·오류·건너뜀 0이다. 다만 [최신 보안 검사](STAGE_14_IMAGE_SCAN.md)에서 5개 중 4개 high gate 실패이므로 원본 교체/단계 완료로 진행하지 않는다. 세 데이터 집합과 보고서는 모두 보존한다. 아래 명령은 실행 이력이며 보안 보완 없이 원본을 재개하거나 구버전/후보를 다시 적용하라는 안내가 아니다.

2026-10-15. 후보의 실제 이체·중복 방지에 이어 기존 컨테이너 재시작·readiness/info 200과 DB 잔액 983000.00/17000.00·거래 8건·Alert 1건 보존을 확인했다. Consumer RUNNING·FDS 집계/복구 true지만 Redis 계좌 1 키는 만료돼 새 관측이 필요하다. 오늘 스캔은 NEVER_RUN이며 전일 스캔 완료/committed-end 11/11과 구분한다. 다음은 대표 빈도 경고와 실제 10분 관측 후 새 거래의 FDS 완료 검증이다. [현재 진행](PROGRESS.md), [원본 보호·복귀 기준](DEPLOYMENT_REPLACEMENT.md)을 함께 따른다. 기존 전달 archive 안의 문서는 생성 시점 기록이며 새 기록이 우선한다.

## 준비한 파일

최신 분석(2026-10-14): 내부 기록에 commit offset 9, 빈 그룹 metadata, offset·그룹 삭제 표식이 남아 있다. 빈 그룹 시각 UTC 10월 4일 17:36:17.330에서 7일을 넘겨 10월 12일 06:41:07.638에 삭제됐다. 후보 기동 06:45:09.458보다 먼저이며, 실제 보존 설정/실행 이력과 함께 만료에 따른 삭제로 판단한다. 아래의 삭제 원인 미확정 기록은 이 조회 이전이다. 만료된 committed offset의 보존 성공을 주장하지 않는다. 다음은 현재 Topic 범위와 사본 DB 기준값 확인 후 남은 메시지 재소비의 멱등성 및 새 합성 이체/FDS 검증이며 원본은 계속 보존한다.

현재 재개 상태(2026-10-14): 두 프로젝트 5개씩 중지된 것을 확인한 뒤 후보 Kafka만 다시 기동했다. `KAFKA_READY`이나 `settlement`는 여전히 존재하지 않는다. 실제 offset 보존 10080분/확인 주기 600000ms는 이전 설정 로그로 확인했다. 다음은 내부 `__consumer_offsets` 기록의 commit/삭제 표식 조회이며 결과는 아직 대기다. `<DELETE>`는 tombstone이라는 증거지만 삭제 사유 자체를 입증하지는 않는다. compaction으로 오래된 기록이 없을 수도 있다. 업무 메시지는 디코딩하지 않으며 이전 웹 인수 이후 실제 이체·재소비를 실행하지 않았다. [공식 dump 도구 소스](https://raw.githubusercontent.com/apache/kafka/trunk/tools/src/main/java/org/apache/kafka/tools/DumpLogSegments.java)는 읽기 전용 log 처리와 offsets decoder/삭제 표식 출력을 설명한다.

- [격리 Compose](../compose.deploy.acceptance.yml): 사본 아래의 데이터/설정/secret만 bind하고 Nginx는 loopback 19080만 선택한다. `!override`로 원본 포트/volume의 병합을 막고 named volume 선언은 제거한다. 처리 기능 7개는 false, pull/restart는 금지다. 누락된 bind 경로를 자동 생성하지 않는다. [Compose merge](https://docs.docker.com/reference/compose-file/merge/)의 2.24.4 이상이 필요하다.
- [구버전 기준값 도구](../scripts/Run-DeploymentAcceptance.sh): root 전용 `/opt/fds-acceptance-XXXXXXXX`와 정상 복원 파일을 확인한다. resolved config는 Python 3으로 메모리에서 검증하고 전체 설정/실제 비밀은 출력하지 않는다. `stores-up`은 원본 5개 서비스 중지·기존 이미지 ID를 확인한 뒤 사본의 저장소 3개만 기동한다.

도구는 처음 구버전 기준값 수집에만 사용한다. 앱/Nginx 기동, candidate 적용, metadata 승격, 복원 자동 덮어쓰기 기능은 없다. 후보 단계에는 같은 격리 Compose를 마지막 override로 사용하되 별도로 후보 ID와 새 데이터 사본을 확인한다.

## EC2 실행 순서

새 도구 묶음은 원본 배포 폴더가 아닌 `/opt` 아래 새 root 전용 도구 폴더에 checksum을 확인하고 푼다. 예를 들어 도구 폴더가 `/opt/fds-acceptance-tools-XXXXXXXX`이면 다음처럼 실행한다. `XXXXXXXX`는 실제 추출 경로로 바꾼다. 기존 2026-10-05 후보 묶음에는 이 새 파일이 포함되지 않는다.

```bash
sudo bash /opt/fds-acceptance-tools-XXXXXXXX/scripts/Run-DeploymentAcceptance.sh /opt/fds-acceptance-kk6PL8oa config
sudo bash /opt/fds-acceptance-tools-XXXXXXXX/scripts/Run-DeploymentAcceptance.sh /opt/fds-acceptance-kk6PL8oa stores-up
sudo bash /opt/fds-acceptance-tools-XXXXXXXX/scripts/Run-DeploymentAcceptance.sh /opt/fds-acceptance-kk6PL8oa baseline
```

`config`는 구문과 격리 경계만 검사한다. `stores-up` 성공 표식은 `OLD_STORES_READY`, `baseline`의 마지막 표식은 `OLD_BASELINE_COLLECTED`다. 값의 예상 일치 여부는 별도로 판정하며 표식만으로 복원 인수를 완료하지 않는다. 실패하면 해당 출력부터 확인하고 후보 단계로 넘어가지 않는다.

상태 조회와 정상 중지는 같은 도구의 마지막 인수에 `status`, `stop`을 사용한다. 중지는 사본 프로젝트 전체에만 적용하고 파일/volume을 삭제하지 않는다.

## 일주일 뒤 다시 검증할 때의 기준

PostgreSQL의 마지막 잔액은 984,000.00 / 16,000.00, 거래 7건, Alert 1건, Flyway V1~V6 성공이다. 구버전 사본에서 이를 먼저 비교한다. Kafka는 Topic 설정과 earliest/latest offset, finalized features 및 `settlement` committed offset을 함께 수집한다. offset 리셋·재소비·Topic 삭제는 하지 않는다.

Redis 데이터는 기본 idle TTL 1시간이며 절대 만료 시각이 저장된다. 일주일 후 복원 기동에서는 과거 ZCARD=7 / started 값이 유지되지 않을 수 있다. ZCARD=0·HGET 없음·PTTL=-2가 나오면 과거 만료 시각과 비교해 TTL에 따른 정상 만료 여부를 판단한다. 이를 데이터 호환성 실패로 단정하거나 만료를 숨기려고 시계/TTL을 바꾸지 않는다. [프로젝트 집계 정책](FDS_AGGREGATION.md), [Redis 만료 동작](https://redis.io/docs/latest/commands/expire/)을 따른다. 후보에서의 AOF 읽기 및 새 합성 집계 검증은 별도로 남는다.

Kafka도 원본 Topic 7일/DLT 14일 및 크기 보존 조건이 있다. 재기동 뒤 log start offset/레코드 수가 바뀌면 보존 정책과 함께 해석한다. 최신 끝 offset 9/0/0은 10월 4일 관측값이며 committed offset을 뜻하지 않는다. 설정을 임의로 바꾸어 과거 메시지를 보존했다고 표현하지 않는다.

## 후보·복귀와 종료 검증

구버전 사본 기동 결과(UTC 2026-10-12 06:31:10): 저장소 3개 Healthy, DB 잔액/거래 7건/Alert 1건/V1~V6 일치, Redis ZCARD=0·started 없음·PTTL=-2, Kafka 원본 earliest 0/0/0·latest 9/0/0 및 DLT 모두 0이다. 기존 TopicId가 유지됐고 finalized `metadata.version=3.9-IV0`·`kraft.version=0`, settlement partition 0 committed/end 9/9·lag 0 및 active member 없음도 확인했다. 새 앱과 후보 broker를 기동한 결과는 아니다. 원본 `fds-demo`는 중지 상태로 유지한다.

구버전 기준값을 확인한 뒤 사본을 정상 중지하고 후보 검증을 진행한다. 후보가 기록한 데이터에 구버전 태그만 다시 붙이는 것을 복원으로 취급하지 않는다. 복귀 인수는 보존한 교체 전 archive를 **또 다른 새 경로**에 풀어 구버전으로 기동하고 기준값을 비교한다. 기존 원본/검증 사본/backup을 덮어쓰지 않는다.

### 후보 저장소 3개로 전환 — 기동·metadata 유지 통과

사용자 결과: 구버전 사본 정상 stop 뒤 후보 저장소 3개 Healthy, `CANDIDATE_STORES_READY`, finalized metadata.version=3.9-IV0/kraft.version=0 및 `CANDIDATE_METADATA_PRESERVED`를 확인했다. 새 broker가 4.2-IV1을 지원하는 것과 실제 finalized 승격을 구분한다. 실제 epoch는 48381이고 다른 표시된 feature도 모두 0이다. 앱/Nginx 및 후보 DB·그룹/offset 재비교는 다음 작업이다.

아래는 사용자 SSM 실행용이다. 기존 검증 사본만 정상 중지·재생성하며 원본 `fds-demo`를 시작하지 않는다. 전달한 payload checksum과 PostgreSQL/Redis/Kafka native ID를 먼저 대조하고 격리 override를 마지막으로 적용한다. 기동 뒤 finalized metadata/kraft 값을 구버전에서 관측한 값과 비교한다. 이 단계에서는 앱/Nginx를 기동하지 않으며 후보 저장소 기동이 앱/데이터 전체 인수는 아니다.

```bash
sudo bash -c '
set +x
set -euo pipefail
export FDS_ACCEPTANCE_DIR=/opt/fds-acceptance-kk6PL8oa
export FDS_ACCEPTANCE_PROJECT=fds-acceptance-kk6pl8oa
export FDS_ACCEPTANCE_APP_IMAGE=realtime-transfer-fds:sha-5851f2bb8b93180757467459dbf5a69f33ac4238
fdsTools=/opt/fds-acceptance-tools-RUq4bs5q
fdsPayload=/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm

(cd "$fdsPayload" && sha256sum --check --status SHA256SUMS)
fdsRefs=(realtime-transfer-fds/postgres:candidate-20261005-zlib realtime-transfer-fds/redis:candidate-20261005-zlib realtime-transfer-fds/kafka:candidate-20261005-4.2.2)
fdsIds=(sha256:8abb66b74b99a2690cd0b91a0c100ec5a44b633b71a5f040b0a387b437269913 sha256:183e8bb24de63e357462ee61e1e298a30dc8274c08f6920002011f2344711f65 sha256:87e7150f709886e033f10dc3bbeabdd390228145594c81dd17dd5d456c6c2451)
for fdsI in "${!fdsRefs[@]}"; do
  [[ $(docker image inspect --format "{{.Id}}" "${fdsRefs[$fdsI]}") == "${fdsIds[$fdsI]}" ]] || { echo CANDIDATE_IMAGE_DRIFT; exit 1; }
done
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done

fdsCompose=(docker compose --project-directory "$FDS_ACCEPTANCE_DIR/config"
  --env-file "$FDS_ACCEPTANCE_DIR/config/deploy/deployment.env" -p "$FDS_ACCEPTANCE_PROJECT"
  -f "$FDS_ACCEPTANCE_DIR/config/compose.deploy.yml"
  -f "$fdsPayload/compose.deploy.candidate.yml"
  -f "$fdsTools/compose.deploy.acceptance.yml")
"${fdsCompose[@]}" config --quiet
echo CANDIDATE_CONFIG_OK
bash "$fdsTools/scripts/Run-DeploymentAcceptance.sh" "$FDS_ACCEPTANCE_DIR" stop
"${fdsCompose[@]}" up -d --no-build --pull never --force-recreate --wait --wait-timeout 240 postgres redis kafka
echo CANDIDATE_STORES_READY

fdsFeatures=$("${fdsCompose[@]}" exec -T kafka /opt/kafka/bin/kafka-features.sh --bootstrap-server localhost:9092 describe)
printf "%s\n" "$fdsFeatures"
fdsMetadata=$(printf "%s\n" "$fdsFeatures" | grep "^Feature: metadata.version")
fdsKraft=$(printf "%s\n" "$fdsFeatures" | grep "^Feature: kraft.version")
[[ $fdsMetadata =~ FinalizedVersionLevel:[[:space:]]+3\.9-IV0([[:space:]]|$) ]] || { echo METADATA_CHANGED; exit 1; }
[[ $fdsKraft =~ FinalizedVersionLevel:[[:space:]]+0([[:space:]]|$) ]] || { echo KRAFT_CHANGED; exit 1; }
echo CANDIDATE_METADATA_PRESERVED
'
```

### 후보 기준값 확인 뒤 앱/Nginx 기동 — 웹 준비 통과, 그룹 조회 실패

사용자 출력(UTC 2026-10-12 06:55:41): `CANDIDATE_DB_MATCH`, `CANDIDATE_OFFSETS_MATCH`, 기존 TopicId/partition/ISR 유지, Redis loading=0/aof_enabled=1/마지막 쓰기·재작성 ok, 앱/Nginx Healthy 및 health/readiness/info HTTP 200을 확인했다. Consumer/FDS/알림은 비활성이고 알림 backlog는 1이다.

`settlement` 조회는 `GroupIdNotFoundException`이다. 구버전 기준값의 committed 9가 후보에서 보존됐다고 판단할 수 없다. 비활성 그룹의 offset 보존 기간(기본 7일)에 따른 만료 가능성이 있지만 실제 설정/삭제 로그 확인 전에는 원인을 확정하지 않는다. 마지막 `CANDIDATE_WEB_READY`는 이 오류 뒤에도 출력됐으며 그룹 검증 성공을 뜻하지 않는다. 아래 명령은 실행 이력으로 보존하며 재실행/처리 활성화에 앞서 그룹 문제를 확인한다. 프로젝트의 earliest 정책상 그룹 offset이 없으면 남은 과거 메시지를 재소비할 수 있다. 오늘 추가 검증은 중단한다.

다음은 기존 후보 사본을 사용하는 사용자 실행 명령이다. 두 추가 이미지의 native ID와 원본 중지를 확인하고, 후보 DB의 선택 기준값 및 source/DLT 끝 offset을 비교해 일치할 때만 앱/Nginx를 기동한다. Consumer/FDS/알림 7개는 기존 격리 override의 false를 유지한다. READER 토큰은 사본 파일에서 메모리에만 읽어 curl 표준입력 헤더로 전달하며 출력하거나 command argument에 넣지 않는다. Flyway/JPA 초기화와 HTTP 준비 확인 뒤 실제 이체/FDS/DLT는 다음 묶음으로 진행한다.

```bash
sudo bash -c '
set +x
set -euo pipefail
export FDS_ACCEPTANCE_DIR=/opt/fds-acceptance-kk6PL8oa
export FDS_ACCEPTANCE_PROJECT=fds-acceptance-kk6pl8oa
export FDS_ACCEPTANCE_APP_IMAGE=realtime-transfer-fds:sha-5851f2bb8b93180757467459dbf5a69f33ac4238
fdsTools=/opt/fds-acceptance-tools-RUq4bs5q
fdsPayload=/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm
fdsCompose=(docker compose --project-directory "$FDS_ACCEPTANCE_DIR/config"
  --env-file "$FDS_ACCEPTANCE_DIR/config/deploy/deployment.env" -p "$FDS_ACCEPTANCE_PROJECT"
  -f "$FDS_ACCEPTANCE_DIR/config/compose.deploy.yml"
  -f "$fdsPayload/compose.deploy.candidate.yml"
  -f "$fdsTools/compose.deploy.acceptance.yml")

[[ $(docker image inspect --format "{{.Id}}" "$FDS_ACCEPTANCE_APP_IMAGE") == sha256:fefc82864bd8fdcd51603ac92a1f5ab44bf5a99a6e9c0d1ed9d6c95822123775 ]] || { echo APP_IMAGE_DRIFT; exit 1; }
[[ $(docker image inspect --format "{{.Id}}" realtime-transfer-fds/nginx:candidate-20261005-zlib) == sha256:482ec5cf3dd77d609a54c3a655a8b41756e66f70a28cf159bd6b7feea4986a9c ]] || { echo NGINX_IMAGE_DRIFT; exit 1; }
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
"${fdsCompose[@]}" config --quiet

fdsDbOk=$("${fdsCompose[@]}" exec -T postgres psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo -Atq -c "BEGIN READ ONLY; SELECT (SELECT balance FROM account WHERE id=1)=984000 AND (SELECT balance FROM account WHERE id=2)=16000 AND (SELECT COUNT(*) FROM account_transfer)=7 AND (SELECT COUNT(*) FROM fraud_alert)=1 AND (SELECT COUNT(*) FROM flyway_schema_history WHERE success)=6 AND NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE NOT success); COMMIT;")
[[ $fdsDbOk == t ]] || { echo CANDIDATE_DB_MISMATCH; exit 1; }
echo CANDIDATE_DB_MATCH

fdsOffsets=$("${fdsCompose[@]}" exec -T kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic "transfer-command(-dlt)?" --time latest | LC_ALL=C sort)
fdsExpected=$(printf "%s\n" "transfer-command-dlt:0:0" "transfer-command-dlt:1:0" "transfer-command-dlt:2:0" "transfer-command:0:9" "transfer-command:1:0" "transfer-command:2:0")
[[ $fdsOffsets == "$fdsExpected" ]] || { printf "CANDIDATE_OFFSET_MISMATCH\n%s\n" "$fdsOffsets"; exit 1; }
printf "%s\nCANDIDATE_OFFSETS_MATCH\n" "$fdsOffsets"
"${fdsCompose[@]}" exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic "transfer-command(-dlt)?"
"${fdsCompose[@]}" exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group settlement
"${fdsCompose[@]}" exec -T redis redis-cli INFO persistence | grep -E "^(loading|aof_enabled|aof_last_write_status|aof_last_bgrewrite_status):"

"${fdsCompose[@]}" up -d --no-deps --no-build --pull never --force-recreate --wait --wait-timeout 180 app nginx
curl --fail --silent --show-error --connect-timeout 5 --max-time 15 --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/actuator/health
fdsReaderToken=$(<"$FDS_ACCEPTANCE_DIR/config/deploy/credentials/reader.token")
[[ $fdsReaderToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
for fdsEndpoint in health/readiness info; do
  printf "ENDPOINT=%s\n" "$fdsEndpoint"
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsReaderToken" |
    curl --config - --fail --silent --show-error --connect-timeout 5 --max-time 15 \
      --write-out "\nHTTP=%{http_code}\n" "http://127.0.0.1:19080/actuator/$fdsEndpoint"
done
unset fdsReaderToken
echo CANDIDATE_WEB_READY
'
```

## 후보 처리 활성화 — 기동/상태 확인 통과

사용자 결과(UTC 2026-10-14 06:47:29): config OK, 앱/Nginx Healthy, readiness/info HTTP 200, Consumer RUNNING·FDS 집계/복구 true 및 `PROCESSING_WEB_READY`다. 알림/dispatch false, FDS backlog 0·알림 backlog 1이며 복구 스캔은 당시 NEVER_RUN이다. 스캔 완료와 신규 이체/멱등성은 아직 확인하지 않았다. 아래 활성화 대기는 명령 제공 시점의 기록이다.

2026-10-14 사용자 결과에서 후보 저장소 3개 Healthy, DB 잔액 984000.00/16000.00·거래 7건·Alert 1건이 일치했다. source earliest/latest 9/0/0 및 DLT 모두 0으로 현재 과거 메시지는 없다. 신규 동일 requestId/payload를 두 번 발행하는 검증으로 진행하며 과거 레코드 재소비를 입증했다고 표현하지 않는다.

격리 기본 파일은 처리 false다. 아래 명령은 [Compose stdin 마지막 override](https://docs.docker.com/reference/cli/docker/compose/)로 Consumer/FDS/복구 3개만 true로 선택한다. 원본 중지와 앱/Nginx native ID를 확인한 뒤 후보 앱/Nginx만 재생성한다. 실제 env/격리 기본 파일은 수정하지 않고 알림/수동 기능은 false를 유지한다. 새로 기동된 Consumer의 실제 상태는 인증된 info/readiness에서 확인한다. 테스트 override 없이 기본 파일만으로 재생성하면 처리 false로 되돌아갈 수 있으므로 후속 명령에서도 이 override가 필요하다. 현재 활성화 결과는 대기다.

```bash
sudo bash -c '
set +x
set -euo pipefail
export FDS_ACCEPTANCE_DIR=/opt/fds-acceptance-kk6PL8oa
export FDS_ACCEPTANCE_PROJECT=fds-acceptance-kk6pl8oa
export FDS_ACCEPTANCE_APP_IMAGE=realtime-transfer-fds:sha-5851f2bb8b93180757467459dbf5a69f33ac4238
fdsTools=/opt/fds-acceptance-tools-RUq4bs5q
fdsPayload=/opt/fds-candidate-6tocAQfy/payload-MEPR6RXm
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
[[ $(docker image inspect --format "{{.Id}}" "$FDS_ACCEPTANCE_APP_IMAGE") == sha256:fefc82864bd8fdcd51603ac92a1f5ab44bf5a99a6e9c0d1ed9d6c95822123775 ]] || { echo APP_IMAGE_DRIFT; exit 1; }
[[ $(docker image inspect --format "{{.Id}}" realtime-transfer-fds/nginx:candidate-20261005-zlib) == sha256:482ec5cf3dd77d609a54c3a655a8b41756e66f70a28cf159bd6b7feea4986a9c ]] || { echo NGINX_IMAGE_DRIFT; exit 1; }
fdsReaderToken=$(<"$FDS_ACCEPTANCE_DIR/config/deploy/credentials/reader.token")
[[ $fdsReaderToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
cd "$FDS_ACCEPTANCE_DIR/config"
fdsOverride=$(printf "%s\n" "services:" "  app:" "    environment:" \
  "      APP_KAFKA_CONSUMER_TRANSFER_COMMAND_ENABLED: \"true\"" \
  "      APP_FDS_AGGREGATION_ENABLED: \"true\"" \
  "      APP_FDS_RECOVERY_ENABLED: \"true\"")
fdsCompose=(docker compose --project-directory "$FDS_ACCEPTANCE_DIR/config"
  --env-file "$FDS_ACCEPTANCE_DIR/config/deploy/deployment.env" -p "$FDS_ACCEPTANCE_PROJECT"
  -f "$FDS_ACCEPTANCE_DIR/config/compose.deploy.yml"
  -f "$fdsPayload/compose.deploy.candidate.yml"
  -f "$fdsTools/compose.deploy.acceptance.yml" -f -)
printf "%s\n" "$fdsOverride" | "${fdsCompose[@]}" config --quiet
echo PROCESSING_CONFIG_OK
printf "%s\n" "$fdsOverride" | "${fdsCompose[@]}" up -d --no-deps --no-build --pull never --force-recreate --wait --wait-timeout 180 app nginx
for fdsEndpoint in health/readiness info; do
  printf "ENDPOINT=%s\n" "$fdsEndpoint"
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsReaderToken" |
    curl --config - --fail --silent --show-error --connect-timeout 5 --max-time 15 \
      --write-out "\nHTTP=%{http_code}\n" "http://127.0.0.1:19080/actuator/$fdsEndpoint"
done
unset fdsReaderToken
echo PROCESSING_WEB_READY
'
```

## 동일 합성 이체를 두 번 발행 — 실제 이체·중복 방지 확인 통과

사용자 최종 결과(UTC 2026-10-14 06:58:56, 10월 15일 문서 반영): 두 POST 모두 202, 거래 8 한 건 COMPLETED, 잔액 983000.00/17000.00, 거래 총 8건·Alert 총 1건이다. Kafka partition 0 committed/end=11/11·LAG=0, info HTTP 200과 복구 스캔 COMPLETED를 확인했다. 신규 거래 FDS는 FAILED/FDS_INSUFFICIENT_HISTORY이고 nextRetryAt=null이다. 초기 이력 부족 예상 결과이며 전체 FDS 검증 완료나 실패 거래 복구 완료를 뜻하지 않는다. 아래 명령은 실행 이력이며 오늘 동일 테스트를 반복할 필요는 없다.

새 requestId와 동일 업무 payload로 두 번 POST한다. 재실행 시에도 동일 requestId/payload를 유지한다. OPERATOR 토큰은 사본의 파일에서만 읽고 curl stdin 헤더로 전달한다. 첫 처리와 중복 명령이 모두 완료돼도 잔액은 1000.00만 이동하고 거래는 1건만 추가돼야 한다. 초기 Redis 이력 부족의 FDS 실패 코드는 이체 실패와 구분하며 전체 FDS 인수를 대체하지 않는다. 다음 출력 수집을 완료 표식만으로 성공 처리하지 않고 DB/Kafka/API 값을 판정한다.

```bash
sudo bash -c '
set +x
set -euo pipefail
fdsToken=$(</opt/fds-acceptance-kk6PL8oa/config/deploy/credentials/operator.token)
[[ $fdsToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsRequest=fd500014-0014-4000-8000-000000000001
fdsBody="{\"requestId\":\"$fdsRequest\",\"sourceAccountId\":1,\"targetAccountId\":2,\"amount\":1000.00}"
fdsHttp() {
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsToken" |
    curl --config - --silent --show-error --connect-timeout 2 --max-time 15 "$@"
}
for fdsSend in 1 2; do
  echo "SEND=$fdsSend"
  fdsHttp --fail --header "Content-Type: application/json" --data "$fdsBody" \
    --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/api/transfers
done
fdsDone=false
for fdsAttempt in {1..15}; do
  fdsResult=$(fdsHttp --max-time 3 --write-out "\nHTTP=%{http_code}\n" \
    "http://127.0.0.1:19080/api/transfers/requests/$fdsRequest" || true)
  if [[ $fdsResult == *\"transferStatus\":\"COMPLETED\"* && ( $fdsResult == *\"status\":\"COMPLETED\"* || $fdsResult == *\"status\":\"FAILED\"* ) ]]; then
    fdsDone=true
    break
  fi
  sleep 1
done
printf "%s\n" "$fdsResult"
[[ $fdsDone == true ]] || { echo TRANSFER_NOT_FINISHED; exit 1; }
docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo \
  -c "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT COUNT(*) AS alert_count FROM fraud_alert; COMMIT;"
docker exec fds-acceptance-kk6pl8oa-kafka-1 /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group settlement
fdsHttp --fail --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/actuator/info
unset fdsToken
'
```

## 재접속 뒤 기존 후보 재시작 — 2026-10-15 보존 확인 통과

사용자 결과(UTC 2026-10-15 05:18:02 info): `CANDIDATE_STORES_READY`/`CANDIDATE_RESUMED`, readiness UP/info HTTP 200, Consumer RUNNING·FDS 집계/복구 true를 확인했다. DB 잔액 983000.00/17000.00·거래 8건·Alert 1건이 보존됐다. Redis 계좌 1은 ZCARD=0·started 없음·PTTL=-2로 idle TTL 만료 정책에 부합하며 과거 집계 보존을 뜻하지 않는다. 이번 JVM의 복구 스캔은 NEVER_RUN, FDS backlog 0·알림 backlog 1이다. 알림/dispatch는 false다.

사전 사용자 조회에서 원본 5개 Exited(10일 전), 후보 5개 Exited(22시간 전)와 후보 태그 일치를 확인했다. 아래 실행 이력은 기존 컨테이너를 순서대로 시작해 전일 앱의 Consumer/FDS/복구 활성화를 유지한다. 기본 Compose 파일만으로 재생성하거나 구버전 초기 기준값 도구의 `stores-up`을 사용하지 않는다. 현재 키/규칙/시간을 수정하거나 신규 이체를 발행하지 않았다.

```bash
sudo bash -c '
set +x
set -euo pipefail
fdsPrefix=fds-acceptance-kk6pl8oa
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
fdsReaderToken=$(</opt/fds-acceptance-kk6PL8oa/config/deploy/credentials/reader.token)
[[ $fdsReaderToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsWaitHealthy() {
  local fdsContainer=$1
  local fdsAttempt
  for fdsAttempt in {1..30}; do
    if [[ $(docker inspect --format "{{.State.Health.Status}}" "$fdsContainer") == healthy ]]; then
      return 0
    fi
    sleep 2
  done
  echo "NOT_HEALTHY=$fdsContainer"
  return 1
}
docker start "$fdsPrefix-postgres-1" "$fdsPrefix-redis-1" "$fdsPrefix-kafka-1"
for fdsService in postgres redis kafka; do
  fdsWaitHealthy "$fdsPrefix-$fdsService-1"
done
echo CANDIDATE_STORES_READY
docker start "$fdsPrefix-app-1"
docker start "$fdsPrefix-nginx-1"
fdsWaitHealthy "$fdsPrefix-nginx-1"
for fdsEndpoint in health/readiness info; do
  echo "ENDPOINT=$fdsEndpoint"
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsReaderToken" |
    curl --config - --fail --silent --show-error --connect-timeout 5 --max-time 15 \
      --write-out "\nHTTP=%{http_code}\n" "http://127.0.0.1:19080/actuator/$fdsEndpoint"
done
docker exec "$fdsPrefix-postgres-1" psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo \
  -c "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT COUNT(*) AS alert_count FROM fraud_alert; COMMIT;"
echo REDIS_HISTORY_COUNT
docker exec "$fdsPrefix-redis-1" redis-cli ZCARD "fds:{1}:transfers"
echo REDIS_HISTORY_STARTED
docker exec "$fdsPrefix-redis-1" redis-cli HGET "fds:{1}:meta" started
echo REDIS_HISTORY_TTL_MS
docker exec "$fdsPrefix-redis-1" redis-cli PTTL "fds:{1}:meta"
unset fdsReaderToken
echo CANDIDATE_RESUMED
'
```

## 후보 FDS 대표 빈도 규칙 — 2026-10-15 통과

사용자 결과: POST 5개 모두 202, 거래 9~13 모두 COMPLETED, 잔액 978000.00/22000.00·거래 총 13건이다. 거래 13 조회 HTTP 200/alertCount=1이고 HIGH_FREQUENCY evidence에서 PT5M·MATCHED·관측값 5/임계값 5·WARMING_UP을 확인했다. 거래 13의 FDS는 FAILED/FDS_INSUFFICIENT_HISTORY·시도 1·재시도 시각 없음이다. 이력 부족이어도 이미 충족한 경고를 저장하는 대표 경로를 검증했으며 전체 FDS 완료는 아니다. 아래 명령은 실행 이력이다.

계좌 1→2에 1000.00씩 새 요청 5개를 발행한다. 재실행해도 아래 고정 requestId/payload를 유지한다. 5분 내 5건 모두 처리되면 잔액 978000.00/22000.00, 거래 총 13건과 마지막 거래의 HIGH_FREQUENCY 경고가 예상된다. 이력 부족 FAILED여도 관측값이 이미 임계값에 도달한 경고는 저장된다. 실제 출력으로 판정하며 202 접수나 아래 마지막 표식만으로 성공 처리하지 않는다. 이 대표 사례는 세 규칙 전체 경계 검증을 대체하지 않는다.

```bash
sudo bash -c '
set +x
set -euo pipefail
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
fdsToken=$(</opt/fds-acceptance-kk6PL8oa/config/deploy/credentials/operator.token)
[[ $fdsToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsHttp() {
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsToken" |
    curl --config - --silent --show-error --connect-timeout 2 --max-time 15 "$@"
}
for fdsN in {1..5}; do
  fdsRequest="fd500014-0015-4000-8000-00000000000$fdsN"
  fdsBody="{\"requestId\":\"$fdsRequest\",\"sourceAccountId\":1,\"targetAccountId\":2,\"amount\":1000.00}"
  echo "SEND=$fdsN"
  fdsHttp --fail --header "Content-Type: application/json" --data "$fdsBody" \
    --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/api/transfers
done
fdsDone=false
for fdsAttempt in {1..20}; do
  fdsResult=$(fdsHttp --max-time 3 --write-out "\nHTTP=%{http_code}\n" \
    "http://127.0.0.1:19080/api/transfers/requests/$fdsRequest" || true)
  if [[ $fdsResult == *\"transferStatus\":\"COMPLETED\"* && ( $fdsResult == *\"fds\":{\"status\":\"COMPLETED\"* || $fdsResult == *\"fds\":{\"status\":\"FAILED\"* ) ]]; then
    fdsDone=true
    break
  fi
  sleep 1
done
printf "%s\n" "$fdsResult"
[[ $fdsDone == true ]] || { echo TRANSFER_NOT_FINISHED; exit 1; }
docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo \
  -c "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT id,request_id,status,fds_status FROM account_transfer WHERE id>8 ORDER BY id; SELECT transfer_id,rule_code,evidence FROM fraud_alert WHERE transfer_id>8 ORDER BY id; COMMIT;"
echo REDIS_HISTORY_STARTED_MS
docker exec fds-acceptance-kk6pl8oa-redis-1 redis-cli HGET "fds:{1}:meta" started
date -u "+UTC %Y-%m-%d %H:%M:%S"
unset fdsToken
echo FDS_FREQUENCY_RESULTS_COLLECTED
'
```

## 관측 준비 후 신규 FDS 완료 — 2026-10-15 통과

사용자 결과: 최초에는 WAIT_SECONDS=160만 출력해 발행하지 않았다. 이후 requestId 끝자리 6의 POST 202, 거래 14 조회 HTTP 200·transferStatus/FDS status 모두 COMPLETED·failureCode=null·시도 1·신규 경고 0을 확인했다. DB 잔액 977000.00/23000.00·거래 총 14건·Alert 총 2건도 일치했다. info HTTP 200, Consumer RUNNING, recoveryState=COMPLETED/lastScanCompletedAt=2026-10-15T05:43:56.558565629Z, FDS PENDING 0·알림 PENDING 2다. 알림은 비활성이고 이전 FAILED 거래를 재평가한 것은 아니다. 아래 명령과 예상값은 실행 이력이다.

실제 metadata.started는 1792042418988(UTC 05:33:38.988/KST 14:33:38.988)이다. 10월 15일 한국시간 14:44 이후 같은 키가 유지된 상태에서 다음 명령으로 새로운 1000.00 거래를 요청한다. 610초 미만이면 남은 초를 출력하고 발행하지 않으며 관측 시작이 달라졌거나 키가 만료됐다면 중단한다. 키/시간/임계값을 변경하거나 FAILED 거래의 중복 POST로 관측 준비를 대신하지 않는다. 정상 완료 시 잔액 977000.00/23000.00·거래 총 14건과 새 거래 FDS COMPLETED가 예상되며 아직 실제 실행 결과는 없다.

```bash
sudo bash -c '
set +x
set -euo pipefail
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
fdsStarted=$(docker exec fds-acceptance-kk6pl8oa-redis-1 redis-cli HGET "fds:{1}:meta" started)
[[ $fdsStarted == 1792042418988 ]] || { echo HISTORY_CHANGED_OR_EXPIRED; exit 1; }
fdsWaitMs=$(( fdsStarted + 610000 - $(date +%s) * 1000 ))
if (( fdsWaitMs > 0 )); then
  echo "WAIT_SECONDS=$(( (fdsWaitMs + 999) / 1000 ))"
  exit 0
fi
fdsToken=$(</opt/fds-acceptance-kk6PL8oa/config/deploy/credentials/operator.token)
[[ $fdsToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsHttp() {
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsToken" |
    curl --config - --silent --show-error --connect-timeout 2 --max-time 15 "$@"
}
fdsRequest=fd500014-0015-4000-8000-000000000006
fdsBody="{\"requestId\":\"$fdsRequest\",\"sourceAccountId\":1,\"targetAccountId\":2,\"amount\":1000.00}"
fdsHttp --fail --header "Content-Type: application/json" --data "$fdsBody" \
  --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/api/transfers
fdsDone=false
for fdsAttempt in {1..20}; do
  fdsResult=$(fdsHttp --max-time 3 --write-out "\nHTTP=%{http_code}\n" \
    "http://127.0.0.1:19080/api/transfers/requests/$fdsRequest" || true)
  if [[ $fdsResult == *\"transferStatus\":\"COMPLETED\"* && ( $fdsResult == *\"fds\":{\"status\":\"COMPLETED\"* || $fdsResult == *\"fds\":{\"status\":\"FAILED\"* ) ]]; then
    fdsDone=true
    break
  fi
  sleep 1
done
printf "%s\n" "$fdsResult"
[[ $fdsDone == true ]] || { echo TRANSFER_NOT_FINISHED; exit 1; }
docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo \
  -c "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT COUNT(*) AS alert_count FROM fraud_alert; COMMIT;"
fdsHttp --fail --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/actuator/info
unset fdsToken
echo FDS_WARMUP_RESULTS_COLLECTED
'
```

## 확정 업무 실패·DLT·ACK — 2026-10-15 통과

사용자 결과: HTTP 202 뒤 조회 200/UNKNOWN/messageFailure scope=MESSAGE·code=INSUFFICIENT_BALANCE다. 잔액 977000.00/23000.00·전체 거래 14건은 불변, 해당 requestId 거래 0건이며 source offset 17에 FINAL_FAILURE/FAILED와 DLT_PUBLISHED/SENT 감사가 시도 1로 일치한다. source partition 0 end 17→18, DLT partition 0 end 0→1, settlement committed/end=18/18·LAG=0·active member를 확인했다. 단일 업무 실패 후 rollback·감사·broker DLT 기록/ACK의 선택 인수이며 모든 장애 복구나 DLT 원문 전체 비교를 뜻하지 않는다. 아래 명령은 실행 이력이다.

현재 잔액보다 큰 1000000.00을 source=1/target=2에 한 번 요청한다. 고정 requestId는 `fd500014-0015-4000-8000-000000000007`이다. 정상 기대값은 접수 HTTP 202 뒤 조회 HTTP 200/transferStatus=UNKNOWN/messageFailure scope=MESSAGE·code=INSUFFICIENT_BALANCE, 해당 requestId 거래 0건·전체 14건·잔액 977000.00/23000.00 불변이다. FINAL_FAILURE/FAILED와 DLT_PUBLISHED/SENT 감사가 같은 원본 메시지 위치에 기록되고 DLT 끝 offset이 증가하며 해당 source offset 다음으로 settlement commit이 진행돼야 한다. 잘못된 금액 형식의 HTTP 400 테스트가 아니라 비동기 업무 실패 검증이다.

DLT_PUBLISHED 저장을 짧게 기다린 뒤 선택 메타데이터/잔액/Topic 끝 offset/group을 수집한다. 토큰/전체 메시지/예외 원문은 출력하지 않는다. 처음 한 번의 발행에서 DLT 1건 증가를 예상하지만 같은 명령의 재실행은 새 Kafka 메시지를 발행하므로 실패 감사/DLT가 더 생길 수 있다. 재실행 횟수와 실제 offset으로 판정하며 exactly-once를 주장하지 않는다. broker 중단·offset reset·DLT 재발행이나 원본 기동은 포함하지 않는다.

```bash
sudo bash -c '
set +x
set -euo pipefail
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
fdsToken=$(</opt/fds-acceptance-kk6PL8oa/config/deploy/credentials/operator.token)
[[ $fdsToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsHttp() {
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsToken" |
    curl --config - --silent --show-error --connect-timeout 2 --max-time 15 "$@"
}
echo OFFSETS_BEFORE
docker exec fds-acceptance-kk6pl8oa-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh \
  --bootstrap-server localhost:9092 --topic "transfer-command(-dlt)?" --time latest
fdsRequest=fd500014-0015-4000-8000-000000000007
fdsPublishedBefore=$(docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo -Atq \
  -c "SELECT COUNT(*) FROM audit_log WHERE request_id=\$\$$fdsRequest\$\$::uuid AND event_type=\$\$DLT_PUBLISHED\$\$;")
fdsBody="{\"requestId\":\"$fdsRequest\",\"sourceAccountId\":1,\"targetAccountId\":2,\"amount\":1000000.00}"
fdsHttp --fail --header "Content-Type: application/json" --data "$fdsBody" \
  --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/api/transfers
fdsDone=false
for fdsAttempt in {1..20}; do
  fdsCount=$(docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo -Atq \
    -c "SELECT COUNT(*) FROM audit_log WHERE request_id=\$\$$fdsRequest\$\$::uuid AND event_type=\$\$DLT_PUBLISHED\$\$;")
  if (( fdsCount > fdsPublishedBefore )); then fdsDone=true; break; fi
  sleep 1
done
[[ $fdsDone == true ]] || { echo DLT_CONFIRMATION_NOT_FOUND; exit 1; }
fdsHttp --fail --write-out "\nHTTP=%{http_code}\n" "http://127.0.0.1:19080/api/transfers/requests/$fdsRequest"
docker exec fds-acceptance-kk6pl8oa-postgres-1 psql -X -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo \
  -c "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT COUNT(*) AS failed_request_transfer_count FROM account_transfer WHERE request_id=\$\$$fdsRequest\$\$::uuid; SELECT event_type,processing_status,error_code,attempt_count,consumer_group,source_topic,source_partition,source_offset FROM audit_log WHERE request_id=\$\$$fdsRequest\$\$::uuid ORDER BY id; COMMIT;"
echo OFFSETS_AFTER
docker exec fds-acceptance-kk6pl8oa-kafka-1 /opt/kafka/bin/kafka-get-offsets.sh \
  --bootstrap-server localhost:9092 --topic "transfer-command(-dlt)?" --time latest
docker exec fds-acceptance-kk6pl8oa-kafka-1 /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group settlement
unset fdsToken
echo DLT_FAILURE_RESULTS_COLLECTED
'
```

## 별도 복귀 사본 사전 확인 — 2026-10-15 통과

사용자 결과: 데이터 archive 4개 checksum OK, 설정 gzip 오류 없음, 보관 디렉터리 700/root:root, 설정 archive 600/root:root/3206 bytes, 이미지 archive 600/root:root/548211712 bytes다. checksum 파일 이름은 SHA256SUMS와 OLD_IMAGE_SHA256SUMS다. helper ISOLATION_CONFIG_OK 뒤 후보 5개 정상 stop/Exited(app/Kafka 143, 나머지 0)를 확인했다. 설정/이미지 checksum 재검사는 다음 명령에서 수행하며 아직 새 경로를 만들지 않았다. 아래 명령과 대기 설명은 실행 전 기록이다.

교체 전 데이터 archive checksum과 비밀 포함 설정 archive의 gzip 형식/파일 메타데이터·checksum 파일 이름을 확인한 뒤 현재 후보 프로젝트를 정상 stop한다. 파일 목록만 출력하며 비밀 본문을 열지 않는다. 원본 5개는 exited를 유지하고 후보 컨테이너/데이터/백업은 삭제하지 않는다. 기존 helper의 stop은 같은 프로젝트 서비스만 중지하며 구버전 이미지로 재생성하는 stores-up과 다르다.

이후 새 경로에 교체 전 백업을 복원하므로 기준값은 잔액 984000.00/16000.00·거래 7건·Alert 1건/V1~V6다. 후보의 신규 시험 거래를 합치거나 구버전이 후보 데이터를 읽는 downgrade가 아니다. Redis 키와 Kafka 메시지/그룹은 장시간 경과에 따른 보존 기간 만료를 고려한다. 현재 중지/재검사와 새 경로 생성은 아직 하지 않았다.

```bash
sudo bash -c '
set +x
set -euo pipefail
for fdsService in app nginx postgres redis kafka; do
  [[ $(docker inspect --format "{{.State.Status}}" "fds-demo-$fdsService-1") == exited ]] || { echo ORIGINAL_NOT_STOPPED; exit 1; }
done
cd /var/backups/fds-volumes-PHl2UdiL
sha256sum --check SHA256SUMS
gzip --test /var/backups/fds-rollback-IkCTX2h5/private-config.tar.gz
stat -c "%a %U:%G %s %n" \
  /var/backups/fds-rollback-IkCTX2h5 \
  /var/backups/fds-rollback-IkCTX2h5/private-config.tar.gz \
  /var/backups/fds-rollback-IkCTX2h5/old-images.tar
echo ROLLBACK_FILE_NAMES
find /var/backups/fds-rollback-IkCTX2h5 -maxdepth 1 -type f -printf "%f\n"
bash /opt/fds-acceptance-tools-RUq4bs5q/scripts/Run-DeploymentAcceptance.sh /opt/fds-acceptance-kk6PL8oa stop
docker ps -a --filter label=com.docker.compose.project=fds-acceptance-kk6pl8oa \
  --format "table {{.Names}}\t{{.Status}}"
echo ROLLBACK_PREFLIGHT_COLLECTED
'
```

## 새 복귀 사본 추출·구버전 저장소 기동 — 2026-10-15 통과

사용자 결과: checksum 데이터 4개/설정·inventory 2개/이미지 1개 모두 OK, 새 `/opt/fds-acceptance-HCjEpYoH` 700/root, 새 프로젝트 `fds-acceptance-hcjepyoh`의 저장소 3개 Healthy다. UTC 06:01:49 baseline에서 잔액 984000.00/16000.00·거래 7건·Alert 1건/V1~V6, 기존 TopicId/partition/ISR/보존 설정, source earliest 0/0/0/latest 9/0/0·DLT 0, metadata 3.9-IV0/kraft 0/epoch 46610, settlement 9/9·lag 0·active member 없음을 확인했다. Redis는 ZCARD 0/started 없음/PTTL -2로 만료됐다. 실제 저장소의 선택 복원 기준은 통과했으며 아래 명령과 대기 설명은 이전 실행 기록이다. 구버전 앱/웹 인수는 다음이다.

다음 명령은 checksum 3묶음을 확인하고 `mktemp`로 새 root 전용 디렉터리를 자동 생성한다. 원본/기존 후보 5개씩 exited를 확인한 뒤에만 새 설정/데이터를 추출한다. 보존된 archive의 파일 소유권을 유지하고 helper의 config/stores-up/baseline을 **출력된 새 경로에만** 실행한다. 기존 이미지 태그가 원본 컨테이너 ID와 다르면 helper가 시작을 중단한다. 기존 데이터/설정/백업을 덮어쓰거나 이미지를 pull/load하지 않는다. 앱/Nginx는 기동하지 않고 처리 7개는 false다.

baseline 표식만으로 통과를 판단하지 않고 DB 잔액 984000.00/16000.00·거래 7건·Alert 1건·V1~V6, TopicId/partition/ISR/보존 설정, metadata 3.9-IV0/kraft 0 및 실제 Redis/Kafka 만료 상태를 비교한다. 오래된 메시지/비활성 그룹은 만료될 수 있어 GroupIdNotFound도 실제 시각/보존 정책과 구분한다. 후보 이후의 시험 쓰기까지 복원되는 무손실 downgrade나 호스트 소실 복구 검증이 아니다. 실제 RESTORE_DIR 및 기동 결과는 아직 대기다.

```bash
sudo bash -c '
set +x
set -euo pipefail
umask 077
fdsData=/var/backups/fds-volumes-PHl2UdiL
fdsBackup=/var/backups/fds-rollback-IkCTX2h5
fdsTools=/opt/fds-acceptance-tools-RUq4bs5q
for fdsPrefix in fds-demo fds-acceptance-kk6pl8oa; do
  for fdsService in app nginx postgres redis kafka; do
    [[ $(docker inspect --format "{{.State.Status}}" "$fdsPrefix-$fdsService-1") == exited ]] || { echo SERVICE_NOT_STOPPED; exit 1; }
  done
done
(cd "$fdsData" && sha256sum --check SHA256SUMS)
(cd "$fdsBackup" && sha256sum --check SHA256SUMS && sha256sum --check OLD_IMAGE_SHA256SUMS)
fdsFree=$(df --output=avail -B1 /opt | tail -n 1)
(( fdsFree >= 1073741824 )) || { echo DISK_SPACE_LOW; exit 1; }
fdsRestore=$(mktemp -d /opt/fds-acceptance-XXXXXXXX)
[[ $fdsRestore =~ ^/opt/fds-acceptance-[A-Za-z0-9]{8}$ && $(realpath -e "$fdsRestore") == "$fdsRestore" ]] || { echo RESTORE_PATH_ERROR; exit 1; }
echo "RESTORE_DIR=$fdsRestore"
install -d -m 700 "$fdsRestore/config" "$fdsRestore/data"
tar --extract --gzip --numeric-owner --file "$fdsBackup/private-config.tar.gz" --directory "$fdsRestore/config"
for fdsStore in postgres redis kafka kafka-extra-data; do
  install -d -m 700 "$fdsRestore/data/$fdsStore"
  tar --extract --numeric-owner --file "$fdsData/$fdsStore.tar" --directory "$fdsRestore/data/$fdsStore"
  echo "RESTORED_FILES=$fdsStore"
done
stat -c "%a %U:%G %n" "$fdsRestore"
bash "$fdsTools/scripts/Run-DeploymentAcceptance.sh" "$fdsRestore" config
bash "$fdsTools/scripts/Run-DeploymentAcceptance.sh" "$fdsRestore" stores-up
bash "$fdsTools/scripts/Run-DeploymentAcceptance.sh" "$fdsRestore" baseline
echo "RESTORE_DIR=$fdsRestore"
echo ROLLBACK_STORES_BASELINE_COLLECTED
'
```

## 구버전 앱/Nginx 인증 조회와 정상 중지 — 2026-10-15 통과

사용자 결과: 구버전 앱/Nginx 기동 뒤 익명 health UP·인증 readiness UP/info·계좌 1/2·백업 거래 7 GET 모두 HTTP 200이다. 잔액 984000.00/16000.00, 거래 7 이체/FDS COMPLETED·실패 코드 없음·시도 1·경고 0을 확인했다. info 관측은 UTC 06:09:09.081304434Z이며 Consumer/FDS/복구/알림 비활성, FDS PENDING 0·알림 PENDING 1이다. 조회 뒤 복원 프로젝트 5개 stop/Exited(app/Kafka 143, 나머지 0)와 ROLLBACK_COPY_STOPPED를 확인했다. 선택한 기동/인증 조회 복귀 인수이며 구버전 쓰기 처리나 호스트 소실 복구를 검증한 것은 아니다. 원본/후보/복원 사본과 백업은 모두 보존한다. 아래 명령은 실제 실행 기록이다.

복원 사본의 구버전 config/격리 경계와 원본/후보 중지·앱/Nginx 이미지 ID를 다시 확인한다. 앱과 Nginx만 시작하고 처리 7개 false를 유지한 채 익명 health 및 사본 READER 토큰의 readiness/info·계좌 1/2·백업 거래 7을 GET 조회한다. 토큰/전체 설정을 출력하지 않고 신규 이체/알림도 발행하지 않는다. 조회 수집 후 새 복귀 프로젝트 전체를 정상 stop한다. 마지막 표식만으로 통과를 주장하지 않고 HTTP/업무 값/실제 info·종료 상태를 함께 판정한다.

```bash
sudo bash -c '
set +x
set -euo pipefail
export FDS_ACCEPTANCE_DIR=/opt/fds-acceptance-HCjEpYoH
export FDS_ACCEPTANCE_PROJECT=fds-acceptance-hcjepyoh
export FDS_ACCEPTANCE_APP_IMAGE=realtime-transfer-fds:local-dirty
fdsTools=/opt/fds-acceptance-tools-RUq4bs5q
for fdsPrefix in fds-demo fds-acceptance-kk6pl8oa; do
  for fdsService in app nginx postgres redis kafka; do
    [[ $(docker inspect --format "{{.State.Status}}" "$fdsPrefix-$fdsService-1") == exited ]] || { echo SERVICE_NOT_STOPPED; exit 1; }
  done
done
bash "$fdsTools/scripts/Run-DeploymentAcceptance.sh" "$FDS_ACCEPTANCE_DIR" config
[[ $(docker image inspect --format "{{.Id}}" "$FDS_ACCEPTANCE_APP_IMAGE") == $(docker inspect --format "{{.Image}}" fds-demo-app-1) ]] || { echo OLD_APP_IMAGE_DRIFT; exit 1; }
[[ $(docker image inspect --format "{{.Id}}" nginx:1.30.5-alpine) == $(docker inspect --format "{{.Image}}" fds-demo-nginx-1) ]] || { echo OLD_NGINX_IMAGE_DRIFT; exit 1; }
fdsToken=$(<"$FDS_ACCEPTANCE_DIR/config/deploy/credentials/reader.token")
[[ $fdsToken =~ ^[a-f0-9]{64}$ ]] || { echo TOKEN_FORMAT_ERROR; exit 1; }
fdsCompose=(docker compose --project-directory "$FDS_ACCEPTANCE_DIR/config"
  --env-file "$FDS_ACCEPTANCE_DIR/config/deploy/deployment.env" -p "$FDS_ACCEPTANCE_PROJECT"
  -f "$FDS_ACCEPTANCE_DIR/config/compose.deploy.yml" -f "$fdsTools/compose.deploy.acceptance.yml")
"${fdsCompose[@]}" up -d --no-deps --no-build --pull never --wait --wait-timeout 180 app nginx
curl --fail --silent --show-error --connect-timeout 5 --max-time 15 \
  --write-out "\nHTTP=%{http_code}\n" http://127.0.0.1:19080/actuator/health
for fdsEndpoint in actuator/health/readiness actuator/info api/accounts/1 api/accounts/2 api/transfers/requests/fd500014-0001-4000-8000-000000000007; do
  echo "ENDPOINT=$fdsEndpoint"
  printf "header = \"Authorization: Bearer %s\"\n" "$fdsToken" |
    curl --config - --fail --silent --show-error --connect-timeout 5 --max-time 15 \
      --write-out "\nHTTP=%{http_code}\n" "http://127.0.0.1:19080/$fdsEndpoint"
done
unset fdsToken
echo ROLLBACK_WEB_RESULTS_COLLECTED
"${fdsCompose[@]}" stop
"${fdsCompose[@]}" ps -a
echo ROLLBACK_COPY_STOPPED
'
```

구버전 사본 → 후보 실제 저장소/앱 호환성 → 별도 복귀 사본 → 전체 회귀를 14단계 종료 검증 묶음으로 진행한다. 원본 `fds-demo` 교체와 Kafka metadata/features 승격은 별도 범위다. 전체 `clean build` 전에 `build/`의 후보 archive/report를 다른 보존 경로로 복사한다. 마지막 10월 5일 scan 결과는 오늘의 최신 보안 판정으로 사용하지 않는다.
