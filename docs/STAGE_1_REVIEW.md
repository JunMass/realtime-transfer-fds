# 1단계 복습 및 면접 가이드

- 작성일: 2026-09-13
- 검토 기준 커밋: `34a5869` (`docs: clarify roadmap, handoff, and stage 1-7 review findings`)
- 범위: Spring Boot, Java 21, Gradle Wrapper, 프로필과 Actuator 기반 구성
- 이 문서는 7단계까지 진행한 현재 코드를 바탕으로 1단계 주제를 복습한다. Spring Boot 버전 갱신, Wrapper checksum, 프로필 테스트와 CI처럼 이후 안정화에서 보완한 항목을 1단계 최초 구현으로 설명하지 않는다.
- 이번 작업은 문서 작성이며 컴파일·단위 테스트·컨테이너 빌드를 실행하지 않았다. 과거 실행 기록은 [진행 상태](PROGRESS.md)의 최근 검증에서 확인한다.

## 1. 목표와 현재 구현 근거

개발 PC가 바뀌어도 같은 빌드 도구와 Java 기준으로 프로젝트를 시작하고, 실행 환경별 설정과 기본 상태 확인 경로를 구분하는 것이 목표다. 이 단계의 기반 구성만으로 이체 정합성이나 운영 준비가 완료되는 것은 아니다.

| 확인할 내용 | 현재 코드 근거 |
| --- | --- |
| Spring Boot 3.5.16, Java 21 toolchain, 의존성·테스트 설정 | [build.gradle](../build.gradle) |
| Gradle 8.10.2 배포 주소와 SHA-256 | [gradle-wrapper.properties](../gradle/wrapper/gradle-wrapper.properties) |
| 애플리케이션 시작점 | [RealtimeTransferApplication.java](../src/main/java/com/example/realtime/RealtimeTransferApplication.java) |
| 기본 프로필, 공통 설정과 Actuator 노출 | [application.yml](../src/main/resources/application.yml) |
| local·test·prod 설정 분리 | [local](../src/main/resources/application-local.yml), [test](../src/main/resources/application-test.yml), [prod](../src/main/resources/application-prod.yml) |
| 현재 프로필 값 연결 테스트 | [ApplicationProfileConfigurationTest.java](../src/test/java/com/example/realtime/config/ApplicationProfileConfigurationTest.java) |
| 현재 애플리케이션 Context 초기화 테스트 | [RealtimeTransferApplicationTest.java](../src/test/java/com/example/realtime/RealtimeTransferApplicationTest.java) |
| 이후 안정화에서 추가한 자동 빌드 | [ci.yml](../.github/workflows/ci.yml) |

현재 `build.gradle`에는 뒤 단계에서 추가한 JPA·Flyway·Kafka·Testcontainers 의존성도 들어 있다. 1단계의 Web·Validation·Actuator 기반과 이후 기능을 위한 의존성 확장을 구분해 설명한다.

## 2. 예상 면접 질문과 코드 기반 답변

### 질문 1. Java 21을 설치하는 것과 Gradle toolchain을 지정하는 것은 어떻게 다른가요?

모범 답변:

> JDK 설치는 실행 가능한 도구를 PC에 준비하는 작업이고, toolchain 설정은 프로젝트가 사용할 컴파일러와 JDK 기준을 코드로 명시하는 작업입니다. `build.gradle`의 `JavaLanguageVersion.of(21)`로 개발자별 기본 Java가 달라도 같은 Java 버전을 요구하게 했습니다. 현재 저장소만으로 JDK 설치까지 완료되는 것은 아니므로 새 PC에서는 먼저 `java -version`과 JDK 21 경로를 확인합니다.

꼬리 질문: `JAVA_HOME`이 비어 있으면 반드시 빌드할 수 없나요?

> PATH에서 Java를 찾을 수 있는지도 확인해야 합니다. 둘 다 없으면 Wrapper를 시작할 Java가 없으므로 빌드가 불가능합니다. 반대로 터미널의 Java 확인만으로 프로젝트 toolchain 선택까지 검증했다고 보지 않고 Gradle 실행 결과도 확인합니다.

### 질문 2. Gradle을 직접 설치하지 않고 Wrapper를 사용하는 이유는 무엇인가요?

모범 답변:

> 개발 PC와 CI가 저장소에 기록된 Gradle 8.10.2를 사용하도록 하기 위해서입니다. Windows는 `gradlew.bat`, Linux와 macOS는 `gradlew`를 실행합니다. 이후 안정화에서 배포 파일의 SHA-256도 기록해 내려받은 Gradle 파일을 검증하도록 보완했습니다. Wrapper는 Gradle 버전 차이를 줄이지만 JDK, Docker나 네트워크 준비까지 대신하지는 않습니다.

꼬리 질문: 버전과 checksum이 같으면 모든 PC에서 결과가 완전히 같나요?

> 빌드 도구는 맞출 수 있지만 운영체제, Docker Engine, 외부 저장소 접근, 런타임 설정 같은 조건은 남습니다. 그래서 README의 준비 절차와 CI, 실제 인프라 통합 테스트를 함께 사용합니다.

### 질문 3. Spring Boot와 라이브러리 버전을 어떤 기준으로 관리하나요?

모범 답변:

> 현재 Boot 플러그인은 3.5.16으로 지정하고, Boot의 의존성 관리를 받는 Spring·Kafka·테스트 의존성은 개별 버전을 반복해서 적지 않았습니다. 관련 라이브러리 조합을 일관되게 관리하기 위한 선택입니다. 다만 Boot 3.5.16은 7단계 착수 전 갱신한 현재 기준이며, 1단계 최초 버전이라고 소개하지 않습니다.

꼬리 질문: 라이브러리 하나만 별도 버전으로 올리면 안 되나요?

> 필요하면 가능하지만 기존 조합에서 벗어나는 이유와 호환성 검증이 필요합니다. 이 저장소에서는 먼저 Boot 관리 버전을 따르고, 변경 시 컴파일뿐 아니라 영향을 받는 메시지 계약과 DB 통합 경계도 확인하는 방식이 적절합니다.

### 질문 4. `local`, `test`, `prod` 프로필을 왜 나눴나요?

모범 답변:

> 같은 코드에서 접속 정보와 실행 조건을 구분하기 위해 나눴습니다. 공통 설정은 `application.yml`, 로컬 접속 정보는 `application-local.yml`, 운영 필수 변수는 `application-prod.yml`에 둡니다. 기본 프로필은 local이고, 테스트는 `@ActiveProfiles("test")`로 명시합니다. 현재 통합 테스트의 DB 주소는 로컬 기본값 대신 Testcontainers의 `@ServiceConnection`으로 연결합니다.

꼬리 질문: test 프로필의 `server.port=0`은 무엇을 의미하나요?

> 웹 서버를 띄우는 경우 고정 포트 충돌을 피하려는 설정입니다. 현재 `contextLoads()`는 `webEnvironment=NONE`이므로 서버 자체를 띄우지 않으며, 이 테스트를 HTTP 응답 검증이라고 설명하지 않습니다.

### 질문 5. 운영 접속 정보에 로컬과 같은 기본값을 두지 않은 이유는 무엇인가요?

모범 답변:

> 운영환경이 실수로 로컬 DB나 예제 비밀번호를 사용하지 않도록 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`를 명시적으로 받게 했습니다. `.env`는 Git에서 제외하고 예제 파일에는 로컬 개발값만 둡니다. 현재 프로필 테스트는 값을 넣었을 때 설정이 연결되는지 확인하며, 실제 운영 DB 연결이나 비밀값 관리 체계 전체를 검증하는 테스트는 아닙니다.

꼬리 질문: 필수 변수를 받으면 보안이 완성된 것인가요?

> 아닙니다. 인증·인가, 비밀값 주입과 교체, 외부 노출 정책은 별도 문제입니다. 현재 공개 배포의 보안 범위는 향후 단계에서 결정할 항목으로 남아 있습니다.

### 질문 6. Actuator health가 `UP`이면 이체를 처리할 준비가 된 것인가요?

모범 답변:

> 현재 설정에는 health endpoint와 liveness/readiness probe를 활성화하고 HTTP 노출을 health와 info로 제한했습니다. 하지만 health의 `UP`은 설정된 상태 검사 결과이지 업무 흐름 전체의 성공 보장이 아닙니다. 실제로 현재 Consumer는 기본 비활성화이며, 명시적으로 켠 Consumer가 오류로 정지해도 그 상태를 readiness에 반영하는 기능은 아직 없습니다.

꼬리 질문: readiness에는 무엇을 더 반영해야 하나요?

> 먼저 이 서비스가 새 요청을 받아도 되는 조건을 정의해야 합니다. Consumer 정지와 적체를 어떻게 반영할지, 의존 서비스 장애에서 API를 계속 받을지 등을 오류 처리·관측성 단계에서 결정하고 검증해야 합니다. liveness와 동일한 검사로 묶었다고 설명하지 않습니다.

### 질문 7. 비어 있는 `contextLoads()` 테스트가 무엇을 검증하나요?

모범 답변:

> 테스트 메서드가 비어 있어도 `@SpringBootTest`가 애플리케이션 Context를 초기화하는 과정에서 Bean 구성이나 초기화 실패를 발견할 수 있습니다. 현재는 PostgreSQL Testcontainer를 가져오므로 데이터소스, Flyway와 JPA 초기화까지 포함합니다. 다만 요청 validation, HTTP 응답이나 이체의 원자성은 별도 테스트가 담당하며 Context 기동 성공만으로 증명되지 않습니다.

꼬리 질문: 왜 설정 테스트는 `ApplicationContextRunner`로 나눴나요?

> 프로필별 값 연결은 전체 DB·Kafka를 띄우지 않아도 확인할 수 있기 때문입니다. 해당 테스트는 `withPropertyValues`로 주입한 값의 해석을 검증합니다. 실제 `.env` 파일의 따옴표나 주석 해석은 검증하지 않으며, 그 공백은 후속 리뷰에 남아 있습니다.

### 질문 8. 로컬 빌드와 CI는 어떤 역할을 나눠 맡나요?

모범 답변:

> 로컬에서는 수정 범위의 빠른 테스트로 피드백을 받고, 대단계 완료 때 실제 PostgreSQL·Kafka 통합 테스트와 전체 빌드를 실행합니다. 이후 안정화에서 추가한 CI는 main 대상 push·pull request에서 Ubuntu, Temurin 21과 Wrapper로 `clean build --no-daemon`을 실행합니다. 이는 공통 자동 검증 경로이며 현재 이미지 배포나 CD까지 구현된 것은 아닙니다.

꼬리 질문: CI 파일이 있으면 최신 커밋도 통과했다고 말할 수 있나요?

> 실행 결과를 확인해야 합니다. 워크플로 정의와 실제 성공 기록은 다릅니다. 이 문서 작성에서는 CI나 테스트를 실행하지 않았으며, 과거 실행 결과만 진행 문서에 남아 있습니다.

## 3. 검토할 대안과 선택 비용

| 선택 | 대안 | 현재 선택 이유와 비용 |
| --- | --- | --- |
| Java 21 toolchain·Gradle Wrapper | 개발자 PC의 기본 JDK·Gradle 사용 | 빌드 기준을 저장소에 남긴다. 새 PC의 JDK·네트워크 준비는 여전히 필요하다. |
| Boot 의존성 관리 | 각 라이브러리 버전 직접 고정 | 관련 버전 조합의 관리를 줄인다. 예외적인 개별 업그레이드는 이유와 호환성 검증이 필요하다. |
| 프로필별 설정 | 한 설정 파일을 실행할 때마다 수정 | 환경 차이를 명시적으로 분리한다. 공통값·환경값·주입 우선순위의 일관성 관리가 필요하다. |
| 설정 테스트와 Context 통합 테스트 분리 | 모든 검증에 전체 Context 사용 | 빠른 값 검증과 실제 초기화 검증을 구분한다. 각각의 보장 범위를 함께 설명해야 한다. |

이는 현재 선택을 설명하기 위한 비교이며, 모든 대안을 구현해 성능 비교했다는 뜻이 아니다.

## 4. 검증 기록과 재현 방법

[PROGRESS.md](PROGRESS.md)에는 Java major version `65`, JDK 21에서 health/liveness/readiness `UP`, 이후 프로필 테스트와 전체 빌드의 과거 성공 기록이 있다. 최신 전체 코드 검증 기록은 2026-09-09의 24개 클래스·126개 테스트 통과이며, **1단계만의 테스트 수나 이번 문서 작업의 결과가 아니다.**

다른 PC에서 확인할 때의 예시이며, 이번 작성에서는 실행하지 않았다.

```powershell
java -version
.\gradlew.bat --version
.\gradlew.bat test --tests com.example.realtime.config.ApplicationProfileConfigurationTest
```

Context 통합 테스트까지 확인하려면 Docker Engine이 준비되어 있어야 한다. 로컬 Compose 기동은 필요하지 않다.

```powershell
docker version
.\gradlew.bat test --tests com.example.realtime.RealtimeTransferApplicationTest
```

현재 테스트 설정은 Docker API `1.44`를 사용하므로 지원 여부도 확인한다. 단계 종료 전체 검증과 로컬 애플리케이션 실행 절차는 [README](../README.md)를 따른다.

## 5. 현재 한계와 다음 개선

- 빌드 도구 고정이 JDK·Docker 설치나 모든 PC의 실행 성공을 보장하지 않는다.
- health와 readiness가 Consumer 처리 가능 상태를 모두 표현하지 않는다.
- 프로필 테스트는 실제 `.env` 파일 파싱이나 운영 접속 성공을 검증하지 않는다. `.env` 문제는 [2단계 복습](STAGE_2_REVIEW.md)과 [후속 리뷰](PROGRESS.md)에 연결한다.
- 현재 CI는 빌드·테스트 경로다. 이미지 생성·배포·운영 비밀값 관리는 이후 단계 범위다.

## 6. 1~2분 설명 예시

> 1단계에서는 이체 기능을 구현하기 전에 다른 PC에서도 같은 기준으로 시작할 수 있는 Spring Boot 프로젝트 기반을 구성했습니다. 현재 코드는 Java 21 toolchain과 Gradle 8.10.2 Wrapper를 사용하고, Boot 의존성 관리로 라이브러리 조합을 맞춥니다. 이후 안정화 과정에서는 Wrapper checksum과 CI도 추가했습니다. 이런 구성이 JDK나 Docker를 자동으로 준비해 주는 것은 아니므로 실행 전 확인 절차도 README에 남겼습니다.
>
> 실행 설정은 local, test, prod로 구분했습니다. local은 개발용 기본값을 사용하고 prod는 DB와 Kafka 접속 정보를 명시적으로 받습니다. 테스트는 프로필 값의 연결을 확인하는 빠른 설정 테스트와 실제 PostgreSQL을 사용하는 Context 초기화 테스트로 나눴습니다. Context가 올라온다는 사실을 이체 정합성 검증과 혼동하지 않으려고 업무 테스트는 뒤 단계에 따로 두었습니다.
>
> Actuator health와 probe도 구성했지만 현재 Consumer는 기본 비활성화이고 Consumer 정지를 readiness에 반영하지 않습니다. 따라서 health가 UP이라는 사실만으로 이체 처리 준비가 끝났다고 말하지 않습니다. 이 단계의 성과는 실행·설정·기본 검증의 기준을 만든 것이며, 운영 준비와 업무 정합성은 각 후속 단계에서 증거를 추가하는 방식으로 진행했습니다.
