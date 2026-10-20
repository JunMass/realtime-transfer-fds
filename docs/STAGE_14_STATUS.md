# 14단계 상세 진행 정리와 남은 작업

## 현재 상태 — clean 출처·CI·최신 검사·로컬 전달 후보 완료, 2026-10-20

**새 앱은 코드 커밋 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`의 정확한 git archive 입력으로 다시 빌드했고, 코드 푸시와 [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)의 build·이미지 build/scan 성공을 확인했다. 새 전달 후보/설정 6개 source receipt도 완료했다. EC2 새 이미지 인수와 14단계 종료는 아직 아니다.** local-dirty 재태그가 아니며 공개 앱 입력 132개/SHA-256 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`를 사용했다. 기존 테스트 입력과 7개 CRLF만 달랐고 내용 변경은 없다. 로컬 전체 테스트는 재실행하지 않았으며 19일 최종 XML 833개와 그 전체 명령 종료 증거 부재를 구분한다.

20일 clean 앱 검사 때 DB가 built `2026-10-19T06:39:15Z`로 갱신돼 기존 인프라 보고서와의 혼합 검증이 정상적으로 exit 1로 차단됐다. 해당 receipt를 보존하고 인프라 4개도 같은 archive/config로 **실제 재검사**해 5개 모두 같은 새 DB에서 C/H=0/0·exit 0을 확인했다. `fresh-five-summary.json`은 errors=0/blocked=0/sameDatabaseForAllFive=true다. Grype 0.118.0·정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`·only-fixed=false·high gate·ignored match 0·VEX 없음은 유지했다. M/L/N은 앱 79/25/3, Nginx 3/0/0, PG 4/0/0, Redis 3/2/0, Kafka 79/25/3이다. 아래 19일의 보고서 재사용과 이번 20일 새 DB 재검사는 다른 회차다.

현재 앱은 `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`다. 새 묶음은 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`(599,356,233 bytes, SHA-256 `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`)이며 내부 checksum 22개/총 23개 member를 확인했다. 배포 설정 소스 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`와 tar의 실제 설정 6개 source receipt 일치도 확인했다. 앱 코드 CI와 앱 불변 metadata-only 커밋의 CI 경로 제외를 구분한다. [정확한 식별값·원시 보고서 hash](STAGE_14_IMAGE_SCAN.md), [묶음/출처](CANDIDATE_BUNDLE.md)를 따른다. 상태는 **`TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`**다.

남은 것은 새 후보 EC2 전달·격리 runtime/기존 데이터·복귀 인수, 실제 교체 결정·운영 보관/비용 정책·단계 복습이다. 사용자가 EC2 ON/SSM 가능은 확인했지만 현재 `ps` 결과는 대기다. 원본·기존 사본·데이터를 변경한 것이 아니며 마지막 컨테이너 중지 확인을 현재 상태로 단정하지 않는다.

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

프로젝트 전체로는 1~13단계의 기반·스키마/API·Kafka 이체/멱등성·FDS/복구·Slack·보안/관측·이미지/CI 구현과 각 단계 인수를 완료한 상태다. 현재 14단계는 아래 범위로 진행 중이며, 15단계의 최종 포트폴리오 전달 자료는 14단계 종료 뒤에 정리한다. 단계별 코드 기반 설명/면접 복습은 [README의 단계별 가이드](../README.md), 전체 로드맵은 [프로젝트 개요](PROJECT_OVERVIEW.md)를 따른다.

| 작업 | 현재 상태 | 확인한 내용 / 남은 부분 |
| --- | --- | --- |
| EC2와 Docker 준비 | 완료 | Ubuntu 서버, SSM 접속, Docker/Compose 실행 |
| 배포 Compose·Nginx 작성 | 작성·기동 확인 | 5개 서비스, 내부 통신, loopback 접속, 리소스 제한 |
| 이미지·파일 전달 | 완료 | 비공개 S3 전달, checksum, Docker load, 이미지 식별 |
| 비밀 파일과 접근 제어 | 기본 확인 완료 | 파일 소유권/권한, 역할별 API 거절·허용 사례 |
| Flyway·Kafka Topic | 완료 | V1~V6, 원본/DLT 각각 3 partitions |
| 이체·멱등성·FDS | 선택한 시나리오 완료 | 실제 7건 이체, 중복 잔액 유지, 빈도 Alert, FDS 완료 |
| 정상 재기동 보존 | 완료 | Compose stop/up 전후 DB·Redis·Kafka 기준값 일치 |
| DB 백업·별도 DB 복원 | 선택한 기준 확인 완료 | 같은 PostgreSQL 서버의 새 DB에서 잔액·행 수 등 일치 |
| 외부 S3 백업 | 완료 | 비공개·AES256·업로드·재다운로드 checksum/형식 확인 |
| PC에서 SSM 터널 접속 | 기본 확인 완료 | PC 18080에서 health UP; 인증 API는 EC2에서 확인 |
| 기존 배포본 보안 검사 | 검사 완료, 기준 실패 | 당시 앱 통과, EC2 인프라 4개 실패; 원본 서버는 그대로 |
| 보안 보완 후보 이미지 | 새 5개 후보 로컬 build/검사 완료 | 20일 clean 앱·인프라 4개 새 DB(built 10월 19일) 검사 모두 C/H 0/0; Medium 이하·유지보수·라이선스 인수는 남음 |
| 후보 Compose 연결·식별값 확인 | 로컬 준비 완료 | 별도 override, 4개 image/evidence 대조, 구문·실패 경로 8개 확인; 서비스 기동 아님 |
| clean 앱 이미지·전달 후보 묶음 | 새 clean 앱·로컬 묶음 완료 / 원격 미인수 | c382011 코드 git archive 앱·새 묶음 checksum 22개/23 members 확인. 새 묶음 EC2 전달/load/runtime은 남음 |
| 배포 소스의 커밋 연결 | 새 source receipt 완료 | 앱 c382011 원격 푸시/CI 성공, 배포 설정 b9fe7dd와 실제 tar 설정 6개 일치. 서명 provenance/원격 인수와 구분 |
| Kafka/Redis 포함 교체 전 데이터 백업 | 생성·외부 보관·무결성 확인 | data archive 4개, 비공개 S3/AES256·재다운로드/내부 hash 일치; 실제 복원은 남음 |
| 기존 설정/비밀·구버전 이미지 보관 | EC2 로컬 보관·무결성 확인 | root 전용 설정 사본과 이미지 5개 archive; 외부 비밀 보관·재load/rollback 인수는 미완료 |
| 교체 전 백업의 격리 사본 복원 | 이전 이미지 선택 인수 완료 | 구버전 기준값·이전 후보 이체/FDS·별도 복귀 사본 인증 조회/정상 중지 확인. 새 Boot 4/OpenSSL/LZ4 후보 인수로 재사용하지 않음 |
| 격리 실행 설정 | 이전 사본 실행·복귀에 사용 완료 | 전달/config·이전 runtime 확인 완료, 새 후보용 이미지 식별/설정·격리 경계 재확인 필요 |
| 교체·rollback | 이전 별도 복귀 사본 확인, 원본 교체 미실행 | 새 이미지의 격리 runtime/기존 데이터·복귀 확인과 실제 원본 교체 결정이 남음 |
| 운영 정책 | 미완료 | 보관/정리·비용 관리의 최소 정책 확정 및 적용 기록 |
| 로컬 최종 회귀·14단계 종료 | 최종 XML 833개 성공 / 단계는 미완료 | 최종 전체 종료 코드·완전한 로그/시간 미확인. 새 EC2 인수·운영 정책·종료 복습은 남음 |

기동에 성공한 것과 보안 검사를 통과한 것은 별개다. 현재 상태를 “14단계 전체 완료” 또는 “인터넷 공개 준비 완료”로 표시하지 않는다.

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

아래 A~F는 진행 묶음과 완료 기준이며 기존 단계 번호를 새로 바꾼 것이 아니다. **B의 clean 출처·로컬 최종 묶음은 완료했고, 다음은 새 이미지의 격리 runtime/데이터·복귀 인수 → 실제 교체 결정 → 운영 최소 정책·종료 기록**이다. 로컬 최종 XML 833개·20일 high gate·코드 CI는 확보했으므로 단순히 문서가 오래됐다는 이유로 전체 테스트/scan을 반복하지 않는다. 후속 변경이 기존 근거를 무효화하는지 먼저 판단한다.

### A. 후보 유지보수 기준 작성 완료 — 실제 고지/재배포 인수는 남음

새 5개 후보의 로컬 build/빠른 확인/high gate는 확보했다. [유지보수 기준](CANDIDATE_MAINTENANCE.md)의 자체 패치/JAR 추적·수동 advisory 매핑·공식 이미지 복귀 조건과 새 버전을 연결한다. Redis 7.4.11의 RSALv2/SSPLv1 조건 확인은 전체 구성의 고지/법적 적합성 승인이나 자동 감시 설정을 의미하지 않는다. 실제 archive의 구성별 고지와 전달 방식 검토는 최종 인수 전에 남는다. 기존 증거/백업을 지우거나 같은 보완을 다시 구현할 단계는 아니다.

완료 기준은 서비스별 후보와 고정 digest, 해결한 항목, 남은 항목의 근거가 정리되는 것이다. 현재 정책에서 Critical/High가 남으면 gate 실패를 유지한다. 예외가 필요하다면 대상·도달 가능성·완화책·근거·승인·만료일을 명시하는 별도 결정을 남겨야 하며, 지금 승인된 예외는 없다.

### B. 새 수정 소스의 clean 출처·최종 이미지 연결·로컬 전달 묶음 완료

이전 `758726d`/receipt/묶음과 새 Boot 4/OpenSSL/LZ4 후보를 구분한다. 새 앱은 원격 푸시·CI 성공 코드 `c382011`의 git archive로 별도 빌드했고 기존 local-dirty 재태그가 아니다. 배포 설정 `b9fe7dd`와 묶음 실제 설정 6개 일치의 별도 source receipt도 완료했다. 전체 SHA·입력/이미지/묶음 hash는 상단·연결 문서를 따른다. 이전 archive/실패 보고서는 그대로 보존한다.

로컬 완료 기준인 소스·설정·이미지/증거 식별과 새 묶음을 확보했다. 앱 소스 커밋과 설정 source receipt 커밋을 구분하고 native ID/config/Desktop index·같은 DB 판정을 대조한다. 이는 서명된 provenance나 EC2 배포 인수가 아니며 비밀·Git 제외 증거는 커밋에 넣지 않는다.

### C. 호환성과 복귀 절차를 확인하고 EC2에 적용한다

**백업 생성/외부 보관과 이전 이미지의 격리 runtime/별도 복귀 사본 인수는 완료했으나 새 이미지 인수·원본 교체는 미실행이다.** 보존한 archive·설정·구버전 이미지와 새 출처 확인 산출물을 사용한다. 원본/기존 후보/복귀 사본의 마지막 확인은 중지였으나 20일 사용자가 EC2 ON/SSM 가능을 확인했고 컨테이너 ps는 대기다. 새 실행 전 읽기 전용 상태·격리 경계와 원본 비공유를 재확인한다. [교체 준비 문서](DEPLOYMENT_REPLACEMENT.md)와 [격리 실행 안내](DEPLOYMENT_ACCEPTANCE.md)를 기준으로 삼는다.

PostgreSQL 버전뿐 아니라 libc/collation·volume 소유권을, Redis는 AOF/설정을, Kafka는 KRaft metadata와 이전 버전 복귀 제한을 확인한다. 현재 DB·volume에 후보를 바로 붙여 시험하지 않고 보존한 자료와 격리된 복원본을 활용한다.

서비스/기존 데이터·앱/DLT/복구·구버전 복귀 확인은 **14단계 종료 검증에 모아** 실제 Kafka 4.2.2 후보를 대상으로 실행한다. 기존 cp-kafka:7.6.1 대상 통과를 새 broker 인수로 대신하지 않는다. 원본 volume을 공유하지 않은 격리 사본에서 검증한 뒤 실제 EC2 교체·SSM 역할 접근·처리 기준값을 확인한다. broker 교체와 metadata/features 승격은 분리하고 `storage format`이나 자동 승격을 실행하지 않는다.

변경 전에는 최신 백업·image digest·설정·Flyway 버전·거래/잔액 기준값을 남긴다. 구버전 앱/Consumer와 진행 중 작업을 종료하는 순서를 정한 뒤 교체하고 health/readiness·실제 처리·데이터 기준을 비교한다.

완료 기준에는 실패 시 이전 앱/설정으로 돌아가는 실제 재현과 데이터 형식 변경 시 복귀 가능 범위가 포함된다. DB 백업 성공과 앱 rollback 성공은 별개다. Kafka metadata 상향이나 PostgreSQL major 변경을 수반하면 단순히 예전 이미지 태그로 되돌릴 수 있다고 가정하지 않는다.

### D. 운영 보관·비용·정리 절차를 마무리한다

백업 주기/보관 기간, 원본·S3·시험 복원 DB의 정리 시점을 정한다. 마지막 복구 가능한 백업을 지우지 않도록 대상을 명확히 하고, 예산 알림과 실습 종료 시 인스턴스 중지 절차를 확인한다. 작성만 한 정책과 실제 설정한 정책을 구분해 기록한다.

브라우저·SSM 터널 종료나 Compose stop은 EC2 인스턴스 중지가 아니다. 이번 문서 작성 시점에는 현재 AWS 실행 상태·요금·크레딧 잔액을 재조회하지 않았다. 과거 크레딧 $128.25/약 65일 표시는 당시 값이며 지금 잔액으로 사용하지 않는다.

독립 서버에서의 전체 복구, 상시 백업 자동화, Redis/Kafka까지 일관된 재해 복구가 추가로 필요하다면 범위를 정한다. 현재 수행한 동일 서버 DB 복원보다 큰 범위이므로 완료했다고 표시하거나 무조건 추가 구현하지 않는다.

### E. 최종 구성으로 14단계 종료 검증을 수행한다

로컬 최종 패치 XML의 90개 클래스·833개/실패·오류·건너뜀 0과 최종 후보 5개 high gate 통과는 확보했다. 최종 전체 명령의 종료 코드/완전한 로그/시간이 없는 제한을 숨기지 않는다. 앱 Docker build 성공·XML 성공·보안 gate·EC2 인수는 서로 다른 증거다. 기존 Testcontainers broker 대상 회귀가 새 Kafka 후보의 KRaft/offset 인수를 대신하지 않는다.

종료 시에는 최종 소스의 전체 회귀, 최종 이미지 보안 판정, EC2 기동/역할 접근/이체·중복/FDS, 변경된 저장소 호환성, 복귀 결과를 연결한다. 변경으로 무효화된 증거는 다시 검증하고 기존에 충분히 확인한 동일 조건을 이유 없이 반복하지 않는다. PC 터널의 인증 API는 현재 health 확인과 별도로 미검증임을 고려한다.

완료 기준은 성공 로그 하나가 아니라 항목별 기대값·실제 결과·실패/보완·보장하지 않는 범위를 갖춘 인수 기록이다.

### F. 단계 복습과 인수인계를 마친다

종료 결과를 `PROGRESS.md`, README, 프로젝트 개요에 반영하고 `STAGE_14_REVIEW.md`를 작성한다. 복습 문서에는 단일 EC2/SSM 선택 이유, secrets, health/readiness 차이, 데이터 보존과 백업 차이, rollback, 이미지 취약점 대응, 한계 및 예상 면접 질문·답변·1~2분 설명을 포함한다.

14단계 완료 판정 후 15단계의 포트폴리오 README·구조도·대표 장애 사례·재현 가능한 데모 자료를 정리한다. 현재 요청을 계기로 새 기능이나 대형 프런트엔드를 추가하지 않는다.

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
