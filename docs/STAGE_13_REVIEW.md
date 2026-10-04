# 13단계 복습·면접 질문

2026-10-04. 최초 검사 실패 후 보안 패치를 적용했고 전체 회귀 819개·격리 이미지 인수·Linux 보안 gate(Critical/High 0)를 통과했고, 코드 커밋 5851f2b의 원격 CI·SHA 산출물까지 확인해 13단계를 완료했다. 근거는 [현재 인수 결과](STAGE_13_ACCEPTANCE.md)를 따른다. 이미지 registry 게시·공개 배포 완료로 확대하지 않는다.

## 구현한 흐름

`Dockerfile`의 Java 21 JDK builder가 Wrapper로 bootJar를 만들고 JRE runtime으로 실행 JAR만 옮긴다. `.dockerignore`는 필수 빌드 입력만 허용한다. 전용 Compose는 기존 DB/메시지를 건드리지 않고 이미지 실행을 검증하며, CI는 기존 테스트 성공 뒤 이미지를 빌드하고 Grype를 적용한다.

## 핵심·설계 질문과 답변

**왜 멀티스테이지인가요?**

컴파일에 필요한 JDK/Gradle과 서비스 실행에 필요한 JRE/JAR를 분리하려고 선택했습니다. 현재 runtime에서 javac·Gradle·소스 작업 디렉터리가 없음을 확인했습니다. 단일 이미지보다 취약점이 반드시 몇 건 줄었다는 비교 측정은 하지 않았습니다.

**왜 JAR 파일 이름을 명시하나요?**

현재 Gradle은 실행 JAR와 plain JAR를 생성할 수 있어 wildcard가 엉뚱한 결과를 선택하지 않도록 했습니다. 대신 프로젝트 이름/버전이 바뀌면 Dockerfile COPY 경로도 갱신해야 합니다.

**왜 prod 프로필을 사용하면서 localhost를 바꾸나요?**

컨테이너의 localhost는 해당 컨테이너입니다. 전용 네트워크의 `postgres:5432`, `kafka:9092`, `redis:6379`를 사용하고, 앱은 내부 0.0.0.0에 바인딩하되 호스트 공개는 loopback으로 제한했습니다. 이는 인터넷 공개를 위한 TLS/방화벽 구성을 대신하지 않습니다.

**non-root만으로 충분한가요?**

아닙니다. UID 10001, 읽기 전용 JAR/root filesystem, `/tmp`만 쓰기 허용, capability 제거를 함께 설정했습니다. 실제 기동/저장/종료를 확인했지만 Docker 관리자 접근이나 모든 커널 취약점까지 막는다고 보장하지 않습니다.

**비밀값은 어떻게 전달하나요?**

이미지 ARG/ENV에 실제 비밀을 굽지 않습니다. 전용 smoke는 메모리에서 만든 일회용 비밀번호와 역할 해시만 runtime에 전달합니다. `.env` 자동 로드도 피합니다. 환경변수는 Docker 관리 권한으로 볼 수 있으므로 완성된 운영 secret manager와 같지는 않습니다.

## 장애·트랜잭션 꼬리 질문

**이미지가 기동되면 이체/FDS가 준비된 것인가요?**

아닙니다. smoke에서는 Consumer/FDS/Slack을 끄고 이미지 기동·인증·계좌 저장만 검증합니다. 전체 업무 정합성은 기존 Testcontainers 회귀 819개와 과거 부하/장애 인수로 구분해 설명합니다. Docker RUNNING과 HTTP readiness도 별도입니다.

**SIGTERM으로 종료되면 메시지 유실이 없나요?**

이번에는 SIGTERM 시 exit 143/OOM false/Hikari 종료를 확인했습니다. 처리 중 강제 종료의 DB commit·Kafka ACK 간 원자성은 보장하지 않습니다. 그 경우 기존 requestId 멱등성/완료 재확인/offset 유지 정책이 필요하며 컨테이너 종료 테스트 하나로 대체할 수 없습니다.

**테스트가 모두 통과했는데 왜 배포를 막나요?**

기능 테스트와 알려진 취약점 검사는 다른 기준입니다. 최초에는 819개 회귀와 이미지 HTTP 검증이 통과했지만 Grype가 HIGH/CRITICAL 매칭 56개를 보고해 차단했습니다. 이후 무시 규칙 대신 Tomcat/Jackson/Netty/JDBC 패치를 적용하고 회귀·이미지 인수를 다시 실행했습니다. 보안 gate도 별도로 확인하며 기능 테스트만으로 배포 가능이라고 하지 않습니다.

**취약점 56개면 56가지 공격이 가능한가요?**

아닙니다. 라이브러리 버전·CPE 매칭과 실제 공격 조건은 다릅니다. Java 11개와 OS binary 45개를 분리했습니다. 같은 이미지 config/DB의 Linux archive 검사에서는 binary 45개가 재현되지 않고 Java 11개만 남았습니다. 파일의 Ubuntu 패키지 소유권도 확인했습니다. Windows docker source와 Linux archive source는 실행 조건이 달라 내부 원인까지 증명한 것은 아니며, 실제 공격 가능성이나 취약점 전체 부재로 확대하지 않습니다.

**왜 Boot 전체를 최신 메이저로 바꾸지 않았나요?**

이번 목적은 확인된 취약점 보완이라 Boot 3.5.16을 유지하고 공식적으로 지원하는 관리 속성 override로 같은 라이브러리 계열의 패치를 적용했습니다. BOM으로 Jackson/Netty/Tomcat 모듈 버전을 정렬하고 실행 JAR에서 확인했습니다. 이 방식도 Boot가 기본 검증한 조합과 달라지므로 전체 회귀 819개와 실제 이미지 기동을 재검증했습니다. 이후 Boot BOM이 수정본을 제공하면 override를 제거할지 검토합니다.

**왜 SHA/digest를 기록하나요?**

태그는 이동할 수 있어 base digest와 산출물 ID를 기록합니다. 미커밋 작업은 local-dirty로 표시합니다. CI PR은 합성 merge SHA일 수 있고, Docker index/config ID도 다른 대상입니다. 이 기록만으로 Maven 의존성·DB 내용까지 완전하게 재현된다는 뜻은 아닙니다.

## 1~2분 설명 예시

“기능 구현 뒤 배포 가능한 실행 단위를 만들기 위해 Java 빌드용 JDK와 실행용 JRE를 분리했습니다. 필수 소스만 build context에 넣고 비밀값은 runtime에 전달했으며 non-root와 읽기 전용 파일시스템으로 실행했습니다. 기존 DB와 격리된 Compose에서 인증, 계좌 저장, migration, 정상 종료를 확인했습니다. 최초 보안 검사에서는 경고가 나와 완료를 보류한 뒤 Tomcat/Jackson/Netty/JDBC 패치를 적용하고 OS 패키지 판정을 Linux와 대조했습니다. 이후 전체 회귀 819개와 이미지 실행을 다시 통과했고, 갱신된 DB의 Linux 검사에서도 Critical/High 0건을 확인했습니다. 무시 규칙으로 통과시킨 것은 아닙니다. 같은 코드 커밋의 GitHub 전체 테스트·이미지 검사도 통과하고 SHA 산출물을 확인했습니다. Medium 이하 경고와 배포·TLS·백업 검증은 남아 있으며, 로컬 인수와 공개 운영 준비를 구분하고 있습니다.”

## 남은 한계

로컬 Linux gate는 통과했지만 Medium 73/Low 16/Negligible 3 매칭은 남아 있다. Windows/Linux source adapter 차이의 내부 원인 확정, 단일 인스턴스의 운영 TLS/backup/rollback 검증은 남는다. 별도 DB/Kafka/Redis 이미지 취약점까지 검사한 것은 아니다. 원격 workflow/artifact와 커밋 SHA 이미지 확인은 완료했다. 다음은 14단계 배포 설계다.
