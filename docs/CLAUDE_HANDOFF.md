# Claude/Codex 작업 인수인계

## 현재 인수인계 — clean 앱·코드 CI·최신 검사·전달 후보 완료, 2026-10-20

**앱 코드 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` 푸시와 [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)의 build·이미지 build/scan 성공 완료를 확인했다. 해당 git archive 입력 132개로 새 앱을 빌드했으며 local-dirty 재태그가 아니다. 새 전달 묶음·실제 설정 6개 source receipt도 완료했지만 새 이미지 EC2 인수와 14단계 종료는 미완료다.** 앱 입력 archive SHA-256은 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`이며 기존 테스트한 작업 트리와 7개 CRLF만 달랐고 내용 변경은 없다. 로컬 전체 테스트를 재실행하지 않았다. 19일 최종 XML 833개와 최종 전체 명령 종료/시간 증거 부재는 아래 기록대로 유지하며 코드 CI의 실제 성공과 구별한다.

새 앱 태그는 `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`다. 검사 중 DB가 built `2026-10-19T06:39:15Z`로 갱신돼 과거 인프라 보고서와 혼합한 검증이 exit 1로 차단됐고 그 실패 receipt를 보존했다. 이어 같은 archive/config·참조의 인프라 4개도 **실제 재검사**해 5개 모두 같은 새 DB에서 C/H 0/0/exit 0으로 통과했다. `fresh-five-summary.json`은 errors=0/blocked=0/sameDatabaseForAllFive=true다. Grype 0.118.0·정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`·only-fixed=false·high gate·ignored match 0·VEX 없음은 그대로다. M/L/N은 앱 79/25/3, Nginx 3/0/0, PG 4/0/0, Redis 3/2/0, Kafka 79/25/3이다. 19일의 인프라 재사용 기록과 혼동하지 않는다.

새 묶음은 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`(599,356,233 bytes / 571.6 MiB, SHA-256 `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`)다. checksum 22개/총 member 23개와 배포 소스 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`의 실제 tar 설정 6개 일치를 검증했다. receipt SHA-256은 `0c009332d74eff6f8103334cee639b59f20436183d851730ec381d114dbd792f`다. 앱 소스 c382011과 앱 불변 metadata-only 배포 설정 커밋 b9fe7dd를 구분하고 후자의 CI 경로 제외를 코드 CI 실패로 해석하지 않는다. [묶음·출처/보존 안내](CANDIDATE_BUNDLE.md), [검사 식별값·hash](STAGE_14_IMAGE_SCAN.md)를 따른다. 현재 상태는 **`TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`**이며 서명 provenance·원격 배포 인수가 아니다.

현재 증거 루트 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`의 `fresh-five-summary.json`, `clean-app-final-20261020-c382011/reports/`, `infra-final-20261020-c382011/reports/`가 최신 검사 근거다. 기존 19일 실패/패치 이미지·XML과 백업도 보존한다. EC2는 사용자가 ON/SSM 가능을 확인했으나 컨테이너 ps는 대기다. 원본/기존 사본·데이터는 변경하지 않았다. 다음은 현재 원격 상태 확인과 새 후보 전달·격리 runtime/기존 데이터·복귀 인수이며, 실제 교체 결정·운영 보관/비용 정책·최종 복습은 남는다.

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

## 다음 작업 — 새 후보 출처·격리 인수·14단계 종료

로컬 최종 XML/scan·clean 소스 앱/코드 CI·새 묶음/source receipt는 완료했다. 사용자 동의 범위의 후속 작업을 진행하되 원본 EC2 교체 결정과 Kafka metadata/features 승격은 별도 확인하며 현재 컨테이너 ps를 확인하지 않고 과거 값으로 원격 기동하지 않는다.

1. 완료한 코드 커밋 c382011/새 clean 앱·동일 새 DB 검사·로컬 묶음/설정 b9fe7dd receipt를 확인한다. 추가 문서/metadata 푸시는 실제 결과만 기록하고 앱 소스 변경 없는 CI 경로 제외와 코드 CI 성공을 구분한다. 새 묶음 상태를 원격 배포 인수나 서명 provenance로 바꾸지 않는다.
2. 원격 접근이 준비되면 기존 원본/후보/복귀 사본 상태와 새 이미지/파일을 읽기 전용으로 확인한다. [격리 override](../compose.deploy.acceptance.yml)/[도구](../scripts/Run-DeploymentAcceptance.sh)의 별도 프로젝트·포트·사본 bind/secret·pull/restart 경계를 유지하고 원본 named volume/8080을 공유하지 않는다.
3. 새 후보의 PostgreSQL/Flyway/JSONB·잔액/거래/Alert, Redis AOF/집계, Kafka topic·finalized features·`settlement` committed/end offset을 검증한다. Redis TTL·Kafka 메시지/그룹 만료는 [실행 안내](DEPLOYMENT_ACCEPTANCE.md)의 시각/보존 정책에 따라 해석한다. broker 교체에 `storage format`·metadata/features 승격·offset reset을 묶지 않는다.
4. 새 Boot 4/OpenSSL/LZ4 후보의 실제 health/readiness·역할 접근·이체/중복·FDS·업무 실패/DLT/ACK와 필요한 별도 구버전 복귀 사본을 인수한다. 후보가 쓴 데이터에 태그만 되돌리는 것은 복원 인수가 아니다. 이전 이미지 인수와 새 후보 결과를 구별한다.
5. 로컬 최종 XML 833개/이미지 gate는 이미 확보했다. 최종 전체 명령의 종료 증거 부재는 제한으로 명시하고 후속 변경으로 무효화된 검증만 합의한 범위에서 보완한다. 기존 819개·패치 전 7분 45초를 새 구성 결과로 옮기지 않는다. Git 제외 증거는 clean 전 별도 보존·hash 확인한다.
6. 새 후보 인수 후 실제 교체 여부와 운영 보관/정리·비용 정책을 확정하고 `STAGE_14_REVIEW.md`/종료 기록을 작성한다. 실제 원본 교체나 14단계 완료를 미리 선언하지 않는다.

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
