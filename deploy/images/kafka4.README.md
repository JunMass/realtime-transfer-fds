# Kafka 4.2.2 보안 후보

2026-10-05. [kafka4.Dockerfile](kafka4.Dockerfile)은 공식 Kafka 4.2.2 broker 배포본을 기반으로 OS/JRE·Jetty·Jackson을 보완한 **별도 검토 후보**다. 공식 Apache 이미지나 EC2 승인 이미지가 아니다. 기존 [3.9.2 후보](kafka.README.md)는 과거 비교 근거로 보존했다. 최신 보안 결과와 image/archive hash는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

프로젝트 루트에서:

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
- 최종 이미지의 DEPENDENCY_OVERRIDES.json에 resolved JAR 29개의 좌표·SHA-256·교체한 원본(legacy binding 포함)을 기록한다. LICENSE/NOTICE·JAR 내부 라이선스와 추출 가능한 텍스트를 보존하며 재배포 라이선스 인수는 별도 검토 대상이다.
- UID/GID 1000:1000으로 실행한다. 실제 EC2 named volume 권한·파일·비밀값은 변경하지 않았다.

## 짧은 확인과 미검증 범위

[오프라인 smoke](kafka4-smoke.java)는 Jackson JSON/YAML·Blackbird 모듈, Jetty 12.0.38/EE10 객체 생성·폐기, JLine class load, 단일 SLF4J2 Log4j2 제공자·legacy binding 부재, Snappy/Zstd/LZ4 압축 왕복을 확인한다. listener나 broker를 start하지 않는다.

최종 strict build exit 0/KAFKA4_DEPENDENCY_SMOKE_OK, 공식 run/launch/configure bash 구문, 일반 사용자 Java 21.0.12.1/Kafka CLI 4.2.2 확인을 통과했다. 첫 build에서는 SLF4J2 API와 원본 1.7 binding 불일치를 확인했고 API/binding을 함께 수정한 뒤 통과했다.

이 결과는 앱 producer/consumer/admin 호환성·실제 Kafka 설정 반영·storage·offset 보존·재기동/복원·서비스 성능·EC2 교체 승인 결과가 아니다. Testcontainers/전체 통합 테스트는 14단계 종료에 모으며 선정한 4.x broker를 실제 대상으로 해야 한다.

## 전환 전 조건

동일 Grype 정책의 최종 archive 검사에서 exit 0/Critical 0·High 0·Medium 71·Low 16·Negligible 3이었다. 예외/ignore/VEX를 추가하지 않았다. 전체 취약점 없음이나 데이터/서비스 호환성 인수 완료를 뜻하지 않는다. [원본 증거와 식별값](../../docs/STAGE_14_IMAGE_SCAN.md)을 보존한다.

원본 cluster ID/node ID/log dir·정적 quorum을 보존한다. broker 교체와 metadata/features 승격을 분리하며 새 quorum/그룹 기능이나 앱 client major를 동시에 바꾸지 않는다. finalized features는 실제 전환 전 조회해야 한다. metadata 변경 후에는 단순 이미지 복귀가 불가능할 수 있어 Kafka volume의 일관된 별도 백업·격리 사본/rollback 인수가 필요하다. 기존 PostgreSQL dump를 Kafka 백업으로 취급하지 않는다. 단일 broker 교체에는 중단 시간이 있다.

Compose/EC2는 아직 Kafka 3.9.0 그대로다. 보안 검사 통과 여부와 기존 데이터 전환/서비스 인수 완료를 구분하며 14단계 완료로 표시하지 않는다. [검토 근거와 다음 작업](../../docs/PROGRESS.md), [공식 upgrade](https://kafka.apache.org/42/getting-started/upgrade/), [공식 source 의존성](https://raw.githubusercontent.com/apache/kafka/4.2.2/gradle/dependencies.gradle), [Jetty 보안 공지](https://jetty.org/security.html)를 참고한다.
