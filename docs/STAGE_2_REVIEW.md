# 2단계 복습 및 면접 가이드

- 작성일: 2026-09-13
- 검토 기준 커밋: `34a5869` (`docs: clarify roadmap, handoff, and stage 1-7 review findings`)
- 범위: PostgreSQL·Redis·Kafka KRaft·Kafka UI의 로컬 Docker Compose 구성
- 이 문서는 7단계까지 진행한 현재 설정에서 2단계 주제를 복습한다. 현재의 loopback·공유 환경설정·테스트 구성도 함께 설명하며, 이후 보완 사항을 2단계 최초 구현과 구분한다.
- 이번 작업은 문서 작성이며 컨테이너 기동·테스트·빌드를 실행하지 않았다. 실제 기동 이력은 [진행 상태](PROGRESS.md)의 과거 검증 기록을 따른다.

## 1. 목표와 현재 구성

개발자가 인프라를 각자 직접 설치하지 않고 같은 서비스 구성과 접속 주소로 실행하는 것이 목표다. Spring Boot 애플리케이션은 호스트에서 실행하며, 현재 Compose에는 인프라 네 서비스만 있다.

| 서비스 | 이미지 | 호스트 기본 접속 | 컨테이너 내부 접속 |
| --- | --- | --- | --- |
| PostgreSQL | `postgres:16.4-alpine` | `localhost:15432` | `postgres:5432` |
| Redis | `redis:7.4.2-alpine` | `localhost:16379` | `redis:6379` |
| Kafka | `apache/kafka:3.9.0` | `localhost:9092` | `kafka:9092` |
| Kafka UI | `provectuslabs/kafka-ui:v0.7.2` | `http://localhost:8081` | UI 컨테이너의 `8080` |

호스트 공개 포트는 모두 `127.0.0.1`로 제한하고 `.env` 값으로 변경할 수 있다. Kafka의 외부 연결은 호스트 포트를 컨테이너 `29092`의 EXTERNAL listener로 전달하며, 내부 클라이언트는 별도의 `9092` listener를 사용한다.

| 확인할 내용 | 코드·문서 근거 |
| --- | --- |
| 이미지, 포트, 볼륨, healthcheck, Kafka listener | [docker-compose.yml](../docker-compose.yml) |
| 로컬 변수 예제와 포트 변경 지점 | [.env.example](../.env.example) |
| Spring 로컬 접속 정보와 properties import | [application-local.yml](../src/main/resources/application-local.yml) |
| `.env` Git 제외 | [.gitignore](../.gitignore) |
| 설정값 연결 테스트와 그 범위 | [ApplicationProfileConfigurationTest.java](../src/test/java/com/example/realtime/config/ApplicationProfileConfigurationTest.java) |
| 테스트용 PostgreSQL·Kafka 이미지와 자동 접속 | [PostgreSQL 설정](../src/test/java/com/example/realtime/support/PostgreSqlTestcontainersConfiguration.java), [Kafka 설정](../src/test/java/com/example/realtime/support/KafkaTestcontainersConfiguration.java) |
| 공유 `.env` 해석 차이의 미해결 후속 리뷰 | [PROGRESS.md](PROGRESS.md) |

## 2. 예상 면접 질문과 코드 기반 답변

### 질문 1. 왜 로컬 인프라를 Docker Compose로 구성했나요?

모범 답변:

> PostgreSQL, Redis와 Kafka를 개발자 PC에 각각 설치하면 버전과 포트, 기동 방법이 달라질 수 있습니다. Compose에 이미지 태그, 접속 변수, 볼륨과 healthcheck를 함께 기록해 로컬 구성을 공유했습니다. 현재 애플리케이션은 호스트에서 실행하고 Compose에는 인프라만 둬 코드 수정과 애플리케이션 실행을 분리했습니다.

꼬리 질문: 애플리케이션도 바로 컨테이너에 넣으면 더 좋지 않나요?

> 가능하지만 현재는 로컬 개발과 핵심 처리 경계 검증에 집중한 선택입니다. 애플리케이션 이미지, secret 주입, 실행 사용자와 배포 health는 13~14단계에서 구성할 항목입니다. 지금 Compose가 있다는 이유로 배포까지 완료됐다고 설명하지 않습니다.

### 질문 2. Kafka에서 호스트와 컨테이너의 주소를 왜 나눴나요?

모범 답변:

> Kafka UI는 Compose 네트워크의 `kafka:9092`로 접근하고, 호스트의 Spring Boot는 `localhost:9092`로 접근합니다. 브로커가 클라이언트에 알려주는 주소도 각 환경에서 접근 가능해야 하므로 `advertised.listeners`에 내부와 외부 주소를 분리했습니다. EXTERNAL listener는 컨테이너의 29092에서 받고 호스트 포트 9092로 연결합니다.

꼬리 질문: 컨테이너 안에서 `localhost:9092`로 Kafka에 접속하면 되나요?

> 다른 컨테이너의 localhost는 그 컨테이너 자신입니다. Kafka UI는 서비스 이름인 `kafka`를 사용합니다. 호스트 포트만 열고 브로커가 접근 불가능한 주소를 알려주도록 두면 초기 접속 이후 통신이 실패할 수 있어 listener 설정까지 함께 확인해야 합니다.

### 질문 3. 현재 KRaft 구성은 어떤 구조이고 고가용성을 제공하나요?

모범 답변:

> 현재는 `KAFKA_PROCESS_ROLES=broker,controller`인 노드 1개를 두고, controller quorum도 `1@kafka:9093` 한 노드로 구성했습니다. 별도 ZooKeeper 컨테이너 없이 로컬 Kafka를 실행하는 구성입니다. offsets와 transaction state log의 복제 계수도 1이므로 해당 노드 장애를 다른 노드가 대신하는 고가용성 구성은 아닙니다.

꼬리 질문: 기본 partition이 3이고 Producer가 `acks=all`이면 충분하지 않나요?

> partition 수는 broker 복제본 수와 다릅니다. `acks=all`도 현재 하나뿐인 broker를 여러 개로 만들어 주지 않습니다. 로컬의 단일 노드 학습 환경이라는 한계를 밝히고, 다중 broker 장애 검증을 수행한 것처럼 말하지 않습니다.

### 질문 4. 호스트 포트와 컨테이너 포트가 다른 이유는 무엇인가요?

모범 답변:

> 개발 PC의 기존 PostgreSQL과 충돌하지 않도록 호스트는 15432, 컨테이너 내부는 표준 5432를 사용합니다. Redis도 해당 개발 PC의 Windows 예약 포트 문제 때문에 호스트를 16379로 두고 내부는 6379를 유지했습니다. 서비스 내부 설정을 바꾸기보다 개발 PC에서 사용할 공개 포트를 바꾼 것입니다.

꼬리 질문: `127.0.0.1`로 묶었으니 보안 작업은 끝났나요?

> 다른 장치로의 호스트 포트 노출을 줄인 로컬 개발 조치입니다. Kafka는 현재 PLAINTEXT이고 로컬 예제 계정도 사용하므로 이를 운영 보안으로 간주하지 않습니다. 인증·인가와 공개 배포 접근 정책은 별도로 정해야 합니다.

### 질문 5. named volume과 `restart: unless-stopped`가 무엇을 보장하나요?

모범 답변:

> PostgreSQL, Redis와 Kafka의 데이터를 컨테이너 파일시스템 밖의 named volume에 두었습니다. 그래서 일반적인 컨테이너 재생성이나 `docker compose down` 이후에도 해당 볼륨을 다시 연결할 수 있습니다. Redis는 AOF도 활성화했습니다. restart 설정은 재시작 동작을 위한 것이며 데이터 백업이나 다른 노드로의 장애 전환을 대신하지 않습니다.

꼬리 질문: 데이터를 초기화하려면 항상 `down -v`를 사용하면 되나요?

> 볼륨 삭제까지 의도한 경우에만 사용해야 합니다. 일반 종료는 `docker compose down`이고, `-v`는 저장 데이터를 함께 지우므로 기존 거래와 로컬 상태를 보존할 필요가 있는지 먼저 판단합니다. 볼륨이 있다는 사실만으로 디스크 손실에서 복구할 수 있는 것도 아닙니다.

### 질문 6. 컨테이너가 실행 중인 것과 healthy인 것은 어떻게 다른가요?

모범 답변:

> 프로세스가 실행 중이라는 사실과 서비스 요청을 받을 수 있다는 사실을 나누기 위해 healthcheck를 구성했습니다. PostgreSQL은 `pg_isready`, Redis는 `PING`, Kafka는 topic 목록 조회, Kafka UI는 health endpoint를 검사합니다. Kafka UI는 Kafka가 healthy가 된 뒤 시작하게 했고, `up --wait`를 사용하면 구성된 상태 검사를 기다릴 수 있습니다.

꼬리 질문: 이 검사들이 통과하면 실제 이체도 성공하나요?

> 아닙니다. DB readiness가 애플리케이션 계정의 전체 쿼리 성공을 보장하지 않고, Kafka topic 목록 조회가 메시지 발행부터 Settlement 완료까지 검증하지도 않습니다. 과거 기동 확인에서는 SQL·PING·broker 응답도 별도로 확인했고, 실제 이체와 offset은 뒤 단계 통합 테스트에서 검증했습니다.

### 질문 7. Compose와 Spring이 같은 `.env`를 읽으면 값이 항상 같나요?

모범 답변:

> 의도는 로컬 접속 정보를 한 파일로 관리하는 것이지만 현재 구현에는 미해결 차이가 있습니다. Compose는 dotenv 문법으로 읽고 Spring은 `optional:file:.env[.properties]`로 Java properties처럼 읽습니다. 예를 들어 따옴표로 감싼 비밀번호는 Compose에서 따옴표가 제거되지만 Spring에서는 값에 포함될 수 있어 같은 파일도 다르게 해석됩니다. 이 문제는 후속 리뷰에 기록했으며 아직 수정하거나 회귀 테스트하지 않았습니다.

꼬리 질문: 기존 프로필 테스트가 통과했다면 왜 이 문제가 남았나요?

> 테스트가 실제 `.env` 파일 대신 `withPropertyValues`로 단순 문자열을 주입하기 때문입니다. 변수명과 URL 조립은 확인하지만 파일 파서의 차이는 검사하지 않습니다. 보완할 때는 실제 파일의 따옴표·주석을 포함한 사례를 검증하고, 공통으로 허용할 문법을 제한할지 로딩 방식을 통일할지 결정해야 합니다. 현재 예제의 단순한 무따옴표 값만 보고 일반적인 dotenv 지원을 주장하지 않습니다.

### 질문 8. Compose가 있는데 통합 테스트는 왜 Testcontainers를 사용하나요?

모범 답변:

> 개발용 Compose에는 이전 실행의 데이터와 topic 상태가 남을 수 있습니다. 테스트는 Testcontainers와 `@ServiceConnection`으로 별도 인프라의 실제 주소를 받아 로컬 포트나 기존 데이터에 의존하지 않도록 했습니다. 따라서 전체 빌드에 Docker는 필요하지만 Compose를 미리 띄울 필요는 없습니다. 동일한 Spring Context를 사용하는 테스트는 Spring 관리 컨테이너를 공유합니다.

꼬리 질문: 테스트가 로컬 Compose와 완전히 같은 환경인가요?

> PostgreSQL은 같은 16.4-alpine 이미지를 사용하지만 Kafka 테스트는 `confluentinc/cp-kafka:7.6.1`, Compose는 `apache/kafka:3.9.0`을 사용합니다. 실제 메시지 계약과 offset 동작을 테스트하되 두 배포 이미지의 완전한 동등성까지 보장하지 않습니다. 이미지 일치 여부는 이후 보완 대상으로 남아 있습니다.

## 3. 검토할 대안과 선택 비용

| 선택 | 대안 | 현재 선택 이유와 비용 |
| --- | --- | --- |
| 인프라 Compose·애플리케이션 호스트 실행 | 모든 구성요소를 컨테이너에서 실행 | 로컬 코드 실행 흐름이 단순하다. 배포 이미지와 네트워크 경계는 나중에 별도 검증해야 한다. |
| 단일 Kafka KRaft 노드 | 다중 broker·controller 구성 | 로컬 자원과 설정 부담을 줄인다. 노드 장애를 견디는 가용성을 제공하지 않는다. |
| named volume | 매번 데이터 삭제 또는 호스트 디렉터리 직접 지정 | 로컬 상태를 이어서 사용하기 쉽다. 초기화와 백업 정책은 별도로 관리해야 한다. |
| Compose와 Spring의 공유 `.env` | 앱 설정 별도 관리 또는 파싱 방식 통일 | 변수 중복을 줄이려는 선택이다. 현재 파서 차이가 남아 있어 임의 dotenv 문법의 일관성은 보장하지 못한다. |
| Testcontainers 통합 테스트 | 개발용 Compose에 직접 접속하는 테스트 | 기존 데이터와 고정 포트 의존을 줄인다. Docker 준비·기동 비용과 이미지 차이는 남는다. |

이 비교는 현재 구성을 설명하기 위한 것이며 다중 노드 운영이나 대안별 성능 실험의 완료 기록이 아니다.

## 4. 과거 검증과 다른 PC의 재현 절차

[PROGRESS.md](PROGRESS.md)의 기존 기록에는 Compose 설정 검사, 네 서비스의 healthy, PostgreSQL `SELECT 1`, Redis `PONG`, Kafka broker API·KRaft quorum 확인과 Kafka UI `online`이 남아 있다. 이 문서는 그 기록을 근거로 정리했으며 **2026-09-13에 다시 실행한 결과가 아니다.**

다른 PC에서 로컬 환경을 확인하는 순서는 다음과 같다. 기존 `.env`가 있다면 보존하고, 없을 때만 [.env.example](../.env.example)을 복사한다. 현재 공유 파서 차이가 미해결이므로 예제 형식을 임의의 dotenv 문법까지 지원한다고 가정하지 않는다.

```powershell
docker version
docker compose config --quiet
docker compose up -d --wait --wait-timeout 240
docker compose ps
docker compose exec redis redis-cli ping
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

설정 검사에 성공해도 실제 연결과 이체 검증까지 끝난 것은 아니다. 애플리케이션 실행은 [README](../README.md)를 따르며 PostgreSQL 접속은 자신의 `.env`에 지정한 사용자·DB로 확인한다. 문제가 생기면 해당 서비스의 `docker compose logs <서비스명>`으로 원인을 좁힌다. 출력 공유 전에는 접속 정보나 민감값이 포함됐는지 확인한다.

일반 종료 명령은 다음과 같다.

```powershell
docker compose down
```

## 5. 현재 한계와 다음 개선

- 모두 단일 로컬 인스턴스이며 장애 전환과 backup/restore 검증을 제공하지 않는다.
- 공유 `.env` 파일의 dotenv·Java properties 해석 차이는 미해결이다. 실제 파일 기반 검증과 정책 선택이 필요하다.
- Redis 컨테이너는 준비되어 있지만 애플리케이션의 Sliding Window FDS는 아직 구현하지 않았다.
- Kafka topic의 로컬·운영 사전 프로비저닝 방식은 미구성이고, 애플리케이션 Consumer도 기본 비활성화다. broker healthy와 이체 처리 활성화를 구분한다.
- Kafka 테스트·Compose 이미지가 다르고 로컬 포트 제한은 운영 보안을 대신하지 않는다.

## 6. 1~2분 설명 예시

> 2단계에서는 PostgreSQL, Redis, Kafka KRaft와 Kafka UI를 Docker Compose로 구성했습니다. 개발 PC마다 설치 버전과 포트가 달라지는 문제를 줄이려고 이미지 태그, named volume과 healthcheck를 저장소에 기록했습니다. 애플리케이션은 호스트에서 실행하므로 Kafka는 내부의 kafka:9092와 호스트의 localhost:9092를 구분했고, 브로커가 알려 주는 advertised listener도 각각 맞췄습니다.
>
> PostgreSQL과 Redis의 호스트 포트는 기존 설치나 Windows 예약 포트와 충돌하지 않도록 바꾸고, 공개 포트는 loopback으로 제한했습니다. named volume으로 일반적인 재기동 사이에 데이터를 유지하지만 이를 백업이나 고가용성이라고 설명하지는 않습니다. 특히 Kafka는 broker와 controller를 겸하는 단일 노드이므로 장애 전환을 제공하지 않습니다.
>
> 로컬 환경의 기동과 연결은 진행 문서에 검증 기록을 남겼고, 업무 통합 테스트는 개발 데이터에 의존하지 않도록 Testcontainers로 분리했습니다. 한편 공유 .env를 Compose와 Spring이 서로 다른 문법으로 읽는 문제가 후속 리뷰에서 확인됐습니다. 기존 테스트는 파일 대신 값을 주입했기 때문에 이 차이를 검증하지 못했습니다. 따라서 현재의 실행 예제와 확인한 범위는 설명하되 모든 dotenv 문법이나 배포 환경까지 지원한다고 주장하지 않고, 실제 파일 기반 회귀 검증을 다음 보완으로 남겼습니다.
