# 14단계 배포 이미지 보안 검사

## 최신 결과 — clean 소스 연결·같은 새 DB 검사·전달 후보, 2026-10-20

코드 커밋 **`c38201128b53e98454a3c52ab4f7f9fe0ffdb51b`을 원격에 푸시**하고 그 커밋의 `git archive`에서 앱 입력 132개를 추출해 새 앱을 빌드했다. 기존 local-dirty 이미지를 재태그한 것이 아니다. 공개 입력 archive SHA-256은 `6a564e5e1c4e4f0e9a54d88d13666011ded613c2c29066a1f642492994b74bc4`이며 앞서 테스트한 작업 트리와의 차이는 7개 파일의 CRLF뿐이고 내용 변경은 없다. [GitHub CI 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130)은 인증된 API로 build와 Build and scan image의 성공 완료를 확인했다. 로컬 전체 테스트를 다시 실행한 것으로 기록하지 않으며, 19일 최종 XML과 전체 명령 종료 증거의 차이는 아래 기록대로 유지한다.

새 clean 앱 검사 중 DB가 **v6.1.10/built `2026-10-19T06:39:15Z`**로 갱신됐다. 19일 인프라 보고서를 혼합하려던 검증은 DB 불일치를 감지해 **exit 1**로 중단했고 그 실패 receipt를 보존했다. 이후 **인프라 4개를 같은 archive/config·참조 그대로 새 DB로 실제 재검사**했다. 이는 아래 19일 앱 패치 후 인프라 보고서를 재사용한 회차와 구분된다. 최종 `fresh-five-summary.json`은 `sameDatabaseForAllFive=true`, `infrastructureRescanned=true`, errors=0/blocked=0/exitCode=0이다. DB providers SHA-256은 `1f637c64ba109c12245e7b61d00eb2c3c785c11e2ab4cf655776395f515a754c`다.

| 현재 전달 후보 | Critical | High | Medium | Low | Negligible | gate |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| clean 커밋 앱 | 0 | 0 | 79 | 25 | 3 | 통과 |
| Nginx OpenSSL 후보 | 0 | 0 | 3 | 0 | 0 | 통과 |
| PostgreSQL OpenSSL 후보 | 0 | 0 | 4 | 0 | 0 | 통과 |
| Redis zlib 후보 | 0 | 0 | 3 | 2 | 0 | 통과 |
| Kafka 4.2.2 / LZ4 후보 | 0 | 0 | 79 | 25 | 3 | 통과 |

모두 scan exit 0/ignored match 0/Unknown 0이다. pinned Grype 0.118.0·정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`·only-fixed=false·high gate·빈 ignore·VEX 없음은 유지했다. Medium 이하와 자체 패키지 식별 한계는 남는다.

| 현재 clean 앱 식별값 | 값 |
| --- | --- |
| 태그 | `realtime-transfer-fds:sha-c38201128b53e98454a3c52ab4f7f9fe0ffdb51b` |
| Linux amd64 manifest / native ID | `sha256:51f1b3042ced1613098273e3b80b5cc282e14442f229520cf13049ea80756351` |
| config / report imageID | `sha256:105b388ac89db26e26e7d76dddd44ebb2b383a32e837bc445167bc757ad1028d` |
| Desktop index | `sha256:69d33b6306bb9492df150412fce79e3547f4f6e79b8136ac5cc0ca24bbed3f02` |
| archive SHA-256 | `5a716887d6404471c8da137bcae6dc9443a1eb8a81df6d31a096252c5027de40` |

증거 루트는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`다. 새 앱 raw는 `clean-app-final-20261020-c382011/reports/app.json`, 새 인프라 raw는 `infra-final-20261020-c382011/reports/`에 있으며 최종 합계는 루트 `fresh-five-summary.json`이다.

| 20일 raw JSON | SHA-256 |
| --- | --- |
| app.json | `a87e1b765230802201ab47cce117daac5acaac669b7e46391ada764e0aebb15a` |
| nginx.json | `fc18bbaaf4ad2abe1a5b63ba5e59bf85f9f14ca31d0c2bcb1073010ff87d1a6d` |
| postgres.json | `5d4fe05b50f0dfbfb138fdfa7d0d9bbb747c9859aee259a4b1cf302751f6fb0d` |
| redis.json | `2c4742977fa7b01014b1175b1fe0617fa8f2900c995f5e807163a1e2b62cd019` |
| kafka.json | `4961cb7fba7d8b8c2da8ded626f98c00392b31f687e0b6bababb3eb8e2f48b61` |

로컬 manifest/override·검사 증거를 새 후보와 연결하고 `build/deployment/candidate-20261020-162845-482502ff/fds-candidate-deployment.tar.gz`를 생성했다(599,356,233 bytes / 571.6 MiB, SHA-256 `097e988826aa96217cd570e31a7b2e1ba47698e1bf0181ff44b4deac90197ec9`). 내부 checksum 22개/총 archive member 23개를 확인했다. 별도 source receipt는 배포 소스 커밋 `b9fe7dd31f0bacd05a8e41020cad326d0f1a418d`와 실제 tar 설정 6개 일치를 검증했다. receipt는 `build/stage14-evidence/source-link-aa41743c0e614b2c969422ead8eba732/source-receipt.json`, SHA-256 `0c009332d74eff6f8103334cee639b59f20436183d851730ec381d114dbd792f`다. 앱 빌드 소스 커밋 `c382011`과 배포 설정 커밋을 구분한다. 상태는 **`TRANSFER_CANDIDATE_ONLY_NOT_DEPLOYMENT_ACCEPTED`**이며 서명된 provenance나 원격 인수는 아니다. [묶음·출처 기록](CANDIDATE_BUNDLE.md)을 따른다. 추가 manifest/report hash·receipt 표현만 바꾼 metadata 커밋은 앱 소스를 바꾸지 않아 CI 경로 제외 대상이며 코드 CI 성공과 구분한다.

EC2는 사용자가 ON/SSM 연결 가능이라고 확인했지만 현재 컨테이너 `ps` 결과는 아직 대기다. 원본 서비스·데이터·기존 사본은 변경하지 않았으며 **새 후보 EC2 전달/격리 runtime·데이터/복귀 인수, 실제 교체 결정·운영 정책·14단계 종료는 남는다.**

## 직전 로컬 결과 — 실제 실행 2026-10-19

**Boot 4.0.8 / Framework 7.0.9 이관 후 발견한 앱의 새 매칭까지 같은 계열 패치로 보완했고, 최종 후보 5개의 high gate는 모두 통과했다.** 앱의 Tomcat은 11.0.27, Jackson 3 BOM은 3.1.8이다. Hibernate JSONB/Flyway 호환용 Jackson 2.21.7과 LZ4 1.11.4는 유지한다. [선택 이유·전체 회귀·JSON 호환 경계](BOOT_4_MIGRATION.md)를 따른다. gate 통과는 모든 취약점 제거·실제 EC2 인수·14단계 완료를 뜻하지 않는다.

최초 Boot 4 앱(Tomcat 11.0.24 / Jackson 3.1.5)은 **Critical 3 / High 5 / exit 2**였다. 최초 archive·raw 보고서·입력 소스는 그대로 보존하고, 패치한 앱만 별도 태그로 재빌드·재검사했다. Boot BOM 채택만으로 최신 보안 수정이 모두 포함된다고 가정하지 않고, 무료 공개 수정본이 있는 같은 계열을 선택했으며 JAR 삭제·예외로 통과시키지 않았다.

| 최종 후보 | Critical | High | Medium | Low | Negligible | Unknown | exit/gate |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| Boot 4 패치 앱 | 0 | 0 | 79 | 25 | 3 | 0 | 0/통과 |
| Nginx OpenSSL 3.5.9-r0 후보 | 0 | 0 | 3 | 0 | 0 | 0 | 0/통과 |
| PostgreSQL OpenSSL 3.5.9-r0 후보 | 0 | 0 | 4 | 0 | 0 | 0 | 0/통과 |
| Redis zlib 후보 | 0 | 0 | 3 | 2 | 0 | 0 | 0/통과 |
| Kafka 4.2.2 / LZ4 1.11.4 후보 | 0 | 0 | 79 | 25 | 3 | 0 | 0/통과 |

동일 pinned **Grype 0.118.0**(`anchore/grype@sha256:461c87fefcd20d133f4d99db4623608637eecb439045f9fc8d6eebbb4149e766`), DB v6.1.10/built `2026-10-18T06:27:17Z`/valid=true, 정책 SHA-256 `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`다. high gate·only-fixed=false·빈 ignore·VEX/exclude 없음은 변경하지 않았고 raw 보고서의 ignored match는 모두 0이다. 도구 자체 exact-indirect-match 기본 규칙은 프로젝트 예외와 구분한다. 수치는 이미지/패키지별 중복 매칭이며 실제 악용 가능성이나 고유 CVE 개수가 아니다. Medium 이하 경고와 자체 `fds-zlib` 패키지 식별 사각지대는 남는다.

인프라 4개의 보고서는 **10월 19일 첫 다섯 이미지 검사에서 이미 같은 실제 DB로 생성한 것**이다. 앱 패치 후에는 해당 archive/report SHA-256·config ID와 DB 출처/providers checksum 일치를 확인해 재사용했으며, 인프라를 두 번째로 검사한 것으로 기록하지 않는다. `combined-scan-summary.json`의 `infrastructureRescanned=false`, `sameDatabaseForAllFive=true`, errors=0/blocked=0/exitCode=0과 raw JSON을 함께 대조한다.

### 산출물 식별과 증거 보존

증거 루트는 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`다. 최종 합계는 `app-patch-final/combined-scan-summary.json`, 앱 raw 보고서는 `app-patch-final/reports/app.json`, 재사용한 인프라 raw는 `reports/{nginx,postgres,redis,kafka}.json`이다. 최종 앱 archive는 `app-patch-final/images/app.tar`, 첫 실패 앱과 인프라 archive는 루트 `images/`에 보존한다. 이 로컬 증거는 Git으로 자동 전달되지 않는다.

| 최종 앱 식별값 | 값 |
| --- | --- |
| 별도 태그 | `realtime-transfer-fds:boot4-patched-local-dirty-20261019-a94221d0` |
| Linux amd64 manifest / native ID | `sha256:4f1ecc8fa2c60c5d0c5ce59d0c64461f8c7d3d24cdec9309fc6e2a8438a1900b` |
| config ID / report imageID | `sha256:d933ac8d1d2b0b48072344dbfe5f6405a51cc598decb4b89225b5ca32c523080` |
| Desktop index | `sha256:8cd68ed5459fe287ece57895da96890fa47a542a00fc2c7b3064cc93e5afa5f9` |
| archive SHA-256 | `e896f44b68205b8d3854d197d333b2737e77d8f3d1e8528f55b5d3e61e3c9c51` |

| raw JSON | SHA-256 |
| --- | --- |
| patched app.json | `9472eb889189cfd2a86c870ce8f674624bc98411e5e8e827316b3bc565a3e0d3` |
| nginx.json | `ddeff2dc8da19b53021e32ee36fddcb90262f186b0a0e01cc1e0621a77a8159e` |
| postgres.json | `b036079e39430a366cd8f00c641e827410d5300dde905abad347b6353074506b` |
| redis.json | `6d1d04d8725cb630be3035a3a53bb5d3742bfeb9c91a785ae455f67f3e7c0012` |
| kafka.json | `0c5082d04a0549436b3e100c3f4da7e434b5eaa17349237a3d0462523f562582` |

Kafka 별도 태그는 `candidate-20261019-lz4-a94221d0`다. strict build와 오프라인 smoke·30개 artifact inventory는 통과했다. 새 resolver metadata 8개(parent POM 6개·module 2개)를 checksum 검증 입력에 보완했으며 strict lock·검증 강도를 완화하지 않았다. broker 기동·기존 KRaft/offset·실제 앱 경로 인수는 아니다.

최종 패치 구성의 보존 JUnit XML은 **90개 클래스·833개 테스트, 실패/오류/건너뜀 0**이다. 최종 전체 명령의 종료 코드·완전한 로그·소요 시간은 보존 증거로 확인하지 못했으므로 최종 전체 `BUILD SUCCESSFUL` 또는 분 단위 시간을 주장하지 않는다. 앞선 패치 전 7분 45초 전체 build 성공은 그 회차의 역사적 결과다. 앱 Docker build/오프라인 확인과 보안 검사 성공은 별도 근거이며 이 제한을 대신하지 않는다.

남은 것은 clean source/commit과 이미지 출처 연결·새 전달 묶음, **이번 새 이미지**의 EC2 격리 runtime/기존 데이터·복귀 인수, 실제 교체 결정·보관/비용 정책·최종 복습이다. 기존 EC2 원본/후보/복귀 사본은 마지막 사용자 수동 확인에서 중지·보존됐으며 이번 로컬 검증에서 현재 AWS 상태를 조회하거나 원격 작업하지 않았다. 커밋/푸시는 사용자가 후속 진행에 동의했지만 아직 완료 증거를 기록하지 않는다.

## 이전 시점 기록

아래 날짜별 “새 scan 대기/이관 결정 대기”와 10월 5일·15일 수치는 당시 상태다. 현재 판정은 위 10월 19일 실행 결과가 우선한다.

## 최신 보완: LZ4/OpenSSL 수정, 새 scan 대기 — 2026-10-15

앱 dependency management/Kafka 4.2.2 후보 resolver·strict lock/checksum을 `at.yawk.lz4:lz4-java:1.11.4`로 갱신했다. [유지관리자 공지](https://github.com/yawkat/lz4-java/security/advisories/GHSA-mcr4-qmvw-px4g)의 수정 버전이며 실제 앱 runtime의 선택과 단일 artifact·JNI/Java 압축 호환/기존 Producer·메시지 단위 테스트 29개를 확인했다. 앱/Kafka 새 이미지와 broker strict build는 아직 미실행이다. [구성과 checksum](../deploy/images/kafka4.README.md)을 따른다.

[OpenSSL 공지](https://openssl-library.org/news/secadv/20260929.txt)와 [Alpine 3.24 공식 저장소](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/)의 3.5.9-r0를 확인했다. 기존 Nginx/PostgreSQL zlib 후보에 정확한 libcrypto3/libssl3 두 패키지만 갱신한 새 이미지를 빌드했다. fds-zlib 보존·정확 revision·실행 파일 버전/라이브러리 로딩의 짧은 오프라인 확인은 통과했다. [Dockerfile/명령/식별값](../deploy/images/README.md)에 기록했다. 새 archive/Grype 보고서는 아직 없어 **취약점 제거·gate 통과를 선언하지 않는다.**

기존 archive/보고서·배포 manifest·EC2·보안 정책은 보존한다. Spring MVC 두 매칭은 별도 결정이며 major 업그레이드·유료 지원·ignore/VEX를 적용하지 않았다. 아래 819개/scan 수치는 이번 수정 전 결과다. 14단계 완료/원본 교체는 계속 보류한다.

후속 [Spring MVC 영향 검토](SPRING_MVC_SECURITY_ASSESSMENT.md)에 이어 사용자 승인으로 선별 MVC 자동 구성 단위 테스트 6개를 추가·실행해 통과했다. 실제 Controller/보안·기본 error view/중첩 resolver/정적 리소스와 JSON·HTML/SSE 요청 경계를 확인했지만 배포 전체 비영향/VEX 승인은 아니다. 예외 적용 또는 Boot 4 이관은 별도 선택 대기다. 운영 코드·버전·보안 정책과 기존 원시 gate는 그대로이며 새 scan은 하지 않았다.

## 직전 재검사: 종료 회귀 통과, 후보 4개 high gate 실패 — 2026-10-15

동일 후보 archive 5개를 원래 SHA-256과 대조하고 고정 Grype 0.118.0 Linux/amd64에서 새 DB로 검사했다. DB는 v6.1.10/built `2026-10-14T06:30:34Z`/valid=true다. 기존 정책 SHA `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`, only-fixed=false/ignore-wontfix 빈 값/high gate/VEX·exclude 없음과 실제 report config/image ID를 대조했다. 정책 파일은 빈 ignore이며 도구 자체 exact-indirect-match 기본 규칙과 구분한다. 검사 오류 0, gate 실패 4개로 배치 exit 2다.

| 실제 후보 | Critical | High | Medium | Low | Negligible | exit/gate |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| clean SHA 앱 | 2 | 1 | 80 | 26 | 3 | 2/실패 |
| Nginx zlib 후보 | 0 | 8 | 13 | 8 | 0 | 2/실패 |
| PostgreSQL zlib 후보 | 0 | 8 | 14 | 8 | 0 | 2/실패 |
| Redis zlib 후보 | 0 | 0 | 3 | 2 | 0 | 0/통과 |
| Kafka 4.2.2 후보 | 0 | 1 | 76 | 26 | 3 | 2/실패 |

Unknown은 모두 0이다. 이는 이미지/패키지별 매칭 수이며 중복을 포함한다. 기능 회귀 87개 클래스·819개/실패·오류·건너뜀 0과 후보 실제 처리/별도 복원 인수는 통과했지만, 이 보안 gate를 대신하지 않는다. 아래 10월 5일 0/0은 당시 DB의 역사적 결과로만 유지한다. 같은 이미지에서 새 DB로 매칭이 달라진 세부 내부 원인/공개 시점까지 모두 증명한 것은 아니다.

### 차단 매칭과 공식 출처의 구분

- 앱 `spring-webmvc 6.2.19`: GHSA-pc63-qcmh-9cmg/CVE-2026-47884 및 GHSA-j9f9-w8pj-32f8/CVE-2026-47890, Grype Critical 2개다. [공식 XsltView 공지](https://spring.io/security/cve-2026-47884/)는 특정 view-rendering 매핑 조건, [공식 SSE 공지](https://spring.io/security/cve-2026-47890/)는 SSE view fragment/공격자 데이터 제어 조건을 제시한다. 공급자 등급은 각각 Medium/Low로 scanner 분류와 다르다. 두 공지의 6.2.20은 Enterprise 전용, 공개 수정 계열은 7.0.9다. scanner의 not-fixed를 세상에 수정본이 없다는 뜻으로 해석하지 않는다. 정적 검색에서 프로젝트의 명시적 XsltView/SSE fragment 사용은 찾지 못했지만, 이것만으로 런타임 전수 비영향이나 gate 예외를 선언하지 않는다.
- 앱 `at.yawk.lz4:lz4-java 1.10.1`, Kafka `1.11.2`: GHSA-mcr4-qmvw-px4g/CVE-2026-106451, 각각 Grype High다. [공식 유지관리자 공지](https://github.com/yawkat/lz4-java/security/advisories/GHSA-mcr4-qmvw-px4g)는 공유 임시 디렉터리의 로컬 파일 교체 조건과 수정본 1.11.4를 설명하며 공급자 등급은 Low다. 버전/조건/배포의 tmp 격리를 함께 검토하되 현재 gate는 실패로 유지한다.
- Nginx/PostgreSQL `libcrypto3`, `libssl3 3.5.8-r0`: CVE-2026-54873/84782/84784/72897의 CPE 매칭이 각 이미지 8개다. report fix state unknown과 [OpenSSL 2026-09-29 공식 공지](https://openssl-library.org/news/secadv/20260929.txt)의 3.5.9 수정 경로를 구분한다. 실제 Alpine 패키지/ABI와 관련 DTLS·QUIC·context-switch 사용 조건은 후속 확인 대상이며 CPE 매칭만으로 서비스 악용을 입증하지 않는다. 반대로 등급/조건 차이를 근거로 무시 규칙을 자동 추가하지도 않는다.

보완 방향은 LZ4/OpenSSL 실제 수정 패키지 확인과 새 후보 준비, Spring 계열/지원/영향 판정의 별도 선택이다. 이 재검사에서 앱 코드·dependency/recipe·ignore/VEX·원본 EC2를 변경하지 않았고 14단계 완료나 공개 재배포를 승인하지 않는다. 자체 fds-zlib의 scanner 식별 사각지대도 여전히 존재하며 이 gate 판정만으로 전체 안전성을 주장하지 않는다.

### 원본 증거와 검사 실행 경계

처음 Windows bind cache에서 DB 다운로드가 지연돼 유효 보고서 없이 own scanner 배치를 중지했다. 임시 DB를 정식 `/6/vulnerability.db`로 복사하는 시도는 경로 부재로 실패했다. 불완전한 검사 전용 volume만 라벨/미사용 확인 뒤 제거·새로 만들고 Linux cache에서 DB를 다시 받아 검증했다. 원본 archive/이전 보고서/Windows 임시 파일은 보존했다. 이 준비 실패를 gate 통과나 DB 복원 성공으로 숨기지 않는다. [Docker 공식 WSL 권고](https://docs.docker.com/desktop/features/wsl/best-practices/)를 참고했으며 지연의 내부 원인을 단일 요인으로 정량 증명한 것은 아니다.

같은 도구/정책/2GiB·2CPU·UID10001·read-only root·cap-drop·pids128·tmpfs 제한을 유지했다. archive/정책은 read-only, 보고서와 검사 DB만 writable이며 Docker socket/AWS/실제 비밀은 mount하지 않았다. 완료 scanner는 모두 제거됐고 최종 실행 목록은 비었다. 유효 DB cache volume `fds-stage14-scan-db-20261015-69368113`은 후속 검사에 남겼다.

최종 JSON은 `build/stage14-evidence/final-scan-20261015-69368113/linux-cache-retry/reports/`에 있다. 오늘 테스트/정책/보고서 213개(8,807,183 bytes)는 `D:\Project\realtime-transfer-fds-evidence\stage14-results-20261015-e2ade5b3`에 SHA 검증해 보존했다. 아래 hash는 그 scan-reports 사본과 일치한다. 과거 source archive/보고서 464개는 `D:\Project\realtime-transfer-fds-evidence\stage14-preclean-20261015-69b16bd6` 아래 생성 시점의 build 하위 구조로 보존했고 Git으로 자동 전달되지 않는다.

| 최종 JSON | SHA-256 |
| --- | --- |
| app.json | `0864c3461e43d0b816be3d889139d1d33fbbc4a37313b8f12f9bce2f6b6fa60b` |
| nginx.json | `3b14396709a2aa7545e7f6405a1e500921b379049d7d5e4a276d177c3cc99856` |
| postgres.json | `c4d968ddb1bb26a50eb8aae9c5cc7b7f48a873df91874d53ddfb86650051d883` |
| redis.json | `fe73bff3326b9e9c619e7def9c60751f48da7996a60261f86fce19cda5d7e61c` |
| kafka.json | `6226c30d5da4e33fb829aeafa913c313adbca6d81d57a7c88c19d26081fd8125` |

## 최신 추가: clean 커밋 앱 이미지 — 2026-10-05

테스트/CI 완료 커밋 `5851f2bb8b93180757467459dbf5a69f33ac4238`의 앱 빌드 입력만 git archive로 추출해 새 이미지를 만들었다. Dockerfile의 bootJar는 exit 0/1분 2초이며 서비스 기동·테스트는 하지 않았다. Linux/amd64, UID10001:10001, revision 전체 SHA를 확인했다. 동일 소스의 새 산출물이며 과거 CI image bytes나 기존 local-dirty 앱을 재태그한 것이 아니다.

기존 pinned Grype 0.118.0/정책 파일의 빈 ignore/only-fixed=false/high gate를 그대로 사용하고 앱 archive만 일회성 제한 scanner로 검사했다. **exit 0, Critical 0·High 0·Medium 73·Low 16·Negligible 3·Unknown 0**, DB v6.1.10/built 2026-10-04T08:11:47Z/valid=true. 도구 자체 exact-indirect-match 기본 규칙이 결과 JSON에 들어가는 것과 프로젝트 ignore 예외는 구분한다. 새로운 예외/VEX는 추가하지 않았다.

config `sha256:1c2a0f205718f2f0698316411fd1da8137b34bb6de0080aa2170a06598c855bd`, manifest `sha256:fefc82864bd8fdcd51603ac92a1f5ab44bf5a99a6e9c0d1ed9d6c95822123775`, Desktop index `sha256:570c44ffee89ce90bc2e151de5e12ebd0d534c55b1c8012da7a5e6076aa1a3d3`를 구분한다. 원본 archive/report/source hash는 [새 묶음 안내](CANDIDATE_BUNDLE.md)에 기록했다.

이번에 인프라 후보 4개의 scan을 다시 실행하지 않았다. 새 앱/기존 인프라 archive와 원본 보고서를 전달 후보로 묶었지만 실제 EC2 load·서비스/기존 데이터·rollback·전체 회귀/원격 CI를 새로 인수한 것은 아니다. AWS·비밀·원본 volume·이전 증거는 보존했다.

## 최신 결과: Kafka 4.2.2 보완 후보 — 2026-10-05

[별도 후보/명령/범위](../deploy/images/kafka4.README.md), [Dockerfile](../deploy/images/kafka4.Dockerfile), [resolver](../deploy/images/kafka4-dependencies.gradle), [strict lock](../deploy/images/kafka4-dependencies.lockfile), [checksum metadata](../deploy/images/kafka4-verification-metadata.xml), [오프라인 smoke](../deploy/images/kafka4-smoke.java)를 추가했다. 기존 3.9.2 후보와 보고서는 보존한다. 실제 배포 Compose/EC2 Kafka 3.9.0은 변경하지 않았다.

- 공식 Kafka 4.2.2 Linux amd64 source digest `sha256:daa39dc85acd37b148fad74d6b22b60fa5f7fa05048a5c8aa3b654140c63dd58`를 고정하고 검토한 Temurin 21 Noble runtime을 사용했다. wrapper/configure/run과 broker artifacts/라이선스를 유지하고 JRE/CDS 파일·해당 옵션만 보완했다.
- Jetty core 8개/EE10 2개를 12.0.38, Jackson을 2.21.7(annotations 2.21)로 정렬했다. Jetty의 SLF4J2 요구로 API 2.0.17·Log4j2 2.25.5의 slf4j2 binding을 사용하며 원본 legacy binding은 후보 내에서 대체했다. 전이 의존성 포함 29개 resolved JAR의 좌표/hash/교체 원본을 기록했다. 최초 build의 NOP logger 실패를 무시하지 않고 API/binding을 함께 수정했다.
- strict lock/checksum 최종 build exit 0/KAFKA4_DEPENDENCY_SMOKE_OK. Jackson JSON/YAML·Blackbird, Jetty/EE10 객체 생성·폐기, JLine class load, 단일 Log4j2 제공자/legacy 부재, Snappy/Zstd/LZ4 압축 왕복과 기존 bash 구문/UID1000 Java 21.0.12.1·Kafka CLI 4.2.2 확인을 통과했다. broker/listener start·storage format은 실행하지 않았다. 첫 Maven Central HTTPS checksum은 독립 서명 검증이나 byte-for-byte 재현 보장이 아니다.
- 동일 pinned Grype 0.118.0/빈 ignore/only-fixed=false/high gate, DB v6.1.10/built 2026-10-04T08:11:47Z/valid=true로 검사 **exit 0, Critical 0 / High 0 / Medium 71 / Low 16 / Negligible 3**. source imageID와 최종 config가 일치했다. 3.9.2 보완 후보 0/2와 구분하며, 전체 취약점 없음·운영 보안 승인·기존 데이터 호환성 통과를 의미하지 않는다. 4.2.2 공식 원본 archive는 이번에 별도로 scan하지 않았다.
- image config: `sha256:1bc282833bc40254fca0e41c9a523f87ce3970ec43b814a28f946c795ef32313`; amd64 manifest: `sha256:87e7150f709886e033f10dc3bbeabdd390228145594c81dd17dd5d456c6c2451`; build index: `sha256:9a2a224c4ddefce52fac41fb073d3323be0edb231e06c687d83f3fcc209fe025`.
- archive `build/stage14-evidence/20261005-kafka4/source/kafka.tar`: SHA-256 `5383af9bbe6b7080fbe30a8c8aaaacb29e5db8e403b07ebf6afe509b27e29741`.
- JSON `build/stage14-evidence/20261005-kafka4/reports/kafka.json`: SHA-256 `d4e630bb41621c206e8c71d13b4046229edf633fa9c6b1ce494d8187107562f0`. Git 제외 원본 증거이며 전체 clean 전 별도 보존해야 한다.

검사 정책을 완화하거나 scanner 예외/VEX를 추가하지 않았다. EC2/배포 Compose/volume·비밀·백업/앱 client와 테스트 설정은 그대로다. 앱 통합·전체 build·커밋/푸시는 실행하지 않았다. 데이터/metadata를 연결하지 않은 후보 단계이며 보안 유지보수 인수·최종 이미지/커밋 연결·서비스/기존 KRaft 데이터 및 rollback 인수·14단계 종료 검증은 남는다.

## 이전 결과: Kafka 정렬된 Java 보완 후보 — 2026-10-05

[후보 구성/명령/한계](../deploy/images/kafka.README.md), [resolver](../deploy/images/kafka-dependencies.gradle), [lock](../deploy/images/kafka-dependencies.lockfile), [checksum metadata](../deploy/images/kafka-verification-metadata.xml), [짧은 smoke](../deploy/images/kafka-smoke.java)를 추가했다. Kafka broker 3.9.2와 공식 wrapper를 유지한다. Jackson 2.18.11, Netty 4.1.137.Final, JLine 3.30.15, ZooKeeper/Jute 3.8.6, plexus-utils 3.6.1과 전이 의존성을 정렬했다. ZooKeeper 요구에 따라 SLF4J API/binding을 2.0.17로 함께 바꾸고 중복 Logback 제공자를 제외했다. Jetty는 공개 9.4.58로 갱신했지만 보안 문제가 남는다.

- strict lock/checksum 재빌드 exit 0, 44개 resolved JAR의 좌표/hash/원본 교체 inventory를 이미지에 기록했다. checksum은 첫 Maven Central HTTPS 다운로드에서 생성했으며 독립 서명 검증은 아니다. 원본 LICENSE/NOTICE와 JAR 내부 라이선스를 보존하고 추출 가능한 텍스트도 복사했다. 재배포 라이선스 인수는 별도다.
- 오프라인 smoke의 Jackson/Scala, Netty buffer/JDK TLS, Jetty 객체 생성·폐기, JLine class load, ZooKeeper 버전, Plexus, 단일 reload4j 확인과 기존 bash 구문/일반 사용자 JRE 21.0.12.1·Kafka CLI 3.9.2 확인이 통과했다. artifact 이름 충돌과 전이 로그 제공자 충돌은 첫 빌드에서 발견해 수정했다. smoke에서 서버를 start하거나 storage를 format하지 않았다.
- 동일 Grype 0.118.0/pinned digest/빈 ignore/only-fixed=false/high gate, DB v6.1.10/built 2026-10-04T08:11:47Z/valid=true로 검사했다. **exit 2, Critical 0 / High 2 / Medium 74 / Low 16 / Negligible 3**. 직전 OS/JRE-only 1/20에서 개선했으나 gate 실패다.

| 남은 High 매칭 | artifact / 버전 | 보고서 수정 버전 |
| --- | --- | --- |
| GHSA-355h-qmc2-wpwf | jetty-http / 9.4.58.v20250814 | 9.4.60 |
| GHSA-2fvj-hgj9-j2gr | jetty-security / 9.4.58.v20250814 | 9.4.63 |

[Maven Central 공개 메타데이터](https://repo.maven.apache.org/maven2/org/eclipse/jetty/jetty-server/maven-metadata.xml)에서 9.4의 마지막 공개 버전은 9.4.58이며 [9.4 지원 종료](https://github.com/jetty/jetty.project/discussions/13984)와 [공식 보안 공지의 지원 가용성 안내](https://jetty.org/security.html)를 확인했다. 공개 artifact 부재를 수정 코드 자체의 부재로 해석하지 않는다. 공식 공지에는 scanner의 두 매칭 외 후속 보안 문제도 있으므로 이 둘만 전체 Jetty 위험이라고 주장하지 않는다. 다음은 지원되는 Kafka/의존성 계열 전환 또는 검증 가능한 backport/지원 artifact 방식 결정이다. major 전환·유료 도입은 별도 결정과 호환성 계획이 필요하다. JAR 삭제/ignore/VEX로 통과시키지 않았다.

- image config: `sha256:4ba5968eb769e6a43252699d85dec88a249589ce6f2a808ca2ff7e404701c9bd`; amd64 manifest: `sha256:4bfaa91f9d06e4cba7f32976f936a6010d5bac7b12b0502e3f99df208291909b`; build index: `sha256:a9ab08045ee34112b195d7c8cef80a446430711e8914f7fc1d973053fbe4f5f5`.
- archive `build/stage14-evidence/20261005-kafka-java/source/kafka.tar`: SHA-256 `9488ba6fb27df77f6cd13a4d3ac09da4f665034af92ca4c8860b4b7b6708104e`.
- 원본 JSON `build/stage14-evidence/20261005-kafka-java/reports/kafka.json`: SHA-256 `fc60aee18062fa80cde89aea31269291df4d4f0cab94cc19e11a88044ee92c0a`. source imageID와 최종 config를 대조했다. 원본 증거는 Git 제외이며 clean 전 별도 보존해야 한다.

실제 EC2·Compose·volume·비밀·백업은 변경하지 않았다. broker 기동·Testcontainers·앱 통합/전체 build·커밋/푸시도 실행하지 않았다. scanner/읽기 전용 파일 조회는 일회성 컨테이너이며 실행 종료했다. 서비스/기존 KRaft 데이터 호환성 인수와 전체 보안 승인·14단계 마무리는 남는다.

## 이전 결과: Kafka OS·JRE 부분 보완 — 2026-10-05

[후보 Dockerfile](../deploy/images/kafka.Dockerfile), [빌드 명령과 범위](../deploy/images/kafka.README.md)를 추가했다. 공식 Kafka 3.9.2 파일/라이브러리·LICENSE/NOTICE와 wrapper/configure/run을 유지하고 runtime을 검토한 Temurin 21 Noble로 바꿨다. JRE에 종속된 이전 CDS 파일 2개와 명시적 옵션만 제거했다. Java JAR나 KRaft metadata 설정은 변경하지 않았다.

- Docker build exit 0. 빌드 중 스크립트 `bash -n`, 일반 사용자 `java -version`(21.0.12.1)과 `kafka-topics.sh --version`(3.9.2)이 통과했다. broker 연결·storage format·서비스 호환성 인수는 아니다.
- 동일 Grype 0.118.0/pinned digest/빈 ignore/only-fixed=false/high gate, DB v6.1.10/built 2026-10-04T08:11:47Z/valid=true로 archive 검사 exit 2. **Critical 1 / High 20 / Medium 85 / Low 17 / Negligible 3**이다. 이전 공식 Kafka 3.9.2의 **Critical 15 / High 108**에서 줄었지만 gate는 계속 실패다.
- 남은 Critical/High 21매칭은 모두 java-archive다. 이번 보고서에서 OS/JRE 유형의 Critical/High는 0이었다. 이는 모든 OS/JRE 취약점이 없거나 broker를 공격할 수 없다는 증명이 아니다. 앱 dependency override는 이 broker JAR를 바꾸지 않는다. 다음은 정렬된 Java 의존성과 관련 바이너리/라이선스 보완이다.
- image config: `sha256:1d2c588e86ae9d32ca629a103444f0d7079bb7c1115edd517beec53ddcacc9a1`; amd64 manifest: `sha256:154468af43942e50a29e1382f9e15cd37256d85e90682e183a0fa7b8e9669073`; build index: `sha256:6bfc5fa4058b511303298194cf611ac99311008ab8910f8b06167e7abc7d4e43`.
- 원본 `build/stage14-evidence/20261005-kafka-os-jre/source/kafka.tar`: SHA-256 `4bf874614895ebe6c0c3d774aa0e22815d605fa241ed14c1d5978e2033e577a9`; `reports/kafka.json`: SHA-256 `a05b457768eaba437b66b4ed7d714e412433cc5333c0c9cb3a1dda17dd793b72`. Git 제외이며 clean 전 별도 보존해야 한다.

EC2/배포 Compose/사용자 volume·비밀·백업은 변경하지 않았다. broker 기동·Testcontainers·통합 테스트/전체 build·커밋/푸시도 하지 않았다. 아래는 이전 보완 이력이다.

## 최신 결과: zlib backport 후보 — 2026-10-05

[후보 Dockerfile/명령](../deploy/images/README.md), [패치 출처·자체 Linux 보완·회귀 검증](../deploy/images/zlib/README.md)을 추가했다. 세 후보 Docker build는 exit 0이며, 각 builder에서 upstream static/shared/64-bit `make check`, 원본 stale input exit 42/수정본 NONBLOCKING_REGRESSION_OK, 최종 libz의 fds-zlib 소유권 확인을 통과했다. 임시 개인 서명키는 builder에만 남기고 공개키만 최종 이미지에 복사했다. 서비스 기동/데이터 호환성 인수는 하지 않았다.

Grype 0.118.0의 기존 고정 이미지/빈 ignore/only-fixed=false/high gate를 유지했다. DB v6.1.10/built 2026-10-04T08:11:47Z/valid=true, 세 archive scan exit 0이다.

| 후보 | Critical | High | Medium | Low | image config SHA-256 |
| --- | ---: | ---: | ---: | ---: | --- |
| Nginx 1.30.5 + pcre2 + fds-zlib | 0 | 0 | 3 | 0 | `1c160156b90a3f9f17f119fd5cbd083d0898e100eb1b4b49a1b41e5480ff3728` |
| Redis 7.4.11 + OpenSSL + fds-zlib | 0 | 0 | 3 | 2 | `5f17b96cbe008acf4078323cd59add6301979b4ab3a0ea4f8cd8633e279d561a` |
| PostgreSQL 16.15 + fds-zlib | 0 | 0 | 3 | 0 | `e64d68e8da9278200ec9115d2ccc170bef81395a7f36e9976032d0ad4c161c8b` |

**판정 한계:** fds-zlib는 vendor zlib와 다른 이름이라 advisory/CPE 인식 공백이 있을 수 있다. High 0을 scanner가 backport의 정확성을 검증했다는 증거나 전체 안전성의 증명으로 취급하지 않는다. 공식 patch와 원본 실패/수정본 성공을 별도 근거로 유지한다. 업데이트 추적/수동 매핑/공식 패키지 복귀의 유지보수 정책과 서비스 호환성 인수는 남는다. ignore/VEX 예외를 추가하지 않았으며 Kafka의 기존 Critical/High가 미해결이므로 전체 배포 기준은 미달이다.

원본은 Git 제외 `build/stage14-evidence/20261005-zlib-backport/`에 보존했다. SHA-256:

| 파일 | SHA-256 |
| --- | --- |
| source/nginx.tar | `568ea4d4c528f897d05bbd0a7e34cbc63af7604c8ef5d24b7e2df523fdaae665` |
| reports/nginx.json | `204102584e4196fc667da303abcd8a43eda2b067621aa50cbb74c980fd9f7129` |
| source/redis.tar | `4cb9d41c25b22c1b6fe43b7452995e9df035546b59416d694286413591ca6e27` |
| reports/redis.json | `b45f9f738fd52930510553fccf832d7d1b6b1a2ad0b4202c7af547643c419cfa` |
| source/postgres.tar | `2680bf957a2d4f1b166908c2d5efcd025ab1ec3533cdb71d1118b918befeeccd` |
| reports/postgres.json | `6665dc6a2568b9064f41bfa94377fbd0bdb5cff1990365599e62e536bdc691a1` |

다음은 같은 Kafka major의 OS/JRE·정렬된 의존성 대응이다. EC2/Compose/사용자 데이터/백업은 변경하지 않았고 통합 테스트/전체 build·커밋/푸시는 실행하지 않았다. 아래는 과거 시점의 기록이다.

검사일: 2026-10-04. 14단계 전체 완료 기록이 아니라, 실제 배포 이미지의 새 취약점 검사 결과다. EC2 기동/처리·백업 인수는 [배포 안내](EC2_DEPLOYMENT.md), 현재 작업은 [진행 상태](PROGRESS.md)를 따른다.

## 결과

| 이미지 | Critical | High | Medium | Low | Negligible | Unknown | 실행 exit / gate |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 앱 local-dirty | 0 | 0 | 73 | 16 | 3 | 0 | 0 / 통과 |
| Nginx 1.30.5-alpine | 0 | 5 | 6 | 0 | 0 | 1 | 2 / 실패 |
| PostgreSQL 16.4-alpine | 6 | 65 | 42 | 13 | 0 | 0 | 2 / 실패 |
| Redis 7.4.2-alpine | 12 | 51 | 36 | 19 | 0 | 0 | 2 / 실패 |
| Kafka 3.9.0 | 10 | 109 | 121 | 28 | 0 | 0 | 2 / 실패 |

개수는 Grype `matches`의 심각도별 매칭 수다. 같은 CVE가 여러 패키지에서 중복 집계될 수 있으며 독립 취약점 수나 실제 공격 가능성 입증으로 해석하지 않는다. exit 2는 정상 검사 완료 후 정책 실패이며, 이전 Docker 오류 exit 125/빈 보고서와 구분한다. 앱에도 Medium 이하 매칭이 남아 있어 취약점이 전혀 없다고 표현하지 않는다.

검사 배치의 콘솔 `Packages=0`은 존재하지 않는 최상위 `artifacts` 필드를 참조한 잘못된 요약이다. 이 JSON은 최상위에 matches/source/distro/descriptor를 제공하므로 전체 검사 패키지 수를 0으로 기록하지 않는다. 위 수치는 실제 JSON의 matches와 DB valid를 별도로 읽어 검증했다.

## 도구·정책·검사 대상

- Grype 0.118.0, Linux/amd64 manifest `461c87fefcd20d133f4d99db4623608637eecb439045f9fc8d6eebbb4149e766`을 사용했다.
- 모든 보고서의 DB는 schema v6.1.10 / built `2026-10-04T08:11:47Z` / valid=true이며 다운로드 checksum은 `2bd87418b8877e75d07351ef8daa9636ef98d69e09e0f69a15ae9c191e895d39`다. DB 최신 갱신 확인을 유지했다.
- [.github/grype.yaml](../.github/grype.yaml)의 ignore 없음, only-fixed=false, DB auto-update/validate-age/require-update-check=true 및 `--fail-on high`를 사용했다. 정책 SHA-256은 `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`다. unfixed/Unknown 매칭을 임의 제외하지 않았다.
- UID 10001:10001 / read-only root / cap-drop ALL / no-new-privileges / 2GiB / 2CPU / pids 128 / `/tmp` tmpfs 1GiB·1777로 순차 검사했다. 앱 archive·정책은 읽기 전용, 보고서·전용 DB cache만 쓰기 가능하다. Docker socket·AWS·앱 비밀은 mount하지 않았다.
- 앱은 전달 묶음에서 추출한 `docker-archive:/source/app-image.tar`를 검사했다. archive SHA-256은 `1269d7bc3e1d2b1d443ca96260d681e1e1da3d5f165bdcd87d67fded57efb564`, 보고서 image config는 기존 앱과 같은 `0a37489beadaa777095b4da6c99763acce1f639935ef14a279ff7ef9b81cb97e`다. clean CI SHA 이미지가 아니다.
- 인프라는 [실행 이미지 식별 기록](EC2_DEPLOYMENT.md)의 repository@digest를 `registry:` source와 `--platform linux/amd64`로 검사했다. registry 입력 digest, 플랫폼별 child manifest, config ID, Docker archive가 생성한 manifest는 서로 다른 객체일 수 있으므로 같다고 가정하지 않는다. registry 게시/태그 변경/EC2 image 교체는 하지 않았다.

실제 scanner 인자는 `grype <source> --platform linux/amd64 --config /config/grype.yaml --fail-on high --output json --file /reports/<name>-after-move.json`이다. source의 `<name>`별 입력은 다음과 같다.

| name | source |
| --- | --- |
| app | `docker-archive:/source/app-image.tar` |
| nginx | `registry:nginx@sha256:0985e772fb9f729e6fa0980da05fca5d9c468e870eed43071545afa9d2e27d94` |
| postgres | `registry:postgres@sha256:5660c2cbfea50c7a9127d17dc4e48543eedd3d7a41a595a2dfa572471e37e64c` |
| redis | `registry:redis@sha256:02419de7eddf55aa5bcf49efb74e88fa8d931b4d77c07eff8a6b2144472b6952` |
| kafka | `registry:apache/kafka@sha256:fbc7d7c428e3755cf36518d4976596002477e4c052d1f80b5b9eafd06d0fff2f` |

## 보완 근거와 다음 작업

- PostgreSQL/Kafka 보고서의 기반 OS는 Alpine 3.20.3이고 scanner는 EOL로 인해 취약점 데이터가 불완전/오래됐을 수 있다고 경고했다. Alpine 공식 기록에서도 3.20의 일반 지원 종료는 2026-04-01이며 이후는 on request다. 지원되는 base와 서비스 호환성을 같이 확인해야 한다. [Alpine 지원 표](https://alpinelinux.org/releases/)
- Redis 7.4.2에서 서버 자체의 `CVE-2025-49844` Critical 매칭과 OpenSSL 패키지 등 OS 매칭이 함께 나왔다. Redis 공식 advisory는 Lua use-after-free와 7.4.6 등 수정 버전을 명시한다. 7.4.6은 이 항목의 수정 기준이지 모든 최신 매칭이 해결되는 추천 이미지 확정값이 아니다. 서비스·OS 패치가 모두 필요하다. [Redis 공식 advisory](https://github.com/redis/redis/security/advisories/GHSA-4789-qfc9-5f9q)
- Nginx는 libexpat/pcre2의 배포판 fixed 매칭과 tiff/zlib의 NVD 매칭이 있다. Kafka는 OS/OpenJDK 및 Netty/Jackson 등 이미지 내부 Java 의존성이 포함된다. 앱 의존성을 업데이트했다고 별도 Kafka 서버 이미지까지 패치되는 것은 아니다.
- 다음은 기존 major/데이터 형식 호환성을 우선한 후보 선택·immutable digest 재검사다. scanner 경고를 전체 오탐으로 간주하거나 ignore/only-fixed/gate를 완화하지 않는다. 데이터가 있는 PostgreSQL·Redis·KRaft volume에 새 이미지를 바로 붙이거나 rollback 가능성을 가정하지 않는다. 대체 이미지로 EC2 적용하는 작업과 최소 호환성 인수는 별도 승인·순서가 필요하다.
- EC2는 SSM 전용 접근을 유지한다. 이 결과는 안전한 인터넷 공개 승인이나 stage 14 종료를 뜻하지 않는다.

## 원본 보고서와 보존

원본은 Git 제외 경로 `build/stage14-evidence/20261004-f11b72d8/reports/`에 보존했다. 이전 빈 `app.json`과 실패 자료를 덮어쓰지 않았다. 아래 SHA-256은 이번 완료 보고서 기준이다. `clean`으로 삭제될 수 있으므로 다음 전체 빌드 전에 증거를 별도 보존해야 한다.

| 파일 | SHA-256 |
| --- | --- |
| app-after-move.json | 857c4c04676cfe24a62cb0de4de850a6018c2da9066e38f6914a2c2562e01964 |
| nginx-after-move.json | 3aeab24dd5853f40a30c9081546db344318a2dab80a66b73858708b7d22ff5bc |
| postgres-after-move.json | b78fa7f01b9d0646519f44e2348ff5218ebd6d58206f1d453c27795d802e76ad |
| redis-after-move.json | 077f29041982cb20d6f5d7cfa3c384cf4b61869a8f79adb5296acf1f2f6159ba |
| kafka-after-move.json | 0dd946d4d16d3405e765706a6ca13c4811f7892a5a7f84ab05935edf502a255c |

Docker 데이터를 D로 옮긴 뒤 전용 캐시의 DB update는 exit 0으로 완료했다. 이번 scanner 5개도 `--rm`으로 종료했고 후속 ps에 남아 있지 않다. 읽기 전용 진단과 scanner 범위이며 로컬 앱 통합 테스트/clean build, EC2 재기동·설정 변경, DB/Redis/Kafka 데이터 변경, prune, 커밋/푸시는 실행하지 않았다.

## 공식 패치 후보 비교 — 2026-10-05

사용자 다음 단계 요청에 따라 공식 이미지 카탈로그/Docker Hub의 실제 제공 태그를 조회했다. Nginx 1.30.5, PostgreSQL 16.15, Redis 7.4.11, Apache Kafka 3.9.2 계열을 선택했고 실제 Linux/amd64 child digest를 고정하여 검사했다. 서비스 major를 바꾸거나 데이터 volume에 후보를 연결하지 않았다. 조회 초기 제한 환경의 소켓 접근 거절 후 승인된 읽기 전용 실행으로 카탈로그를 확보했으며 registry/서비스 장애로 해석하지 않는다.

| 공식 후보 태그 | Critical | High | Medium | exit / gate |
| --- | ---: | ---: | ---: | --- |
| nginx:1.30.5 (Debian) | 18 | 115 | 92 | 2 / 실패 |
| postgres:16.15-bookworm | 28 | 105 | 144 | 2 / 실패 |
| redis:7.4.11-bookworm | 8 | 63 | 81 | 2 / 실패 |
| apache/kafka:3.9.2 | 15 | 108 | 78 | 2 / 실패 |
| nginx:1.30.5-alpine-slim | 0 | 2 | 3 | 2 / 실패 |
| postgres:16.15-alpine3.24 | 0 | 1 | 3 | 2 / 실패 |
| redis:7.4.11-alpine | 0 | 7 | 11 | 2 / 실패 |

모든 후보는 DB v6.1.10 / built=2026-10-04T08:11:47Z / valid=true이며 최초 검사와 같은 high gate/ignore 없음/only-fixed=false를 사용했다. scanner 자체는 완료했지만 승인할 수 있는 대체 이미지는 아직 없다. 원본은 같은 reports 폴더의 candidate-<name>.json이며 기존 보고서는 덮어쓰지 않았다.

| candidate- 뒤에 붙는 name | 검사 입력 repository@Linux/amd64 digest |
| --- | --- |
| nginx-1.30.5-debian | nginx@sha256:3d2f995522ddb52c3a4eb8008b8fa26f184f7146851df1da831f88885ac40aae |
| postgres-16.15-bookworm | postgres@sha256:efdf07c2f9d4df592783dcc8ea5f6db02efbf5f6452b527225ff5e58364570e9 |
| redis-7.4.11-bookworm | redis@sha256:95acc00495ddacfec75111ba47021f903121a890311d49264c723b4423ac9601 |
| kafka-3.9.2 | apache/kafka@sha256:f5f8605794dce59d1d566f63667682771c2fec9e96088b0d6a5ef0f8476dd4b2 |
| nginx-1.30.5-alpine-slim | nginx@sha256:1dcab0ce2a09f2f162804e5d06198736fd064d757e024d64f11d6bd57ee753f0 |
| postgres-16.15-alpine3.24 | postgres@sha256:1a66d744c1b459e13b05a8fca341da84cb63383e99ce262210efee5a319d4551 |
| redis-7.4.11-alpine | redis@sha256:ca0acbb137c1dc3339c8b147a58fd6f42775d4599327b50e7b116c23de501af2 |

남은 항목은 다음과 같다.

- Nginx slim: pcre2 10.48-r0의 CVE-2026-103111(보고서 수정 후보 10.49-r0), zlib 1.3.2-r0의 CVE-2026-85091(수정 후보 없음)이다.
- PostgreSQL Alpine: 남은 High 1건은 위 zlib 항목이다. 공식 CVE API는 1.3.1.2~1.3.2의 gzwrite/gzprintf 경로 heap buffer overflow를 설명한다. 업스트림 최신 release 조회도 v1.3.2였다. 포함 여부는 확인했지만 이 프로젝트의 실제 호출 도달 가능성은 검증하지 않았다. 수정 후보 없음이 안전/오탐을 뜻하지 않으며 OS 패치나 서비스 버전 변경만으로 해결을 보장하지 않는다. [CVE 원본 API](https://cveawg.mitre.org/api/cve/CVE-2026-85091), [업스트림 release](https://github.com/madler/zlib/releases/tag/v1.3.2)
- Redis Alpine: 위 zlib와 libcrypto3/libssl3 3.3.7-r1의 High 6건이 남는다. 보고서의 OS 수정 후보는 3.3.7-r2다. 서버 자체 CVE-2025-49844를 수정한 최신 서비스 버전과 OS 패키지의 갱신 여부를 분리한다.
- Kafka 3.9.2: High/Critical 매칭은 apk 98개, binary 4개, java-archive 21개다. netty-handler 4.1.125.Final의 Critical GHSA-c4c3-7fpv-j4q5(수정 후보 4.1.137.Final) 등이 남는다. 공식 Dockerfile은 Temurin Alpine과 Kafka 배포 JAR를 함께 포함하므로 base 패치만으로 Java 매칭 해결을 보장할 수 없다. [공식 Dockerfile](https://raw.githubusercontent.com/apache/kafka/3.9.2/docker/jvm/Dockerfile)
- Debian 후보는 배포판 matcher의 wont-fix/not-fixed 항목을 포함한다. 예를 들어 glibc CVE-2026-5450은 Debian tracker에서 bookworm vulnerable/no-dsa Minor issue로 기록되지만 Grype에는 Critical로 매칭됐다. 심각도/조치 정책 차이가 있으므로 전체 경고를 오탐으로 일괄 배제하지 않았다. [Debian tracker](https://security-tracker.debian.org/tracker/CVE-2026-5450)

PostgreSQL 동일 major의 minor는 내부 저장 형식 호환이지만, Alpine→Debian 후보는 libc/collation·패키지·UID 차이 검토도 필요하다. 이번에 기존 volume을 붙여 호환성을 실험하지 않았다. Kafka KRaft metadata.version 상향은 downgrade 제한을 바꿀 수 있으므로 실행하지 않는다. [PostgreSQL 업데이트](https://www.postgresql.org/docs/16/upgrading.html), [collation](https://www.postgresql.org/docs/16/collation.html), [Kafka KRaft 업데이트](https://kafka.apache.org/39/getting-started/upgrade/)

다음 작업에는 선택이 필요하다. 기존 버전 계열의 별도 패치 이미지를 직접 유지하거나, 지원되는 새 계열을 검토할 수 있지만 전자는 이미지/JAR 관리·기능 호환성 검증, 후자는 major 전환·데이터 복귀 제한 검토를 추가한다. 수정본 없는 항목에 정책 예외가 필요하더라도 근거·도달 가능성·승인·만료일을 별도로 확정해야 하며 현재 gate/ignore를 바꾸지 않았다. 이 선택이나 새 이미지 구성 작업을 수행했다고 표시하지 않는다.

| 후보 보고서 name | SHA-256 |
| --- | --- |
| nginx-1.30.5-debian | b07d810478acdd833cf6ad0f2b8b57ef8b20bd78eaa8849e9be40b204f56c5a7 |
| postgres-16.15-bookworm | f82661e697c9136f72ac01a29f33c688ae8d87b04e72afd651a69caaa03612bf |
| redis-7.4.11-bookworm | 24ef89ab0308aab99e6198081c2823ebe4773ef6b0594ae822ae79d78dec9a1f |
| kafka-3.9.2 | e7f8617e5cb6aa70680f4b242865e041444caadf8c1d9cc210fdc61331032248 |
| nginx-1.30.5-alpine-slim | 53658d5dd67be5e26017ad306e43c3c47518e50c5ff23609fc1d511ef5181a83 |
| postgres-16.15-alpine3.24 | a80fc8016ba7482e5e9f6b1b0e6f6f566c6ee13fb238fcf11b23ace7cba924f0 |
| redis-7.4.11-alpine | c390da0ed83b15495a6ebb188a561ab19028355d67afd7066c2e1c49d6555de5 |

전용 scanner 7개는 `--rm`으로 종료됐고 후속 ps에 남아 있지 않았다. EC2·로컬 앱 인프라·사용자 데이터·비밀·CI/Compose·ignore/gate를 바꾸지 않았으며 앱 통합 테스트/전체 build·새 서비스 이미지 build·prune·커밋/푸시는 하지 않았다.

## 수정 가능한 OS 패키지 보완 — 2026-10-05

후속 요청으로 [Nginx 후보 Dockerfile](../deploy/images/nginx.Dockerfile)과 [Redis 후보 Dockerfile](../deploy/images/redis.Dockerfile)을 작성했다. 위 공식 Alpine 후보의 Linux amd64 digest를 FROM으로 고정하고 pcre2=10.49-r0, libcrypto3/libssl3=3.3.7-r2만 공식 서명 검증을 유지해 설치했다. 기존 서비스 major와 원본 entrypoint를 유지했다. 자세한 [빌드 범위·명령](../deploy/images/README.md)을 따르며 실제 EC2 Compose에는 연결하지 않았다.

두 최종 Docker build는 exit 0이다. 첫 Nginx build는 패키지 설치 후 apk info 출력 형식에 의존한 문자열 비교 때문에 실패했고, 그 비교를 제거해 정확한 설치 버전 제약과 최종 archive 검사로 검증했다. 검사 요약의 CONFIG 빈 값도 잘못된 source.metadata 경로 조회에서 발생했으며, 실제 source.target.imageID를 별도로 읽어 아래 config를 확인했다.

| 후보 태그의 마지막 부분 | Critical | High | Medium | Low | 결과 |
| --- | ---: | ---: | ---: | ---: | --- |
| nginx:candidate-20261005-pcre2 | 0 | 1 | 3 | 0 | pcre2 경고 제거, zlib 1건 남음 / exit 2 |
| redis:candidate-20261005-openssl | 0 | 1 | 3 | 2 | OpenSSL High 6매칭 제거, zlib 1건 남음 / exit 2 |

실제 전체 태그의 접두사는 `realtime-transfer-fds/`다. 기존 후보와 동일한 Grype 0.118.0 / DB v6.1.10 built=2026-10-04T08:11:47Z valid=true / high gate / ignore 없음 / only-fixed=false로 Docker archive를 검사했다. 남은 High는 둘 다 `zlib 1.3.2-r0 / CVE-2026-85091`이다. 수정 가능한 매칭 제거는 확인했지만 보안 승인이나 기능/데이터 호환성 성공으로 처리하지 않는다.

| 이미지 | BuildKit image index SHA-256 | 실제 scanner config SHA-256 |
| --- | --- | --- |
| nginx | ca1dcac63076ab6e8b8fbd9e599bab4d62a8d4160a1f7e267b2ce6cf6fbd4ffa | 0bb79bcf1cb66de40ef1b3e3b9d9bfec051dca14e7bb68de4dc2d478b725bbb5 |
| redis | a7379247e6389f84dcbc5ac90b662a27534e74b2fb1d08021578988a1c17fa60 | 65eed569aed4863a7efc2cfacdc1d8f07ada4f84d52b4eec7ac1a4f41438e5f8 |

archive adapter가 생성한 manifest는 nginx=aacf1f8b76d0a5812c6d96418155da8f9dd31d7145a889c258334a724f075599, redis=dee94e45073a56e4e398ad1d9aadd9ea09bf2758619194a429c86dd7659a7bcc다. build index와 동일한 객체가 아니므로 config 일치로 대조한다.

Git 제외 `build/stage14-evidence/20261005-os-patches/`의 원본 증거:

| 파일 | SHA-256 |
| --- | --- |
| source/nginx.tar | 43b34a25637fd18a0475d044b9f19e14fc579bc7d9010c63c121c77b08b8ed1f |
| source/redis.tar | 6b5619e52110e0f28afb2bb9aa8aee989da8bd95c50029b09aca22824bfbe4e8 |
| reports/nginx.json | d5cae7266e19118b6c1cc1cef6514c5868cebf832a1f1430073a0f519fdb9391 |
| reports/redis.json | 3d6531a784494835d5a956e0b5a9038efbbc914551f5fa77b347ef0f93fa5f0a |

### zlib 수정 상태 추가 확인

공식 develop 이력에서 `df84af25dc1942490e1d1c899a07619152a46148` 커밋이 CVE-2026-85091을 해결한다고 명시하고 있음을 확인했다. stalled write 반환 시 avail_in/next_in을 내부 버퍼 상태로 돌리는 수정이다. 후속 gzwrite 커밋도 있어 하나의 patch를 임의 적용해 전체 안전성을 단정하지 않는다. [공식 수정 커밋](https://github.com/madler/zlib/commit/df84af25dc1942490e1d1c899a07619152a46148)

Alpine 3.21/3.23/3.24 stable의 APKBUILD 조회는 여전히 zlib 1.3.2-r0였고 해당 CVE backport는 확인하지 못했다. 앞 절의 “수정 후보 없음”은 **검사 보고서/배포판 패키지의 수정 버전 부재**이며 업스트림 소스 수정까지 없다는 뜻이 아니다. 직접 backport한다면 출처 고정·패키지 소유권/버전·patch 검증·기능 확인과 scanner 판정 근거를 남겨야 한다. 아직 zlib 수정본을 작성/설치하거나 VEX·ignore 예외를 적용하지 않았다. [Alpine 3.24 zlib 정의](https://raw.githubusercontent.com/alpinelinux/aports/3.24-stable/main/zlib/APKBUILD)

pcre2/Redis OpenSSL의 수정 revision은 Alpine 공식 secfixes/patch 목록과 대조했다. [pcre2 정의](https://raw.githubusercontent.com/alpinelinux/aports/3.24-stable/main/pcre2/APKBUILD), [OpenSSL 정의](https://raw.githubusercontent.com/alpinelinux/aports/3.21-stable/main/openssl/APKBUILD)

Kafka 공식 3.9.2 source의 dependencies.gradle은 Netty 4.1.125.Final/Jackson 2.16.2/Jetty 9.4.57/JLine 3.25.1/ZooKeeper 3.8.4를 포함해 실제 매칭 버전과 일치한다. 기존 major를 유지하는 다음 보완에서 OS/JRE와 정렬된 Java 의존성을 함께 다뤄야 한다. 앱 설정 수정이나 단일 JAR 덮어쓰기를 broker 전체 패치로 취급하지 않는다. [Kafka 공식 의존성](https://raw.githubusercontent.com/apache/kafka/3.9.2/gradle/dependencies.gradle)

이번 scanner 2개는 종료/제거를 확인했다. 로컬 후보 build/취약점 검사만 수행했고 서비스 기동·사용자 데이터 mount·EC2 교체·통합 테스트/전체 build·prune·커밋/푸시는 하지 않았다. 다음은 zlib backport의 패키징/검증과 Kafka OS/JRE/의존성 대응이다. 전체 배포 gate는 계속 실패다.
