# 14단계 접근 제한 데모 운영·보관 기준

> **2026-12-18 AWS 계정 정지:** 사용자 보고로 AWS 계정이 정지돼 이 문서의 EC2·SSM·S3 절차를 지금은 실행할 수 없다. 아래 내용은 정지 전 기록이다. 정지 사유와 인스턴스·볼륨·S3 객체가 남아 있는지는 확인하지 않았다. 지금 확인할 수 있는 데모는 [로컬 실행](LOCAL_DEMO_TEST_GUIDE.md)뿐이다.

기준일: 2026-10-21. 개인 학습용 단일 EC2/SSM 데모의 **수동 운영 기준을 문서화**한다. 아래 명령·보관 원칙 작성은 AWS 설정 변경이나 실행 결과가 아니다. 실제 인수 결과는 [진행 기록](PROGRESS.md), [교체 기록](DEPLOYMENT_REPLACEMENT.md), [격리 인수](DEPLOYMENT_ACCEPTANCE.md)를 우선한다.

## 1. 현재 실행 기준과 적용 범위

| 항목 | 마지막 확인 결과 |
| --- | --- |
| 운영 프로젝트/파일 | `fds-demo` / `/opt/fds-promote-kgeh6psb/compose.promotion.json` |
| 원본 교체 | 검증한 Boot 4 앱과 인프라 4개 적용, 기존 6개 volume·자격 증명 유지 |
| 처리 기능 | Consumer·FDS 집계·자동 복구 true, 수동 FDS·알림·dispatch·수동 알림 false |
| 원본 데이터 | 계좌 2개, 거래 8건, Alert 1건, 잔액 983000/17000 |
| 최근 거래 | id 8 이체 COMPLETED, FDS는 `FDS_INSUFFICIENT_HISTORY`·시도 1회·다음 재시도 없음 |
| 처리 관측 | Consumer RUNNING, Kafka committed/end 11/11·LAG 0, DLT 0, FDS PENDING 0 |
| 알림 관측 | 알림 비활성, 기존 PENDING 1건. Slack 전송을 새로 실행하지 않음 |
| 서버 상태 | 마지막 사용자 출력에서 실행 중. 이번 문서 작업으로 중지하지 않음 |

위 수치는 관측 시점의 선택 결과이며 계속 유지되는 감시·가용성 보장이 아니다. 2026-10-20 격리 사본의 거래 14건·잔액 977000/23000·Alert 3건을 원본 수치로 섞지 않는다.

현재 JSON은 렌더링된 환경변수와 경로를 고정한 설정이다. 과거 `/opt/realtime-transfer-fds/deploy/deployment.env`만 수정해도 현재 운영값은 바뀌지 않는다. 과거 base Compose나 격리 acceptance override로 원본을 재생성하지 않는다.

## 2. 접근·비밀값 경계

- EC2의 Nginx는 `127.0.0.1:8080`만 바인딩한다. 저장소와 앱 포트를 인터넷에 열지 않는다. 도메인·공개 HTTPS 서비스 완료를 주장하지 않는다.
- 사용자 PC `127.0.0.1:18080` → SSM → EC2 loopback 8080의 익명 health는 앞서 확인했다. PC에서 인증 API까지 전부 검증한 결과로 확대하지 않는다.
- health 익명 확인과 readiness/info의 READER·OPERATOR 인증을 구분한다. URL/query에 토큰을 넣거나 브라우저 인증 오류를 서버 장애로 해석하지 않는다.
- 실제 토큰·DB 비밀번호·Slack Webhook·presigned URL은 채팅/Git/공개 산출물에 넣지 않는다. 필요한 토큰은 root 전용 파일에서 읽고 curl 표준입력 헤더로 전달한다. `set -x`와 전체 `docker inspect`/환경변수 출력을 피한다.
- `/opt/realtime-transfer-fds/deploy/secrets`와 `deploy/credentials`의 기존 소유권·권한을 보존한다. 문제 없이 읽힌다는 이유로 디렉터리/파일 권한을 넓히거나 일괄 재귀 chown하지 않는다.
- private 설정 백업에는 비밀번호·역할 토큰이 포함된다. 공개 배포 묶음과 분리한다. root/Docker 관리자는 호스트와 컨테이너의 신뢰 경계 안에 있으며 이들로부터 비밀 격리를 보장하지 않는다.

## 3. 보관 원칙: 현재는 보존, 삭제는 별도 판단

숫자로 정한 보관 일수·백업 주기·S3 만료 규칙은 아직 선택하지 않았다. 이를 임의의 확정 정책처럼 기록하지 않는다. 현재 최소 기준은 **아래 복구 자료를 보존하고, 대체 복구 근거와 포트폴리오 인계를 확인한 뒤 사용자가 정확한 삭제 대상을 별도로 검토하는 것**이다.

| 보존 대상 | 현재 경계와 주의사항 |
| --- | --- |
| 원본 6개 volume | PostgreSQL·Redis·Kafka main/extra-data/shared-config/secrets. 현재 실행 데이터를 보존 |
| 현재 운영 JSON·비활성 설정 사본 | `/opt/fds-promote-kgeh6psb`의 private 설정과 원본 자격 증명 경로. 예전 env만으로 대체하지 않음 |
| 교체 직전 snapshot | `/var/backups/fds-preupgrade-uDX706BL`: 6개 volume·private 설정/연결 기록 등 11개 파일 checksum OK, 표시 사용량 77M |
| 이전 복구 자료 | `/var/backups/fds-volumes-PHl2UdiL`, `/var/backups/fds-rollback-IkCTX2h5`의 데이터·private 설정·구버전 이미지와 checksum |
| 비공개 S3 백업 | 이전 PostgreSQL dump와 4개 데이터 archive 묶음의 업로드·암호화·재다운로드 checksum 확인. 현재 8거래 또는 모든 비밀 설정/이미지의 외부 백업은 아님 |
| 격리 사본 3개 | `fds-acceptance-qcnwbng3`, `fds-acceptance-kk6pl8oa`, `fds-acceptance-hcjepyoh`. 마지막 확인은 중지 상태이며 아직 삭제하지 않음 |
| 로컬 출처·검증 증거 | D 드라이브의 소스 receipt·이미지/보고서 hash·검사/테스트 기록과 전달 묶음. 서로 다른 후보 기록을 덮어쓰지 않음 |

자동 S3 lifecycle/만료·volume/image prune·백업 삭제 작업을 이번에 설정하거나 실행하지 않았다. 디스크 부족 시 먼저 사용량과 정확한 소유 자원을 읽기 전용으로 확인한다. `down -v`, `docker system prune`, 백업/격리 디렉터리의 광범위 삭제로 공간을 확보하지 않는다.

보관 종료 검토 시에는 삭제할 파일/객체/volume 이름, 그 자료가 유일한 복구 근거인지, 대체 복원 확인 결과, 비밀값 포함 여부를 먼저 기록한다. 현재 문서는 정리 실행 승인이 아니다.

## 4. 백업·복구에서 보장하는 경계

**현재 원본은 8거래지만 검증된 교체 전/외부 백업 경계는 7거래다.** 최신 거래까지 외부에 백업됐다고 설명하지 않는다. 교체 전 snapshot으로 되돌리면 교체 후의 거래와 Kafka 처리 위치를 함께 잃을 수 있으므로 태그만 구버전으로 바꾸는 것을 무손실 rollback으로 취급하지 않는다.

같은 EC2의 snapshot은 설정 실수·교체 실패 대응 자료지만 호스트/디스크 상실에 대한 독립 복구 보장이 아니다. S3 데이터 archive 무결성 확인은 비밀 설정·이미지를 포함한 새 호스트 전체 복구 인수와 다르다. checksum도 저장된 기준 바이트와의 일치를 확인하며 독립 서명 검증을 대신하지 않는다.

새 데이터를 계속 만들거나 다음 교체를 할 때 적용할 수동 절차는 다음과 같다. **이번 문서 작업에서는 실행하지 않았다.**

1. POST와 비동기 쓰기를 멈추고 처리 상태를 기록한 뒤 앱·저장소를 정상 중지한다.
2. 같은 중단 시점의 실제 연결 6개 volume·설정·이미지 식별을 새 private 디렉터리에 보존한다. 기존 백업을 덮어쓰지 않는다.
3. tar 최상위 디렉터리의 숫자 UID/GID·권한까지 보존하고 manifest/checksum을 검증한다. 복원 후 Kafka UID 접근을 별도 확인한다.
4. 외부 보관이 필요하면 비공개 접근·암호화·재다운로드 무결성을 확인한다. private 설정/토큰은 공개 artifact 업로드 절차로 보내지 않는다.
5. 원본 volume과 분리한 사본에서 선택 DB 기준값·Kafka 위치/metadata·실제 HTTP를 확인하고 복원 경계를 기록한다.

확정한 숫자 RPO/RTO·무중단 복구·PITR·다중 호스트 HA는 없다. 과거 사본의 구버전 복원 성공은 현재 8거래 쓰기를 보존하는 downgrade 성공이 아니다. Kafka finalized metadata `3.9-IV0`/kraft `0`은 유지했고 승격/재format하지 않았다.

## 5. 재개·확인의 최소 순서

아래는 **필요할 때 사용자가 수행할 안내**다. 문서 작성으로 서버를 다시 시작하거나 전체 인수를 반복하지 않는다. 먼저 SSM 접속, 현재 JSON의 경로/소유권, 고정 이미지 5개, 기존 6개 volume 연결, 다른 3개 프로젝트 중지를 확인한다. 예상과 다르면 변경하지 않고 중단한다.

현재 프로젝트의 상태 조회:

```bash
sudo env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin COMPOSE_DISABLE_ENV_FILE=1 \
  docker compose --project-directory /opt/fds-promote-kgeh6psb \
  -p fds-demo -f /opt/fds-promote-kgeh6psb/compose.promotion.json ps -a
```

실제로 중지돼 있고 위 사전 확인을 통과한 경우에만 기동한다. 자동 pull/build·강제 재생성·새 volume 초기화를 추가하지 않는다.

```bash
sudo env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin COMPOSE_DISABLE_ENV_FILE=1 \
  docker compose --project-directory /opt/fds-promote-kgeh6psb \
  -p fds-demo -f /opt/fds-promote-kgeh6psb/compose.promotion.json \
  up -d --pull never --no-build --wait --wait-timeout 240
```

앱에는 Docker healthcheck가 없으므로 `running NONE` 자체를 오류로 판정하지 않는다. Compose의 진행 표시만으로 준비 완료라고 하지 말고 실제 인증 readiness HTTP 200/UP, info의 Consumer RUNNING·FDS 설정/복구 상태, DB와 Kafka 진전을 확인한다. 첫 스캔 전 `NEVER_RUN`은 스캔 완료 관측과 다르다.

## 6. 짧은 관측과 장애 대응

| 관측 | 해석·대응 |
| --- | --- |
| readiness | 200/UP과 503·연결 실패·401을 구분. UP이 모든 이체/FDS/Slack 완료 보장은 아님 |
| operations/info | Consumer RUNNING과 실제 Kafka lag를 함께 확인. 복구 스캔 시각을 보고 오래된 결과를 새 성공으로 설명하지 않음 |
| backlog | FDS·알림 PENDING만, 상한 1000·10초 캐시/UNKNOWN 확인. FAILED·PROCESSING·Kafka 미소비량 전체가 아님 |
| FDS 초기 이력 부족 | 이체 COMPLETED와 구분. 현재 시도 1회·재시도 없음이므로 무한 자동 복구를 기대하거나 같은 POST를 다시 보내지 않음 |
| 알림 PENDING 1건 | 기능 비활성으로 남은 의도된 대기. 전송 성공도 장애도 자동 확정하지 않고 임의 Slack 실발송 금지 |
| 저장 공간·로그 | `df -h /`, `docker system df` 등 읽기 전용 조회. 장애 로그는 해당 서비스·시간·tail 범위로 제한하고 공유 전 민감정보 확인 |

결과 불명/lag 정체/데이터 불일치를 발견하면 새 POST를 중단하고 requestId GET·읽기 전용 DB·감사 기록·Kafka committed/end를 대조한다. 202·조회 404·전송 timeout을 실패 확정으로 해석하지 않는다. 새 requestId 재발행, offset 강제 reset, KRaft format/metadata 승격, 데이터 삭제, 구버전 태그 재실행을 자동 처방하지 않는다. 추가 변경·복구는 원인과 손실 경계를 확인한 뒤 별도로 결정한다.

## 7. 실습 종료와 비용 확인

실습을 마칠 때 현재 구성으로 컨테이너를 정상 중지하고 `ps -a`에서 5개 모두 Exited인지 확인한다. 아래 명령은 **아직 실행한 결과가 아니다**.

```bash
sudo env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin COMPOSE_DISABLE_ENV_FILE=1 \
  docker compose --project-directory /opt/fds-promote-kgeh6psb \
  -p fds-demo -f /opt/fds-promote-kgeh6psb/compose.promotion.json stop --timeout 60
```

그다음 사용자가 AWS 콘솔에서 대상 EC2의 **Stop**을 별도로 수행하고 `stopped`를 확인한다. 브라우저/SSM 터널 종료나 Docker stop은 EC2 Stop이 아니다. Terminate·volume 삭제와도 구분한다.

중지 인스턴스의 컴퓨팅 사용료는 멈추지만 EBS 저장 비용은 남을 수 있으므로 전체 비용이 0이라고 하지 않는다. 현재 요금·크레딧 잔액·무료 플랜 만료는 AWS 비용 화면에서 사용자가 확인한다. 이 문서에서 새로 재조회하거나 예측하지 않았다. [AWS 공식 중지/시작 설명](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/how-ec2-instance-stop-start-works.html), [인스턴스 상태와 과금](https://docs.aws.amazon.com/AWSEC2/latest/UserGuide/ec2-instance-lifecycle.html)을 기준으로 구분한다.

예산/비용 알림·자동 EC2 중지·S3 lifecycle은 **미설정 또는 이번 작업에서 설정 확인하지 않은 후속 선택**이다. 금액·주기·보관 일수나 새로운 유료 자원을 사용자 대신 확정하지 않는다.

## 8. 유지보수·고지와 후속 개선

[후보 유지보수 기준](CANDIDATE_MAINTENANCE.md)에 따라 새 변경/재개 전에 버전·공식 공지·기존 예외와 검사 날짜를 검토한다. 2026-10-20의 동일 검사 DB에서 이미지 5개 Critical/High 0/0은 그때의 판정이며 미래 무취약점 보장이 아니다. 자체 zlib 및 수정 JAR의 upstream 보완/고지·lock/checksum을 추적하고 공식 수정본 복귀를 검토한다. ignore/VEX·gate 완화로 통과시키지 않는다.

현재는 개인 비공개 학습 데모다. 선택 고지 파일 보존 확인을 모든 OS/JRE/JAR의 법적 적합성 판정으로 확대하지 않는다. Redis 라이선스 선택, 후보 이미지 공개 재배포·상용 서비스 승인은 하지 않았다. 범위가 달라지면 원문 조건과 필요한 검토를 먼저 확인한다.

후속 개선으로 독립 새 호스트 복구, 최신 데이터 외부 백업·복구 주기/RPO/RTO, 예산 알림·보관 일수, 상시 관측, 공개 TLS/사용자별 인증, HA를 별도 결정할 수 있다. 현재 합의한 접근 제한 데모를 마무리하기 위해 이들을 새 운영 인프라로 임의 구현하지 않는다.

## 9. 문서 기준과 실제 수행의 구분

| 구분 | 상태 |
| --- | --- |
| 원본 교체·선택 기준값·정상/중복 최소 인수 | 사용자 EC2 출력으로 확인 완료 |
| 같은 최종 후보의 격리 FDS·DLT·정상 재기동 | 앞선 인수 근거 보존, 원본에서 추가 반복하지 않음 |
| 수동 보관/재개/중지·장애 대응 기준 | 이번 문서로 정리. 새 명령 실행이나 AWS 설정 변경 아님 |
| 최신 8거래의 외부 백업·새 호스트 전체 복구 | 미실행/미인수 |
| 백업/사본 삭제·숫자 보관 기간·알림/lifecycle | 미실행/미결정. 별도 사용자 검토 필요 |
| 현재 컨테이너/EC2 중지 | 마지막 관측은 실행 중. 별도 사용자 결과가 있어야 갱신 |

이 문서만 변경한 검증은 문서 링크/일관성 및 `git diff --check` 범위다. 앱 테스트·전체 build·이미지 scan·추가 EC2 실험을 다시 수행한 것으로 기록하지 않는다.
