# 13단계 인수 결과

**2026-10-04: 13단계 완료. 로컬 회귀 819개·격리 이미지 실행에 이어 GitHub의 전체 빌드/테스트·이미지 빌드·보안 검사와 SHA 산출물까지 확인했다.** 공개 배포는 하지 않았으며 다음은 14단계 배포 설계다.

## GitHub 원격 인수 완료 — 2026-10-04

- 검증 코드 커밋: `5851f2bb8b93180757467459dbf5a69f33ac4238` (`main`). 미커밋 상태였던 선행 11~12단계와 13단계 구현·문서·테스트를 함께 포함했다. `bin/`은 Git 제외에 추가하고 실제 파일은 보존했다. `.env`/IDE 설정/빌드 증거는 제외했다.
- [CI 실행 37190222044](https://github.com/JunMass/realtime-transfer-fds/actions/runs/37190222044): **success**. `build`와 `Build and scan image` 모두 성공했다. 원격 Gradle `clean build --no-daemon` **7분 40초**, 이미지 내부 bootJar **40초**를 로그로 확인했다. 원격 테스트 XML은 별도로 업로드하지 않으므로 819개라는 정확한 집계는 앞선 로컬 XML 결과다.
- 이미지 `realtime-transfer-fds:sha-5851f2bb8b93180757467459dbf5a69f33ac4238`. artifact의 `revision.txt`가 검증 커밋과 같고, `image-id.txt`와 Grype source image ID 모두 `sha256:a0f367ee428ef09147a0a54bd126ca2ad0e9adbc551eede83db08b44bd1b0485`로 일치했다. registry 게시 이미지가 아니라 CI runner 로컬 이미지다.
- Grype **0.118.0**, 패키지 **235개** 검사, **Critical 0 / High 0 / Medium 73 / Low 16 / Negligible 3**. DB schema **v6.1.10**, built **2026-10-04T08:11:47Z**, valid true. 보고서 시각 `2026-10-04T09:00:40.927022612Z`(한국 시각 18:00:40). `only-fixed=false`, `fail-on-severity=high`, `exclude=[]`, DB 자동 갱신/나이 검사/갱신 확인 필수 true, 제외된 매칭 0개를 확인했다.
- artifact `image-scan-5851f2bb8b93180757467459dbf5a69f33ac4238-1`(ID `11298752197`)의 보고서·이미지 ID·revision·검사 요청 시각을 직접 내려받았다. 원격 보존 만료 예정은 `2026-10-18T09:00:41Z`다. 로컬 사본은 `build/stage13-evidence/remote-ci-37190222044/`의 scan 폴더와 build.log/image.log이며 Git 제외·clean 시 소실 가능하다.
- 최초 CI 성공 후 이 결과만 Markdown 문서 커밋으로 추가한다. 검증 코드 SHA는 위 커밋이며 문서 전용 후속 커밋에는 `[skip ci]`를 사용해 같은 전체 검사를 불필요하게 반복하지 않는다. 실패 검사를 우회한 것이 아니며 코드/설정 변경이 있으면 CI를 생략하지 않는다.
- 사용자가 별도로 로컬 health UP·계좌 생성 API·SQLTools 저장 조회를 확인했다. 이번 원격 인수 작업은 사용자 서버·기존 계좌/DB·Slack 설정을 변경하지 않았다. 이미지 push/배포/14단계 인프라 구현도 하지 않았다.

## 보안 보완·재검증 — 2026-10-04

사용자 승인 후 Spring Boot 3.5.16은 유지하고 [build.gradle](../build.gradle)의 관리 버전을 Tomcat **10.1.60**, Jackson BOM **2.21.7**, Netty **4.1.137.Final**, PostgreSQL JDBC **42.7.12**로 올렸다. 라이브러리 계열은 BOM/property로 함께 정렬하며 개별 전이 JAR 하나만 강제하지 않는다. Jackson annotations 2.21은 해당 BOM의 정상 관리 버전이다. Boot 업데이트 때 기본 BOM이 이 수정본 이상을 제공하는지 확인하고 불필요한 override를 제거한다.

이전 보고서의 Tomcat 수정 후보 10.1.58은 Maven Central에 없었다(404). 실제 공개된 10.1.60과 [Tomcat 공식 보안 공지](https://tomcat.apache.org/security-10.html)를 확인해 선택했다. 나머지 수정본도 Maven Central POM 제공 여부와 JAR 내부 버전을 확인했다. [Boot 관리 버전 override](https://docs.spring.io/spring-boot/gradle-plugin/managing-dependencies.html)는 가능하지만 기본 BOM 조합과 달라지므로 호환성 회귀를 함께 수행한다. 업무 코드·인증 계약·DB migration·기본 기능 활성화는 변경하지 않았다.

### OS 경고 대조

- 공식 체크섬을 검증한 Grype **0.118.0 Linux/amd64**로 이전 이미지를 다시 검사했다. 이미지 config ID와 DB schema v6.1.9/built `2026-10-02T06:31:53Z`는 이전 Windows 검사와 같다.
- 대조 실행만 기존 DB를 복사해 `--network none`, `GRYPE_DB_AUTO_UPDATE=false`, `GRYPE_DB_REQUIRE_UPDATE_CHECK=false`로 고정했다. 저장소/CI 설정은 변경하지 않았으며 최종 gate에서는 원래 DB 갱신·나이 검증 정책을 사용한다.
- 이전 이미지 Linux 결과는 **Critical 4 / High 7 / Medium 80 / Low 16 / Negligible 3**, exit 2다. 차단 대상은 Java archive 11개뿐이며 Windows의 binary/CPE HIGH/CRITICAL 45개가 재현되지 않았다. 파일 소유권은 `dpkg-query -S`로 openssl/curl/gzip/util-linux에 속함을 확인했다.
- Windows는 `docker:` source, Linux는 동일 이미지의 `docker-archive:` source였다. 따라서 OS 차이만을 유일한 원인으로 확정하거나 scanner 내부 버그를 증명했다고 하지 않는다. Docker 소켓·자격 증명을 노출하지 않고 읽기 전용 runtime에서 이미지 archive를 검사했다. 원격 Linux CI 자체를 실행한 결과도 아니다.
- ignore/VEX/심각도 완화는 추가하지 않았다. 배포판 버전 판정과 upstream binary/CPE 판정의 차이를 기록하며 모든 OS 취약점이 없다는 뜻으로 확대하지 않는다.

### 패치 후 실제 검증

- `.\gradlew.bat clean build`: **7분 31초, 87개 클래스·819개 테스트, 실패/오류/건너뜀 0**. 기존 증거는 clean 전에 `C:/Users/jws02/AppData/Local/Temp/fds-stage13-before-security-cc5e852d55334e2f853d2e1a4593ad9a`로 보존했다. `stage12Load`는 반복하지 않았다.
- `docker build --platform linux/amd64 --build-arg VCS_REF=local-dirty --tag realtime-transfer-fds:local-dirty .`: 성공. 컨테이너 내부 Gradle 빌드 1분 31초.
- `scripts/Test-ContainerImage.ps1 -DockerPath <Docker CLI 경로>`: **약 45초, HTTP 8개·migration 6개·non-root/read-only·SIGTERM 143/OOM false·Hikari 종료 통과**. 시험용 컨테이너/network/volume과 새 합성 데이터는 제거했다(백업 없이는 복구 불가). 기존 Compose 4개 동일 ID·healthy를 확인했다.
- 새 이미지 inspect ID: `sha256:64e6b87d5c418e21202472038eda9d483be0aa89689c26405723742b489f7804`. config ID: `sha256:0a37489beadaa777095b4da6c99763acce1f639935ef14a279ff7ef9b81cb97e`. local-dirty이며 커밋 재현 산출물은 아니다.
- Linux 최종 gate **exit 0: Critical 0 / High 0 / Medium 73 / Low 16 / Negligible 3**. DB schema **v6.1.10**, built **2026-10-03T06:31:58Z**, valid true, 검사 보고서 시각 `2026-10-04T01:53:37.429741202Z`. `auto-update/validate-age/require-update-check` 모두 true를 보고서에서 확인했다. ignore 없음·high 차단·수정본 없는 항목 포함 정책은 그대로다. DB 갱신을 포함해 약 13분이 걸렸으며 순수 이미지 검사 시간과 구분한다.
- 원본 자료는 `build/stage13-evidence/grype-initial.json`, `grype-linux-initial.json`, `grype-linux-patched.json`, `image-smoke.json`과 `build/test-results/test/`다. build 아래는 Git 제외이므로 다음 clean 전에 보존한다. 이전 image/JAR와 최초 실패 자료는 위 임시 백업에 있다.
- 이 로컬 검증 당시에는 원격 CI와 SHA 산출물 확인 전이었으며, 이후 위 원격 인수 절에서 완료했다. Medium 이하 92개 매칭은 보고서에 남아 있으며 전체 취약점 부재·실제 공격 가능성 검증·공개 운영 보안 인증을 뜻하지 않는다. 별도 DB/Redis/Kafka 이미지 검사는 포함하지 않는다.
- 이 로컬 검증 당시 실제 `.env`/기존 DB/Slack/서버, Git 원격은 변경하지 않았다. 이후 커밋·푸시와 원격 workflow만 수행했고 registry 게시·배포는 하지 않았다.

최종 검사는 Linux Grype 바이너리를 읽기 전용 Temurin 컨테이너에 바인드하고 `docker image save` 산출물에 `grype docker-archive:/evidence/patched-image.tar --config /config/grype.yaml --fail-on high --output json --file /evidence/grype-linux-patched.json`을 실행했다. `GRYPE_DB_CACHE_DIR`만 지정하고 DB 자동 갱신을 끄는 비교용 변수를 전달하지 않았다. Docker 소켓이나 실제 자격 증명은 마운트하지 않았다. 최종 image config ID가 새 이미지와 일치함을 확인했으며 원격 Action의 실행 성공을 대신하지 않는다.

저장소의 `ignore: []`는 사용자 추가 예외가 없다는 의미다. 실제 Grype descriptor에는 kernel header/linux-libc-dev 등 도구 내장 규칙 4개가 나타나지만 이번 최종 보고서의 `ignoredMatches`는 null(제외된 매칭 0개)이다. 빈 프로젝트 설정을 모든 도구 내장 규칙 제거로 설명하지 않는다.

## 최초 인수 — 2026-10-03

**아래는 2026-10-03 당시의 실패 이력이다.** 당시 전체 회귀·이미지 빌드·격리 실행은 통과했지만 취약점 gate가 실패하여 완료를 보류했다. 최신 결과는 위 2026-10-04 절을 따른다. GitHub 원격 workflow는 실행하지 않았다. 경고를 무시하거나 차단 기준을 낮추지 않았다.

## 실제 실행과 결과

| 검증 | 결과 |
| --- | --- |
| `./gradlew.bat clean build --offline` | 8분 48초, 87개 클래스·819개 테스트, 실패/오류/건너뜀 0 |
| `docker build --platform linux/amd64 --build-arg VCS_REF=local-dirty --tag realtime-transfer-fds:local-dirty .` | 성공. 컨테이너 내부 bootJar 빌드 1분 18초(전체 다운로드 포함 시간과 다름) |
| 이미지 JAR/설정 검사 | dependency JAR 95개, Flyway V1~V6 6개 포함. 검사한 파일명에서 `.env`/Git/테스트 입력 없음. 이미지 Env에 DB/데모/Slack 비밀 설정 없음 |
| 격리 HTTP 인수 | 8개 통과: liveness/readiness 200, 무인증 401, 새 DB 조회 404, READER 쓰기 403, OPERATOR 잘못된 입력 400, 생성 201/조회 200 |
| 실제 runtime | UID/GID 10001, read-only root, 읽기 전용 JAR, 쓰기 가능한 `/tmp`, `/workspace`·Gradle·javac 없음 |
| DB/종료 | Flyway 성공 6건, 합성 계좌 잔액 1000 저장/조회, SIGTERM 종료 코드 143·OOM false·Hikari shutdown 완료 |
| Grype 0.118.0 Windows/amd64 | **exit 2: Critical 15 / High 41 / Medium 116 / Low 23 / Negligible 3 매칭** |

Windows 로컬 Java는 Temurin 21.0.12, Docker Engine 29.6.2, Docker 메모리 약 7.54GiB/CPU 16개였다. 기반 이미지 메타데이터는 Java 21.0.12.1+1이다. 로컬 회귀와 컨테이너 runtime의 정확한 패치 버전이 같다는 주장은 하지 않는다. 12단계 부하/장애 전용 `stage12Load`는 이번 일반 build에 포함되지 않으며 재실행하지 않았다.

## 이미지 식별

- 태그: `realtime-transfer-fds:local-dirty` — 미커밋 작업 포함, commit 재현 산출물 아님.
- Docker inspect ID: `sha256:0ccbb5bd32c12536efb94964118be992213f881e3dd38d85364d9dc89a64319b`.
- Grype source의 image config ID: `sha256:5d865ee5eab1658f351ab2e6ae9bb314b7c15bb52a114065cdd873ad9500b9a0`. Docker Desktop의 index ID와 config ID는 서로 다른 객체다.
- 이미지에서 복사한 JAR SHA-256: `6f1c8a5b41c4ae9673eced567b2279fb8bbe92283affacf510f3fc016f4c9777`.
- 위 이미지는 원격 registry에 게시하지 않았다.

## 최초 실패와 보완

첫 이미지 인수에서는 health/readiness HTTP 200까지 확인했으나 PowerShell 응답 Content가 byte[]인 경우를 처리하지 못해 JSON 상태 검사에서 실패했다. [인수 스크립트](../scripts/Test-ContainerImage.ps1)에 UTF-8 변환을 추가하고 같은 범위를 새 전용 DB에서 재실행했다. 두 번째 실행은 약 54초로 통과했다. 앱 Java 코드나 인증 계약을 변경하지 않았다.

스크립트는 기존 `fds-image-smoke` 컨테이너/volume/network가 있으면 실행·삭제를 거절한다. 생성한 프로젝트만 finally에서 정리하며 일회용 비밀은 메모리에서 생성하고 기록하지 않는다. 자동 스캔/FDS/Consumer/Slack은 비활성화다. 실행기 설정 전체의 보안 인증이나 모든 장애 경로 검증은 아니다.

## 취약점 결과와 남은 일

사용 명령은 `grype docker:realtime-transfer-fds:local-dirty --config .github/grype.yaml --fail-on high --output json --file build/stage13-evidence/grype-initial.json`이다. DB schema v6.1.9, built `2026-10-02T06:31:53Z`, valid true를 보고서에서 확인했다.

HIGH/CRITICAL 56개 매칭은 **Java archive 11개 + binary/CPE 45개**로 나뉜다. 중복·오탐·실제 도달 가능성 판정 전의 scanner 매칭 수이며 독립 공격 경로 56개라는 뜻이 아니다.

| Java 대상 | 현재 이미지 버전 | 보고서의 수정 버전 후보 |
| --- | --- | --- |
| Tomcat embed core | 10.1.55 | 10.1.58 |
| Jackson core/databind | 2.21.4 | 2.21.7 (일부 databind 항목은 2.21.6) |
| Netty codec/handler | 4.1.135.Final | codec 4.1.136.Final / handler 4.1.137.Final |
| PostgreSQL JDBC | 42.7.11 | 42.7.12 |

위 후보를 이미 적용했다고 표현하지 않는다. 같은 계열 BOM/모듈 정렬과 실제 repository 제공 여부·호환성 확인 후 업데이트하고 이미지 재검사 및 영향 테스트가 필요하다. 예시 공식 공지는 [Netty SNI 처리](https://github.com/netty/netty/security/advisories/GHSA-c4c3-7fpv-j4q5), [pgjdbc channel binding](https://github.com/pgjdbc/pgjdbc/security/advisories/GHSA-j92g-9f8w-j867), [Jackson forward reference](https://github.com/FasterXML/jackson-databind/security/advisories/GHSA-cxp5-3px4-pw24)다. 라이브러리 포함 사실과 해당 공격 조건을 실제 서비스가 만족하는지는 구별한다.

OS binary 경고에는 upstream 숫자만 사용한 curl 8.5.0/OpenSSL 3.0.13 등이 있다. 실제 dpkg 버전은 curl `8.5.0-2ubuntu10.15`, openssl `3.0.13-0ubuntu3.16`, gzip `1.12-1ubuntu3.2`, util-linux `2.39.3-9ubuntu6.6`로 확인했다. Ubuntu backport/파일 소유권과 Linux scanner에서의 판정을 대조해야 한다. **45개를 모두 오탐이라고 확정하거나 통째로 ignore하지 않았다.** Windows 검사 결과를 Linux CI 실행 결과로 대신하지 않는다.

## 보존·정리·한계

- 로컬 증거: `build/test-results/test/`, `build/stage13-evidence/grype-initial.json`, `image-smoke.json`, `image-smoke-first-attempt.json`, `image-app.jar`. build 하위 자료는 Git 제외이며 이후 clean 전에 별도 보존해야 한다.
- 기존 12단계 build 증거는 clean 전에 임시 폴더 `C:/Users/jws02/AppData/Local/Temp/fds-stage12-evidence-0b08709357244ea4af459476d388f4be`로 복사했다. 임시 폴더는 영구 보관을 보장하지 않는다.
- 두 인수 실행에서 만든 전용 DB volume/컨테이너/network와 임시 JAR 검사 컨테이너를 제거했다. 삭제한 것은 새 합성 데이터뿐이며 백업 없이는 복구할 수 없다. 기존 Compose 4개는 동일 ID·healthy를 유지했다.
- 실제 `.env`/DB/Slack/기존 서버는 변경하지 않았다. Java 의존성 버전도 아직 바꾸지 않았으며 커밋·푸시·원격 CI·registry 게시·배포는 하지 않았다.
- 실제 build context 전송은 352.86kB였으며 `.dockerignore`/명시 COPY와 JAR 파일명을 확인했다. 모든 파일 내용의 비밀 탐지나 외부 보안 인증을 수행한 것은 아니다.
- 다음은 보안 의존성 업데이트·OS 판정 대조·재검증이다. 이 확인 전 14단계 공개 배포나 13단계 완료로 넘어가지 않는다.
