# Realtime Transfer FDS

Kafka 기반 비동기 계좌 이체와 규칙 기반 이상거래 탐지(FDS)를 구현한 학습용 백엔드 프로젝트입니다. 핵심은 API의 성공 응답보다 **중복 요청·동시 이체·후속 처리 실패에도 잔액과 처리 상태를 설명할 수 있는 구조**입니다. 실제 금융 거래 서비스가 아닌 합성 데이터 데모입니다.

[포트폴리오 PDF 초안 (6쪽)](output/pdf/Realtime_Transfer_FDS_Portfolio.pdf) · 2026-10-27 작성, 2026-12-18 FDS DB 대조 확인, 로컬 웹 수동 테스트, 단계 종료 검증 결과와 15단계 완료 반영.

[로컬 데모 화면 캡처](docs/STAGE_15_MANUAL_TEST.md#화면-캡처) · 정상 이체, 같은 요청 재전송, 잔액 부족, FDS 경고, 모바일 배치.

## 무엇을 구현했나요?

- **비동기 이체**: Kafka 발행 확인 후 `202 Accepted`를 반환하고 requestId로 처리 결과를 조회합니다. 202는 이체 완료가 아닙니다.
- **정합성**: PostgreSQL 트랜잭션, 계좌 ID 순서의 비관적 잠금, requestId UNIQUE로 잔액 변경과 중복 처리를 방어합니다.
- **장애 처리**: 제한된 재시도, 메시지 처리 상태·감사 이력, DLT를 사용합니다. 이체 이후 FDS·알림의 상태와 복구를 별도로 관리합니다.
- **FDS**: Redis 시간 구간 집계로 빈도·금액 합계·서로 다른 수취인 수를 평가하고 근거를 JSONB로 저장합니다. 이력 부족은 정상 판정과 구분합니다. 관측 이력이 짧으면 PostgreSQL의 완료 거래와 대조해 누락이 없을 때만 평가를 완료합니다.
- **데모와 운영**: READER/OPERATOR 권한, 상태·적체·메트릭 조회, 작은 웹 데모, 비공개 EC2 배포·백업·복귀 검증 자료를 제공합니다.

## 처리 구조

```mermaid
flowchart LR
  UI["웹 데모 / API 클라이언트"] --> API["Spring MVC · 인증"]
  API --> K["Kafka transfer-command"]
  K --> C["Consumer"]
  C --> DB["PostgreSQL: 이체 트랜잭션"]
  DB --> E["커밋 후 내부 이벤트"]
  E --> F["FDS · Redis 집계"]
  F --> A["PostgreSQL: 평가 상태 · 경고"]
  A --> N["알림 Worker (선택 활성화)"]
  N --> S["Slack"]
  C --> D["실패 기록 · DLT"]
```

하나의 Spring Boot 애플리케이션 안에서 역할을 나눈 구조입니다. 커밋 후 이벤트는 **프로세스 내부 Spring 이벤트**이며, 별도 Kafka 완료 이벤트나 Outbox를 구현한 것은 아닙니다. [트랜잭션 경계·복구·배포 구조](docs/ARCHITECTURE.md)를 참고하세요.

## 직접 실행하고 확인하기

**[로컬 웹 데모 전체 테스트 가이드](docs/LOCAL_DEMO_TEST_GUIDE.md)**를 순서대로 따라가면 됩니다. PC Docker Desktop과 Java 21이 필요하며 EC2는 켜지 않아도 됩니다.

1. 가이드에서 PostgreSQL·Kafka·Redis 및 로컬 토큰을 준비합니다.
2. **실제 이체용 처리 활성화 절차**로 서버를 실행합니다. `Start-LocalDemo.ps1` 기본 실행은 연결 확인용으로 자동 처리가 꺼져 있습니다.
3. [로컬 데모 화면](http://127.0.0.1:8080/demo/index.html)에서 OPERATOR 토큰으로 연결합니다. 서버가 실행 중일 때만 열립니다.
4. 정상 이체 → 같은 요청 재전송 → 잔액 부족 → FDS → 권한 확인 순서로 실행하고 가이드의 결과표를 채웁니다.

토큰·Webhook·비밀번호는 Git/채팅/시연 캡처에 넣지 않습니다. 초기화 명령을 임의로 실행하거나 EC2 운영 환경에 로컬 절차를 적용하지 않습니다. 화면 기능과 제약은 [DEMO_UI](docs/DEMO_UI.md), API 계약은 [API_SPEC](docs/API_SPEC.md)에 있습니다.

## 대표 설계 사례

| 문제 | 선택 | 코드·검증 설명 |
|---|---|---|
| 동일 요청 재전달과 교차 계좌 이체 | requestId 검증 + 순서 있는 DB 잠금 + 단일 트랜잭션 | [중복·동시성 사례](docs/PORTFOLIO_CASES.md#사례-1-중복-요청과-잔액-정합성) |
| 이체는 성공했는데 Redis/FDS가 실패 | 이체/FDS 상태 분리 + 커밋 후 처리 + 복구 스캔 | [후속 처리 사례](docs/PORTFOLIO_CASES.md#사례-2-이체-성공과-fds-실패의-분리) |
| 잔액 부족·전송 불명·반복 실패 | 오류 분류 + bounded retry + 감사/DLT + 불명 상태 보존 | [오류 처리 사례](docs/PORTFOLIO_CASES.md#사례-3-실패를-숨기지-않는-메시지-처리) |
| 보안 보완 이미지로 기존 데이터 교체 | 격리 사본 인수 + 백업/복귀 + 원본 최소 인수 | [배포 사례](docs/PORTFOLIO_CASES.md#사례-4-기존-데이터를-보존하는-배포) |
| 새 계좌의 첫 거래도 FDS 이력 부족으로 실패 | PostgreSQL 완료 거래 대조 + 별도 이력 상태 `DATABASE_VERIFIED` | [이력 대조 사례](docs/PORTFOLIO_CASES.md#사례-5-짧은-관측-이력의-db-대조-확인) |

## 확인한 결과와 적용 범위

| 근거 | 실제 확인 | 확대하지 않는 범위 |
|---|---|---|
| [12단계 부하·장애 인수](docs/STAGE_12_ACCEPTANCE.md), 2026-10-02 | 본 측정 12회 × 200건 = 2,400건 PASS, 계좌별 잔액 대조 | 당시 환경 결과. 현재 Boot 4의 재측정·운영 최대 TPS가 아님 |
| [Boot 4 이관 기록](docs/BOOT_4_MIGRATION.md), 2026-10-19 | 로컬 XML 90클래스/833개 실패·오류·건너뜀 0 및 코드 커밋 CI 근거 | 최종 로컬 전체 명령의 완전한 로그·exit/시간 미보존. 이후 UI 변경까지 포함한 전체 결과가 아님 |
| [14단계 배포 인수](docs/DEPLOYMENT_ACCEPTANCE.md), 2026-10-20~21 | 격리 후보의 FDS·DLT·재기동, 원본의 정상/중복 최소 인수 | 단일 비공개 EC2 데모. HA·PITR·무손실 다운그레이드 보장이 아님. 2026-12-18 AWS 계정 정지로 지금은 접속 불가 |
| [데모 UI 검증](docs/DEMO_UI.md), 2026-10-21 | JS 8개, 선택 MVC/보안 31개, 합성 응답 브라우저 확인 | 실제 웹→Kafka→DB 수동 테스트와 현재 전체 회귀는 별도 |
| [FDS DB 대조 확인](docs/PORTFOLIO_CASES.md#사례-5-짧은-관측-이력의-db-대조-확인), 2026-12-16 | 로컬 단위 89개·FDS 통합 33개, 병합 전 PR CI의 `clean build`·이미지 검사 통과 | 새 테스트의 수정 전 실패 여부는 미확인. EC2 배포 전 |
| [웹 수동 테스트](docs/STAGE_15_MANUAL_TEST.md), 2026-12-18 | 로컬 웹→Kafka→DB 가이드 11개 항목(선택 2개 포함) 통과. 새 계좌 첫 이체의 FDS `COMPLETED`, 빈도·고액·수취인 경고, 재시작 뒤 보존 확인 | 사용자 요청으로 Claude가 내장 브라우저로 실행(사람이 직접 조작하지 않음). 캡처는 같은 날 따로 찍음. 자동 회귀를 대신하지 않음 |
| [15단계 종료 검증](docs/PROGRESS.md#15단계-단계-종료-검증--2026-12-18), 2026-12-18 | main `468101e`에서 캐시 없는 전체 `clean build` 성공(8분 46초). 91개 클래스·851개 테스트 실패·오류·건너뜀 0, PostgreSQL·Kafka Testcontainers 포함 | 로컬 Windows 실행. 이미지 검사는 PR CI 결과. EC2 재검증·성능 재측정 아님 |

테스트 수는 서로 다른 날짜·범위의 결과이므로 합산하지 않습니다. 새로운 실행 결과는 [PROGRESS](docs/PROGRESS.md)에 남깁니다.

## 현재 상태 — 2026-12-18

- **14단계**: 합의한 개인 비공개 EC2/SSM 데모 범위로 마무리했습니다. 2026-12-18 AWS 계정이 정지돼 지금은 EC2 데모와 S3 백업에 접근할 수 없습니다. 배포·백업·복귀 검증 기록은 당시 결과로 남깁니다.
- **15단계**: 2026-12-18 완료로 판단했습니다. 로컬 웹 데모·수동 테스트 가이드·포트폴리오 설명 자료를 준비했습니다. 2026-12-18에 가이드 전체를 실행해 [결과](docs/STAGE_15_MANUAL_TEST.md)를 기록했습니다.
- **12월 보완**: FDS 짧은 이력의 DB 대조 확인과 Tomcat 11.0.30·OS 패키지(glibc, shadow) 보안 패치를 main에 병합했습니다.
- **단계 종료 검증**: 2026-12-18 캐시 없는 전체 `clean build`로 851개 테스트가 모두 통과했습니다.
- **완료 범위**: 웹 수동 테스트와 단계 종료 검증 결과를 근거로 15단계를 완료로 판단했습니다. 화면 캡처는 완료 판단 뒤 같은 날 추가했습니다. EC2 재검증·성능 재측정은 완료 범위에 포함하지 않았습니다.
- 로컬 UI와 12월 변경은 EC2에 배포하지 않았고, AWS 계정 정지로 재배포 계획도 없습니다. 지금 확인할 수 있는 데모는 로컬 실행뿐입니다.

## 기술과 한계

Java 21 · Spring Boot 4.0.8 · Spring MVC/Security · JPA · PostgreSQL/Flyway · Kafka · Redis · Testcontainers · Gradle 8.14.6 · Docker Compose · Nginx · AWS EC2/S3/SSM.

DB·Kafka·Redis·Slack을 하나의 원자적 트랜잭션으로 묶지 않았습니다. exactly-once, 중복 없는 Slack 전달, 공개 인터넷 서비스 수준의 인증/고가용성을 주장하지 않습니다. Bearer 역할 인증은 데모 접근 제어이며 고객별 계좌 소유권 모델이 아닙니다. 로컬 Compose와 EC2 보완 이미지의 버전·검증 환경도 구분합니다.

## 문서 안내

- 설계: [전체 개요](docs/PROJECT_OVERVIEW.md) · [아키텍처](docs/ARCHITECTURE.md) · [설계 결정](docs/DECISIONS.md)
- 포트폴리오: [대표 사례와 증거](docs/PORTFOLIO_CASES.md) · [15단계 면접 설명 초안](docs/STAGE_15_REVIEW.md)
- 시연: [전체 테스트 가이드](docs/LOCAL_DEMO_TEST_GUIDE.md) · [화면 사용법](docs/DEMO_UI.md) · [API](docs/API_SPEC.md)
- 배포(2026-12-18 AWS 계정 정지 전 기록): [EC2 안내](docs/EC2_DEPLOYMENT.md) · [14단계 운영 기준](docs/STAGE_14_OPERATIONS.md) · [이미지 점검 기록](docs/STAGE_14_IMAGE_SCAN.md)
- 작업 재개: [최신 진행](docs/PROGRESS.md) · [인수인계](docs/CLAUDE_HANDOFF.md)
- 이전 단계 복습: [1단계](docs/STAGE_1_REVIEW.md)부터 [14단계](docs/STAGE_14_REVIEW.md)까지 각 `STAGE_N_REVIEW.md`
- 보존 자료: [요약 전 README](docs/README_HISTORY.md). 날짜별 이력·과거 실행 안내이며 최신 실행 가이드를 대신하지 않습니다.
