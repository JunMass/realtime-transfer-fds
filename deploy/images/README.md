# 14단계 인프라 보안 후보 이미지

## 최신 Kafka 4.2.2 보완 후보 — 2026-10-05

[별도 Dockerfile](kafka4.Dockerfile), [정렬된 의존성/lock/checksum·명령·한계](kafka4.README.md)를 추가했다. strict 후보 build·짧은 오프라인 확인과 Grype high gate exit 0/Critical 0·High 0을 확인했다. Medium 이하 경고는 남고 실제 EC2는 변경하지 않았다. 기존 3.9.2 후보/증거는 보존한다. 후보 유지보수/라이선스 인수·서비스/데이터 호환성·최종 이미지/커밋 연결·교체/rollback은 후속이다. [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 이전 Kafka Java 부분 보완 — 2026-10-05

[Kafka 후보](kafka.Dockerfile), [resolver/lock/checksum과 빌드·한계](kafka.README.md)를 보완했다. strict 후보 build와 짧은 오프라인 라이브러리/CLI 확인은 통과했다. Critical/High 1/20 → 0/2이며 Jetty 때문에 gate 실패다. 다음은 지원 계열 전환/backport 방식 결정이며 EC2 적용·서비스 호환성 인수는 아직 하지 않았다. [최신 검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 이전 Kafka OS·JRE 부분 보완 — 2026-10-05

[kafka.Dockerfile](kafka.Dockerfile), [범위·빌드·남은 작업](kafka.README.md)을 추가했다. 공식 Kafka 3.9.2 배포본을 유지하고 runtime을 Temurin 21 Noble로 바꿨다. 기존 JRE에 묶인 CDS archive/옵션만 제거했다. 후보 build와 오프라인 JRE/Kafka 버전·스크립트 구문 확인을 통과했다. Java JAR와 EC2는 변경하지 않았으며 최신 취약점 결과는 [검사 기록](../../docs/STAGE_14_IMAGE_SCAN.md)을 따른다.

## 최신 추가 결과 — zlib backport, 2026-10-05

[zlib.Dockerfile](zlib.Dockerfile)과 [출처·패키징·검증 설명](zlib/README.md)을 추가했다. Nginx·Redis·PostgreSQL 후보 3개 build/짧은 라이브러리 검증이 통과했으며 Grype exit 0/Critical 0·High 0이었다. 자체 패키지 식별의 사각지대가 있으므로 scanner 통과만으로 보안 인수를 완료하지 않는다. Kafka와 서비스 호환성·원격 적용은 남아 있다. 아래는 이전 pcre2/OpenSSL 후보의 당시 결과다.

```powershell
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=nginx@sha256:1dcab0ce2a09f2f162804e5d06198736fd064d757e024d64f11d6bd57ee753f0 --build-arg EXTRA_PACKAGES=pcre2=10.49-r0 --tag realtime-transfer-fds/nginx:candidate-20261005-zlib deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=redis@sha256:ca0acbb137c1dc3339c8b147a58fd6f42775d4599327b50e7b116c23de501af2 --build-arg "EXTRA_PACKAGES=libcrypto3=3.3.7-r2 libssl3=3.3.7-r2" --tag realtime-transfer-fds/redis:candidate-20261005-zlib deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/zlib.Dockerfile --build-arg SERVICE_BASE=postgres@sha256:1a66d744c1b459e13b05a8fca341da84cb63383e99ce262210efee5a319d4551 --tag realtime-transfer-fds/postgres:candidate-20261005-zlib deploy/images
```

context는 `deploy/images`만 사용하고 COPY 대상도 `zlib/`만이다. 실제 비밀값이 있는 상위 deploy 전체를 build context로 넘기지 않는다.

2026-10-05: 기존 서비스 계열의 공식 이미지를 기반으로 **수정 패키지만 버전 고정 설치**하는 후보다. 실제 EC2의 `compose.deploy.yml`에는 아직 연결하지 않았다. 현재 두 후보 모두 zlib High 1건이 남아 high gate 실패이며 서비스 기동/데이터 호환성 인수는 미실행이다.

| 파일 | 공식 기반 / 보완 | 이번 결과 |
| --- | --- | --- |
| [nginx.Dockerfile](nginx.Dockerfile) | Nginx 1.30.5 Alpine slim amd64 digest / pcre2 10.49-r0 | pcre2 High 제거, Critical 0 / High 1 |
| [redis.Dockerfile](redis.Dockerfile) | Redis 7.4.11 Alpine amd64 digest / libcrypto3·libssl3 3.3.7-r2 | OpenSSL High 6매칭 제거, Critical 0 / High 1 |

기반은 Linux amd64 manifest digest를 고정하고 `apk`의 공식 저장소 서명 검증을 유지한다. 패키지 revision이 없으면 빌드를 실패시킨다. edge 저장소·서명 우회·scanner ignore를 사용하지 않는다. 정확한 패키지 버전 지정은 재현에 도움이 되지만 의존 패키지·빌드 도구까지 byte-for-byte 동일한 이미지를 보장하지 않으므로 최종 이미지 config/digest와 archive checksum을 별도로 기록한다.

프로젝트 루트에서 빌드한 명령은 다음과 같다. `deploy/images`만 build context로 사용하므로 실제 env/secrets/credentials가 있는 상위 `deploy` 디렉터리를 context로 넘기지 않는다. Dockerfile에는 COPY/ADD가 없다.

```powershell
docker build --platform linux/amd64 --pull=false --file deploy/images/nginx.Dockerfile --tag realtime-transfer-fds/nginx:candidate-20261005-pcre2 deploy/images
docker build --platform linux/amd64 --pull=false --file deploy/images/redis.Dockerfile --tag realtime-transfer-fds/redis:candidate-20261005-openssl deploy/images
```

태그는 후보 확인용이며 EC2 배포용 최종 승인 참조가 아니다. 새 빌드의 출력은 새 검사 증거로 남긴다. 이번 검사 archive·원본 JSON은 Git 제외 `build/stage14-evidence/20261005-os-patches/`에 있다. [검사 결과·식별값](../../docs/STAGE_14_IMAGE_SCAN.md), [현재 진행과 남은 작업](../../docs/STAGE_14_STATUS.md)을 따른다.

빌드 중 첫 Nginx 시도에서는 패키지 설치가 성공한 뒤 `apk info -v` 출력 문자열 비교가 실패했다. 해당 출력 형식 의존 비교를 제거하고 정확한 `apk add package=revision` 제약으로 설치한 뒤, 최종 archive의 Grype 매칭으로 보완 효과를 확인했다. 이후 두 Docker build는 exit 0이었다.

남은 zlib에는 [공식 CVE 수정 커밋](https://github.com/madler/zlib/commit/df84af25dc1942490e1d1c899a07619152a46148)이 존재한다. 검사 당시 Alpine 3.21/3.23/3.24의 공식 패키지 정의는 여전히 1.3.2-r0이며 해당 backport를 제공한다고 확인하지 못했다. 따라서 “업스트림 수정 없음”과 “배포판/스캐너 수정 버전 없음”을 구분한다. 임의 파일 교체·버전 이름 변경으로 스캔을 통과시키지 않고 패치 출처·패키징·검증 근거를 갖춰 후속 보완한다.

Kafka는 공식 3.9.2 source에도 구버전 Netty/Jackson/Jetty 등이 남아 있어 앱의 dependency override가 broker JAR까지 바꾸지 않는다. Kafka의 정렬된 의존성·지원 JRE/OS와 배포본 구성은 다음 보완 범위다. 이번에 Kafka JAR나 KRaft metadata를 변경하지 않았다. 서비스 통합·전체 회귀 검증은 14단계 마무리에 모아서 수행한다.
