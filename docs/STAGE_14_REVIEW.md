# 14단계 복습·면접 질문

기준일: 2026-10-21. 단일 EC2의 접근 제한 데모 배포와 보안 후보 교체를 복습한다. 원본 `fds-demo`의 새 이미지 적용·정상/중복 최소 인수를 통과했고 [수동 운영·보관 기준](STAGE_14_OPERATIONS.md)까지 연결해 합의한 개인 비공개 학습 범위를 마무리했다. 이 문서는 기존 실행 증거를 정리한 자료이며 새 테스트·AWS 작업이나 공개/상용 서비스 승인을 뜻하지 않는다. 최신 상태는 [진행 기록](PROGRESS.md), 실제 실행은 [배포 안내](EC2_DEPLOYMENT.md)를 따른다.

## 1. 이번 단계에서 해결한 문제

로컬에서 성공한 코드를 서버에 올리는 것만으로 배포가 끝나지는 않는다. 같은 이미지인지, 기존 데이터와 비밀을 유지하는지, 프로세스와 실제 처리 상태가 같은지, 실패 때 어느 시점으로 돌아갈 수 있는지를 확인했다.

선택한 구조는 Ubuntu 24.04 x86_64 단일 EC2에 앱·Nginx·PostgreSQL·Redis·Kafka를 Compose로 실행하는 방식이다. Nginx만 호스트 `127.0.0.1:8080`에 연결하고 사용자는 SSM 포워딩으로 접근한다. 도메인·인터넷 공개 HTTPS·고가용성 서비스의 완성을 주장하지 않는다.

### 검토한 대안과 선택 이유

| 문제 | 이번 선택 | 비용과 제외한 대안 |
| --- | --- | --- |
| 원격 접근 | SSM 터널·역할별 Bearer | 도메인 없이 제한된 합성 데이터 데모를 제공한다. 공개 HTTPS/ALB를 구성·검증한 것은 아니다. |
| 실행 플랫폼 | 단일 EC2/Compose | 작은 프로젝트의 기동·저장·복구 경계를 직접 확인한다. Kubernetes의 운영 복잡도를 추가하지 않지만 호스트 장애에 취약하다. |
| 저장소 | 같은 호스트의 단일 DB/Redis/broker | 크레딧 실습 범위에서 기존 애플리케이션을 배포한다. RDS·다중 broker·Redis 이중화의 가용성과 관리 기능을 대체하지 않는다. |
| 이미지 전달 | 비공개 S3·짧은 presigned URL·checksum·load | registry/장기 access key를 추가하지 않았다. checksum은 바이트 일치이며 독립 서명이나 배포 인수 자체는 아니다. |
| 보안 수정 | 지원 계열 이관·수정 패치·새 검사 | 사용자가 Boot 4 이관을 선택했다. 예외·유료 지원도 비교했으며, 무시 규칙을 늘려 gate를 통과시키지 않았다. |
| 업그레이드 | 격리 사본 인수 후 원본 교체 | 원본에서 모든 실험을 반복하지 않는다. broker 교체와 Kafka feature 승격을 분리했고 무손실 downgrade를 보장하지 않는다. |

## 2. 작성한 파일이 하는 일

| 파일 | 실제 역할 |
| --- | --- |
| [Dockerfile](../Dockerfile) | JDK 빌드와 JRE 실행 분리, 앱 UID 10001, 실행 JAR와 revision label 구성. 앱 Docker healthcheck는 없다. |
| [배포 Compose](../compose.deploy.yml) | 내부 서비스 주소, loopback Nginx, file secrets/configtree, 자원·로그 제한, 영속 volume과 기본 비활성 처리 설정. |
| [후보 override](../compose.deploy.candidate.yml) | 검사한 인프라 4개 이미지와 pull 금지만 선택한다. 앱 이미지·기능·포트·volume을 바꾸는 파일이 아니다. |
| [Nginx](../deploy/nginx.conf) | 요청 크기/timeout 제한, Authorization 전달, 앱 재생성 뒤 DNS 재조회, POST의 자동 upstream 재시도 금지. |
| [운영 프로필](../src/main/resources/application-prod.yml) | DB·Kafka·Redis 주소와 비밀을 외부에서 받고 health 상세를 숨긴다. |
| [빌드 설정](../build.gradle) | Boot 4.0.8·Java 21과 Tomcat/Jackson 패치·LZ4 정렬, 전체 테스트와 별도 opt-in 부하 작업을 구분한다. |
| [후보 식별 manifest](../deploy/candidate-images.json) | 네 인프라 후보의 Desktop 식별·archive/report·출처 정보를 연결한다. EC2 native ID와 구분한다. |
| [후보 묶음 exporter](../scripts/Export-CandidateDeploymentBundle.ps1) | 기존 이미지·보고서·source/checksum을 검사해 허용 파일만 전달 묶음으로 만든다. 서버를 기동하지 않는다. |
| [출처 receipt](../scripts/Export-DeploymentSourceReceipt.ps1) | 실제 묶음 구성과 커밋의 배포 입력을 연결한다. 서명된 CI attestation은 아니다. |
| [후보 preflight](../scripts/Test-DeploymentCandidateImages.ps1) | 기록한 Desktop 후보의 drift를 읽기 전용으로 검사한다. 새 보안 검사나 EC2 인수가 아니다. |
| [Kafka 후보 recipe](../deploy/images/kafka4.Dockerfile) | 공식 배포 경로를 보존하고 JRE·정렬 의존성·strict lock/checksum·짧은 오프라인 확인을 적용한다. |
| [보안 검사 정책](../.github/grype.yaml), [CI](../.github/workflows/ci.yml) | 테스트 성공 뒤 이미지 build/scan과 증거 보존. 프로젝트 ignore는 비어 있고 high gate를 유지한다. |

Nginx/Redis 파생 구성과 zlib/OpenSSL 단계는 [인프라 recipe 안내](../deploy/images/README.md)를 따른다. 전체 upstream 이미지를 자체적으로 모두 보안 지원하는 프로젝트로 설명하지 않는다.

### 현재 서버의 실행 기준은 별도다

원본 적용 때 검증한 설정을 root 전용 `/opt/fds-promote-kgeh6psb/compose.promotion.json`으로 확정했다. 프로젝트는 `fds-demo`이며 후보 이미지 5개·기존 6개 external volume·원본 secret 경로·loopback 8080을 명시한다. 이 private 서버 파일은 저장소 파일이 아니다.

기존 `compose.deploy.yml`만 실행하거나 과거 `deployment.env`만 수정하면 현재 실행과 달라질 수 있다. [현재 운영 기준](EC2_DEPLOYMENT.md)을 사용하며 구버전 Compose·과거 격리 helper를 원본에 재사용하지 않는다. 현재는 Consumer/FDS 집계/자동 복구만 true, 수동 FDS·알림·dispatch·수동 알림은 false다.

## 3. 검증 증거를 읽는 법

아래는 서로 다른 환경·시점의 실제 결과다. 합계로 더하거나 원본에서 모두 다시 실행한 것으로 표현하지 않는다. EC2 결과는 사용자 SSM 실행 출력을 확인한 것이며 에이전트가 직접 AWS를 호출한 결과가 아니다.

| 범위·시점 | 실제 확인 | 확대해서 말하지 않을 것 |
| --- | --- | --- |
| 최종 패치 로컬, 10월 19일 XML/20일 보존 확인 | 90개 클래스·833개 테스트, 실패/오류/건너뜀 0 | 해당 최종 전체 명령의 exit·완전한 로그·벽시계 시간은 미보존이다. 앞선 7분 45초 성공 회차와 혼합하지 않는다. |
| 코드 `c382011`의 원격 CI | [run 39385246130](https://github.com/JunMass/realtime-transfer-fds/actions/runs/39385246130) build/test·앱 이미지 scan 성공 | 로컬 최종 전체 명령의 누락된 exit 증거를 복원한 것은 아니다. |
| 최종 전달 후보, 10월 20일 | clean 앱+인프라 4개 모두 동일 Grype DB로 Critical/High 0/0 | 영구적인 무취약성·실제 악용 불가능·새 시점 최신 판정은 아니다. |
| 같은 최종 후보 격리 인수, 10월 20일 | 정상/중복·빈도 Alert·이력 준비 후 FDS 완료·업무 실패/DLT·정상 재기동 보존 | 원본의 모든 시나리오 재실행·강제 전원 유실·모든 장애 복구 인수는 아니다. |
| 원본 새 이미지 기동, 10월 21일 | 5개 이미지 교체, health/readiness/info 200, 처리 비활성 확인 | Compose의 app Healthy 진행 표시를 앱 Docker healthcheck 존재 근거로 쓰지 않는다. |
| 원본 선택 기준값, UTC 05:51:53 | 계좌 2/거래 7/Alert 1, 잔액 984000/16000, V1~V6 성공, 기존 거래 7 이체/FDS 완료 | 교체 직전 SQL 전수 hash 비교나 격리 14거래의 원본 복사가 아니다. |
| 원본 Kafka 기준값 | 기존 TopicId·3 partition/RF 1, finalized metadata 3.9-IV0·kraft 0, earliest/latest source 9/0/0·DLT 0 | end offset 9는 현재 메시지 9개가 보존됐다는 뜻이 아니다. |
| 원본 정상/중복 최소 인수, UTC 06:18:45 무렵 | 동일 UUID의 1000원 POST 2회 모두 202 → 신규 거래 8 한 건, 총 8건·잔액 983000/17000 | 두 202만으로 거래 1회 또는 시스템 전체 exactly-once를 주장하지 않는다. |
| 원본 소비·후속 관측 | source end/committed 11/11·lag 0, DLT 0, FDS 작업/PENDING 0 | 새 거래 FDS 완료나 잔액 부족/DLT 경로를 원본에서 재검증한 것은 아니다. |

원본 요청 ID는 `fd500014-0021-4000-8000-000000000001`이다. 이체는 COMPLETED, FDS는 `FAILED/FDS_INSUFFICIENT_HISTORY`·시도 1·다음 재시도 null·신규 Alert 0이며 기존 Alert 1건은 유지됐다. 복구 스캔의 lastScanCompletedAt은 `2026-10-21T06:18:37.077009317Z`다. **빈 스캔 완료를 실패 거래의 실제 복구 성공으로 설명하지 않는다.**

### 격리 인수의 대표 수치

10월 20일 최종 후보 `fds-acceptance-qcnwbng3`에서 중복 요청은 거래 8 한 건만 생성했다. 다음 서로 다른 요청 5개 후 총 13거래·잔액 978000/22000, 거래 12/13의 HIGH_FREQUENCY 관측값 5/6·임계 5·PT5M·WARMING_UP evidence를 확인했다. 그때 Alert는 기존 1+신규 2로 총 3건이었다.

잔액 부족 요청은 거래를 만들지 않고 같은 source offset 16의 FINAL_FAILURE/FAILED·DLT_PUBLISHED/SENT를 남겼다. 잔액·총 거래는 불변, DLT end 1·group 17/17·lag 0이었다. 실제 관측 시작 후 610초 이상 지난 **새 거래 14**는 이체/FDS 모두 COMPLETED였고 총 14거래·잔액 977000/23000·Alert 3을 확인했다. 과거 이력 부족 거래를 자동 재평가한 결과가 아니다.

정상 stop/start 뒤 DB의 위 수치, Redis count 7/started `1792500333149`, source end 18/DLT end 1·group 18/18·lag 0, metadata 3.9-IV0/kraft 0 및 HTTP 준비 상태가 유지됐다. [실행 인수](DEPLOYMENT_ACCEPTANCE.md)에 최초 실패와 상세 범위를 보존했다.

## 4. 데이터·비밀·복귀 경계

앱에는 실제 DB 비밀번호와 역할 토큰 해시를 Compose file secrets로 mount하고 `SPRING_CONFIG_IMPORT=configtree:/run/secrets/`로 읽게 했다. 실제 reader/operator 토큰 파일은 컨테이너로 전달하지 않는다. 일반 Compose의 file secret은 호스트 bind이므로 UID/mode 선언만으로 파일 소유권이 자동 변경된다고 가정하지 않는다.

기록한 secret 부모는 root 700, 앱이 읽는 개별 파일은 UID/GID 10001·400, 실제 토큰 파일은 root·600이다. root/Docker 관리자는 여전히 읽을 수 있어 Secret Manager·암호화 금고·개인별 자격 증명 회수를 완성한 것이 아니다. 토큰을 URL/argv/로그로 출력하지 않고 메모리에서 curl stdin 헤더로 전달했다.

원본 교체 직전에는 PostgreSQL·Redis·Kafka 로그·Kafka 추가 data·shared config·secrets의 **6개 중지 volume**과 명시한 설정을 `/var/backups/fds-preupgrade-uDX706BL`에 보존했다. 결과는 표시 사용량 **77M**, checksum 대상 **11개 모두 OK**, 디렉터리 root 700·완료 파일 root 600이다. 기존 원본 권한을 변경하지 않고 archive의 numeric UID/GID와 volume 루트 metadata도 보존했다.

이 snapshot은 **7거래 시점의 같은 서버 백업**이다. 현재 원본은 8거래이고 새 거래까지 외부 백업에 포함됐다는 증거는 없다. 별도 S3 보관·재다운로드 검증은 앞선 백업의 증거다. checksum OK·archive 목록 확인·실제 복원 성공·독립 서버 재해 복구는 서로 다른 확인이다.

구버전 이미지와 이전 7거래 archive를 또 다른 경로에 복원해 저장소·앱 조회를 확인한 기록은 있다. 그러나 새 버전이 기록한 현재 8거래 volume을 구버전으로 바로 여는 무손실 downgrade를 시험한 것은 아니다. 복귀하면 교체 후 쓰기를 잃을 수 있으므로 쓰기 중지·복귀 경계와 데이터 손실 합의가 먼저다. [교체·복귀 기준](DEPLOYMENT_REPLACEMENT.md)을 따른다.

## 5. 실패를 어떻게 구분하고 보완했나

| 실제 실패 | 확인한 원인과 수정 | 잘못된 해석 |
| --- | --- | --- |
| 사본 Kafka가 meta.properties AccessDenied | 파일은 644/1000이었으나 bind 루트가 700/root여서 UID 1000이 통과하지 못했다. 저장소 중지 뒤 해당 사본 디렉터리 2개의 소유자만 비재귀 변경했다. | 데이터 손상으로 보고 재format·재귀 chmod·원본 삭제를 하는 것. |
| 재기동 안내의 app Healthy 대기 timeout | 앱에는 Docker healthcheck가 없는데 안내가 `running healthy`를 요구했다. running과 실제 HTTP로 수정하고 Nginx만 시작해 후속 비교했다. | `running NONE`을 업무 앱 장애로 단정하거나 전체 재시작/빌드를 반복하는 것. |
| 원본 백업의 VOLUME_NAME_MISMATCH | 안내 Bash 함수의 비local 반복변수가 caller의 local 서비스 변수를 바꾸었다. 별도 local 변수로 수정하고 첫 tar 전 중단 지점부터 재개했다. | 실제 volume이 바뀌었다고 판단하거나 이미 쓴 private 파일을 덮는 것. |
| Boot 4 최초 앱 scan 실패 | Tomcat/Jackson 매칭 뒤 같은 계열 수정판을 적용하고 새 앱·보고서를 만들었다. | BOM 사용 또는 기능 테스트 통과만으로 보안 gate를 생략하는 것. |

앞의 health 대기·Bash 범위 오류는 **에이전트가 안내한 운영 명령의 결함**이고 Kafka 사본 권한은 복원 준비의 결함이다. 이를 프로젝트 업무 로직의 장애나 성능 개선 사례로 포장하지 않는다. 최초 실패·부분 산출물을 보존하고 원인에 해당하는 범위만 재확인했다.

## 6. 예상 면접 질문과 코드 기반 답변

각 답변은 약 1분으로 말한 뒤 꼬리 질문의 보장 경계를 덧붙인다.

### Q1. 왜 EC2 한 대이고 Kubernetes나 RDS가 아닌가요?

이번 목표는 합성 데이터 데모를 적은 구성 요소로 배포하고 이미지·기존 저장소·접근 제어·복귀 경계를 검증하는 것이었습니다. 단일 EC2/Compose로 각 저장소의 연결과 권한을 직접 관찰했습니다. 구성의 단순함을 얻는 대신 호스트와 DB·broker가 단일 장애점입니다. 요구 가용성이나 운영 부담이 달라지면 관리형 DB·다중 broker를 먼저 비용과 함께 비교하겠습니다.

꼬리 질문: 단일 노드 replication factor 1·AOF everysec·같은 디스크 백업은 고가용성이나 무손실 복구를 보장하지 않는다.

### Q2. SSM이면 HTTPS 없이 안전한가요?

이번에는 Nginx를 호스트 loopback에만 바인딩하고 승인된 사용자가 SSM 터널로 접근했습니다. 여기에 [DemoSecurityConfiguration](../src/main/java/com/example/realtime/security/DemoSecurityConfiguration.java)의 헤더 Bearer·READER/OPERATOR allowlist를 적용했습니다. 이는 공개 웹 서비스의 HTTPS·고객 인증·계좌 소유권 검증을 대체하지 않습니다. 공개 범위 확대는 별도 TLS/방화벽·인증 검토와 검증이 필요합니다.

꼬리 질문: 브라우저의 보호 API 401은 서버 미기동이 아니라 인증 헤더 부재일 수 있다. 역할 토큰은 개인별 만료/회수 기능이 없다.

### Q3. 실행 중인 이미지가 검사한 것과 같다는 걸 어떻게 알았나요?

태그만 비교하지 않았습니다. manifest·archive·report checksum과 source receipt를 연결하고, EC2 load 뒤 native image ID·linux/amd64·앱 revision을 대조했습니다. 앱 입력은 `c382011`의 clean source이며 배포 설정 커밋과 구분했습니다. Desktop index, Linux manifest/native ID, report의 config ID는 다른 대상을 식별하므로 문자열이 같아야 한다고 가정하지 않았습니다.

꼬리 질문: label은 자체 주장이고 checksum은 동일성 근거다. 독립 서명·공급망 신뢰까지 완성한 것은 아니다. 자세한 식별표는 [검사 기록](STAGE_14_IMAGE_SCAN.md)에 있다.

### Q4. secret 파일과 non-root면 비밀번호 노출을 막을 수 있나요?

이미지에 실제 비밀을 굽지 않고 configtree 파일로 주입했습니다. 앱 UID 10001이 mount 파일을 읽도록 호스트 권한을 맞추고 실제 역할 토큰은 host root-only 파일로 보관했습니다. non-root·읽기 전용 파일시스템·capability 제거는 공격 표면을 줄이는 제한이지만 Docker/root 관리자의 읽기까지 막지는 못합니다. 파일 경로와 UID는 실행 주체 관점에서 실제 확인해야 합니다.

꼬리 질문: 이식한 volume의 하위 파일이 읽혀도 부모 디렉터리의 탐색 권한이 없으면 실패한다. `777`이나 상시 root로 해결하지 않았다.

### Q5. health가 UP이면 이체와 FDS도 정상인가요?

아닙니다. [Consumer health indicator](../src/main/java/com/example/realtime/operations/TransferConsumerHealthIndicator.java)는 로컬 listener 생명주기를 보고 broker 할당·lag·처리 진전은 증명하지 않습니다. [WorkerInfoContributor](../src/main/java/com/example/realtime/operations/WorkerInfoContributor.java)의 FDS/알림 관측과 HTTP readiness를 구분했습니다. GET health/liveness는 익명이지만 readiness/info는 READER 또는 OPERATOR 인증이 필요합니다. 앱에는 Docker healthcheck도 없어 실제 HTTP를 확인하고, 이체는 DB·Kafka group·API 결과를 함께 비교했습니다.

꼬리 질문: DISABLED도 해당 health는 UP일 수 있고, info의 복구 COMPLETED는 스캔 종료이지 모든 실패 거래의 복구 성공이 아니다.

### Q6. PostgreSQL dump가 있는데 왜 volume까지 백업했나요?

이 시스템은 DB 외에 Kafka 메시지/offset·KRaft metadata와 Redis 관측 상태를 사용합니다. PG dump 하나로 세 저장소의 일관된 복귀를 설명할 수 없었습니다. 쓰기 주체와 저장소를 중지한 시점에 실제 mount를 확인하고 6개 volume·private config·이미지 참조를 함께 보존했습니다. 실제 복원 인수는 앞선 7거래 백업을 원본과 분리한 경로에 복원한 결과이며, 이번 77M snapshot을 다시 복원한 것은 아닙니다.

꼬리 질문: volume 존재는 백업이 아니고 파일 checksum 일치는 서비스 복원 인수가 아니다. 새 원본 거래 8은 교체 전 7거래 snapshot에 없다.

### Q7. Kafka 4로 올렸으니 metadata도 4인가요? 롤백은요?

broker 소프트웨어와 finalized feature는 별개로 취급했습니다. 새 broker에서 기존 cluster/TopicId/log 경로를 유지하고 실제 finalized metadata 3.9-IV0·kraft 0을 확인했습니다. 업그레이드와 feature 승격·재format을 한 번에 수행하지 않았습니다. 다만 이 관측만으로 새 쓰기 뒤 구버전의 직접 기동이 항상 안전하다고 보장하지는 않습니다.

꼬리 질문: 검증한 복귀는 이전 7거래 백업을 새 경로에 복원한 것입니다. 태그만 되돌리는 방식이나 교체 후 쓰기를 보존하는 downgrade와 다릅니다.

### Q8. 중복 요청 검증으로 무엇을 보장했나요?

원본에 같은 requestId·payload의 1000원 명령을 두 번 발행했습니다. 두 202 뒤에도 DB에는 거래 8 한 건만 생기고 두 계좌 잔액은 한 번만 바뀌었습니다. [SettlementService](../src/main/java/com/example/realtime/transfer/service/SettlementService.java)의 트랜잭션·잠금·requestId 멱등 경계를 실제 배포에서도 확인한 것입니다. Kafka group 11/11·lag 0과 DLT 0을 함께 확인했습니다.

꼬리 질문: 선택한 시나리오에서 잔액 변경 1회를 확인한 것이며 분산 트랜잭션이나 시스템 전체 exactly-once는 아니다. 충돌 payload·모든 장애 시점은 별도 기존 테스트 근거다.

### Q9. 이체 COMPLETED인데 FDS FAILED면 배포가 실패한 것 아닌가요?

이체와 사후 탐지를 분리했기 때문에 서로 다른 상태입니다. 새 원본 거래는 잔액 이동이 완료됐지만 Redis 관측 이력이 부족해 FDS_INSUFFICIENT_HISTORY를 기록했습니다. 시도 1·다음 재시도 null은 이를 자동 재평가할 대상으로 보지 않는 정책과 일치합니다. 같은 후보의 격리 환경에서는 실제 관측 시간을 확보한 뒤 새 거래의 FDS COMPLETED도 확인했습니다.

꼬리 질문: HIGH_FREQUENCY는 이력 준비 중에도 현재 관측 5건으로 경고를 남길 수 있었다. FDS 완료는 평가 완료이며 안전한 거래나 실제 사기 탐지 정확도 인증이 아니다.

### Q10. Critical/High 0이면 취약점이 없나요? 왜 Boot 4를 선택했나요?

아닙니다. 10월 20일의 같은 도구·정책·DB와 정확한 후보 5개에 대한 매칭 결과입니다. Medium 이하와 자체 fds-zlib의 advisory 매핑 사각지대가 남아 출처·패치·수동 공지 추적을 함께 남겼습니다. Boot 3 무료 지원 종료와 공개 수정 계열을 비교한 뒤 사용자와 Boot 4를 선택했고, 최초 새 앱의 매칭은 Tomcat 11.0.27/Jackson 3.1.8로 보완했습니다. HTTP/Kafka Jackson 3과 JSONB/Flyway 호환용 Jackson 2 bridge도 구분했습니다.

꼬리 질문: 테스트·보안 gate·서비스 호환성은 다른 증거다. 임시 override는 Boot BOM이 수정판을 포함할 때 재검토하고 공식 이미지 복귀도 새 산출물 검사/인수 뒤 결정한다.

### Q11. 장애 대응 중 어떤 실수를 했고 어떻게 줄였나요?

사본 Kafka 권한·앱 healthcheck 없는 대기 조건·Bash 동적 변수 범위가 각각 기동/안내를 중단시켰습니다. 실패 출력부터 대상과 범위를 확인했고 사본 소유권만 비재귀 보완하거나 실제 HTTP 조건으로 수정하고 중단 지점부터 재개했습니다. 재format·원본 덮어쓰기·전체 재실행으로 문제를 덮지 않았습니다. 실패를 숨기지 않고 수정 주체와 증거를 기록했습니다.

꼬리 질문: 이들은 안내·배포 준비 결함이지 업무 애플리케이션의 오류로 꾸며 낸 사례가 아니다. 부분 산출물을 자동 삭제하지 않고 재실행의 안전성을 먼저 검사했다.

## 7. 현재 한계와 필요한 다음 개선

- 단일 호스트·단일 저장소 구성, RF 1, AOF everysec의 가용성/유실 경계를 유지한다. 독립 서버/디스크 재해 복구·PITR·검증된 RTO/RPO는 없다.
- 공개 HTTPS·고객별 계좌 소유권·개별 자격 증명 회수·중앙 secret manager는 미구현이다. 공개 서비스 인수로 표현하지 않는다.
- 실제 Slack은 이번 원본/최종 후보 인수에서 비활성이다. 과거 11단계 실제 수신 증거를 이번 전체 이체→Slack 성공으로 바꾸어 쓰지 않는다.
- scanner는 날짜/DB에 한정된다. 자체 패치·정렬 JAR 유지보수와 낮은 심각도 경고가 남으며 모든 라이선스/NOTICE·법적 조건을 최종 인수한 것은 아니다. 공개 이미지 재배포는 승인되지 않았다. [유지보수·고지 경계](CANDIDATE_MAINTENANCE.md)를 따른다.
- 교체 전 77M 백업은 현재 신규 거래를 포함하지 않는다. 외부 backup 갱신·보관 기간·삭제·lifecycle·예산 알림의 실제 설정 여부는 운영 문서와 실행 증거로 따로 확인한다. 문서상 기준을 AWS 자동 설정 완료로 표시하지 않는다.
- 개선은 요구에 맞춰 우선순위를 정한다. 먼저 현재 실행 파일·원본/사본 구분과 비용/중지·백업 경계를 유지하고, 필요할 때 새 외부 백업/독립 복구·공식 수정 이미지 복귀·관측 자동화를 각각 승인받아 진행한다. 지금 후속 서비스를 미리 구현하지 않는다.

## 8. 1~2분 프로젝트 설명 예시

“Kafka 기반 비동기 이체와 사후 FDS를 구현한 뒤, 실제 서버에서도 기존 데이터와 접근 정책을 유지하며 교체할 수 있는지 확인했습니다. 단일 EC2에 Compose로 배포하고 Nginx는 loopback에만 열어 SSM 터널과 역할별 토큰으로 접근했습니다. 비밀값은 이미지에 넣지 않고 파일 기반 configtree로 주입했습니다.

기존 인프라 이미지의 보안 검사 실패를 그대로 기록한 뒤 지원 계열과 수정 패치를 검토했습니다. 앱은 Boot 4로 이관하고 최종 XML 833개 테스트·같은 코드 커밋의 CI, 다섯 후보의 동일 DB Critical/High 0 결과를 확보했습니다. 검사한 archive와 커밋·서버 native ID도 연결했습니다.

실제 교체 전에 중지된 데이터와 설정을 백업하고 격리 사본에서 중복 이체·빈도 경고·이력 준비 후 FDS 완료·DLT·정상 재기동 보존을 검증했습니다. 원본에는 기존 여섯 volume을 그대로 연결해 새 이미지를 적용했습니다. 동일 1000원 요청 두 번에 거래는 한 건만 생겼고 잔액도 한 번만 이동했으며 Kafka lag와 DLT는 0이었습니다. 원본 FDS는 초기 이력 부족으로 별도 기록했고 복구 빈 스캔을 거래 복구 성공이라고 과장하지 않았습니다.

단일 서버의 가용성, 교체 후 쓰기를 보존하는 downgrade, 독립 재해 복구와 공개 HTTPS는 아직 보장하지 않습니다. 기능·보안·운영 증거를 구분하고 최초 실패와 현재 한계까지 재현 가능하게 남긴 점이 핵심입니다.”

## 문서 검증 범위

이번 변경은 복습 문서 작성이다. `git diff --check`와 상대 파일 링크 존재 여부를 확인하며 컴파일·단위/통합 테스트·build·이미지 scan·EC2 작업은 새로 실행하지 않는다. 상세 수치·식별값과 역사적 실패는 [진행 상태](PROGRESS.md), [이미지 검사](STAGE_14_IMAGE_SCAN.md), [이관 기록](BOOT_4_MIGRATION.md), [인수인계](CLAUDE_HANDOFF.md)에 남긴다.
