# 진행 상태

최종 갱신: 2026-10-04

## 현재 단계

**13단계 완료 — 커밋·푸시, GitHub 전체 테스트·이미지 빌드·보안 검사·SHA 산출물 확인 완료. 다음은 14단계 배포 설계**

완료 시각 기반 관측 집계이며 과거 판단 자동 재계산·DB 이력 재구성은 하지 않는다. 시간·이력 정책은 [FDS 집계 계약](FDS_AGGREGATION.md), 기간 초과와 복구 제한은 [복구 정책](FDS_RECOVERY.md)을 따른다.

## 13단계 원격 인수 완료 — 2026-10-04

- 코드 커밋 `5851f2b`를 `origin/main`에 푸시했다. [GitHub CI 37190222044](https://github.com/JunMass/realtime-transfer-fds/actions/runs/37190222044)의 build와 image job 모두 success다. 원격 `clean build` 7분 40초, 이미지 내부 빌드 40초를 로그로 확인했다. 로컬 전체 테스트는 반복하지 않았다.
- artifact를 내려받아 revision이 코드 커밋과 일치하고 image-id와 Grype source image ID가 동일함을 확인했다. 235개 패키지, Critical 0/High 0/Medium 73/Low 16/Negligible 3, 제외 매칭 0개. DB v6.1.10/built 2026-10-04T08:11:47Z/valid true이며 차단 기준·DB 갱신 확인을 유지했다.
- [인수 기록](STAGE_13_ACCEPTANCE.md)·[면접 복습](STAGE_13_REVIEW.md)·현재 상태 문서를 원격 완료로 동기화했다. 실제 검증 SHA는 위 코드 커밋이며 결과만 담은 후속 Markdown 커밋은 `[skip ci]`로 중복 전체 검사를 생략한다.
- 후속 변경은 Markdown 8개뿐이며 `git diff --check`와 관련 문서 9개의 상대 링크 165개/누락 0개 확인을 완료했다. 로컬 전체 빌드·컨테이너 검사는 다시 실행하지 않았다.
- 로컬 서버·DB·사용자가 만든 계좌·실제 `.env`·Slack은 변경하지 않았다. registry 게시·배포는 하지 않았다. 다음은 14단계 배포 범위와 비용/접근 제한/TLS/백업·복구 계획 결정이며 인프라를 선행 생성하지 않는다.

## 13단계 원격 마무리 착수 — 2026-10-04

- 사용자 요청으로 미커밋 11~13단계 구현·문서·테스트를 함께 버전 관리한다. 13단계가 사용하는 선행 기능을 누락하지 않으며 실제 `.env`/로컬 IDE 설정/빌드 증거는 커밋하지 않는다.
- VS Code 생성 `bin/`을 Git 제외에 추가했다. 파일 자체는 삭제하지 않았고 사용자 실행 서버·계좌 데이터·Docker 서비스는 유지한다.
- 로컬 전체 회귀 819개·이미지 실행·Linux gate는 앞 절의 기존 결과를 사용한다. 이번 마무리에서는 불필요한 로컬 전체 빌드 대신 GitHub 원격 CI의 실제 실행·산출물을 확인한다. 완료 결과는 확인 후 추가한다.

## 13-5 보안 보완 — 2026-10-04

- 사용자 승인 후 Boot 3.5.16은 유지하고 Tomcat 10.1.60/Jackson BOM 2.21.7/Netty 4.1.137.Final/PostgreSQL JDBC 42.7.12로 보안 패치를 적용했다. Tomcat 후보 10.1.58은 Maven Central에 없어 실제 릴리스·공식 공지를 확인해 10.1.60을 선택했다. 실행 JAR 내부의 실제 모듈 버전도 확인했다.
- `.\gradlew.bat clean build` **7분 31초, 87개 클래스·819개 테스트 통과(실패/오류/건너뜀 0)**. clean 전 기존 stage13 증거를 별도 임시 폴더에 복사했다. stage12Load는 반복하지 않았다.
- 패치 이미지 build 성공, `Test-ContainerImage.ps1` **약 45초 성공**: HTTP 8개·V1~V6·non-root/read-only·SIGTERM 종료. 새 합성 DB와 전용 스택만 정리했으며 기존 Compose 4개 동일 ID·healthy다.
- 같은 이전 이미지 config/DB를 Linux Grype 0.118.0으로 대조해 Critical 4/High 7(Java archive 11)만 남고 Windows binary/CPE 45개는 재현되지 않음을 확인했다. dpkg 파일 소유권도 확인했다. source adapter도 다르므로 내부 원인 확정은 하지 않는다. 비교용 DB 고정과 최종 gate의 갱신 확인을 구분한다.
- 최종 Linux gate **exit 0, Critical 0/High 0/Medium 73/Low 16/Negligible 3**. DB v6.1.10/built 2026-10-03T06:31:58Z/valid true, 자동 갱신·나이 검증·갱신 확인 필수 모두 유지했다. DB 다운로드/검증 포함 약 13분이며 경고 ignore나 gate 완화는 없다. 상세 이미지 ID·원본 보고서·비교 한계는 [인수 기록](STAGE_13_ACCEPTANCE.md)에 기록했다.
- 이 로컬 검증 당시 **13단계 로컬 인수와 면접 복습을 완료**했고 원격 CI/SHA 산출물은 확인 전이었다. 이후 위 원격 인수 절에서 완료했다. Medium 이하 결과를 취약점 0건으로 표현하지 않는다. 당시 `.env`/업무 코드/기존 DB/Slack/원격 Git은 변경하지 않았으며 커밋·푸시·배포는 하지 않았다.
- `git diff --check`, actionlint, PowerShell Parser 통과. 변경 문서 9개 상대 링크 163개/누락 0개를 확인했다. 시험용 자원은 정리했고 기존 Compose 4개만 healthy로 남아 있다.

## 13-5 종료 검증 1차 결과 — 2026-10-03

- `.\gradlew.bat clean build --offline` 8분 48초, 87개 클래스·819개 테스트 통과(실패/오류/건너뜀 0). 기존 stage12 build 증거는 clean 전에 임시 폴더로 복사했다. stage12Load 부하/장애 전용 태스크는 이번에 반복하지 않았다.
- 실제 Linux amd64 멀티스테이지 이미지 빌드 성공. build context 352.86kB, 이미지에서 복사한 JAR에 라이브러리 95개와 migration 6개가 있음을 확인했다. 검사한 파일명/이미지 Env에 제외할 비밀 입력은 없었다. 모든 파일 내용에 대한 secret scan은 아니다.
- `scripts/Test-ContainerImage.ps1`을 추가했다. 기존 전용 자원이 있으면 거절하고 메모리 일회용 자격 증명으로 새 스택을 기동·확인·정리한다. 첫 실행에서 PowerShell byte[] 응답의 JSON 해석이 실패하여 검사 코드만 보완했고, 두 번째 실행은 54초로 HTTP 8개·V1~V6·합성 계좌 잔액·non-root/read-only/tmpfs·SIGTERM 종료를 통과했다.
- Grype v0.118.0의 실제 로컬 이미지 검사 **exit 2**, Critical 15/High 41/Medium 116/Low 23/Negligible 3 매칭. 차단 대상 56개는 Java archive 11 + binary/CPE 45이며 독립 공격 경로 수가 아니다. DB schema v6.1.9/built 2026-10-02T06:31:53Z/valid true. ignore 추가나 gate 완화는 하지 않았다.
- Java 수정 후보(Tomcat/Jackson/Netty/PostgreSQL JDBC)와 실제 dpkg 패치 버전을 구분해 [인수 기록](STAGE_13_ACCEPTANCE.md)에 남겼다. Java 업데이트/호환성 검증과 Ubuntu backport·Linux scanner 판정 대조가 필요하다. 의존성 버전은 아직 변경하지 않았다.
- [면접 복습 초안](STAGE_13_REVIEW.md)을 작성했으며 **13단계 최종 완료나 14단계 배포 진행으로 처리하지 않는다.** 기존 Compose 4개 동일 ID·healthy 확인, 시험 자원과 합성 DB만 삭제 완료. 기존 `.env`/DB/Slack/서버·원격 Git은 변경하지 않았다.
- 원격 CI는 실행하지 않았다. 보안 의존성 업데이트와 재검증까지 이어갈지 사용자에게 확인을 요청했으며, 현재 테스트 통과를 보안 gate 통과로 확대하지 않는다.
- 마무리 `git diff --check`, 검증 스크립트 Parser, 신규 파일 공백 검사 통과. 변경 문서 9개의 상대 링크 160개/누락 0개를 확인했다. 기존 Java 파일 CRLF 안내 외 공백 오류는 없다.

## 13-4 CI 이미지 빌드·검사 연결 — 2026-10-03

- 기존 `.github/workflows/ci.yml` build/test job 뒤에 `needs: build` image job을 추가했다. Linux amd64 이미지에 workflow SHA 태그/revision을 부여하고 로컬 image ID를 기록한다. PR에서는 합성 merge SHA일 수 있음을 명시했다.
- full SHA 고정 Anchore Scan Action v7.4.2 + Grype v0.118.0으로 OS/Java 의존성을 검사하도록 설정했다. HIGH/CRITICAL 차단, 수정본 없는 항목 포함, 빈 ignore 목록과 필수 DB 갱신 확인을 `.github/grype.yaml`에 명시했다.
- 실패 때도 JSON 보고서와 생성된 image ID/revision/검사 요청 시각을 14일 artifact로 보관한다. 원격 이미지 게시/배포·registry 자격 증명은 추가하지 않았다. [CI 안내](IMAGE_CI.md)에 결과 확인과 미검증 범위를 기록했다.
- 공식 Action 릴리스/SHA/입력을 읽어 확인했다. 임시 actionlint 1.7.12를 공식 checksum과 대조한 뒤 `actionlint -shellcheck= -pyflakes= .github/workflows/ci.yml` 통과. YAML/표현식/Action 입력 정적 검사이며 실제 scanner/build/runner 성공은 아니다. 로컬 Python에는 PyYAML이 없어 설치하지 않았으며 전용 linter로 확인했다.
- 이번에는 이미지 build/pull/scan, 컨테이너 실행, Gradle/통합 테스트, 원격 CI 실행·커밋·푸시를 하지 않았다. 실제 보고서/취약점 조치·전체 회귀·격리 실행·면접 복습은 13-5에서 진행한다.
- 최종 actionlint 재확인 및 CI 정책 정적 확인 통과(테스트 선행, high 차단, 수정본 없는 항목 포함, 읽기 권한, push/login/실패 우회 없음). `git diff --check` 통과, 문서 7개의 상대 링크 145개/누락 0개를 확인했다.

## 13-3 격리 이미지 실행 설정 — 2026-10-03

- `compose.image-smoke.yml`을 단독 프로젝트 `fds-image-smoke`로 작성했다. 앱·DB·Redis·Kafka를 별도 네트워크/전용 DB volume으로 분리하고 앱만 loopback 18080에 공개한다. 기존 Compose와 merge하거나 기존 DB/volume을 참조하지 않는다.
- 비밀 없는 `compose.image-smoke.env`를 명시적 `--env-file`로 사용해 실제 `.env` 자동 로드를 피한다. 비밀번호/서로 다른 역할 해시는 전용 IMAGE_SMOKE 환경변수로 요구한다. prod 내부 DNS·non-root/read-only/tmpfs·자원 한도와 Consumer/FDS/알림 비활성화를 명시했다.
- [실행 안내](CONTAINER_RUN.md)에 일회용 메모리 자격 증명, 이미지 준비·기동·HTTP 확인·종료·전용 데이터 폐기 절차를 작성했다. 앱에는 Docker healthcheck가 없으므로 `up --wait`와 HTTP 준비 완료를 구분한다. 기존 DB 비밀번호/volume 재사용 주의도 기록했다.
- Docker CLI `compose --env-file compose.image-smoke.env -p fds-image-smoke -f compose.image-smoke.yml config --format json`을 가짜 값으로 메모리 파싱해 구문/프로젝트/volume/포트/사용자/읽기 전용/DB/기능 비활성화를 확인했다. 필수 변수 3개를 각각 누락한 `config --quiet`도 모두 거절됨을 확인했다. 최초 샌드박스의 CLI 실행 오류 후 승인된 정적 확인으로 통과했다. 민감값/전체 config는 출력하지 않았다.
- 실제 이미지 build/pull/up, HTTP 호출, Gradle 테스트와 전체 회귀는 실행하지 않았다. 기존 서비스·실제 `.env`·CI·Java는 변경하지 않았으며 커밋·푸시하지 않았다. 실행 가능 여부와 자원 한도 적절성은 13-5 인수에 남는다.
- `git diff --check` 통과, 신규 파일 끝 공백 0, 변경 문서 6개의 상대 링크 137개/누락 0개. 실행 안내의 PowerShell 코드 블록 6개를 Parser로 구문 검사했으며 실행하지 않았다.

## 13-2 이미지 빌드 파일 작성 — 2026-10-03

- `Dockerfile`과 `.dockerignore`를 추가했다. digest 고정 Temurin Java 21 JDK/JRE 멀티스테이지, Wrapper bootJar 전용 빌드, root 소유 읽기 전용 JAR와 UID/GID 10001 실행, exec ENTRYPOINT, prod 기본 프로필과 local-dirty revision을 구성했다.
- context는 기본 제외/필수 소스 허용 방식이다. 실제 `.env`, Git/IDE/로컬 빌드/테스트 자료를 복사하지 않는다. 기존 CI·Compose·Java·애플리케이션 설정·실행 중 서비스는 변경하지 않았다.
- 공식 registry manifest/config 조회로 base index digest·Linux amd64·Java 21.0.12.1+1 메타데이터를 확인했다. 첫 샌드박스 네트워크 조회는 거절되어 승인된 읽기 전용 조회로 확인했다. 이미지 pull/build/run은 하지 않았다.
- PowerShell 정적 검사 통과: Wrapper LF, COPY 입력 존재, Gradle 이름/버전과 정확한 JAR 경로 일치, USER/ENTRYPOINT, 신규 파일 끝 공백. `git diff --check` 통과(기존 Java 파일 CRLF 안내만 존재). 실제 Docker ignore 처리·기동·스캔·전체 회귀는 13-5에서 검증한다. Java 변경이 없어 Gradle 컴파일/테스트는 하지 않았다. 커밋·푸시하지 않았다.
- 변경 문서 5개의 PowerShell 상대 링크 검사: 128개 확인, 누락 0개. 상세 참조와 미검증 범위는 [이미지 계획](CONTAINER_IMAGE.md)에 기록했다. 다음은 기존 prod를 사용하는 격리 실행 설정/안내인 13-3이다.

## 13-1 이미지 빌드 범위 설계 — 2026-10-03

- [이미지 계획](CONTAINER_IMAGE.md)에 Java 21 멀티스테이지, bootJar 전용 산출물, non-root 실행, context 비밀값 제외, 커밋/dirty 이미지 식별, CI 검사와 종료 인수 범위를 정리했다.
- 기존 `prod` 프로필의 외부 DB/Kafka/Redis 설정을 재사용한다. 같은 Compose 네트워크의 내부 DNS/포트를 사용하고 컨테이너 내부 바인딩과 호스트 loopback 공개를 구분한다. 새 프로필·Dockerfile·CI 구현은 아직 하지 않았다.
- `git diff --check` 통과, PowerShell 상대 링크 검사로 변경 문서 5개의 로컬 링크 124개/누락 0개를 확인했다. 현재/다음 단계도 일치한다. 기존 Java 파일의 CRLF→LF 안내는 있었으나 해당 파일은 수정하지 않았다. 문서만 변경하여 Gradle 테스트·이미지 빌드·스캔·컨테이너 실행은 하지 않았다. 실제 `.env`, 기존 실행 서비스/volume, 미커밋 코드는 보존했으며 커밋·푸시도 하지 않았다.

## 12단계 종료 검증·보완 — 2026-10-02

- `.\gradlew.bat clean build --offline` **8분 6초, 87개 클래스·819개 테스트, 실패/오류/건너뜀 0**. PostgreSQL 실제 PENDING 조회의 0/1/1000/1001 경계·상태 필터·SQL timeout/회복·10만 배경 데이터 계획을 포함했다. 현재 조건에서는 기존 인덱스를 사용해 새 인덱스/migration은 추가하지 않았다.
- 별도 `stage12Load`를 실행해 S1 실제 HTTP 보안/운영 조회, S2 집중·분산 부하, S3 중복/잔액 부족을 통과했다. S2 본 회차 12개·**2,400건 모두 완료/계좌별 잔액 일치**, 별도 warm-up 240건도 통과했다. 단일 Consumer·공유 JVM·누적 데이터의 로컬 기준선이며 최대 TPS/운영 SLO가 아니다.
- 최초 별도 인수 6개 중 장애 3개 실패를 분리했다. 실제 Actuator 응답이 null을 생략하는 계약 차이는 `Measurement @JsonInclude(ALWAYS)`로 수정했다. Redis 테스트의 복구 비활성 설정, 컨테이너 stop/start 준비 영향, pool validation 대기와 watchdog 경합은 테스트만 보완했다. DB/Kafka는 pause/unpause로 포트를 보존하고 Redis도 같은 방식으로 지연을 주입한다. 운영 설정/기본 활성화·잔액 로직은 바꾸지 않았다.
- 보완 후 `.\gradlew.bat test --offline --tests '*PendingBacklogInfoContributorTest' --tests '*PendingBacklogIntegrationTest'` **1분 8초, 11개 통과**. `.\gradlew.bat stage12Load --tests '*Stage12FdsFaultIntegrationTest' --tests '*Stage12LoadIntegrationTest.owned*' bootJar --offline`에서 Kafka/Redis 인수를 통과했고, 마지막 `.\gradlew.bat stage12Load --tests '*Stage12LoadIntegrationTest.ownedDatabaseOutageAndRecovery' --offline` **59초, DB 인수 1개 통과**. 819개 전체 회귀는 null 보완 전 결과이고 이후 전체를 다시 돌렸다고 표현하지 않는다. 실패했던 범위만 재검증했다.
- S4 readiness 503/liveness 200/조회 503/UNKNOWN과 명시적 null 및 복원 후 완료, S5 발행 timeout/동일 ID 재시도와 잔액 한 번 반영, S6 Redis timeout에도 이체 commit 유지·정책상 복구·Alert 중복 방지를 확인했다. S6은 Settlement→AFTER_COMMIT 직접 호출과 보존된 이력 fixture이며 단일 HTTP/Kafka/FDS 종단 장애 실험은 아니다.
- [인수 기록](STAGE_12_ACCEPTANCE.md)에 명령/실패/보완/결과·부하 수치·쿼리 비용·보장하지 않는 범위를, [면접 복습](STAGE_12_REVIEW.md)에 핵심/설계/장애 꼬리 질문과 코드 기반 답변·1~2분 설명을 작성했다. 대화형 CLI 스크립트는 pywinpty 미설치로 재실행하지 않고 기존 자동 회귀와 과거 프로세스 증거를 구분했다.
- 검증 컨테이너는 정리됐고 기존 Compose 4개는 동일 ID·healthy를 유지했다. 실제 `.env`/서버/Slack·원격 Git은 변경하지 않았고 기존 작업/bin/도 보존했다. 보완된 bootJar를 생성했다. 다음은 13-1 설계이며 커밋/푸시는 별도 요청 전 수행하지 않는다.
- 최종 `git diff --check` 통과, 변경 문서 12개의 상대 링크 166개 누락 0개를 확인했다. API 명세에 남아 있던 인증/인가 미구현 표현도 현재의 역할 제어/고객 소유권 미구현 구분으로 바로잡았다.

## 12-7 최소 검증 도구·격리 fixture — 2026-10-02

- 테스트 전용 `Stage12Workload`/`Stage12LoadRunner`와 S2 전용 `Stage12LoadIntegrationTest`를 추가했다. 집중/분산·동시성 1/8·200건·3회, 분리 계좌 warm-up, 생성 DB 확인, 합성 UUID/계좌 fixture, READ_ONLY/REPEATABLE_READ 완료 관측과 계좌별 잔액 대조를 준비했다. 업무 코드·migration은 변경하지 않았다.
- 실행 시 기존 PostgreSQL/Kafka Testcontainers 구성과 임시 loopback 웹 서버를 사용한다. 외부 URL/DB 인자는 없고 FDS/복구/알림/수동 명령은 false, 임시 역할 토큰은 메모리에만 둔다. 결과는 build/stage12-load 아래 합성 fixture/허용된 환경 정보/요약 JSON이며 원문 예외·응답·헤더를 저장하지 않는다. 실제 기동/격리 동작 검증은 아직 남는다.
- 일반 test/build에서 부하 태그를 제외하고 별도 `stage12Load` task로 분리했다. 이 task는 단계 종료 opt-in이며 일반 전체 build 성공이 S2 부하 완료를 뜻하지 않는다. S1/S3~S7까지 모두 자동화한 것은 아니며 기존 회귀/운영 절차를 재사용하고 부족한 실제 HTTP/SQL 검증은 종료 작업에서 보완한다.
- 빠른 검증: `.\gradlew.bat test --offline --tests '*Stage12WorkloadTest' --tests '*Stage12LoadRunnerTest'` **35초 성공, XML 기준 2개 클래스·12개 테스트·실패/오류/건너뜀 0**. 전체 테스트 소스 컴파일은 했지만 통합 테스트는 실행하지 않았다. 생성 상한/분배/금액/분위수, 202와 완료 구분, 응답 불명인데 DB 반영된 경우, 관측 실패/기한, 전체 합이 같은 계좌별 오차, 비밀 제외를 대역으로 확인했다.
- `.\gradlew.bat stage12Load --dry-run --offline` **14초 성공**으로 task 연결만 확인했다. 출력의 SKIPPED는 dry-run이며 Docker/실제 부하 성공 기록이 아니다. 실제 부하·통합/전체 build·서버/DB/Slack·`.env` 변경·커밋/푸시는 하지 않았다. 기존 변경과 bin/을 보존했다.
- [도구 안내](STAGE_12_TOOLS.md)에 공유 JVM/누적 데이터·단일 Consumer·polling 지연·기한/관측 한계·아직 수집하지 않은 환경 증거를 명시했다. 계획 시나리오는 모두 NOT_RUN이다. 다음은 최신 전체 회귀 + 별도 S2 부하 + 나머지 필수 시나리오의 종료 검증·필수 보완·인수 기록·면접 복습이다.
- `git diff --check` 통과, 변경 문서 6개의 상대 링크 128개 누락 0개를 확인했다. README/개요/현재 단계/다음 작업을 종료 검증 대기로 맞췄다.

## 12-6 성능·장애 검증 계획 — 2026-10-02

- [검증 계획](STAGE_12_VALIDATION_PLAN.md)에 실제 HTTP 보안/정상 경로, 집중·분산 부하, 멱등성/업무 실패, DB/Kafka/Redis 장애·복구, PENDING SQL/캐시/비용의 7개 시나리오를 정의했다. 모두 NOT_RUN이며 실행 성공이나 12단계 완료 기록이 아니다.
- 부하는 동시성 1/8 × 집중/분산, 별도 계좌 warm-up 20건 후 200건씩 3회 반복으로 계획했다. requestId별 DB 완료와 payload, 계좌별/전체 잔액을 대조하고 202/실제 완료·HTTP 시간/완료 관측 지연·표본/고유 건수를 분리한다. 기한 초과/불명 결과를 실패 확정으로 바꾸지 않는다.
- 테스트 자원만 장애 주입, 실발송 차단, 예외 시 복원, 고정 입력/시간 상한과 증거 보존을 정했다. Kafka 단절의 readiness 한계와 Redis WARMING_UP/FDS 이력 부족의 정상 정책을 반영했다. 임의 TPS 목표/성능 개선을 미리 주장하지 않는다.
- 다음은 12-7 최소 실행 도구와 격리 fixture 구현이며 대역 기반 빠른 검증만 한다. 실제 프로세스·통합/전체 build·부하/장애 실행은 12단계 종료에 모으고 이후 인수·면접 복습 문서를 작성한다. MDC/대시보드 등 기존 장기 목표를 이번 완료로 취급하지 않는다.
- 이번 작업은 문서 5개만 변경했다. `git diff --check` 통과, 해당 문서의 상대 링크 119개 누락 0개와 현재/다음 단계 일관성을 확인했다. 컴파일·테스트·Docker·실제 DB·HTTP·서버/Slack·`.env` 변경·커밋/푸시는 수행하지 않았다. 기존 코드 변경과 bin/은 보존했다.

## 12-5 PENDING 관측 — 2026-10-02

- 인증된 info에 `backlog`를 추가했다. 완료 거래의 FDS PENDING과 알림 PENDING만 독립 SELECT로 조회하며 건수·하한 여부·DB 시각 기준 최장 대기 초·관측 시각을 제공한다. 처리 설정 네 개를 함께 표시하고 기능 비활성화 중에도 적체를 관측한다. 선점/복구/발송·FAILED/PROCESSING·Kafka lag는 포함하지 않는다.
- 시간순 최대 1,001행을 골라 count는 1,000 상한으로 표시하고 초과는 하한으로 구분한다. 성공/실패 모두 완료 후 10초 캐시하고 JVM 내 갱신을 공유한다. 조회 실패는 UNKNOWN/null이며 0건이나 이전 성공으로 위장하지 않는다. 전용 query timeout은 각 2초지만 연결 획득·직렬 조회·캐시 대기를 포함한 HTTP deadline이 아니다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*operations.*Test' --tests '*ApplicationProfileConfigurationTest' --tests '*DemoSecurity*Test'`. **40초 성공, XML 기준 11개 클래스·58개 테스트·실패/오류/건너뜀 0**. 컴파일과 빠른 단위/설정/보안 테스트만 실행했다. 빈 결과/상한 경계/실패 독립성/캐시 만료·실패 후 회복/동시 갱신 공유/JSON 필드/기동 시 DB 접근 없음/기능 플래그를 확인했다.
- JDBC 대역과 SQL 문자열 확인이며 실제 PostgreSQL 실행·실행 계획·timeout·HTTP/부하 인수는 아니다. LIMIT가 검색/정렬 비용 상한을 보장하지 않으므로 데이터 규모별 비용과 인덱스 필요성을 단계 종료 때 확인한다. migration/인덱스·외부 모니터링 서버를 선행 추가하지 않았다.
- [PENDING 관측 계약](PENDING_BACKLOG.md)과 README/개요/API/운영/설계 기록을 갱신했다. `git diff --check` 통과, 변경 문서 7개의 상대 링크 124개 누락 0개를 확인했다. 전체 build·Docker/Testcontainers·실제 DB/Slack·서버 재시작·커밋/푸시는 하지 않았다. 기존 변경·bin/·실제 `.env`·토큰은 보존했다. 다음은 성능·장애 검증 시나리오 설계이며 통합 실행은 12단계 종료에 모은다.

## 12-4 최소 처리 지표 — 2026-10-02

- 기존 Micrometer에 요청/Consumer/FDS Timer와 RETRY 결정 Counter를 추가했다. 고정 outcome/source만 태그로 사용하고 요청 ID·계좌·예외 원문·토큰은 넣지 않는다. 측정 clock은 업무 재시도 clock과 독립이며 호출당 finally에서 한 번 기록한다. registry의 등록/기록 RuntimeException은 고정 경고 한 번으로 격리하여 기존 반환/예외를 보존한다.
- 요청 ACCEPTED는 publish 정상 반환, Consumer COMPLETED_STATE는 재전달 포함 완료 상태 반환, RECOVERY_RETURNED는 복구 경로 반환일 뿐 새 이체/DLT 건수가 아니다. FDS SKIPPED·FINISH_RETURNED·INSUFFICIENT_HISTORY·ERROR와 EVENT/RECOVERY/MANUAL을 구분했다. commit 결과 불명은 ERROR 관측이지 rollback 확정이 아니다. 트랜잭션·내부 재시도·ACK 순서·수동 boolean 의미는 변경하지 않았다.
- metrics exposure를 추가하되 `/actuator/metrics/` 아래 이번 네 이름의 GET만 READER/OPERATOR에게 허용한다. 목록/다른 이름/다른 메서드/Prometheus는 계속 차단한다. 지표 미등록 시 404 가능성과 메모리 소실·표본/종단 지연 구분은 [처리 지표 계약](PROCESSING_METRICS.md)에 기록했다. 외부 모니터링 서버·DB count/적체 조회·lag·p95/p99는 추가하지 않았다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*ProcessingMetricsTest' --tests '*TransferRequestServiceTest' --tests '*TransferRecordProcessorTest' --tests '*FdsProcessingServiceTest' --tests '*DemoSecurity*Test' --tests '*ApplicationProfileConfigurationTest'`. 최종 **31초 성공, XML 기준 7개 클래스·72개 테스트·실패/오류/건너뜀 0**. 최초 compileTestJava에서 기존 직접 생성 테스트의 생성자 호환 오류를 확인해 호환 생성자를 유지했다. 통합 테스트 소스도 컴파일되지만 해당 테스트는 실행하지 않았다.
- SimpleMeterRegistry/서비스 대역으로 호출·재전달·재시도·복구 반환/오류·FDS 건너뜀/이력 부족/마무리 반환·원본 예외 보존과 고정 태그를 확인했다. 보안은 대역 endpoint에 실제 필터를 적용했다. 실제 관리 endpoint HTTP·DB/Kafka/Redis/commit 이벤트·부하 검증이 아니며 12단계 종료에 모아 실행한다.
- README/개요/설계/API/보안/운영 안내를 갱신했다. `git diff --check` 통과, 문서 8개의 상대 링크 116개 누락 0개를 확인했다. 실행 중 서버·Docker·DB·`.env`·토큰·Slack은 변경하지 않았고, 전체 build·통합 테스트·커밋/푸시는 하지 않았다. 기존 변경과 bin/은 보존했다. 새 코드는 서버 재시작 후 적용된다. 다음은 12-5 적체·지연 관측 범위 설계다.

## 12-3 운영 상태·readiness — 2026-10-01

- `TransferConsumerHealthIndicator`와 health 그룹 설정을 추가했다. readiness=readinessState/db/transferConsumer, liveness=livenessState다. 비활성 Consumer는 DISABLED/UP으로 중립 처리하고 활성 부모/자식의 누락·정지·일시정지·조회 오류는 DOWN이다. Kafka 연결/할당/lag 또는 전체 이체 완료를 증명하지 않으며 readiness 신호 자체가 API 직접 호출을 차단하지 않는다.
- 인증된 info의 `operations`에 Consumer 상태, FDS 설정·복구 scan snapshot, 알림 설정·메모리 halted·DB 목적지 상태를 제공한다. FDS는 최근 시작/종료/완료 시각과 NEVER_RUN/RUNNING/COMPLETED/FAILED/INTERRUPTED를 관측하며 기존 실패 후 재시도·배치/interrupt/트랜잭션 경계를 유지한다. 스캔 완료를 전체 거래 FDS 성공으로 해석하지 않는다.
- 목적지는 최대 한 행 SELECT와 DB 시각으로 STOPPED/COOLDOWN/OPEN을 분류한다. 누락/실패는 MISSING/UNKNOWN이고 비활성화 시 DB 조회를 생략한다. 전용 SQL timeout=2초이며 connection 획득을 포함한 HTTP 전체 deadline은 아니다. 조회로 초기화/잠금/복구/발송하지 않는다. 계좌/거래/비밀값/원문 오류를 표시하지 않는다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*operations.*Test' --tests '*FdsRecoverySchedulerTest' --tests '*FdsRecoverySchedulingConfigurationTest' --tests '*NotificationSchedulerTest' --tests '*ApplicationProfileConfigurationTest' --tests '*DemoSecurity*Test'`. 최종 **26초 성공, XML 기준 11개 클래스·63개 테스트, 실패/오류/건너뜀 0**. 초기 대역 재설정 오류와 health 그룹 테스트의 Boot probe 자동 구성 누락을 보완한 뒤 같은 범위로 통과했다.
- 메모리 내 Boot health 그룹에서 DB/Consumer 대역 DOWN과 liveness UP, 종료 준비 상태 OUT_OF_SERVICE를 검증했다. 실제 JDBC SQL/카프카 이벤트/HTTP 응답/소켓/Slack 검증은 아니며 통합 테스트·전체 build는 12단계 마지막에 수행한다. 사용자 실행 중 서버·Docker·DB·토큰·`.env`·기존 작업을 변경하지 않았고 커밋/푸시도 하지 않았다. 새 코드는 이후 웹 서버 재시작 시 적용된다.
- [운영 상태 계약](OPERATIONS_HEALTH.md), API/README/개요/보안/설계 결정을 갱신했다. 사용자 제공 12-2 수동 인증 결과도 아래에 기록했다. `git diff --check` 통과, 변경 문서 7개의 상대 링크 109개 누락 0개를 확인했다. 다음은 12-4 최소 처리 지표 설계다.

## 12-2 API 접근 제어 — 2026-10-01

사용자 수동 확인 추가: 실제 서버 시작·health 정상 응답, 무인증 계좌 조회 401, 조회자 토큰의 계좌 조회 `404 ACCOUNT_NOT_FOUND`, 조회자 빈 계좌 생성 요청 403, 실행자 같은 요청 `400 INVALID_REQUEST`(필수 필드 오류)를 확인했다. 사용자 제공 결과이며 에이전트가 서버를 재기동/직접 HTTP 호출한 검증이 아니다. 계좌 생성·실제 이체 쓰기 검증을 수행한 것으로 해석하지 않는다.

- 표준 Spring Security Bearer 필터 + 로컬 `DemoTokenIntrospector`를 추가했다. 서로 다른 두 난수 토큰의 SHA-256 hex만 외부 주입하며 누락/형식 오류/동일 해시는 웹 기동을 거절한다. 고객 로그인/JWT/만료/개인별 회수는 추가하지 않는다. 토큰 원문을 principal 속성/응답/설정 오류에 넣지 않는다.
- 조회는 READER/OPERATOR, 계좌 생성·이체 POST는 OPERATOR만 허용한다. 정확한 health/liveness GET만 공개하고 readiness/info GET은 조회 권한을 요구한다. 미등록 경로·메서드는 기본 거절한다. 401/403 JSON·no-store와 401 Bearer challenge, 내부 ERROR dispatch와 직접 /error 차단을 구현했다.
- 헤더 인증만 허용하고 query/form/cookie·Basic·폼 로그인·세션 저장을 사용하지 않는다. 이 조건에서 CSRF 비활성화, cross-origin 거절, local 127.0.0.1 바인딩을 적용했다. non-web 컨텍스트는 웹 보안 Bean을 만들지 않는다. 실제 운영 CLI 재실행은 하지 않았다.
- 기존 Controller 테스트는 실행자 권한으로 유지하고 별도 실제 토큰 필터 테스트에서 무인증/오토큰/역할별 조회·쓰기·서비스 호출 차단/미등록 경로·메서드/토큰 전달 위치/세션 미생성/CORS/ERROR dispatch를 확인했다. Actuator 경로 테스트는 대역 Controller를 쓰므로 실제 health contributor 연결 검증이 아니다.
- 검증 명령: `.\gradlew.bat test --offline --tests '*DemoTokenIntrospectorTest' --tests '*DemoSecurity*Test' --tests '*AccountControllerTest' --tests '*TransferControllerTest' --tests '*TransferResultControllerTest' --tests '*ApplicationProfileConfigurationTest'`. 최종 **53초 성공, XML 기준 7개 클래스·65개 테스트·실패/오류/건너뜀 0**. 최초 의존성 다운로드 실행의 테스트 컴파일 오류와 다음 실행의 테스트 MVC 구성 누락을 수정한 뒤 같은 범위로 통과했다.
- [데모 보안/토큰 준비](DEMO_SECURITY.md), API 계약·README·개요·설계 결정을 갱신했다. 실제 `.env` 직접 열람/수정·토큰 생성·DB/Slack·Docker·통합 테스트·전체 build·커밋/푸시는 하지 않았다. 기존 11단계 변경과 `bin/`은 보존했다. 소단계 빠른 검증이며 실제 웹 소켓/관리 endpoint·non-web CLI/DB/Kafka/Redis 회귀는 12단계 종료에 남긴다.
- 문서 검증: `git diff --check` 통과, 문서 6개의 상대 링크 101개 누락 0개, PowerShell 예제 2개 구문 오류 0개(실제 토큰 생성/서버 실행 없이 Parser만 사용).

## 12-1 보안·운영 범위 — 2026-10-01

- 사용자가 접근 제한 데모를 선택해 [DEMO_SECURITY.md](DEMO_SECURITY.md)에 범위를 확정했다. READER는 합성 계좌/결과 조회, OPERATOR는 조회+계좌 생성/초기 잔액+이체 요청, 운영 CLI는 별도 호스트 접근/비밀 검증으로 분리한다. 고객 계좌 소유권·회원가입·JWT 발급/외부 IdP는 추가하지 않는다.
- 공개 최소 health 경로와 그 밖의 기본 거절, 로컬 바인딩/원격 암호화·접근 제한, 비밀값/로그 정책, 12-2 검증 기준을 정했다. 상세 인증 방식/CSRF/CORS/설정 키는 12-2 구현 범위다.
- 실제 Controller 4개 API, build.gradle의 보안 의존성 부재, Actuator 노출 설정과 Compose loopback 포트를 읽어 현재 상태와 계획을 구분했다. 현재 HTTP 인증/인가는 없으므로 공개 서비스로 취급하지 않는다.
- 문서만 변경했으며 코드/의존성/환경변수/DB/방화벽 변경·실발송·컴파일/테스트·커밋/푸시는 하지 않았다. 기존 11단계 변경과 사용자 데이터는 보존했다.
- 검증: `git diff --check` 통과, 변경 문서 6개의 상대 링크 98개 누락 0개. OWASP REST/Authorization과 Spring Security CSRF 공식 자료를 정책 근거로 확인했다.

## 11단계 실발송 확인·마무리 — 2026-10-01

- 사용자가 직접 격리 PostgreSQL `fds-slack-test-db`(25432/slack_test)를 준비하고 실행 JAR의 migration으로 테이블을 생성했다. 합성 Alert 1건을 직접 삽입한 뒤 notification/dispatch를 이번 실행에만 활성화했다. max-attempts=1·빈 retry-delays·batch-size=1이며 기존 Consumer/FDS는 껐다.
- 사용자 제공 증거: Slack 실제 수신, alertId=1/transferId=1, notification_status=SENT, attempt_count=1, failure_code=NULL, sent_at=`2026-10-01 07:37:38.019147+00`(한국 16:37:38). 16:40:27의 JPA/Hikari 정상 종료 로그도 확인했다. 에이전트가 실발송을 반복하거나 DB를 다시 조회하지 않았다.
- 합성 Alert 이후 경로의 실제 Slack 확인이며 이체/Kafka/FDS부터 시작한 통합 실발송은 아니다. 사용자는 새 Webhook을 로컬 `.env`에 넣었다고 확인했으며 비밀 URL은 문서에 기록하지 않는다. 구 URL 폐기는 안내했지만 별도 API 검증하지 않았다.
- 인수 기록·복습·정책·운영 안내·README·개요·설계 결정의 현재 보류 표시를 완료로 갱신했다. 과거 9월 30일의 보류 기록과 726개 테스트 결과는 당시 이력으로 유지했다.
- 이번 변경은 문서만 수정했다. 코드/설정 변경·테스트 재실행·외부 발송·커밋·푸시는 하지 않았다. 사용자 테스트 DB는 삭제하지 않았다. 다음은 12-1의 운영 모델/권한 범위 결정이며 미결정 보안을 선행 구현하지 않는다.
- 문서 검증: `git diff --check` 통과, 변경 문서 8개의 상대 링크 92개 누락 0개. 현재 완료/다음 단계 표현과 과거 검증 이력을 구분했다.

## 11-6 자동 검증·복습 — 2026-09-30

- 사용자 요청으로 대단계 종료 통합 검증을 실행했다. Docker가 사용자 설치 경로로 이동해 CLI를 찾지 못했으나 사용자 기동 후 `C:\Users\jws02\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe`에서 엔진 29.6.2를 확인했다. 재설치/기존 데이터 삭제는 하지 않았다.
- NotificationIntegrationTest와 SlackHttpIntegrationTest 추가. 최초 두 클래스 15개 테스트는 51초에 통과했다. 실제 선점 commit/트랜잭션 밖 HTTP, 동시 선점, 마지막 시도의 목적지 대기, 만료/늦은 결과, 수동 한도와 감사 실패 rollback, JSON/429/redirect/503/응답 timeout·크기 제한을 확인했다.
- V5→V6 기존 상태/evidence 보존·후보 SQL 검증을 추가한 뒤 `.\gradlew.bat clean build --offline` **7분 30초 성공**. XML 기준 **73개 클래스·726개 테스트, 실패/오류/건너뜀 0**. 새 DB 10개·HTTP 7개 포함. 상속 테스트 재실행이 포함된 실행 수이며 고유 시나리오 수와 구분한다.
- `python scripts/verify_stage11_smoke.py --docker '<확인한 Docker CLI 경로>'` **4개 인수 묶음 통과**: 실제 대화형 비밀 거절, ID 확인 거절, 독립 JVM의 만료된 수동 작업 복구/예산 보존, 검토 없는 resume 거절 및 cooldown 보존 재개. 성공 RETRY/Slack 전송은 실행하지 않았다. 임시 DB 컨테이너와 검증 JVM은 종료/정리했고 기존 Compose DB/.env/bin/은 보존했다.
- [인수 기록](STAGE_11_ACCEPTANCE.md)과 [복습·예상 면접 질문](STAGE_11_REVIEW.md)을 작성했다. 사용자의 질문에 따라 [운영 안내](NOTIFICATION_OPERATIONS.md)에 직접 콘솔/DB 변화를 확인하는 방법도 추가했다.
- 실제 Slack 채널은 사용자가 아직 준비하지 않았다고 답해 보류했다. 실제 외부 요청·기본 활성화·운영 DB V6 이관·커밋·푸시는 하지 않았다. 전체 자동 검증 성공을 실제 Slack 연동 완료로 취급하지 않는다.

## 11-5 복구·수동 명령 — 2026-09-29

- 스캔 시작 시 만료 PROCESSING을 FAILED/OUTCOME_UNKNOWN으로 정리하고 남은 자동 예산만 예약한다. 미기록 Retry-After 가능성 때문에 목적지를 중단하며 무조건 자동 재개하지 않는다. 수동 소진/만료에는 새 예약이나 기회 환불이 없다.
- 결과 commit 실패에는 새 읽기 트랜잭션으로 동일 시도를 재확인하지만 재전송/추측한 FAILED 기록은 하지 않는다. 스케줄러는 보수적으로 정지한다.
- 비공개 대화형 일회 명령 RETRY/RECOVER/RESUME을 추가했다. 대상 ID 재확인·운영 라벨/고정 사유·공유 비밀 검증과 non-web/일반 작업 비활성화/작업자 종료·중복 위험 확인을 요구한다. RESUME은 대기 제한 검토도 요구하고 기존 cooldown을 지우지 않는다. 개인 인증/RBAC나 타 JVM 종료 검증은 아니다.
- 수동 선점/표식/시작 감사와 결과/종료 감사는 각각 같은 트랜잭션이다. Alert당 추가 한 번만 허용하며 자동 예약이 있는 FAILED·SENT·PROCESSING은 수동 선점하지 않는다. 감사 실패는 전파한다. 실제 rollback/원자성 증명은 11-6에 남긴다.
- 검증: `.\gradlew.bat test --offline --tests '*Notification*Test' --tests '*Slack*Test' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 최종 성공(35초), XML 기준 **15개 클래스·160개 실행, 실패/오류/건너뜀 0**. 복구 테스트 클래스에서 상속한 기존 상태 테스트 13개 재실행을 포함한 수치다. 컴파일·대역 기반 전이/호출 순서/설정/비밀 검증이며 실제 SQL/HTTP 테스트가 아니다.
- [운영 안내](NOTIFICATION_OPERATIONS.md)를 추가하고 정책·개요·README를 갱신했다. Docker·통합 테스트·전체 build·실제 Slack 전송·커밋·푸시는 하지 않았다. 기존 변경·`.env`·`bin/`은 보존했다.

## 11-4 전송 흐름 연결 — 2026-09-29

- 후보 조회 → 목적지/Alert 잠금과 선점 commit → 트랜잭션 밖 HTTP → 별도 결과 commit을 연결했다. DB 시각과 destination → alert 잠금 순서를 사용하고, 순차 스케줄러는 batch 상한을 적용한다.
- 429 목적지 대기는 Alert 횟수 소진과 무관하게 저장한다. 만료한 시도는 Alert를 덮어쓰지 않지만 목적지 중단/대기 제한은 반영한다. 응답 이후에도 최소 전송 간격을 적용한다.
- 저장/예상 밖 실행 오류에는 해당 스케줄러를 정지한다. 미해결 PROCESSING이 하나라도 있으면 재시작 뒤에도 새 선점을 차단한다. 만료 복구·결과 재확인·수동 실행은 11-5에 남으며 현재 자동으로 이 차단을 해제하지 않는다.
- 자동 전송에는 `app.notification.enabled=true`와 `app.notification.dispatch.enabled=true`가 모두 필요하다. 둘 다 기본 false이며 실제 Slack 전송·기존 PENDING 소비를 활성화하지 않았다.
- 검증: `.\gradlew.bat test --offline --tests '*Notification*Test' --tests '*Slack*Test' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(35초). XML 기준 **13개 클래스·132개 테스트, 실패/오류/건너뜀 0**. 신규 28개를 포함하며 컴파일·대역 기반 순서/실패/설정 검증이다. 실제 DB 잠금/commit·V6 적용·네트워크 동작 검증은 아니다.
- Docker·통합 테스트·전체 build·실제 Slack·커밋·푸시는 수행하지 않았다. 기존 변경과 `.env`, `bin/`을 보존했다.

## 11-3 전송 클라이언트 완료 — 2026-09-29

- SlackDeliveryResult에 성공/안전한 원인/Retry-After/목적지 중단 여부를 담고 모순된 조합을 거절한다. DB 상태나 재시도 횟수를 변경하지 않는다.
- SlackWebhookEndpoint는 HTTPS·정확한 hooks.slack.com 호스트·정해진 services 경로만 허용한다. user-info/port/query/fragment/인코딩 우회는 거절하고 toString/오류 원인에 비밀 URL을 포함하지 않는다. 알림 true일 때만 SLACK_WEBHOOK_URL을 필수 검증하고 클라이언트/Formatter Bean을 만든다. Bean 생성만으로 전송하지 않는다.
- SlackWebhookClient는 Jackson JSON POST, redirect 금지, 설정된 timeout과 응답 전체 완료 대기 한도, 응답 4096바이트 제한을 적용한다. 한 호출에서 sendAsync 한 번만 실행하며 자체 재시도/DB 접근/스케줄러는 없다. timeout/취소가 외부 전송 취소를 보장하지 않는다.
- 200/ok 성공, 429 대기값 보존 또는 잘못된 헤더에 목적지 중단, 5xx 제한 재시도 분류, 입력 오류/목적지 거절/예상 밖 응답을 구분한다. 연결 거절·연결 timeout 이외 전송 오류는 보수적으로 결과 불명이다. interrupt는 취소 시도 후 interrupt 플래그와 안전한 예외로 상위에 전파한다. 원문 응답/예외/URL은 결과/로그에 담지 않는다.
- 실제 Slack·가짜 HTTP 서버·DB/Docker·전체 build는 실행하지 않았다. 전송/헤더/timeout 검증은 HttpClient 대역을 사용하며 실제 네트워크 동작은 11-6에 남긴다. 기존 11-1/11-2 변경과 .env·bin/은 보존하고 커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat test --offline --tests '*Slack*Test' --tests '*NotificationPropertiesTest'` 성공(34초), XML 기준 **5개 클래스·73개 테스트, 실패/오류/건너뜀 0**. URL 거절/비밀값 비노출, 조건부 Bean, JSON POST, 성공/오류/429 헤더, timeout 취소, interrupt 플래그, 응답 크기 제한을 대역으로 확인했다. 실제 네트워크 재시도나 TLS/timeout 효력을 입증한 것은 아니다.

## 11-3 첫 작업: 메시지 Formatter — 2026-09-29

- 사용자 요청으로 SlackMessageFormatter만 구현했다. 저장된 Alert에서 알림/거래 ID·허용된 규칙 코드·위험 점수·UTC 생성 시각·이력 상태를 문자열로 만든다. 사기 확정/확률이 아니라는 문구를 포함한다.
- historyStatus는 AVAILABLE/WARMING_UP만 표시하고 누락·미확인·잘못된 타입은 UNKNOWN으로 둔다. 전체 evidence·계좌·금액·임의 문자열을 출력하지 않는다. 알 수 없는 규칙과 저장 식별자/시각 누락은 안전한 고정 오류로 거절한다.
- 순수 Formatter이며 Spring Bean/DB 조회/상태 변경/JSON 직렬화/HTTP 전송을 추가하지 않았다. 후속 서비스는 필요한 연관 ID가 읽기 가능한 상태에서 호출해야 한다. 실제 lazy loading 경로 검증은 후속 통합 범위다.
- 11-3 전체 완료가 아니다. 다음은 SlackDeliveryResult와 Webhook 설정/HTTP 클라이언트다. 기존 11-1/11-2 변경·.env·bin/을 보존하고 Docker·통합 테스트·실제 Slack 전송·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat test --offline --tests '*SlackMessageFormatterTest'` 성공(34초), 단위 11개·실패/오류/건너뜀 0. 정상 메시지·이력 부족/미확인·허용 규칙·임의 멘션/URL 거절·민감 필드 제외·필수 metadata를 확인했다. `git diff --check` 통과. 실제 HTTP/DB 동작 검증은 아니다.

## 11-2 알림 저장 구조·상태 전이 — 2026-09-28

- V6에 FraudAlert 알림 metadata/PROCESSING/CHECK와 단일 목적지 제어 테이블을 추가했다. 기존 V1~V5·상태·evidence는 보존하며 기존 SENT의 시각을 추측하지 않는다. 실제 migration은 실행하지 않았다.
- FraudAlert에 자동 선점/결과/만료 전이를 추가했다. 시도 번호·기한을 검사해 늦은 쓰기를 거절하고 정확한 재시도 가능 코드/시각/횟수로 재선점을 제한한다. 수동 사용 표식은 자동 예산 부활을 막으며 실제 수동 실행/감사는 11-5 범위다.
- NotificationDestination은 URL 없이 중단 사유와 전송 재개 시각을 보관한다. cooldown을 단축하지 않고 운영 resume 전이도 대기 시각을 보존한다. 실제 잠금/운영 승인/영속 서비스는 아직 없다.
- app.notification 초기 설정과 유효성 검증을 추가했다. 기본 false를 유지하며 HTTP·Repository·스케줄러·Webhook 설정/연결은 추가하지 않았다. 문서에 구버전 작성자 종료와 DB 검증 보류를 명시했다.
- 새 패키지 폴더 생성은 권한 오류 후 해당 3개 폴더 생성 권한으로 진행했다. 기존 11-1 문서 변경·.env·bin/을 보존했다. Docker·통합 테스트·전체 build·DB 적용·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FraudAlertNotificationTest' --tests '*NotificationDestinationTest' --tests '*NotificationPropertiesTest' --tests '*FraudAlertServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(32초). XML 기준 **5개 클래스·46개 테스트, 실패/오류/건너뜀 0**. 객체 전이·설정 바인딩과 기존 Alert 서비스 회귀이며 실제 DB 영속/동시성 검증은 아니다. `git diff --check`와 변경 문서 상대 링크 검사도 통과했다.

## 11-1 Slack 알림 정책 — 2026-09-28

- [Slack 알림 정책](SLACK_NOTIFICATION.md)을 정리했다. commit된 Alert당 알림 하나, DB 기반 선점/재시작 복구, 트랜잭션 밖 HTTP, 제한 재시도와 목적지 cooldown/중단, 수동 한 번과 감사 경계를 후속 구현 계약으로 정했다.
- 초기 자동 3회·30/120초 backoff·30초 기한·단일 순차 작업자이며 응답 유실 시 중복 가능성을 허용하되 전달을 보장하지 않는다. 기존 Alert UNIQUE를 Slack exactly-once로 설명하지 않는다.
- 기존 NotificationStatus는 PENDING/SENT/FAILED다. PROCESSING·시도 metadata·목적지 제어의 저장 구조는 11-2에서 추가하며 이번에는 구현하지 않았다. 실제 Slack 연결은 11-6 테스트 채널에서 확인한다.
- 문서만 변경했다. 코드·migration·설정·테스트·Docker·Slack 호출·커밋·푸시는 하지 않았다. 10단계 563개/프로세스 4개 통과는 과거 근거이며 이번 정책의 검증 결과가 아니다. 기존 bin/을 보존했다.
- 검증: `git diff --check` 성공, 변경 문서 5개의 상대 링크 73개 누락 0개. README·개요·진행·결정·정책의 11-1 설계 완료/11-2 다음 작업 및 실제 전송 미구현 표시를 대조했다. 공식 Slack Webhook/Rate limits 문서의 성공 응답·429/Retry-After·비밀값 취급을 확인했다.

## 10단계 최종 인수 완료 — 2026-09-28

커밋 인수인계: 사용자 요청으로 10단계 구현·migration·테스트·인수 스크립트·문서를 함께 커밋 대상으로 정리했다. `.env`와 IDE 생성물 `bin/`은 제외하고 보존한다. 이번 Git 작업에서는 테스트를 재실행하지 않았으며 위 전체 563개와 별도 프로세스 인수 4개 묶음의 근거를 유지한다. 커밋 ID와 실제 원격 반영 여부는 `git log -1 --oneline` 및 `git status -sb`로 확인한다.

- 사용자 요청으로 남은 CLI·JVM 재시작·commit 응답 유실 검증을 수행했다. Docker가 꺼져 있어 시작 후 엔진을 확인했고 기존 Kafka/Compose 데이터는 변경하지 않았다.
- `scripts/verify_stage10_smoke.py` 추가. Windows pywinpty 가상 콘솔로 실제 JAR/JVM을 실행하며 새 임시 PostgreSQL/Redis와 loopback TCP 중계기를 사용한다. 수동 선점 INSERT 뒤 서버의 COMMIT 완료 응답을 관측한 정확한 연결에서 응답 보류/유실을 주입한다. 애플리케이션 예외 대역으로 대체하지 않았다.
- `.\gradlew.bat bootJar --offline` 성공(9초, 4개 UP-TO-DATE). `python scripts/verify_stage10_smoke.py --docker '<Docker CLI 전체 경로>'` 성공: **4개 인수 묶음 통과**, 종료 코드 0. 잘못된 비밀값·숨김 입력/종료, 정상 수동 실행/새 JVM 중복 거절, JVM 종료 뒤 실제 타이머의 만료 마감/PENDING 복구, 실제 TCP commit 응답 유실 뒤 상태 보존/재시작 마감을 확인했다. 잔액 90.00/10.00 유지, 수동 감사 3건, 중단/응답 유실 거래 Alert 0건이다.
- 이번에 애플리케이션 코드는 바꾸지 않았다. 기존 전체 58개 클래스·563개 통과와 별도의 프로세스 인수 결과이며 전체 테스트를 불필요하게 반복하지 않았다. 상세 조건·재현 방법·보장하지 않는 범위는 [인수 결과](STAGE_10_ACCEPTANCE.md)를 따른다.
- 생성 컨테이너/임시 volume은 소유 label과 ID 확인 후 정리했다. 기존 Kafka healthy, 기존 정지된 Compose 컨테이너·.env·bin/을 보존했다. Docker Desktop은 켜 두었고 커밋·푸시는 하지 않았다.
- 최종 문서/스크립트 점검: `git diff --check`, Python AST 구문 검사 성공. 주요 문서 9개의 상대 링크 85개에서 누락 0개이며 현재 상태·다음 작업을 10단계 완료/11단계 정책 설계로 맞췄다.

## 10단계 대단계 자동화 검증 — 2026-09-28

- Docker 엔진이 처음에는 꺼져 있어 Docker Desktop 시작 후 준비 상태를 확인했다. 기존 Kafka healthy는 보존하고 PostgreSQL/Redis/Kafka Testcontainers만 검증에 사용한다. 로컬 DB에 migration을 실행하거나 기존 메시지를 소비하지 않는다.
- FdsRecoveryIntegrationTest에 V3→V5 기존 데이터 보존/CHECK, 후보 SQL, SKIP LOCKED와 동시 선점, 만료 회수/늦은 완료, 수동 기회/감사 rollback/만료 마감, 감사 정렬/완료 우선, 조회 스냅샷을 추가했다. 기존 9단계 8개 테스트를 상속하므로 전체 개수를 모두 새 시나리오라고 표현하지 않는다.
- 첫 통합 실행: 19개 중 2개 실패(1분 4초). 실제 RedisCommandExecutionException이 `ERR FDS_WRONG_KEY_TYPE`를 반환해 분류기가 일반 실패로 기록했고, 조회 스냅샷 테스트는 abstract Repository 메서드에 callRealMethod를 시도했다.
- Redis 명령 예외 타입에서 정확한 `ERR ` 접두사만 제거한 뒤 기존 허용 목록을 적용하도록 수정했다. 스냅샷 테스트의 count는 동일 트랜잭션에 참여하는 JdbcTemplate으로 읽도록 수정했으며 원래 Repository count 동작은 다른 실 DB 조회 테스트로 확인한다.
- 재검증 `.\gradlew.bat test --offline --tests '*FdsRecoveryIntegrationTest' --tests '*FdsFailureClassifierTest'` 성공(1분 8초), 통합 19개+분류기 단위 22개 통과. 이후 실제 Redis 반영 후 주입 DB 잠금 실패/재시도, 결과 불명 상태 보존, 실제 Spring 타이머 호출 테스트를 추가해 전체 build에 포함했다.
- [10단계 복습·면접 질문](STAGE_10_REVIEW.md)과 [인수 범위/잔여 항목](STAGE_10_ACCEPTANCE.md)을 작성했다. 실제 CLI 숨김 입력/프로세스 종료, 실제 JVM 재기동/commit 응답 유실 검증을 자동화 테스트와 구분한다. 전체 결과는 아래에 기록한다.
- 최종 `.\gradlew.bat clean build --offline` 성공: **8분 28초, 58개 클래스·563개 테스트, 실패/오류/건너뜀 0**. PostgreSQL·Redis·Kafka 회귀를 포함한다. FdsRecoveryIntegrationTest는 21개(기존 상속 8개+신규 13개), 분류기 22개, 예약 설정 7개다. 실제 타이머 테스트의 DB/처리 서비스는 대역이며 실제 SQL/Redis 스캔은 별도 통합 테스트로 검증했다.
- V4/V5는 격리된 테스트 DB에서 검증했다. 로컬 DB 이관·Consumer/FDS 활성화는 하지 않았다. 종료 시 테스트 컨테이너는 정리되고 기존 Kafka healthy만 남았다. 기존 .env·bin/과 작업 변경을 보존했으며 커밋·푸시는 하지 않았다.
- 후속 문서 마무리: 앞선 도구 사용 한도로 누락된 최종 결과를 반영하고 기존 XML 보고서의 563개/실패 0을 재집계했다. 이번에는 문서만 수정하며 빌드·테스트·Docker 실행은 반복하지 않는다. 하위 소단계의 미검증 표기는 당시 이력이며 최신 검증 범위는 이 절과 인수 문서를 따른다.
- 문서 검증: `git diff --check` 성공, 변경 문서 9개의 상대 파일 링크 82개에서 누락 0개. README·개요·진행·정책·API·복습의 자동화 완료/운영 인수 잔여 구분을 맞췄다. 이번 문서 정리에서도 커밋·푸시는 하지 않았다.

## 10-6 수동 복구 경계/운영 안내 — 2026-09-28

- 공개 HTTP 대신 opt-in 일회성 ApplicationRunner를 추가했다. non-web/FDS 활성화/자동 스캔 및 Consumer 비활성화 모드만 허용하며 대화형 콘솔의 공유 비밀값을 외부 SHA-256 설정과 비교한다. 대상 ID 재확인과 제한된 operator 라벨·고정 사유를 요구하고 context를 닫는다. 개인별 인증은 아니며 OS 접근 제한/작업 승인을 전제로 한다.
- V5는 fds_manual_used와 거래당 PK인 수동 실행 감사 테이블만 추가한다. 기존 상태·횟수·원인은 바꾸지 않는다. metadata가 있는 완료 거래의 자동 한도 소진·재시도 시각 없음·확인된 일시 실패·기본 5분 이내 조건만 한 번 허용한다. 같은 행 잠금/기한/시도 번호와 기존 실행 경로를 사용한다.
- 선점과 사유/시작 감사를 같은 트랜잭션에 저장하고 finish/fail/만료 마감의 결과 감사도 상태 변경과 묶었다. 감사 쓰기 건수가 1이 아니면 실패시킨다. 실제 원자성/rollback은 아직 미검증이다. 수동 시도 후 자동 한도가 변경돼도 새 예산을 주지 않으며 만료 시 재실행 없이 마감한다.
- [수동 운영 안내](FDS_MANUAL_RECOVERY.md)에 승인·비밀값·실행 명령·결과 해석·장애/만료 대응을 기록했다. 비밀값 확인은 앱 시작/Flyway 권한을 대신하지 않고 시작 DB 접근은 프롬프트 이전에 발생할 수 있다. 실제 명령/DB 데이터는 실행·변경하지 않았다.
- V5 실제 적용·콘솔/동시성·감사 rollback·재시작 검증은 10단계 전체 검증에 남긴다. 이번에는 소단계 단위 테스트만 수행하며 Docker·앱 실행·전체 build·커밋·푸시를 하지 않는다. 기존 변경·.env·bin/을 보존한다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsManual*Test' --tests '*AccountTransferFds*Test' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FdsRecovery*Test' --tests '*TransferResultServiceTest'` 성공(40초). XML 기준 **10개 클래스·96개 테스트, 실패/오류/건너뜀 0**. 최초 42초 통과 후 감사 쓰기 건수 확인을 보완하고 동일 범위를 재검증했다. 모의 JDBC/설정과 Entity 전이 검증이며 실제 DB 원자성이나 콘솔 동작 검증이 아니다.

## 10-5 결과 조회 — 2026-09-28

- GET /api/transfers/requests/{requestId}와 응답 DTO·조회 Service를 추가했다. 완료 거래 우선, 메시지 FINAL_FAILURE만 있으면 UNKNOWN, 둘 다 없으면 404 결과 미확인이다. FDS 실패를 이체 실패로 표현하지 않으며 UNKNOWN은 응답용 enum에만 존재한다.
- 조회 Service는 독립 readOnly/REPEATABLE_READ/10초 트랜잭션이다. 거래/FDS/Alert 수와 감사 조회를 같은 DB 스냅샷에서 읽도록 선언했다. 계좌 관계나 Alert evidence를 응답에 직렬화하지 않는다. 이체/이벤트/복구 서비스를 호출하지 않는다.
- 메시지 감사는 requestId·FINAL_FAILURE·FAILED로 한정하고 createdAt DESC/id DESC의 첫 행을 선택한다. 완료 거래가 있으면 감사는 조회하지 않는다. FDS/메시지 코드는 기존 enum 허용 목록을 쓰고 알 수 없는 저장값은 안전한 일반 코드로 치환한다.
- 예상 밖 거래 상태는 503, 저장소와 트랜잭션 시작/종료 오류도 조회 Controller 범위에서 503으로 변환한다. 원문 예외를 응답/해당 오류 로그에 넣지 않는다. 성공/404/503은 no-store이며 아직 인증/인가가 없어 로컬·접근 제한 데모 범위다.
- 실제 DB 스냅샷·감사 정렬·Alert count SQL은 단계 종료 통합 검증 대상이다. 기존 변경·.env·bin/·기본 비활성화를 보존한다. Docker·V4 적용·앱 실행·통합 테스트·전체 build·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*TransferResult*Test' --tests '*TransferControllerTest' --tests '*AccountControllerTest'` 성공(1분 6초). XML 기준 **4개 클래스·40개 테스트, 실패/오류/건너뜀 0**. 조회 Service·MockMvc와 기존 접수/계좌 API 회귀를 포함한다. DB는 mock이며 트랜잭션 애너테이션 확인을 실제 DB 스냅샷 검증으로 표현하지 않는다.

## 10-4 제한된 복구 스캔 — 2026-09-27

- FdsRecoverySchedulingConfiguration은 aggregation.enabled와 recovery.enabled가 모두 true일 때만 스케줄러와 예약 기능을 등록한다. 기본 false는 유지한다. 최초 대기도 scan-interval(기본 30초)이며, 이후 배치 완료 후 같은 간격으로 실행하는 fixed delay다.
- FdsRecoveryCandidates가 REQUIRES_NEW/readOnly/10초 조회에서 DB statement_timestamp() 기준 유예 PENDING·재시도 도래 일시 FAILED·non-null 기한 만료 PROCESSING의 ID만 최대 batch-size(기본 20개) 반환한다. 완료 시각/ID 순서이며 실제 선점은 기존 recover의 행 잠금 안에서 재검사한다.
- 기간/횟수 초과 행도 후보에서 미리 제외하지 않아 기존 claim 경로가 종료할 수 있게 한다. 기한 없는 기존 PROCESSING은 제외한다. 별도 스캔 트랜잭션 종료 뒤 거래별 recover를 순차 실행하며 배치 전체를 하나의 트랜잭션에 묶지 않는다.
- 후보 조회 실패는 해당 회차를 종료하고 다음 회차에 재조회한다. 개별 복구 실패는 나머지 후보를 계속 처리한다. 로그는 거래 ID/예외 타입만 남기고 예외 원문은 출력하지 않는다. interrupt를 보존하고 다음 후보 실행을 멈춘다.
- 단일 인스턴스 기준이다. 여러 인스턴스의 전역 배치 상한/분산 스캔 락/공정성을 보장하지 않는다. 오래 잠긴 선두 후보나 반복 장애가 있으면 뒤 후보가 지연될 수 있다. SQL 성능·실제 DB 시간 경계·스캔/Listener 경쟁은 대단계 종료 검증 범위다.
- 기본 비활성화·기존 변경·.env·bin/을 보존했다. V4 적용·Docker·앱 실행·통합 테스트·전체 build·커밋·푸시는 하지 않는다. 초기 단위 실행은 62개 중 2개가 mock JdbcTemplate의 Spring 초기화 호출을 DB 작업과 구분하지 못해 실패했고 해당 검증을 수정했다. 최종 결과는 아래에 기록한다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsRecovery*Test' --tests '*FdsProcessingServiceTest' --tests '*FdsStateServiceTest' --tests '*ApplicationProfileConfigurationTest'` 성공(31초), XML 기준 **7개 클래스·62개 테스트, 실패/오류/건너뜀 0**. 모의 타이머로 30초/1500ms fixed delay 등록, 두 활성화 조건, 배치 상한/실패 격리/interrupt, 후보 SQL 바인딩을 확인했다. 실제 SQL 실행·시간 경과·DB 트랜잭션을 검증한 것은 아니다.

## 10-3 복구 선점·오류 분류 — 2026-09-27

- AccountTransfer.claimFds가 잠금 안에서 최초/복구 공통 판단을 한다. 복구 PENDING은 완료 후 30초 유예, FAILED는 확인된 일시 장애 코드와 nextRetryAt 도래, PROCESSING은 non-null 기한 만료가 필요하다. 기한 없는 기존 PROCESSING과 완료/종료 실패는 변경하지 않는다.
- 최초 포함 최대 3회와 집계 allowedLateness(기본 5분)를 적용한다. 정확히 5분이면 선점 가능하고 초과 시 FDS_EVENT_TOO_OLD로 마감한다. 만료된 마지막 시도는 FDS_LEASE_EXPIRED로 종료해 영구 PROCESSING을 방지한다. 실패의 횟수 소진은 마지막 원인을 유지하고 nextRetryAt을 비운다. 실제 이체 상태·잔액·기존 Alert는 변경하지 않는다.
- FdsStateService.beginRecovery는 recovery.enabled=true일 때만 동작하고 FOR UPDATE SKIP LOCKED로 단건을 선점한다. 누락/경합 행은 건너뛰고, DB 시각과 현재 상태로 재확인한다. 새 시도는 번호 증가·시작/기한 저장과 같은 짧은 트랜잭션이며 DB 정본 이벤트를 반환한다. 실제 SQL 경쟁은 아직 미검증이다.
- FdsProcessingService.recover는 기존 실행 경로를 공유한다. Redis 호출은 DB 트랜잭션 밖, Alert/종료는 같은 새 트랜잭션이며 이전 시도·기한 만료는 쓰기를 거절한다. 새 실패 분류 후 확인된 일시 장애만 30/60초 재시도 시각을 기록한다. 자동 스캔·HTTP·수동 운영 진입점은 추가하지 않았다.
- 오류 분류는 Redis 연결/명령 timeout의 타입과 DB SQLState 40001/40P01/55P03/08001만 재시도 허용한다. TransactionSystemException과 08006/08007/40003은 결과 불명으로 처리하고 새 트랜잭션에서 조회하되 PROCESSING을 추측 변경하지 않는다. 조회 자체가 실패해도 남은 상태는 이후 기한 회수 대상으로 둔다. Lua의 알려진 오류는 고정 안전 코드로 변환하고 기타 오류는 비재시도 FDS_PROCESSING_FAILED다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*AccountTransferFds*Test' --tests '*FdsFailureClassifierTest' --tests '*FdsRecoveryPropertiesTest' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(33초), XML 기준 **8개 클래스·79개 테스트, 실패/오류/건너뜀 0**. 첫 실행은 제한된 환경에서 Wrapper 다운로드 접근이 막혔고 사용자 Gradle 캐시 접근 권한으로 재실행했다.
- 기존 FdsIntegrationTest의 변경된 실패 기록 메서드와 원인 코드 기대값만 맞췄으며 소스 컴파일 외 통합 테스트 실행은 하지 않았다. V4 적용·실제 SKIP LOCKED/재선점 경쟁·commit 결과 불명·DB rollback·Redis 연결 통합 검증은 10단계 종료에 남긴다. Docker·전체 build·앱 실행·커밋·푸시는 하지 않았고 이전 변경·.env·bin/을 보존했다.

## 10-2 복구 기반 구현 — 2026-09-27

- V4에 처리 시작/기한/다음 재시도 시각과 일관성 CHECK를 추가했다. V1~V3는 변경하지 않았다. 기존 행의 상태·횟수·원인은 그대로 두고 새 열은 null로 남긴다. 기존 PROCESSING의 일괄 FAILED 변환은 안전 검토에서 차단되어 적용하지 않았고, 이관이 필요하면 별도 승인을 받는다.
- AccountTransfer의 최초 PENDING 선점에 시도 증가와 시작/기한 기록을 묶었다. 현재 PROCESSING·시도 번호·시작 이후/기한 이전 조건으로 종료 권한을 검사한다. 기한과 같은 시각에도 종료를 거절한다. 기한 없는 기존 PROCESSING은 소유/만료로 추측하지 않으며 자동 회수하지 않는다.
- 기존 FdsStateService에 DB clock_timestamp()와 기한 설정을 연결했다. Alert 저장 전후 기한을 확인하며 최종 검사 실패는 트랜잭션 rollback 대상이다. 실제 DB rollback은 이번 단위 테스트로 검증한 것이 아니다.
- app.fds.recovery 기본값은 비활성화, 스캔 30초/20건, PENDING 유예 30초, 기한 60초, 최대 3회, 재시도 30/60초다. 양수 밀리초 단위·최대 1일, 배치 1~1000, 횟수 1~10과 지연 목록 길이를 검증한다. 재시도 시각 계산만 제공하며 실제 실패 분류/재선점/스케줄러/조회 API는 아직 없다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*AccountTransferFdsMetadataTest' --tests '*FdsRecoveryPropertiesTest' --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*AccountTransferTest' --tests '*ApplicationProfileConfigurationTest'` 성공(35초). XML 기준 **6개 클래스·44개 테스트, 실패/오류/건너뜀 0**. 만료 경계·이전 시도 거절·잘못된 전이의 무변경·설정 검증·기존 처리 경로를 확인했다.
- V4 실제 적용·DB 제약·잠금/rollback 통합 검증은 10단계 종료에 수행한다. Docker·전체 build·앱 실행·커밋·푸시는 하지 않았다. `.env`와 기존 `bin/`을 보존한다. 배포 전 구버전 FDS 실행을 모두 종료해야 하며 혼합 버전 실행은 지원하지 않는다.

## 10-1 정책 정리 — 2026-09-27

- [FDS 복구·조회 정책](FDS_RECOVERY.md)을 작성했다. 초기값은 30초 스캔/최대 20건, PENDING 유예 30초, 처리 기한 60초, 최초 포함 자동 3회, 실패 후 30/60초 재시도다. 측정 기반 운영 수치가 아닌 후속 구현 기준이다.
- 확인된 일시 장애만 재시도한다. 기존 포괄 실패를 자동 재시도 대상으로 바꾸지 않는다. 이력 부족·5분 초과·유실은 DB 재구성 대신 평가 불가 사유를 남긴다. 만료/시도 번호 보호와 제한된 수동 대응의 원칙도 기록했다.
- 조회는 완료 거래/FDS 결과와 메시지 단위 실패를 구분한다. 거래 미조회만으로 이체 실패나 접수 성공을 단정하지 않는다. API_SPEC에 미구현 계약을 분리했다.
- 문서만 변경했다. 코드·migration·설정·테스트 실행·Docker·커밋·푸시는 하지 않았다. 마지막 전체 검증은 9단계의 432개 통과이며 이번 정책의 검증 근거가 아니다.
- 검증: `git diff --check` 성공, 변경 문서 6개의 상대 파일 링크 정상. 현재 구현/미구현 계획 표시, 재시도 초기값, 조회의 UNKNOWN/404 의미를 문서 간 대조했다. 기존 `bin/`은 보존했다.

## 9단계 종료 검증 — 2026-09-26

커밋 인수인계: 사용자 요청으로 9단계 코드·설정·단위/통합 테스트·복습 문서를 함께 커밋 대상으로 정리했다. `.env`와 IDE 생성물 `bin/`은 제외하고 로컬에 보존한다. 이번 Git 작업에서는 테스트를 재실행하지 않았으며 직전 전체 432개 통과 근거를 유지한다. 원격 반영 여부와 커밋 ID는 `git log -1 --oneline` 및 `git status -sb`로 확인한다.

- RedisFdsWindowIntegrationTest와 FdsIntegrationTest를 추가했다. 격리된 Redis 7.4.2/PostgreSQL 16.4 컨테이너만 사용하며 test 프로필의 Redis 제외는 해당 FDS 테스트에서만 덮어쓴다. 기존 앱/Consumer 비활성화·로컬 데이터·기존 Kafka 컨테이너는 보존한다.
- 초기 파일/CLI 조회는 실행 도구 지연과 사용자별 Docker 설치 경로의 접근 제한으로 늦어졌다. 실제 Docker CLI 경로는 `C:\Users\jws02\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe`였고, 권한 있는 읽기 확인으로 Engine 29.6.2와 기존 Kafka healthy를 확인했다. Docker 재설치/설정 변경은 하지 않았다.
- `compileTestJava --offline` 성공(51초). 이후 `.\gradlew.bat test --offline --tests '*RedisFdsWindowIntegrationTest' --tests '*FdsIntegrationTest'` 성공(1분 25초), 새 통합 15개 통과. Lua 정밀도·중복/충돌·동시/순서 역전·지연/미래 거절·손상/정책·경계/pruning·용량·TTL와 DB/Listener 저장·중복 경쟁·최초 선점·실제 Alert rollback·이체 실패 격리를 확인했다.
- 이력 fixture를 갖춘 실제 Listener 완료와 실패 기록 자체 장애 시 PROCESSING 보존 2개를 추가한 뒤 전체 `.\gradlew.bat clean build --offline` 성공: **13분 10초, 47개 클래스·432개 테스트, 실패/오류/건너뜀 0**. XML 보고서로 확인했다. Redis 통합 9개와 FDS DB/Listener 통합 8개를 포함하며 기존 PostgreSQL/Kafka 회귀도 통과했다. 이번 실행은 이전 전체 빌드보다 오래 걸렸고 단순 실행 시간 차이를 코드 성능 저하의 근거로 해석하지 않는다.
- [9단계 복습·면접 질문](STAGE_9_REVIEW.md)을 작성했다. 모범 답변·대안/선택 이유·장애/동시성 꼬리 질문·관측 이력의 한계·1~2분 답변을 포함한다. 실제 검증 수치는 이 절의 최종 결과를 따른다.
- 종료 후 docker ps에는 시작 전부터 있던 로컬 Kafka healthy만 남았다. 테스트 컨테이너는 정리됐으며 기존 로컬 데이터·.env·Consumer/FDS 기본 false·기존 bin/을 변경하지 않았다. `git diff --check`와 변경 문서 상대 링크를 확인했다. 커밋·푸시는 하지 않았다.

## 9-6 Listener 연결·상태 전이 — 2026-09-26

- AFTER_COMMIT Listener는 기존 완료 검증 뒤 활성화된 FdsProcessingService를 호출한다. 기본 aggregation.enabled=false와 Consumer=false는 유지한다. 실제 앱/로컬 데이터에 실행하지 않았다.
- 짧은 REQUIRES_NEW/READ_COMMITTED/10초 트랜잭션에서 거래 행 잠금으로 PENDING만 PROCESSING으로 바꾸고 시도 횟수를 1 증가시킨다. PROCESSING/COMPLETED/FAILED 재호출은 건너뛴다. 최초 선점만 구현했으며 자동 재시도·회수는 없다.
- DB의 완료 시각/금액/계좌를 정본 이벤트로 반환한다. 이후 NOT_SUPPORTED 조정 서비스가 DB 트랜잭션 밖에서 Redis를 호출한다. 이벤트의 완료 시각을 그대로 집계에 신뢰하지 않아 DB timestamp 정밀도 차이도 피한다.
- 종료는 거래 행 잠금과 시도 번호 확인 후 Alert 저장(MANDATORY)과 FDS 최종 상태를 동일 새 트랜잭션에 묶는다. AVAILABLE이면 Alert 유무와 관계없이 COMPLETED(평가 완료)다. WARMING_UP은 탐지 Alert를 저장하되 FAILED/FDS_INSUFFICIENT_HISTORY로 남긴다.
- 처리 예외는 별도 트랜잭션에서 현재 시도에만 FAILED/FDS_PROCESSING_FAILED를 기록한다. 이미 완료되거나 다른 시도가 된 상태를 덮어쓰지 않는다. 실패 기록 자체의 예외는 suppressed로 보존하고 Listener에서 기록한다. DB에는 원문 예외/비밀값 대신 고정 오류 코드만 저장한다.
- begin commit 결과 불명·JVM 종료·실패 기록 불가 시 PENDING/PROCESSING이 남을 수 있다. 10단계에서 고착 회수·재시도·오래된 거래 재평가 정책을 구현한다. 이력 부족 거래는 시간이 흐른다고 과거 창이 채워지는 것이 아니다.
- 이번 범위는 컴파일·관련 빠른 단위 테스트뿐이다. 실제 잠금 경쟁·트랜잭션 rollback·Redis 실행·이체 후 전체 연결은 9단계 종료 통합 검증 대상으로 남긴다. Docker·전체 build·커밋·푸시는 하지 않았다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsStateServiceTest' --tests '*FdsProcessingServiceTest' --tests '*FraudAlertServiceTest' --tests '*TransferCompletedEventListenerTest' --tests '*TransferPostCommitServiceTest' --tests '*AccountTransferTest'` 성공(53초). 6개 클래스·38개 테스트, 실패/오류/건너뜀 0. 거래 Entity는 실제 객체, 외부 저장소/서비스는 대역이며 애너테이션 확인을 실제 DB 트랜잭션 검증으로 표현하지 않는다. `git diff --check`와 변경 문서 상대 링크 검사도 통과했다.

## 9-5 FraudAlert 저장 — 2026-09-26

- FraudAlertService가 스냅샷을 순수 평가하고 commit된 COMPLETED 거래·출금 계좌·밀리초 완료 시각을 확인한 뒤 MATCHED 규칙을 저장한다. REQUIRES_NEW/READ_COMMITTED/10초 쓰기 트랜잭션 안에 해당 호출의 Alert들을 묶는다.
- 기존 UNIQUE에 대한 INSERT ON CONFLICT DO NOTHING 후 조회한다. 재처리 시 최초 evidence·점수·검토/알림 상태·시각을 덮어쓰지 않는다. 다른 무결성/저장 오류는 전파한다. V1/Entity는 변경하지 않았다.
- JSONB 근거에 규칙·정확한 관측값/임계값(십진 문자열)·창 길이·평가/관측/이력 시작 시각·이력 상태·위험 점수·버전을 포함한다. 점수 기본값 40/60/50은 교육용 등급이며 사기 확률이 아니다.
- WARMING_UP도 MATCHED만 저장하며 정상/FDS COMPLETED로 바꾸지 않는다. 빈 반환값은 정상 판정이 아니다. Listener·FDS 상태 전이·Slack은 미연결이고 기본 비활성화를 유지한다.
- 컴파일 및 빠른 단위 검증만 수행한다. DB SQL 실행·동시 중복 경쟁·실제 rollback·JSONB 왕복·Redis/Lua는 9단계 종료 검증 대상으로 남긴다. 단위 테스트의 애너테이션 확인은 실제 트랜잭션 검증이 아니다. Docker·통합 테스트·전체 build·커밋·푸시는 하지 않았다.
- 최종 검증: `.\gradlew.bat compileJava test --offline --tests '*FraudAlertServiceTest' --tests '*FdsRuleEvaluatorTest' --tests '*FdsAggregationConfigurationTest'` 성공(58초), 3개 클래스·32개 테스트, 실패/오류/건너뜀 0. 최초 31개 통과 뒤 기본 비활성화/명시적 활성화 Bean 검증을 추가해 위 명령으로 재확인했다. `git diff --check` 및 변경 문서 5개의 상대 파일 링크 검사 통과. 기존 9-2~9-4 변경과 사용자 생성 `bin/`은 보존했다.

## 9-4 규칙 평가 — 2026-09-25

- FdsRuleEvaluator가 집계 스냅샷을 입력받아 HIGH_FREQUENCY/HIGH_AMOUNT_SUM/MANY_DISTINCT_RECIPIENTS를 모두 평가한다. 횟수 5·금액 5,000,000.00·수취인 4 기본 임계값은 app.fds.rules로 설정한다. 기준과 같아도 MATCHED다.
- 규칙별 관측값·적용 임계값·실제 창 길이·판정과 원본 스냅샷(거래/계좌/기준 시각/관측 시각/이력 시작/이력 상태)을 불변 결과로 반환한다. DB Entity나 HTTP DTO가 아니다.
- WARMING_UP에서 기준 이상은 MATCHED, 미달은 INSUFFICIENT_HISTORY다. AVAILABLE 미달만 NOT_MATCHED이며 실제 거래가 안전하다는 확정 의미는 아니다. 빈 matches만으로 정상 판정하면 안 된다.
- 잘못된 집계값·시각·이력 상태를 거부한다. 창 길이는 별도 평가 설정에서 재추측하지 않고 실제 집계 스냅샷에서 가져온다.
- Redis/DB 접근·위험 점수·Alert 저장·Listener 연결·FDS 상태 변경은 추가하지 않았다. 집계 기본 비활성화와 기존 변경을 보존했다. 통합 테스트·Docker·전체 build·커밋·푸시는 실행하지 않는다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsRuleEvaluatorTest' --tests '*FdsWindowCalculatorTest' --tests '*RedisFdsWindowStoreTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(19초). 5개 클래스·36개 테스트, 실패/오류/건너뜀 0. 세 규칙의 직전/동일/직후, 복수 탐지, 이력 부족, 불변 근거, 설정 변경·검증과 집계 단위 회귀를 확인했다. 테스트 소스 컴파일 외 실제 Redis/Lua 통합 실행은 하지 않았다. `git diff --check`와 문서 링크 검사도 통과했다.

## 9-3 Redis 집계 — 2026-09-25

- 계좌별 Sorted Set + 금액/수취인 Hash + 이력 metadata와 Lua 단일 호출 저장소를 추가했다. transferId 중복 확인·충돌 거절·pruning·TTL·관측 행 조회를 묶고 Java BigDecimal로 합산한다.
- 밀리초 `(t-window, t]`, 현재 거래 포함. 허용 지연 5분, 보관 20분, idle TTL 1시간, 계좌당 1,000건 상한을 설정으로 관리한다. 초기/전체 키 유실 후 이력 부족은 WARMING_UP, 부분 상태 손상/용량 초과/너무 오래된 거래는 오류로 처리한다.
- `app.fds.aggregation.enabled=false`로 기본 비활성화. Listener·Alert·FDS 상태 전이는 아직 연결하지 않았다. 기존 9-2 변경과 .env를 보존했다.
- 실제 Redis/Lua·Docker·통합 테스트·전체 build·커밋·푸시는 실행하지 않았다. 단위 검증은 Java 계산과 설정, Redis 대역 호출 계약에 한정한다.
- 검증: `.\gradlew.bat compileJava test --offline --tests '*FdsWindowCalculatorTest' --tests '*RedisFdsWindowStoreTest' --tests '*FdsAggregationConfigurationTest' --tests '*ApplicationProfileConfigurationTest'` 최종 성공(19초), 4개 클래스·18개 테스트 통과. 전체 테스트 소스는 컴파일했으며 해당 네 클래스만 실행했다.
- 첫 컴파일의 DefaultRedisScript 리소스 초기화 API 사용을 수정했고, 설정 테스트의 mock Bean 생명주기 호출을 실제 Redis 연결과 구분하도록 고친 뒤 통과했다. `git diff --check` 및 문서 파일 링크 확인 성공. Lua 자체 실행 성공으로 표현하지 않는다.

## 9-2 Redis 연결 준비 — 2026-09-25

- Boot 버전 관리에 따르는 Redis starter를 추가했다. 별도 RedisConfig나 Redis Repository는 만들지 않고 StringRedisTemplate 자동 구성을 사용한다.
- 공통 연결/명령 timeout 2초, Redis Repository 스캔 비활성화. local은 기존 `.env`의 REDIS_PORT(기본 16379), prod는 기본값 없는 REDIS_URL을 사용한다. 실제 `.env`는 변경하지 않았다.
- 기존 test 프로필에서 Redis/Reactive Redis 자동 구성을 제외한다. 9단계 Redis 통합 테스트 작성 시 이 제외를 격리된 Testcontainers 설정으로 대체해야 한다. 이 설정은 FDS 테스트 완료나 실제 Redis 연결 성공을 뜻하지 않는다.
- 이번 범위는 연결 준비뿐이다. 집계/Lua/FDS 서비스·Alert 저장·TTL 정책은 추가하지 않았다. Docker·통합 테스트·전체 build·커밋·푸시는 하지 않는다.
- 검증: `.\gradlew.bat compileJava test --tests '*ApplicationProfileConfigurationTest'` 성공(26초). local REDIS_PORT 매핑·prod REDIS_URL 매핑·test 자동 구성 제외 및 공통 timeout/Repository 설정 3개 테스트 통과. 전체 테스트 소스도 컴파일했지만 다른 테스트는 실행하지 않았다. 실제 Redis 접속 성공을 검증한 것은 아니다. `git diff --check`도 통과했다.

## 이전 단계 완료 근거

8-4 복구 연결과 8-5 Topic 확인 후 V3 메시지 상태·동일 트랜잭션 행 잠금을 추가했다. 실제 PostgreSQL NOWAIT의 SQLState 55P03을 STOP으로 처리하도록 보완하고 전체 검증을 완료했다. 잔액+COMPLETED 및 실패 감사+FAILED 원자성, 미완료 경합 차단, V3 backfill을 확인했다. Consumer는 명시적 실행을 위해 기본 false를 유지하며 이번에 로컬 앱을 실행하거나 기존 메시지를 소비하지 않았다.

원격 커밋 0d6dab6의 테스트 보완과 로컬 추가 보완 뒤 사용자의 대단계 마무리 요청으로 실제 통합 테스트를 실행했다. 소단계 당시 미실행 기록은 과거 이력으로 보존한다. 다른 PC의 WSL 제약은 이 PC에 해당하지 않았으며, 인수 항목별 근거·미검증 범위는 [8단계 인수 현황](STAGE_8_ACCEPTANCE.md)에 기록한다.

보완 전 전체 `clean build --offline`는 2026-09-24 성공(6분 6초): 35개 클래스·332개 테스트, 실패/오류/건너뜀 0개다. 이번 보완의 전체 통합 검증 결과로 재사용하지 않는다. 실제 로컬 Topic 검증도 이전 실행 근거로 보존한다.

## 커밋 준비 및 단계 복습 — 2026-09-25

- 사용자 요청으로 8단계 변경·인수 검증·복습 문서를 커밋 대상으로 정리했다. `.env`는 제외하며 애플리케이션 코드는 추가 변경하지 않았다.
- 복습 Q3의 최종 실패 저장 경계를 실제 V3 구현과 맞췄다: 새 보호 트랜잭션(REQUIRES_NEW)에 감사 저장(MANDATORY)이 참여한다. 발행 확인 감사의 별도 트랜잭션과 구분한다.
- 이번 작업에서는 테스트를 반복 실행하지 않았다. 직전 전체 353개 통과 근거를 유지하며 `git diff --check`와 커밋 대상·문서 내용을 확인한다. 9단계 구현 전에 8단계 구현/테스트 설명과 예상 면접 질문을 복습한다.

## 보완 후 전체 검증 — 2026-09-24

- 사용자 요청으로 8단계 대단계 종료 검증을 재개했다. Docker Desktop 설치 경로가 현재 PATH에 없어 실제 설치 위치의 docker.exe로 Engine 29.6.2 응답을 확인했다. 시스템 PATH나 Docker 설정은 변경하지 않았다.
- 첫 `.\gradlew.bat clean build --offline`: 5분 35초, 352개 중 5개 실패. MANDATORY 프록시 밖에서 Mockito spy 설정을 호출한 테스트 오류와 그 후속 오류, PostgreSQL NOWAIT 오류의 예외 변환 차이가 드러났다.
- 테스트는 AopTestUtils로 spy target에 예외를 주입하도록 수정했다. 실제 호출의 트랜잭션 프록시는 유지한다. 상태 저장소는 CannotAcquireLockException뿐 아니라 UncategorizedSQLException 안의 SQLState 55P03도 TransferMessageBusyException(STOP)으로 변환하도록 보완하고 단위 회귀를 추가했다.
- 위 첫 실행은 완료 증거가 아니다. 수정 후 재검증 결과는 이 절에 이어 기록한다. 로컬 데이터·기존 컨테이너·Consumer 기본값은 변경하지 않았다.
- 관련 9개 재검증(`TransferMessageTransactionsIntegrationTest`, `TransferMessageStateStoreTest`, Consumer 최초 감사 실패·ACK 실패 재전달): 1분 39초, 8개 통과/1개 실패. 실제 잠금 충돌 STOP, V3 backfill, 업무 rollback, Kafka 복구는 통과했다. 남은 실패는 Repository 예외 변환 후 타입이 InvalidDataAccessApiUsageException인 점을 테스트가 반영하지 않은 것으로, 타입·원인·주입 메시지를 함께 검증하도록 수정했다.
- 최종 `.\gradlew.bat clean build --offline`: **BUILD SUCCESSFUL, 5분 21초, 38개 클래스·353개 테스트, 실패/오류/건너뜀 0**. 테스트 XML로 확인했다. 새 처리권 통합 4개와 Kafka 실패 복구 통합 18개 모두 통과했다.
- 검증 종료 후 `docker ps`에는 기존 로컬 Kafka(healthy)만 남았다. 테스트 컨테이너는 정리됐고 로컬 DB 마이그레이션·기존 Topic 변경·앱 실행·커밋·푸시는 하지 않았다. Topic 준비 결과는 앞선 실제 검증 근거를 유지하며 이유 없이 반복하지 않았다.
- 8단계 구현·인수 검증 완료로 상태를 갱신했다. 기본 false는 검증 미완료가 아니라 명시적 활성화 정책으로 유지한다. 실제 환경에서는 구버전 작업 종료 → V3 적용 → Topic/offset 확인 후 활성화하며, 운영 배포·모든 rebalance/네트워크 장애·DLT exactly-once를 검증했다고 표현하지 않는다.

## 처리권 보호 보완 검증 — 2026-09-24

- V3 `transfer_message_state`, 메시지 식별자·상태 저장소·트랜잭션 경계·busy STOP 예외를 추가했다. 기존 V1/V2 및 Consumer 기본 false는 변경하지 않았다.
- 동일 트랜잭션에서 Settlement+COMPLETED 또는 최종 실패 감사+FAILED를 저장한다. 완료 재확인 MATCH도 잠금 아래 완료 상태로 기록하며, 이미 FAILED라면 기존 실패 복구로 진행한다. DLT와 확인 감사 경계는 유지한다.
- 실행: `.\gradlew.bat compileTestJava test --offline --tests '*TransferMessageTransactionsTest' --tests '*TransferMessageStateStoreTest' --tests '*TransferRecordProcessorTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferFailureClassifierTest' --tests '*TransferRetryPolicyTest'`.
- 최종 결과: **BUILD SUCCESSFUL, 33초, 6개 클래스·118개 테스트, 실패/오류/건너뜀 0**. 테스트 XML로 집계했다. 첫 단위 실행의 mock 재설정/기존 표식 대역 오류는 수정 후 재실행하여 통과했다.
- 신규 PostgreSQL 통합 테스트(미완료 경합, 잔액 rollback, 감사+상태 rollback, V2→V3 backfill)와 변경된 Kafka 통합 테스트는 **컴파일만 완료**했다. 이번 소단계에서는 Docker 명령·Testcontainers 실행·전체 clean build를 수행하지 않았다.
- README·개요·설계 결정·인수 현황·복습 문서를 동기화했다. `git diff --check` 성공. 기존 변경은 보존했고 커밋·푸시는 하지 않았다.
- V3 적용 전 구버전 Consumer/진행 중 트랜잭션 종료가 필요하다. 상태 자동 정리·혼합 rolling 배포·Kafka generation fencing·DLT exactly-once는 제공하지 않는다. 다음은 보완 후 8단계 전체 종료 검증이다.

## 다른 PC·새 작업을 위한 인수인계

- 2026-09-11 작업은 문서 정리다. 애플리케이션·설정·테스트 코드는 변경하지 않았고, 8단계 구현도 시작하지 않았다.
- 2026-09-13에는 사용자의 요청으로 1~6단계 복습·면접 가이드를 추가했다. [README의 단계별 가이드](../README.md)에서 질문·답변과 근거 코드로 이동한다. 기존 단계 완료 기록과 아래 후속 리뷰의 미해결 상태는 유지한다.
- 2026-09-16 후속 리뷰 보완: 정수 계좌 ID 역직렬화, MVC 404·405·415 보존, Producer metadata/buffer 대기 한도, 공유 `.env` 공통 문법 검증을 추가했다. 새 DB 트랜잭션과 commit 후 ACK 실패·Kafka 재전달 테스트도 보강했다. 아래 보완 기록에서 최종 검증 결과를 확인한다. 8단계는 시작하지 않았다.
- `STAGE_1_REVIEW.md`~`STAGE_6_REVIEW.md`에는 작성 당시의 미해결 표현이 일부 남아 있다. 과거 시점의 학습·복습 기록으로 보존하며, 현재 보완 상태는 이 문서의 "후속 리뷰 보완 — 2026-09-16" 절을 기준으로 판단한다.
- 2026-09-17에는 대화에서 정리한 8-1 오류 분류·재시도·감사·DLT·offset·재처리 정책을 [설계 결정](DECISIONS.md)에 반영했다. 문서 작업이며 Consumer 활성화나 애플리케이션·설정·테스트 변경은 하지 않았다.
- 같은 날 후속 8-2에서는 오류 분류·재시도 판단 코드와 잔액 한도 전용 예외를 작성하고 관련 단위 테스트 73개를 검증했다. 실제 Consumer는 기존 정지 정책을 유지한다.
- 2026-09-21에는 V2·AuditLog 생성 검증·멱등 저장/조회 Service와 관련 PostgreSQL 검증을 완료했다. 3개 클래스·45개 테스트 통과. 다음은 **8-4 DLT 발행·복구 연결 작업**이며, 시작 시 결과 재확인·재시도 실행·감사 표식·DLT·offset의 연결 순서를 세분화한다. Consumer는 여전히 기본 비활성화다.
- 같은 날 8-4의 첫 작업인 DLT 발행기와 관련 빠른 테스트 27개를 완료했다. 재개할 작업은 **실패 감사 저장 → DLT 발행 → 발행 확인 감사 저장의 복구 경계 연결**이다. 실제 Kafka 통합 검증·Consumer 연결·재시도/ACK 복구는 남아 있으며 8-4 전체 완료로 취급하지 않는다.
- 2026-09-23에는 위 복구 경계를 `TransferFailureRecoveryService`로 구현했다. 기존 표식에 따라 재개하며 실제 Consumer 연결과 PostgreSQL/Kafka 통합 검증은 남아 있다. 최신 범위·검증은 아래 9월 23일 기록을 기준으로 확인한다.
- 목적은 이체 완료 후 규칙 기반 사후 탐지·알림이다. 사전 차단이나 실제 금융기관 수준의 탐지 성능을 보장한다고 소개하지 않는다.
- [프로젝트 개요 10.1~10.8절](PROJECT_OVERVIEW.md)에 단계별 결정 범위와 완료 증거가 있다. 8-1 정책 중 8-2 분류·판단 코드를 작성했으며, 9~15단계의 미결정 정책·API·성능 수치는 아직 확정하거나 구현하지 않았다.
- 7단계 문서의 예외 전파 설명을 정정했다. AFTER_COMMIT 이벤트의 afterCompletion 경로는 Spring도 예외를 잡는다. catch가 ACK 유지의 필수 조건이라는 주장은 하지 않으며, [설계 결정](DECISIONS.md)의 버전별 공식 소스와 [7단계 복습](STAGE_7_REVIEW.md)을 따른다.
- 최신 전체 코드 검증은 **2026-09-24의 38개 클래스·353개 테스트 통과**다(`clean build --offline`, 5분 21초). 처리권 보호 보완 후 실제 통합 검증까지 완료했다. Consumer 명시적 활성화(기본 false)와 FDS 미구현 상태는 유지한다.
- 변경 문서가 담긴 커밋을 가져온 뒤 `git status --short`와 `git log -1 --oneline`으로 자신의 작업 상태·기준 커밋을 확인한다. 기존 변경과 `.env`는 보존한다.

## 테스트 운영 원칙

- 같은 대단계 안의 소단계에서는 컴파일과 변경 범위의 빠른 단위 테스트만 실행한다.
- 소단계에서는 통합 테스트(Docker·Testcontainers 포함)와 전체 `clean build`를 실행하지 않는다.
- 7단계 전체 또는 8단계 전체처럼 하나의 대단계가 모두 끝났을 때 통합 테스트와 전체 `clean build`를 한 번에 실행한다.
- 소단계 중 통합 테스트가 꼭 필요하다고 판단해도 필요 이유와 최소 검증 범위를 설명하고 사용자의 명시적인 사전 동의를 받은 뒤에만 실행한다. 단순 안내나 일반적인 구현 요청은 동의가 아니며, 응답이 없으면 실행하지 않는다.
- 실행한 테스트 명령과 결과는 이 문서의 "최근 검증"에 기록한다.

### 테스트 실행 시점 재확인 — 2026-09-23

- 사용자 요청에 따라 위 원칙과 AGENTS.md의 예외 규칙을 명확히 했다. 기존의 "먼저 알린 뒤 실행"은 폐기하고 "명시적인 사전 동의 후 실행"으로 변경했다.
- 이미 수행한 8-4 통합 테스트 결과는 과거 실행 기록으로 보존하며, 이후 소단계에서도 통합 테스트를 실행해도 된다는 근거로 사용하지 않는다. 남은 8단계 통합 검증은 대단계 전체 구현 종료 시 모아서 수행한다.
- 이번 변경은 문서만 수정했다. 컴파일·단위 테스트·통합 테스트·전체 빌드는 실행하지 않고 `git diff --check`와 문서 규칙·링크 일관성만 확인했다.

## 완료한 작업

- Spring Boot 3.5.16 기반 Gradle 프로젝트 구성
- Java 21 컴파일 타깃 설정
- Gradle Wrapper 추가
- Web, Validation, Actuator, 테스트 기본 의존성 추가
- `local`, `test`, `prod` 프로필 구성
- Actuator health 및 liveness/readiness probe 설정
- Spring context-load 테스트 작성
- GitHub 원격 저장소 연결 및 `main` 브랜치 푸시
- 다른 PC 작업 인수인계를 위한 `AGENTS.md`, 진행 상태, 설계 결정 문서 추가
- PostgreSQL, Redis, Kafka KRaft, Kafka UI용 Docker Compose 및 `.env.example` 추가
- 명시적인 구현 요청이 없으면 가이드와 리뷰만 제공하는 학습 우선 작업 규칙 추가
- PostgreSQL, Redis, Kafka KRaft, Kafka UI 실제 기동 및 연결 검증 완료
- Temurin JDK 21 설치 및 Java 21 Gradle toolchain 적용
- Spring Boot 3.5.16과 호환되는 Gradle Wrapper 8.10.2 구성 유지
- Docker Compose 호스트 포트를 `127.0.0.1`로 제한
- 프로젝트 목적, 최종 아키텍처, 핵심 설계와 단계별 로드맵을 정리한 `PROJECT_OVERVIEW.md` 추가
- Spring Data JPA, PostgreSQL Driver, Flyway 의존성 및 기본 설정 추가
- Testcontainers PostgreSQL과 `@ServiceConnection`을 사용한 context-load 통합 테스트 구성
- Docker Engine 29 환경에서 Testcontainers 테스트 재현성을 위해 테스트 JVM의 Docker API 버전을 `1.44`로 지정
- Flyway `V1__create_initial_schema.sql`로 Account, AccountTransfer, FraudAlert, AuditLog 테이블 구성
- 잔액·금액·동일 계좌·상태값 CHECK, requestId 및 FDS 탐지 결과 UNIQUE, FK와 조회 인덱스 구성
- FraudAlert 판단 근거를 PostgreSQL JSONB 객체로 저장하도록 스키마 구성
- TransferStatus, FdsStatus, AlertStatus, NotificationStatus 문자열 enum 작성
- Account, AccountTransfer, FraudAlert, AuditLog Entity와 V1 컬럼 매핑 작성
- 연관관계를 단방향 LAZY로 구성하고 cascade를 사용하지 않도록 제한
- FraudAlert의 `evidence`를 Hibernate JSON 타입으로 PostgreSQL JSONB에 매핑
- Account, AccountTransfer, FraudAlert, AuditLog Spring Data JPA Repository 작성
- Account 일반 조회와 구분되는 `PESSIMISTIC_WRITE` 전용 조회 메서드 구성
- requestId 및 `(transferId, ruleCode)` 조회 메서드로 멱등성 확인 기반 구성
- Testcontainers PostgreSQL에서 UNIQUE·CHECK 제약조건 통합 테스트 작성
- FraudAlert JSONB 왕복 저장·조회와 Account 비관적 쓰기 잠금 조회 테스트 작성
- DB의 `NUMERIC(19, 2)` 반올림에 의한 금액 변경을 막도록 도메인에서 정수부 17자리·소수부 2자리 검증 추가
- 두 Spring 테스트 클래스가 하나의 Spring 관리 PostgreSQL Testcontainer와 Context를 공유하도록 테스트 구성 통합
- Account 생성·단건 조회의 엔드포인트, 요청·응답, validation, HTTP 상태와 오류 형식을 `API_SPEC.md`에 정의
- `CreateAccountRequest` record에 계좌번호와 초기 잔액 Bean Validation 구성
- Entity를 직접 노출하지 않도록 `AccountResponse` record와 Entity 변환 팩터리 구성
- Account 생성 요청의 정상값, 필수값, 길이, 음수, 금액 정밀도 validation 단위 테스트 작성
- `AccountService`에 계좌 생성·단건 조회 트랜잭션과 응답 변환 구현
- 계좌번호 앞뒤 공백 정규화와 사전 중복 조회·DB UNIQUE 위반의 이중 방어 구현
- 중복 계좌번호와 존재하지 않는 계좌를 나타내는 업무 예외 구현
- `AccountController`에 `POST /api/accounts`, `GET /api/accounts/{accountId}` 구현
- 공통 오류 응답과 전역 예외 처리로 validation `400`, 미존재 `404`, 중복 `409`, 예상하지 못한 오류 `500` 매핑
- Mockito 기반 Account Service 단위 테스트로 생성·정규화·중복 이중 방어·조회·미존재 예외 검증
- MockMvc API 슬라이스 테스트로 생성·조회 응답, Location 헤더, validation, 잘못된 JSON·경로 변수와 `400`·`404`·`409`·`500` 오류 형식 검증
- Spring Kafka 의존성 추가
- 공통 Producer 설정에 `acks=all`, idempotence 활성화
- local·prod 프로필에 환경별 Kafka bootstrap server 설정
- `transfer-command` Topic 이름을 `app.kafka.topics` 사용자 정의 설정으로 분리
- `requestId`, 출금·입금 계좌 ID와 금액으로 구성한 불변 `TransferCommand` record 작성
- 필수값, 양수 계좌 ID, 서로 다른 계좌, 양수·정밀도 제한 금액을 메시지 생성 시 검증
- Kafka JSON payload를 네 필드로 고정하고 출금 계좌 ID를 Producer의 메시지 key로 사용하도록 결정
- TransferCommand 생성 규칙과 JSON payload 단위 테스트 작성
- 이체 요청 DTO와 Bean Validation, 동일 계좌 교차 필드 검증 구현
- Kafka String key·JSON value Serializer와 Java 타입 헤더 비활성화 설정
- 출금 계좌 ID를 key로 `transfer-command` Topic에 발행하고 Broker ack를 최대 5초 기다리는 Producer 구현
- 비동기 이체 요청을 `TransferCommand`로 변환하는 DB 트랜잭션 없는 Service 구현
- `POST /api/transfers`가 Kafka 발행 성공 후 `202 Accepted`와 requestId를 반환하도록 구현
- Kafka 발행 실패·시간 초과를 내부 정보 없는 `503 TRANSFER_REQUEST_UNAVAILABLE` 응답으로 변환
- 이체 요청 DTO·Producer·Service·MockMvc API 단위 테스트 작성
- Spring Kafka 테스트와 Testcontainers Kafka 의존성 추가
- Kafka Testcontainer를 `@ServiceConnection`으로 Spring Kafka bootstrap server에 연결
- 테스트 Context 시작 시 `transfer-command` Topic을 1 partition·replication factor 1로 명시적으로 생성
- 실제 Producer 발행 후 문자열 Consumer로 Topic, 출금 계좌 ID key와 네 필드 JSON payload 검증
- Java 클래스 경로에 종속되는 `__TypeId__` Kafka 헤더가 발행되지 않는 것을 실제 레코드에서 검증
- `settlement` Consumer Group에 auto commit 비활성화와 `manual_immediate` ack mode 구성
- Producer 타입 헤더 없이 제한된 trusted package의 `TransferCommand` 기본 타입으로 역직렬화하도록 구성
- Kafka Listener와 향후 Settlement 구현 사이에 `TransferCommandHandler` 처리 경계 구성
- Handler가 정상 반환한 뒤에만 offset을 acknowledge하고 예외 시 acknowledge하지 않는 Consumer 구현
- Settlement 미구현 상태에서 명령을 소비해 버리지 않도록 Consumer를 설정 기반으로 기본 비활성화
- Consumer 단위 테스트로 Handler 호출과 acknowledge 순서, Handler 실패 시 미확인 동작 검증
- Testcontainers Kafka 통합 테스트로 실제 명령 역직렬화·수신과 성공 처리 이후 committed offset 증가 검증
- `Account.withdraw()`로 양수·금액 정밀도와 잔액 충분 여부를 검증한 뒤 잔액을 차감하도록 구현
- `Account.deposit()`으로 양수·금액 정밀도와 계산 결과의 DB 금액 범위를 검증한 뒤 잔액을 증가하도록 구현
- 잔액 부족을 일반 입력 오류와 구분하는 `InsufficientBalanceException` 추가
- 출금·입금 실패 시 Entity 잔액이 변경되지 않도록 계산과 검증 이후에만 상태를 대입
- 정상 출금·전액 출금·입금, 잔액 부족, 잘못된 금액과 최대 잔액 초과 도메인 단위 테스트 추가
- `AccountTransfer.complete()`로 `REQUESTED` 거래만 `COMPLETED`로 전이하도록 구현
- 이체 완료 시각을 기록하면서 FDS 상태와 시도 횟수는 `PENDING`·0으로 유지
- 이미 완료된 거래의 중복 상태 전이를 `InvalidTransferStateException`으로 거절하고 최초 완료 시각 유지
- 정상 완료, FDS 상태 유지와 중복 완료 거절 도메인 단위 테스트 추가
- `TransferCommandHandler`를 구현하는 `SettlementService`와 쓰기 트랜잭션 경계 구성
- 출금·입금 방향과 관계없이 두 계좌 ID를 오름차순으로 `PESSIMISTIC_WRITE` 조회하도록 구현
- 잠근 계좌를 명령의 출금·입금 역할로 다시 구분해 `withdraw()`와 `deposit()` 호출
- AccountTransfer를 생성해 `COMPLETED`·FDS `PENDING`으로 저장하도록 정상 이체 흐름 연결
- 출금 계좌 ID가 작은 경우와 큰 경우의 잠금 순서·잔액 변경 역할·저장 거래를 Mockito 단위 테스트로 검증
- 실제 SettlementService 추가로 Consumer 통합 테스트에 Handler Bean이 두 개가 된 문제를 테스트용 `@Primary` Handler로 격리
- Settlement 처리 시작 전 requestId로 기존 AccountTransfer를 조회하도록 구성
- 동일 requestId·동일 출금·입금 계좌·동일 금액의 `COMPLETED` 거래는 잠금과 잔액 변경 없이 정상 반환
- 동일 requestId에 계좌나 금액이 다른 명령을 `TransferRequestConflictException`으로 거절
- 동일 payload라도 기존 상태가 `COMPLETED`가 아니면 상태 예외로 처리
- 계좌 잠금 대기 중 다른 트랜잭션이 완료할 수 있어 잠금 획득 후 requestId를 다시 조회하도록 구성
- 애플리케이션 사전·사후 조회와 DB `request_id` UNIQUE 제약의 다중 멱등성 방어 유지
- 완료 중복, payload 충돌, 미완료 상태와 잠금 대기 중 완료 상황을 Settlement 단위 테스트로 검증
- 첫 번째·두 번째 계좌 미존재, 잔액 부족과 입금 실패 시 예외를 삼키지 않고 호출 경계로 전파하도록 검증
- 실패 시 AccountTransfer를 저장하지 않고 후속 잔액 변경을 중단하는 Settlement 단위 테스트 추가
- Testcontainers PostgreSQL에서 잔액 부족 시 두 계좌가 유지되고 거래가 생성되지 않는 통합 테스트 추가
- 출금 후 입금 단계에서 최대 잔액 초과가 발생해도 출금까지 rollback되고 거래가 생성되지 않는 실제 트랜잭션 통합 테스트 추가
- 실패 이력을 같은 Settlement 트랜잭션에 저장하지 않고, Retry·DLT와 별도 실패 기록 경계는 8단계에서 함께 설계하기로 결정
- Consumer 통합 테스트의 Queue 기반 `@Primary` 가짜 Handler를 제거하고 실제 SettlementService를 연결
- Testcontainers Kafka에 발행한 TransferCommand가 실제 PostgreSQL 계좌 잔액을 출금·입금하도록 검증
- 처리된 AccountTransfer가 `COMPLETED`, FDS 상태 `PENDING`, 완료 시각 기록 상태로 저장되는지 검증
- DB 트랜잭션 반영을 재조회한 뒤 `settlement` Consumer Group의 committed offset이 증가하는지 검증
- 같은 출금 계좌에서 두 대상 계좌로 동시에 이체해 비관적 잠금 직렬화와 lost update 방지를 검증
- 반대 방향의 두 이체를 동시에 실행해 계좌 ID 오름차순 잠금이 교착상태 없이 완료되는지 검증
- 두 동시성 시나리오에서 제한 시간 내 작업 완료, 최종 계좌 잔액, 전체 잔액 보존과 완료 거래 두 건을 확인
- Retry·DLT가 구현되기 전까지 로컬·운영 Consumer 기본값을 `false`로 유지하기로 결정하고 6단계 완료
- Gradle Wrapper 8.10.2 배포 파일의 SHA-256 checksum과 Unix 실행 권한을 저장소에 기록
- Docker Compose와 Spring `local` 프로필이 같은 `.env`의 PostgreSQL·Kafka 접속 변수를 사용하도록 설정 통합
- `prod` 프로필의 DB와 Kafka 접속 정보를 명시적인 필수 환경변수로 분리하고 프로필 설정 테스트 추가
- Account 생성 시 실제 계좌번호 UNIQUE 제약 위반만 중복 업무 예외로 변환하고 다른 DB 무결성 오류는 보존
- PostgreSQL 테이블 잠금으로 동시 계좌 생성 두 건이 사전 조회를 함께 통과하게 한 뒤 실제 UNIQUE 패자를 중복 업무 예외로 변환하는 통합 테스트 추가
- Kafka 처리·역직렬화 실패 시 offset을 commit하지 않고 이체 전용 listener container만 정지하는 임시 fail-closed 오류 처리 구성
- 이체 Kafka Listener에 고정 ID와 전용 Listener factory를 부여해 오류 처리 범위를 다른 Listener와 분리
- Settlement 트랜잭션 timeout을 설정화하고 잠금 대기 timeout 시 잔액과 거래 저장이 rollback되는지 검증
- 동일 requestId·동일 payload 동시 처리가 한 번만 반영되는지 실제 PostgreSQL에서 검증
- 겹치지 않는 계좌 쌍의 서로 다른 payload가 동일 requestId로 경쟁할 때 UNIQUE 제약에서 패한 트랜잭션의 잔액까지 rollback되는지 검증
- PostgreSQL `pg_blocking_pids`로 Settlement가 실제 비관적 row lock을 기다리는 상태를 확인하는 통합 테스트 추가
- 지원 중인 Spring Boot 3.5.16으로 업그레이드하고 기존 Java 21·Gradle 8.10.2 구성 유지
- `main` push와 pull request에서 Gradle Wrapper 검증 및 `clean build`를 실행하는 최소 GitHub Actions CI 추가
- `eventId`, `eventVersion=1`, 이체·요청·계좌 ID, 금액과 완료 시각을 담는 불변 `TransferCompletedEvent` 계약 추가
- 정상 신규 이체를 저장한 뒤 같은 Settlement 트랜잭션 안에서 완료 이벤트를 한 번 발행하도록 구성
- 완료된 중복 명령과 이벤트 발행 전 실패에서는 완료 이벤트를 발행하지 않도록 단위 테스트 보강
- `@TransactionalEventListener(AFTER_COMMIT)`로 commit된 완료 이벤트만 수신하는 Listener 추가
- 트랜잭션 내부 미실행, commit 후 1회 실행과 rollback 후 미실행을 실제 PostgreSQL 통합 테스트로 검증
- 7-2 Listener는 민감정보 없이 eventId와 transferId만 기록하고 실제 FDS 처리는 뒤 단계로 유지
- Listener가 별도 Bean인 `TransferPostCommitService`로 후속 처리를 위임하도록 책임 분리
- `TransferPostCommitService`가 `REQUIRES_NEW` 읽기 전용 트랜잭션에서 commit된 거래를 재조회하고 완료 상태·요청 ID·계좌·금액이 이벤트와 일치하는지 검증하도록 구성
- 후속 처리의 `RuntimeException`을 Listener에서 eventId·transferId와 함께 기록하고 밖으로 다시 던지지 않도록 구성; 현재 구성의 Settlement·Kafka 처리 결과는 통합 테스트로 검증
- 실제 FDS 상태 변경, Redis 집계와 FraudAlert 저장은 이후 단계까지 미리 구현하지 않음
- 기존 Kafka Consumer 정상 경로 통합 테스트를 `TransferPostCommitService` mock 예외 시나리오로 강화해 후속 처리 실패 시의 전체 처리 경계를 검증하도록 구성
- 통합 테스트가 완료 거래의 `COMPLETED`·FDS `PENDING`, 출금·입금 잔액, committed offset `1`, 후속 서비스 1회 호출을 함께 확인하도록 작성
- 7-4는 운영 코드 변경 없이 기존 실제 Kafka→Consumer→Settlement→PostgreSQL 테스트의 검증 범위만 확장
- 7-5에서 실제 PostgreSQL·Kafka Testcontainers 통합 테스트와 전체 회귀 빌드를 실행해 7단계 완료 조건 검증
- 7단계 구현·테스트 설명, 예상 면접 질문과 코드 기반 답변, 한계·개선 방향 및 1~2분 답변을 `STAGE_7_REVIEW.md`로 정리
- 2026-09-11 문서 정리: 사후 탐지 범위, Kafka 선택 이유·비용, ACK 호출 순서와 AFTER_COMMIT 예외 설명 정정
- 8~15단계의 실패 처리·결과 조회·FDS 시간/복구·알림·보안·성능·배포·포트폴리오 완료 기준을 프로젝트 개요에 추가하고 문서별 책임과 인수인계 경로 정리
- 2026-09-13 문서 작업: `STAGE_1_REVIEW.md`~`STAGE_6_REVIEW.md`에 총 60개 예상 면접 질문(단계별 8·8·10·10·12·12개)과 모범 답변·꼬리질문, 구현·테스트 근거, 대안·한계와 1~2분 설명 예시를 추가하고 README에 단계별 진입 링크 구성

## 최근 검증

### 2026-09-24 대단계 종료 검증 결과

- 사용자의 "8단계 마무리" 요청에 따라 소단계가 아닌 전체 종료 검증으로 실행했다. Temurin JDK 21.0.12, Docker Engine 29.6.2 정상 응답을 확인했다. 다른 PC의 WSL 미설치 기록을 이 PC의 장애로 간주하지 않았다.
- 첫 `./gradlew.bat clean build --offline`: 6분 59초, 35개 클래스·332개 테스트 중 소유권 이전 테스트 1개 실패(나머지 331개 통과, 오류/건너뜀 0개). 새 Consumer Future 대기 timeout이며, 로그에서 이전 Consumer poll 만료 이후 새 Consumer의 group join이 완료되지 않은 것을 확인했다. 테스트의 poll 대기 20초보다 기본 session timeout 45초가 길고 close 기본 대기 30초도 실패 관측을 지연시켰다.
- 테스트 전용 두 KafkaConsumer의 session timeout 6초/heartbeat 0.5초, 새 소유자 poll 제한 10초와 close 대기 3초로 대기 경계를 맞췄다. 운영 Consumer의 300초 poll 설정이나 애플리케이션 처리 로직은 변경하지 않았다. `./gradlew.bat test --offline --tests '*TransferCommandConsumerFailureIntegrationTest.ownershipMovesWhileOldDeliveryWaitsAfterCommitWithoutRepeatingBalanceChange'` 재실행 성공(1분 8초), 1개 통과.
- 최종 `./gradlew.bat clean build --offline` 성공(6분 6초): XML 보고서 35개 클래스·332개 테스트, 실패/오류/건너뜀 모두 0개. Consumer 실패/복구 통합 클래스의 18개도 모두 통과했다. PostgreSQL/Kafka Testcontainers를 실제 실행한 결과이며 애플리케이션 jar 빌드까지 완료했다.
- `docker compose up -d --wait kafka` 성공. Kafka 컨테이너를 설정에 맞게 재생성했으나 volume과 기존 `.env`는 유지했다. 기존 실행 중 Compose 서비스는 없었으며 종료 후 로컬 Kafka는 실행 상태로 남긴다.
- `./scripts/Initialize-KafkaTopics.ps1`로 없는 원본/DLT를 생성한 뒤 동일 명령 재실행 및 `-CheckOnly` 모두 성공. 두 Topic 각각 3 partitions/replication 1, 명시적 cleanup=delete/retention.bytes=-1/7일·14일 보존을 확인했다. 실제 broker 조회에서 `auto.create.topics.enable=false`를 확인했다.
- `kafka-get-offsets.sh`로 두 Topic 6개 파티션 end offset이 초기화 재실행 전후 모두 0임을 확인했고 Consumer group 목록은 비어 있었다. 기존 메시지가 담긴 Topic의 보존 실험이나 실제 로컬 이체 실행으로 확대 해석하지 않는다. 데이터 삭제·기존 Topic alter·offset 변경은 하지 않았다.
- `./scripts/Test-KafkaTopicProvisioning.ps1`: 대역 기반 7개 시나리오 재실행 성공. 새 `STAGE_8_REVIEW.md`에 구현·선택 이유·장애 꼬리 질문·한계·1~2분 설명을 정리했다. 문서 추가와 현재 테스트 통과만으로 미구현 처리권 보호까지 완료했다고 표시하지 않는다.
- `git diff --check` 및 변경 문서 7개의 상대 링크 51개를 확인했다. 커밋·푸시는 하지 않았다. 로컬 Kafka는 실행 중이며 테스트용 PostgreSQL/Kafka는 테스트 종료로 정리한다.

### 2026-09-24 로컬 추가 인수 테스트 보완

- `TransferCommandConsumerFailureIntegrationTest`에 raw key/value·tombstone·빈 입력/헤더 정제, 실제 commit 뒤 응답 불명 주입, 결과 불명/미존재 정지, 실제 requestId UNIQUE rollback 후 같은/다른 payload 재확인, broker pause와 복구, commit 후 이전 Consumer 실행이 남은 상태의 Kafka 소유권 이전을 작성했다. 파라미터 실행 기준 신규 7개이며 실제 실행은 대기 상태다.
- 재할당 테스트는 전용 KafkaConsumer 두 개의 짧은 poll 제한으로 DB commit 후 ACK 전 경계를 검증하도록 작성했다. 미완료 DB 트랜잭션과 실패 결정의 모든 경합, 운영 Spring Listener 전체 rebalance 경로를 검증한 것으로 확대하지 않는다. 실제 UNIQUE 위반은 선행 완료 거래에 충돌하는 삽입이며 동시 winner/loser 경합 실험과 구분한다.
- `TransferRecordProcessorTest`에 제약 이름의 재확인/정지 2개, `CompletedTransferLookupTest`에 완료 상태/금액 scale/계좌·금액 충돌/미존재 4개, `TransferDltPublisherTest`에 Future timeout 뒤 늦은 완료 가능성 1개를 추가했다. 실제 네트워크 commit 응답 유실이나 broker ACK 지연을 단위 테스트로 입증했다고 보지 않는다.
- `./gradlew.bat compileTestJava --offline` 성공(25초). 신규 통합 테스트는 컴파일만 확인했다.
- `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*CompletedTransferLookupTest' --tests '*TransferDltPublisherTest'` 성공(30초): 3개 클래스·46개 단위 테스트, 실패/오류/건너뜀 0개. 모든 테스트 소스 컴파일도 함께 성공했다.
- Docker 조회/시작·Kafka/PostgreSQL 통합 테스트·전체 clean build·Topic 생성·Consumer 활성화는 하지 않았다. 애플리케이션 코드/설정·기존 `.env`도 변경하지 않았다. 커밋·푸시는 하지 않았다.
- `git diff --check`와 변경 문서 상대 링크를 확인했다. 코드 작성·컴파일·단위 성공과 통합 미실행을 [인수 현황](STAGE_8_ACCEPTANCE.md)에 구분했다. 기존 WSL 제약은 원격 작업 PC의 기록이며 이번 PC 상태를 새로 확인했다는 뜻이 아니다.

### 2026-09-24 인수 테스트 보완

- `TransferCommandConsumerFailureIntegrationTest`에 실제 SQL 쓰기 후 rollback 재시도·3회 소진·뒤 레코드 순서, 최초 감사 저장 실패, 복구 후 ACK 실패·재전달, 같은 requestId 새 메시지와 DLT 재발행 등 6개 테스트를 추가했다. SQLState·감사 장애·ACK 장애는 주입한다. 실행 전에 컴파일만 확인했으며 실제 통합 성공을 주장하지 않는다.
- `TransferRecordProcessorTest`에 느린 감사 조회 예산, 결과 불명 조회 실패, 예산 이후 정상 반환, 재전달 시 세션 초기화 등 4개 테스트를 추가했다.
- sandbox에서 첫 Gradle 실행은 캐시 `spring-web` JAR의 AccessDeniedException으로 중단됐다. 권한이 있는 환경에서 다음 명령을 실행해 성공: 22초, 8개 클래스·144개 테스트, 실패·오류·건너뜀 0개.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests '*TransferRecordProcessorTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureClassifierTest' --tests '*TransferRetryPolicyTest' --tests '*AuditLogTest'
```

- 순서 검증 시나리오를 마지막으로 추가한 후 같은 임시 JDK 환경에서 `.\gradlew.bat compileTestJava` 재실행 성공(10초). 이후 테스트 소스 변경 없음.
- `.\scripts\Test-KafkaTopicProvisioning.ps1` 성공: 대역 기반 7개 시나리오이며 실제 Topic 생성은 하지 않았다.
- 사용자별 Docker Desktop을 발견해 시작했으나 `docker version`은 Linux Engine named pipe 미존재로 실패했다. `wsl --status`와 사용자 확인에서 WSL 미설치를 확인했다. PostgreSQL·Kafka 통합 테스트, 전체 `clean build`, 실제 Topic 초기화는 실행하지 않았다. WSL 설치·재부팅·기존 `.env` 변경도 하지 않았다.
- 인수표와 재개 절차는 [STAGE_8_ACCEPTANCE.md](STAGE_8_ACCEPTANCE.md)를 따른다. 기존 1~6단계 복습 문서는 사용자 요청에 따라 그대로 두었다. 8단계 전체 완료 및 Consumer 활성화 판단은 보류한다.

- 2026-09-17 8-2 착수 시 `./gradlew.bat --version`과 아래 범위의 컴파일·테스트 명령은 JAVA_HOME/PATH의 Java 부재로 시작하지 못했다. 추가 탐색에서 CLion 내장 Java 17.0.10을 발견했지만 프로젝트의 Java 21 toolchain 요구와 달랐다.
- 공식 Adoptium API에서 Temurin 21.0.12.1+1 Windows JDK를 받아 제공된 SHA-256과 대조 후 `.gradle/verification-jdk/jdk-21.0.12.1+1`에 준비했다. 이 폴더와 Gradle 캐시는 Git 제외 대상이며 시스템 PATH·영구 JAVA_HOME은 변경하지 않았다. 다른 PC에는 전달되지 않으므로 그 PC의 JDK 21을 사용한다.
- 아래 명령 성공 (2026-09-17, 1분 30초): 컴파일과 5개 클래스·73개 테스트, 실패·오류·건너뜀 0개. 분류기 40개, 정책 8개, Consumer 3개, Account 11개, SettlementService 11개. 최초 실패 뒤 임시 JDK로 재실행한 결과이며 전체 126개 회귀 결과와 구분한다. 기존 deprecated API와 JVM class sharing 경고는 있었지만 빌드는 성공했다.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests com.example.realtime.transfer.messaging.consumer.TransferFailureClassifierTest --tests com.example.realtime.transfer.messaging.consumer.TransferRetryPolicyTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerTest --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.service.SettlementServiceTest
```

- 8-2는 소단계이므로 Docker·Testcontainers·전체 clean build는 실행하지 않았다. 정책이 아직 Consumer에 연결되지 않아 실제 재시도·새 트랜잭션 재확인·DLT·offset 복구를 검증한 결과는 아니다.
- 원격의 2026-09-16 후속 리뷰 보완 커밋과 리베이스한 뒤 같은 명령의 최초 실행은 sandbox에서 Gradle 캐시 JAR 접근이 거부되어 `compileJava` 단계에서 중단됐다. 코드 컴파일 오류로 판정하지 않고 캐시 접근이 가능한 권한으로 아래 선택 검증을 다시 실행했다.
- 아래 명령 성공 (2026-09-17, 45초): 컴파일과 10개 클래스·119개 테스트, 실패·오류·건너뜀 0개. 8-2의 5개 클래스에 정수 ID, MVC 오류, 공유 `.env`, Producer 전체 대기 보완 테스트를 함께 실행해 리베이스 후 호환성을 확인했다.

```powershell
$env:JAVA_HOME = Join-Path $PWD '.gradle/verification-jdk/jdk-21.0.12.1+1'
$env:GRADLE_USER_HOME = Join-Path $PWD '.gradle/verification-gradle-home'
.\gradlew.bat compileJava compileTestJava test --tests com.example.realtime.transfer.messaging.consumer.TransferFailureClassifierTest --tests com.example.realtime.transfer.messaging.consumer.TransferRetryPolicyTest --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerTest --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.service.SettlementServiceTest --tests com.example.realtime.config.ApplicationProfileConfigurationTest --tests com.example.realtime.config.SharedEnvPropertySourceLoaderTest --tests com.example.realtime.transfer.controller.TransferControllerTest --tests com.example.realtime.transfer.messaging.command.TransferCommandTest --tests com.example.realtime.transfer.messaging.producer.ProducerUnavailableBrokerTest
```

- `git diff --check`와 신규 파일을 포함한 본문 끝 공백 검사 성공 (2026-09-17, 이전 8-1 문서 변경을 포함한 13개 파일). 문서 상대 링크 37개 누락 0개, 다음 단계 8-3 표기 일관성 및 검증용 JDK·Gradle 캐시의 Git 제외 여부 확인.

- 2026-09-17 8-1 문서 작업: 현재 코드·설정과 공식 Spring Kafka 3.3.16 소스·Kafka 3.9 설정 문서를 대조해 설계와 현재 동작을 구분했다. 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않았다.
- `git diff --check` 성공 (2026-09-17). PowerShell `Get-Content -Raw -Encoding UTF8`·정규식·`Test-Path -LiteralPath`로 변경 문서 5개의 상대 파일 링크 31개와 끝 공백을 검사해 오류 0개 확인. `git diff --name-only`로 Markdown만 변경된 것을 확인하고, README·개요·진행 상태의 8-1 설계 완료/8-2 다음 작업 및 API 구현 전 표시를 대조했다.

- `./gradlew.bat clean build` 성공
- `./gradlew.bat build` 성공 (2026-08-10)
- Temurin JDK 21.0.12와 Gradle 8.10.2로 `./gradlew.bat clean build` 성공
- JDK 21에서 애플리케이션 기동 및 health/liveness/readiness `UP` 확인
- `git diff --check` 성공 (Docker Compose 및 문서 변경)
- `docker compose config --quiet` 성공
- `docker compose up -d --wait --wait-timeout 240` 성공
- PostgreSQL, Redis, Kafka, Kafka UI healthcheck 모두 `healthy`
- PostgreSQL `SELECT 1` 성공
- Redis `PING` 응답: `PONG`
- Kafka broker API 응답 및 KRaft metadata quorum 확인 (`LeaderId=1`, follower lag 0)
- Kafka UI health 응답: `UP`, `local` cluster 상태: `online`, broker 1개
- loopback 호스트 연결 성공: PostgreSQL `15432`, Redis `16379`, Kafka `9092`, Kafka UI `8081`
- context-load 테스트 1개 성공
- 로컬 기동 후 `GET /actuator/health` 응답: `UP`
- 생성된 클래스의 Java major version: `65` (Java 21)
- 환경 변수 없이 `./gradlew.bat clean test` 성공 (2026-08-10, Testcontainers PostgreSQL 기동 및 JPA/Flyway 초기화 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 빈 Testcontainers PostgreSQL에 Flyway V1 적용 확인)
- 로컬 애플리케이션 health `UP`, `flyway_schema_history`의 V1 `success=true` 확인
- 로컬 PostgreSQL에서 `account`, `account_transfer`, `fraud_alert`, `audit_log` 테이블 생성 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, enum 컴파일 및 기존 Flyway/Testcontainers 테스트 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, 네 Entity와 Flyway V1 스키마의 Hibernate validate 확인)
- `./gradlew.bat clean test` 성공 (2026-08-10, Repository 4개 스캔과 파생 쿼리·잠금 JPQL 생성 확인)
- Spring Data JPA 로그에서 `Found 4 JPA repository interfaces` 확인
- `./gradlew.bat clean test` 성공 (2026-08-10, 전체 9개 테스트: 통합 테스트 8개와 context 테스트 1개)
- account_number·request_id·FraudAlert 복합 UNIQUE와 잔액·금액·동일 계좌 CHECK 검증 성공
- FraudAlert JSONB 저장·조회와 `PESSIMISTIC_WRITE` lock mode 검증 성공
- `./gradlew.bat clean test --rerun-tasks` 성공 (2026-08-10, 단위 테스트 4개 포함 전체 13개, 실패 0개)
- 공유 테스트 Context 검증: 종료 시 HikariPool 1개만 생성·종료
- `./gradlew.bat test --tests com.example.realtime.account.dto.CreateAccountRequestTest` 성공 (2026-08-18, DTO validation 테스트 7개)
- Docker가 필요 없는 DTO·Account·AccountTransfer 단위 테스트 11개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 전체 20개 테스트, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-18, Account Service·Controller·전역 예외 처리 추가 후 전체 20개 테스트, 실패 0개)
- Account Service 테스트 5개와 MockMvc API 테스트 9개 성공 (2026-08-18)
- `./gradlew.bat clean build` 성공 (2026-08-18, Testcontainers PostgreSQL 포함 7개 테스트 클래스·전체 34개, 실패·오류·건너뜀 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Spring Kafka 의존성과 프로필 설정 추가 후 전체 34개 테스트, 실패 0개)
- `docker compose up -d --wait kafka kafka-ui` 성공 (2026-08-19, Kafka와 Kafka UI healthcheck `healthy`)
- Kafka 호스트 주소 `127.0.0.1:9092`, Kafka UI `127.0.0.1:8081` 바인딩 확인
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.command.TransferCommandTest` 성공 (2026-08-19, 전체 15개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL 포함 8개 테스트 클래스·전체 49개, 실패·오류·건너뜀 0개)
- 이체 요청 DTO 15개, Producer 6개, Service 3개, MockMvc API 4개 테스트 성공 (2026-08-19, 전체 28개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL 포함 12개 테스트 클래스·전체 77개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.producer.TransferCommandProducerIntegrationTest` 성공 (2026-08-19, Testcontainers Kafka 실제 발행·수신 검증 1개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL·Kafka 포함 13개 테스트 클래스·전체 78개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests 'com.example.realtime.transfer.messaging.consumer.*'` 성공 (2026-08-19, Consumer 단위·통합 테스트 3개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-19, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 81개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.account.domain.AccountTest` 성공 (2026-08-20, Account 도메인 테스트 11개, 실패 0개)
- Docker Desktop 정지 상태에서 첫 전체 빌드의 Testcontainers 테스트가 기동되지 않는 것을 확인하고 Docker Engine 시작
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 89개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.account.domain.AccountTest --tests com.example.realtime.transfer.domain.AccountTransferTest` 성공 (2026-08-20, 도메인 테스트 15개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 15개 테스트 클래스·전체 92개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest` 성공 (2026-08-20, 정상 이체·잠금 순서 테스트 2개, 실패 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest` 성공 (2026-08-20, 실제 Settlement Handler 추가 후 테스트 Handler 격리 검증)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 16개 테스트 클래스·전체 94개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest` 성공 (2026-08-20, 정상 이체·멱등성·충돌 단위 테스트 7개, 실패 0개)
- `./gradlew.bat compileTestJava` 성공 (2026-08-20, Mockito 제네릭 unchecked 경고 제거 확인)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 16개 테스트 클래스·전체 99개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest --tests com.example.realtime.transfer.service.SettlementIntegrationTest` 성공 (2026-08-20, 실패 분기와 실제 PostgreSQL rollback 테스트 13개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 17개 테스트 클래스·전체 105개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest` 성공 (2026-08-20, 실제 Kafka→Consumer→Settlement→PostgreSQL과 offset commit 정상 경로 검증 1개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 17개 테스트 클래스·전체 105개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementConcurrencyIntegrationTest` 성공 (2026-08-20, 같은 출금 계좌와 반대 방향 동시 이체 테스트 2개, 실패 0개)
- `./gradlew.bat clean build` 성공 (2026-08-20, Testcontainers PostgreSQL·Kafka 포함 18개 테스트 클래스·전체 107개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test` 선택 실행 성공 (2026-08-26, 동시 계좌 생성·동일 requestId 경쟁·실제 row lock·Settlement timeout·Kafka fail-closed 핵심 통합 테스트 9개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, Spring Boot 3.5.16과 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 117개, 실패·오류·건너뜀 0개)
- 전체 테스트에서 Kafka 정상 처리 후 offset commit, Handler·역직렬화 실패 시 Consumer 정지와 offset 미커밋 검증 성공
- 전체 테스트에서 PostgreSQL SQLState `23505` UNIQUE 경쟁 rollback과 잠금 timeout SQLState `57014` 검증 성공
- `git diff --check` 성공 (2026-08-26, 소스·설정·문서 공백 오류 없음)
- `docker compose config --quiet`와 `docker compose up -d --wait --wait-timeout 240` 성공 (2026-08-26)
- Compose PostgreSQL `SELECT 1`, Redis `PING=PONG`, Kafka KRaft `LeaderId=1`·`MaxFollowerLag=0`, Kafka UI health `UP` 확인
- 공유 `.env`를 읽는 기본 `local` 프로필로 `./gradlew.bat bootRun` 성공, HikariPool 시작·PostgreSQL `15432` 연결·Flyway V1 최신 상태 확인
- 로컬 애플리케이션 `health`, `liveness`, `readiness` 응답 모두 `UP` 확인 후 애플리케이션 프로세스 종료
- `./gradlew.bat test --tests com.example.realtime.config.ApplicationProfileConfigurationTest --tests com.example.realtime.transfer.service.SettlementTimeoutIntegrationTest --rerun-tasks` 성공 (2026-08-26, 수정 후 관련 테스트 3개, 실패 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementServiceTest --rerun-tasks` 성공 (2026-08-26, 7-1 이벤트 발행 포함 단위 테스트 11개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, 7-1 완료 후 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 117개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.service.SettlementIntegrationTest --rerun-tasks` 성공 (2026-08-26, AFTER_COMMIT commit·rollback 경계 포함 통합 테스트 4개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-08-26, 7-2 완료 후 Testcontainers PostgreSQL·Kafka 포함 22개 테스트 클래스·전체 119개, 실패·오류·건너뜀 0개)
- `./gradlew.bat test --tests com.example.realtime.transfer.event.TransferCompletedEventListenerTest --tests com.example.realtime.transfer.service.TransferPostCommitServiceTest --tests com.example.realtime.transfer.service.SettlementIntegrationTest --rerun-tasks` 성공 (2026-09-08, 7-3 위임·새 트랜잭션 선언·commit/rollback·예외 격리 관련 11개, 실패 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-09-08, 7-3 완료 후 Testcontainers PostgreSQL·Kafka 포함 24개 테스트 클래스·전체 126개, 실패·오류·건너뜀 0개)
- `./gradlew.bat compileTestJava` 성공 (2026-09-08, 7-4 Kafka Consumer 통합 테스트 변경 컴파일 확인, 39초)
- `./gradlew.bat test --tests com.example.realtime.transfer.messaging.consumer.TransferCommandConsumerIntegrationTest --rerun-tasks` 성공 (2026-09-09, 후속 처리 예외에도 Settlement 결과와 Kafka offset commit을 유지하는 실제 PostgreSQL·Kafka 통합 테스트 1개, 실패·오류 0개)
- `./gradlew.bat clean build --rerun-tasks` 성공 (2026-09-09, 7-5 최종 검증, 2분 51초, Testcontainers PostgreSQL·Kafka 포함 24개 테스트 클래스·전체 126개, 실패·오류·건너뜀 0개)
- `git diff --check` 성공 (2026-09-09, 7단계 복습·면접 가이드와 단계 종료 작업 규칙 문서 검사)
- `git diff --check` 성공 (2026-09-11, 문서 7개 변경의 공백 오류 검사)
- PowerShell에서 `Get-Content -Raw -Encoding UTF8`와 정규식으로 Markdown 상대 링크를 추출하고 `Test-Path -LiteralPath`로 검사 성공 (2026-09-11, 문서 7개·내부 파일 링크 29개, 누락 0개)
- `git diff --stat`와 변경 내용 검토 완료 (2026-09-11, Markdown 문서만 변경, 현재 단계 7 완료·다음 작업 8-1·기존 테스트 기록 유지 확인)
- 문서만 변경하여 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않음 (2026-09-11)
- `./gradlew.bat --version` 실패 (2026-09-11, 후속 1~7단계 코드 리뷰 환경에 JAVA_HOME과 PATH의 java가 없어 Gradle 시작 불가). Docker CLI도 현재 환경에서 발견하지 못해 코드 테스트·Testcontainers 재실행은 수행하지 못함; 프로젝트 테스트 실패로 판정하지 않음.
- `git diff --check` 성공 (2026-09-11, 후속 리뷰 기록 포함). 애플리케이션·설정·테스트 코드는 변경하지 않음.
- 문서만 변경하여 컴파일·단위 테스트·Docker·Testcontainers·전체 빌드는 실행하지 않음 (2026-09-13). 새 가이드의 테스트 설명은 기존 테스트 코드와 과거 실행 기록에 근거하며, 2026-09-11 후속 리뷰 항목의 재현·수정 완료를 뜻하지 않음.
- `git diff --check` 성공 (2026-09-13). 신규 미추적 파일은 이 명령의 검사 대상이 아니므로 PowerShell의 `Get-Content -Raw -Encoding UTF8`·정규식·`Test-Path -LiteralPath`로 변경 문서 8개의 본문도 직접 검사: 끝 공백 오류 0개, 상대 파일 링크 169개 누락 0개, 60개 문항 번호 연속성 정상, 재현 명령의 테스트 클래스 참조 44개 누락 0개.
- 문서와 현재 코드·테스트·기존 실행 기록 대조 완료 (2026-09-13): 최초 단계와 이후 안정화·7단계 변경 구분, 후속 리뷰 미해결 상태와 Consumer 기본 비활성화 유지, 코드·설정·테스트 변경 없음.

## 1~7단계 후속 리뷰 — 2026-09-11

코드·설정·기존 테스트와 공식 라이브러리 동작을 대조한 정적 리뷰다. 아래 항목은 이 환경에서 런타임 재현하거나 수정하지 않았다. 기존 126개 테스트 성공 기록을 이번 재검증 결과로 사용하지 않는다. 현재 단계와 다음 작업은 유지하며, 보완 구현 시에는 별도의 명시적 요청에 따라 범위를 정한다.

위 설명과 아래 표는 9월 11일 당시 기록이다. 9월 16일 사용자 요청에 따른 수정 상태는 다음 보완 절에서 관리한다.

| 보완 항목 | 확인한 근거와 후속 검증 |
| --- | --- |
| 계좌 ID의 소수 입력 | CreateTransferRequest와 TransferCommand의 Long 필드 이전에 Jackson의 기본 float→integer 변환이 적용될 수 있음. JSON의 `targetAccountId: 2.9`를 2로 처리하지 않고 거부하는 HTTP·Kafka 역직렬화 검증 필요. [Jackson 2.21.4 기본값](https://github.com/FasterXML/jackson-databind/blob/jackson-databind-2.21.4/src/main/java/com/fasterxml/jackson/databind/DeserializationFeature.java) 참고. |
| Producer 전체 대기 시간 | TransferCommandProducer의 timeout은 send가 반환한 Future의 get에만 적용됨. metadata·buffer 대기는 Kafka max.block.ms의 별도 한도이며 현재 명시 설정 없음. broker 미접속 상태에서 전체 호출 시간을 검증하고 시간 제한의 의미를 정할 것. [Kafka 3.9 Producer 설정](https://kafka.apache.org/39/configuration/producer-configs/) 참고. |
| HTTP 오류의 500 변환 | GlobalExceptionHandler의 Exception catch-all이 별도 처리하지 않는 MVC 예외까지 500으로 변환함. 지원하지 않는 메서드·Content-Type·존재하지 않는 경로에 대한 405·415·404 응답 검증 필요. |
| 공유 .env의 해석 차이 | application-local.yml은 .env를 Java properties로 읽지만 Compose는 dotenv 문법으로 읽음. 따옴표로 감싼 값과 인라인 주석 등에서 값이 달라질 수 있음. 실제 파일을 읽는 검증과 공통 문법 제한 또는 로딩 방식 정리 필요. 기존 프로필 테스트는 withPropertyValues로 값을 주입하므로 이 차이를 검증하지 않음. |

추가 검증 공백: 7단계의 실제 새 트랜잭션·DB 재조회 성공을 관측하는 통합 검증, DB commit 이후 ACK 이전 중단과 Kafka 재전달을 연결한 검증이 필요하다. 현재 테스트의 annotation 확인·호출 횟수 확인·Settlement 직접 중복 호출 검증과 구분한다. Retry·DLT·FDS·보안의 향후 구현 항목은 이번 1~7단계 결함으로 세지 않았다.

## 후속 리뷰 보완 — 2026-09-16

- HTTP DTO·Kafka 명령의 두 계좌 ID에 `StrictLongDeserializer` 적용. 소수·지수·문자열·Long 범위 초과를 거부하고 HTTP 400 및 Kafka 역직렬화 오류 헤더를 검증한다.
- MVC의 잘못된 경로·메서드·Content-Type에 404·405·415와 공통 오류 형식을 유지한다. 405의 `Allow` 헤더도 유지한다. 알 수 없는 내부 오류의 500 처리에는 변화가 없다.
- Producer `max.block.ms=1000`으로 metadata/buffer 대기를 제한한다. 기존 ACK 대기 5초와 합한 Kafka 대기 예산은 6초이며 절대 HTTP SLA는 아니다. 실제 Kafka 클라이언트를 응답 없는 loopback 포트에 연결하는 테스트를 추가했다. timeout 뒤 전달 여부는 여전히 불확실하므로 동일 requestId 재요청 정책을 유지한다.
- `.env`를 Java properties로 해석하지 않고, `SharedEnvPropertySourceLoader`가 문서화한 공통 문법만 허용한다. 실제 파일 기반 Spring ConfigData 테스트와 같은 합성 fixture의 Compose 값 비교를 추가했다. 사용자의 `.env`는 변경하거나 출력하지 않았다.
- PostgreSQL 실제 `txid_current()` 값 차이와 `transaction_read_only=on`, 실제 후속 서비스의 재조회·검증 정상 반환을 함께 관측하는 테스트를 추가했다. Listener 바깥에서 결과를 assert하므로 예외 격리 때문에 실패가 통과로 보이지 않는다.
- 실제 Kafka 통합 시나리오에서 DB commit 후 ACK 직전에 예외를 주입하고 offset 미진행을 확인한다. Consumer를 재시작해 같은 레코드가 재전달된 뒤 잔액·거래 건수·이벤트 호출이 중복되지 않고 offset만 진행하는지 확인한다. OS 프로세스 강제 종료 실험이나 FDS 복구 보장을 뜻하지 않는다.
- Consumer 기본 비활성화와 임시 fail-closed 정책은 유지한다. Retry·DLT·FDS·미래 API는 추가하지 않는다.

검증 진행 기록:

- 최초 sandbox Gradle 실행은 배포 파일 다운로드 권한 문제로 시작하지 못했다. 사용자 캐시 접근이 가능한 권한으로 실행했다.
- 관련 빠른 테스트 52개 중 51개 통과, 신규 실제 `.env` 로딩 테스트 1개 실패. 확장자 힌트를 `.sharedenv`로 수정한 뒤 해당 클래스 10개 테스트 통과.
- `docker compose config --quiet` 성공. Docker Desktop 시작 후 `docker info`에서 Engine 29.6.2 확인.
- `docker compose --env-file src/test/resources/config/shared.env config --format json` 결과의 DB·사용자·비밀번호를 같은 fixture의 Spring 기대값과 비교해 일치 확인. 실제 비밀값은 사용하지 않았다.
- PostgreSQL·Kafka 포함 `./gradlew.bat clean build` 성공: 2분 23초, 26개 클래스·152개 테스트, 실패·오류·건너뜀 0개. 신규 PostgreSQL 트랜잭션 관측과 Kafka ACK 실패·재전달 시나리오도 통과했다.
- 전체 빌드 후 입력 테스트에서 동일 계좌 검증으로 잘못 통과할 가능성을 제거했다. `./gradlew.bat test --tests '*TransferControllerTest' --tests '*TransferCommandTest'` 재실행 성공: 43초, 2개 클래스·33개 테스트, 실패 0개. 현재 `build/test-results`에는 이 마지막 선택 실행 결과가 남는다.
- `git diff --check`, 신규 파일 포함 끝 공백 검사, 변경 문서 상대 링크 검사 성공. 테스트 컨테이너는 자동 정리되어 `docker ps`에 실행 중 컨테이너가 없다. Docker Desktop 엔진은 켜둔 상태다. 커밋·푸시는 이번 요청 범위에 포함하지 않아 수행하지 않았다.

## 8-1 완료 내용 — 2026-09-17

- 오류를 제한 재시도·업무/입력 실패 이관·정지/조사로 구분하고 requestId UNIQUE 경쟁과 commit 결과 불명 경로를 별도 취급하도록 결정
- 최초 포함 3회·간격 1초, 같은 partition 재시도, 세션별 횟수의 한계와 120초 운영 목표 예산 결정; 실제 반환 상한이나 측정 결과가 아님
- 메시지별 최종 실패 감사 → DLT 성공 확인 → 발행 확인 감사 → offset 순서, 중간 장애와 중복 DLT의 재개 규칙 결정
- 감사 메시지 식별자·이벤트별 UNIQUE, nullable requestId·transfer, 성공 업무 멱등성과 메시지별 실패를 구분하는 계약 결정
- DLT 원문·헤더 범위, 보존·수동 재처리·Topic 준비·활성화 조건 및 실제 PostgreSQL·Kafka로 확인할 인수 기준 정리
- 코드·마이그레이션·설정 변경 없음. 아직 8단계 전체 완료가 아니므로 STAGE_8_REVIEW는 단계 종료 시 작성

## 8-2 완료 내용 — 2026-09-17

- `TransferFailureClassifier`: cause/SQLException nextException 순회, 원인 순환 방어, 알려진 DB 오류와 업무·역직렬화 오류 분류, 기본 STOP, 결과 불명·requestId UNIQUE의 재확인 판단
- `TransferRetryPolicy`: 메시지별 Session, 최초 포함 3회·1초 대기 판단, 예외 종류 변경에도 횟수 유지, 종료한 Session 재사용 거절, interrupt·취소의 전파 판단
- `BalanceLimitExceededException`: 입금 결과 한도 초과만 식별하고 기존 IllegalArgumentException 상속·메시지·실패 시 잔액 유지 보존
- 분류기·정책 테스트 신규 작성, Account와 Consumer 테스트 보강 및 관련 73개 단위 테스트 통과
- 정책은 실제 sleep·트랜잭션 재시작·복구·ACK를 실행하지 않는다. Consumer와 전용 factory는 변경하지 않았으며, 단계 전체 완료는 아님

## 8-3 완료 내용 — 2026-09-21

- 사용자 요청으로 `V2__add_audit_message_identity.sql`만 작성했다. 메시지 식별 컬럼·시도 횟수, 전체 NULL 또는 완전한 메타데이터 CHECK, 원본 식별자·event_type UNIQUE를 추가한다. 기존 V1은 변경하지 않았다.
- 기존 감사 행 보존을 위해 새 컬럼 전체 NULL을 허용한다. 새 메시지 기록은 아래 recordMessage()에서 필수값을 검증하며, 이후 저장 Service도 이 계약을 따라야 한다.
- V2 작성 시에는 파일 내용과 공백만 확인했다. 애플리케이션 시작 시 Flyway가 V2를 적용할 수 있으므로 로컬 기동 전 검증이 필요하다.
- 후속 사용자 요청으로 AuditLog에 V2 대응 필드 5개와 getter를 추가했다. 기존 행의 NULL을 읽도록 Integer·Long과 nullable 매핑을 사용하고, 기존 생성자·record()는 유지했다. setter와 메시지 생성·검증 로직은 아직 추가하지 않았다.
- `./gradlew.bat compileJava compileTestJava` 성공(23초), `git diff --check` 성공. 이번 변경은 필드 매핑과 getter 추가에 한정하며 단위 테스트·DB 적용·PostgreSQL 통합 테스트·전체 빌드는 실행하지 않았다. 컴파일 성공을 스키마 적용 검증으로 보지 않는다.
- 이어서 사용자 요청으로 `AuditLog.recordMessage(...)`를 추가했다. group·topic의 null/공백·255자 초과, partition·offset의 null/음수, 시도 횟수의 null/0 이하를 거부한다. requestId·transfer는 nullable을 유지하며 기존 record() 동작과 생성자의 기본 검증을 보존한다. 원본 식별자는 trim 등으로 바꾸지 않는다.
- `./gradlew.bat test --tests com.example.realtime.audit.domain.AuditLogTest` 성공(19초). 정상·경계값·잘못된 입력·기존 생성 경로의 단위 테스트 22개, 실패·오류·건너뜀 0개. `git diff --check` 성공. 이번에는 객체 생성만 검증했고 DB 적용·Docker·통합 테스트·전체 빌드는 실행하지 않았다.
- `AuditLogRepository`에 원본 식별자·eventType 조회와 이름 있는 UNIQUE 제약을 대상으로 한 `INSERT ... ON CONFLICT DO NOTHING`을 추가했다. `AuditLogService.saveMessage()`는 REQUIRES_NEW·READ_COMMITTED·10초 timeout으로 저장 후 조회하고 동일 내용은 기존 ID·시각을 반환한다. 다른 내용이면 AuditRecordConflictException을 던지고 기존 기록은 유지한다.
- 동일 내용 비교는 requestId·transferId·processingStatus·errorCode·정제된 요약·attemptCount를 포함하며 createdAt·id는 제외한다. 원문/예외 메시지 정제와 감사 이벤트 선택은 후속 Consumer 복구 호출부의 책임이다. 이 Service를 임의 원문 저장 API로 사용하지 않는다.
- `findMessage()`는 별도 읽기 전용 트랜잭션에서 조회한다. DB 오류를 빈 결과나 성공으로 바꾸지 않는다. 기존 메타데이터 없는 record()는 saveMessage()에서 거부한다.
- Docker Desktop이 꺼져 있어 시작한 뒤 `./gradlew.bat test --tests com.example.realtime.audit.domain.AuditLogTest --tests com.example.realtime.audit.service.AuditLogServiceIntegrationTest --tests com.example.realtime.persistence.DatabaseIntegrationTest` 성공(37초): 3개 클래스·45개 테스트, 실패·오류·건너뜀 0개.
- 실제 PostgreSQL에서 V1 기존 행을 보존하는 V2 적용, JPA 초기화, NULL 업무 참조, 이벤트별 표식 저장, 반복 requestId, 중복 저장, 상충 기록 거부, 실제 UNIQUE 경쟁 대기, 바깥 rollback과 별도 감사 commit, FK 실패 전파/rollback, CHECK를 검증했다. 테스트용 격리 DB만 사용했고 로컬 Compose DB에는 V2를 적용하지 않았다.
- 이번 범위는 감사 저장 계층이다. DLT_PUBLISHED 테스트 표식 저장은 Kafka 발행 성공을 검증한 것이 아니다. 실제 재시도·DLT·offset 연결, 전체 clean build, Git 커밋·푸시는 수행하지 않았다.

## 8-4 부분 진행 — 2026-09-21

- `TransferDltPublisher`와 통제된 `TransferDltErrorCode`, 실패 시 `DltPublishException`을 추가했다. 정상 명령은 네 필드 JSON bytes, 역직렬화 실패는 호출부가 제공하는 원본 key/value bytes로 발행한다. raw bytes를 Base64 JSON으로 변환하지 않고 null도 보존한다.
- 원본 consumer group·topic·partition·offset, 오류 코드·메시지 구성 시각과 확인 가능한 requestId만 새 헤더로 만든다. 입력 헤더·직렬화된 예외·stack trace는 복사하지 않는다. 원본 partition 번호로 DLT에 발행한다.
- 기존 ProducerFactory의 접속 설정을 복사하되, 전용 private factory/template에 byte[] serializer·acks=all·idempotence·최대 1초 metadata/buffer 대기를 적용했다. KafkaTemplate Bean을 추가하지 않아 기존 HTTP 명령용 Boot 자동 설정을 유지한다.
- `app.kafka.topics.transfer-command-dlt`와 `app.kafka.dlt.publish-timeout=10s` 설정을 추가했다. 단조 시계로 변환·send 경과 시간을 차감하고 Future는 남은 예산만 기다린다. send 전 metadata 대기 예산 부족·send 후 소진·ACK 실패/timeout을 성공으로 취급하지 않고 interrupt는 복원한다. Producer 초기화·스케줄링까지 강제 중단하는 절대 10초 SLA가 아니며, timeout 뒤 지연 발행·DLT 중복 가능성은 남는다.
- raw bytes 추출, 기존 실패 감사 표식 조회, 오류 분류→오류 코드 매핑, DLT 발행 확인 표식 저장, 재시도 실행·결과 재확인·ACK는 후속 작업이다. 발행기 자체는 DB나 offset을 변경하지 않는다.
- 이번 범위에서는 Docker·Kafka/PostgreSQL 통합 테스트·전체 빌드를 실행하지 않는다. 실제 broker ACK·raw bytes round-trip·broker 장애 시간 측정은 8단계 통합 검증에 남는다.
- `./gradlew.bat test --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest' --tests '*TransferCommandProducerTest' --tests '*ApplicationProfileConfigurationTest'` 재실행 성공(19초): 4개 클래스·27개 테스트, 실패·오류·건너뜀 0개. 첫 실행에서는 테스트 전용 Context의 Duration 변환 설정 부재로 구성 테스트 1개가 실패했고, ApplicationConversionService를 테스트 초기화에 적용한 뒤 같은 범위를 통과했다.
- 정상 JSON·raw bytes/null 보존, 헤더 허용 목록·원본 partition, Future/즉시 실패·serialization 실패, send 경과 시간 차감·예산 소진, interrupt 복원, 기존 Boot KafkaTemplate 유지와 전용 serializer/metadata 한도를 검증했다. 기존 8-3 변경을 보존했으며 커밋·푸시는 하지 않았다.

## 커밋 인수인계 정리 — 2026-09-21

- 사용자 요청으로 8-3 전체 변경과 8-4 DLT 발행기 첫 작업을 함께 커밋할 수 있도록 문서를 정리했다. 코드 변경 없이 기존 45개 PostgreSQL/단위 검증과 27개 빠른 검증 기록을 구분해 유지한다.
- README·프로젝트 개요·진행 상태·설계 결정·API 명세에 구현 범위와 Consumer 미연결 상태를 반영했다. 문서 정리 중 테스트는 재실행하지 않으며 공백·문서 상대 링크·스테이징 파일 목록만 확인한다.
- V2는 테스트용 PostgreSQL에만 적용했다. 로컬 Compose DB·실제 `.env`는 변경하지 않았으며, 새 PC에서는 애플리케이션 실행 시 V2가 적용될 수 있음을 확인한다. 8단계 복습/면접 가이드는 대단계 완료 후 작성한다.

## 8-4 복구 서비스 부분 진행 — 2026-09-23

- `TransferFailureRecoveryService`의 정상 명령/raw bytes 진입점을 추가했다. 이 서비스에는 실패가 확정된 메시지만 전달하며 결과 불명 거래를 최종 실패로 판단하는 기능은 없다.
- 두 표식 조회 → FINAL_FAILURE/FAILED 저장 → DLT 발행 → DLT_PUBLISHED/SENT 저장 순서로 실행한다. 기록 없음/실패만 있음/둘 다 있음/발행 확인만 있음에 대해 신규 처리/이관 재개/발행 생략/중단으로 분기한다. 성공 반환은 ACK를 실행했다는 의미가 아니다.
- 기존 실패의 오류 코드·시도 횟수·requestId를 사용하고 재분류하거나 실패 요약을 덮어쓰지 않는다. 같은 원본에서 확인 가능한 requestId가 다르거나 표식의 식별자·상태·코드·횟수·거래 참조가 맞지 않으면 중단한다. 미지원 저장 오류 코드를 예외 메시지에 그대로 출력하지 않는다.
- 신규 실패 요약은 통제된 오류 코드별 고정 문구만 사용한다. 원문·Throwable·임의 예외 메시지를 감사 기록에 넣지 않는다. 발행 확인 기록은 실패와 같은 코드·횟수·업무 참조를 가지며 errorMessage는 NULL이다.
- 전체 복구를 DB 트랜잭션으로 묶지 않고 `Propagation.NEVER`로 기존 트랜잭션 안의 호출을 금지한다. 실제 감사 저장은 기존 AuditLogService의 REQUIRES_NEW 경계를 사용한다. 이번 단위 테스트의 annotation 확인은 실제 트랜잭션 적용·commit 검증과 구분한다.
- 조회·저장·발행 오류를 삼키지 않으며 단계 사이 interrupt도 중단한다. DLT 발행 후 확인 감사 저장이 실패하면 재개 시 DLT가 중복될 수 있고, 두 기록이 모두 확정된 뒤에는 재발행하지 않는다. 동시 복구 실행 간 DLT exactly-once나 처리권 확보는 보장하지 않는다.
- 이번에는 mock 기반 순서·실패·재개 검증만 수행한다. Docker·DB/Kafka 통합 테스트·전체 빌드·Consumer 활성화·커밋·푸시는 하지 않는다. 두 감사 조회 사이에 동시 변경을 관측해 모순으로 판단한 경우도 보수적으로 중단하며, 실제 재할당·동시 복구는 활성화 전 통합 검증 대상이다.
- `./gradlew.bat test --tests '*TransferFailureRecoveryServiceTest' --tests '*AuditLogTest' --tests '*TransferDltPublisherTest' --tests '*TransferDltPublisherConfigurationTest'` 재실행 성공(23초): 4개 클래스·72개 테스트(복구 서비스 신규 31개), 실패·오류·건너뜀 0개. 최초 실행의 2개 실패는 Mockito strict stubbing에서 첫 조회의 빈 응답을 명시하지 않은 테스트 설정 문제였고, 이를 보완한 뒤 같은 범위를 통과했다.
- 문서 진행 상태를 갱신하고 `git diff --check`, 신규 파일 포함 끝 공백 및 변경 문서 상대 링크를 확인했다. 실제 트랜잭션/메시지 전달 검증 결과로 확대 해석하지 않는다.

## 8-4 Consumer 연결 및 최소 통합 검증 — 2026-09-23

- `TransferRecordProcessor`가 원본 감사 표식 확인 → 별도 Settlement 트랜잭션 최대 3회/고정 1초 → 완료 재확인 또는 최종 실패 복구를 담당한다. `TransferCommandConsumer`는 처리 정상 반환 후에만 ACK하고, 복구 예외를 재시도 루프로 되돌리지 않는다.
- `CompletedTransferLookup`은 REQUIRES_NEW/readOnly/10초 경계에서 COMPLETED와 payload를 확인한다. 일치하면 중복 성공, 다른 payload이면 충돌 이관, 거래 미존재/예상 밖 상태/조회 오류이면 offset 유지·정지한다.
- 수신을 ByteArrayDeserializer로 바꾸어 key/value 원문을 Processor까지 보존한다. 명시적 JSON·UTF-8 검증 실패와 null/tombstone은 raw DLT로 이관한다. 파서 설정 오류는 정지한다. 예외 상세나 입력 헤더를 감사 기록에 복사하지 않는다.
- 전용 factory에 max.poll.records=1, max.poll.interval.ms=300000, auto commit=false, MANUAL_IMMEDIATE, 동기 commit 대기 10초를 적용했다. Hikari 연결 대기는 5초다. 120초 목표 예산에서 새 시도 여유 15초가 부족하면 정지하며 강제 취소 상한은 아니다.
- `./gradlew.bat compileTestJava --offline` 성공(31초).
- `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferRetryPolicyTest' --tests '*TransferFailureClassifierTest'` 성공(35초): 5개 클래스·98개 테스트.
- 처음 Docker 엔진이 꺼져 있어 `docker desktop start` 후 테스트했다. `./gradlew.bat test --offline --tests '*TransferCommandConsumerIntegrationTest' --tests '*TransferCommandConsumerFailureIntegrationTest'` 성공(2분 24초): 2개 클래스·6개 실제 PostgreSQL/Kafka 테스트.
- 최종 설정·DB 완료 재조회 검증 포함 `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest' --tests '*TransferCommandConsumerTest' --tests '*TransferFailureRecoveryServiceTest' --tests '*TransferRetryPolicyTest' --tests '*TransferFailureClassifierTest' --tests '*TransferCommandConsumerIntegrationTest' --tests '*TransferCommandConsumerFailureIntegrationTest' --tests '*ApplicationProfileConfigurationTest'` 성공(2분 40초): 8개 클래스·106개 테스트, 실패/오류/건너뜀 0개.
- 통합 검증: 정상 정산·DB commit 뒤 ACK 전 중단/재전달과 잔액 멱등성, 실제 DB의 완료 일치/충돌/미존재 조회, 계좌 미존재 감사 2건·DLT·offset, 잘못된 JSON 원문 보존, DLT 실패 후 정지/재시작 시 Settlement 생략, 발행 확인 저장 실패 후 허용되는 DLT 중복, 미확인 오류의 감사/DLT/offset 미진행을 확인했다. 장애는 실제 DB/Kafka를 쓰면서 spy로 해당 경계의 예외를 주입했으며 실제 broker 네트워크 장애·commit 응답 유실 재현과 구분한다.
- 마지막 리뷰에서 업무 예외로 감싼 SQL 일시 오류도 분류 우선순위에 맞게 RETRIES_EXHAUSTED로 기록하도록 보완했다. `./gradlew.bat test --offline --tests '*TransferRecordProcessorTest'` 성공(43초): 17개, 실패/오류/건너뜀 0개. 이 매핑 보완 후 전체 통합 범위를 반복하지는 않았다.
- 전체 clean build와 8단계 전체 인수표는 아직 실행하지 않았다. Topic 프로비저닝·기본 활성화·커밋·푸시도 하지 않았다. 테스트용 컨테이너와 애플리케이션 Context는 테스트 종료 시 정리하며 Docker Desktop 엔진은 켜 둔다. 로컬 Compose DB와 `.env`는 변경하지 않았다.
- README·개요·진행 상태·설계 결정·API 명세를 최신 연결 상태로 갱신했다. `git diff --check` 및 문서 상대 링크 37개(오류 0개)를 확인했다.

## 8-5 Topic 준비 — 2026-09-23

- `scripts/Initialize-KafkaTopics.ps1` 작성: 로컬 Compose Kafka에서 기존 대상 Topic을 모두 사전 확인하고 없는 Topic만 생성한 뒤 다시 확인한다. `-CheckOnly`는 조회만 하며, 누락·불일치·CLI 실패 시 중단한다. 기존 Topic 삭제·설정 변경·파티션 증설은 하지 않는다.
- 원본/DLT 각각 파티션 3·복제 1·cleanup.policy=delete·retention.bytes=-1, 보존 기간 7일/14일을 명시한다. 두 생성은 원자적이지 않으며 중간 실패 후 재실행으로 이어갈 수 있다.
- Compose에 auto-create 비활성화 설정을 추가했다. 실행 중 broker에 적용하지 않았으며 실제 반영은 단계 종료 실행 검증에서 확인한다. `.env`·volume·기존 Kafka 데이터는 변경하지 않았다.
- `docs/KAFKA_TOPICS.md`에 로컬 실행·불일치 대응·운영 배포 전 권한/보존/파티션/가용성 체크리스트를 기록했다. Consumer는 기본 비활성화로 유지한다.
- `./scripts/Test-KafkaTopicProvisioning.ps1` 성공: 가짜 Docker 응답을 사용하는 빠른 스크립트 테스트 7개. 실제 Docker/Kafka 프로세스·Topic 생성·통합 테스트·전체 빌드는 실행하지 않았다. Java 변경이 없어 Gradle 컴파일도 실행하지 않았다.
- `git diff --check`와 PowerShell Parser의 스크립트 2개 구문 검사 성공. 변경 문서 링크/상태 일관성도 확인했다. 실제 CLI 출력·broker 설정 반영은 아직 검증하지 않았으며 8단계 전체 종료 때 검증한다. 커밋·푸시는 하지 않았다.

## 다음 작업

13단계 완료 → 14단계 배포 범위·비용·접근 제한·TLS·백업/복구 설계

- 10단계 자동화·프로세스 인수와 STAGE_10_REVIEW.md를 완료했다. 검증 한계는 [인수 결과](STAGE_10_ACCEPTANCE.md)에 보존하며 모든 운영 장애를 보장한다고 표현하지 않는다.
- [11단계 인수 기록](STAGE_11_ACCEPTANCE.md)에 자동화·프로세스·사용자 실제 Slack 수신/SENT 결과를 구분해 기록했다. 복습/면접 문서도 갱신했다.
- [데모 보안 계약](DEMO_SECURITY.md)의 역할 제어·헤더 Bearer·로컬 바인딩을 구현했다. 웹 실행에는 두 역할 토큰의 해시가 필요하며 실제 `.env`나 토큰은 에이전트가 변경하지 않았다. 소단계 검증은 컴파일·빠른 테스트로 제한했다.
- 12단계 [인수 기록](STAGE_12_ACCEPTANCE.md)·[면접 복습](STAGE_12_REVIEW.md)을 완료했다. 13단계 [이미지 계획](CONTAINER_IMAGE.md)·[격리 실행](CONTAINER_RUN.md)·[CI build/scan](IMAGE_CI.md)을 작성하고 [로컬 인수](STAGE_13_ACCEPTANCE.md)/[면접 복습](STAGE_13_REVIEW.md)을 완료했다. 보안 패치 후 전체 회귀 819개·이미지 실행·Linux HIGH/CRITICAL gate를 통과했다. 코드 커밋 5851f2b의 원격 CI/SHA 산출물도 확인했고, 공개 배포는 별도 14단계다. 소단계는 정적/빠른 검증만 하고 전체 회귀는 단계 종료에 모아서 한다. 외부 TLS/방화벽·백업/복구는 14단계에서 결정·검증하며 기존 MDC/외부 대시보드 장기 목표를 이번 완료로 취급하지 않는다.
- 로컬 이체 데모가 필요하면 V3 적용 전 모든 구버전 Consumer/진행 중 트랜잭션을 종료하고 Topic·기존 offset을 확인한 뒤 명시적으로 Consumer를 활성화한다. 혼합 rolling 배포는 지원하지 않는다.
- 커밋·원격 반영 여부는 `git status -sb`와 `git log -1 --oneline`으로 확인한다.

8-1 설계 완료는 Retry·DLT 구현 완료나 새 조회 API 제공을 뜻하지 않는다. 9~15단계의 결정 항목은 [프로젝트 개요](PROJECT_OVERVIEW.md)에 보존하며 지금 선행 구현하지 않는다.

## 알려진 제약

- 로컬 빌드와 실행은 Temurin JDK 21을 사용한다.
- Windows 예약 포트 범위와의 충돌을 피하기 위해 Redis 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 `6379`이다.
- 로컬 PostgreSQL, Redis, Kafka는 각각 단일 인스턴스이며 고가용성을 제공하지 않는다.
- Docker Engine 29와 현재 Testcontainers/docker-java 조합의 자동 API 협상 문제를 피하기 위해 Gradle 테스트 작업에 `api.version=1.44`를 고정한다.
- 애플리케이션에 입력되는 금액은 정수부 최대 17자리, 유효 소수부 최대 2자리로 제한한다.
- Testcontainers의 Kafka 정상 경로는 실제 Settlement까지 연결했지만, 로컬·운영 Consumer는 기본 비활성화 상태다.
- `AFTER_COMMIT` 연결과 10단계 복구 DB·Redis 통합 및 실제 JVM 재시작/타이머 복구를 검증했다. 수동 선점 commit의 실제 TCP 응답 유실도 확인했지만 모든 장애 지점을 망라하지 않는다. 11단계 Slack 구현과 합성 Alert 실발송은 완료했고 기본 비활성화는 유지한다. 컨테이너 이미지 파이프라인과 배포 기능은 아직 구현하지 않았다.
- 로컬 Topic 생성·반복 실행·설정 반영은 검증했지만 기존 메시지가 있는 Topic의 보존/운영 클러스터 준비를 대신하지 않는다.
- 메시지 행 잠금 보호의 PostgreSQL 통합 검증을 완료했다. 자동 메시지 소비를 피하기 위해 `app.kafka.consumer.transfer-command.enabled` 기본값은 false로 유지하고 실제 실행 시 명시적으로 활성화한다.
- Consumer 활성화 시 알려진 오류는 제한 재시도 또는 감사·DLT 복구 후 ACK한다. 미확인 오류·결과 불명·복구 실패는 offset을 넘기지 않고 정지한다.
- 12-3 readiness에 활성 Consumer 부모/자식의 누락·정지·일시정지 상태를 반영했다. 단, 컨테이너 RUNNING은 broker 연결·할당·처리 진전/lag를 증명하지 않으며 readiness 실패 자체가 API 직접 호출을 차단하지 않는다. FDS/알림 진단은 별도 info이며 비활성화는 전체 파이프라인 준비 완료가 아니다.
- Settlement 실패는 트랜잭션 밖으로 전파해 잔액과 거래 저장을 rollback한다. 감사 Service의 별도 트랜잭션을 Consumer 실패 경로에 연결했으며, commit 결과 불명은 먼저 완료 거래를 재확인한다.
- Settlement 트랜잭션 timeout 기본값은 10초이며 배포 환경의 DB 지연 특성에 맞춘 조정과 관측 지표는 12단계에서 보완한다.
- 120초는 처리 목표 예산이지 강제 취소 SLA가 아니다. 감사 표식만으로 이미 진행 중인 다른 실행을 취소하거나 DB/Kafka 원자성을 보장하지 않는다.
- 10-5의 조회 HTTP 계약과 12-2의 READER/OPERATOR 역할 제어를 구현했다. 완료 거래와 메시지 단위 실패(UNKNOWN)를 구분하며 404를 이체 실패로 해석하지 않는다. 합성 데이터 전체 조회 권한이지 고객 계좌 소유권 보호가 아니다. 역할 토큰 만료/개인별 회수는 없으며 원격 TLS/접근 제한은 미검증이다.
- Testcontainers Kafka는 현재 Confluent Platform 7.6.1 이미지를, 로컬 Compose는 Apache Kafka 3.9.0 KRaft 이미지를 사용하므로 배포 이미지 자체의 완전한 동등성은 보장하지 않는다.
