# 이미지 CI — 13-4

2026-10-04: workflow 정적 검사와 [13단계 로컬 인수](STAGE_13_ACCEPTANCE.md)를 완료했다. 보안 패치 후 전체 회귀 819개·이미지 실행·Linux Grype gate(Critical/High 0)를 통과했다. **코드 커밋 5851f2b의 [GitHub CI](https://github.com/JunMass/realtime-transfer-fds/actions/runs/37190222044)도 모두 성공했고, 내려받은 artifact의 revision·image ID를 대조했다.**

## 실행 흐름

[기존 CI](../.github/workflows/ci.yml)는 main push/PR, [주간 점검](#주간-점검--2026-12-19-추가)과 수동 실행에서 돈다.

1. `build`: 기존 Java 21 `./gradlew clean build --no-daemon` 테스트를 그대로 수행한다.
2. `demo-js`(2026-11-30 추가): Node 22로 데모 UI의 `scripts/demo-core.test.cjs`·`scripts/demo-ui.test.cjs`를 실행한다. Gradle 밖의 JS 회귀를 잡기 위한 job이며 브라우저 검사는 포함하지 않는다.
3. `image`: `needs: [build, demo-js]`로 두 작업이 모두 성공해야 Linux amd64 앱 이미지를 빌드한다. Dockerfile 안에서는 테스트를 중복 실행하지 않는다. 2026-12-19부터는 JAR를 다시 빌드하지 않고 build job이 만든 [테스트한 JAR](#테스트한-jar-사용--2026-12-19-변경)를 넣는다.
4. runner 로컬의 `realtime-transfer-fds:sha-<GITHUB_SHA>`를 Grype로 검사한다. `docker:` source로 지정하여 같은 이름의 원격 이미지를 대신 검사하지 않는다.
5. 성공/실패와 관계없이 생성된 검사 증거를 artifact로 14일 보관한다. 취약점/검사 오류로 실패한 job을 업로드 성공으로 통과시키지 않는다.

### 주간 점검 — 2026-12-19 추가

- **언제:** 매주 일요일 10:00 UTC(한국 시각 일요일 19:00)에 main의 최신 커밋으로 전체 CI를 실행한다. 2026-12-20에 사용자 요청으로 월요일 03:00에서 옮겼다. Actions 화면의 "Run workflow"(`workflow_dispatch`)로도 같은 실행을 할 수 있다.
- **왜:** push/PR 실행은 Gradle 빌드 캐시를 쓴다. 입력이 같으면, 예를 들어 문서만 바꾼 PR이면 `:test`가 `FROM-CACHE`로 복원되고 테스트가 다시 돌지 않는다. 또 이미지 검사는 커밋이 있을 때만 돌아서, 커밋이 없는 동안 새로 공개된 CVE를 놓친다.
- **무엇이 다른가:** 주간·수동 실행만 `--no-build-cache`를 붙여 모든 테스트를 실제로 실행한다. 이미지 job은 원래 `cache-db: 'false'`로 매번 최신 취약점 DB를 받으므로 그대로 둔다. Grype 예외의 `review-by` 기한 검사도 매주 돈다.
- **한계:**
  - GitHub는 공개 저장소에 60일 동안 활동이 없으면 예약 실행을 멈춘다. 그때는 Actions 화면에서 다시 켠다.
  - 예약 실행은 정각에 바로 시작된다는 보장이 없다. GitHub Actions가 붐빌 때(특히 매시 정각)는 늦게 시작되고, 아주 붐비면 그 회차를 건너뛸 수도 있다.
  - 실패 알림은 GitHub 기본 설정을 따른다. 예약 실행의 알림은 cron 설정을 마지막으로 바꾼 사용자에게 간다.
  - 기반 이미지는 digest로 고정돼 있어 주간 실행이 이미지를 새로 받지는 않는다. 같은 이미지를 새 DB로 다시 검사하는 것이다.
  - 2026-12-19 첫 수동 실행과 PR 18에서 Docker 빌드 안의 Gradle이 Maven Central의 `429 Too Many Requests`로 실패했다. 같은 날 [테스트한 JAR 사용](#테스트한-jar-사용--2026-12-19-변경)으로 CI의 Docker 빌드에서 Gradle을 빼서 이 원인을 없앴다. 기반 이미지 pull과 runtime의 `apt-get`은 여전히 네트워크를 쓰므로, 그쪽 일시 장애로 실패하면 실패한 job만 다시 돌려 확인한다.

### 테스트한 JAR 사용 — 2026-12-19 변경

- **무엇을:** build job이 `clean build`로 만든 실행 JAR(`APP_JAR`, 약 99MB)를 artifact `app-jar`로 1일 보관한다. image job은 이 JAR를 받아 `docker build --build-context builder=<폴더>`로 Dockerfile의 `builder` 단계를 대신한다. BuildKit은 이름이 같은 단계를 이 폴더로 바꾸므로, CI의 Docker 빌드에서는 Gradle이 돌지 않고 Maven Central에도 접속하지 않는다.
- **확인:** 빌드 뒤 이미지의 `/app/app.jar`를 꺼내 받은 JAR와 SHA-256을 비교하고, 다르면 job을 실패시킨다. 일치한 값은 증거 artifact의 `app-jar.sha256`에 남긴다. artifact 다운로드도 서버의 digest와 맞지 않으면 실패한다(download-artifact v8 기본값).
- **바뀐 보증:** 전에는 이미지 안에서 JAR를 다시 빌드해서, 테스트한 JAR와 바이트 단위로 같다고 할 수 없었다. 이제 이미지에는 같은 실행에서 테스트를 통과한 JAR가 들어간다.
- **바뀌지 않은 것:** Dockerfile의 단계 구성은 그대로다(주석만 추가). 로컬 `docker build`와 배포 묶음은 이전처럼 소스에서 JAR를 빌드한다. runtime 단계, 검사 대상, Grype 설정도 같다.
- **이전 방법 (같은 날 대체):** 처음에는 Docker 빌드 안의 Gradle이 429·5xx·시간 초과를 받으면 60초, 120초를 쉬고 최대 3번 다시 빌드하게 했다. PR 18에서 429가 3분 넘게 이어져 세 번 모두 실패했다(이미지 빌드 단계 01:39:32~01:43:15 UTC). 짧은 429만 덮을 수 있어 이 방법으로 바꿨고, 재시도와 `build-attempts.txt`는 지웠다.
- **택하지 않은 방법:**
  - **BuildKit 캐시(GitHub Actions cache):** 새 외부 Action이 필요하다. Gradle 의존성 캐시 마운트는 GitHub cache로 내보내지지 않고, 코드가 바뀌면 Gradle 단계 레이어도 다시 만들어진다.
  - **Maven Central 미러:** Gradle 저장소 설정을 바꾸고 새 신뢰 대상을 더해야 한다. Plugin Portal 경로도 따로 바꿔야 한다.
  - **재시도 시간 늘리기:** 한도가 얼마나 이어질지 몰라 실패 시 job만 길어진다.
- **한계:** job 사이에 약 99MB 업로드·다운로드가 더해진다. 기반 이미지 pull과 runtime의 `apt-get`은 여전히 네트워크를 쓴다. 단계 바꾸기는 BuildKit 기능이라 고전 builder에서는 동작하지 않는다. 그때는 Docker 안에서 Gradle이 다시 돌고, 만들어진 JAR가 다르면 위 해시 비교가 실패로 알린다.

### 일시적 다운로드 오류 재시도 — 2026-12-19 추가

같은 날 [테스트한 JAR 사용](#테스트한-jar-사용--2026-12-19-변경)으로 대체했다. 재시도의 내용과 대체 이유는 그 절의 "이전 방법"에 있다. 이 제목은 앞선 기록의 링크를 위해 남긴다.

PR의 `GITHUB_SHA`는 기본 checkout이 사용하는 합성 merge commit일 수 있다. PR head SHA로 표시하지 않는다. 2026-12-19부터 이미지에는 build job이 만든 JAR가 그대로 들어가며 image job이 SHA-256으로 확인한다. 그 전 실행의 이미지는 컨테이너 안에서 JAR를 다시 빌드했으므로 테스트 job의 JAR와 바이트 단위 동일성을 보증하지 않았다.

## 검사 정책

- [Anchore Scan Action](https://github.com/anchore/scan-action/tree/27805bf3b4e84b4a5c980df22ed233c00390a439) v7.4.2를 full commit SHA로 고정하고 Grype v0.118.0을 명시한다. 앱 최종 이미지의 OS 패키지와 포함된 Java JAR를 검사한다. 별도 DB/Kafka/Redis 이미지·builder 전용 도구는 이번 검사 대상이 아니다.
- HIGH 또는 CRITICAL이면 실패한다. `only-fixed: false`여서 수정본이 없는 항목도 자동 제외하지 않는다. LOW/MEDIUM은 보고서에서 확인하며 gate 통과가 취약점 0건이라는 뜻은 아니다.
- [명시적 Grype 설정](../.github/grype.yaml)은 원칙적으로 ignore 목록을 비워 두고 DB 자동 갱신·나이 검증·갱신 확인 필수를 사용한다. 2026-12-02~2026-12-16에는 CVE-2026-133325(`tomcat-embed-core` 11.0.29) 1건을 기한부 예외로 두었다. Tomcat 11.0.30을 적용하면서 해제했고 현재 ignore 목록은 비어 있다. 근거와 해제 기록은 [설계 결정](DECISIONS.md)에 있다. 예외마다 `review-by` 날짜가 필요하며, 이미지 job의 첫 단계가 날짜 누락이나 기한 경과를 발견하면 실패한다. 설치/DB 조회/검사 오류는 실패다. 자동 ignore 생성이나 `continue-on-error`는 사용하지 않는다. [Grype 설정 근거](https://oss.anchore.com/docs/reference/grype/configuration/).
- 취약점 발견 시 패키지/현재 버전/수정 버전/실제 사용 경로를 확인한다. 기본 이미지 또는 의존성 갱신 후 다시 검사하며 수정본 없는 항목도 영향·근거·기한이 있는 별도 검토 없이 무시하지 않는다.
- OS 패키지 수정본이 배포판에는 있지만 기반 이미지에 아직 없으면, 해당 패키지만 버전을 고정해 올린다. 전체 `apt-get upgrade`는 쓰지 않는다. 2026-12-16~18에는 glibc 3개 패키지(CVE-2026-136270)를 이렇게 올렸다. 2026-12-18부터는 새 기반 이미지에 glibc 수정이 들어와 그 고정을 지웠고, 대신 `login`·`passwd`(CVE-2026-150246)를 이렇게 올린다. 근거와 해제 조건은 [설계 결정](DECISIONS.md)에 있다.
- scanner release 설치물과 최신 취약점 DB 다운로드에는 네트워크가 필요하다. Action SHA 고정이 모든 전이 의존성/취약점 DB의 불변성이나 공급망 안전을 보증하지는 않는다.

## 증거 확인

GitHub → Actions → CI 실행 → `Build and scan image`의 결과와 artifact `image-scan-<SHA>-<attempt>`를 확인한다.

- `revision.txt`: 검사 대상 소스 revision.
- `app-jar.sha256`(2026-12-19 추가): 이미지 안 `/app/app.jar`와 일치를 확인한 build job JAR의 SHA-256. 같은 날 잠시 있던 `build-attempts.txt`는 재시도를 지우면서 없앴다.
- `image-id.txt`: 빌드한 로컬 이미지 ID. registry에 게시하지 않았으므로 RepoDigest로 표현하지 않는다.
- `scan-requested-at.txt`: 검사 요청 직전 UTC 시각. 완료 시각이나 취약점 DB 생성 시각이 아니다.
- `grype.json`: 발견된 항목, 패키지 정보, scanner descriptor의 버전·DB 메타데이터를 포함한 원본 보고서. 13-5 Windows 최초 실패와 Linux 비교/패치 후 성공 보고서에서 버전·DB·이미지 식별자를 확인했다. Linux 원격 CI도 Critical/High 0을 확인했으며 Medium 73/Low 16/Negligible 3 매칭은 남아 있다.

이미지 빌드/검사 초기 단계에서 실패하면 보고서가 없거나 증거 일부만 남을 수 있다. 이 경우 job 로그와 실패 원인을 확인하고 '취약점 없음'으로 해석하지 않는다. artifact 보관 기간이 지나기 전에 필요한 인수 결과를 문서에 요약한다. 이미지 자체는 업로드하지 않는다.

## 권한과 검증 범위

`contents: read`만 사용한다. 새 image job의 checkout은 Git credential 저장을 끈다. registry login/push, packages/security-events 쓰기 권한, Slack/DB/데모 토큰과 배포 명령은 추가하지 않았다. 보고서 업로드는 실행 증거 저장이지 이미지 게시가 아니다. 2026-10-04 코드 커밋 5851f2b를 푸시해 원격 workflow를 실행·검증했다. 결과만 기록하는 후속 Markdown 커밋은 [skip ci]로 같은 전체 검사를 반복하지 않으며 검증 코드 SHA와 구분한다.

공식 릴리스에서 확인한 scan/upload Action SHA와 입력을 사용했다. 2026-12-19에 추가한 download-artifact도 공식 v8.0.2 태그의 commit SHA로 고정했다. 같은 실행의 artifact만 받으므로 권한을 더하지 않았다. 체크섬을 확인한 임시 actionlint 1.7.12로 workflow YAML·GitHub 표현식·Action 입력을 검사했다(`-shellcheck= -pyflakes=`). shellcheck/pyflakes는 실행하지 않았다. 이후 13-5 최초 gate 실패를 보안 패치와 Linux 대조로 보완했고, 갱신된 DB로 Critical/High 0·exit 0을 확인했다. 이후 원격 GitHub runner에서도 전체 테스트·이미지 검사와 artifact 저장 성공을 확인했다. 기존 `.env`, 로컬 서비스와 데이터는 변경하지 않았다.
