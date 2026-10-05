# Kafka 보안 후보: OS·JRE·정렬된 Java 의존성

2026-10-05. [kafka.Dockerfile](kafka.Dockerfile)은 공식 Kafka 3.9.2 broker·설정 도구·LICENSE/NOTICE를 유지하고 Temurin 21 Noble runtime 및 관련 Java 의존성을 보완한 **검토용 후보**다. 공식 Apache 배포본이나 EC2 승인 이미지가 아니다. Jetty 보안 문제와 서비스/기존 KRaft 데이터 호환성 인수는 남는다. 최신 수치는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

```powershell
docker build --platform linux/amd64 --pull=false --build-context gradle-wrapper=gradle/wrapper --file deploy/images/kafka.Dockerfile --tag realtime-transfer-fds/kafka:candidate-20261005-java deploy/images
```

- Kafka source image의 Linux amd64 digest와 Temurin base index digest를 고정한다. amd64를 명시해 빌드한다. 실제 최종 image config/manifest·archive hash는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)에 따로 남긴다.
- 공식 `/opt/kafka`와 `/etc/kafka`를 가져오되 구 Alpine OS 패키지와 `/opt/java` JRE는 가져오지 않는다. 아래 Java 계열을 정렬해 교체하며 broker major 전환이나 metadata.version 변경은 하지 않는다. build context는 deploy/images와 Gradle wrapper만 전달하며 비밀 파일이 있는 상위 deploy 전체를 넘기지 않는다.
- 기존 Alpine/JRE에서 생성된 CDS `storage.jsa`·`kafka.jsa`는 다른 JRE와 호환된다고 가정하지 않는다. 후보 파일 두 개와 launch의 명시적인 SharedArchiveFile 옵션을 제거하고 **공식 wrapper/configure/run 경로를 유지**한다. CDS 최적화 부재에 따른 시작 시간/메모리 영향은 미측정이다.
- UID/GID 1000:1000으로 실행하며 COPY 대상과 필요한 경로의 소유권을 준비한다. 실제 named volume 권한은 이미지와 별개이고 기존 EC2 데이터/권한을 변경하지 않았다. mount/cluster ID·node ID·topic/offset 보존 확인은 교체 인수 때 해야 한다.
- 빌드에서 `bash -n`으로 run/launch/configure를 검사하고 일반 사용자로 `java -version`, `kafka-topics.sh --version`을 실행했다. JRE 21.0.12.1/Kafka 3.9.2, exit 0. broker 실행·storage format·Kafka 연결·앱 통합 테스트는 아니다.

## Java 보완과 재빌드 고정

[resolver](kafka-dependencies.gradle)는 실제 artifact/BOM과 전이 의존성을 함께 해석한다. [공식 의존성 map](https://raw.githubusercontent.com/apache/kafka/3.9.2/gradle/dependencies.gradle), [공식 Docker 구성](https://raw.githubusercontent.com/apache/kafka/3.9.2/docker/jvm/Dockerfile)을 기준으로 원본 배포 구성을 확인했다.

| 계열 | 후보 버전 |
| --- | --- |
| Jackson 10개 모듈 | 2.18.11 |
| Netty 9개 모듈 | 4.1.137.Final |
| Jetty 10개 모듈 | 9.4.58.v20250814 — 취약점 남음 |
| JLine | 3.30.15 |
| ZooKeeper / Jute | 3.8.6 |
| plexus-utils | 3.6.1 |
| SLF4J API / reload4j binding | 2.0.17 |
| 전이 commons-io | 2.17.0 |

ZooKeeper 3.8.6의 SLF4J 2 요구에 맞춰 API와 binding을 함께 정렬한다. Kafka의 reload4j와 경쟁하는 전이 Logback은 제외한다. unrelated 전이 의존성은 가능한 기존의 높은 버전을 유지한다. 서로 다른 group의 metrics-core처럼 artifact 이름이 같으면 JAR Maven 좌표로 구분한다.

[lock](kafka-dependencies.lockfile)과 [검증 메타데이터](kafka-verification-metadata.xml)를 고정하고 정상 빌드에서는 strict lock/checksum을 사용한다. 첫 checksum은 Maven Central HTTPS 다운로드에서 생성했으며 독립 서명 검증이나 byte-for-byte 이미지 재현을 보장하지 않는다. 정상 빌드에서 lock/checksum을 자동 갱신하지 않는다.

최종 이미지에 DEPENDENCY_OVERRIDES.json(44개 resolved JAR의 좌표·SHA-256·교체한 원본), DEPENDENCY_LOCK.txt, DEPENDENCY_VERIFICATION.xml을 남긴다. 원본 LICENSE/NOTICE와 JAR 내부 라이선스를 유지하며 가능한 root/META-INF LICENSE·NOTICE·COPYING 텍스트를 dependency-notices/에 복사한다. 재배포 라이선스 인수 자체는 별도 검토 대상이다.

[짧은 오프라인 smoke](kafka-smoke.java)는 Jackson JSON/Scala 모듈, Netty buffer/JDK TLS context, Jetty 객체 생성·폐기(서버 start 없음), JLine class load, ZooKeeper 버전, Plexus, 단일 reload4j 제공자를 확인한다. strict 재빌드 exit 0/KAFKA_DEPENDENCY_SMOKE_OK와 기존 스크립트 구문/CLI 확인은 통과했다. 단독 smoke의 로그 설정 없음 경고는 실제 서비스 로그 검증을 대신하지 않는다. broker 실행·storage format·앱 통합 테스트·기존 KRaft 데이터·클러스터 ID/offset 보존은 확인하지 않았다.

## Jetty가 남는 이유와 다음 선택

이번 후보의 Grype 결과는 Critical 0/High 2로 직전 1/20에서 개선했지만 high gate exit 2다. 남은 매칭은 jetty-http와 jetty-security이며 원본 보고서·checksum·공식 공지와의 차이는 [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

Maven Central의 공개 9.4 계열 마지막 버전은 [9.4.58 메타데이터](https://repo.maven.apache.org/maven2/org/eclipse/jetty/jetty-server/maven-metadata.xml)다. 9.4는 [커뮤니티 지원 종료](https://github.com/jetty/jetty.project/discussions/13984) 상태이며 [공식 보안 공지](https://jetty.org/security.html)의 후속 9.4 수정 버전에는 별도 지원 가용성 안내가 있다. 존재를 확인하지 않은 artifact를 지정하거나 Jetty 12를 9.4 자리에 바로 넣지 않는다.

다음은 지원되는 Kafka/의존성 계열로 전환할지, 검증 가능한 backport/지원 artifact를 사용할지 결정하는 것이다. major 전환·유료 지원 도입은 별도 사용자 결정과 호환성 계획이 필요하다. 사용하지 않는다고 추정해 JAR를 삭제하거나 scanner ignore/VEX로 경고를 숨기지 않는다. 이전 OS/JRE-only 후보(Critical/High 1/20)는 과거 증거이며 현재 Dockerfile과 구분한다.

실제 `compose.deploy.yml`은 기존 Kafka 3.9.0 그대로다. 이번 후보는 EC2에 전달하거나 적용하지 않았다. 검사 정책의 ignore/only-fixed/high gate를 완화하지 않는다. 과거 Kafka 공식 후보보다 결과가 줄어도 배포 인수 완료로 표현하지 않는다.
