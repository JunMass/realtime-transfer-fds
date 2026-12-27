# 설계 결정

## 정산 INSERT에서 완료 시각 확정 — 2026-12-26

[신규 거래 저장](../src/main/java/com/example/realtime/transfer/repository/AccountTransferRepository.java)은 잠금과 중복 재확인 후 같은 정산 트랜잭션에서 실행한다. PostgreSQL의 `INSERT ... SELECT ... RETURNING *`가 하위 쿼리의 `clock_timestamp()` 한 값을 생성·완료·초기 수정 시각에 사용한다. 반환된 행을 AccountTransfer로 매핑해 DB가 정한 ID와 완료 시각을 이벤트에 담는다. 이전의 독립 시각 조회는 제거했다. 기존 행이나 컬럼 기본값을 바꾸는 마이그레이션은 없다.

이 메서드는 활성 트랜잭션이 필요하며 결과 행을 받아야 하므로 변경 건수만 반환하는 @Modifying을 사용하지 않는다. 네이티브 INSERT는 @PrePersist를 거치지 않는다. 검증된 TransferCommand를 사용해 COMPLETED와 PENDING을 명시하고 시도 횟수 0과 수동 복구 미사용은 스키마 기본값으로 둔다. 새 필수 필드나 저장 전 검증을 추가할 때 이 경로도 검토한다. 충돌은 무시하지 않고 기존 UNIQUE 위반 분류와 롤백 경로에 맡긴다.

## 이체 완료와 FDS 선점의 시계 통일 — 2026-12-26

- 정산에서 JVM의 `Instant.now()`를 저장하면 앱이 DB보다 앞설 때 정상적으로 커밋한 거래도 FDS 선점 시 미래 거래로 거부될 수 있다. 앱만 30초 앞당긴 통합 테스트로 수정 전 실패를 재현했다. 이전 장애 당시의 정확한 시계 차이나 시계가 달라진 원인은 알 수 없다.
- 신규 이체는 계좌 잠금과 중복 재확인, 출금·입금을 거친 뒤 같은 정산 트랜잭션의 PostgreSQL `clock_timestamp()`로 완료 시각을 결정한다. 트랜잭션 시작 시각을 반환하는 `CURRENT_TIMESTAMP`는 잠금 대기 시간을 반영하지 못한다. 이 값은 커밋 직전의 업무 시각이며 실제 WAL 커밋 시각과 다를 수 있다.
- 처음에는 정상 신규 정산마다 시각 조회를 한 번 추가했고 이후 INSERT로 통합했다. DB 시각을 얻지 못하면 정산이 롤백된다. 완료 상태로 처음 저장할 때 생성·초기 수정 시각도 이 값으로 맞춘다. 기존 행을 갱신하거나 미래 이벤트 허용 구간을 추가하지 않는다. Redis의 별도 검증과 DB의 미래 시각 거부는 유지한다.

## 재전송 결과, FDS 누락, Kafka 재시작 한도 보완 — 2026-12-26

- **재전송** 같은 requestId에 대한 실패 감사에는 접수별 식별자가 없다. 세션에서 재전송을 시도한 뒤에는 기존 MESSAGE 실패를 이번 접수의 확정 결과로 표시하지 않고 GET만 제한적으로 반복한다. 페이지를 다시 열면 세션 정보는 사라진다. 시도별 접수 이력을 영속화하는 변경은 하지 않았다.
- **집계** Redis의 관측 기간이 길어도 중간 거래가 지연될 수 있다. 한 번의 제한된 PostgreSQL 조회로 현재 거래와 창 안의 ID를 확인한다. 집합이 다르면 그 조회 결과에 기존 규칙별 창과 소수 연산을 적용한다. Redis를 덮어쓰거나 이미 완료된 과거 경고를 수정하지 않는다. 긴 이력에도 DB 읽기 비용이 생기며 커밋 전 거래는 볼 수 없다. 재시도 가능 시각은 허용 지연 기한 이내로만 저장한다.
- **리스너** 다른 파티션이 먼저 성공해도 중단된 파티션이 해결되었다고 볼 수 없다. 현재 단일 리스너와 한 번에 한 레코드인 구성에서, 기록된 모든 토픽·파티션별 중단 offset까지 ACK가 돌아온 뒤 재시작 예산을 초기화한다. 메시지 자체를 보관하지 않는다. 특정 레코드가 없는 장애만 발생했다면 기존처럼 다음 ACK에서 초기화한다.
- **입력과 로그** 금액·계좌번호·UUID의 자동 변환을 제한한다. 숫자 문자열을 보내던 클라이언트는 JSON 숫자를 보내야 한다. API와 커밋 후 리스너에서 예외 원문 대신 예외 유형을 남긴다. 라이브러리 전체에 적용되는 로그 필터는 아니다.

## FDS 이력 대조와 복구 조회의 인덱스를 쿼리 모양에 맞춘다 — 2026-12-19

`account_transfer`를 읽는 FDS 조회 두 개가 데이터가 쌓일수록 느려지는 인덱스를 쓰고 있었다.

- **이력 대조**([짧은 Redis 이력의 DB 대조](#fds-짧은-redis-이력의-db-대조-확인--2026-12-16)): "한 출금 계좌의 최근 10분 완료 거래"를 묻는다. 인덱스는 `source_account_id` 하나뿐이라, 그 계좌의 이체를 모두 읽은 뒤 시간으로 걸렀다. 거래가 많은 계좌일수록 비용이 계좌의 전체 이력에 비례했다.
- **복구 후보 조회**(`FdsRecoveryCandidates`): 인덱스 `(status, fds_status, fds_attempt_count)`는 FAILED 아래에 재시도가 끝난 실패 행까지 모두 갖고 있었다. 스캔마다 그 행을 읽고 버렸고, 결과를 `completed_at` 순으로 다시 정렬했다. `fds_attempt_count`는 어떤 조회도 조건으로 쓰지 않는다.

**선택:** V8이 두 인덱스를 바꾼다.
- **이력 대조:** `(source_account_id, completed_at)`. 계좌를 찾은 뒤 시간 범위만 읽는다. 앞 열이 같으므로 출금 계좌만으로 찾는 조회도 이 인덱스를 쓴다. 그래서 예전 단일 열 인덱스는 지웠다.
- **복구:** `(completed_at, id)` 부분 인덱스. FDS 작업이 남은 행(PENDING, PROCESSING, 재시도 시각이 있는 FAILED)만 넣는다. 끝난 행은 들어가지 않으므로 이력이 쌓여도 크기가 거의 그대로다. 열 순서가 조회의 정렬 순서와 같아서, 기한이 된 행을 오래된 순으로 읽다가 LIMIT에서 멈춘다. `/actuator/info`의 FDS 미처리 수 조회도 같은 인덱스를 쓴다.
- **부분 인덱스 조건:** 복구 조회의 세 조건이 각각 인덱스 조건의 한 갈래에 들어가야 PostgreSQL이 이 인덱스를 고른다. 재시도 갈래에는 조회에 이미 있는 `fds_next_retry_at IS NOT NULL`을 그대로 썼다. 조회를 바꿔 이 관계가 깨지면 `FdsLookupIndexIntegrationTest`의 실행 계획 검사가 실패한다.
- **열에 넣지 않은 것:** 이력 인덱스에 `status`는 넣지 않았다. 창 안의 행은 몇 건뿐이라 힙에서 거르는 비용이 작다. 부분 인덱스(`WHERE status = 'COMPLETED'`)로 만들면 출금 계좌만으로 찾는 용도를 잃는다.

검토한 대안:

- **그대로 두기:** 측정 데이터에서 복구 조회는 이미 4.6 ms였다. 그러나 두 조회 모두 비용이 쌓인 이력(계좌별 이체 수, 끝난 실패 수)에 비례한다. 이력 대조는 이체 처리 경로 안에서 돈다.
- **새 인덱스만 추가하고 예전 것도 두기:** 아무 조회도 쓰지 않는 인덱스가 쓰기 비용과 공간만 늘린다.
- **상태별 부분 인덱스 세 개:** 각 조건에 딱 맞는다. 그러나 세 결과를 합쳐 다시 정렬해야 해서, 정렬 순서대로 읽다가 멈추는 하나짜리보다 일이 많다.
- **`CREATE INDEX CONCURRENTLY`:** 쓰기를 막지 않는다. 그러나 트랜잭션 안에서 실행할 수 없어 Flyway 비트랜잭션 마이그레이션이 필요하고, 실패하면 INVALID 인덱스가 남아 손으로 치워야 한다. 지금 배포는 V7처럼 Consumer를 멈춘 뒤 마이그레이션하고, 측정한 200만 건에서 3초였다.

검증은 [진행 기록](PROGRESS.md#fds-조회-인덱스-정비--2026-12-19)에 있다. 같은 합성 데이터에서 이력 대조(이체 20만 건 계좌)는 85 ms에서 0.2 ms로, 복구 조회는 4.6 ms에서 0.08 ms로 줄었다. 인덱스를 끈 결과와 켠 결과의 행 목록은 같았다.

보장하지 않는 범위:

- 측정은 합성 데이터 한 번이다. 실제 운영 분포와 동시 부하에서 같은 수치가 나온다는 뜻은 아니다.
- 이력 인덱스는 16 MB에서 60 MB로 커졌다(200만 건). 이체 완료 쓰기 비용이 얼마나 늘었는지는 측정하지 않았다.
- `CREATE INDEX`는 생성하는 동안 이 테이블 쓰기를 막는다. 큰 테이블에서는 마이그레이션 전에 `CONCURRENTLY`로 따로 만들어야 한다.
- 끝난 FAILED 행은 `fds_next_retry_at`이 비어 있어야 인덱스에서 빠진다. 지금 코드(`AccountTransfer`, `FdsStateService`)는 재시도하지 않는 실패에서 이 값을 지운다. 값을 남기는 경로가 생기면 인덱스가 커지지만 조회 결과는 달라지지 않는다.

## 알 수 없는 오류로 멈춘 정산 리스너를 몇 번만 자동으로 다시 켠다 — 2026-12-19

분류되지 않은 오류가 나면 정산 리스너는 메시지를 ACK하지 않고 멈춘다([8단계 실패 정책](#실패-이관offset과-중간-장애)). 메시지를 건너뛰지 않는다는 점에서 이 원칙은 맞다. 다만 지금까지는 멈춘 뒤 앱을 재시작해야만 다시 돌았다. DB나 broker가 잠깐 끊겼다가 돌아온 경우에도 같았고, 멈췄다는 사실은 readiness DOWN으로만 드러났다.

**선택:** 정지는 그대로 두고, 정지 뒤에 정해진 간격으로 몇 번만 자동으로 다시 켠다.
- **간격:** `app.kafka.consumer.transfer-command.restart-delays`의 간격을 차례로 쓴다. 기본값은 30초, 2분, 10분이다.
- **다시 켜면:** ACK하지 않은 같은 메시지가 다시 들어온다. 처리할지는 기존 멱등 경로(처리 기록, requestId, 실패·DLT 감사 표식)가 정한다. 재시작 코드가 따로 판단하지 않는다.
- **초기화:** 메시지가 하나라도 ACK되면 원인이 사라진 것으로 보고 횟수를 0으로 돌린다.
- **소진:** 횟수를 다 쓰면 전처럼 멈춘 채 운영자를 기다린다. 빈 값으로 두면 자동 재시작을 끄고 이전 정책으로 돌아간다.
- **재시작 대상:** 오류 처리기(`RestartingContainerStoppingErrorHandler`)를 거친 정지만 다시 켠다. 운영자가 멈췄거나 앱이 종료되는 경우는 다시 켜지 않는다. 아직 덜 멈춘 컨테이너는 1초 뒤 다시 확인하고, 이때는 횟수를 쓰지 않는다.
- **상태 표시:** 인증된 info의 `transferConsumer.restart`에 상태·사용 횟수·한도·다음 재시작 시각이 나온다([운영 상태](OPERATIONS_HEALTH.md#정산-리스너)). 멈춰 있는 동안 readiness는 계속 DOWN이다.
- **로그:** 예외 메시지에는 SQL이나 레코드 내용이 들어갈 수 있어서 예외 클래스 이름만 남긴다.

검토한 대안:

- **지금처럼 수동 재시작만:** 가장 보수적이다. 그러나 몇 초짜리 장애에도 사람이 앱을 다시 켤 때까지 모든 이체가 멈춘다.
- **Spring Kafka `DefaultErrorHandler`로 같은 레코드를 계속 재시도:** 컨테이너가 계속 RUNNING이라 readiness가 문제를 숨긴다. 재시도를 다 쓰면 recoverer가 offset을 넘기는 것이 기본이어서, 넘기지 않도록 따로 막아야 한다. 처리기 안의 재시도·120초 예산과도 겹친다.
- **모르는 오류도 DLT로 보내고 넘어가기:** DB 장애처럼 모든 메시지에 영향을 주는 원인이면 정상 이체가 전부 DLT로 간다. 결과를 모르는 경우를 실패로 확정할 수도 없다.
- **외부 감시자가 앱을 다시 띄우기(Kubernetes liveness 등):** 지금 배포 범위(단일 Compose/EC2)에 없다. 앱 전체를 다시 켜면 API도 함께 끊긴다.
- **무한 재시작:** 계속되는 원인(스키마 불일치, 코드 결함)에서 같은 실패와 로그가 끝없이 반복된다. 언젠가는 사람이 봐야 하므로 횟수를 제한했다.

검증은 [진행 기록](PROGRESS.md#정산-리스너-자동-재시작-추가--2026-12-19)에 있다. 같은 DB 장애에서 고치기 전 코드는 DB가 돌아온 뒤에도 멈춰 있었고, 고친 코드는 30초 뒤 스스로 다시 켜져 밀린 이체를 처리했다.

보장하지 않는 범위:

- 원인이 계속되면 재시작할 때마다 같은 메시지를 다시 처리한다. DLT 발행은 됐지만 확인 감사를 쓰지 못한 경우처럼 이미 허용한 중복은 재시작 횟수만큼 늘 수 있다(DLT 복사본 중복). 잔액은 requestId 멱등성으로 두 번 바뀌지 않는다.
- 슬랙 같은 외부 알림과 메트릭은 아직 없다. 상태는 info·readiness·로그로만 본다.
- 횟수와 상태는 프로세스 메모리에만 있다. 앱을 재시작하면 0부터 다시 센다.
- 소진 뒤 리스너만 다시 켜는 API는 없다. 지금은 원인을 고친 뒤 앱을 재시작한다.

## 메시지 처리 기록 키에 Kafka TopicId를 넣는다 — 2026-12-19

이체 메시지 처리 기록(`transfer_message_state`)과 메시지 감사(`audit_log`)는 컨슈머 그룹·토픽·파티션·offset을 키로 썼다. 토픽을 지우고 다시 만들거나 Kafka 데이터만 사라지면, 새 토픽은 offset을 0부터 다시 쓴다. 새 메시지가 예전 기록과 겹치면 정산은 이미 처리한 메시지로 보고 넘어가 ACK했다. 이체는 202로 접수되지만 처리되지 않았다. [빠른 시작 시험](PROGRESS.md#한-줄-실행-추가--2026-12-19)에서 실제로 겪었다. [2026-09 실패 식별자 결정](#실패-저장-위치와-식별자)은 "그 운영이 필요하면 클러스터·topic 세대 식별자를 확장한다"고 미뤄 두었다.

**선택:** Kafka가 토픽마다 주는 TopicId(KIP-516)를 키에 넣었다. 같은 이름으로 다시 만든 토픽은 새 TopicId를 받는다.
- **저장:** V7이 두 테이블에 `source_topic_id`를 추가하고, 기본키와 감사 유일 제약에 넣었다. 값은 `kafka-topics --describe`가 보여 주는 22자 base64 형식이라, 운영자가 그대로 대조할 수 있다.
- **조회:** `ConsumerRecord`에는 TopicId가 없다. `KafkaTopicIds`가 `KafkaAdmin.describeTopics`로 broker에 묻고 결과를 캐시한다. 정산 컨테이너의 리밸런스 리스너로 등록해서, 파티션이 할당될 때마다 캐시를 비운다. 재시작이나 리밸런스 뒤에는 다시 묻는다.
- **재확인:** 처리 기록이 이미 있는 메시지를 만나면 TopicId를 broker에 다시 묻는다. 기록이 있다는 것은 재전달이거나, 다시 만든 토픽의 offset이 예전 기록과 겹친 경우다. 둘은 broker만 구분할 수 있다. 재전달은 드물어서 추가 조회 비용이 작다.
- **조회 실패:** 처리 기록을 만들기 전에 예외로 멈추고 원본을 ACK하지 않는다. "모르는 오류는 offset을 넘기지 않고 정지한다"는 기존 원칙과 같다.
- **예전 행:** V7 전 행에는 Kafka 예약 ID `AAAAAAAAAAAAAAAAAAAAAA`(0)를 넣는다. broker는 이 ID를 토픽에 주지 않으므로 새 메시지와 겹치지 않는다. 기록은 이력으로 남는다.

검토한 대안:

- **Kafka 클러스터 ID:** 클러스터를 통째로 새로 만든 경우는 구분한다. 그러나 같은 클러스터 안에서 토픽만 다시 만들면 클러스터 ID는 그대로라 막지 못한다.
- **requestId를 키로:** 업무 키라 Kafka 세대와 무관하다. 그러나 해석할 수 없는 메시지(INVALID_MESSAGE)에는 requestId가 없다. 메시지 단위 실패 기록과 DLT 처리도 메시지 좌표를 기준으로 짜여 있다.
- **메시지 내용 해시나 타임스탬프를 키에 추가:** 같은 offset의 다른 메시지를 대개 구분한다. 그러나 같은 내용을 다시 보내면 겹칠 수 있고, Kafka가 보장하는 식별자가 아니다.
- **운영 규칙만 두기(토픽 재생성·Kafka 볼륨 단독 삭제 금지):** 지금까지의 방식이다. 규칙을 지키지 못하면 이체가 조용히 사라진다.

검증은 [진행 기록](PROGRESS.md#처리-기록-키에-kafka-topicid-추가--2026-12-19)에 있다. 같은 환경에서 고치기 전 코드는 새 이체를 건너뛰었고, 고친 코드는 같은 자리의 이체를 처리했다.

보장하지 않는 범위:

- 앱이 도는 중에 리밸런스 없이 토픽이 다시 만들어지고 새 메시지의 offset이 예전 기록과 겹치지 않으면, 그 메시지는 캐시에 남은 예전 TopicId로 기록된다. 처리는 한 번 되지만 기록의 TopicId가 틀리고, 나중에 재전달되면 다시 처리될 수 있다.
- 레코드에 TopicId가 없으므로, 메시지를 읽은 뒤 조회하기 전에 토픽이 다시 만들어지는 경합은 막지 못한다.
- DLT 헤더에는 TopicId가 없다. 같은 좌표의 DLT 메시지가 서로 다른 세대에서 왔을 수 있으므로 requestId와 `dlt-created-at`으로 구분한다.
- V7은 이전 Consumer를 lag 0으로 멈춘 뒤 적용한다. 읽었지만 ACK하지 않은 메시지는 실제 TopicId로 다시 처리된다. 완료된 이체는 requestId 멱등성으로 잔액이 두 번 바뀌지 않는다. 실패로 기록된 메시지는 다시 판단되어 DLT에 한 번 더 갈 수 있다.
- 사라진 Kafka 데이터 속 처리 전 메시지는 되살리지 못한다.

## 잔액 부족은 화면에서 사유로 보여 주고, API의 UNKNOWN은 그대로 둔다 — 2026-12-19

잔액 부족 이체를 조회하면 API는 `transferStatus=UNKNOWN`과 `messageFailure`(`MESSAGE`/`INSUFFICIENT_BALANCE`)를 돌려준다. 데모 화면은 이것을 "거래 미확정"으로만 보여 줬다. 사용자에게는 잔액 부족으로 이체가 안 됐다는 사실이 바로 보이지 않았다.

**선택:** API 계약은 바꾸지 않았다. 화면(`demo-core.js`)이 허용 목록의 실패 코드 6개를 사유로 바꿔 보여 준다.
- 화면 예: 이체 상태 "이체 안 됨 · 잔액 부족".
- 설명 문장: 이체하지 않은 이유, 조회 시점에 이 requestId로 처리된 이체가 없어 잔액이 바뀌지 않았다는 사실, 이 메시지는 더 이상 자동으로 재시도하지 않는다는 사실.
- 마지막 문장: 이 기록은 이번 메시지의 결과라서, 같은 requestId로 다시 보낸 요청의 결과까지 정하지는 않는다.
- 허용 목록에 없는 코드(일반 코드 `MESSAGE_PROCESSING_FAILED` 포함)는 "처리 실패 기록"과 예전처럼 신중한 설명을 보여 준다.

"잔액은 바뀌지 않았다"고 쓸 수 있는 근거: 이체 처리는 잔액 변경과 거래 저장을 한 트랜잭션으로 묶는다. 조회 API는 완료 거래가 있으면 실패 기록보다 그것을 먼저 돌려준다. 따라서 UNKNOWN 응답은 조회 시점에 이 requestId의 거래가 없다는 뜻이다.

검토한 대안:

- **API에 `FAILED`나 `REJECTED` 같은 상태를 추가:** 화면과 API가 같은 말을 하게 된다. 그러나 [10-5 조회 계약](#10-5-조회-전용-결과-계약--2026-09-28)에서 실패 기록을 메시지 단위로 정했다. 같은 requestId로 다시 보낸 메시지는 나중에 완료될 수 있다. 요청 전체를 실패로 확정하는 상태는 이 원칙과 맞지 않는다. API를 쓰는 테스트와 문서도 함께 바꿔야 한다.
- **그대로 두기:** 정확하지만, 화면을 보는 사람에게 원인이 바로 전달되지 않는다.

한계: 화면 문구만 바뀌었다. API 응답, 실패 기록, DLT 처리는 그대로다. [15단계 수동 테스트](STAGE_15_MANUAL_TEST.md)의 결과 표에는 당시 문구 "거래 미확정"이 남아 있다. 화면 캡처와 포트폴리오 PDF는 같은 날 새 화면으로 바꿨다.

## 개발용 Kafka 데이터는 버리지 않고 볼륨으로 옮긴다 — 2026-12-19

개발용 `docker-compose.yml`의 Kafka는 `KAFKA_LOG_DIRS`가 없어서 데이터를 컨테이너 안에 쓰고 있었다. 붙여 둔 볼륨은 비어 있었다. 컨테이너를 새로 만들면 토픽, DLT 메시지, consumer offset이 사라지는 상태였다.

**선택:** 정상 종료한 컨테이너에서 데이터를 tar로 백업하고, 이미지의 데이터 경로 `/var/lib/kafka/data`에 붙인 볼륨으로 복사했다. 그 뒤 Kafka가 그 경로를 쓰도록 설정했다. 클러스터 ID, TopicId, offset이 그대로 이어진다. 절차와 확인 결과는 [진행 기록](PROGRESS.md#개발용-kafka-데이터를-볼륨으로-옮김--2026-12-19)에 있다.

검토한 대안:

- **Kafka만 새로 시작:** 가장 간단하다. 그러나 DB의 메시지 처리 기록은 Kafka 위치(그룹·토픽·파티션·offset)를 키로 쓴다. offset이 0부터 다시 시작하면, 새 메시지가 예전 기록과 겹쳐 처리되지 않는다. 이를 피하려면 처리 기록도 지워야 한다. 그러나 [로컬 데모 가이드](LOCAL_DEMO_TEST_GUIDE.md#1-1-터미널-위치와-docker)는 볼륨 삭제와 DB 초기화를 하지 않는다고 정해 두었다.
- **처리 기록 키에 Kafka 클러스터 ID나 TopicId를 넣기:** 토픽이 다시 만들어져도 기록이 겹치지 않는다. 그러나 스키마와 메시지 처리 코드를 바꾸는 일이다. 이번 문제는 설정 오류이므로 범위 밖으로 두었다.

한계: 옮긴 뒤 앱을 켜서 새 메시지를 처리해 보지는 않았다. Kafka 데이터만 따로 지우면 같은 문제가 다시 생기는 구조는 그대로였다. 같은 날 [TopicId 키](#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)로 이 구조를 고쳤다.

## 한 줄 실행은 따로 떨어진 Compose 프로젝트로 — 2026-12-19

처음 보는 사람이 웹 데모를 띄우려면 다섯 단계를 거쳐야 했다. `.env` 복사, 인프라 기동, 토픽 생성, 토큰 생성, 서버 실행이다. 마지막 단계에는 Java 21과 Gradle이 필요하다.

**선택:** `compose.quickstart.yml`을 단독으로 쓰는 `fds-quickstart` 프로젝트를 만들었다.
- 한 번 실행 서비스 두 개가 먼저 돈다. 하나는 토큰과 DB 비밀번호를, 다른 하나는 Kafka 토픽을 준비한다.
- 앱은 소스에서 빌드하고, 이체 처리와 FDS를 켠 채로 뜬다.
- 호스트에는 앱의 `127.0.0.1:8080`만 연다.

세부는 [빠른 시작 안내](QUICKSTART.md)에 있다.

토큰은 Compose 안에서 무작위로 만든다.
- 원래 값은 `credentials` 서비스만 붙이는 볼륨에 둔다.
- 앱은 토큰의 SHA-256과 DB 비밀번호만 Spring `configtree`로 읽는다. 배포 Compose(`/run/secrets` + `configtree`)와 같은 방식이라 앱 코드는 바꾸지 않았다.

검토한 대안:

- **개발용 `docker-compose.yml`에 앱 서비스를 profile로 추가:** 파일은 하나로 끝난다. 그러나 개발 DB와 Kafka를 같이 쓰게 되어, 남아 있던 요청을 Consumer가 바로 처리할 수 있다. [가이드 1-3절](LOCAL_DEMO_TEST_GUIDE.md#1-3-예전-요청이-남아-있는지-확인)이 서버를 켜기 전에 이를 확인하는 것도 이 때문이다. 8080도 `bootRun`과 겹친다.
- **기존 단계를 PowerShell 스크립트 하나로 묶기:** Windows에서만 돌고 Java 21이 여전히 필요하다.
- **고정 데모 토큰:** 명령은 짧아진다. 그러나 "기본 비밀번호를 두지 않는다"는 [데모 보안](DEMO_SECURITY.md#3-네트워크와-자격-증명) 원칙을 깬다. 공개 저장소라 고정값은 누구나 알게 된다.

한계:
- 소스에서 빌드하므로 첫 실행에 Maven Central 다운로드가 있고, 일시적 429에 실패할 수 있다.
- 이미지는 `linux/amd64`로 고정했다.
- 운영 구성이 아니다.
- 토픽 생성 명령이 [토픽 초기화 스크립트](../scripts/Initialize-KafkaTopics.ps1)와 따로 있어서, 보존 설정을 바꿀 때 두 곳을 함께 고쳐야 한다.
- 메시지 처리 기록은 DB에 Kafka 위치(그룹·토픽·파티션·offset)로 남는다. 그래서 Kafka 볼륨만 지우면 새 메시지가 예전 기록과 겹쳐 처리되지 않는다. 초기화는 `down -v`로 모든 볼륨을 함께 지운다. → 같은 날 [TopicId 키](#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)로 겹침은 고쳤다.

## 이미지 job은 build job이 테스트한 JAR를 쓴다 — 2026-12-19

같은 날 넣은 [재시도](#이미지-빌드는-일시적-다운로드-오류만-재시도--2026-12-19)가 PR 18에서 통하지 않았다. Docker 빌드 안의 Gradle이 Maven Central에서 429를 받았고, 한도가 3분 넘게 이어져 60초·120초 쉬고 다시 해도 세 번 모두 실패했다. 2026-12-19(UTC) 이미지 job 13회 중 2회가 이렇게 실패했다. build job은 setup-gradle 캐시를 써서 같은 문제를 겪지 않았다.

**선택:** build job이 `clean build`로 만든 실행 JAR를 artifact로 넘기고, image job은 `docker build --build-context builder=<JAR가 든 폴더>`로 Dockerfile의 builder 단계를 대신한다. CI의 Docker 빌드에서 Gradle이 돌지 않으므로 Maven Central에 접속하지 않는다. 이미지 안 `/app/app.jar`의 SHA-256이 받은 JAR와 다르면 실패한다. 재시도는 지웠다. 세부 계약은 [이미지 CI](IMAGE_CI.md#테스트한-jar-사용--2026-12-19-변경)에 있다.

앞서 이 방법을 택하지 않은 이유는 "Dockerfile은 배포 묶음과 로컬 빌드에도 쓰여 함께 바꿔야 한다"였다. `--build-context`로 단계만 바꾸면 Dockerfile의 단계 구성은 그대로 둘 수 있어 이 이유가 사라졌다. 이미지에 테스트를 통과한 바로 그 JAR가 들어가는 장점도 생겼다. 전에는 이미지 안에서 JAR를 다시 빌드해 바이트 단위 동일성을 보증하지 못했다.

검토한 대안:

- **재시도 시간을 늘리기:** 한도가 얼마나 이어질지 알 수 없고, 실패할 때 job만 길어진다.
- **BuildKit 캐시(GitHub Actions cache):** 새 외부 Action이 필요하다. 의존성 캐시 마운트는 GitHub cache로 내보내지지 않고, 코드가 바뀌면 Gradle 단계 레이어도 다시 만들어진다.
- **Maven Central 미러:** Gradle 저장소와 Plugin Portal 경로 설정을 바꾸고 새 신뢰 대상을 더한다.
- **image job에서 setup-gradle로 JAR 다시 빌드:** Gradle 캐시를 job별로 따로 관리하게 되고, 캐시가 없을 때는 여전히 Maven Central에서 받는다.

한계: job 사이에 약 99MB의 업로드·다운로드가 더해진다(보관 1일). 기반 이미지 pull과 runtime의 `apt-get`은 여전히 네트워크를 쓴다. 단계 바꾸기는 BuildKit 기능이다. 로컬 `docker build`와 배포 묶음은 이전처럼 소스에서 빌드하므로 CI 이미지와 만드는 경로가 다르다.

## 이미지 빌드는 일시적 다운로드 오류만 재시도 — 2026-12-19

> 같은 날 [이미지 job은 build job이 테스트한 JAR를 쓴다](#이미지-job은-build-job이-테스트한-jar를-쓴다--2026-12-19)로 대체했다. 아래는 당시 결정 기록이다.

2026-12-19 주간 점검의 첫 수동 실행에서, Docker 빌드 안의 `./gradlew bootJar`가 Maven Central의 `429 Too Many Requests`로 33초 만에 실패했다. 같은 job을 다시 돌리자 통과했다. 코드 문제가 없어도 예약 실행이 실패 알림을 보낼 수 있다.

**선택:** 이미지 빌드 단계에서 `docker build` 로그를 남기고, 실패한 로그에 429·500~504·연결/읽기 시간 초과·연결 재설정 문구가 있을 때만 60초, 120초를 쉬고 다시 빌드한다(최대 3회). 그 밖의 실패는 바로 실패시킨다. 세부 계약은 [이미지 CI](IMAGE_CI.md#일시적-다운로드-오류-재시도--2026-12-19-추가)에 있다.

검토한 대안:

- **build job의 JAR를 이미지에 넣기:** 의존성 다운로드가 없어진다. 그러나 Dockerfile은 배포 묶음과 로컬 빌드에도 쓰여 함께 바뀌고, 이미지 안에서 소스로 빌드한다는 현재 구조와 문서가 달라진다.
- **BuildKit 캐시(GitHub Actions cache):** 새 외부 Action을 추가해 SHA로 고정해야 한다. 코드가 바뀌면 Gradle 단계 레이어는 어차피 다시 만들어지고, 의존성 캐시 마운트는 GitHub cache로 내보내지지 않는다. 주간 점검이 의존성을 캐시에서 꺼내게 되는 점도 목적과 맞지 않는다.
- **모든 실패 재시도:** 가장 단순하지만 컴파일 오류나 없는 의존성까지 몇 분 늦게 알린다.
- **현행 유지(수동 재실행):** 변경은 없지만 예약 실행의 거짓 실패를 사람이 매번 걸러야 한다.

한계: 오류 문구를 문자열로 찾는다. Gradle이 문구를 바꾸면 재시도하지 않고 바로 실패한다(실패를 숨기지는 않는다). 요청 한도가 길게 이어지면 세 번 모두 실패할 수 있다. 재시도가 실제 GitHub runner에서 일어나는 장면은 확인하지 않았고, 가짜 `docker`로 경우별 동작만 확인했다([진행 상태](PROGRESS.md)).

## FDS 짧은 Redis 이력의 DB 대조 확인 — 2026-12-16

Redis 관측 이력이 최대 창(10분)보다 짧으면 WARMING_UP이 되어 FDS가 FAILED/FDS_INSUFFICIENT_HISTORY로 끝났다. 이전 거래가 없는 계좌의 첫 거래와 idle TTL로 키가 만료된 뒤의 거래도 같았다. 원인은 "이전 거래가 없다"와 "Redis가 이전 거래를 놓쳤다"를 구분할 근거가 Redis 안에 없다는 점이다.

**선택:** 완료 거래의 정본인 PostgreSQL에서 같은 출금 계좌의 창 안 완료 거래 ID를 읽는다. 그 ID가 모두 Redis 스냅샷에 있을 때만 새 이력 상태 `DATABASE_VERIFIED`로 평가를 완료한다. 집계는 Redis 값을 그대로 쓴다. 조회는 WARMING_UP일 때만 한 번 한다. 계약은 [FDS 집계](FDS_AGGREGATION.md#짧은-이력의-db-대조-확인)를 따른다.

검토한 대안:

- **DB로 집계 재계산(재구성):** 정확하지만 집계 경로가 Redis와 DB 두 개가 된다. 10단계에서 범위 밖으로 둔 "과거 창 DB 재구성"과도 충돌한다. 이번에는 확인만 한다.
- **Redis `metadata.started`를 DB 최초 거래 시각으로 앞당기기:** Redis 상태를 DB에 맞춰 고치는 우회다. 키 유실을 AVAILABLE로 숨길 수 있다.
- **현행 유지:** 안전하지만 정상적인 첫 거래도 평가 실패로 보인다.

AVAILABLE로 합치지 않고 별도 상태로 둔 이유: 근거가 다르다(Redis 관측 기간 vs DB 대조). evidence에서 둘을 구분할 수 있어야 한다. 평가기의 "AVAILABLE = 긴 Redis 이력" 일관성 검사도 그대로 유지된다.

한계: 조회 시점에 commit되지 않은 거래는 보지 못한다. WARMING_UP 경로에 DB 읽기가 한 번 추가된다(AVAILABLE 경로에는 없음). 실제 PostgreSQL에서의 경계 조회는 FdsIntegrationTest로 확인했다(2026-12-16, [진행 상태](PROGRESS.md)).

## 기반 이미지 갱신으로 glibc 고정 해제, shadow 2개 패키지 버전 고정 — 2026-12-18

PR #6(문서 변경)의 이미지 검사(Grype 0.118.0, DB v6.1.11, 2026-12-18T06:20:06Z 빌드)에서 HIGH 이상은 CVE-2026-150246 2건뿐이었다. 대상은 `login`·`passwd` 1:4.13+dfsg1-4ubuntu3.2이고 수정 버전은 1:4.13+dfsg1-4ubuntu3.4다. 문서 변경과는 무관하며, 같은 기반 이미지를 쓰는 모든 이미지 검사가 같은 이유로 실패한다. 사용자 결정으로 PR #6과 분리한 별도 PR에서 고친다.

- **확인:** Docker Hub의 최신 `21-jre-noble` index `db4cf613…`(amd64 config 2026-12-16 생성, `JAVA_VERSION=jdk-21.0.13.1+2`)를 pull해 실행했다. glibc 3개 패키지는 이미 2.39-0ubuntu8.13이고 `login`·`passwd`는 아직 3.2다. 이 이미지 안에서 `apt-cache policy`의 후보는 3.4이고, 두 패키지만 3.4로 고정해 올리는 설치가 성공했다.
- **선택:** runtime digest를 이 index로 갱신하고, 아래 glibc 항목의 해제 조건에 따라 glibc 고정 RUN을 지웠다. 같은 자리에 `login`·`passwd`만 `1:4.13+dfsg1-4ubuntu3.4`로 고정해 올리는 RUN을 둔다. 대상을 한정하고 버전을 고정하며 전체 upgrade는 하지 않는다는 방식과 이유는 glibc 때와 같다.
- **한계:** Ubuntu가 다음 shadow 수정을 내면 고정 버전이 저장소 색인에서 빠져 빌드가 실패할 수 있다. digest 갱신으로 JRE 버전은 같지만 다른 OS 패키지도 함께 바뀐다. 이 변화를 패키지별로 검토하지는 않았고 CI의 build와 이미지 검사로 확인한다.
- **해제 조건:** Temurin 기반 이미지가 `1:4.13+dfsg1-4ubuntu3.4` 이상을 포함하면 digest를 갱신하고 이 RUN을 삭제한다.

검토한 대안은 glibc 때와 같다. Temurin 새 이미지 대기는 시점을 알 수 없고, 기한부 예외는 수정판이 있어 근거가 약하며, 전체 `apt-get upgrade`는 빌드마다 결과가 달라진다. 기존 digest를 유지한 채 glibc와 shadow를 모두 고정하는 방법도 있었지만, 기반 이미지에 이미 들어온 수정을 따로 고정해 둘 이유가 없어 택하지 않았다.

## 기반 이미지 glibc 3개 패키지만 버전 고정으로 올림 — 2026-12-16

PR #4의 이미지 검사(Grype 0.118.0, DB 2026-12-15T06:25:18Z 빌드)에서 HIGH 이상은 CVE-2026-136270 3건뿐이었다. 대상은 `libc6`·`libc-bin`·`locales` 2.39-0ubuntu8.12이고 수정 버전은 2.39-0ubuntu8.13이다. Tomcat 항목은 없었다. 현재 runtime digest와 Docker Hub의 최신 `21-jre-noble` index(`d8c4be3c…`, 2026-12-02 생성) 모두 8.12를 포함한다. 그래서 digest 갱신으로는 해결되지 않는다. 같은 기반 이미지를 쓰는 PR #5도 같은 이유로 실패할 것으로 보고, 사용자 결정으로 이 수정을 PR #5에 함께 넣었다.

- **선택:** runtime 단계에서 세 패키지만 `apt-get install --only-upgrade`로 `2.39-0ubuntu8.13`에 고정해 올린다. 기반 digest는 그대로 둔다. RUN은 `ARG VCS_REF` 앞에 두어 커밋이 바뀌어도 이 layer의 캐시가 유지되게 했다.
- **이전 판단과의 관계:** PR #3에서는 "`apt-get upgrade`는 빌드 시점마다 결과가 달라진다"는 이유로 넣지 않았다. 그 판단은 그대로다. 전체 upgrade 대신 대상을 세 패키지로 한정하고 버전을 고정했다. 같은 Dockerfile은 언제 빌드해도 같은 버전을 설치하거나, 설치하지 못하면 실패한다. 다만 빌드가 Ubuntu 저장소 상태에 의존하므로 digest 고정만큼 재현성이 높지는 않다.
- **한계:** Ubuntu가 다음 glibc 수정(8.14 등)을 내면 저장소 색인에서 8.13이 빠져 빌드가 "버전 없음"으로 실패할 수 있다. 조용히 다른 버전을 설치하는 것보다 실패가 낫다고 판단했다. 그때 고정 버전을 올리거나 이 RUN을 지운다.
- **해제 조건:** Temurin 기반 이미지가 2.39-0ubuntu8.13 이상을 포함하면 digest를 갱신하고 이 RUN을 삭제한다.
- **해제 — 2026-12-18:** Temurin index `db4cf613…`(2026-12-16 생성)가 8.13을 포함해 digest를 갱신하고 이 RUN을 삭제했다(위 항목).

검토한 대안: Temurin 새 이미지 대기(시점을 알 수 없고 그동안 모든 PR의 이미지 gate가 실패한다), 기한부 예외(수정판이 이미 있어 근거가 약하고, 수정본이 있으면 예외로 통과시키지 않는다는 원칙과 어긋난다), 전체 `apt-get upgrade`(빌드마다 결과가 달라진다).

## 앱 이미지 gate의 첫 기한부 예외 — 2026-12-02

Tomcat 11.0.29로 올린 뒤 Grype가 CVE-2026-133325(Critical) 1건을 보고했다. 영향 범위는 11.0.28~11.0.29이고 수정본 11.0.30은 2026-12-02 기준 Maven Central에 없었다(POM 404). 이 시점에는 어떤 Tomcat 버전도 gate를 통과할 수 없었다. 11.0.27은 11.0.29에서 고친 Critical 2·High 7을 다시 가져온다.

사용자 결정으로 이 CVE 하나만 `.github/grype.yaml`에 예외로 두었다.

- **근거:** 취약점은 Tomcat 클러스터(Tribes)의 TLS 키 교환 문제다. `tomcat-embed-core-11.0.29.jar`에는 `org/apache/catalina/tribes`·`catalina/ha` 클래스가 없고 `Cluster` 인터페이스만 있다. 앱은 클러스터를 설정하지 않는다. Grype는 코드 포함 여부가 아니라 제품 버전으로 판정한다.
- **범위:** 취약점 ID와 패키지 이름·버전(11.0.29)·유형(java-archive)을 모두 지정했다. Tomcat을 올리면 예외가 자동으로 효력을 잃는다.
- **기한:** 재검토일 2026-12-16을 주석으로 남겼다. CI 이미지 job이 검사 전에 기한 경과와 기한 누락을 확인하고 실패한다. 날짜 주석이 없는 예외는 허용하지 않는다.
- **해제 조건:** Tomcat 11.0.30이 배포되면 `tomcat.version`을 올리고 예외를 삭제한다.

검토한 대안: 11.0.30 배포까지 대기(원칙적이지만 시점 미정, 그동안 `main`은 Critical 2·High 17 상태로 남음), 실패한 gate를 무시하고 병합(gate의 의미가 사라짐). 예외는 "영향 분석 + 버전 고정 + 강제 기한"이 있을 때만 쓰며, 실제 공격 불가능을 증명한 것은 아니다. 13-4의 "ignore 목록을 비워 둔다"는 원칙은 이 조건을 갖춘 예외를 제외하고 유지한다.

**해제 — 2026-12-16:** 재검토일에 해제 조건을 다시 확인했다. Maven Central에 Tomcat 11.0.30(core·websocket·el)이 있다(POM 200, `maven-metadata.xml` 갱신 2026-12-09). Tomcat 11 보안 페이지는 CVE-2026-133325를 "Fixed in Apache Tomcat 11.0.30"(2026-12-08)에 올려 두었다. 그래서 `tomcat.version`을 11.0.30으로 올리고 예외를 삭제했다. `.github/grype.yaml`은 다시 `ignore: []`다.

- **연장하지 않은 이유:** 무료 수정본이 있으면 예외로 통과시키지 않는다는 원칙(Boot 4 이관 결정)을 따랐다. 같은 페이지 기준 11.0.30은 11.0.29에 영향을 주는 다른 17건(Important 9·Moderate 2·Low 6, 모두 2026-12-15 공개)도 고친다. 그중 HTTP/2·AJP·AsyncContext 항목은 클러스터와 무관하다. 그래서 "Tribes 코드가 없다"는 원래 근거로는 덮을 수 없다.
- **유지하는 것:** 기한 검사 단계와 "예외마다 `review-by` 필수" 규칙은 다음 예외에 대비해 남긴다. Boot 4.0.10 BOM도 Tomcat 11.0.27을 관리하므로 `tomcat.version` override는 계속 필요하다.
- **보장하지 않는 범위:** 새 Grype DB가 11.0.30에서 다른 HIGH 이상 항목을 보고하지 않는지는 이 변경의 PR CI 이미지 검사로 확인한다. 버전을 올린 것만으로 gate 통과를 보장하지 않는다.

## 15단계 자료 정리와 사용자 수동 검증 분리 — 2026-10-26

사용자가 14단계 완료 여부를 확인한 뒤 다음 단계 진행을 요청했다. 합의한 개인 비공개 EC2/SSM 범위의 14단계 완료 기록을 근거로 15단계 자료 정리를 진행한다. 사용자 웹 수동 테스트 대기는 문서 작업의 차단 조건이 아니지만 실제 UI 시나리오 통과나 대단계 종료 증거로 취급하지 않는다.

README를 목적·구조·실행·대표 근거 중심으로 요약하고 이전 내용은 [README_HISTORY](README_HISTORY.md)에 보존한다. [아키텍처](ARCHITECTURE.md), [대표 사례](PORTFOLIO_CASES.md), [면접 초안/종료 체크리스트](STAGE_15_REVIEW.md)를 코드와 기존 증거에 연결한다. 과거 부하 결과, Boot 4 테스트, UI 선택 검사, EC2 인수의 날짜/코드/환경을 분리한다. 실제 수동 결과와 변경 범위에 맞는 단계 종료 검증 후 완료 여부를 판단하며 사용자 테스트로 자동 회귀를 대신하지 않는다. 새 기능·DB/캐시 변경·AWS 작업·커밋/푸시는 포함하지 않는다.

## 기존 API를 사용하는 작은 브라우저 데모 — 2026-10-21

사용자의 명시적 화면 구현 요청으로 15단계에 순수 HTML/CSS/JavaScript 데모를 추가한다. 별도 프런트엔드 서버·프레임워크·CDN·새 업무 API 없이 Spring Boot 정적 리소스로 제공해 같은 origin/기존 인증 계약을 사용한다. 정확한 UI 파일 4개의 GET만 공개하며 나머지 기본 거절/CORS/역할 계약은 유지한다. CSP/no-referrer, 토큰 메모리 전용·헤더 전달, JSON 숫자 정밀도 보존, 고정 UUID/payload의 명시적 중복 버튼과 POST 자동 재시도 금지를 적용한다.

전체 계좌 목록·경고 상세 API가 없으므로 이번 탭의 생성/ID 조회 계좌와 경고 건수만 보여준다. 202·404·503·메시지 실패 기록을 거래 성공/영구 실패로 확대하지 않고 이체와 FDS 상태를 구분한다. [사용법과 빠른 검증](DEMO_UI.md)을 기록하며 실제 EC2 이미지 교체·실데이터 요청·전체 통합 검증은 이번 요청에 포함하지 않는다.

## 14단계 제한된 데모 범위 마무리와 수동 운영 기준 — 2026-10-21

합의한 **개인 비공개 단일 EC2/SSM 데모** 범위의 구현·인수·운영 기준·단계 복습을 마무리한다. 같은 최종 후보의 격리 대표 처리/정상 재기동 근거 뒤 원본을 승인한 새 5개 이미지로 교체했고 기존 6개 volume·자격 증명과 Kafka finalized metadata 3.9-IV0/kraft 0을 유지했다. 원본 정상/중복 최소 인수는 두 1000원 요청에 신규 거래 한 건, 총 8건·잔액 983000/17000·group 11/11/lag 0·DLT 0이다. 원본 FDS 초기 이력 부족 FAILED와 격리 새 거래의 FDS COMPLETED를 구분하고 추가 10분 관측/전체 검증을 반복하지 않는다.

현재 실행은 `/opt/fds-promote-kgeh6psb/compose.promotion.json`/`fds-demo`를 기준으로 Consumer/FDS 집계/자동 복구만 true, 알림/dispatch/수동 기능은 false다. 마지막 관측은 서버 실행 중이며 문서 정리로 중지하거나 AWS 설정을 바꾸지 않았다. 현재 원본 8거래와 교체 전 77M snapshot/기존 외부 백업의 7거래 경계를 명시한다. 숫자 보관 일수·자동 lifecycle·자료 삭제·예산 알림은 미결정/미실행이며 자료 보존·변경 전 수동 검토만 기준으로 둔다.

[운영·보관 기준](STAGE_14_OPERATIONS.md)과 [면접 복습](STAGE_14_REVIEW.md)을 남긴다. 전체 법적 적합성·공개 이미지 재배포/공개 HTTPS 승인·독립 서버 재해 복구·PITR·무손실 downgrade는 이번 완료 범위가 아니고 별도 검토/검증 대상이다. 선택 고지 보존이나 scanner의 날짜 한정 high gate를 이들 승인으로 대신하지 않는다. 다음은 15단계 포트폴리오 전달 자료 정리이며 아직 착수하지 않았다. 아래 날짜별 미완료/미적용 표현은 당시 이력으로 보존한다.

## Boot 4 관리 계열로 로컬 이관 — 2026-10-19

Boot 3.5.16 무료 지원 종료와 Framework 6.2.19의 보안 매칭을 계기로 현 계열의 기한부 예외·유료 지원·공개 지원 계열 이관을 비교했고 사용자는 이관을 선택했다. Boot 4.0.8 BOM/Framework 7.0.9와 Gradle 8.14.6, Java 21을 사용한다. Boot 3용 Tomcat/Netty override는 제거하고 LZ4 검토 패치 1.11.4는 유지한다. 앱 JSON은 Jackson 3이며 Hibernate 7.2 내장 JSONB mapper/Flyway 등 라이브러리 호환에 패치된 Jackson 2 runtime bridge를 유지한다. Jackson 2 앱 Bean은 추가하지 않는다.

첫 새 이미지 scan에서 Boot 기본 Tomcat 11.0.24/Jackson 3.1.5에 Critical 3/High 5가 매칭돼 **같은 계열 Tomcat 11.0.27/Jackson BOM 3.1.8**의 공개 수정판만 보완했다. BOM 사용과 최신 취약점 해소는 별개이며, 무료 수정판이 있는데 예외로 통과시키지 않는다. 모듈별 Jackson 강제나 Boot 4.1 이관을 추가하지 않고 Boot BOM이 수정본을 포함하면 두 임시 속성을 재검토한다. 최초 실패 증거를 보존하고 변경된 앱만 재검사하며, 인프라 네 보고서는 동일 DB/정책/산출물 hash 확인 뒤에만 재사용한다. 실제 회귀·scan 결과는 [이관 기록](BOOT_4_MIGRATION.md)을 따른다.

업무/API/메시지·Flyway 계약과 이관 전 D 사본을 보존한다. 코드 이관·단위 확인과 단계 종료 통합 검증/새 이미지 검사/EC2 인수를 구분한다. 보안 예외·유료 지원·배포 승인이나 14단계 완료 선언은 아니다. [변경 경계·검증·면접 설명](BOOT_4_MIGRATION.md)을 따른다.

## 자체 보안 후보의 관리 기준과 재배포 승인 구분 — 2026-10-05

자체 zlib 이름의 scanner 사각지대는 upstream 코드/패치와 수동 advisory 매핑으로 보완하고, Kafka 의존성은 실제 resolved inventory/lock으로 추적한다. 공식 수정본 복귀도 신규 archive/scan·데이터 호환성 인수 뒤 결정한다. 유지보수 기준을 작성하는 것과 법적 적합성/이미지 공개 재배포 인수는 구분한다. Redis 7.4는 공식 해당 태그의 RSALv2/SSPLv1 조건을 기록하며 Redis 8의 조건을 소급하지 않는다. [관리 기준과 공식 근거](CANDIDATE_MAINTENANCE.md)를 따른다. 현재 서버 기동·백업·검사 자동화·라이선스 선택을 대신 수행하지 않는다.

## 커밋 연결은 원본 후보를 고치지 않는 별도 receipt로 기록 — 2026-10-05

기존 후보 archive와 당시 문서/manifest를 보존하고, 후속 로컬 커밋의 배포 구성과 실제 tar 구성의 SHA-256을 대조하는 별도 출처 receipt를 남긴다. recipe/lock/patch도 커밋 source archive에 포함한다. 이는 나중에 버전 관리한 recipe와 산출물을 연결하는 기록이며 커밋 당시 CI 빌드/서명 attestation은 아니다. 동일 중단 시점의 PG·Redis·Kafka 백업/복원은 별도 인수다. GitHub 푸시·원격 기동·원본 copy를 자동 수행하지 않는다. [사용법](CANDIDATE_BUNDLE.md), [백업 준비](DEPLOYMENT_REPLACEMENT.md)를 따른다.

## clean 앱 provenance와 미커밋 배포 묶음 구분 — 2026-10-05

미커밋 작업 트리를 clean으로 표시하거나 local-dirty 이미지에 SHA 태그만 붙이지 않는다. 기존 테스트/CI 커밋과 앱 빌드 입력이 같음을 확인하고 해당 커밋의 필요한 파일만 격리 사본으로 추출해 새 앱을 빌드·검사했다. 새 exporter는 앱 config/label·재생성한 커밋 tar/보고서·기존 후보 archive hash를 대조한 뒤 허용 파일만 복사한다.

앱은 clean 커밋에 연결됐지만 배포/인프라 recipe·exporter/문서는 미커밋이므로 후보 묶음 manifest에 그 상태와 파일 hash를 기록한다. 패키징 성공을 전체 소스 확정·native import·서비스/데이터/rollback 인수로 해석하지 않는다. 이전 exporter·local-dirty/이전 후보/증거는 보존하고 실제 env/비밀·서버/volume·AWS를 건드리지 않는다. [새 묶음 범위](CANDIDATE_BUNDLE.md)를 따른다.

## 14단계 후보 opt-in과 교체 준비 분리 — 2026-10-05

기존 배포 Compose는 보존하고 별도 override에서 검사한 4개 인프라 이미지/pull 금지만 선택한다. 로컬 mutable 태그의 drift를 막기 위해 manifest의 Desktop index와 검사 archive/report checksum·config를 preflight로 대조한다. index/manifest/config를 혼동하지 않으며 native EC2 import 검증은 후속으로 남긴다. 로컬 구성 연결이 실제 데이터 이관이나 보안/라이선스 인수 완료를 뜻하지 않는다.

교체는 동일 유지보수 시점의 전체 데이터 백업과 원본 비공유 사본의 기동/복귀 확인을 선행한다. 기존 PG dump는 Kafka/Redis 복원을 대신하지 않는다. metadata/features 승격은 broker 교체와 분리하고 새 데이터가 기록된 뒤 태그만 되돌리는 것을 rollback으로 간주하지 않는다. 앱 clean commit/최종 전달 묶음과 실제 인수는 미완료다. [구성과 교체·복귀 기준](DEPLOYMENT_REPLACEMENT.md)을 따른다.

## 14단계 Kafka 4.2.2 후보 구현과 보안/서비스 인수 분리 — 2026-10-05

사용자의 후보 작성·검사 진행 요청으로 4.2.2 공식 배포본 기반의 별도 후보를 만들었다. broker/실행 경로와 라이선스를 보존하고 검토한 Temurin 21 Noble, Jetty 12.0.38/Jackson 2.21.7 계열을 사용했다. Jetty가 가져오는 SLF4J2 API와 원본 1.7 Log4j binding 불일치는 빠른 smoke에서 실패로 드러났고 API와 slf4j2 binding을 함께 보완했다. 단일 제공자/legacy 부재, JSON/YAML/Jetty·압축 네이티브 왕복·Kafka CLI와 strict lock/checksum build를 확인했다.

후보의 Grype high gate exit 0/Critical 0·High 0을 확인했으며 Medium 이하 경고·독립 서명/재배포 라이선스·서비스/기존 KRaft 데이터/rollback 인수는 남는다. 보안 scanner 통과와 실제 EC2 전환을 분리한다. 기존 3.9.2 후보/증거·실제 Compose와 앱 client/테스트 설정은 보존했다. metadata/features 승격은 하지 않았다. [후보 구성/한계](../deploy/images/kafka4.README.md), [식별값과 결과](STAGE_14_IMAGE_SCAN.md)를 따른다.

## 14단계 Kafka 4.x 전환 검토 결과 — 2026-10-05

major 업그레이드 검토에 동의받았으며 4.2.2를 우선 후보로 제안한다. 공식 지원 목록과 4.3.1/4.2.2 source 의존성을 비교했을 때 4.2.2가 더 최근 Jackson/JLine/Jetty 수정 버전을 포함한다. 그러나 Jetty 12.0.37에도 알려진 High 영향이 남아 후보 보완/재검사가 필요하다. 최종 버전·보안 승인·서비스 호환성을 확정하지 않았고 기존 3.9.2 후보/EC2는 그대로다. [검토 출처와 다음 범위](PROGRESS.md)를 따른다.

기존 정적 KRaft quorum/cluster ID/node ID/log dir를 보존하고 broker 교체와 metadata/features 승격을 분리한다. 새 quorum/그룹 기능과 앱 client major를 동시에 전환하지 않는다. 단일 broker의 중단, Kafka volume 별도 백업·격리 사본/rollback, 실제 4.x 대상 단계 종료 테스트가 필요하다. PostgreSQL 백업을 Kafka 백업으로 취급하지 않는다. 이번 동의는 검토 범위이며 실제 EC2 교체나 metadata 승격을 실행하지 않았다.
## 14단계 Kafka 정렬된 Java 후보와 Jetty 결정 경계 — 2026-10-05

Kafka 3.9.2 broker를 유지하고 별도 Gradle resolver로 관련 계열/전이 의존성을 정렬했다. ZooKeeper의 SLF4J 2 요구와 경쟁 Logback 제공자를 함께 처리한다. artifact 이름이 같은 다른 group은 Maven 좌표로 구분한다. strict lock/checksum, 이미지 inventory와 라이선스 보존을 추가했고 짧은 오프라인 확인은 통과했다. 첫 checksum은 Maven Central HTTPS 관측값이지 독립 서명 검증은 아니다.

Critical/High 1/20 → 0/2로 개선했으나 Jetty 9.4 공개 수정 artifact 부재/커뮤니티 지원 종료 때문에 gate 실패를 유지한다. 지원 Kafka/의존성 계열 전환 또는 backport/지원 artifact 방식을 결정해야 한다. Kafka major 전환이나 유료 도입은 자동 수행하지 않으며 기존 KRaft/앱 호환성과 rollback 계획이 필요하다. JAR 제거/ignore/VEX로 통과를 만들지 않는다. [출처·구성·한계](../deploy/images/kafka.README.md), [검사 결과](STAGE_14_IMAGE_SCAN.md)를 따른다. EC2는 변경하지 않았다.

## 14단계 Kafka OS/JRE와 Java 보완 분리 — 2026-10-05

빠른 최소 보완으로 공식 Kafka 3.9.2 배포 파일/Java 라이브러리와 wrapper를 유지하면서 runtime만 검토한 Temurin 21 Noble로 바꿨다. 플랫폼/JRE 종속 CDS 파일/옵션은 재사용하지 않는다. 오프라인 CLI 버전 확인은 통과했고 scan의 Critical/High는 15/108 → 1/20으로 감소했지만 gate 실패다. 남은 Java 매칭은 정렬된 수정 의존성·전이 의존성/라이선스·바이너리 검토로 후속 대응하며 무작위 단일 JAR 교체로 처리하지 않는다. 실제 KRaft metadata/데이터 호환성은 단계 종료 교체 인수에 남기고 EC2에 적용하지 않았다. [후보 구현과 범위](../deploy/images/kafka.README.md), [검사 결과](STAGE_14_IMAGE_SCAN.md)를 따른다.

## 14단계 zlib backport 후보의 판정 경계 — 2026-10-05

공식 tarball과 6개 gzip patch를 checksum으로 고정하고 별도 fds-zlib 패키지를 작성했다. 짧은 원본 실패/수정본 통과 검증에서 관측한 Linux/musl errno 헤더 순서 문제는 자체 patch로 보완했다. Nginx·Redis·PostgreSQL 후보 build/scan은 통과했지만 이름이 다른 자체 패키지의 advisory 인식 공백을 검사 통과로 숨기지 않는다. 소스·회귀 근거와 유지보수/공식 패키지 복귀 정책을 별도로 인수해야 한다. 자동 ignore/VEX/gate 완화와 EC2 적용은 하지 않았다. [출처와 한계](../deploy/images/zlib/README.md), [검사 식별값](STAGE_14_IMAGE_SCAN.md)을 따른다. 다음은 같은 Kafka major의 OS/JRE·정렬된 의존성 보완이며, 단일 JAR 덮어쓰기를 전체 대응으로 보지 않는다.

## 14단계 인프라 보안 후보 범위 — 2026-10-05

후속 요청에 따라 서비스 major를 유지하는 Nginx/Redis 파생 후보부터 작성·빌드했다. 공식 amd64 digest와 검토한 Alpine 패키지 revision을 고정하고 서명 검증을 유지한다. build context는 deploy/images로 제한하고 실제 배포 secrets를 전달하지 않는다. 전체 기반을 edge로 바꾸거나 단일 Java JAR를 임의 덮어쓰지 않는다.

pcre2/OpenSSL 매칭 제거를 archive 검사로 확인했으나 두 후보 모두 zlib High 1건으로 gate 실패다. 배포 구성은 아직 기존 이미지를 사용하며 실제 적용 정책 확정이나 기능 호환성 검증 완료를 뜻하지 않는다. zlib는 upstream 공식 수정 커밋을 확인했으므로 배포판 수정 버전 부재와 구분한다. backport 패키징/검증과 Kafka OS/JRE·정렬된 의존성이 다음 보완 범위이며 보안 정책 예외는 추가하지 않았다. [후보 빌드](../deploy/images/README.md), [결과와 근거](STAGE_14_IMAGE_SCAN.md)를 따른다.

## 14단계 접근 제한 EC2 배포 구성 — 2026-10-04

사용자와 단일 서울 EC2/Ubuntu 24.04 x86_64, 도메인 없는 SSM 접근과 실습 시에만 실행하는 크레딧 운영을 선택했다. Nginx는 host loopback 8080만 공개하고 앱/DB/Redis/Kafka는 컨테이너 내부에서 통신한다. SSM 터널을 인터넷의 공개 HTTP나 Nginx HTTPS 완료로 표현하지 않는다. 단일 호스트의 가용성 한계와 디스크 보관 비용은 유지한다.

로컬/일회성 smoke와 별도 `fds-demo` 프로젝트·DB/volume을 사용한다. 앱은 검증 후 전달한 이미지로만 실행하고 자동 build/latest pull을 하지 않는다. DB 비밀번호와 역할 해시는 Compose file secrets + Spring configtree로 전달한다. 일반 Compose는 bind mount이므로 호스트 파일 소유권/권한을 설정하며 root/Docker 관리자에 대한 비밀 격리를 보장하지 않는다. 저장소와 안내에는 실제 비밀이 없다.

초기 Consumer/FDS/자동 복구는 false, 알림과 수동 명령은 false다. Topic 사전 준비·새 합성 데이터 확인 후 처리 기능을 명시적으로 활성화한다. Kafka 보존은 partition당 256MiB 한도를 추가하므로 7일/14일보다 빠른 삭제가 가능하다. Redis AOF/everysec와 noeviction을 사용하지만 이력 유실과 자원 한계를 별도로 관측한다. named volume 보존과 백업을 구분한다.

이번에는 배포 설정과 [실행 안내](EC2_DEPLOYMENT.md)를 작성하고 정적 확인만 한다. 실제 이미지 전달/기동·infra digest/보안 검사·터널/API·재시작·백업/복원/rollback·비용 알림과 전체 단계 종료 검증은 후속이다. 기존 앱/CI·로컬 설정·실제 비밀·DB·Slack은 변경하지 않는다.

전달은 기존 인수 로컬 이미지의 `docker save` 묶음 → 사용자 비공개 S3 업로드 → 짧은 수명의 presigned URL → SSM 다운로드/체크섬 대조/`docker load`로 정한다. EC2 역할의 S3 권한 확대·SSH 인바운드·장기 access key를 추가하지 않는다. `local-dirty` revision과 실제 config digest를 기록하여 clean CI SHA 이미지로 가장하지 않는다. Desktop index ID와 Linux config ID를 구분하며 기존 보안 보고서 대조는 새로운 스캔이 아니다. 익명 health probe와 인증이 필요한 readiness 확인을 분리하고 토큰을 healthcheck에 넣지 않는다.

이후 사용자 EC2 첫 기동에서 Kafka volume 권한 누락을 발견했다. 대상 mount를 먼저 확인하고 broker 중지 뒤 네트워크 없는 일회성 root 도구로 volume 최상위 디렉터리만 1000:1000/0750으로 준비한다. broker를 상시 root로 전환하거나 재귀 chown·데이터 삭제/재format을 하지 않는다. [배포 안내](EC2_DEPLOYMENT.md)에 새 배포의 create/권한 준비 순서를 기록했으며 실제 권한 복구와 첫 HTTP 200/UP은 사용자 결과로 확인했다. 모든 환경에서 새 절차를 재현했다는 의미는 아니다.

## 13-5 보안 패치와 검사 환경 대조 — 2026-10-04

사용자 승인으로 Boot 3.5.16을 유지하면서 Tomcat 10.1.60, Jackson BOM 2.21.7, Netty 4.1.137.Final, PostgreSQL JDBC 42.7.12를 관리 속성으로 지정했다. 취약점 수정 때문에 Boot 4로 전환하거나 개별 전이 모듈만 강제하지 않는다. Boot BOM이 수정본을 포함하면 override 제거 여부를 검토한다. JAR 실제 버전·전체 회귀 819개·격리 이미지 기동을 재검증했다.

OS 경고는 일괄 ignore나 base 이미지 변경으로 우회하지 않는다. 동일 image config/동일 DB의 Linux archive 검사에서 이전 Windows binary/CPE HIGH/CRITICAL 45개가 재현되지 않았고 Java 11개만 남았다. 검사 OS와 source adapter가 다르므로 내부 원인까지 확정하지 않으며 배포판 패키지 소유권·버전과 함께 증거를 기록한다. 비교 실행의 DB 고정과 최종 gate의 최신 DB 확인을 구분하고 CI의 빈 ignore·high 차단·DB 확인 필수 정책은 유지한다. [인수 결과](STAGE_13_ACCEPTANCE.md)의 최신 검증 결과를 따른다.

## 13-5 기능 통과와 보안 gate 실패를 분리 — 2026-10-03

전체 회귀 819개·실제 이미지 빌드·격리 HTTP/DB/종료는 통과했지만 Grype가 HIGH/CRITICAL 56개를 보고했다. 완료 표시나 무시 규칙으로 통과시키지 않는다. Java 버전 경고와 배포판 패치를 고려해야 하는 binary/CPE 결과를 분리하고 후속 업데이트·검증 대상으로 남긴다. 현 조건에서 경고가 있다는 사실을 실제 공격 가능성 확정으로 설명하지도 않는다.

검증 스크립트의 byte[] 응답 처리만 보완했고 앱 기능·의존성은 바꾸지 않았다. 결과·최초 실패·시험 데이터 정리는 [인수 기록](STAGE_13_ACCEPTANCE.md), 선택 이유와 한계는 [복습 초안](STAGE_13_REVIEW.md)에 남긴다. 보안 보완 전 단계 완료·공개 배포는 보류한다.

## 13-4 테스트 gate 뒤 이미지 검사 — 2026-10-03

기존 build/test job을 유지하고 별도 image job에서 같은 workflow revision으로 이미지를 빌드한다. Grype로 최종 이미지의 OS/Java 취약점을 검사하고 HIGH/CRITICAL은 수정본 유무와 무관하게 차단한다. scanner Action은 SHA, CLI는 버전을 고정하며 명시적 설정으로 ignore를 비워 두고 DB 갱신 확인 실패를 허용하지 않는다.

registry 공개 없이 로컬 이미지 ID와 SHA·JSON 보고서를 artifact로 보존한다. 실패한 검사 결과를 보존하되 실패 자체는 그대로 유지한다. clean CI와 local-dirty 산출물을 구분하며 이미지 게시·배포/실제 자격 증명은 연결하지 않는다. [이미지 CI](IMAGE_CI.md)는 작성·정적 확인 상태이며 실제 검사는 13-5에 남는다.

## 13-3 기존 데이터와 분리한 이미지 smoke — 2026-10-03

기존 인프라 Compose에 앱을 붙이는 대신 독립 Compose 프로젝트를 선택했다. Flyway 기동과 이미지 검증이 기존 DB/메시지/Slack에 영향을 주지 않도록 전용 DB/네트워크, 내부 DNS, loopback 앱 포트와 기능 비활성화를 명시한다. 기존 인프라 이미지 버전은 재사용하되 이를 취약점 검사 통과로 간주하지 않는다.

추가 비밀 파일 대신 추적 가능한 비밀 없는 `--env-file`과 전용 셸 변수로 실행한다. 필수 값은 Compose에서 빈 값이면 중단하고 역할 해시는 앱에서도 검증한다. 전체 config/inspect 출력은 피한다. 앱은 로컬에 준비된 이미지로만 실행하며 컨테이너 RUNNING과 HTTP readiness는 별도로 확인한다. [안내](CONTAINER_RUN.md)는 작성된 절차이며 실제 실행 결과는 13-5에 남는다.

## 13-2 빌드 입력과 실행 권한 — 2026-10-03

Dockerfile은 확인한 Temurin Java 21 noble index digest로 builder/runtime을 고정한다. Wrapper로 bootJar만 생성하고 현재 프로젝트 이름·버전의 실행 JAR를 명시적으로 선택해 plain JAR 혼입을 막는다. 버전 변경 시 COPY 경로도 변경한다. runtime에는 root 소유 0444 JAR와 숫자 UID/GID 10001을 사용하고 Java exec ENTRYPOINT로 실행한다. prod를 기본 선택하되 접속 정보나 비밀값은 포함하지 않는다.

`.dockerignore` 기본 제외 후 필요한 빌드 입력만 허용하고 Dockerfile COPY도 명시한다. revision은 local-dirty가 기본이며 검증된 CI 소스만 실제 SHA를 주입한다. 정적 확인만 했으며 빌드·취약점 검사·실제 권한/종료/기동 인수는 단계 종료에 남는다. [작성 결과](CONTAINER_IMAGE.md)를 따른다.

## 13-1 이미지 빌드와 실행 범위 — 2026-10-03

Java 21 JDK builder에서 Wrapper로 bootJar를 만들고 JRE runtime에는 실행 JAR만 넣는 멀티스테이지를 선택한다. 테스트는 기존 CI gate에서 수행하며 Dockerfile 내부에 Testcontainers나 Docker socket을 넣지 않는다. non-root·명시적 COPY·context 허용 목록으로 실행 권한과 비밀값 포함 범위를 줄인다.

새 프로필 대신 기존 prod의 외부 접속 설정을 재사용한다. 컨테이너 내부 주소/포트와 호스트 공개 범위를 구분하고 기존 인프라·실제 `.env`는 변경하지 않는다. clean commit과 dirty 로컬 이미지를 구분하고 CI는 build/scan까지만 계획한다. 원격 게시·배포는 별도 결정이다. [이미지 계획](CONTAINER_IMAGE.md)에 소단계와 종료 인수를 분리했으며 이번에는 문서만 작성했다.

## 12단계 종료 인수와 필수 보완 — 2026-10-02

전체 회귀 819개와 별도 부하·장애 인수를 분리했다. S2 2,400건은 고유 완료/계좌별 잔액을 확인했지만 단일 Consumer·공유 JVM·누적 데이터 조건의 기준선이다. 측정 없이 비동기 실행기·인덱스·추가 관측 인프라를 도입하지 않았다. 10만 배경 행 fixture의 PENDING 조회는 기존 인덱스를 활용했으며 다른 선택도까지의 보장은 아니다.

실제 Actuator mapper의 null 생략을 발견해 `PendingBacklogObservation.Measurement`에 ALWAYS 포함을 지정했다. 전체 회귀 이후의 작은 응답 보완은 단위/실제 PostgreSQL 11개와 실제 HTTP 장애 응답으로 재검증했으며 전체 회귀 재실행으로 포장하지 않는다. 장애 인수의 복구 활성화·유효성 검사 대기 설정은 테스트만 수정하고 pause/unpause로 생성 자원의 포트를 유지한다.

[인수 기록](STAGE_12_ACCEPTANCE.md)에 최초 실패와 재검증, 관측 시간/실제 완료·정확한 null·보장하지 않는 영역을 남겼다. [면접 복습](STAGE_12_REVIEW.md)을 작성했으며 다음은 13-1 이미지 빌드 범위 설계다. MDC/구조화 로그/외부 대시보드/고객별 인증은 이번 합의 범위 완료와 구분해 후속으로 남긴다.

## 12-7 최소 검증 도구 — 2026-10-02

별도 부하 도구 설치나 외부 서버 URL 대신 기존 Java/JUnit/Testcontainers를 사용한다. 테스트 전용 Gateway로 HTTP/DB를 분리하여 소단계에서는 대역만 실행한다. S2 진입점은 Testcontainers DB/Kafka와 임시 loopback 서버를 소유하며 생성 DB 확인 후 fixture를 삽입한다. FDS/알림/운영 명령과 실제 비밀 주입은 끈다. 새로운 서비스 API나 업무 구현은 추가하지 않는다.

반복 가능한 고정 수 입력·HTTP와 완료 관측 지연 분리·계좌별 대조·미해결 보존을 우선한다. 별도 warm-up 계좌를 사용하되 JVM/DB/broker는 공유하고 데이터가 누적되는 한계를 기록한다. 하나의 Consumer와 기존 테스트 Kafka 버전이므로 결과를 운영 병렬 처리량으로 일반화하지 않는다. 정확한 commit 지연/모든 환경 증거/개별 원시 표본을 수집했다고 주장하지 않는다.

실제 부하는 명시적 `stage12Load`에만 연결하고 일반 test/build에서 태그를 제외한다. 소단계는 빠른 12개 단위 테스트와 dry-run만 확인했다. S1/S3~S7 전체 자동화 엔진을 만들지 않고 기존 회귀·운영 인수와 종료 작업의 부족한 검증 보완을 활용한다. [도구 안내](STAGE_12_TOOLS.md)에 실행 명령·범위·미검증 사항을 기록했다.

## 12-6 성능·장애 검증 계획 — 2026-10-02

장기 모니터링 인프라보다 격리된 재현 실험을 먼저 준비한다. 고정 동시성의 집중/분산 입력과 반복 조건을 명시하고, HTTP 접수와 DB 고유 완료·계좌별/전체 잔액·후속 FDS 결과를 구별한다. p95/p99는 클라이언트 표본에서 구하며 Micrometer 기본 Timer가 제공한다고 가정하지 않는다. polling 완료 관측은 실제 commit 지연과 구분한다.

DB/Kafka/Redis 장애를 한 번에 하나씩 주입하며 전용 자원·입력/시간 상한·복원/중단 조건을 먼저 확인한다. 실발송은 하지 않는다. Kafka 단절을 로컬 readiness DOWN과 동일시하지 않고 Redis 초기 이력 부족을 복구 실패로 오판하지 않는다. 속도 수치는 측정 전 목표 성능으로 확정하지 않는다.

[검증 계획](STAGE_12_VALIDATION_PLAN.md)의 7개 시나리오는 모두 미실행이다. 다음 소단계는 최소 도구/fixture와 빠른 대역 테스트, 실제 통합·부하·장애 실험은 12단계 종료다. 인수 결과·면접 복습 문서를 미리 완료 상태로 생성하지 않는다.

## 12-5 PENDING 관측 — 2026-10-02

기존 인증된 info에 별도 backlog contributor를 추가한다. 완료 거래의 FDS PENDING과 알림 PENDING만 읽고 FAILED/PROCESSING·실행 후보 필터·Kafka lag는 제외한다. 기능 비활성화와 적체를 구분하기 위해 설정 플래그와 수치를 함께 제공하며, 관측은 처리/재발송을 활성화하지 않는다.

고정 SELECT로 시간순 최대 1,001행을 골라 1,000건 상한/초과 여부와 가장 오래된 대기 시간을 집계한다. 시각은 DB 기준, 빈 적체의 대기 시간은 null이다. 조회 실패는 UNKNOWN/null이며 이전 성공을 새 성공으로 위장하지 않는다. 성공/실패 모두 완료 후 10초 캐시하고 JVM 내 갱신을 직렬화한다. query timeout은 대상별 2초이지만 connection 획득·기존 contributor·대기까지 합친 HTTP deadline은 아니다.

LIMIT가 검색/정렬 비용을 제한하지 않는다는 한계를 보존한다. 새 migration/인덱스는 선행 추가하지 않으며 단계 종료 때 실제 SQL·실행 계획·HTTP·장애/부하를 검증한다. 소단계는 빠른 대역 테스트만 수행한다. [PENDING 관측 계약](PENDING_BACKLOG.md)에 필드·캐시·비용·제외 범위를 기록했다.

## 12-4 최소 처리 지표 — 2026-10-02

기존 Micrometer로 요청 접수·Consumer 호출·FDS 처리 Timer와 RETRY 결정 Counter를 기록한다. Timer count를 재사용하고 outcome/source는 고정 enum만 허용한다. requestId/계좌/원문 오류 등을 태그로 쓰지 않는다. 재시도 예산 clock과 독립인 nanoTime으로 측정하고 지표 등록/기록의 RuntimeException이 업무 결과를 바꾸지 않게 한다. 기존 트랜잭션·ACK·실패 기록·수동 boolean 계약은 유지한다.

Consumer 정상 반환을 새 이체 성공으로 단정하지 않는다. COMPLETED_STATE는 재전달도 포함하고 RECOVERY_RETURNED는 복구 정상 반환일 뿐 실패 확정/새 DLT 건수가 아니다. FDS 선점 실패는 SKIPPED, 이력 부족은 INSUFFICIENT_HISTORY, 상태 마무리 정상 반환은 FINISH_RETURNED로 분리한다. ERROR는 commit 결과 불명도 포함한다. 지표는 원장/고유 거래 수/정확히 한 번 보장이 아니다.

Actuator metrics exposure를 추가하되 이번 네 이름의 GET만 기존 조회자/실행자에게 허용한다. 전체 목록·다른 지표·Prometheus는 계속 차단한다. 영속 집계·외부 모니터링 서버·지연 분포·DB 대량 count는 만들지 않는다. 측정 구간·보장하지 않는 범위·조회 예시는 [처리 지표 계약](PROCESSING_METRICS.md)을 따른다.

## 12-3 운영 상태와 readiness 분리 — 2026-10-01

readiness에는 Boot 준비 상태·DB·활성 Consumer의 로컬 컨테이너 상태를 포함한다. 비활성화는 의도한 접수 전용 구성으로 중립 처리하고, 활성화된 부모/자식의 누락·정지·일시정지·관측 오류는 DOWN으로 한다. broker 연결/lag까지 증명하지 않는다. liveness에는 외부 DB/Redis/Kafka/Slack 상태를 넣지 않아 공유 장애 시 재시작 연쇄를 피한다. readiness 자체가 API 트래픽을 자동 거절하지 않으며 배포 프록시 연결은 별도다.

FDS/알림 상태는 기존 인증된 /actuator/info의 operations로 제공해 후속 장애와 이체 API 준비를 분리한다. FDS는 불변 메모리 scan snapshot을 관측하고, 알림은 메모리 halted와 DB 한 행의 중단/쿨다운을 구분한다. 목적지 조회는 쓰기·잠금·초기화·복구·발송 없이 SQL timeout이 있는 SELECT만 실행한다. 상태 판정에 대량 count 쿼리나 실제 Slack probe를 넣지 않는다. 설명/한계/후속 지표 범위는 [운영 상태 계약](OPERATIONS_HEALTH.md)을 따른다. 이번 검증은 빠른 대역/컨텍스트 테스트로 한정한다.

## 12-2 API 접근 제어 — 2026-10-01

Spring Security의 표준 Bearer 필터와 로컬 OpaqueTokenIntrospector를 사용한다. 헤더 토큰의 SHA-256을 외부 주입한 두 역할의 digest와 비교한다. 32바이트 이상의 난수 토큰을 전제로 하며 비밀번호 저장/JWT 발급/외부 OAuth 서버를 만들지 않는다. Basic은 브라우저 자동 인증과 CSRF 고려가 늘고, JWT/IdP는 이번 제한 데모 범위를 넘으므로 선택하지 않았다. 토큰 만료/개인별 회수·책임 추적은 제공하지 않고 역할 공유 토큰 교체+웹 프로세스 재시작으로 폐기한다.

세션·Basic·폼 인증 없이 Authorization 헤더만 사용하므로 CSRF를 비활성화한다. 모든 cross-origin 요청은 거절하고 미등록 경로·메서드는 기본 거절한다. MVC보다 필터가 먼저 실행되어 미등록 경로의 기존 404/405 대신 401/403을 반환한다. ERROR dispatch는 허용하되 직접 /error 요청은 거절한다. health/liveness GET만 공개하고 readiness/info GET은 조회 권한을 요구한다. 누락/잘못된/동일 credential digest는 웹 기동을 거절하며 non-web CLI는 이 보안 설정을 생성하지 않는다.

로컬 서버를 127.0.0.1에 바인딩한다. 실제 .env·토큰·DB·Slack·방화벽은 수정하지 않는다. 빠른 테스트와 통합 인수 범위를 분리하며 실제 관리 endpoint/서버 바인딩·DB/Kafka/Redis 회귀와 원격 TLS는 이번 검증이 아니다. 상세 계약·PowerShell 준비 방법·공식 근거는 [DEMO_SECURITY](DEMO_SECURITY.md)를 따른다.

## 12-1 접근 제한 데모 선택 — 2026-10-01

사용자가 고객별 계좌 소유권 서비스 대신 접근 제한 포트폴리오 데모를 선택했다. 합성 데이터 전체 조회(READER)와 생성/이체 실행(OPERATOR)을 구분하고, 호스트 운영 CLI는 별도 권한 경계로 유지한다. 계좌 생성의 초기 잔액은 데모 준비 기능이다. 회원가입/사용자 Entity/토큰 발급 서버를 추가하지 않아 이체 정합성·FDS·복구의 학습 범위를 유지한다.

고객 소유권 보호를 구현했다는 주장은 하지 않는다. 현재 API에는 인증/인가가 없고 웹 서버 loopback 바인딩도 명시되지 않았다. [데모 보안 계약](DEMO_SECURITY.md)은 12-2 구현 목표이며 기존 코드/네트워크 설정을 바꾸지 않았다. 구체 인증/CSRF/CORS/비밀 주입은 12-2에서 정하고, 외부 데모는 네트워크 제한·암호화 전송 검증 전까지 허용하지 않는다.

## 11단계 실제 채널 확인과 다음 범위 — 2026-10-01

사용자 직접 실습에서 격리 DB의 합성 Alert 1건을 애플리케이션 스케줄러로 발송하고 Slack 수신·SENT/시도 1회·오류 없음·확인 시각을 확인했다. 사용자 제공 DB 출력/수신 보고/정상 종료 로그를 인수 증거로 보존하며 에이전트가 재발송한 것으로 표현하지 않는다. 실제 이체/Kafka/FDS부터의 전체 경로 검증과 구분한다. 기본 false는 변경하지 않는다.

이로써 11단계를 마무리한다. 다음 12-1은 보안·운영 모델과 권한 범위를 정하는 작업이다. 접근 제한 데모인지 사용자별 계좌 소유권 서비스인지 아직 확정하지 않았으므로 인증/사용자 도메인을 선행 구현하지 않는다. 구 Webhook 노출 대응은 폐기·새 값 사용 안내로 다루었고 비밀 URL을 문서/로그에 복사하지 않는다.

## 11-6 검증과 완료 범위 — 2026-09-30

실제 PostgreSQL/loopback HTTP와 전체 build(73개 클래스·726개 테스트, 7분 30초), 별도 JVM 운영 인수 4개 묶음을 통과했다. 감사 실패는 테스트 CHECK 제약으로 주입하며 실제 TCP commit 응답 유실과 구분한다. 운영 스크립트는 성공 RETRY/외부 발송 없이 권한/복구/재개를 검증한다. 기존 DB/.env는 변경하지 않고 이번 생성 테스트 자원만 정리했다.

사용자가 실제 Slack 채널을 아직 준비하지 않아 외부 발송은 보류한다. 코드/자동화 검증을 실제 연동 완료로 표시하지 않고 기본 false를 유지한다. [인수 기록](STAGE_11_ACCEPTANCE.md), [복습](STAGE_11_REVIEW.md)에 증거와 한계를 분리했다.

## 11-5 만료 복구와 운영 승인 — 2026-09-29

만료 PROCESSING은 무한 방치하지 않고 OUTCOME_UNKNOWN/FAILED로 닫는다. 예산이 남으면 다음 시각을 예약하지만 목적지는 중단한다. HTTP 응답/결과 commit 사이 유실된 Retry-After의 길이를 추측할 수 없으므로 자동 재개보다 운영 확인을 선택했다. 정상적으로 저장된 일시 실패는 기존 자동 재시도를 유지한다. 결과 commit 오류 뒤에는 새 읽기 트랜잭션으로 상태를 확인하되 SENT를 되돌리거나 HTTP를 반복하지 않고 실행을 멈춘다.

수동 RETRY는 예약 없는 FAILED에 한 번만 추가 기회를 준다. manual_used·시도·시작 감사는 같은 트랜잭션이며 결과/종료 감사도 같다. JdbcTemplate을 기존 JPA 트랜잭션/DataSource에 참여시켜 기존 REQUIRES_NEW 감사 서비스로 원자성을 깨지 않는다. 실제 rollback 검증은 11-6 대상이다. alertId/attempt 기반 정제된 감사 요약을 사용하고 비밀 URL·원문 응답/예외는 남기지 않는다.

HTTP 관리 API 대신 non-web 일회 CLI를 사용한다. 기존 FdsManualAuthorization의 공유 비밀 검증 알고리즘을 재사용하되 전용 NOTIFICATION_MANUAL_TOKEN_SHA256을 받는다. 개인 인증/RBAC가 아니며 작업자 종료/중복 위험/대기 제한 검토는 운영자의 확인이다. RESUME은 저장된 cooldown을 단축하지 않으며 미해결 PROCESSING이 있으면 거절한다. 예전 JVM의 늦은 HTTP를 강제로 취소하거나 외부 중복을 막지는 못한다. 실행 방법과 알려진 한계는 [운영 안내](NOTIFICATION_OPERATIONS.md)에 기록했다.

## 11-4 DB 기반 순차 전송 — 2026-09-29

NotificationStateService의 REQUIRES_NEW 경계에서 목적지 → Alert 순서로 잠그고 DB 시각으로 선점/결과를 기록한다. NotificationDispatchService는 NOT_SUPPORTED로 HTTP를 트랜잭션 밖에서 실행한다. 선점 commit 실패에는 HTTP를 호출하지 않으며 결과 저장 실패를 추측한 FAILED로 덮지 않는다. 후보는 PENDING 또는 재시도 시각이 지난 재시도 가능 FAILED만 조회한다.

429 cooldown은 마지막 자동 시도에서도 목적지에 저장한다. 늦은 결과는 Alert를 변경할 권한을 잃지만 목적지 제한은 적용한다. 최소 간격은 응답 시점에도 연장하므로 batch 크기는 처리량 보장이 아닌 후보 상한이다. 알림 enabled와 dispatch enabled를 분리해 클라이언트 설정만으로 자동 발송하지 않는다.

저장 오류/예상 밖 예외에는 스케줄러를 정지한다. 재시작이 미기록 Retry-After를 우회하지 않도록 PROCESSING이 하나라도 남으면 목적지 잠금 아래 새 선점을 거절한다. 만료 복구와 결과 재확인/운영 재개는 11-5 범위이며 현재 자동 해제하지 않는다. 단일 활성 작업자 정책, 외부 중복 가능성, 실제 DB/HTTP 검증 전이라는 한계를 유지한다.

## 11-3 Slack 클라이언트 — 2026-09-29

JDK HttpClient와 Jackson으로 요청을 구성하고 전송 결과는 SlackDeliveryResult로 분리한다. DB·재시도 루프를 클라이언트에 넣지 않아 11-4에서 영속 시도/기한과 연결한다. 실제 수신 여부 불명은 성공/미수신으로 추측하지 않는다. 임의 2xx를 성공 처리하지 않고 200/ok만 인정한다.

Webhook은 활성화할 때만 검증하며 URL/파싱 예외 원인/toString을 노출하지 않는다. 정확한 Slack HTTPS 목적지·redirect 금지·응답 4096바이트·전체 응답 완료 대기 한도를 적용한다. 429 헤더가 모호하면 임의 backoff 대신 목적지 중단을 반환한다. 이 중단/대기 값의 DB 반영은 아직 없다.

이번에는 HTTP 대역 단위 테스트만 수행한다. 실제 Slack·TLS·DB/가짜 서버 통합은 11-6에 남기고 기본 알림 false를 유지한다. 상세 분류와 제한은 [Slack 알림 정책](SLACK_NOTIFICATION.md)을 따른다.

## 11-2 알림 영속 기반 — 2026-09-28

V6는 기존 FraudAlert의 상태/evidence를 보존하고 알림 횟수·기한·재시도·안전한 enum 원인·확인 시각·수동 표식을 추가한다. 이전 SENT의 전송 시각은 만들어내지 않는다. 목적지별 제어는 비밀 URL이 없는 단일 SLACK 행으로 분리해 cooldown과 명시적 중단을 보관한다. 재개가 cooldown을 초기화하지 않는다.

Entity는 선점/현재 시도 종료/만료 전이만 제공한다. DB 잠금·현재 시각·목적지 제한을 묶는 트랜잭션 서비스는 후속이다. 만료 시 실패/결과 불명으로 닫고 지연 후 재선점하며 수동 표식이 있으면 새 자동 기회를 주지 않는다. 전송/수동 감사·운영 명령은 아직 구현하지 않는다.

기본 알림 false와 검증 가능한 초기 시간/횟수 설정을 추가했다. 실제 V6 적용·SQL CHECK·JPA 매핑·잠금 검증은 11단계 종료에 남기며 소단계는 컴파일/단위 테스트만 한다. PROCESSING을 모르는 구버전 Alert 작성자를 종료한 뒤 배포해야 한다.

## 11-1 영속 알림 정책 — 2026-09-28

[Slack 알림 정책](SLACK_NOTIFICATION.md)을 후속 구현 계약으로 정했다. 기존 FraudAlert를 정본으로 삼고 Alert commit 뒤 별도 순차 작업자가 선점·HTTP·결과 기록을 수행한다. 이체/FDS 경로에 외부 호출을 추가하거나 별도 Kafka/범용 Outbox를 선행 도입하지 않는다.

응답 유실·처리 기한 만료에는 중복 가능성을 인정하고 제한 재전송한다. 최초 포함 3회 후 운영 확인, 추가 수동 한 번과 감사로 제한한다. Slack 429는 목적지 전체 cooldown을 영속화하고 재시작에도 지킨다. 단일 활성 작업자 범위이며 DB 선점이 외부 메시지 exactly-once나 분산 전역 rate limit을 보장하지 않는다.

이번은 문서 설계만이다. 코드·migration·설정·외부 연결은 변경하지 않았고, 실제 Slack 테스트는 11-6에 남긴다. 11-2에서 기존 데이터를 보존하는 상태/metadata와 목적지 제어 저장 구조를 작성한다.

## 10단계 최종 인수 완료 — 2026-09-28

전체 563개 통과 후 남은 인수를 실제 JAR/JVM으로 검증했다. Windows 가상 콘솔의 비밀값 입력/거절/종료, 새 JVM의 수동 기회 중복 거절, 수동 선점 commit 뒤 프로세스 종료와 타이머 복구, 서버 commit 응답을 중계기에서 유실시킨 실제 TCP 장애 후 PROCESSING 보존/만료 마감을 확인했다. 자세한 네 묶음의 결과·재현 명령은 [인수 결과](STAGE_10_ACCEPTANCE.md)를 따른다.

이로써 10단계 인수 범위를 완료한다. 서버의 COMMIT 응답 관측 후 JDBC 전달을 차단한 시험이며 모든 commit 지점·DB crash·망 분할 시험을 완료한 것은 아니다. 테스트용 단축 기한은 실행 인자로만 지정했다. 앱 기본값·로컬 데이터·운영 활성화 정책은 그대로 유지하고 다음 단계는 Slack 알림 정책 설계다. 하위의 잔여/미검증 설명은 해당 소단계 당시 이력이다.

## 10단계 자동화 검증과 인수 경계 — 2026-09-28

전체 `clean build --offline` 성공: 58개 클래스·563개 테스트, 실패/오류/건너뜀 0, 8분 28초. 격리된 DB에서 V3→V5 보존/제약, 실제 후보 SQL·행 잠금 경쟁·만료 회수, Redis 후 DB 실패 재시도, 수동 감사 rollback, 조회 정렬/스냅샷을 검증했다. Spring 실제 타이머는 대역 서비스로 별도 확인했다.

실제 Redis 오류가 `ERR FDS_WRONG_KEY_TYPE`로 전달되어 분류기를 보완했다. RedisCommandExecutionException 타입에서 정확한 `ERR ` 접두사만 제거하고 알려진 코드 전체 일치만 허용한다. 부분 문자열로 재시도 범위를 넓히지 않는다.

하위 소단계의 미검증 설명은 당시 기록이다. 최신 근거는 [PROGRESS](PROGRESS.md), [복습](STAGE_10_REVIEW.md), [인수 범위](STAGE_10_ACCEPTANCE.md)를 따른다. 실제 대화형 CLI·JVM 재시작·네트워크 commit 응답 유실 시험은 남아 있다. 테스트 DB migration을 로컬 DB 이관/운영 활성화로 해석하지 않는다. 기본 비활성화와 기존 데이터는 유지한다.

## 10-6 제한된 수동 실행 — 2026-09-28

권한 없는 재처리 HTTP API 대신 non-web·Consumer/자동 스캔 비활성화의 대화형 일회 실행을 선택했다. 외부 SHA-256 설정/숨김 입력 공유 비밀값 게이트와 ID 재확인을 적용한다. 호스트와 설정을 바꿀 권한까지 방어하는 보안 모델은 아니다. operator 라벨은 자기 신고 식별자이며 개인 인증/RBAC는 제공하지 않는다. OS 접근 통제/작업 승인 및 앱 시작 시 DB/Flyway 권한은 별도로 필요하다.

V5의 수동 사용 boolean과 거래 PK 감사로 수동 기회 소진을 횟수 설정과 분리한다. 선점 commit 시 기회가 소진되며 crash나 불명 결과에서 환불하지 않는다. 자동 상한 소진·명확한 일시 실패·유효한 기존 metadata·집계 가능 기간 내 거래만 허용한다. 수동 후 자동 예산을 다시 주지 않고 만료는 종료만 한다. 선점/감사 시작과 종료 상태/감사 결과를 같은 트랜잭션으로 묶고 누락 감사 쓰기를 오류로 전파한다. 실제 rollback 보장은 단계 종료 통합 검증에서 확인한다.

운영 방법과 한계는 [FDS_MANUAL_RECOVERY](FDS_MANUAL_RECOVERY.md)를 따른다. 아직 실제 명령이나 V5를 실행하지 않았고 10단계 전체 검증/면접 복습도 남아 있다.

## 10-5 조회 전용 결과 계약 — 2026-09-28

결과 조회는 전용 Controller/Service/DTO로 분리하고 기존 접수 API는 변경하지 않는다. 완료 거래를 메시지 실패 감사보다 우선하고 감사만 있으면 UNKNOWN을 반환한다. 미존재를 실패/대기 상태로 추측하지 않는다. 감사는 FINAL_FAILURE/FAILED 중 createdAt DESC/id DESC로 최신 한 건을 고른다.

여러 SELECT 사이의 상태/Alert 개수 불일치를 피하도록 REQUIRES_NEW/readOnly/REPEATABLE_READ를 선언했다. 이는 단위 테스트에서 선언만 확인한 것으로 실제 PostgreSQL 스냅샷 검증을 대신하지 않는다. 조회 전용 Controller의 예외 처리로 DB/트랜잭션 경계 오류를 503으로 변환해 기존 API 오류 계약에 영향을 주지 않는다.

기존 FdsFailure/TransferDltErrorCode 허용 목록의 코드만 응답에 노출하고 미확인 문자열은 일반 코드로 치환한다. Entity·계좌번호·예외 원문·Kafka 위치·evidence는 반환하지 않는다. no-store를 쓰지만 인증/인가나 데이터 소유권 검증은 아직 없으므로 공개 운영 API로 사용하지 않는다. 실제 DB 조회/정렬/스냅샷은 단계 종료 검증 대상이다.

## 10-4 제한된 순차 스캔 — 2026-09-27

FDS/복구 두 설정이 모두 true인 경우에만 @EnableScheduling과 스케줄러 Bean을 등록한다. 최초 대기와 fixed delay는 동일한 scan-interval(기본 30초)이다. fixed rate/비동기 병렬 배치 대신 완료 후 대기로 단일 인스턴스의 중첩 예약 실행을 피한다. 실행 중 호출의 강제 중단이나 배치 전체 소요 시간 상한은 보장하지 않는다.

후보 조회는 DB statement_timestamp()와 설정 유예/배치 상한을 사용해 ID만 반환하는 독립 읽기 트랜잭션이다. 후보를 찾았다는 사실이 소유권은 아니며 거래별 recover에서 잠금과 최신 조건을 확인한다. 만료/횟수 초과 행을 후보에서 제외하지 않아 종료 처리가 가능하게 한다. 기한 없는 기존 PROCESSING은 제외한다. 완료 시각/ID 순서의 작은 순차 배치이며 고정된 선두의 장기 경합/반복 장애에 대한 공정성이나 분산 전역 배치 상한은 보장하지 않는다.

개별 RuntimeException은 안전한 타입/ID만 기록하고 다음 후보를 진행한다. 조회 장애는 그 회차를 종료해 다음 예약에 다시 조회한다. interrupt 시 다음 작업을 시작하지 않는다. 소단계 검증은 모의 DB/타이머로 쿼리 바인딩·예약 등록·실패 격리만 확인하며 실제 SQL 실행·스레드 타이밍·DB 경쟁의 증거로 표현하지 않는다.

## 10-3 공통 선점과 보수적 실패 분류 — 2026-09-27

Listener의 최초 실행과 복구 실행은 Entity의 공통 claimFds와 같은 Redis/종료 경로를 사용한다. 복구 단건 조회만 FOR UPDATE SKIP LOCKED로 경합 행을 건너뛰며 실제 DB 행 잠금을 공유한다. DB 정본 완료 시각은 바꾸지 않고 최초 포함 3회/집계 기간 제한을 적용한다. 유예된 PENDING, 시각이 된 확인된 일시 실패, non-null 기한 만료 PROCESSING만 복구한다. 완료/영구 실패/기한 없는 기존 PROCESSING은 건드리지 않는다. 만료된 마지막 시도는 종료해 영구 PROCESSING을 피한다.

Redis 연결/명령 timeout 타입과 DB SQLState 40001/40P01/55P03/08001만 재시도한다. TransactionSystemException과 08006/08007/40003은 결과 불명으로 보수적으로 취급해 별도 조회 후에도 현재 PROCESSING을 추측 변경하지 않는다. Lua 오류는 알려진 정확한 코드만 고정 안전 코드로 바꾸며 포괄 오류는 재시도하지 않는다. Redis 반영 뒤 실패는 동일 정본 거래로 재호출하되 당시 집계 결과가 같다고 보장하지 않는다.

단건 recover 진입점은 내부 서비스이며 인증 없는 HTTP API나 운영자용 수동 재처리 명령이 아니다. 기본 복구 비활성화와 스케줄러 미구현을 유지한다. 컴파일·관련 단위 79개만 통과했다. 실제 SKIP LOCKED/동시 회수/commit 불명/rollback은 10단계 종료 검증으로 남기며 V4와 실제 데이터는 이번 작업에서 적용·변경하지 않았다.

## 10-2 복구 metadata와 기한 기반 종료 — 2026-09-27

V4는 nullable 시작/기한/재시도 시각과 일관성 CHECK만 추가한다. 기존 PROCESSING 일괄 실패 변환은 안전 검토에서 차단되어 적용하지 않았다. 기존 상태·횟수·원인을 보존하고 기한 없는 행은 자동 만료/회수로 추측하지 않는다. 데이터 이관은 별도 승인이 필요하며 배포 전 구버전 작성자/진행 중 작업을 모두 종료한다.

Entity는 시도 번호와 PROCESSING, 시작 이상·기한 미만의 시각으로 종료 권한을 확인한다. 기존 최초 처리 경로에도 DB clock_timestamp()를 연결해 잠금 대기/Alert 저장 중 흐른 시간을 반영한다. Alert 저장 전후 검사로 기한이 지난 최종 상태 쓰기를 거절한다. 실행 중 스레드/Redis 호출을 취소하거나 DB commit 시각까지 엄격한 기한을 보장하는 것은 아니다.

복구 설정은 기본 비활성화이고 범위 검증 및 시도별 다음 재시도 시각 계산만 제공한다. 오류 허용 목록·재선점·스케줄러·조회는 후속이다. 컴파일과 관련 단위 44개만 통과했으며 V4 실제 적용·DB rollback/경쟁은 대단계 종료 검증으로 남긴다.

## 10-1 복구·조회 정책 — 2026-09-27

[FDS_RECOVERY](FDS_RECOVERY.md)를 후속 구현의 기준으로 정리했다. 자동 복구 초기값은 30초 fixed delay/20건, PENDING 유예 30초, 60초 처리 기한, 최초 포함 3회와 30/60초 재시도다. 확인된 일시 장애만 대상이고, 현재 포괄 실패 코드는 자동 재시도 근거로 삼지 않는다. 처리권/기한 검증을 DB 저장 경계에 적용하며 스레드/Redis 호출의 강제 취소를 보장하지 않는다.

과거 창의 DB 재구성은 이번 범위에서 제외한다. 이력 부족/유실/기간 초과는 평가 불가 사유를 남기며 기존 Alert를 보존한다. 조회는 이체 COMPLETED와 별도 FDS 결과를 분리하고 메시지 단위 FINAL_FAILURE를 요청 전체의 영구 실패로 표현하지 않는다. 공개 수동 재처리 API는 만들지 않으며 권한/운영 기록을 갖춘 제한된 수동 진입점은 해당 소단계에서 정한다.

이번 변경은 문서뿐이다. 9단계 코드의 동작이 바뀌거나 10단계 정책을 테스트했다는 뜻이 아니다. 초기 시간/횟수는 교육용 설정 기준이고 성능 측정 결과가 아니다.

## 9단계 종료 검증 — 2026-09-26

격리된 Redis 7.4.2/PostgreSQL 16.4 통합 테스트 17개와 기존 PostgreSQL/Kafka 회귀를 포함한 전체 clean build --offline가 성공했다. 47개 클래스·432개 테스트, 실패/오류/건너뜀 0, 13분 10초다. 단계 소단계 때 미검증이었던 Lua 실행·중복/동시 집계·키 손상/만료·DB UNIQUE 경쟁·최초 선점·Alert/상태 rollback·Listener의 이체 실패 격리를 확인했다. 일부 과거 이력/경계는 격리된 데이터 fixture로 구성했고 실패 기록 장애는 서비스 예외 주입으로 재현했다.

하위 절의 미검증 표현은 당시 기록이다. 현재 검증 결과는 PROGRESS와 STAGE_9_REVIEW를 따른다. 기본 Consumer/FDS false는 유지하며 로컬/운영 소비를 시작하지 않았다. 자동 복구·장기 지연 재평가·외부 알림·실제 탐지 정확도·모든 장애에서의 원자성을 보장하지 않는다. 다음 10단계에서 복구/조회 정책부터 정한다.

## 9-6 FDS 연결과 최초 처리권 — 2026-09-26

기존 AFTER_COMMIT 검증 뒤 선택적으로 FDS Bean을 호출하며 aggregation.enabled=false를 유지한다. 조정 서비스는 NOT_SUPPORTED, begin/finish/fail은 별도 Bean의 REQUIRES_NEW/READ_COMMITTED/10초다. 짧은 거래 행 잠금으로 PENDING만 PROCESSING으로 선점하고 시도 횟수를 증가시킨다. Redis 호출 중 DB 트랜잭션/행 잠금을 유지하지 않는다. DB의 완료 시각/금액/계좌를 정본으로 집계해 이벤트 시각 변조와 PostgreSQL timestamp 정밀도 차이를 피한다.

종료에서 다시 거래 행 잠금과 현재 시도 번호를 확인하고, FraudAlertService의 MANDATORY 메서드로 Alert와 최종 FDS 상태를 같은 트랜잭션에 저장한다. 9-5의 독립 REQUIRES_NEW 진입점은 유지하되 연결 경로에서는 사용하지 않는다. AVAILABLE의 평가/저장 성공은 COMPLETED이며 정상 거래 보증이 아니다. WARMING_UP은 탐지 Alert를 저장하면서 FAILED/FDS_INSUFFICIENT_HISTORY로 기록한다.

오류 시 별도 fail 트랜잭션은 자신이 소유한 PROCESSING만 FAILED/FDS_PROCESSING_FAILED로 바꾼다. 이미 commit된 COMPLETED나 다른 시도는 덮어쓰지 않는다. 실패 기록 오류는 원래 예외에 suppressed로 붙여 Listener에서 기록한다. begin commit 결과가 불명확하면 소유권을 추측하여 실패로 바꾸지 않는다. DB에는 고정 실패 코드만 저장한다.

FAILED/PROCESSING 자동 재진입은 제공하지 않는다. JVM 종료·DB 장애로 남은 상태의 회수와 시도 기한·최대 횟수·장기 지연 재평가는 10단계에서 다룬다. 현재 최초 선점·시도 확인이 lease 기반 회수나 Redis/DB 원자성을 보장하는 것은 아니다. warmup 당시 과거 이력은 기다리는 것만으로 복원되지 않는다. 실제 잠금·원자적 저장·실패 격리는 단계 종료 통합 검증으로 확인할 사항이다.

## 9-5 FraudAlert 저장 경계 — 2026-09-26

FraudAlertService는 집계 스냅샷을 평가하고 commit된 거래의 완료 상태·출금 계좌·밀리초 완료 시각을 확인한다. 같은 호출의 MATCHED들을 REQUIRES_NEW/READ_COMMITTED/10초에 저장한다. Listener에서 별도 Bean 프록시를 통해 호출하는 연결은 다음 범위다. 실제 트랜잭션 검증은 대단계 종료에 한다.

조회 후 save만으로 경쟁을 방어하지 않고 기존 uk_fraud_alert_transfer_rule을 대상으로 INSERT ON CONFLICT DO NOTHING을 사용한다. 이후 문장으로 저장된 행을 조회하고 계좌 일치를 확인한다. 최초 evidence·점수·검토/알림 상태를 보존하며 광범위한 무결성 예외를 중복 성공으로 삼키지 않는다. V1 변경은 필요 없다.

app.fds.alert의 frequency-score=40, amount-score=60, recipient-score=50은 0~100 교육용 고정 등급이다. 경험적 튜닝이나 실제 확률 근거는 없으며 합산하지 않는다. JSONB 근거에는 평가 시각/관측 시각/이력 시작·상태, 실제 규칙 창(ISO Duration), 규칙·관측값·임계값·>=·MATCHED·점수·schemaVersion=1을 남긴다. 관측값/임계값은 부동소수점 변환 없이 십진 문자열로 보존한다.

WARMING_UP도 MATCHED Alert는 저장하지만 FDS 상태는 변경하지 않는다. 서비스의 빈 목록은 정상 판정이 아니다. Redis와 DB의 원자성, Slack 전송, 선점/복구는 이 저장 서비스만으로 제공하지 않는다. 기본 활성화 여부와 후속 연결 상태는 PROGRESS를 따른다.

## 9-4 순수 규칙 평가 — 2026-09-25

세 규칙을 모두 평가하며 설정 가능한 임계값에 대해 >=를 사용한다. 판단 근거는 불변 스냅샷과 규칙별 관측값·임계값·실제 window로 반환한다. 별도 Redis/DB 호출 없이 계산하며 Alert 저장은 하지 않는다. WARMING_UP 미달은 INSUFFICIENT_HISTORY, AVAILABLE 미달만 NOT_MATCHED다. 이력 부족이어도 이미 관측된 양수 집계가 기준을 넘으면 MATCHED로 반환하되 이력 상태는 그대로 보존한다. 평가 결과에 위험 점수나 전체 정상 상태를 임의로 부여하지 않는다. 상세 계약은 [FDS 집계 계약](FDS_AGGREGATION.md)을 따른다.

## 9-3 집계 계약 — 2026-09-25

9-2에서 남겼던 지연·동일 시각·보존·유실 기본 정책을 [FDS_AGGREGATION.md](FDS_AGGREGATION.md)에 정리하고 집계 저장소를 구현했다. Lua는 거래 등록과 관측 자료 조회를 직렬화하고 Java는 정확한 BigDecimal 집계를 수행한다. 작성 당시 규칙 평가는 후속이었고 이후 9-4에서 구현했다. Redis/Lua 실제 검증·Alert 저장·Listener 연결은 아직이다. 9-2의 미확정 기록은 당시 이력이고 최신 기본 계약은 위 문서를 따른다.

## 9-2 Redis 연결 준비 — 2026-09-25

Redis starter와 Spring Boot의 기본 Lettuce/StringRedisTemplate 자동 구성을 사용한다. 커스텀 직렬화·연결 Bean은 아직 필요하지 않으므로 추가하지 않는다. Redis Repository는 사용하지 않아 스캔을 비활성화한다.

공통 connect-timeout/timeout은 초기값 2초다. local은 localhost와 기존 REDIS_PORT(16379 기본값), prod는 필수 REDIS_URL을 사용한다. 인증/TLS가 필요한 환경은 해당 URL 또는 Boot Redis 설정으로 주입하며 비밀값을 Git에 저장하지 않는다. 기존 test 프로필에서는 Redis 자동 구성을 제외해 개발 PC의 Redis와 분리하고, 9단계 실제 Redis 테스트 구성 시 격리된 컨테이너 설정으로 대체한다.

9-1의 기본 방향은 completedAt·현재 거래 포함·(t-window, t]·transferId 멱등성·규칙별 Alert다. 지연/동일 시각 처리와 보존/유실 정책은 미확정이다. 이번 연결 설정은 집계 알고리즘이나 Redis/PostgreSQL 원자성을 제공하지 않는다.

## 문서 기반 작업 인수인계

프로젝트의 현재 상태는 `docs/PROGRESS.md`에서 관리한다. 다른 PC나 새 Codex 작업은 `AGENTS.md`에 정의된 순서로 문서를 읽고, 작업 완료 시 실제 검증 결과와 다음 작업을 갱신한다.

이 문서는 확정된 선택과 현재 동작을 기록한다. 설계만 완료한 정책은 적용 상태를 별도로 표시한다. 이후 단계의 미결정 항목과 완료 기준은 [프로젝트 개요 10절](PROJECT_OVERVIEW.md)에 두고, 해당 단계에서 정책이 확정되면 선택 이유와 함께 이 문서에 반영한다. 설계 완료를 기능 구현이나 검증 완료로 표시하지 않는다.

## 학습 중심 협업

기본 동작은 구현이 아니라 가이드 제공이다. 사용자가 파일 변경을 명시적으로 요청하지 않으면 설계 이유, 구현 순서, 선택지와 trade-off를 설명하고 코드는 수정하지 않는다. 명시적인 구현 요청이 있을 때만 현재 단계에 맞춰 최소 범위를 변경한다.

## 단계별 구현

기능을 한 번에 만들지 않는다. 현재 단계에 필요한 코드와 의존성만 추가하고, 다음 단계의 빈 클래스·인터페이스·TODO 파일을 만들지 않는다.

## Java 버전

프로젝트는 Java 21 toolchain을 사용해 컴파일러와 사용 가능한 JDK API를 Java 21로 고정한다. 7단계 착수 전 지원 중인 Spring Boot 3.5.16으로 업그레이드했으며, 호환 범위에 있는 기존 Gradle Wrapper 8.10.2는 유지한다.

Gradle Wrapper 배포 파일에는 공식 SHA-256 checksum을 고정해 다른 PC나 CI에서 내려받은 Gradle 바이너리의 무결성을 검증한다. Windows에서는 `gradlew.bat`, Linux와 macOS에서는 실행 권한이 기록된 `gradlew`를 사용한다.

## 로컬 인프라

로컬 개발 환경은 Docker Compose로 PostgreSQL, Redis, 단일 Kafka KRaft broker, Kafka UI를 제공한다. 각 저장소 서비스는 named volume을 사용하고, 애플리케이션이 구현되기 전에는 Compose에 Spring Boot 컨테이너를 포함하지 않는다. Kafka는 컨테이너 내부 연결용 `kafka:9092`와 호스트 개발 도구 연결용 `localhost:9092`를 분리한다.

개발 PC의 Windows 예약 포트 범위에 `6379`가 포함되어 있어 Redis의 호스트 포트는 `16379`를 사용한다. 컨테이너 내부 포트는 표준 `6379`를 유지한다.

개발 PC에서 실행 중인 PostgreSQL과의 충돌을 피하기 위해 Compose PostgreSQL의 호스트 포트는 `15432`를 사용한다. 컨테이너 내부 포트는 표준 `5432`를 유지한다.

로컬 인프라 포트는 `127.0.0.1`에만 바인딩해 같은 네트워크의 다른 장치에 PostgreSQL, Redis, Kafka, Kafka UI가 노출되지 않도록 한다.

프로젝트 루트의 `.env`를 Docker Compose와 Spring `local` 프로필이 함께 읽는다. PostgreSQL 데이터베이스·사용자·비밀번호·호스트 포트와 Kafka 외부 포트를 한 계약으로 관리해 컨테이너 설정과 애플리케이션 접속 정보가 어긋나지 않게 한다. `prod` 프로필은 저장소 기본 비밀값을 사용하지 않고 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`를 실행 환경에서 명시적으로 받는다.

로컬 `.env`는 `SharedEnvPropertySourceLoader`와 `.sharedenv` 확장자 힌트로 읽는다. 별도의 dotenv 라이브러리 대신 Compose와 동일한 의미를 갖는 작은 공통 문법만 허용한다. 따옴표 없는 `KEY=value`, ASCII 영문·숫자와 `_ . / : @ % + , = ! ? -`, 빈 값·빈 줄·줄 전체 주석만 허용한다. 공백·인라인 주석·따옴표·치환·escape·중복 키는 값 노출 없이 줄 번호와 함께 시작 오류로 처리한다. 운영환경 변수의 문자 집합은 제한하지 않는다.

## Testcontainers Docker API 호환성

Spring Boot 3.5.16 업그레이드 후에도 Docker Engine 29 환경에서 재현 가능한 Testcontainers 연결을 위해 Gradle `test` 작업에 `api.version=1.44` 시스템 속성을 전달한다. 개발자별 환경 변수에 의존하지 않아 다른 PC에서도 동일한 테스트 설정을 사용하도록 한다.

## Kafka 클라이언트 기본 설정

### Kafka를 선택한 이유와 비용

동기 HTTP 요청 안에서 이체 트랜잭션을 처리하는 구조도 가능하다. 이 프로젝트는 요청 접수와 실제 처리를 분리하고, 큐를 통한 부하 흡수와 장애 후 재전달·멱등 처리를 학습하기 위해 Kafka를 선택했다. 그 대가로 처리 완료 지연, 결과 조회, 중복 전달과 실패 추적·운영 복잡성이 생긴다. Kafka를 사용한다는 사실만으로 동기 방식보다 빠르거나 고가용성이라고 주장하지 않는다. 요청 접수 시간과 완료 시간, 특정 계좌 집중 부하·장애 복구는 12단계에서 측정한다.

### Producer와 접속 설정

Spring Kafka 버전은 Spring Boot dependency management에 맡긴다. Producer는 `acks=all`과 Kafka idempotence를 활성화해 Producer 재시도 과정의 중복 가능성을 줄인다. 이는 Consumer의 중복 처리까지 해결하지 않으므로 비즈니스 멱등성은 계속 `requestId`와 DB UNIQUE 제약조건으로 보장한다.

로컬 Kafka는 `localhost:9092`를 기본값으로 사용하고 운영환경은 `KAFKA_BOOTSTRAP_SERVERS` 환경변수를 필수로 받는다. Topic 이름은 Java 코드에 반복하지 않고 `app.kafka.topics.transfer-command` 사용자 정의 설정에서 관리한다. 현재 메시지 계약과 직렬화, Producer·Consumer 설정은 아래 절에 기록한다.

## TransferCommand 메시지 계약

이체 명령은 Java record로 만들고 JSON payload에는 `requestId`, `sourceAccountId`, `targetAccountId`, `amount` 네 필드만 포함한다. 재시도 시 같은 비즈니스 요청임을 식별할 수 있도록 `requestId`는 외부 요청에서 전달받은 UUID를 유지하며, 전체 계좌번호나 Entity·상태값은 메시지에 포함하지 않는다.

메시지 생성 시 필수값, 양수 계좌 ID, 서로 다른 출금·입금 계좌, 양수 금액과 정수부 최대 17자리·유효 소수부 최대 2자리를 검증한다. Producer는 출금 계좌 ID의 문자열을 Kafka key로 사용해 같은 출금 계좌의 명령이 같은 partition으로 전달되도록 한다. 입금 계좌까지 포함한 전체 동시성 정합성은 Kafka key에 의존하지 않고 Settlement의 PostgreSQL 비관적 잠금으로 보장한다.

JSON payload를 Java 클래스 경로에 종속시키지 않고 네 필드의 계약으로 다룬다. 실제 Kafka Serializer 헤더와 전송 결과는 Producer 통합 테스트로 검증했다.

HTTP DTO와 Kafka 명령의 두 계좌 ID에는 공통 `StrictLongDeserializer`를 적용한다. 양수 검증 전에 `2.9`가 `2`로 잘리는 일을 막기 위해 JSON 정수 토큰과 Long 범위만 허용한다. `2.0`, `2e0`, 문자열 `"2"`도 거부하며, HTTP에서는 400, Kafka에서는 기존 ErrorHandlingDeserializer와 fail-closed 정책으로 처리한다. Spring MVC ObjectMapper 설정만 변경하면 Kafka의 독립 mapper에 적용되지 않으므로 필드 계약으로 고정한다.

## 이체 요청 API와 Kafka 발행 경계

이체 요청 API는 PostgreSQL에 `AccountTransfer`를 저장하거나 계좌 존재 여부를 조회하지 않고 TransferCommand 발행만 담당한다. DB 저장과 Kafka 발행을 한 요청에서 함께 수행하는 dual-write를 피하고, 실제 계좌 조회·잠금·상태 저장은 Settlement Consumer의 단일 DB 트랜잭션에서 처리한다.

Producer는 String으로 변환한 출금 계좌 ID를 key, TransferCommand JSON을 value로 발행한다. Java 클래스 경로가 포함된 타입 헤더는 비활성화한다. HTTP API는 Broker ack를 최대 5초 기다린 뒤 성공한 경우에만 `202 Accepted`를 반환하며 이 응답은 이체 완료가 아니라 처리 요청 접수를 의미한다.

`send-timeout=5s`는 `send()`가 반환한 Future의 ACK 대기 한도다. 그 전의 metadata·buffer 대기는 `spring.kafka.producer.properties.max.block.ms=1000`으로 별도 제한한다. 기본 Kafka 대기 예산의 합은 최대 6초이며 직렬화·Producer 초기화·스레드 스케줄링과 HTTP 처리 시간까지 포함한 절대 6초 응답 SLA는 아니다. 응답 후에도 Kafka 내부 전송이 완료될 수 있으므로 timeout을 확정 미접수로 해석하지 않는다.

발행 실패나 시간 초과는 `503 TRANSFER_REQUEST_UNAVAILABLE`로 변환하고 Kafka 같은 내부 기술과 예외 상세를 클라이언트에 노출하지 않는다. 제한 시간 이후 메시지가 뒤늦게 저장될 수 있으므로 클라이언트는 동일한 `requestId`로 재시도해야 하며, 최종 중복 이체 방어는 Settlement의 requestId 조회와 DB UNIQUE 제약조건이 담당한다.

## Kafka Producer 통합 테스트

Producer 통합 테스트는 로컬 Docker Compose Kafka에 의존하지 않고 Testcontainers Kafka와 `@ServiceConnection`을 사용한다. 테스트마다 재현 가능한 Topic 상태를 확보하기 위해 `transfer-command` Topic을 Spring Kafka `NewTopic`으로 명시적으로 생성하며, 실제 Producer가 Broker ack를 받은 뒤 문자열 Consumer로 레코드를 읽는다.

Consumer는 payload를 특정 Java 타입으로 역직렬화하지 않고 raw JSON 문자열로 받아 메시지 key, 네 필드 JSON 계약과 `__TypeId__` 헤더 부재를 검증한다. 이를 통해 Producer와 같은 타입 설정을 공유해 생길 수 있는 거짓 양성을 피한다. 이 테스트용 Consumer는 검증 도구이며, 애플리케이션 Consumer의 manual ack와 Settlement 처리는 별도 Consumer 통합 테스트에서 검증한다.

## Kafka Consumer와 offset commit 경계

애플리케이션 Consumer는 `settlement` Group에서 Kafka auto commit을 끄고 `MANUAL_IMMEDIATE` ack mode를 사용한다. Producer가 Java 타입 헤더를 보내지 않으므로 Consumer는 제한된 trusted package의 `TransferCommand`를 기본 역직렬화 타입으로 사용하며 타입 헤더를 신뢰하지 않는다.

Kafka Listener는 `TransferCommandHandler`가 정상 반환한 다음에만 `Acknowledgment.acknowledge()`를 호출한다. 현재 구현인 SettlementService는 Spring 트랜잭션 proxy의 DB commit과 동기 후속 콜백 처리가 끝난 뒤 반환한다. 그 다음 Listener 내부에서 ACK하고 Listener가 반환하므로 DB commit 이후 offset commit 순서를 유지한다. Handler가 예외를 던지면 acknowledge하지 않아 재전달 가능성을 남긴다.

Settlement가 없는 Consumer가 메시지를 정상 처리한 것처럼 acknowledge하면 이체 명령이 유실되므로 Consumer 활성화 설정의 기본값은 `false`로 시작했다. 현재 Testcontainers 통합 테스트에서는 Consumer를 활성화하고 실제 SettlementService로 PostgreSQL 잔액과 완료 거래를 반영한 뒤 committed offset이 증가하는 정상 경로를 검증한다. 로컬·운영 기본값은 Retry와 DLT 정책이 없는 실패 명령의 반복 처리를 피하기 위해 계속 `false`로 유지하며, Retry와 DLT는 8단계까지 미리 구현하지 않는다.

Consumer를 명시적으로 활성화한 환경에서 Handler 처리 실패나 JSON 역직렬화 실패가 발생하면 임시 fail-closed 오류 처리기가 listener container를 정지하고 해당 offset을 commit하지 않는다. 역직렬화 오류도 Container 오류 처리 경계까지 전달되도록 key와 value에 `ErrorHandlingDeserializer`를 사용한다. 오류 처리기는 고정 ID를 가진 이체 Consumer 전용 Listener factory에만 적용해 향후 추가될 다른 Listener까지 함께 멈추지 않게 한다. 이는 메시지를 조용히 건너뛰거나 무한 반복하는 것보다 안전한 6단계 임시 정책이며, 8단계에서 오류 분류·제한 재시도·DLT·감사 기록을 포함한 정식 정책으로 교체한다.

## 초기 데이터베이스 스키마

금액과 잔액은 `NUMERIC(19, 2)`, 외부 요청 식별자는 PostgreSQL `UUID`, 시간은 `TIMESTAMP WITH TIME ZONE`으로 저장한다. 상태값은 JPA 문자열 enum과 대응할 수 있도록 `VARCHAR`와 CHECK 제약조건을 사용한다. FDS 판단 근거는 구조화된 조회와 확장을 위해 JSONB 객체로 저장한다.

PostgreSQL `NUMERIC(19, 2)`는 소수 셋째 자리 이하를 오류로 거절하지 않고 반올림하므로, 도메인 생성 시 정수부 최대 17자리와 유효 소수부 최대 2자리를 검증한다. 현재 Account·Transfer 요청 DTO에도 `@Digits(integer = 17, fraction = 2)` 검증을 적용해 입력 경계와 도메인 경계를 함께 보호한다.

금융·감사 기록이 계좌나 거래 삭제에 따라 연쇄 삭제되지 않도록 FK는 `ON DELETE RESTRICT`를 사용한다. Kafka 중복 처리는 `account_transfer.request_id` UNIQUE, FDS 재처리 중복은 `(fraud_alert.transfer_id, fraud_alert.rule_code)` UNIQUE로 방어한다.

## JPA Entity 매핑

Entity 연관관계는 필요한 방향에서만 참조하는 단방향 `ManyToOne LAZY`로 구성하고 cascade 삭제를 사용하지 않는다. 상태값은 `EnumType.STRING`, 금액은 `BigDecimal`, 시간은 `Instant`, FDS 판단 근거는 Hibernate JSON 타입을 사용해 PostgreSQL JSONB에 매핑한다. Entity는 protected 기본 생성자와 명시적인 정적 팩터리를 사용하고 공개 setter는 제공하지 않는다.

## Repository 조회와 잠금

일반 계좌 조회와 잠금 조회의 의도를 구분하기 위해 `findByIdForUpdate`에만 `PESSIMISTIC_WRITE`를 적용한다. 이 메서드는 활성 트랜잭션 안에서 사용하고, 실제 이체 단계에서는 두 계좌 ID를 정렬한 뒤 같은 순서로 호출한다. requestId와 FDS 규칙 중복은 Repository 사전 조회를 제공하되 최종 동시성 방어는 DB UNIQUE 제약조건에 맡긴다.

## Account API 경계

JPA Entity를 HTTP 요청과 응답에 직접 사용하지 않고 Java record DTO로 API 계약을 분리한다. 계좌 생성 요청은 Bean Validation으로 필수값, 계좌번호 최대 50자, 잔액 0 이상, 정수부 최대 17자리와 소수부 최대 2자리를 검증한다. 응답 DTO는 식별자, 계좌번호, 잔액, 생성·수정 시각만 노출한다.

계좌번호는 앞뒤 공백을 제거한 값을 저장하고 중복 확인에도 같은 값을 사용한다. 생성은 쓰기 트랜잭션, 단건 조회는 읽기 전용 트랜잭션으로 처리하며 일반 조회에는 비관적 잠금을 사용하지 않는다. 중복 계좌번호는 사전 조회로 빠르게 안내하되 동시 요청의 최종 방어는 DB UNIQUE 제약에 맡기고, insert를 `saveAndFlush`로 실행해 제약 위반을 명시적인 업무 예외로 변환한다.

Controller는 HTTP 요청 검증과 상태 코드 조립만 담당하고 업무 처리는 Service에 위임한다. 전역 예외 처리는 입력 오류, 계좌 미존재, 계좌번호 중복과 예상하지 못한 오류를 공통 `code`·`message` 형식으로 변환하며, 내부 예외 정보는 API 응답에 노출하지 않는다.

Account Service의 분기와 Repository 상호작용은 Mockito 단위 테스트로 확인하고, HTTP 계약과 validation·오류 변환은 `@WebMvcTest` MockMvc 슬라이스 테스트로 확인한다. 실제 Repository와 PostgreSQL 제약조건은 기존 Testcontainers 통합 테스트가 담당해 각 계층의 책임을 중복 없이 검증한다.

`saveAndFlush`에서 발생한 모든 `DataIntegrityViolationException`을 계좌번호 중복으로 오인하지 않는다. Hibernate 예외 원인에서 실제 제약 이름이 `uk_account_account_number`인 경우에만 `DuplicateAccountNumberException`으로 변환하고, 잔액 CHECK 등 다른 무결성 위반은 원래 예외로 전파한다. 통합 테스트는 PostgreSQL `SHARE` 테이블 잠금으로 두 동시 요청이 사전 중복 조회를 모두 통과하고 INSERT에서 대기한 상태를 만든 뒤, 실제 UNIQUE 제약에서 진 요청이 이 업무 예외로 변환되는지 검증한다.

## Account 잔액 변경 도메인 규칙

계좌 잔액은 공개 setter나 Service의 직접 계산으로 변경하지 않고 `Account.withdraw()`와 `Account.deposit()`을 통해서만 변경한다. 두 메서드는 공통으로 양수 금액과 `NUMERIC(19, 2)` 정밀도를 검증하며, 출금은 잔액 부족을 별도 비즈니스 예외로 구분한다.

입금은 현재 잔액과 입금액을 더한 임시 결과에 금액 범위 검증을 완료한 뒤에만 Entity 상태에 대입한다. 따라서 최대 잔액 초과나 잘못된 금액으로 예외가 발생해도 기존 잔액을 유지한다. Settlement가 비관적 잠금으로 조회한 영속 Account에 이 도메인 메서드를 호출하면 별도의 `save()` 없이 트랜잭션 commit 시 JPA dirty checking으로 잔액이 반영된다.

## AccountTransfer 완료 상태 전이

새 AccountTransfer는 `REQUESTED`, FDS 상태 `PENDING`, FDS 시도 횟수 0으로 시작한다. 도메인 객체에서 `complete(databaseTime)`를 호출하면 이체 상태를 `COMPLETED`로 변경하고 완료 시각을 기록하며, FDS 상태는 이후 단계에서 처리할 수 있도록 `PENDING`으로 유지한다.

Entity는 `REQUESTED → COMPLETED` 전이만 허용하고 이미 완료된 Entity의 반복 완료는 상태 전이 예외로 거절한다. Kafka 중복 명령에 대한 멱등성은 Entity 메서드를 반복 호출해서 처리하지 않고 Settlement Service가 requestId로 기존 완료 거래를 조회해 변경 없이 정상 반환하는 방식으로 분리한다.

## Settlement 정상 이체 트랜잭션

SettlementService는 `TransferCommandHandler`를 구현하고 공개 `handle()` 메서드 전체를 하나의 Spring 쓰기 트랜잭션으로 실행한다. 두 계좌는 이체 방향과 무관하게 ID 오름차순으로 `findByIdForUpdate`를 호출해 잠금 순서를 통일하고 교착상태 가능성을 줄인 뒤, 명령의 ID를 기준으로 출금·입금 역할을 다시 매핑한다.

잠긴 영속 Account에는 `withdraw()`와 `deposit()`만 호출하고 별도 `save()`를 사용하지 않으며, 신규 거래는 `insertCompleted()`로 완료 상태를 직접 저장한다. 잔액 변경이나 거래 저장 중 예외가 발생하면 같은 트랜잭션에서 모두 rollback된다. Testcontainers 통합 테스트에서는 실제 Consumer와 연결했으며, 로컬·운영 Consumer는 Retry·DLT가 추가되기 전까지 기본 비활성화 상태를 유지한다.

잠금 대기나 비정상적으로 긴 DB 작업이 Consumer 스레드를 무기한 점유하지 않도록 Settlement 트랜잭션 timeout을 설정으로 관리하며 기본값은 10초다. timeout으로 실패한 처리도 정상 완료로 간주하지 않고 전체 rollback한 뒤 Consumer 오류 경계로 전파한다.

## TransferCompletedEvent 계약과 발행 경계

완료 이벤트는 JPA Entity를 직접 전달하지 않고 `eventId`, `eventVersion=1`, `transferId`, `requestId`, 두 계좌 ID, 금액과 완료 시각만 담는 불변 record로 정의한다. 정상 신규 이체는 INSERT에서 완료 행을 반환받은 뒤 같은 Settlement 트랜잭션 안에서 이벤트를 한 번 발행하며, 완료된 중복 명령과 발행 이전 실패에서는 이벤트를 발행하지 않는다.

`ApplicationEventPublisher.publishEvent()` 호출 자체는 DB commit 완료를 의미하지 않는다. Listener는 `@TransactionalEventListener(phase = AFTER_COMMIT)`를 사용하고 트랜잭션 밖 발행에는 실행되지 않는 기본 `fallbackExecution=false`를 유지한다. 따라서 Settlement 트랜잭션 안에서는 실행되지 않고 commit 성공 후에만 실행되며 rollback 시에는 실행되지 않는다.

7-3에서는 Listener가 별도 Bean인 `TransferPostCommitService`로 위임한다. 서비스의 공개 진입점은 `REQUIRES_NEW`, `readOnly=true` 트랜잭션을 시작하고 commit된 AccountTransfer를 ID로 재조회한다. 거래가 완료 상태이고 완료 시각이 있으며 요청 ID·두 계좌 ID·금액이 이벤트와 같은지 확인하므로, 새 트랜잭션 경계만 선언한 의미 없는 placeholder가 아니라 이후 FDS가 사용할 commit 결과를 검증하는 역할을 갖는다.

후속 처리에서 `RuntimeException`이 발생하면 Listener는 eventId와 transferId를 문맥으로 추가하고 예외를 기록한 뒤 다시 던지지 않는다. 서비스 트랜잭션 밖에서 잡으므로 새 트랜잭션의 rollback이 먼저 끝난다. 이 catch의 목적은 업무 식별자를 포함한 실패 기록과 애플리케이션 차원의 후속 실패 처리 책임을 명시하는 것이다. 현재는 실패 상태를 저장하거나 재시도하지 않는다.

2026-09-11 정정: 현재 Spring의 일반 트랜잭션 경로에서 `@TransactionalEventListener(AFTER_COMMIT)`는 `TransactionSynchronization.afterCompletion(STATUS_COMMITTED)`으로 실행된다. 그 호출 경계는 예외를 잡아 로그로 기록한다. 직접 등록한 `TransactionSynchronization.afterCommit()`의 예외 전파와 혼동해, Listener catch가 없으면 반드시 Consumer까지 예외가 전파되어 ACK가 실패한다고 설명하지 않는다. 동기 Listener의 지연이 ACK와 다음 메시지 처리를 늦추는 문제는 별도로 남는다.

확인 근거는 프로젝트가 사용하는 Spring Boot 3.5.16의 기본 Spring Framework 6.2.19 소스다.

- [Spring Boot 3.5.16 버전 정의](https://github.com/spring-projects/spring-boot/blob/v3.5.16/gradle.properties): `springFrameworkVersion=6.2.19`
- [TransactionalApplicationListenerSynchronization](https://github.com/spring-projects/spring-framework/blob/v6.2.19/spring-tx/src/main/java/org/springframework/transaction/event/TransactionalApplicationListenerSynchronization.java): 일반 트랜잭션용 `PlatformSynchronization.afterCompletion`에서 AFTER_COMMIT 이벤트 실행
- [TransactionSynchronizationUtils](https://github.com/spring-projects/spring-framework/blob/v6.2.19/spring-tx/src/main/java/org/springframework/transaction/support/TransactionSynchronizationUtils.java): `invokeAfterCompletion`에서 콜백 예외를 잡아 기록

7-4에서는 별도의 유사 테스트를 늘리지 않고 기존 실제 Kafka Consumer 정상 경로 테스트를 후속 처리 실패 시나리오로 강화한다. `TransferPostCommitService` mock이 예외를 던지게 한 뒤에도 AccountTransfer가 `COMPLETED`·FDS `PENDING`이고 출금·입금 잔액이 반영되며, `settlement` Consumer Group의 committed offset이 `1`이고 후속 서비스가 정확히 한 번 호출되는지 한 흐름에서 확인한다. 운영 코드는 바꾸지 않는다. 7-5에서 이 통합 테스트와 전체 회귀 빌드가 모두 통과한 뒤 7단계를 완료로 판단했다.

이 테스트는 현재 구성의 최종 결과를 검증한다. catch를 제거한 비교 실험이 아니므로 catch가 ACK 유지의 필수 조건임을 입증하지 않는다. 위 정정은 구현 실패나 기존 테스트 실패를 뜻하지 않으며, 테스트가 보장하는 사실과 설계 이유의 인과 설명을 구분하기 위한 것이다.

현재 후속 처리는 읽기와 이벤트 일치 검증만 수행하며 FDS 상태를 변경하지 않는다. Redis 규칙·FraudAlert 저장과 FDS 처리 상태 전이는 해당 기능 단계에서 구현하고, 그때 필요한 PostgreSQL 쓰기는 Settlement 트랜잭션에 기대지 않고 별도의 새 쓰기 트랜잭션으로 실행한다. Redis와 PostgreSQL 작업을 하나의 원자적 트랜잭션이라고 간주하지 않는다.

## Settlement requestId 멱등성

Settlement는 처리 시작 전 requestId로 기존 거래를 조회하고, 기존 거래가 있으면 출금 계좌·입금 계좌·금액을 모두 비교한다. 동일 payload의 `COMPLETED` 거래는 Kafka 재전달로 간주해 계좌 잠금과 잔액 변경 없이 정상 반환하고, 같은 requestId에 다른 payload가 연결되면 충돌 예외로 거절한다. 동일 payload라도 완료되지 않은 상태를 성공 중복으로 취급하지 않는다.

동시에 조회한 두 트랜잭션이 모두 기존 거래가 없다고 판단할 수 있으므로, 계좌 잠금을 획득한 뒤 requestId를 다시 조회해 잠금 대기 중 먼저 완료된 거래를 확인한다. 서로 다른 계좌를 사용하는 동일 requestId 경쟁처럼 계좌 잠금으로 직렬화되지 않는 경우의 최종 방어는 DB `account_transfer.request_id` UNIQUE 제약에 맡기며, 제약 위반 트랜잭션의 잔액 변경도 함께 rollback된다.

## Settlement 실패와 rollback

계좌 미존재, 잔액 부족, 입금 검증 실패와 저장 실패는 Settlement 트랜잭션 안에서 잡아 정상 반환하지 않고 호출 경계로 전파한다. Spring의 기본 rollback 대상인 런타임 예외가 밖으로 전달되어야 출금·입금과 AccountTransfer 저장이 모두 원자적으로 취소되고, Kafka Consumer도 실패 명령의 offset을 성공으로 acknowledge하지 않는다.

실패한 AccountTransfer나 AuditLog를 같은 트랜잭션 안에 기록하면 원래 변경과 함께 rollback된다. 반대로 예외를 잡고 정상 반환하면 부분 출금이 commit될 위험이 있으므로 현재 구현은 실패 이력을 저장하지 않는다. 영구 비즈니스 오류 분류, 별도 트랜잭션의 감사 기록, 재시도와 DLT 이동 및 최종 acknowledge 정책은 아래 8-1에서 설계했으며 후속 소단계에서 구현한다.

단위 테스트는 계좌 미존재·잔액 부족·입금 실패 시 후속 호출과 거래 저장이 중단되는지 확인한다. Testcontainers PostgreSQL 통합 테스트는 잔액 부족과 출금 후 입금 실패 모두에서 두 계좌 잔액이 원래 값으로 유지되고 거래가 생성되지 않는지 재조회해 실제 rollback을 검증한다.

## Settlement 동시성 검증

동시성 테스트는 테스트 메서드의 단일 트랜잭션을 사용하지 않고 고정 크기 스레드 풀에서 SettlementService를 동시에 호출해 각 작업이 독립된 Spring 트랜잭션으로 실행되도록 한다. 두 작업은 CountDownLatch로 시작 시점을 맞추고 Future에 제한 시간을 적용해 교착상태가 무한 대기로 숨지 않게 한다.

같은 출금 계좌에서 서로 다른 대상 계좌로 동시에 이체한 결과 출금 잔액이 두 금액을 모두 반영하고 전체 잔액과 완료 거래 두 건이 보존됨을 확인했다. 반대 방향 이체도 두 트랜잭션이 모두 작은 계좌 ID부터 잠그므로 제한 시간 안에 교착상태 없이 끝나며, 최종 잔액 합계가 유지됨을 실제 PostgreSQL에서 검증했다.

추가로 동일 requestId·동일 payload를 동시에 처리해 잔액과 거래가 한 번만 반영되는지 확인한다. 서로 겹치지 않는 계좌 쌍이 같은 requestId에 서로 다른 payload로 경쟁하는 경우에는 `account_transfer`의 PostgreSQL `SHARE` 테이블 잠금으로 두 트랜잭션이 INSERT까지 도달했음을 강제한 뒤, DB UNIQUE 제약에서 패한 트랜잭션의 잔액까지 rollback되는지 검증한다. 비관적 잠금 테스트는 단순한 시작 시점 동기화에 그치지 않고 PostgreSQL `pg_blocking_pids`로 한 트랜잭션이 실제 row lock을 기다리는 상태임을 확인한다.

## PostgreSQL 통합 테스트

H2로 대체하지 않고 Testcontainers PostgreSQL에서 Flyway, Hibernate schema validate, UNIQUE·CHECK, JSONB와 비관적 잠금 조회를 검증한다. Entity 생성 검증이 잘못된 값을 먼저 차단하는 DB CHECK 테스트는 `JdbcTemplate`로 SQL을 직접 실행해 데이터베이스 제약 자체를 확인한다. 실제 두 트랜잭션의 잠금 직렬화, lost update 방지와 반대 방향 이체의 교착상태 회피도 Settlement 동시성 통합 테스트로 검증한다.

테스트 클래스마다 별도 컨테이너를 만들지 않고 Spring 테스트 Bean으로 PostgreSQL Container를 관리해 동일한 Context를 사용하는 테스트가 컨테이너와 커넥션 풀을 공유하도록 한다.

통합 테스트의 KafkaContainer는 코드에서 명시한 `confluentinc/cp-kafka:7.6.1` 이미지를 사용하고, 로컬 Compose는 Apache Kafka 3.9.0 KRaft를 사용한다. 테스트는 메시지 계약·offset·Consumer와 Settlement 경계를 검증하지만 두 배포 이미지의 완전한 동일성을 보장하지 않으므로, 향후 Apache Kafka Testcontainer 전환을 별도로 검토한다.

## 향후 핵심 설계 원칙

8단계 오류 처리의 구체적인 결정은 아래 8-1 정책을 따른다. 이 절의 공통 원칙과 구현 완료 여부는 구분한다.

아래 원칙은 이후 기능 구현 시 유지한다.

- 이체의 원자성은 동일 PostgreSQL 데이터베이스의 트랜잭션과 비관적 잠금으로 보장한다.
- Kafka는 비동기 이체 명령 수신 경계에 사용하며, at-least-once 전달을 `requestId` UNIQUE 제약 기반 멱등성으로 처리한다.
- Settlement와 동일 JVM의 FDS 연결에는 DB commit 이후 Spring `AFTER_COMMIT` 이벤트를 사용한다.
- Redis는 분산 락이 아니라 FDS Sliding Window 집계에만 사용한다.

## 8-1 Kafka 오류 분류와 Retry·DLT 정책

**최신 적용 상태(2026-09-23):** 아래의 설계 당시/부분 구현 기록과 구분한다. 8-4에서 Consumer 재시도·완료 재확인·실패 감사·DLT·ACK를 연결했다. 최신 구현 경계는 이 문서 마지막 절을 따른다. Topic 준비·전체 인수 검증 전이므로 Consumer 기본 활성화는 하지 않았다.

결정일: 2026-09-17. **정책 설계 완료·런타임 연결 전**이다. 이후 8-2에서 오류 분류와 재시도 판단 코드를 작성했으며 적용 범위는 이 문서 마지막 절과 PROGRESS를 따른다. 현재 실행 경로는 여전히 Consumer 기본 비활성화와 `CommonContainerStoppingErrorHandler`의 임시 정지 정책을 사용한다. 아래 감사·DLT·복구 동작과 운영 시간 제한은 후속 구현 기준이며 지금 적용된 설정이 아니다.

### 오류 분류와 기본 동작

원인 체인과 발생 경계를 확인하는 허용 목록으로 분류한다. 포괄적인 `Exception`, `DataAccessException`, `IllegalArgumentException` 전체를 재시도 또는 업무 오류로 묶지 않는다.

| 상황 | 결정한 처리 |
| --- | --- |
| 일시적인 DB 연결·잠금 획득 실패, 교착·직렬화 충돌 | 제한 재시도. 이전 Settlement 트랜잭션이 끝난 뒤 새 트랜잭션에서 실행 |
| 계좌 미존재, 잔액 부족, 완료 거래와 다른 payload의 requestId 충돌 | 자동 재시도 없이 해당 메시지의 실패 기록·DLT 처리 |
| 잘못된 JSON, 명령 생성 경계의 필수값·ID·금액 검증 실패 | 자동 재시도 없이 실패 기록·DLT 처리. requestId가 없어도 추적 가능해야 함 |
| 입금 결과의 허용 금액 초과 | 명시적으로 식별한 도메인 오류라면 재시도 없이 실패 처리. 일반 IllegalArgumentException 전체에 같은 규칙을 적용하지 않음 |
| 잘못된 SQL, 스키마·인증 설정 오류, 예상하지 못한 상태 전이·CHECK·기타 오류 | 해당 Consumer 정지, 원본 offset 유지, 원인 조사. 기본 분류는 이 경로 |
| 애플리케이션 종료·스레드 interrupt | 업무 실패로 DLT에 보내지 않고 종료·정지 경계로 전달 |

SQLState나 상위 예외 하나만으로 일시성을 단정하지 않는다. 예를 들어 쿼리 취소를 알려주는 `57014`는 확인된 잠금 대기 timeout 맥락과 다른 취소 원인을 구분한다. 설정 오류를 재시도해도 해결되지 않는다는 점을 분류 테스트에 반영한다.

`uk_account_transfer_request_id` UNIQUE 위반은 특별히 처리한다. 실패한 트랜잭션이 rollback된 뒤 새 트랜잭션으로 기존 거래를 확인한다. 같은 payload의 COMPLETED면 중복 성공, 다른 payload면 충돌, 예상 밖 상태면 정지한다. 거래를 확인할 수 없으면 성공으로 삼키지 않는다. 이 조회도 재시도 시간 예산에 포함하며 모든 UNIQUE 위반을 중복 성공으로 바꾸지 않는다.

DB commit 응답 유실처럼 결과가 불확실한 경우도 기존 완료 거래를 먼저 확인한다. 결과가 계속 불확실하면 offset을 유지하고 정지한다. 실패 기록·DLT에 넣었다는 이유만으로 DB rollback이나 업무 실패가 확정된 것으로 표시하지 않는다.

### 횟수·시간 예산·순서

- 재시도 가능한 오류는 **최초 실행 포함 최대 3회**, 추가 시도 사이 **고정 1초**로 시작한다. 각 시도는 별도의 Settlement 트랜잭션이다. 오류 종류 변경만으로 횟수를 다시 시작해 무한 루프가 되지 않게 한다.
- 횟수는 한 Consumer 실행 중 해당 메시지를 처리하는 세션 기준이다. 실패 결정이 영속화되기 전 재시작·재할당은 횟수를 초기화할 수 있다. 전 생애 누적 3회를 보장하지 않으며 자동 재시작 반복을 복구 정책으로 사용하지 않는다.
- 별도 retry topic 없이 같은 partition에서 재시도한다. 앞선 메시지가 성공하거나 실패 이관을 끝내기 전 뒤 메시지를 진행시키지 않는다. 다른 partition의 전역 순서는 보장하지 않고, 같은 Consumer가 맡은 다른 partition까지 지연될 수 있다.
- DLT 이관 후 뒤 메시지가 진행되면 나중에 수동 재처리한 메시지는 원래 순서로 돌아가지 않는다. 출금 계좌 key와 partition 수를 유지해도 이 순서 역전 가능성은 남는다.
- 초기 구현은 이체 전용 Consumer의 `max.poll.records=1`, `max.poll.interval.ms=300000`을 명시하는 방향으로 한다. 처리량보다 실패 경계의 단순성을 우선하며 측정 뒤 조정한다.
- Settlement timeout 기본 10초 기준으로 계산한 `3 × 10 + 2 × 1 = 32초`는 트랜잭션·대기의 단순 합이다. 연결 획득, 후속 콜백, 감사 저장, DLT 발행과 offset commit을 포함하는 실제 반환 상한이 아니다.
- 한 메시지의 처리·복구 **운영 목표 예산은 120초**로 둔다. DB 연결 획득 5초, 감사 트랜잭션 각 10초, DLT 발행 전체 대기 10초, offset commit 대기 10초를 초기 구현의 제한 목표로 잡는다. 미래 설정이며 현재 적용됐다는 뜻은 아니다. Settlement와 감사 DB 작업의 연결 대기를 포함한 단순 합은 약 97초이고, 후속 콜백·스케줄링 등의 비용은 별도로 관측한다.
- 120초는 Java 메서드를 강제 취소하는 보장이 아니다. 남은 예산 없이 새 업무 재시도를 시작하지 않고, 실행 중 작업의 결과를 확인한 뒤 영속 진행 상태에 따라 복구하거나 정지한다. 시간 초과를 이유로 미확인 offset을 넘기지 않는다. 외부 호출·후속 콜백이 한도를 무력화하거나 poll 간격을 초과하면 활성화를 보류하고 해당 대기 경계를 보완한다.
- DLT 대기는 `send()` 이전/내부 metadata·buffer 대기와 Future 대기를 합쳐 검증한다. 기존 HTTP Producer의 Future 전용 5초 한도를 그대로 전체 발행 상한으로 재사용하지 않는다. timeout 이후 지연 발행 가능성은 중복 정책으로 처리한다.

### 실패 저장 위치와 식별자

실패 기록은 AccountTransfer를 억지로 만들지 않고 **AuditLog의 별도 트랜잭션**에 남긴다. AuditLog의 transfer·requestId는 nullable이므로 계좌 미존재나 JSON 해석 실패도 표현할 수 있다. 2026-09-21의 8-3에서 메시지 식별자와 중복 방어를 V2·Entity·저장 Service로 구현했다. 기존 V1과 기존 감사 행을 보존하며, Consumer 연결은 아직 하지 않았다.

- 원본 식별자는 `(consumerGroup, sourceTopic, sourcePartition, sourceOffset)`이다. 재시도·DLT 복사본의 새 위치와 구분해 원본을 보존한다. 현재 단일 클러스터 범위이며, 기존 감사 데이터가 남은 채 같은 이름의 topic을 삭제·재생성하거나 다른 클러스터 기록을 섞지 않는다. 그 운영이 필요하면 클러스터·topic 세대 식별자를 확장한다. → 2026-12-19에 topic 세대 식별자(TopicId)를 추가했다([결정](#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19)).
- 최종 실패 결정과 DLT 발행 확인은 각각의 감사 이벤트로 기록하고 `(원본 식별자, eventType)` UNIQUE로 중복 생성을 막는다. requestId 단독 UNIQUE를 AuditLog에 추가하지 않는다. 같은 업무 요청에 여러 메시지·감사 사건이 존재할 수 있다.
- 최종 실패 이벤트는 이후 같은 원본 메시지를 업무 재실행하지 않도록 하는 영속 표식이다. 재전달 시 원본 식별자로 먼저 조회하며, 실패 기록 조회 자체가 불가능하면 Settlement를 진행하지 않고 정지한다.
- 기록 항목은 nullable requestId·transferId, 원본 식별자, 통제된 오류 코드, 정제된 요약, 현재 처리 세션의 시도 횟수와 발생 시각이다. 누적 시도 횟수인 것처럼 표현하지 않는다. 성공 근거는 AccountTransfer의 COMPLETED이며, 최종 실패 이관의 필수 영속 기록과 시도별 진단 로그를 구분한다.
- 최종 실패 저장의 중복 경쟁은 멱등 INSERT와 기존 기록 조회로 처리한다. 중복 제약 예외를 삼킨 뒤 실패한 트랜잭션을 계속 쓰지 않는다. 같은 식별자에서 상충하는 결정이 관측되면 정지하고 조사한다.

### 실패 이관·offset과 중간 장애

정상 이체 또는 같은 내용의 완료 중복은 기존처럼 Settlement 프록시 정상 반환 뒤 ACK한다. 영구 오류·재시도 소진은 다음 복구 순서를 따른다.

```text
Settlement rollback 및 오류·결과 확인
→ 별도 DB 트랜잭션으로 메시지 최종 실패 결정 저장·commit
→ DLT 발행 및 broker 성공 확인
→ 별도 DB 트랜잭션으로 DLT 발행 확인 저장·commit
→ 원본 offset commit
```

DLT 성공 확인 기록을 추가하는 이유는 offset commit만 실패한 재전달에서 이체나 DLT 발행을 불필요하게 반복하지 않기 위해서다. DB와 Kafka의 원자성 또는 DLT exactly-once를 보장하는 장치는 아니다.

| 중단·실패 지점 | 재개 규칙 |
| --- | --- |
| 최종 실패 저장 전, 또는 저장 결과가 불확실함 | offset 유지·정지. 재시작 후 원본 식별자로 기록을 확인하고 없으면 분류·업무 처리부터 재개할 수 있음 |
| 최종 실패 저장 성공, DLT 발행 실패·응답 불명 | offset 유지·정지. 재개 시 Settlement를 건너뛰고 이관만 재시도 |
| DLT 발행 성공, 발행 확인 감사 저장 전 중단 | offset 유지. DLT 복사본이 중복될 수 있으며 같은 원본 식별자로 추적 |
| 발행 확인 감사 저장 성공, offset commit 실패 | 재전달 시 두 감사 표식을 확인하고 업무·DLT를 반복하지 않고 offset 처리만 재개 |
| 복구 중 DB·Kafka 실패 또는 알 수 없는 오류 | 복구 예외를 정상 반환으로 숨기지 않고 Consumer 정지. 같은 실패를 무한 재시도하지 않음. 2026-12-19부터 정지 뒤 정해진 간격으로 몇 번만 자동 재시작([결정](#알-수-없는-오류로-멈춘-정산-리스너를-몇-번만-자동으로-다시-켠다--2026-12-19)) |

DLT나 감사 저장 실패 시 정지와 offset 유지가 실제 오류 처리기에서도 지켜져야 한다. 예외를 던졌다는 사실만으로 정지가 보장된다고 가정하지 않는다. 프레임워크 recoverer 실패 후 재시도 초기화·기본 offset 처리도 검증 대상이다. MANUAL_IMMEDIATE를 유지하며 복구 완료 레코드의 commit 경로는 명시적으로 설정하고 실패 레코드 뒤의 offset이 먼저 진행하지 않는지 확인한다.

현재 단일 애플리케이션을 기준으로 설계하지만 재할당·재시작도 이전 실행과 겹칠 수 있다. 같은 requestId의 성공 중복은 DB UNIQUE로 보호하고, 최종 실패 표식이 commit된 뒤 재전달된 원본 메시지가 Settlement를 재실행하지 않는지 검증한다. 감사 UNIQUE와 표식 조회만으로 표식 저장 전에 이미 시작된 다른 실행까지 취소할 수는 없다. 진행 중 DB 트랜잭션의 결론이 불명확한 상태를 최종 실패로 덮어쓰지 않고, 실행 중첩이 관측되면 활성화를 보류하고 메시지별 처리권 조정을 보완한다. 모든 재할당 경합을 현재 설계만으로 해결했다고 주장하지 않는다.

### 같은 requestId 재요청과 조회 의미

| 입력 | 결정한 의미 |
| --- | --- |
| 같은 requestId·같은 payload의 COMPLETED 거래 존재 | 잔액 변경 없이 중복 성공 |
| 같은 requestId·다른 payload의 완료 거래 존재 | 충돌. 기존 완료 거래를 실패 상태로 바꾸지 않음 |
| 최종 실패 표식이 있는 동일 원본 Kafka 메시지 재전달 | 업무 재실행 없이 이관·offset 단계만 복구 |
| 이전 메시지는 실패했지만 새 Kafka 메시지로 같은 requestId·같은 payload 재요청 | 완료 거래 확인 후 새 처리 시도 허용. 잔액 부족 해소 후 성공할 수 있음 |

requestId는 성공 거래의 업무 멱등 키이고 감사 실패는 메시지별 처리 결과다. 실패 이력만으로 requestId를 영구 거절하는 요청 원장은 도입하지 않는다. 따라서 클라이언트는 재시도에서 ID와 payload를 모두 유지해야 하며 내용을 변경한 새 업무에는 새 ID를 사용해야 한다. 완료 거래가 없는 최초 실패들 사이의 payload 재사용까지 현재 설계가 전부 금지하는 것은 아니다. 이를 강제하려면 별도의 요청 예약·동시성 계약이 필요하다.

10단계 조회는 완료 거래가 있으면 완료를 우선한다. 실패 기록만 있으면 실패 시도가 있었음을 나타낼 수 있지만 새 메시지가 처리 대기 중인지까지 확정하지 않는다. 기록이 없으면 미확인이지 미접수나 확정 실패가 아니다. 실패 이관 완료도 해당 메시지의 처리 상태이며 업무 요청 전체의 영구 실패가 아니다. 이 절은 조회 설계의 근거이며 지금 새 HTTP endpoint·응답 상태를 제공하지 않는다.

### DLT payload·원문·수동 재처리

- 대상은 `transfer-command-dlt`다. 정상 역직렬화된 명령은 네 필드의 JSON으로, 역직렬화 실패는 실패한 key/value의 원본 bytes를 보존할 수 있도록 serializer를 구분한다. bytes를 JSON Base64로 잘못 바꾸거나 잘못된 JSON을 정상 명령으로 임의 복구하지 않는다.
- 원문은 DLT에만 보관하고 AuditLog·일반 로그에는 복제하지 않는다. DLT 헤더는 원본 식별자, 확인 가능한 requestId, 통제된 오류 코드·시각 등 허용 목록만 남긴다. 임의 사용자 헤더, 직렬화된 예외 객체, 전체 stack trace·접속 비밀값을 자동 복사하지 않는다. 알 수 없는 입력 자체에 민감정보가 있을 수 있어 DLT 접근을 운영자 범위로 제한한다.
- 초기 로컬 보존 정책은 원본 7일, DLT 14일의 시간 기반 삭제로 정하고 8단계 Topic 구성에서 명시한다. 보존 기한을 넘기면 원문 복구를 보장하지 않는다. 운영 보존 기간과 저장 용량은 배포 전에 조정하며, 감사 메타데이터에는 이번 단계에서 자동 삭제를 추가하지 않는다.
- 자동 DLT Consumer나 자동 재투입은 만들지 않는다. 운영자가 원인 조치·원본 식별자·현재 완료 거래·기존 재처리 기록을 확인한 뒤 명시적으로 재발행한다. 동일 명령은 requestId와 payload를 유지하며, 새 Kafka 위치와 재처리 원본의 연관·작업자·시각을 기록한다.
- 여러 DLT 복사본은 원본 식별자로 묶어 하나의 재처리 대상을 고른다. 명시적 재처리도 응답 유실로 다시 발행될 수 있어 최종 잔액 방어는 requestId 멱등성에 맡긴다. 원본이 해석 불가능하거나 내용 수정이 필요하면 자동 이체하지 않고 정상 입력으로 새 업무를 생성해 이전 오류와 연관을 남긴다.

### Topic 준비·활성화와 구현 순서

1. 8-2에서 오류 분류·제한 횟수·기본 정지 정책을 빠른 단위 테스트로 구현한다. 2026-09-11 리뷰의 소수 ID, Producer 전체 대기, HTTP 오류 상태, 실제 `.env` 파일 해석 문제는 2026-09-16에 보완했다.
2. 감사 메시지 식별자·UNIQUE·두 영속 표식과 조회 경계를 마이그레이션·저장 서비스로 구현한다. 통합 검증은 대단계 전체 종료 시 수행한다. 소단계 중 예외 실행은 필요 이유·범위를 설명하고 사용자의 명시적인 사전 동의를 받은 경우만 허용한다.
3. DLT serializer·발행 성공 확인·재개 경로와 recovered offset 처리를 연결한다. 설정만 추가하고 실패 레코드를 단순 ACK하는 구현으로 끝내지 않는다.
4. 로컬은 명시적 Topic 초기화 절차, 운영은 배포 전 관리 절차로 원본·DLT를 생성한다. 암묵적인 auto-create에 의존하지 않는다. 초기 로컬은 양쪽 3 partitions·replication factor 1이며 원본 partition 번호로 DLT에 보낸다. DLT partition 수는 원본 이상이어야 한다. 단일 broker의 가용성 한계는 유지한다.
5. 오류 처리·재개 통합 검증과 아래 완료 증거를 확인한 뒤 활성화한다. 최소 운영 확인은 Listener 실행 상태, group committed offset·lag, 원본 식별자별 감사 표식과 DLT 조회다. readiness UP만으로 정상 소비를 판정하지 않는다. 정지 시에는 원인 조치·영속 상태 확인 후 재시작하고 무조건 offset을 건너뛰지 않는다. → 2026-12-19부터 짧은 장애는 제한된 자동 재시작으로 풀리고, 횟수를 다 쓴 뒤에만 이 수동 절차를 따른다([결정](#알-수-없는-오류로-멈춘-정산-리스너를-몇-번만-자동으로-다시-켠다--2026-12-19)).

이 순서는 8단계 내부 작업 계획이다. 이번 8-1에서 Entity·DTO·마이그레이션·설정 또는 미래 기능 코드를 미리 만들지 않는다.

### 8단계 완료 때 필요한 증거

| 검증 시나리오 | 함께 확인할 결과 |
| --- | --- |
| 정상·동일 완료 중복 | 거래 한 건, 잔액 한 번 반영, 성공 offset, 불필요한 실패 기록·DLT 없음 |
| 일시 오류 후 성공·3회 소진·예외 종류 변화 | 새 트랜잭션과 횟수·간격, 성공 또는 최종 이관, 무한 재시도 없음 |
| 영구 업무 오류·JSON/key/value 역직렬화 실패 | 불필요한 업무 재시도 없음, 잔액 불변, nullable 식별자와 원문 형식, 실패 기록·DLT·offset 순서 |
| requestId UNIQUE 경쟁·commit 응답 불명 | 완료 거래 재확인·payload 비교, 패자 잔액 rollback, 불확실한 결과의 잘못된 실패 확정 없음 |
| 감사 저장·DLT 발행·발행 확인 저장 실패와 각 단계 사이 중단 | 원본 offset 미진행, Consumer 정지, 감사 중복 방어, 재개 시 업무 미재실행, 허용한 DLT 중복 |
| DB commit 후 ACK 전 중단·실제 Kafka 재전달 | 직접 Service 중복 호출과 구분된 장애 재현, 잔액 한 번 반영·최종 offset 진행 |
| 동일 원본 실패 재전달·새 메시지 동일 requestId·DLT 수동 재발행 | 메시지별 실패와 업무 성공 구분, 완료 거래 우선, 재처리 추적과 잔액 멱등성 |
| 재시도 순서·장시간 DB/발행 대기·재시작/재할당 | 뒤 메시지의 조기 offset 진행 없음, 전체 시간·poll 간격 관측, 초기화되는 횟수와 보장 한계 확인 |

위 항목은 아직 실행하지 않은 인수 기준이다. 기존 126개 통과 기록으로 대체하지 않는다. 소단계는 빠른 테스트, 단계 완료는 PostgreSQL·Kafka Testcontainers와 전체 clean build를 수행하고 결과를 PROGRESS에 남긴다.

### 대안과 기술 근거

동기 partition 재시도는 순서를 이해하기 쉽지만 뒤 요청을 지연시킨다. retry topic 방식은 대기를 분리하지만 순서가 달라질 수 있어 지금 선택하지 않는다. AuditLog 사용은 계좌·거래 미존재를 표현할 수 있지만 멱등 표식과 별도 commit이 필요하다. 실패 AccountTransfer 선저장이나 요청 원장·Outbox는 조회 근거를 강화하는 대안이지만 현재 접수 경계를 바꾸므로 도입하지 않는다.

구현 시 확인한 공식 근거:

- [Spring Kafka 3.3.16 DefaultErrorHandler](https://github.com/spring-projects/spring-kafka/blob/v3.3.16/spring-kafka/src/main/java/org/springframework/kafka/listener/DefaultErrorHandler.java): 기본 recoverer의 로그 처리와 recovered offset 제어를 구분하고 MANUAL_IMMEDIATE 설정에 맞춘 명시적 복구 경계를 구성해야 한다.
- [Spring Kafka 3.3.16 DeadLetterPublishingRecoverer](https://github.com/spring-projects/spring-kafka/blob/v3.3.16/spring-kafka/src/main/java/org/springframework/kafka/listener/DeadLetterPublishingRecoverer.java): DLT 목적지·발행 결과 확인·예외 헤더는 정책에 맞춰 검토한다. 기본값 사용만으로 이 문서의 감사·재개 정책이 구현되지 않는다.
- [Kafka 3.9 Consumer 설정](https://kafka.apache.org/39/configuration/consumer-configs/): poll 간격과 poll당 레코드 수를 처리 시간 예산과 함께 고려한다.
- [Kafka 3.9 Producer 설정](https://kafka.apache.org/39/configuration/producer-configs/): max.block.ms와 delivery timeout 등의 경계를 구분한다. Future get timeout만으로 send 전체 시간을 제한했다고 설명하지 않는다.

## 8-4 DLT 발행기 — 부분 구현

`TransferDltPublisher`는 정상 명령의 네 필드 JSON을 직접 bytes로 변환하고, 해석 실패 메시지는 `publishRaw`에 제공된 key/value bytes를 그대로 전송한다. raw 배열은 복사하며 null은 null로 보존한다. 역직렬화 오류에서 원본 bytes를 추출하는 책임은 이후 복구 호출부에 있다. 임의 타입으로의 변환이나 입력 헤더의 예외 객체 역직렬화를 발행기에서 수행하지 않는다.

DLT 전용 factory/template는 기존 ProducerFactory의 연결·보안 설정을 복사한 뒤 key/value ByteArraySerializer·acks=all·idempotence와 max.block.ms를 명시한다. 별도 KafkaTemplate Bean으로 등록하면 Boot의 기존 명령 Producer 자동 구성이 물러날 수 있어 private 자원으로 소유하고 종료 시 정리한다. 기존 HTTP 발행기·Consumer는 변경하지 않는다.

허용 헤더는 `dlt-original-consumer-group`, `dlt-original-topic`, `dlt-original-partition`(4-byte big endian), `dlt-original-offset`(8-byte big endian), `dlt-error-code`, `dlt-created-at`, 선택적 `dlt-request-id`다. 나머지는 복사하지 않는다. 숫자 헤더 외에는 UTF-8이며 created-at은 발행 메시지를 구성한 시각이지 원본 실패 시각이나 broker ACK 시각이 아니다. 원본 partition으로 보내므로 DLT는 원본 이상의 partition 수가 필요하다.

publish-timeout 기본값은 10초(허용 2ms~10s)다. metadata/buffer 대기는 예산 절반과 1초 중 작은 값으로 제한하고, 준비와 send의 경과 시간을 차감한 예산만 Future ACK 대기에 사용한다. 전송 전 metadata 대기 여유가 없거나 send가 예산을 소진한 경우도 실패다. 실제 스레드 실행·Producer 초기화·serializer의 강제 종료를 보장하지 않으며, 시간 초과는 확정 미발행이 아니다. 이 시점 검증은 mock 시계·Future 기반이고 실제 broker 장애/지연 검증은 후속 통합 테스트에서 수행한다.

발행기 첫 작업 당시에는 복구 경계에 연결하지 않았다. 2026-09-23에 아래 복구 서비스가 감사 저장과 발행기를 연결했지만 Consumer에는 여전히 미연결이다. raw 원문을 DLT에 넣는 구현이므로 Topic 접근/보존 정책이 필요하고, 오류 분류·원본 bytes 추출·완료 거래 재확인·ACK 연결과 통합 검증 없이 Consumer를 활성화하지 않는다.

## 8-4 복구 서비스 — 부분 구현 (2026-09-23)

`TransferFailureRecoveryService`는 실패가 확정된 정상 명령 또는 호출부가 추출한 raw bytes를 받는다. 분류기의 RECHECK_COMPLETED 결과를 해석하거나 Settlement의 commit 여부를 확정하지 않으므로, 그 재확인은 반드시 호출 전에 끝나야 한다. 자체적으로 Kafka ACK를 수행하지 않는다.

복구 이벤트 계약은 FINAL_FAILURE/FAILED와 DLT_PUBLISHED/SENT다. 실패 기록은 통제된 오류 코드·고정된 안전 요약·처리 세션 횟수를 저장한다. 발행 확인 기록은 실패와 같은 requestId·transfer·코드·횟수에 errorMessage=NULL을 사용한다. 코드·요약에 raw 메시지나 예외 상세를 사용하지 않는다.

두 감사 표식을 먼저 읽고, 없으면 최종 실패부터 저장한다. 실패만 있으면 그 확정 기록으로 DLT 발행과 확인 저장을 재개한다. 이때 새 전달의 오류 코드·횟수로 기존 결정을 바꾸지 않는다. 둘 다 있으면 업무·DLT를 재실행하지 않고 ALREADY_RECORDED를 반환한다. 확인만 있거나 표식이 서로 모순되면 중단한다. nullable requestId는 허용하지만 현재 메시지에서 확인된 ID가 기존 실패와 다르면 중단한다.

`Propagation.NEVER`는 복구 전체를 바깥 DB 트랜잭션으로 감싸는 호출을 거부한다. 별도 Bean인 AuditLogService가 각 기록을 REQUIRES_NEW로 commit하며 Kafka 전송은 그 사이에 실행된다. 저장·조회·발행 예외는 전파하고 단계 사이의 thread interrupt도 유지한 채 중단한다. 정상 반환은 복구 서비스의 기록 단계 완료이며 아직 실제 offset 처리와 연결하지 않았다.

발행 성공 직후 확인 저장 실패는 DLT 중복 가능성을 남긴다. 감사 UNIQUE는 DLT 전송의 exactly-once나 동시 복구 선점을 제공하지 않는다. 두 조회 사이의 동시 변경 때문에 보수적으로 중단할 수도 있다. 이번 테스트는 mock의 호출 순서·실패 전파·재개 판단과 트랜잭션 선언을 확인하며 실제 DB commit, Kafka ACK, 재할당 경합은 후속 통합 검증에서 확인한다.

## 8-3 감사 저장 계층의 구현 경계

`AuditLogService.saveMessage()`는 `REQUIRES_NEW`, `READ_COMMITTED`, timeout 10초를 사용한다. 메시지 식별 정보 없는 기존 record() 객체는 이 경로에서 거부한다. Repository가 `uk_audit_log_message_event`에 대해 `ON CONFLICT DO NOTHING`으로 저장한 뒤 별도 SELECT로 확정 행을 읽는다. READ_COMMITTED의 다음 문장에서는 동시 INSERT 승자의 commit을 볼 수 있다. 일반 UNIQUE 예외를 삼키고 rollback-only 트랜잭션을 계속 쓰는 방식은 사용하지 않는다.

같은 원본 식별자·eventType이면 requestId·transferId·상태·오류 코드·정제된 요약·시도 횟수를 비교한다. 같으면 기존 기록을 반환하고, 다르면 AuditRecordConflictException으로 중단한다. 최초 저장 시각과 ID는 유지하며 재전달 시 요약이나 횟수를 새로 만들어 덮어쓰지 않는다. 조회/저장 오류와 다른 FK·CHECK 오류는 전파한다. findMessage()도 별도 읽기 트랜잭션이며 장애를 미조회로 숨기지 않는다.

실제 PostgreSQL 테스트는 V1→V2 기존 행 보존, 중복과 동시 UNIQUE 대기, 충돌 거부, 별도 트랜잭션 commit과 바깥 rollback, FK 실패 rollback을 검증했다. 이 계층은 임의의 Throwable/원문을 받아 정제하지 않는다. 후속 복구 호출부가 통제된 이벤트·상태·오류 코드와 안전한 요약을 선택하고, Settlement 결과 확정 후 호출해야 한다. DLT 발행 확인 표식을 저장할 수 있다는 것과 실제 발행을 확인했다는 것은 다르며, Kafka 연결·정제·복구 순서는 후속 작업이다.

## 8-2 오류 분류기와 재시도 판단 코드

작성일: 2026-09-17. 오류 처리기 전체를 교체하기 전에 분류와 횟수 정책을 독립된 Java 코드로 구현했다. 아직 Spring Bean·Listener factory에 연결하지 않았으므로 운영 Consumer의 재시도·DLT 동작이 바뀐 것은 아니다. 감사 저장과 이관 준비 없이 recoverer를 연결해 실패 offset을 넘기는 것을 피하기 위한 소단계 경계다.

- [TransferFailureClassifier](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferFailureClassifier.java)는 cause와 SQLException의 nextException을 순회하고 순환 참조를 방어한다. 명시적인 업무 오류와 역직렬화 실패는 NON_RETRYABLE, 알려진 DB 조건은 RETRYABLE, requestId UNIQUE와 결과 불명은 RECHECK_COMPLETED, 알 수 없는 원인은 STOP, interrupt·취소는 INTERRUPTED로 판단한다.
- 인증·SQL·스키마 오류나 제약 이름이 다른 무결성 위반이 있으면 겉의 잠금 예외만 보고 재시도하지 않는다. SQLState 57014도 원인을 확정하지 못하므로 현재 STOP이다. `08006` 연결 끊김과 SQLState 없는 transient connection 오류는 트랜잭션 시작 실패라는 근거가 있을 때만 재시도하며, 나머지는 결과 재확인으로 보수적으로 분류한다.
- `uk_account_transfer_request_id`와 SQLState 23505가 모두 확인되어도 성공으로 반환하지 않고 재확인을 요구한다. rollback 후 새 트랜잭션 조회·payload 비교의 실행은 후속 복구 연결 단계의 책임이다. 이 단계에서 새 트랜잭션 재조회를 검증했다고 표현하지 않는다.
- [TransferRetryPolicy](../src/main/java/com/example/realtime/transfer/messaging/consumer/TransferRetryPolicy.java)는 메시지별 새 Session에서 실패 횟수를 유지한다. 재시도 가능 오류의 첫 두 실패에는 RETRY와 1초, 세 번째에는 RECOVER와 대기 0을 반환한다. 예외 종류가 바뀌어도 카운터는 초기화되지 않는다. 메시지가 다르면 Session도 분리하고, terminal 판단 이후 Session 재사용은 거절한다.
- 정책은 실제 sleep·트랜잭션 시작·감사 저장·DLT 발행·ACK를 실행하지 않는다. RECOVER는 복구가 필요하다는 판단이며 복구 성공이 아니다. PROPAGATE_INTERRUPTION도 업무 재시도를 하지 말라는 판단으로, 실제 호출 경계에서 원래 예외를 전파하고 필요한 interrupt 상태 복원을 수행해야 한다. 이미 설정된 interrupt flag를 분류기가 지우지 않는다.
- [BalanceLimitExceededException](../src/main/java/com/example/realtime/account/exception/BalanceLimitExceededException.java)을 추가해 [Account.deposit](../src/main/java/com/example/realtime/account/domain/Account.java)의 계산 결과 한도 초과만 식별한다. IllegalArgumentException 상속과 기존 오류 메시지를 유지하며, 잘못된 입력 금액 전체를 이 오류로 감싸지 않는다. 검증 전 잔액 대입을 하지 않는 규칙과 트랜잭션 경계는 유지한다.

[분류기 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferFailureClassifierTest.java)는 래핑·SQL 원인 우선순위·이름 있는 UNIQUE·결과 불명·입력/업무 오류·interrupt·원인 순환을 다룬다. [정책 테스트](../src/test/java/com/example/realtime/transfer/messaging/consumer/TransferRetryPolicyTest.java)는 종류가 다른 오류의 3회 제한, 즉시 복구/정지/재확인, 메시지별 횟수와 중단 판단을 다룬다. 기존 Account·Consumer 테스트도 구체적 한도 예외와 미연결 상태의 예외 전파·ACK 미호출을 확인하도록 보강했다. 실행 결과는 PROGRESS에 별도로 기록한다.

8-2 작성 당시에는 120초 운영 목표와 실제 대기·새 트랜잭션·DLT·offset 연결, 재시작 후 영속 복구를 구현하지 않았다. 이후 적용 상태는 아래 8-4 절을 따른다.

## 8-4 Consumer 처리·복구 연결 — 2026-09-23

`TransferCommandConsumer`는 원본 ConsumerRecord를 `TransferRecordProcessor`에 전달하고 정상 반환 뒤에만 ACK한다. Processor는 `Propagation.NEVER`로 바깥 트랜잭션을 거부한다. 매번 별도 Settlement 프록시를 호출하여 최대 3회·고정 1초로 재시도하며 예외 종류가 달라져도 세션 횟수를 유지한다. 감사 조회·복구 자체의 예외는 Settlement 재시도 catch 밖으로 전파한다.

처음에 두 감사 표식을 조회한다. 실패 표식이 있으면 Settlement/재분류를 생략하고 기존 결정으로 복구를 재개한다. 발행 확인만 있으면 정지한다. 두 표식이 확정되어 있으면 DLT를 반복하지 않고 ACK 경계로 돌아간다.

결과 불명 또는 requestId UNIQUE 분류는 원래 Settlement 트랜잭션 종료 후 `CompletedTransferLookup`의 REQUIRES_NEW/readOnly/10초 조회로 확인한다. COMPLETED와 같은 payload이면 성공, COMPLETED이지만 다른 payload이면 충돌 이관, 미존재·예상 밖 상태·조회 실패이면 정지한다. 미존재를 rollback의 확정 증거로 오해하지 않는다.

수신은 **ByteArrayDeserializer + Processor 내부 명시적 JSON 해석**으로 바꿨다. 이전 ErrorHandlingDeserializer의 예외 헤더에서 원문을 추출하는 대신, key/value 둘 다 원본 bytes로 유지하여 동일한 처리/복구/ACK 경계를 사용한다. 잘못된 UTF-8 key·JSON·생성자 검증 실패·null/tombstone·후행 JSON은 INVALID_MESSAGE로 raw 이관한다. 파서 설정 오류는 중단하고 원문이나 파서 예외 상세를 감사 기록에 넣지 않는다. 정상 명령의 신규 업무 실패는 기존 네 필드 JSON 발행 경로, 이미 실패 표식이 있는 재전달은 원본 raw 경로로 복구한다. 입력 헤더는 복사하지 않는다. 이는 DLT payload가 항상 정규화된 JSON이라는 계약이 아니다.

전용 factory는 max.poll.records=1, max.poll.interval.ms=300000, auto commit=false, MANUAL_IMMEDIATE, sync commit/10초를 명시한다. Hikari 연결 획득 대기는 5초다. Processor는 단조 시계의 120초 목표 예산에서 새 Settlement 시도에 15초 여유가 없으면 정지한다. 실행 중 메서드의 강제 취소나 모든 호출을 포함한 절대 120초 상한은 아니다. 기존 CommonContainerStoppingErrorHandler는 이제 미확인/복구 실패의 최종 정지 경계로 남는다.

검증은 PROGRESS의 실제 명령·결과를 따른다. 감사/DLT/offset의 원자성, 동시 복구 선점, 모든 재할당 경합, DLT exactly-once는 보장하지 않는다. Topic 준비·전체 인수 시나리오와 단계 전체 빌드 전까지 기본 비활성화를 유지한다.

## 8-5 명시적 Topic 준비 — 2026-09-23

로컬은 PowerShell 초기화 스크립트로 없는 Topic만 생성한다. 원본·DLT 각각 3 partitions/replication factor 1, cleanup.policy=delete, retention.bytes=-1과 보존 기간 7일/14일을 명시한다. Compose broker의 auto-create는 비활성화하도록 설정 파일을 변경했다. 실행 중 broker 반영·실제 생성은 아직 수행하지 않았다.

기존 Topic은 생성 전에 모두 검사하고 설정 불일치 시 중단한다. 자동 alter/delete나 파티션 증설을 제공하지 않는다. 재실행은 멱등적인 준비 절차이지만 두 Topic 생성의 원자성을 보장하지 않는다. `-CheckOnly`는 조회만 한다. 기본값 상속 대신 명시적인 Topic override를 요구하여 다른 PC의 broker 기본값 차이에 의존하지 않는다.

운영은 배포 담당자의 인증된 관리 절차로 준비하며 로컬 스크립트를 재사용하지 않는다. 보존·용량·권한·복제/ISR 조건은 별도로 확정한다. [Topic 준비 안내](KAFKA_TOPICS.md)에 실행과 불일치 대응을 기록했다. 이번에는 Docker 대역 기반 빠른 스크립트 검증만 수행하며 실제 Topic/CLI/전체 통합 검증은 8단계 종료 시 수행한다.

## 8단계 종료 검증과 활성화 판단 — 2026-09-24

위 8-5 작성 시점 이후 사용자 요청으로 대단계 종료 검증을 실행했다. 로컬 Topic 생성·반복 초기화·CheckOnly와 실제 broker auto-create=false를 확인했다. 전체 테스트의 실제 결과·재할당 테스트 대기 설정 수정 이력은 PROGRESS를 따른다.

기본 Consumer는 **기존 비활성화(false)를 그대로 유지**한다. commit 후 ACK 전의 소유권 이전과 잔액 멱등성은 검증 대상에 포함했지만, 이전 소유자의 미완료 DB 트랜잭션과 새 소유자의 최종 실패 결정 사이 경합에 대한 처리권/fencing 보호는 구현하지 않았다. 기존 8-1의 활성화 보류 조건을 단순 테스트 통과나 복습 문서 작성만으로 해제하지 않는다.

실행 결과 정리는 운영 전 범위 축소 승인이나 8단계 전체 완료의 대체물이 아니다. 이후 사용자 요청에 따른 보호 구현은 다음 절을 따른다. 9단계 기능을 선행 구현하거나 Consumer를 임의로 활성화하지 않는다.

## 메시지 처리권 보호 보완 — 2026-09-24

앞 절의 미구현 상태 이후, `transfer_message_state`(V3)를 추가했다. 기본키는 감사와 같은 group/topic/partition/offset이며 OPEN → COMPLETED 또는 OPEN → FAILED로만 전이한다. 기존 FINAL_FAILURE 표식은 V3에서 FAILED로 backfill한다. 이미 적용한 V1/V2는 변경하지 않는다.

별도 Bean `TransferMessageTransactions`가 REQUIRES_NEW/READ_COMMITTED 트랜잭션에서 `SELECT ... FOR UPDATE NOWAIT`로 메시지 행을 잠근다. Settlement의 REQUIRED 트랜잭션과 JdbcTemplate은 같은 JpaTransactionManager/DataSource를 사용한다. 잔액·거래·COMPLETED는 같은 commit, 최종 실패 감사·FAILED도 같은 commit이다. 최종 실패 감사에는 기존 REQUIRES_NEW 메서드 대신 `saveMessageInCurrentTransaction`(MANDATORY)을 쓴다. DLT 전송은 이 트랜잭션 밖에서 실행하며 확인 감사는 기존 별도 트랜잭션으로 저장한다.

- 다른 실행이 메시지 행을 보유하면 `TransferMessageBusyException`을 STOP으로 분류한다. 잠금 충돌을 업무 실패/재시도 소진으로 간주하여 DLT로 보내지 않는다. 원본 ACK 없이 Consumer를 정지하며 처리 종료 확인 후 재시작한다.
- 성공이 먼저 commit되면 뒤늦은 실패 결정은 ALREADY_COMPLETED로 끝나며 실패 감사/DLT를 만들지 않는다.
- 실패가 먼저 commit되면 늦은 Settlement는 handler를 호출하지 않고 기존 감사 복구로 넘어간다. 같은 원본의 COMPLETED 재전달도 handler를 생략한다.
- 기존 실패는 잠금 안에서 다시 조회해 최초 코드·횟수를 유지한다. FAILED인데 감사가 없거나 COMPLETED와 실패 감사가 공존하면 중단한다.
- prepare는 별도 짧은 트랜잭션에서 OPEN 행을 멱등 생성하며 lock_timeout 1초를 사용한다. 업무 실패 rollback 뒤 OPEN 행은 남고 잠금은 해제되어 다음 시도를 허용한다.

독립 Redis lease나 별도 DB 세션 잠금 대신 **업무와 동일한 DB 트랜잭션의 행 잠금**을 선택했다. 잠금 연결이 끊길 때 업무만 계속 commit되는 별도 세션의 위험과 lease 만료/갱신을 피한다. Kafka generation을 검사하는 fencing token이나 이전 Java 스레드의 강제 취소는 구현하지 않는다. 보호 범위는 이 경로를 사용하는 동일 원본 메시지의 DB 결정이며 외부 부수 효과·DLT exactly-once는 아니다.

배포 시 **구버전 Consumer와 진행 중 DB 트랜잭션을 모두 종료한 후 V3를 적용**한다. 구버전은 새 잠금을 사용하지 않으므로 혼합 rolling 배포는 지원하지 않는다. 동일 group/topic 이름으로 Topic을 삭제·재생성하지 않는다(2026-12-19 [TopicId 키](#메시지-처리-기록-키에-kafka-topicid를-넣는다--2026-12-19) 이후로는 재생성해도 새 메시지가 건너뛰어지지 않는다). 상태 행의 자동 삭제/보존 주기는 아직 정하지 않았으며 임의로 정리하면 중복 방어 근거가 사라진다.

위 보완 소단계에서는 컴파일·단위 테스트만 수행했다. 이후 전체 검증 결과는 다음 절을 따른다.

## 8단계 보완 후 인수 완료 — 2026-09-24

전체 `clean build --offline`가 5분 21초에 성공했다. 38개 클래스·353개 테스트, 실패/오류/건너뜀 0이다. PostgreSQL 미완료 경합·잔액 rollback·감사/상태 동시 rollback·V2→V3 backfill 4개와 Kafka 복구 18개를 포함한다. DB 잠금 충돌은 Spring이 UncategorizedSQLException으로 전달하기도 하므로, 저장소의 NOWAIT 경계에서 SQLState 55P03을 확인해 전용 STOP 예외로 변환한다. 첫 실패와 수정 이력은 PROGRESS에 보존한다.

8단계 구현·인수 검증은 완료했다. **Consumer 기본 false는 명시적 활성화 정책으로 유지**한다. 검증 완료만으로 기존 메시지 소비나 운영 배포를 자동 시작하지 않으며, 실제 환경에서 구버전 작업 종료·V3 적용·Topic/offset 확인 뒤 활성화한다. 테스트의 활성 Consumer로 처리·복구·ACK를 검증한 것과 로컬 운영 데이터에 적용한 것은 구분한다. DLT 중복·혼합 버전 배포 미지원·Topic 세대 식별 한계는 유지한다. 다음 범위는 9-1 FDS 정책 설계다.
