# Boot 4 이관 기록

기록 갱신: 2026-10-20, 실제 검증: 10월 19~20일. **로컬 코드 이관·보안 패치 후 테스트(통합 포함) 833개, 코드 커밋의 원격 build/test·이미지 CI, 새 후보 5개 high gate와 전달 묶음·출처 연결을 통과했다. 새 후보의 EC2 인수는 별도이며 14단계 완료를 뜻하지 않는다.**

## 문제와 선택

이관 전 앱은 Boot 3.5.16 / Framework 6.2.19였다. Boot 3.5.16은 공식 마지막 OSS 릴리스이며, 검토한 MVC 두 공지의 6.2 수정본은 Enterprise 전용이다. 조사한 업무 경로에서 발현 조건을 발견하지 못했지만 라이브러리 수정이나 무기한 예외로 해석하지 않는다.

현 계열 유지·기한부 예외, 유료 지원 패치, 공개 지원 계열 이관을 비교한 뒤 사용자가 **Boot 4 이관을 선택**했다. 무료 보안 유지보수 경로를 확보하는 것이 목적이며 최신 버전 번호 자체를 성과로 주장하지 않는다.

## 변경 경계와 버전

| 항목 | 목표 / 이유 |
| --- | --- |
| Boot / Framework | 4.0.8 / 7.0.9. 확인한 최신 4.0 유지보수 버전이며 4.1까지 동시에 변경하지 않음 |
| Gradle / Java | 8.14.6 / 21. Wrapper checksum 검증, Java major는 유지 |
| Tomcat / Security / Netty | 11.0.27 / 7.0.7 / 4.2.17.Final. Boot 3용 override 제거 후 새 scan 근거로 Tomcat 같은 계열 패치만 보완 |
| Jackson | 앱 HTTP/Kafka/서비스는 3.1.8 BOM의 JsonMapper. Hibernate 7.2 JSONB 등 라이브러리 호환용 Jackson 2.21.7 runtime 유지 |
| Hibernate / Flyway / JDBC | 7.2.24.Final / 11.14.1 / 42.7.13. 업무 Entity와 V1~V6 DDL은 변경하지 않음 |
| Spring Kafka / client | 4.0.7 / 4.1.2. topic·그룹·ACK·실패 정책은 변경하지 않음 |
| LZ4 | 기존 검토 패치 at.yawk.lz4:lz4-java:1.11.4 유지 |
| Testcontainers / JUnit | 2.0.5 / 6.0.3. 새 module 좌표/API에 맞추고 검증 assertion은 유지 |

Hibernate 7.2 내장 JSON format mapper는 Jackson 2를 찾는다. 실제 runtime 의존성 그래프에서는 Flyway도 Jackson 2를 가져온다. 따라서 Jackson 2를 모두 제거하지 않고, JPA가 우연히 다른 라이브러리의 전이 의존성에 기대지 않도록 공식 mapper용 databind/jsr310 runtime을 명시하고 2.21.7로 정렬한다. Jackson 2 부재로 실제 DB 장애가 발생했다가 수정된 사례는 아니다. 정확한 upstream API를 확인하고 불필요한 자체 FormatMapper 구현을 피한 설계 판단이다. `spring-boot-jackson2` 자동 구성이나 Jackson 2 앱 Bean은 추가하지 않는다. 속성 `jackson-2-bom.version`은 Jackson 3 BOM과 구분한다.

새 업무 기능·DDL, 보안 예외/VEX·scan gate 완화, 실제 Slack 전송, EC2 기동/교체·원본 데이터 변경, 커밋/푸시는 포함하지 않는다.

## 보존과 실행 환경

이관 전 공개 소스·빌드/Wrapper·CI 설정 231개 파일/958,715 bytes를 `D:\Project\realtime-transfer-fds-evidence\boot4-migration-20261019-baseline`에 복사했다. 미커밋 LZ4/테스트 보완도 포함한 사본이며 clean commit이나 서명된 출처 증명은 아니다. 실제 `.env`·배포 비밀·AWS 자격 증명은 복사하지 않았다. 기존 변경을 reset/checkout하거나 삭제하지 않았다.

Windows는 `scripts/Invoke-LocalGradle.ps1`을 통해 D 캐시/임시 경로에서 실행한다. C 캐시나 Docker/WSL 디스크를 삭제하지 않는다. CI/Dockerfile는 표준 Wrapper로 같은 버전을 사용한다.

## 지켜야 할 계약과 검증

| 경계 | 기존 계약 | 확인 방법 |
| --- | --- | --- |
| HTTP | DTO·UTC 시각·금액 number·오류 코드·역할별 401/403 | MVC/보안 단위 테스트 |
| 입력 | 계좌 ID 소수·지수·문자열 강제 변환 거부 | 요청/명령 해석 테스트 |
| Kafka | JSON/원문 bytes·멱등 requestId·복구 후 ACK·미확인 오류 STOP | 해석/발행/Consumer 단위 테스트, 단계 종료 통합 |
| FDS/알림 | evidence·상태 전이·민감정보 비노출·기본 비활성화 | 서비스/설정 단위 테스트, 이후 실제 저장소 |
| DB | Flyway V1~V6/Entity validate·잔액·중복·잠금 | 단계 종료 PostgreSQL 통합 검증 |

### 실제 실행 결과

| 실행 | 결과 |
| --- | --- |
| `compileJava --console=plain` | BUILD SUCCESSFUL / 2분 58초, 운영 코드 컴파일 |
| 공식 Wrapper 생성 + `compileTestJava` | Gradle 작업은 SUCCESSFUL / 2분 4초, 4개 task 실행. 아래 배치 종료 오류를 별도 기록 |
| 지정 단위 1회차 | 21개 클래스 / 207개 / 실패·오류·건너뜀 0. BUILD SUCCESSFUL / 1분 16초, JUnit 본체 합계 14.135초 |
| 보완 단위 2회차 | 명령/Processor/MVC 3개 클래스 / 60개 / 실패·오류·건너뜀 0. BUILD SUCCESSFUL / 58초, JUnit 본체 합계 16.712초 |
| 최종 리뷰 재확인 | 헤더 검사의 관측 순서를 보완한 TransferCommandTest 22개 / 실패·오류·건너뜀 0. BUILD SUCCESSFUL / 36초, JUnit 본체 0.351초 |

주요 두 회차에서 검증한 고유 testcase는 **211개**다. 207+60을 합산하지 않는다. 1회차 이후 운영 코드는 바꾸지 않았고, 실제 Kafka serializer 큰 Long/금액 정밀도·타입 헤더 부재, 후행 JSON 원문 복구/no-settlement, decoder 설정 오류 STOP/no-DLT, 선별 MVC의 JsonMapper 3/HTTP converter 등록과 Jackson 2 앱 Bean 부재를 고정하는 **4개 테스트만 추가**했다. Hibernate 자체 JSON mapper의 대표 evidence/JavaTime 왕복 2개도 1회차에 포함됐다. 실제 PostgreSQL 저장/조회·broker ACK·배포 전체 converter 독점 사용을 검증한 것은 아니다.

최종 리뷰에서 serializer 테스트가 역직렬화 후 헤더를 검사하면 역직렬화기의 기본 헤더 제거 때문에 거짓 통과할 수 있음을 발견했다. 실제 직렬화 직후 검사하도록 순서를 고쳤으며 해당 명령 클래스만 재확인해 22개를 통과했다. 작은 테스트 자체도 실제 경계를 검증하는지 리뷰한 사례이고, 고유 테스트 수를 늘리는 변경은 아니다.

1회차의 21개 클래스는 ApplicationProfileConfiguration, DemoSecurityConfiguration, DemoSecurityMvc, MvcSecuritySurface, AccountController, TransferController, TransferResultController, CreateTransferRequest, TransferCommand, TransferRecordProcessor, TransferCommandProducer, TransferDltPublisher, TransferDltPublisherConfiguration, Lz4Compatibility, FraudAlertService, SlackWebhookClient, SlackNotificationConfiguration, OperationsHealthGroups, PendingBacklogInfoContributor, TransferConsumerHealthIndicator, HibernateJsonCompatibility의 각 `Test` 클래스다. 실제 DB/브로커/Redis·HTTP 서버·Slack 전송·Docker는 실행하지 않았다. Testcontainers 2 구성은 컴파일만 확인했다.

2회차의 재현 명령은 다음과 같다.

```powershell
.\scripts\Invoke-LocalGradle.ps1 test `
  --tests 'com.example.realtime.transfer.messaging.command.TransferCommandTest' `
  --tests 'com.example.realtime.transfer.messaging.consumer.TransferRecordProcessorTest' `
  --tests 'com.example.realtime.security.MvcSecuritySurfaceTest' --console=plain
```

최초 제한 실행은 Gradle 배포 서버 DNS 접근 차단으로 실패해 승인된 환경에서 동일 D 경로로 다시 실행했다. Wrapper를 생성하며 실행 중 BAT가 갱신된 회차는 Gradle SUCCESSFUL 뒤 배치 종료 code 255가 발생했다. 이를 전체 명령 성공으로 기록하지 않는다. 새 Wrapper로 독립 실행한 두 단위 회차는 모두 종료 code 0이며 소스/테스트 컴파일도 통과했다. 컴파일에는 Spring Kafka의 기존 역직렬화 예외 헤더 상수에 대한 제거 예정 경고가 남으며 assertion을 지우거나 테스트를 비활성화하지 않았다.

JUnit XML/HTML과 공개 소스·빌드 입력 사본은 D의 `realtime-transfer-fds-evidence/boot4-quick-20261019-first` 및 `boot4-quick-20261019-final`에 보존했다. 2회차 보고서 사본 16개 파일의 SHA-256 일치를 확인했다. 최종 리뷰 보완 XML/HTML·정정 소스는 `boot4-quick-20261019-review`에 별도 보존하고 test-results 4개 파일 checksum도 대조했다. 소스 사본과 단위 결과일 뿐 clean CI/서명 attestation이 아니다. Grype 정책 SHA-256은 `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`로 이관 전과 같고 ignore/VEX를 추가하지 않았다.

오프라인 `dependencies --configuration runtimeClasspath`도 SUCCESSFUL/18초로 확인했다. 실제 선택은 Framework 7.0.9·Tomcat 11.0.24·Security 7.0.7·Jackson 3.1.5/2.21.7·Kafka 4.1.2·LZ4 1.11.4·Hibernate 7.2.24.Final·Flyway 11.14.1·Netty 4.2.17.Final이다. 목표 버전 표만으로 실제 선택을 추정하지 않았다.

위 빠른 검증 시점에는 전체 Docker/Testcontainers·`clean build`를 실행하지 않았다. 이후 사용자가 전체 검증 진행을 요청해 아래 후속 회귀를 수행했다. 과거 Boot 3의 819개나 10월 15일의 결과를 새 계열 결과로 재사용하지 않으며 소단계마다 통합 테스트를 반복하지 않는 규칙도 유지한다.

### 사용자 승인 후 기본 전체 회귀

`.\scripts\Invoke-LocalGradle.ps1 clean build --rerun-tasks --no-build-cache --console=plain`은 **7분 45초 BUILD SUCCESSFUL, 9개 task 모두 실행**이다. JUnit XML은 **90개 클래스·833개 테스트, 실패/오류/건너뜀 0**, 본체 시간 합계 312.731초다. 기존 단위 211개를 합산하지 않는다. PostgreSQL/Flyway/Entity validate/JSONB·제약/잠금, 기존 broker의 이체/DLT/복구와 Redis/FDS를 포함한다. 별도 `stage12Load` opt-in 부하 회차를 재실행하거나 이전 2,400건 성능 수치를 새 계열 측정으로 표시하지 않는다.

기존 build 증거 315개/3,264,355,020 bytes는 D의 `boot4-stage-end-20261019-preclean-51b5369b` 사본과 전체 SHA를 대조했다. 새 전체 JUnit/HTML 및 이후 이미지 검사 증거는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`에 보관한다. test-results 93개 파일의 SHA 일치를 확인했다. 공개 Docker 입력 132개/339,050 bytes도 별도 사본과 SHA를 대조해 그 사본으로 앱 이미지를 빌드한다. 소스 archive SHA-256은 `4bd95db2a58caaa9302b79afe488c5f1c1f0b1b3b66f07d1b7ee23af0895f9a6`이다.

### 최초 새 이미지 검사와 같은 계열 패치

첫 앱 이미지와 새 LZ4 Kafka 후보를 빌드한 뒤 Grype 0.118.0 / DB `2026-10-18T06:27:17Z`로 다섯 이미지를 검사했다. 앱은 **Critical 3 / High 5로 exit 2**, Nginx·PostgreSQL·Redis·Kafka는 각각 **Critical 0 / High 0 / exit 0**이다. 다섯 DB/정책이 같고 검사 오류는 0이다. 최초 raw 보고서·이미지 archive·입력 소스를 그대로 보존한다.

앱의 매칭은 Tomcat core 11.0.24 3건과 Jackson core/databind 3.1.5 5건이다. 실행 가능한 공격을 확인한 것은 아니지만 무료 수정본이 있어 예외를 선택하지 않았다. Boot BOM을 그대로 쓰는 것만으로 최신 보안 공지를 항상 충족하지는 못하므로 **Tomcat 11.0.27 / Jackson BOM 3.1.8**의 같은 계열 패치를 명시했다. Tomcat의 최초 최소 수정 11.0.25 이후 후속 공지도 고려했으며 Jackson 모듈을 개별 강제하지 않고 BOM으로 정렬한다. Jackson 2 호환 bridge와 Java major는 그대로다. Boot BOM이 해당 수정을 포함하면 두 속성을 재검토한다.

### 보안 패치 후 최종 결과 확인

같은 `clean build --rerun-tasks --no-build-cache --console=plain` 명령을 보안 패치 후 다시 실행했다. 최종 JUnit XML은 **90개 클래스 / 833개 / 실패·오류·건너뜀 0**, 테스트 본체 시간 합계 **389.815초**다. 최종 XML 기록 시각은 UTC 10월 19일 02:53:25다. 원래 7분 45초 회차와 별도 결과이며 합산하지 않는다. 종료된 실행 세션의 콘솔/최종 명령 exit code는 다시 읽을 수 없어 최종 전체 build의 벽시계 시간이나 종료 code를 추정하지 않는다. 실제 XML/HTML·생성 JAR·이미지 빌드 로그를 근거로 기록한다.

최종 결과를 D 증거 루트의 `full-test-final-results` 93개 파일과 `full-test-final-report` 119개 파일에 복사하고 모든 SHA-256 일치를 확인했다. 테스트한 호스트 JAR 98,971,718 bytes의 SHA-256은 `19de024bffe8c0816e530fd25b10a50d7e6306e681751f280f58e2fa0fb4b7c3`이다. 실제 JAR에는 Tomcat embed 모듈 11.0.27·Jackson core/databind 3.1.8·호환용 2.21.7·LZ4 1.11.4가 들어 있다.

패치 후 공개 Docker 입력 **132개 / 339,279 bytes**도 현재 소스와 SHA가 같고 `app-patched-build-inputs.tar.gz` SHA-256은 `676d5a39c5f00406aeb6716243e486521f6c50f37d3d0dc2212906d7a6e8c79b`이다. 이 사본으로 새 고유 태그 `realtime-transfer-fds:boot4-patched-local-dirty-20261019-a94221d0`를 빌드했다. Docker 내부 `bootJar`는 SUCCESSFUL / 1분 23초, build 종료 code 0이며 별도 앱 재검사도 exit 0 / **Critical 0·High 0**이다. 인프라 네 보고서는 같은 실제 DB/정책 및 archive/report hash를 다시 대조해 종합했다. 두 번째 회차에 인프라를 재검사했다고 표현하지 않는다. `app-patch-final/combined-scan-summary.json`은 오류 0·차단 0·동일 DB true·exit 0이다.

컨테이너 JAR SHA-256은 `5000f2f32b409aece0481153648d14fdc24bf9a218bd075d8fb9ca93c6e1788c`로 호스트 JAR과 다르다. 같은 공개 소스를 Linux에서 재빌드한 연결일 뿐 byte-for-byte 동일 산출물이나 서명된 CI 증명은 아니다. UID 10001·읽기 전용·소스/비밀 파일 부재의 오프라인 확인은 통과했지만 실제 HTTP 기동 인수는 아니다. Medium 이하 경고·자체 zlib 식별 사각지대는 [검사 기록](STAGE_14_IMAGE_SCAN.md)에 남긴다.

위 회차 종료 당시에는 clean 소스/산출물 연결·EC2 인수가 남아 있었다. Testcontainers의 기존 broker 이미지를 대상으로 한 회귀를 새 Kafka 4.2.2 후보의 실제 기동/기존 데이터·offset 인수로 바꾸어 설명하지 않는다. DB/Redis/Kafka 원격 저장 형식·이전 volume 호환성·배포 완료는 별도 근거가 필요하다. 10월 20일에는 로컬 전체 테스트를 반복하지 않고 아래 전달 산출물의 출처·검사만 추가했다.

### Clean 커밋·원격 CI·새 전달 묶음 — 2026-10-20

이관 소스와 당시 기록을 `c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`로 커밋·푸시하고 원격 main의 일치를 확인했다. 해당 커밋 [CI 실행 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)의 `build` 및 `Build and scan image` 작업이 모두 success다. 로컬 10월 19일 최종 콘솔을 복원한 결과가 아니라 **정확한 코드 커밋의 별도 전체 build/test·이미지 CI 성공**이다. CI 테스트 개수나 이미지 bytes가 로컬과 같다고 추가 추정하지 않는다.

같은 커밋의 공개 입력 132개만 `git archive`로 추출해 새 `sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` 앱을 빌드했다. source archive SHA-256은 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`이며 독립 메모리 재생성 결과도 같다. 기존 테스트 입력과의 차이는 7개 파일의 CRLF→LF뿐이고 내용 변경은 없다. dirty 이미지 재태그가 아니다. Docker `bootJar`는 1분 10초 성공, revision/user/platform과 오프라인 기본 조건도 통과했다.

앱 자체는 새 검사에서 C/H 0/0이었지만 DB가 `2026-10-19T06:39:15Z`로 갱신돼 이전 인프라 보고서와 결합할 수 없었다. 혼합 DB guard의 exit 1을 보존하고 **인프라 4개만** 같은 새 DB로 검사했다. `fresh-five-summary.json`은 오류/차단 0·동일 DB true·exit 0이며 정책/ignore/VEX를 바꾸지 않았다. 앱과 로컬 전체 테스트는 다시 실행하지 않았다.

새 앱 config는 `105b388ac89db26e26e7d76dddd44ebb2b383a32e837bc445167bc757ad1028d`, Docker archive SHA-256은 `5a716887d6404471c8da137bcae6dc9443a1eb8a81df6d31a096252c5027de40`다. [전달 묶음](CANDIDATE_BUNDLE.md)은 다섯 이미지·보고서·공개 앱 입력과 비밀 없는 구성을 포함하며 실제 구성 6개를 deployment commit `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`와 대조한 receipt도 만들었다. 이 후속 커밋은 보고서 식별값과 receipt 설명문만 바꿔 앱 입력은 c382011 그대로다. metadata/문서 후속에는 `[skip ci]`를 사용해 같은 앱 전체 CI를 중복 실행하지 않았으며 기존 gate나 테스트를 비활성화한 것은 아니다. 원격 업로드·EC2 격리 인수·원본 교체는 아직 하지 않았다.

## 포트폴리오·면접 설명

- **왜 이관했는가?** 버전 유행이 아니라 무료 지원 종료와 실제 보안 매칭을 계기로 유지보수 대안을 비교했다.
- **왜 MVC JAR만 올리지 않았는가?** Framework/Servlet/Tomcat/Security의 호환성을 Boot BOM 계열로 관리하기 위해서다.
- **예외가 더 빠르지 않았는가?** 조건부 비영향 근거와 라이브러리 수정은 다르다. 장기 유지할 프로젝트에서는 이관 비용을 선택했다.
- **왜 Jackson 2가 남았는가?** Hibernate의 실제 지원 API와 Flyway의 runtime 의존성을 확인하고, 앱 JSON Bean/HTTP 구성과 라이브러리 호환 경계를 구분했다. 숫자를 일괄 바꾸지 않았다.
- **무엇을 보장하는가?** 실제 검증한 계약과 결과만 설명한다. 컴파일·단위 성공이 운영 데이터 호환성·모든 취약점 제거를 보장하지 않는다.

## 공식 근거

- [Boot 3.5.16 지원 종료](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/)
- [Boot 4 이관 가이드](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide), [요구사항](https://docs.spring.io/spring-boot/4.0/system-requirements.html)
- [Boot 4.0.8 BOM](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-dependencies/4.0.8/spring-boot-dependencies-4.0.8.pom)
- [Tomcat 11 보안 공지](https://tomcat.apache.org/security-11.html), [공식 Tomcat 버전 목록](https://repo.maven.apache.org/maven2/org/apache/tomcat/embed/tomcat-embed-core/maven-metadata.xml)
- [Jackson 3.1 릴리스 기록](https://github.com/FasterXML/jackson/wiki/Jackson-Release-3.1), [공식 3.1.8 BOM](https://repo.maven.apache.org/maven2/tools/jackson/jackson-bom/3.1.8/jackson-bom-3.1.8.pom)
- [Gradle checksum](https://services.gradle.org/distributions/gradle-8.14.6-bin.zip.sha256)
- [Hibernate 7.2.24 공식 소스](https://repo.maven.apache.org/maven2/org/hibernate/orm/hibernate-core/7.2.24.Final/hibernate-core-7.2.24.Final-sources.jar), [Boot JSON 지원](https://docs.spring.io/spring-boot/4.0/reference/features/json.html)
- [XsltView 공지](https://spring.io/security/cve-2026-47884/), [SSE 공지](https://spring.io/security/cve-2026-47890/)
- [이관 전 영향 평가](SPRING_MVC_SECURITY_ASSESSMENT.md), [14단계 상태](STAGE_14_STATUS.md)
