# Spring MVC 보안 영향 검토

2026-10-19 후속: 사용자가 공개 지원 계열 이관을 선택해 Boot 4.0.8 / Framework 7.0.9 로컬 코드·컴파일/빠른 단위 검증을 완료했다. 기존 선별 MVC 테스트도 Boot 4 모듈로 이관하고 Jackson 공존 1개를 보완해 7개를 통과했다. 아래 본문은 **이관 전 Boot 3.5.16/Framework 6.2.19 평가 기록**이다. [새 이관의 실제 결과·한계](BOOT_4_MIGRATION.md)를 따르며 새 이미지 scan·운영 배포 인수나 예외/VEX 승인은 아니다.

검토일: 2026-10-15. **정적 검토·선별 MVC 구성 단위 테스트 6개 통과 / 배포 전체 비영향 확정·검사 예외 미승인 / 배포 보안 gate 보류**.

## 범위와 결론

현재 작업 트리의 Java/설정/의존성과 Boot 3.5.16 공식 자동 구성 소스를 읽어 두 공지의 조건을 대조했다. HEAD는 `e0fe5bd0d7db4e42c7828896ba3c0439374c81ed`이며 미커밋 LZ4/배포·문서 변경을 포함한 작업 트리다. 이 문서를 clean 배포 산출물에 대한 서명/VEX/최종 승인으로 취급하지 않는다.

업무 API는 JSON DTO를 반환하며 두 취약 기능의 명시적 사용은 없다. 따라서 **조사한 업무 경로에서는 발현 조건이 충족되지 않는 것으로 판단한다.** 하지만 전체 애플리케이션의 실제 Bean/handler 등록·외부 배포 설정까지 검증한 것은 아니다. 취약 버전 패키지가 있는 사실과 현재 앱에서 악용 가능한 경로가 있는지는 별개이며, 현재 scanner 실패는 유지한다.

직전 원본 `app.json`의 `spring-webmvc 6.2.19` 매칭은 아래 두 GHSA/CVE다. 보고서 SHA-256과 생성 조건은 [검사 기록](STAGE_14_IMAGE_SCAN.md)에 있다. LZ4 수정 후 새 앱 이미지를 검사한 결과는 아니다.

## 후속 MVC 구성 단위 검증

사용자 승인 후 [MvcSecuritySurfaceTest](../src/test/java/com/example/realtime/security/MvcSecuritySurfaceTest.java)를 추가했다. WebApplicationContextRunner의 MockServletContext에 실제 Boot MVC/오류/JSON/Validation/Security 자동 설정과 업무 Controller 3개·공통 예외/보안 설정을 선별 등록하고, 업무 서비스 3개만 mock으로 연결했다. 전체 애플리케이션 component scan이나 prod/local 프로필·실제 비밀 파일을 읽는 구성은 아니다. 실제 HTTP 서버·DB·Kafka·Redis·Docker는 사용하지 않았다.

| 테스트 | 실제 확인 |
| --- | --- |
| 실제 view/resolver 종류 | MVC/DispatcherServlet/BasicErrorController와 기본 View/Resolver가 존재함을 먼저 확인. 중첩 resolver/default view와 URL 기반 viewClass에도 XsltView/XsltViewResolver가 없음을 확인 |
| 업무 매핑/정적 리소스 | 업무 handler 4개 모두 REST + ResponseEntity DTO. 요청 메서드의 catch-all view 매핑 없음. 실제 `/**` 계열 매핑은 ResourceHttpRequestHandler임을 확인 |
| 정상 JSON 요청 | 4개 업무 endpoint가 각각 200/201/202/200, JSON·ModelAndView 없음·비동기 시작 없음 |
| HTML/SSE Accept | 4개 endpoint × 두 Accept가 406, view/async 응답 없음. 기본 SSE return-value handler의 존재 자체를 취약 기능 사용으로 오판하지 않음 |
| 직접 오류/미등록 경로 | REQUEST /error는 익명 401, 역할 토큰의 /error·미등록 경로는 403, 서비스 호출 없음 |
| 기본 HTML 오류 | MockMvc로 직접 구성한 ERROR dispatch에서 실제 BasicErrorController의 명시적 `error` view·HTML/404·비동기 없음 |

명령은 `.\scripts\Invoke-LocalGradle.ps1 test --tests 'com.example.realtime.security.MvcSecuritySurfaceTest' --console=plain`이다. D 캐시/임시 경로의 JDK 21/Gradle 8.10.2에서 **BUILD SUCCESSFUL/40초**, JUnit XML 기준 **6개/실패·오류·건너뜀 0, 테스트 본체 4.3초**였다. compileTestJava/test 2개 task 실제 실행이고 나머지 3개는 up-to-date였다. 기존 819개·LZ4 29개를 이번에 다시 실행하거나 합산한 것이 아니다.

이는 **선별한 실제 MVC 자동 구성 + 현재 Controller/보안 설정**의 실행 근거다. 실제 서블릿 컨테이너의 ERROR 재dispatch, 전체 앱의 모든 자동 구성/Actuator, 배포 외부 설정, 다른 이미지/향후 Controller 추가까지 검증하지 않았다. 새 Controller/뷰/설정이 생기면 fixture와 평가를 갱신해야 한다. 테스트 통과는 라이브러리 패치·Grype 매칭 제거·VEX 승인과 다르며 보안 정책/원시 gate 실패는 그대로다.

## 공식 조건과 코드 대조

| 항목 | 공식 발현 조건 요약 | 현재 업무 코드의 근거 / 한계 |
| --- | --- | --- |
| CVE-2026-47884 / GHSA-pc63-qcmh-9cmg | XsltView 사용 + view 렌더링을 하는 `/**` 매핑 + view 이름을 명시하지 않는 경로 | XsltView/XsltViewResolver·해당 view controller 매핑 미검출. 업무 응답은 ResponseEntity DTO다. 전체 런타임 Bean 부재 증명은 아직 아니다. |
| CVE-2026-47890 / GHSA-j9f9-w8pj-32f8 | MVC/WebFlux에서 SSE로 view fragment 전송 + 타 사용자에게 보내는 데이터를 공격자가 제어 | SSE/FragmentsRendering/text/event-stream 전송 경로 미검출. JSON 문자열 필드 자체가 이 조건을 뜻하지는 않는다. |

공식 출처: [XsltView 공지](https://spring.io/security/cve-2026-47884/), [SSE 공지](https://spring.io/security/cve-2026-47890/). 공급자 등급은 각각 Medium/Low이고 직전 Grype 보고서는 두 개 모두 Critical로 분류했다. 등급 차이만으로 예외나 gate 통과를 선언하지 않는다. 두 공지 모두 6.2.0~6.2.19를 영향 버전으로 명시한다.

직접 읽은 코드:

- [AccountController](../src/main/java/com/example/realtime/account/controller/AccountController.java): `@RestController`, 계좌 생성/조회 모두 `ResponseEntity<AccountResponse>`.
- [TransferController](../src/main/java/com/example/realtime/transfer/controller/TransferController.java): `@RestController`, 접수 결과 DTO 본문.
- [TransferResultController](../src/main/java/com/example/realtime/transfer/controller/TransferResultController.java): `@RestController`, 조회 DTO/오류 응답 본문.
- [GlobalExceptionHandler](../src/main/java/com/example/realtime/common/web/GlobalExceptionHandler.java): `@RestControllerAdvice`, routing 오류와 예외도 `ResponseEntity<ErrorResponse>`.
- [보안 설정](../src/main/java/com/example/realtime/security/DemoSecurityConfiguration.java): 정확한 API/Actuator allowlist와 나머지 denyAll. 단 ERROR dispatcher는 permitAll이며 이것을 모든 오류 경로 차단으로 설명하지 않는다. 인증은 취약 기능 비영향 판정의 대체 근거가 아니다.
- [build.gradle](../build.gradle)과 `src/main/resources`를 확인했다. 명시적 XSL/SSE/view 설정·템플릿 리소스는 찾지 못했고 Framework 계열은 바꾸지 않았다.

### REST API라는 사실만으로 View 전체가 없다고 판단하지 않음

Boot 3.5.16 공식 소스와 D 캐시의 동일 버전 sources JAR를 읽기 전용으로 확인했다.

- [BasicErrorController](https://github.com/spring-projects/spring-boot/blob/v3.5.16/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/web/servlet/error/BasicErrorController.java)는 HTML 오류를 명시적인 `error` view로 처리할 수 있다.
- [ErrorMvcAutoConfiguration](https://github.com/spring-projects/spring-boot/blob/v3.5.16/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/web/servlet/error/ErrorMvcAutoConfiguration.java)은 기본 StaticView/BeanNameViewResolver를 만들 수 있다.
- [WebMvcAutoConfiguration](https://github.com/spring-projects/spring-boot/blob/v3.5.16/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/web/servlet/WebMvcAutoConfiguration.java)은 ViewResolver·ViewNameTranslator·정적 리소스 매핑을 자동 구성할 수 있다. 정적 리소스의 `/**`는 공지가 말하는 암묵적 view 렌더링 매핑과 동일하지 않다.

이들은 XsltView나 SSE view fragment 그 자체가 아니지만, 단순 검색 미검출을 전체 런타임 비영향 확정으로 바꾸면 안 되는 이유다. 기존 [DemoSecurityMvcTest](../src/test/java/com/example/realtime/security/DemoSecurityMvcTest.java)는 MVC slice와 Actuator stub으로 접근 정책을 검증하며 실제 전체 자동 구성의 sink 부재를 증명하지 않는다. 이번 검토에서 이 테스트를 재실행하지 않았다.

## 수정 경로와 선택

두 공식 공지는 **6.2.20을 Enterprise Support Only, 7.0.9를 OSS 수정본**으로 안내한다. Maven Central 공식 메타데이터 확인에서도 6.2 최신 공개 버전은 6.2.19였으며 6.2.20은 없었다. scanner의 not-fixed를 수정 코드 자체가 없다는 뜻으로 해석하지 않는다.

| 경로 | 범위 / 아직 필요한 결정 |
| --- | --- |
| 현 Boot 3 유지 + 영향 평가 | 외부 DB/Docker 없는 MVC 자동 구성 단위 문맥에서 실제 view/handler 종류와 JSON·HTML 오류·SSE 요청 경계를 고정하는 것이 다음 최소 검증안이다. 증거가 충족되면 두 GHSA·특정 artifact/version에 한정한 예외를 별도 승인받을 수 있다. 검증 전 자동 예외·전역 ignore·무기한 승인은 하지 않는다. |
| 같은 6.2 계열 지원 패치 | Enterprise 배포물 접근/유료 지원 결정이 필요하다. 무료 Maven Central 패치로 가정하지 않는다. |
| Boot 4 관리 조합으로 이관 | 공개 수정본을 사용해 버전 기반 gate를 해결하는 경로다. 4.0.8은 Framework 7.0.9·Java 17+·Gradle 8.14+·Tomcat 11/Servlet 6.1 조합이므로 Java 21은 유지 가능하지만 현재 Gradle 8.10.2와 관련 계열의 변경 검토가 필요하다. |

Boot 4는 Jackson 3 기본화·스타터/테스트 패키지 및 Kafka/Flyway 등 연관 의존성의 이관 검토가 필요하다. [공식 요구사항](https://docs.spring.io/spring-boot/4.0/system-requirements.html), [관리 버전](https://docs.spring.io/spring-boot/4.0/appendix/dependency-versions/coordinates.html), [이관 가이드](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide), [의존성 관리 주의](https://docs.spring.io/spring-boot/gradle-plugin/managing-dependencies.html)를 따른다. Boot 3 위에 spring-webmvc 7 하나만 덮어쓰는 방식은 제안하지 않는다. 이는 검토 시점의 후보 경로이며 최종 버전 선택/호환성 승인 결과가 아니다.

현 Boot 3을 유지한 상태의 **선별 MVC 자동 구성 단위 검증과 영향 근거 보강**은 위 6개로 수행했다. 이것은 검사 예외 승인과 별개다. 다음은 현 코드/설정/버전에 한정한 두 건의 예외를 별도 승인할지, 예외 없이 공개 수정본을 위해 Boot 4 이관을 계획할지 선택하는 일이다. 어느 경로도 자동 적용하지 않았다.

## 실행하지 않은 것과 재검토 조건

최초 검토는 조회/문서만 수행했고 후속 사용자 승인으로 테스트 파일 1개·위 6개만 실행했다. 앱 운영 코드·의존성·보안 정책·VEX·CI·EC2는 변경하지 않았다. 컨테이너·실제 서비스·전체 build/scan·부하 테스트는 실행하지 않았으며 14단계 완료를 선언하지 않는다.

후속 MVC 설정·컨트롤러 반환형·view/template/SSE 의존성·외부 설정·보안 정책·Boot/Framework 변경 시 이 판단을 다시 확인한다. 향후 테스트나 제한적 예외도 임의의 외부 설정·미래 변경·모든 취약점의 비영향을 보장하지 않는다.
