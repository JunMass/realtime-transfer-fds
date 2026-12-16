# 10단계 인수 결과와 검증 한계

2026-09-28. 실행 수치의 최종 근거는 [PROGRESS](PROGRESS.md)다. 테스트 데이터는 격리된 PostgreSQL/Redis/Kafka 컨테이너에만 생성한다. 로컬 Compose 데이터 이관이나 운영 활성화와 구분한다.

전체 `.\gradlew.bat clean build --offline` 성공(8분 28초): **58개 클래스·563개 테스트, 실패/오류/건너뜀 0**. FdsRecoveryIntegrationTest 21개는 기존 상속 8개와 신규 13개로 구성된다. 문서 마무리 시 보고서만 재확인했고 전체 테스트를 반복하지 않았다.

## 자동화 검증 범위

| 항목 | 검증 방식과 한계 |
| --- | --- |
| V3→V4/V5 | 별도 테스트 스키마에 기존 PROCESSING을 만들고 최신 migration 적용 후 상태/횟수 보존·null 기한·manual=false·CHECK 거절 확인 |
| 후보 스캔 | 실제 PostgreSQL 후보 SQL과 scanner.scan 실행, 유예 PENDING/legacy 제외, 실제 Redis와 warmup 실패/Alert 저장 |
| 선점 경쟁 | 별도 DB 트랜잭션으로 행 잠금 유지, SKIP LOCKED 응답 및 동시 두 요청의 단일 승자 확인 |
| 만료와 늦은 완료 | 실제 저장된 기한을 테스트 fixture로 만료시킨 뒤 새 시도와 이전 시도 거절 확인; 실제 장시간 지연을 기다린 것은 아님 |
| Redis 후 DB 실패 | 실제 Redis 반영 후 DB 저장 경계에 SQLState 55P03 예외를 주입하고 재시도; 중복 ZSET/Alert 방어 확인 |
| 결과 불명 | FDS_OUTCOME_UNKNOWN을 주입해 PROCESSING 보존/만료 회수 확인; 실제 commit 응답 유실 재현 아님 |
| 수동 기회·감사 | 실 DB에서 기회 소진·최종 감사, 시작 감사 충돌/종료 감사 누락으로 상태/Alert rollback, 만료 마감 확인 |
| 조회 | 실 DB 최신 감사 동률 정렬·완료 우선·UNKNOWN, 조회 중 다른 트랜잭션 commit에도 상태/count 스냅샷 유지 |
| 타이머 | 실제 Spring 타이머의 반복 호출 확인. 이 테스트의 DB/처리 서비스는 대역이고 실 DB scanner 경로는 별도 테스트 |
| 기존 회귀 | 전체 build의 계좌·Settlement·Kafka Retry/DLT·Redis/FDS 테스트 결과를 PROGRESS에 별도 기록 |

FdsRecoveryIntegrationTest는 기존 9단계 8개 테스트를 상속해 함께 실행한다. 총 테스트 수를 모두 새 시나리오 수로 설명하지 않는다. 대단계 검증 중 Redis 오류 응답의 `ERR ` 접두사를 발견해 분류기를 수정했다.

## 실제 프로세스 인수 완료 — 2026-09-28

이전에 남겼던 세 항목을 [재현 스크립트](../scripts/verify_stage10_smoke.py)로 검증했다. 결과는 `STAGE10_SMOKE_SUCCESS (4 acceptance groups)`다. 기존 JUnit 563개와 별도의 네 묶음이며 567개 JUnit 테스트로 합산하지 않는다.

| 묶음 | 실제 확인 결과 |
| --- | --- |
| 잘못된 비밀값 | Windows 가상 콘솔의 실제 System.console/readPassword, 입력 비노출, SecurityException·비정상 종료, 수동 감사 0건 |
| 정상 실행·재실행 | 올바른 입력 후 정상 종료, 4번째 수동 시도/이력 부족/Alert 1건; 새 JVM에서 executed=false, 횟수·Alert 불변 |
| 프로세스 종료·재시작 | 수동 선점 COMMIT 응답을 보류하고 실제 JVM 종료; 새 JVM의 실제 타이머가 PROCESSING을 FAILED/LEASE_EXPIRED로 마감하며 재실행하지 않음. 별도 PENDING은 1회 복구 |
| 실제 응답 유실 | PostgreSQL의 COMMIT CommandComplete를 중계기가 받은 뒤 JDBC에 전달하지 않고 TCP 연결 종료. CLI 비정상 종료에도 PROCESSING/4회/manual=true 보존, 새 JVM이 상태·감사를 만료 마감. 수동 감사 중복·해당 Alert·잔액 변경 없음 |

환경: Windows, JDK 21, Python 3.11/pywinpty 2.0.13, PostgreSQL 16.4-alpine·Redis 7.4.2-alpine. 현재 소스의 `bootJar --offline`를 확인했다(9초, UP-TO-DATE). 실행 예시:

```powershell
python scripts/verify_stage10_smoke.py --docker '<Docker CLI의 전체 경로>'
```

2026-12-16 변경: FDS의 [DB 대조 확인](FDS_AGGREGATION.md#짧은-이력의-db-대조-확인) 이후 거래 1(계좌의 유일한 완료 거래)의 기대값을 `FAILED|4|true|FDS_INSUFFICIENT_HISTORY`에서 `COMPLETED|4|true|`로 바꿨다. 위 표는 2026-09-28 당시 결과이며, 바뀐 스크립트는 아직 다시 실행하지 않았다.

이 스크립트는 기존 이미지를 사용하는 임시 컨테이너와 loopback 임의 포트만 사용한다. 비밀값은 매번 메모리에서 생성하며 출력/저장하지 않는다. 테스트 대상 ID도 임시 DB에만 생성한다. 소유 label과 정확한 ID를 확인해 이번 컨테이너/임시 volume만 정리했다. 로컬 Compose 데이터와 기존 Kafka는 보존했다.

**10단계 구현·자동화 검증·위 인수·면접 복습을 완료했다. 다음은 11단계 Slack 알림 정책 설계다.** 운영 배포 승인이나 모든 장애 조합에 대한 보장은 아니다. 특히 TCP 시험은 수동 선점 commit 경계 한 곳의 응답 유실이며 Alert 최종 commit·DB 서버 crash·네트워크 분할 전체를 망라하지 않는다. CLI는 가상 콘솔로 실제 JVM을 구동한 결과이며 모든 터미널 제품의 호환성 시험은 아니다. 빠른 재현을 위해 격리 실행에서만 lease=5초/scan=500ms/pending-grace=1초를 사용했고 기본 설정은 변경하지 않았다.

## 실행하지 않은 운영 변경

- 실제 로컬 DB에 V4/V5 적용, 기존 데이터 이관/삭제
- 기본 Consumer/FDS/자동·수동 복구 활성화
- 기존 Kafka 메시지 소비 또는 Topic 재생성
- 커밋·푸시·배포

구현 복습과 면접 답변은 [STAGE_10_REVIEW](STAGE_10_REVIEW.md), 수동 실행 정책은 [FDS_MANUAL_RECOVERY](FDS_MANUAL_RECOVERY.md)를 참고한다.
