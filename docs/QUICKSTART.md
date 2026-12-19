# 한 줄 실행 (Docker Compose 빠른 시작)

2026-12-19 추가. **상태: 같은 날 이 PC(Windows 11, Docker Desktop 29.6.2, Compose v5.3.1)에서 실제로 띄워 확인했다.** 확인한 것은 기동, 인증, 이체, 중복 요청, FDS 경고, 재시작 뒤 데이터 유지다. 결과는 [진행 기록](PROGRESS.md)에 있다. 다른 OS와 ARM 환경은 확인하지 않았다.

Docker만 있으면 앱·PostgreSQL·Redis·Kafka를 한 번에 띄우고, 이체와 FDS 처리가 켜진 웹 데모를 연다. Java·Gradle·`.env`는 필요 없다. 개발용 실행([README](../README.md#직접-실행하기)의 Java 21 경로)과는 별개다.

## 실행

저장소 루트에서 실행한다.

```powershell
docker compose -f compose.quickstart.yml up -d --wait
```

첫 실행은 이미지 빌드(컨테이너 안에서 Gradle 의존성 다운로드 포함) 때문에 오래 걸린다. 이 PC에서는 기반 이미지가 이미 받아져 있는 상태로 109초(그중 Gradle 빌드 69초)였고, 이후 실행은 35초 안팎이었다. 같은 날 최종 설정으로 빈 볼륨에서 다시 띄웠을 때는 이미지 재빌드를 포함해 175초였다. 기반 이미지를 처음 받는 PC는 더 걸린다. 명령이 끝나면 앱이 `/actuator/health`에서 `UP`을 돌려준 상태다.

OPERATOR 토큰을 클립보드에 복사한다. 토큰은 화면에 출력되지 않는다.

```powershell
docker compose -f compose.quickstart.yml run --rm --no-deps --entrypoint cat credentials /credentials/operator.token | Set-Clipboard
```

[로컬 데모 화면](http://127.0.0.1:8080/demo/index.html)을 열고 토큰 칸에 붙여넣은 뒤 **연결하기**를 누른다. 조회만 하는 READER 토큰은 같은 명령에서 `operator.token`을 `reader.token`으로 바꾼다. PowerShell이 아니면 `| Set-Clipboard`를 빼고 쓴다. 이때는 토큰이 터미널에 보인다. Git Bash는 `/credentials/...`를 Windows 경로로 바꿔 버리므로 명령 앞에 `MSYS_NO_PATHCONV=1 `을 붙인다.

이후 시나리오(계좌 생성, 이체, 중복 요청, 잔액 부족, FDS 경고)는 [로컬 웹 데모 테스트 가이드](LOCAL_DEMO_TEST_GUIDE.md) 3~10절과 같다. 그 가이드에서 개발용 실행에 묶인 부분만 아래처럼 바꾼다.

| 가이드 | 빠른 시작에서 |
|---|---|
| 1절 서버 준비·실행 | 건너뛴다. 위 `up` 명령이 대신한다 |
| 2절, 7-2절 토큰 파일 복사 | 위 `run ... cat` 명령을 쓴다 |
| 8절 선택 SQL | `docker compose -f compose.quickstart.yml exec postgres psql -X -U fds_quickstart -d fds_quickstart -c "<가이드의 SELECT 문>"` |
| 11절 재시작, 14절 종료 | 아래 [끄기와 초기화](#끄기와-초기화)의 `down`과 위 `up` 명령을 쓴다 |

## 구성

| 서비스 | 역할 | 끝나는 시점 |
|---|---|---|
| `credentials` | READER·OPERATOR 토큰과 DB 비밀번호를 처음 한 번 무작위로 만들고, 앱과 PostgreSQL이 읽을 파일(토큰 SHA-256, DB 비밀번호)을 만든다 | 끝나고 종료 (한 번 실행) |
| `postgres`, `redis`, `kafka` | 저장소와 메시지 브로커. 호스트 포트를 열지 않는다 | 계속 실행 |
| `kafka-topics` | `transfer-command`, `transfer-command-dlt`를 파티션 3개로 만들고 6개 파티션을 확인한다. 보존 설정은 [토픽 초기화 스크립트](../scripts/Initialize-KafkaTopics.ps1)와 같다 | 끝나고 종료 (한 번 실행) |
| `app` | 소스에서 빌드한 앱. prod 프로필, 이체 Consumer·FDS 집계·FDS 자동 복구 켬. Slack 알림과 수동 복구는 끔 | 계속 실행, `127.0.0.1:8080`만 공개 |

앱은 두 한 번 실행 서비스가 성공하고 저장소들이 healthy가 된 뒤에 시작한다. 앱 컨테이너는 [격리 이미지 실행](CONTAINER_RUN.md)과 같은 non-root·읽기 전용 루트·capability 제거 설정을 쓴다.

## 기존 환경과 분리

- Compose 프로젝트 이름이 `fds-quickstart`라서 컨테이너·네트워크·볼륨이 모두 따로 생긴다. 개발용 `docker-compose.yml`의 데이터, 이미지 스모크(`fds-image-smoke`), 배포(`fds-demo`)를 건드리지 않는다.
- 저장소 컨테이너는 호스트 포트를 열지 않는다. 개발용 인프라(15432·16379·9092·8081)와 동시에 켜도 충돌하지 않는다.
- 호스트 포트는 앱의 8080 하나다. 개발용 `bootRun`이나 다른 프로그램이 8080을 쓰고 있으면 `$env:FDS_QUICKSTART_HTTP_PORT = '18081'`처럼 바꾼 뒤 실행하고, 화면 주소의 포트도 바꾼다.
- 이 분리는 같은 PC의 다른 Compose 프로젝트와 섞이지 않게 하는 것이다. 호스트나 Docker 관리자에 대한 보안 경계가 아니다.

## 토큰과 비밀번호

- 기본 비밀번호나 고정 토큰은 없다. 처음 실행할 때 32바이트 난수(64자리 16진수)로 만든다.
- 원래 토큰과 DB 비밀번호는 `quickstart-credentials` 볼륨에만 있고, 이 볼륨은 `credentials` 서비스만 붙인다. 앱은 `quickstart-secrets` 볼륨에서 토큰의 SHA-256과 DB 비밀번호만 읽는다(Spring `configtree`, 배포 Compose와 같은 방식).
- 다시 실행하면 기존 값을 재사용한다. 파일 형식이 잘못됐으면 덮어쓰지 않고 실패한다.
- 토큰은 채팅·스크린샷·Git에 넣지 않는다.

## 끄기와 초기화

데이터를 남기고 끈다. 다음 `up`에서 같은 토큰과 데이터로 다시 뜬다.

```powershell
docker compose -f compose.quickstart.yml down
```

빠른 시작의 데이터와 토큰을 모두 지우려면 `down -v`를 쓴다. `-f compose.quickstart.yml`이 붙어 있으므로 `fds-quickstart` 프로젝트의 볼륨만 지운다. 개발용 `docker-compose.yml`에서는 이 옵션을 쓰지 않는다.

```powershell
docker compose -f compose.quickstart.yml down -v
```

볼륨 하나만 따로 지우지 않는다. 초기화는 위의 `down -v`로 한꺼번에 한다.

- `quickstart-credentials`만 지우면 새 DB 비밀번호가 기존 PostgreSQL 데이터와 맞지 않아, 앱이 DB에 연결하지 못한다.
- `kafka-data`만 지우면 아직 처리하지 않은 메시지와 DLT 기록이 사라진다. DB의 거래와 감사는 남으므로 둘이 서로 맞지 않게 된다.
  - 예전에는 더 조용한 문제도 있었다. Kafka가 offset을 0부터 다시 세면, 새 메시지가 예전 처리 기록과 번호가 겹쳐 이미 처리한 것으로 건너뛰어졌다. 2026-12-19 시험에서 실제로 확인했다.
  - 같은 날 처리 기록 키에 Kafka TopicId를 넣어 이 겹침은 고쳤다([설계 결정](DECISIONS.md#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)).

## 구성에서 주의한 점

- **Kafka 데이터 위치:** `apache/kafka` 이미지는 환경변수로 설정할 때 `KAFKA_LOG_DIRS`가 없으면 컨테이너 안 `/tmp/kafka-logs`에 쓴다. 이 경우 볼륨을 붙여 두어도 `down` 때 토픽과 메시지가 사라진다. 이미지가 Kafka 사용자 소유로 만들어 둔 데이터 경로 `/var/lib/kafka/data`를 로그 위치로 정하고, 그곳에 볼륨을 붙였다. 이미지에 없는 경로(예: `/tmp/kraft-combined-logs`)에 볼륨을 붙이면 root 소유로 생겨서 Kafka가 쓰지 못한다.
- **익명 볼륨:** Redis와 Kafka 이미지는 `VOLUME`을 선언한다. 그 경로에 아무것도 붙이지 않으면 컨테이너를 만들 때마다 익명 볼륨이 생기고 `down` 뒤에도 남는다. 그래서 쓰지 않는 경로에는 tmpfs를 붙였다.

## 문제 해결

- **상태 확인:** `docker compose -f compose.quickstart.yml ps -a`. 한 번 실행 서비스는 `Exited (0)`이 정상이다.
- **로그:** `docker compose -f compose.quickstart.yml logs app` (또는 `credentials`, `kafka-topics`). 로그에는 토큰과 비밀번호가 나오지 않는다.
- **이미지 빌드 실패:** 컨테이너 안의 Gradle이 Maven Central에서 일시적인 429·5xx를 받으면 빌드가 실패할 수 있다. 잠시 뒤 같은 명령을 다시 실행한다. CI는 이 문제를 [테스트한 JAR 사용](IMAGE_CI.md#테스트한-jar-사용--2026-12-19-변경)으로 피하지만, 빠른 시작은 소스에서 빌드한다.

## 보장하지 않는 것

- 운영 배포 구성이 아니다. TLS·백업·모니터링이 없고, Kafka와 PostgreSQL은 단일 노드다.
- 이미지와 기반 이미지는 `linux/amd64`로 고정되어 있다. Apple Silicon 같은 ARM 환경에서는 에뮬레이션으로 느리게 돌 수 있다.
- Slack 알림과 FDS 수동 복구는 끈다. 켜는 방법은 [Slack 알림](SLACK_NOTIFICATION.md)과 [FDS 수동 복구](FDS_MANUAL_RECOVERY.md)를 따른다.
- 토픽이 이미 있으면 다시 만들지 않는다. 빠른 시작 프로젝트에서는 `kafka-topics`만 토픽을 만들므로 다른 설정의 토픽이 생길 경로는 없지만, 기존 토픽의 보존 설정까지 다시 검사하지는 않는다.
