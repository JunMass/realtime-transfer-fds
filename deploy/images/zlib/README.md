# zlib 로컬 backport 후보

2026-10-05: 공식 1.3.2 tarball에 다음 gzip 수정 6개를 순서대로 적용한다. 원본/patch/짧은 검증 파일은 [APKBUILD](APKBUILD)의 SHA-512로 검증한다. 배포판 공식 패키지가 아니므로 이름은 `fds-zlib`이며 upstream 버전을 거짓으로 높이지 않는다.

| Patch | 공식 출처 / 목적 |
| --- | --- |
| 0001 | [e3dc0a8](https://github.com/madler/zlib/commit/e3dc0a85b7032e98380dec011bc8f2c2ee0d8fca): NULL 입력 포인터 계산 방지 |
| 0002 | [bbc2ccf](https://github.com/madler/zlib/commit/bbc2ccf3d0de267576b524b875c769a724a513b0): gzvprintf 반환 보완 |
| 0003 | [df84af2](https://github.com/madler/zlib/commit/df84af25dc1942490e1d1c899a07619152a46148): CVE-2026-85091의 외부 입력 포인터 잔존 수정 |
| 0004 | [7235b0a](https://github.com/madler/zlib/commit/7235b0a581227c56a79a43ff828f8ef6794194c8): gzprintf 반환 보완 |
| 0005 | [813dac5](https://github.com/madler/zlib/commit/813dac5dcb5902ed241e9b0d38abd2d847a335a9): BLOCKED errno 매크로 |
| 0006 | [d81c2d7](https://github.com/madler/zlib/commit/d81c2d7eb705c62294ba03299255672078e89115): stalled formatted write의 all-or-nothing 처리 |

`0007-fds-errno-header.patch`는 **자체 Linux/musl 보완**이다. upstream BLOCKED 매크로가 errno 헤더보다 먼저 정의되어 EAGAIN 상수가 없는 분기로 선택되는 문제를 빌드 회귀에서 관측했다. errno.h를 먼저 포함한다. 공식 커밋인 것처럼 설명하지 않는다.

[nonblocking-regression.c](nonblocking-regression.c)는 가득 찬 nonblocking pipe에 1MiB의 결정적 비압축성 입력을 기록하고 내부 입력 포인터 상태를 검사한다. 원본 1.3.2는 stale pointer로 exit 42, 수정본은 NONBLOCKING_REGRESSION_OK/exit 0이어야 패키징한다. 단순 64KiB 입력은 deflate 내부에 모두 수용돼 재현 조건을 충족하지 못했으며, 이는 수정 전 취약점이 없다는 증거가 아니다. 이 검증은 전체 exploit/ASan/fuzz 검증이나 서비스 호환성 시험을 대신하지 않는다.

Nginx·Redis·PostgreSQL 각각의 동일 기반 Alpine에서 빌드했다. 원본 실패와 수정본 성공, upstream `make check`의 static/shared/64-bit 검증, 서명된 APK 설치와 libz 소유권 확인을 통과했다. builder 전용 임시 서명 개인키는 최종 이미지로 복사하지 않는다(로컬 builder cache에는 남을 수 있음). 공개키만 신뢰 등록하며 서명 검증 우회는 없다. 패키지는 zlib/so:libz.so.1을 제공하고 vendor zlib를 대체한다.

Grype의 자체 패키지 이름/CPE 인식 공백이 있을 수 있다. High 매칭 0만으로 zlib 수정 성공·공식 보안 지원·전체 안전성을 주장하지 않는다. patch 출처와 위 회귀 결과를 별도 근거로 유지하며 신규 advisory에 대해 수동 매핑/공식 패키지로 복귀할 유지보수 책임이 생긴다. 배포 전 이 정책과 서비스 호환성 인수가 필요하다. [검사 원본 식별값과 한계](../../../docs/STAGE_14_IMAGE_SCAN.md)를 참고한다.
