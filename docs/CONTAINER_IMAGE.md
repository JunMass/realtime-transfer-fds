# 13단계 애플리케이션 이미지 계획

2026-10-04: **13단계 로컬·원격 CI 인수 완료.** 보안 패치 후 회귀 819개·격리 실행·Linux HIGH/CRITICAL gate를 통과했다. [인수 결과](STAGE_13_ACCEPTANCE.md)에 최초 실패·보완·남은 경고와 한계를 기록했다. 코드 커밋 5851f2b의 원격 CI·SHA 산출물도 확인했으며 기존 Compose·실제 `.env`·실행 중 서비스는 보존했다.

## 목표와 범위

동일한 소스와 실행 조건을 추적할 수 있는 Java 애플리케이션 이미지를 만든다. PostgreSQL·Kafka·Redis는 기존처럼 별도 서비스로 둔다. EC2/Nginx/TLS, 원격 배포·registry 게시와 백업/복원은 이번 설계 완료에 포함하지 않는다.

### 빌드와 실행 분리

- Java 21 JDK builder에서 저장소 Gradle Wrapper로 `bootJar`만 생성하고 Java 21 JRE runtime에 실행 JAR만 복사한다. 로컬에서 만들어 둔 JAR를 사용하는 방식 대신 이미지 내부 빌드로 빌드 경로를 통일한다.
- `build`나 `test`를 Dockerfile 안에서 실행하지 않는다. 기존 CI의 `clean build` 검증을 유지하고, 그 성공 뒤 이미지 빌드·검사를 연결한다. Docker socket을 builder에 제공하지 않는다.
- runtime에는 Gradle·JDK compiler·소스·테스트 결과를 복사하지 않는다. 일반 JAR와 executable JAR가 섞이지 않도록 `bootJar` 결과 하나를 명시적으로 선택해 `/app/app.jar`로 복사한다.
- root가 아닌 고정 UID/GID로 실행하며 JAR는 실행 사용자가 변경할 필요가 없도록 둔다. exec 형식 `java -jar /app/app.jar`를 사용한다. 표준 출력 로그를 사용하고 `/tmp` 외 영속 쓰기 경로를 만들지 않는다. read-only filesystem과 임시 `/tmp` 조합은 종료 인수에서 검증한다.
- 초기 대상은 Linux amd64다. Temurin Java 21 JDK/JRE 계열을 후보로 하되 구현 때 제공 여부·패치·OS 지원을 확인하고 실제 tag와 digest를 기록한다. `latest` 또는 확인하지 않은 digest를 적지 않는다. digest 고정 후에도 보안 업데이트는 별도 확인·갱신해야 한다.

멀티스테이지의 빌드/실행 산출물 분리는 [Docker 공식 설명](https://docs.docker.com/build/building/multi-stage/), build context 제외와 base image 고정은 [이미지 빌드 지침](https://docs.docker.com/build/building/best-practices/)을 따른다. digest 고정만으로 의존성까지 포함한 bit-for-bit 재현성을 보장한다고 표현하지 않는다.

### 비밀값과 build context

- `.dockerignore`는 필요한 Wrapper·Gradle 설정·`src/main` 중심의 허용 목록으로 구성한다. `.env`/`.env.*`, `.git`, `.gradle`, `build`, `bin`, IDE 파일, 로그·덤프·테스트 증거를 context에서 제외한다. `.env.example`도 이미지 빌드에 필요하지 않다.
- Dockerfile도 필요한 경로만 명시적으로 `COPY`한다. `COPY . .`로 파일 전체를 가져오지 않는다.
- DB 비밀번호·Bearer 원문/해시·Slack Webhook을 Dockerfile, build ARG, 이미지 ENV, label, CI 출력에 넣지 않는다. 시작할 때 외부 설정으로 주입하며 실제 `.env`는 읽거나 복사하지 않는다.
- 런타임 환경변수도 Docker 관리 권한으로 조회될 수 있다. 운영체제/Docker 접근 제한이 필요하며 이것을 완성된 secret 관리 체계로 소개하지 않는다.

## 실행 설정: 기존 prod 프로필 재사용

새 container 프로필은 만들지 않는다. `SPRING_PROFILES_ACTIVE=prod`를 명시하여 기본 `local` 프로필의 `.env` 파일 import, localhost 연결, loopback 내부 바인딩을 사용하지 않도록 한다. 같은 Compose 네트워크에서의 연결 기준은 다음과 같다.

| 설정 | 컨테이너 실행 기준 |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://postgres:5432/<DB 이름>` |
| `DB_USERNAME`, `DB_PASSWORD` | 실행 시 외부 주입, 이미지에 기본 비밀값 없음 |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092` — 기존 내부 advertised listener 사용 |
| `REDIS_URL` | `redis://redis:6379` — 인증 환경이면 해당 실행 설정에 맞춤 |
| `DEMO_READER_TOKEN_SHA256`, `DEMO_OPERATOR_TOKEN_SHA256` | 서로 다른 유효 해시 외부 주입, 누락/잘못된 값은 기존 기동 거절 유지 |
| HTTP | 컨테이너 내부 `0.0.0.0:8080`, 호스트 공개 포트는 `127.0.0.1`로 제한 |

이 주소들은 같은 네트워크의 서비스 DNS 기준이며 호스트 `bootRun` 설정을 바꾸는 값이 아니다. 컨테이너의 `localhost`는 호스트 PC가 아니다. 기존 `docker-compose.yml`에는 앱을 추가하지 않고 13-3의 [전용 Compose](../compose.image-smoke.yml)와 [실행 안내](CONTAINER_RUN.md)를 작성했다. 앱 포트 기본값은 loopback 18080이며 기존 서비스 포트가 점유 중이면 별도 포트를 선택한다.

Consumer/FDS/알림/운영 CLI의 기본 비활성화를 그대로 둔다. 인증·readiness 계약도 바꾸지 않는다. 기본 health 성공은 전체 이체/FDS/Slack 경로의 성공을 의미하지 않는다. Flyway는 기동 때 실행되므로 이미지 확인을 위해 기존 DB에 임의로 연결하지 않는다. 실제 Slack 발송도 인수에 필요하지 않다.

## 이미지 식별과 CI 검사

- 검증된 clean 소스는 `sha-<commit SHA>` 태그와 revision label로 추적하고 최종 image ID/digest도 기록한다. 미커밋 로컬 변경은 별도 `local-dirty`로 구분하여 마지막 commit과 동일한 산출물이라고 표시하지 않는다.
- 기존 CI 테스트 gate를 유지하고 후속 이미지 job으로 분리한다. PR 이미지는 build/scan만 하며 registry 로그인·push 권한을 추가하지 않는다. 게시 대상과 공개 여부는 별도 승인 후 정한다.
- 13-4에서 Grype를 선정하고 [CI 설정](IMAGE_CI.md)을 작성했다. OS 패키지와 JAR 의존성을 검사하며 도구 버전·취약점 DB 메타데이터·image ID·결과를 보존하도록 설정했다. 13-5 최초 실패 후 패치·Linux 재검사에서 HIGH/CRITICAL gate를 통과했다. 원격 CI 보고서도 내려받아 커밋·이미지 ID·검사 결과를 확인했다. 검사 실패/DB 다운로드 실패를 통과로 취급하지 않는다.
- 기본 차단 기준은 HIGH/CRITICAL이며, 수정본 없는 항목도 자동 제외하지 않는다. 불가피한 예외는 CVE·영향·근거·기한을 기록한 명시적 검토가 필요하다. 스캔 통과가 취약점 부재를 보증하지는 않는다.

## 작업 순서와 완료 기준

1. **13-1 (완료):** 위 정책·실행 범위 설계와 문서 정합성 확인.
2. **13-2 (파일 작성 완료):** Dockerfile과 `.dockerignore` 작성. base image 참조와 Wrapper/Linux 경로·권한, context 제외 규칙을 정적으로 확인했다. 실제 빌드 성공을 의미하지 않는다.
3. **13-3 (설정 작성·정적 확인 완료):** 기존 prod 프로필을 사용하는 격리 실행 설정과 로컬 사용 안내. 기본 인프라·실제 `.env`는 덮어쓰지 않았으며 실제 실행은 아직 하지 않았다.
4. **13-4 (설정 작성·정적 확인 완료):** CI 이미지 빌드·Grype 검사 연결. 아직 원격 실행하지 않았으며 원격 게시·배포는 하지 않는다.
5. **13-5 (완료):** 보안 패치·전체 회귀 819개·이미지 빌드/격리 실행·Linux gate 통과, 인수/면접 복습 작성. 커밋·푸시와 원격 CI/SHA 이미지 확인까지 완료했다.

소단계는 정적 확인/빠른 단위 검증만 수행한다. 실제 이미지 빌드·컨테이너 실행·Testcontainers·전체 빌드는 13단계 종료에 모아서 한다. CI를 원격 실행시키는 push도 별도 요청 없이 하지 않는다.

종료 인수에서는 임시 DB/네트워크·합성 자격 증명을 사용해 migration/기동, health와 역할 인증, non-root 실행, SIGTERM 종료, read-only + `/tmp` 실행을 확인한다. 이미지 파일·설정/history 및 context에 제외 대상이 들어가지 않는지도 확인하되 비밀값을 출력하지 않는다. 자원/실행 시간 상한과 정리 대상은 실행 전에 정하고 기존 Compose volume은 건드리지 않는다. 기존 잔액·메시지 정합성 검증은 전체 회귀로 확인하며 이미지 smoke를 전 업무 시나리오 검증으로 과장하지 않는다.

## 13-2 작성 결과와 확인 범위

- [Dockerfile](../Dockerfile): JDK builder의 `bootJar --no-daemon` → JRE runtime. 정확한 현재 executable JAR 경로를 사용하며 버전/프로젝트 이름 변경 때 COPY 경로도 갱신해야 한다. 2026-12-19부터 CI는 builder 단계를 테스트한 JAR로 바꿔 쓴다([이미지 CI](IMAGE_CI.md#테스트한-jar-사용--2026-12-19-변경)). 이때는 `.github/workflows/ci.yml`의 `APP_JAR`도 함께 갱신한다. root 소유 JAR는 0444, 실행 UID/GID는 10001:10001이다. exec ENTRYPOINT로 Java를 시작한다.
- [.dockerignore](../.dockerignore): 기본 전체 제외 후 Wrapper·Gradle 설정·`src/main/java`·`src/main/resources`만 허용한다. 허용 디렉터리 안의 `.env`/인증서 개인키/로그·덤프도 추가 제외한다. 파일에 하드코딩한 비밀까지 탐지하는 기능은 아니므로 소스 리뷰는 필요하다.
- runtime 기본 프로필은 `prod`, revision label 기본값은 `local-dirty`다. 실제 접속 정보/해시는 runtime에서 주입해야 한다. `EXPOSE 8080`은 호스트 포트 공개 명령이 아니다. 실행 설정은 13-3에서 제공한다.
- 공식 registry의 manifest/config만 읽어 아래 index digest와 Linux amd64 지원을 확인했다. 두 이미지의 config 메타데이터는 `JAVA_VERSION=jdk-21.0.12.1+1`이다. 이미지를 pull하거나 실행해서 확인한 결과는 아니다. [공식 Temurin 이미지 목록](https://raw.githubusercontent.com/docker-library/official-images/master/library/eclipse-temurin)을 참고했다.

| Docker Hub 참조 | 고정 index digest |
| --- | --- |
| `eclipse-temurin:21-jdk-noble` | `sha256:70898f0f893a6b772a0f29834d8b022e3ac20b6a0c33a922973cf66342ef56be` |
| `eclipse-temurin:21-jre-noble` | `sha256:db4cf61361c5cea7f09b6bbfecfc909f5be488e00f8fb03a17c4426df1e05a25` (2026-12-18 갱신, 이전 `sha256:54999a956a8bf8be9af0052790a6a832bf91a62fad3199fd194c3cc28057fc62`, 그 전 `sha256:22138efd69393501fccd8176ae16b01791ed71ff801b28f0359415389b17c766`) |

2026-11-30 runtime만 갱신했다. 새 index의 amd64 config는 `JAVA_VERSION=jdk-21.0.13.1+2`, 생성 2026-11-20, 첫 layer가 당시 `ubuntu:noble`(2026-11-10)과 같다. 최신 취약점 DB에서 JDK 21.0.12.1의 HIGH 6건이 보고되어 수정판으로 올렸다. builder는 최종 이미지에 들어가지 않아 그대로 두었다. 이번에도 registry 메타데이터만 읽었고 pull·실행·로컬 scan은 하지 않았다.

2026-12-16: runtime digest는 그대로 두고, runtime 단계에 `libc6`·`libc-bin`·`locales`를 `2.39-0ubuntu8.13`으로 고정해 올리는 RUN을 추가했다(CVE-2026-136270). Docker Hub의 최신 `21-jre-noble` index(`d8c4be3c…`, 2026-12-02 생성, `JAVA_VERSION=jdk-21.0.13.1+2`)도 8.12를 포함해 digest 갱신으로는 해결되지 않는다. 근거와 해제 조건은 [설계 결정](DECISIONS.md)에 있다.

2026-12-18: runtime digest를 `db4cf613…`로 갱신했다. 새 index의 amd64 config는 2026-12-16 생성, `JAVA_VERSION=jdk-21.0.13.1+2`다. 이번에는 이미지를 pull해 실행했고, glibc 3개 패키지가 이미 2.39-0ubuntu8.13이어서 glibc 고정 RUN을 지웠다. 같은 이미지의 `login`·`passwd`는 1:4.13+dfsg1-4ubuntu3.2여서, 이 두 패키지를 3.4로 고정해 올리는 RUN으로 바꿨다(CVE-2026-150246). builder digest는 그대로다. 근거와 해제 조건은 [설계 결정](DECISIONS.md)에 있다.

PowerShell 정적 검사로 Wrapper LF, COPY 입력 존재, Gradle 프로젝트 이름/버전과 JAR 경로 일치, USER/ENTRYPOINT, 신규 파일 끝 공백을 확인했다. `git diff --check` 통과, 변경 문서 5개의 상대 링크 128개/누락 0개를 확인했다. Docker의 실제 ignore 처리·이미지 파일 내용·권한·기동·취약점 검사는 13-5에 남는다. Java 코드를 바꾸지 않아 컴파일/단위 테스트는 실행하지 않았다.

## 13-1 확인 이력

기존 Gradle/Wrapper, CI, 공통·local·prod 설정과 Compose 내부 listener/포트를 읽어 설계했다. 코드·실행 설정·CI는 수정하지 않았다. 문서 공백·상대 링크·현재/다음 단계 일관성만 확인하며 컴파일·테스트·이미지 빌드·스캔·실행은 하지 않는다.
