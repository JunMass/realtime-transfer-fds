# Kafka 4.2.2 보안 후보

## 최신 strict build·검사 결과 — 2026-10-19

LZ4 1.11.4와 Gradle 8.14.6 Wrapper를 사용한 새 `realtime-transfer-fds/kafka:candidate-20261019-lz4-a94221d0`를 빌드했다. 최종 strict build exit 0, `RESOLVED_ARTIFACTS=30`, `KAFKA4_DEPENDENCY_SMOKE_OK`와 Java 21.0.12.1/Kafka CLI 4.2.2 확인을 통과했다. 아래의 29개 JAR·10월 5일 검사 수치는 이전 이미지의 역사적 결과이며 이번 inventory는 30개다. 기존 이미지 태그는 덮어쓰지 않았다.

첫 시도는 새 Gradle이 검증하는 parent metadata 8개가 checksum allowlist에 없어 실패했다. 실패 로그를 보존하고 공식 Maven Central HTTPS의 실제 다운로드와 좌표를 대조해 **POM 6개·Gradle module 2개만 추가**했다. artifact 항목은 101 → 109개이고 기존 항목의 hash 변경/삭제와 JAR checksum 변경은 없다. strict 검증·lock을 완화하거나 정상 build에서 checksum을 자동 생성하지 않았다. 이 값은 HTTPS 첫 관측값이며 독립 서명 검증을 뜻하지 않는다.

현재 [checksum metadata](kafka4-verification-metadata.xml)의 SHA-256은 `4c845af96f8d2887860baadf943135b8182057a7c02cbd9f43628ca252f3e3fc`다. 재빌드 명령은 다음과 같으며 main/named context에 실제 배포 비밀을 포함하지 않는다.

```powershell
docker build --platform linux/amd64 --pull=false --build-context gradle-wrapper=gradle/wrapper --file deploy/images/kafka4.Dockerfile --tag realtime-transfer-fds/kafka:candidate-20261019-lz4-a94221d0 deploy/images
```

| 새 Kafka 후보 식별값 | SHA-256 |
| --- | --- |
| Docker Desktop index | `123cb9b0da1d54995eb416e17576c86da42b9d69f75b47d76518e8be73f3f126` |
| Linux amd64 manifest | `9a16498c0aeb3e1604b7f4e6af1282985467372f032d6f34b438a67aeb61d8e9` |
| image config | `739d6e0da68823674c45d566e80199d7ff80e44cefc81fd77ad44e0d1eef8757` |
| archive | `274bb21e376badb5c56baea7ec2c6ad1f84cd16085e4479d8add8d767773d32c` |
| Grype 원본 JSON | `0c5082d04a0549436b3e100c3f4da7e434b5eaa17349237a3d0462523f562582` |

archive는 259,424,256바이트다. 고정 Grype 0.118.0, DB build `2026-10-18T06:27:17Z`, 기존 high gate에서 **exit 0 / Critical 0 / High 0 / Medium 79 / Low 25 / Negligible 3**, ignored match 0이었다. 정책 SHA-256은 `fd2e9297a34e94a3778b466ef16a098a6ef9d887d9c7828281bf2f7c0693569d`이며 ignore/VEX/예외를 추가하지 않았다. 원본 실패/재시도 로그·정확한 공개 빌드 입력·download receipt·archive/보고서·요약/체크섬은 Git 밖 `D:\Project\realtime-transfer-fds-evidence\boot4-validation-20261019-a94221d0`에 보존한다.

이 검사는 broker listener/기존 KRaft 데이터·offset·서비스/앱 호환성·재기동/rollback·EC2 교체 인수가 아니다. 기존 10월 후보의 사본 인수를 이번 이미지 인수로 간주하지 않는다. Nginx·PostgreSQL·Redis도 같은 DB 검사에서 통과했지만 **첫 Boot 4 앱은 Critical 3·High 5로 차단**됐다. 이 최초 검사 기록을 앱 보완 뒤의 최종 결과나 전체 이미지 승인/14단계 완료로 간주하지 않으며 [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 우선한다. Nginx·PostgreSQL·Redis의 자체 zlib 패키지는 advisory 매칭 사각지대가 남아 scanner 통과만으로 유지보수/보안 인수를 대체하지 않는다.

## 이전 설정 보완 — LZ4 1.11.4, 2026-10-15

[유지관리자 공지](https://github.com/yawkat/lz4-java/security/advisories/GHSA-mcr4-qmvw-px4g)의 공유 임시 디렉터리 네이티브 추출 문제에 대응해 resolver에 `at.yawk.lz4:lz4-java:1.11.4`를 추가하고 strict lock/checksum을 함께 갱신했다. 원본 1.11.2는 같은 좌표 교체 경로를 사용하며 broker/client major는 변경하지 않는다. smoke에 버전·단일 LZ4 classpath 검사를 추가하고 `nativeInstance()`/safe decoder로 네이티브 경로를 확인하도록 했다.

공식 [Maven Central](https://repo.maven.apache.org/maven2/at/yawk/lz4/lz4-java/1.11.4/)의 실제 다운로드 SHA-256은 다음과 같다. POM 의존성은 test scope뿐이며 Gradle module의 API/runtime 전이 의존성은 없다. HTTPS 첫 관측값이며 독립 서명 검증은 아니다.

| artifact | SHA-256 |
| --- | --- |
| lz4-java-1.11.4.jar | `58c8e0b813960d2a248e050c353baea73139b48a2ffc55382d42c69707e17325` |
| lz4-java-1.11.4.pom | `907477543a78c8eb3d55fd65a8ad9d7881b8bc3ec61c34f1f953220a6f551be3` |
| lz4-java-1.11.4.module | `3db55bbb76130c952265e97fa22a214431898135f6664e1763b8483bda2395fb` |

앱 runtime도 1.11.4를 선택하고 빠른 단위 테스트 29개를 통과했다. **10월 15일 작성 당시 수정한 broker resolver의 strict build/smoke·새 Kafka 이미지·scan은 미실행**이었다. 이후 새 태그의 실제 결과·30개 inventory·config/archive/report는 위 10월 19일 절을 따른다. 기존 이미지/manifest와 아래 29 JAR·0/0 기록은 10월 5일의 수정 전 결과로 보존하며 14단계 완료/EC2 적용으로 표시하지 않는다.

2026-10-05. [kafka4.Dockerfile](kafka4.Dockerfile)은 공식 Kafka 4.2.2 broker 배포본을 기반으로 OS/JRE·Jetty·Jackson을 보완한 **별도 검토 후보**다. 공식 Apache 이미지나 EC2 승인 이미지가 아니다. 기존 [3.9.2 후보](kafka.README.md)는 과거 비교 근거로 보존했다. 최신 보안 결과와 image/archive hash는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

아래는 10월 5일 실행 명령의 보존 기록이다. 이전 태그를 덮어쓰지 않도록 재빌드에는 맨 위 새 태그 명령을 사용한다.

```powershell
docker build --platform linux/amd64 --pull=false --build-context gradle-wrapper=gradle/wrapper --file deploy/images/kafka4.Dockerfile --tag realtime-transfer-fds/kafka:candidate-20261005-4.2.2 deploy/images
```

main context는 deploy/images, named context는 gradle/wrapper만 전달한다. 실제 비밀값이 있는 상위 deploy 전체를 context로 넘기지 않는다. 앱의 Gradle build/테스트를 실행하는 명령이 아니다.

## 변경과 고정 방식

- 공식 Kafka 4.2.2 Linux amd64 source digest: sha256:daa39dc85acd37b148fad74d6b22b60fa5f7fa05048a5c8aa3b654140c63dd58.
- 기존 검토한 Temurin 21 Noble의 JDK builder/JRE runtime digest를 고정한다. 공식 /opt/kafka와 /etc/kafka를 사용하되 기존 OS/JRE는 복사하지 않는다.
- 원본 JRE/라이브러리에 묶인 CDS storage.jsa·kafka.jsa 및 launch의 해당 옵션을 제거한다. 공식 KafkaDockerWrapper/setup·configure/run 경로를 유지한다. 실제 storage format이나 metadata/features 승격은 실행하지 않았다.
- [resolver](kafka4-dependencies.gradle)로 Jetty core 8개/EE10 2개 모듈을 12.0.38, Jackson을 2.21.7(BOM의 annotations는 2.21)로 함께 정렬한다. JLine은 원본 3.30.15를 유지한다. 전이 의존성까지 해석하고 unrelated 모듈은 가능한 원본의 높은 버전을 유지한다.
- Jetty의 SLF4J 2 요구 때문에 API를 2.0.17로 맞추고 원본 Log4j2 2.25.5의 1.7 binding을 **log4j-slf4j2-impl 2.25.5로 대체**한다. old binding을 남겨 로그가 NOP가 되지 않도록 빠른 확인에서 검사한다. Log4j2 api/core와 Kafka broker artifacts는 원본 버전을 유지한다.
- [strict lock](kafka4-dependencies.lockfile)과 [checksum metadata](kafka4-verification-metadata.xml)를 고정한다. 첫 checksum은 Maven Central HTTPS 관측값이며 독립 서명 검증이나 byte-for-byte 이미지 재현 보장은 아니다. 정상 build에서 lock/checksum을 자동 생성하지 않는다.
- 최종 이미지의 DEPENDENCY_OVERRIDES.json에 resolved JAR의 좌표·SHA-256·교체한 원본(legacy binding 포함)을 기록한다. 10월 5일은 29개, LZ4를 추가한 10월 19일 이미지는 30개다. LICENSE/NOTICE·JAR 내부 라이선스와 추출 가능한 텍스트를 보존하며 재배포 라이선스 인수는 별도 검토 대상이다.
- UID/GID 1000:1000으로 실행한다. 실제 EC2 named volume 권한·파일·비밀값은 변경하지 않았다.

## 짧은 확인과 미검증 범위

[오프라인 smoke](kafka4-smoke.java)는 Jackson JSON/YAML·Blackbird 모듈, Jetty 12.0.38/EE10 객체 생성·폐기, JLine class load, 단일 SLF4J2 Log4j2 제공자·legacy binding 부재, Snappy/Zstd/LZ4 압축 왕복을 확인한다. listener나 broker를 start하지 않는다.

최종 strict build exit 0/KAFKA4_DEPENDENCY_SMOKE_OK, 공식 run/launch/configure bash 구문, 일반 사용자 Java 21.0.12.1/Kafka CLI 4.2.2 확인을 통과했다. 첫 build에서는 SLF4J2 API와 원본 1.7 binding 불일치를 확인했고 API/binding을 함께 수정한 뒤 통과했다.

이 결과는 앱 producer/consumer/admin 호환성·실제 Kafka 설정 반영·storage·offset 보존·재기동/복원·서비스 성능·EC2 교체 승인 결과가 아니다. Testcontainers/전체 통합 테스트는 14단계 종료에 모으며 선정한 4.x broker를 실제 대상으로 해야 한다.

## 전환 전 조건

10월 5일 이미지의 동일 Grype 정책 archive 검사에서 exit 0/Critical 0·High 0·Medium 71·Low 16·Negligible 3이었다. 새 10월 19일 이미지의 수치는 맨 위 절을 따른다. 어느 검사에도 예외/ignore/VEX를 추가하지 않았으며 전체 취약점 없음이나 데이터/서비스 호환성 인수 완료를 뜻하지 않는다. [원본 증거와 식별값](../../docs/STAGE_14_IMAGE_SCAN.md)을 보존한다.

원본 cluster ID/node ID/log dir·정적 quorum을 보존한다. broker 교체와 metadata/features 승격을 분리하며 새 quorum/그룹 기능이나 앱 client major를 동시에 바꾸지 않는다. finalized features는 실제 전환 전 조회해야 한다. metadata 변경 후에는 단순 이미지 복귀가 불가능할 수 있어 Kafka volume의 일관된 별도 백업·격리 사본/rollback 인수가 필요하다. 기존 PostgreSQL dump를 Kafka 백업으로 취급하지 않는다. 단일 broker 교체에는 중단 시간이 있다.

Compose/EC2는 아직 Kafka 3.9.0 그대로다. 보안 검사 통과 여부와 기존 데이터 전환/서비스 인수 완료를 구분하며 14단계 완료로 표시하지 않는다. [검토 근거와 다음 작업](../../docs/PROGRESS.md), [공식 upgrade](https://kafka.apache.org/42/getting-started/upgrade/), [공식 source 의존성](https://raw.githubusercontent.com/apache/kafka/4.2.2/gradle/dependencies.gradle), [Jetty 보안 공지](https://jetty.org/security.html)를 참고한다.
