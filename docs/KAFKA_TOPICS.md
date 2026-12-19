# Kafka Topic 준비와 운영 사전 점검

## 현재 상태

8-5 스크립트의 실제 로컬 Topic 생성·반복·CheckOnly·auto-create=false 확인을 완료했다. V3 보호 보완 후 전체 353개 테스트도 통과했다. 상세 결과는 PROGRESS를 따른다. Consumer는 기본 false를 유지하며, 실제 실행 환경의 준비를 확인한 뒤 명시적으로 활성화한다.

실제 실행 전에는 구버전 Consumer와 진행 중 DB 트랜잭션을 종료하고 V3 적용·원본/DLT 설정·기존 offset을 확인한다. 실행할 때 `APP_KAFKA_CONSUMER_TRANSFER_COMMAND_ENABLED=true`를 지정한다. 이번 검증은 로컬 DB 마이그레이션이나 앱 실행을 대신하지 않는다. readiness UP만으로 Listener 정상 여부를 판단하지 않는다.

## 로컬 계약

| Topic | Partitions | Replication factor | cleanup.policy | retention.ms | retention.bytes |
| --- | --- | --- | --- | --- | --- |
| transfer-command | 3 | 1 | delete | 604800000 (7일) | -1 |
| transfer-command-dlt | 3 | 1 | delete | 1209600000 (14일) | -1 |

보존 설정은 Topic별로 명시한다. retention.bytes=-1은 크기 기준 조기 삭제를 사용하지 않는다는 뜻이며 디스크 용량을 보장하지 않는다. 기간은 Kafka의 시간 기반 보존 설정이지 생성 후 정확히 그 기간 동안 모든 메시지가 남는다는 보장이 아니다. 삭제는 segment·timestamp 등의 동작에 영향을 받는다. 로컬 단일 broker·복제 1은 고가용성을 제공하지 않는다.

## 로컬 실행 절차 — 단계 종료 검증 때 사용

프로젝트 루트의 기존 `.env`를 유지한다. 없을 때만 `.env.example`을 복사하고 Docker Desktop을 준비한다. 아래 명령은 2026-09-24 종료 검증에서 실행했다.

```powershell
docker compose up -d --wait kafka
.\scripts\Initialize-KafkaTopics.ps1
.\scripts\Initialize-KafkaTopics.ps1 -CheckOnly
```

Compose에 `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`를 추가했다. 이미 실행 중인 broker에는 파일 수정만으로 반영되지 않으며 위 `up`에서 설정 변경에 따른 재생성이 필요할 수 있다. Kafka volume은 유지하고 `down -v`는 사용하지 않는다. 이 스크립트는 broker 시작·재시작을 하지 않는다.

스크립트는 저장소 위치를 기준으로 Compose 파일을 고정하고 `kafka` 컨테이너 안의 Kafka 3.9 CLI로 내부 주소 `kafka:9092`에 접근한다. 호스트 포트 변경에 영향을 받지 않으며 `.env` 값을 출력하거나 변경하지 않는다. PowerShell 5.1 이상 또는 PowerShell 7에서 사용한다. Linux/macOS에서는 PowerShell 7 설치 후 `pwsh -File ./scripts/Initialize-KafkaTopics.ps1`로 실행한다.

동작:

1. Topic 목록을 조회한다. Docker·접속·권한 실패는 즉시 중단한다.
2. 이미 있는 대상 Topic을 모두 확인한다. 파티션·복제 수와 명시적 Topic 설정이 계약과 다르면 중단한다.
3. 일반 실행은 없는 Topic만 생성한다. 동시에 누군가 생성했을 가능성을 고려해 `--if-not-exists`를 사용한다.
4. 두 Topic 설정을 다시 확인한다. `-CheckOnly`는 조회만 하고 누락 또는 불일치 시 실패한다.

스크립트는 삭제·설정 변경·파티션 증설을 하지 않는다. 기본값이 같아도 Topic별 명시적 설정이 없으면 불일치로 처리한다. 두 Topic 생성은 원자적이지 않으므로 중간 실패 시 하나만 생성될 수 있다. 원인 조치 후 재실행하면 기존 Topic은 확인하고 없는 것만 생성한다.

## 기존 Topic이 다를 때

자동으로 수정하거나 삭제 후 재생성하지 않는다. 현재 데이터·Consumer offset·원본 식별자별 감사 기록을 먼저 확인하고, 변경 범위와 영향을 합의한 뒤 별도 관리 작업을 수행한다.

- 파티션 수 변경은 key의 분배와 처리 순서에 영향을 줄 수 있다. 스크립트로 자동 증설하지 않는다.
- 보존 기간 단축·크기 제한·cleanup 변경은 기존 데이터 삭제에 영향을 줄 수 있다.
- 같은 이름으로 Topic을 삭제·재생성하면 처리 전 메시지와 DLT 기록이 사라진다.
  - 예전에는 처리 기록과 감사의 `(group, topic, partition, offset)` 식별자가 새 메시지와 충돌해, 새 이체가 건너뛰어질 수도 있었다.
  - 2026-12-19부터는 식별자에 Kafka TopicId가 들어가 충돌하지 않는다([설계 결정](DECISIONS.md#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)).
  - 그래도 재생성은 위 확인과 합의를 거친 관리 작업으로만 한다.
- 오류를 피하려고 `docker compose down -v`로 전체 데이터를 지우거나 offset을 건너뛰지 않는다.

## 운영 배포 전 체크리스트

로컬 스크립트를 운영 클러스터 관리 도구로 사용하지 않는다. 배포 담당자가 인증된 관리 경로로 준비하고 결과를 기록한다.

- 실제 애플리케이션 설정의 Topic 이름과 일치하는 원본·DLT를 사전에 생성한다. 암묵적인 auto-create에 의존하지 않는다.
- 원본 파티션 수와 key 전략을 확정하고 DLT 파티션 수를 원본 이상으로 구성한다. 로컬의 3/복제 1을 운영 가용성 보장으로 설명하지 않는다. 운영 복제 수·min ISR는 broker 수와 장애 허용 목표에 맞춰 결정한다.
- 보존 기간·cleanup·크기 제한·디스크 예산을 승인한다. 7일/14일은 초기 로컬 정책이며 운영 데이터 보존 요건을 대신하지 않는다.
- DLT 원문에 민감정보가 포함될 수 있으므로 접근 권한을 제한한다. 애플리케이션·운영자의 읽기/쓰기/Consumer group 권한을 분리해 검토하고 비밀값을 Git이나 일반 로그에 남기지 않는다.
- Topic 설정·리더/ISR 상태를 확인하고 배포 증거를 남긴다. 스크립트의 설정 일치만으로 broker 정상성·종단간 복구·실제 보존을 검증했다고 보지 않는다.
- 8단계 전체 테스트와 복구 인수 기준 확인 후 Consumer 활성화를 판단한다. readiness UP 외에 Listener 상태·group offset/lag·감사 표식·DLT를 확인한다.

## 빠른 스크립트 검증

```powershell
.\scripts\Test-KafkaTopicProvisioning.ps1
```

Docker 명령을 로컬 함수로 대체한다. 신규 생성·반복 실행·조회 전용·누락·보존 설정 불일치·파티션 불일치·명령 실패를 확인하며 실제 Docker/Kafka를 실행하지 않는다. 2026-09-24에 7개 대역 시나리오를 재확인했고, 별도로 실제 CLI 생성/반복/조회 동작도 확인했다. 기존 데이터가 있는 Topic의 변경은 시도하지 않았으며, 실제 두 Topic의 6개 파티션 end offset은 생성 후와 재실행 후 모두 0이었다. 실제 메시지를 넣은 상태의 보존 시험과 구분한다.

근거: [Kafka 3.9 Topic 생성·변경 운영 안내](https://kafka.apache.org/39/operations/basic-kafka-operations/), [Kafka 3.9 Topic 설정](https://kafka.apache.org/39/configuration/topic-level-configs/).
