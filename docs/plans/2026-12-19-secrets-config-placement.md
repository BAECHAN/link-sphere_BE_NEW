# 운영 비밀값과 설정을 성격에 맞는 자리로 옮기기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #334 · 2026-12-23 기록 — Phase 4(값이 든 옛 버전 삭제)를 2주를 기다리지 않고 실행했다(사용자 결정, 대화 12-23). 문서만 고쳤다. 계획의 단계가 모두 끝났다
>
> #333 · 2026-12-23 기록 — Phase 3 마무리(늦은 시각의 알림 확인 두 번, GitHub Secret과 Google 키 삭제). 문서만 고쳤다. Phase 4(옛 버전 삭제)는 2027-01-04 이후
>
> #311 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — Phase 3 BE PR 4(배포 워크플로와 JAR에서 키 제거). 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". GitHub Secret과 Google 키 삭제는 이 PR 배포 뒤에 확인받고 한다(2026-12-23에 지웠다, 아래 "Phase 3 마무리")
>
> infra #64 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — Phase 3 infra PR 3(식별자 3개 선언). 2026-12-21 운영 적용, 버전 282가 키 없이 인증하는 첫 버전
>
> #304 · 2026-12-21 대조 · 이탈 0 · 미구현 0 — Phase 3 BE PR 3(키 없는 인증 코드. 식별자를 아직 넣지 않아 꺼져 있다. 함께 넣은 발송 실패 이유 로그만 병합하면 바로 남는다). 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". Google 콘솔 등록, infra PR 3, BE PR 4, 키 삭제는 시작 전
>
> infra #62 · 2026-12-20 대조 · 이탈 1 · 미구현 0 — Phase 2 infra PR 2(설정 5개를 코드의 환경변수로). 대조한 변경 자체는 이탈 0이고, 이탈 1은 병합 뒤 절차(아래 "Phase 2, 이탈")다. 2026-12-21 운영 적용, 버전 273이 비밀 환경변수 없이 도는 첫 버전
>
> #291 · 2026-12-20 대조 · 이탈 0 · 미구현 0 — Phase 1 BE PR 2(보관함에서 읽기). 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". 나머지 BE PR 2개(Phase 3)는 시작 전
>
> #285 · 2026-12-20 대조 · 이탈 0 · 미구현 0 — Phase 1 BE PR 1(앱 파일 줄이기). 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"
>
> infra #59 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — Phase 1 infra PR 1(읽기 권한, 복사·삭제 스크립트). 2026-12-20 운영 적용

- BE PR 1, 계획에 없던 변경(보강): 계획 사본을 BE PR 2가 아니라 이 PR에 먼저 넣음 — 계획 파일은 구현 코드와 같은 PR에 커밋하고 결과 블록도 그 PR에서 붙이기 때문
- BE PR 1, 계획에 없던 변경(보강): 문서 동기화 — `docs/DEPLOY.md`의 Shadow 설정 표·`verifyShadowJar` 확인 목록·2026-11-16 메모·배포 단계 표·"마지막 검토" 줄, `.claude/CLAUDE.md`의 `verifyShadowJar` 설명
- BE PR 1: 한도까지 남은 여유를 한도와 같은 단위(1MB = 1,048,576바이트)로 적어 19.6MB에서 30.1MB가 됐다. 계획의 20.5MB·12.4MB는 1MB = 1,000,000바이트 기준이고 바이트 값은 같다
- infra PR 1, 계획에 없던 변경(승인됨, 대화 12-20): 삭제 스크립트는 별칭이 가리키는 버전이나 `$LATEST`에 비밀 환경변수가 남아 있으면 `--delete`를 붙여도 아무것도 지우지 않음 — 계획 행의 "건너뛴다"보다 좁다. 옮기기 전에 실행하면 되돌릴 버전이 모두 지워지기 때문
- infra PR 1, 계획에 없던 변경(보강): 두 스크립트의 단위 테스트를 `pnpm test`에 연결, 가드 테스트가 `kms:`·`secretsmanager:` 액션도 막음, infra README "비밀값" 절
- BE PR 2, 계획에 없던 변경(필수): 보관함을 읽는 클라이언트에 시도 3번·시도당 3초·전체 10초 한도를 적고 테스트로 고정함 — 이 PR이 시작 단계에 새로 넣는 외부 호출이 멈출 때의 한도이고, SDK 기본 재시도 방식이 버전마다 달라서
- BE PR 2, 계획에 없던 변경(보강): 조회가 실패하면 다른 값으로 대신하지 않고 그대로 실패하는 테스트, 검사 하네스가 실제 AWS 주소로 나가지 못하게 `127.0.0.1`로 돌림
- BE PR 2, 계획에 없던 변경(보강): `docs/DEPLOY.md` 4-1 "알아채는 길"(배포 중 실패는 워크플로 실패로, 도는 버전이 멈추면 FE 업타임 검사로 안다)과 `docs/DATA-PROTECTION.md` §5-1 덧붙임(결정과 재검토 조건은 그대로)
- BE PR 2, 계획에 없던 변경(보강): 문서 동기화 — `docs/AI-ASYNC-PROCESSING.md` §5.7 키 행, `docs/CI-CHECK-GATE.md` §4.3, `docs/DEPLOY.md`의 Shadow JAR 크기 표·"수동 개입" 절·"로컬 개발 환경" 끝 문장, 고친 문서의 "마지막 검토" 줄
- BE PR 2, 계획에 없던 변경(승인됨, 대화 12-20 15:32): `docs/DEPLOY.md` 4-1과 `CHANGELOG.md`에 "AWS가 비밀에 권하는 자리는 Secrets Manager이고 비용 때문에 Parameter Store를 쓴다"는 배경과 비교 표를 적음 — 사용자 요청
- BE PR 2: 한도까지 남은 여유는 11,697,020바이트(약 11.2MB, 1MB = 1,048,576바이트)다. 계획의 계산값 약 12.4MB(1MB = 1,000,000바이트, 같은 단위로는 약 11.7MB)보다 약 0.7MB 적다 — 그 사이 main에 들어온 변경
- 계획에 빠진 약속("보관함 읽기의 재시도와 알람"): 재시도는 BE PR 2의 필수 변경으로, 복구 절차는 `docs/DEPLOY.md` 4-1로 다뤘다. 알람은 새로 만들지 않았다 — 기존 `Errors` 알람이 초기화 실패에도 울리는지 확인하지 못했다. 새 알람은 지금 더하지 않고 infra 저장소 이슈 61번에 남겼다(사용자 결정, 대화 12-20 16:13)
- BE PR 2 운영 적용(2026-12-20, 버전 270): 앱 실행 역할이 `kms:Decrypt` 없이 값 4개를 읽었다(`Loaded 4 parameters from Parameter Store`). 시작 시간은 18.0~21.1초로 이전 배포(17.4~21.3초)와 같은 범위였다
- infra PR 2, 계획에 없던 변경(보강): 가드 테스트가 시험 단계에서 운영 DB·저장소 주소(`supabase.co`)도 막음
- infra PR 2, 계획에 없던 변경(보강): 문서 동기화 — infra `.claude/CLAUDE.md` "금지" 두 항목(환경변수는 `lib/config.ts`에만 적고 비밀은 Parameter Store), README "비밀값" 첫 문단·"값을 바꿀 때"·"편입 범위" 표 두 줄, 드리프트 검사 워크플로의 주석과 PLAYBOOK 8장 한 줄
- Phase 2 운영 결과(2026-12-21): 환경변수 선언의 배포가 `$LATEST`의 비밀 환경변수 4개를 지웠다(이름 9개 → 5개). 드리프트는 0이고, 검사가 환경변수까지 읽어 비교한다. 버전 273의 환경변수는 설정 5개뿐이고 보관함에서 4개를 읽어 떴다(시작 18.1초·21.4초, 오류 로그 0건, `/api/post?size=1` 200). Phase 4의 2주는 이 날부터 세어 2027-01-04 이후다(infra 저장소 이슈 63번)
- Phase 2, 계획에 없던 절차(승인됨, 대화 12-21): 병합 전에 서울 시험 함수에 가짜 환경변수 하나를 넣어, 일부만 적었을 때 나머지가 지워지는 것을 시험 단계에서 먼저 확인함 — 환경변수가 코드에 들어가면 드리프트 검사 출력에 값이 실릴 수 있어, 예상이 틀렸을 때 운영 검사 로그에 비밀값이 찍히는 일을 피하려고
- Phase 2, 이탈(상황): BE 배포를 따로 실행하지 않음 — infra 병합과 같은 때 다른 PR(#293) 병합으로 시작된 BE 배포가 infra 변경 뒤에 코드를 올려 버전 273을 발행했다. 그래서 그 배포에는 #293의 변경도 함께 들어갔다(계획의 "한 배포에 위험한 변경은 하나만"과 다름)
- Phase 2 확인(2026-12-21, 계획 검증 6번): 사용자가 글 하나를 등록했고 AI 요약이 끝났다(로그 `[AI] 분석 완료`, 공개 API의 `aiStatus`가 `COMPLETED`, 요약 90자·태그 5개). 이미지 사본 주소도 `og-thumbnails/` 경로로 내려왔고 오류 로그는 0건이다. 그때 서비스 중이던 버전은 274(환경변수 이름 5개)다. 이 글이 쓴 비밀은 DB 비밀번호와 Gemini 키다. YouTube 키(YouTube 링크의 미리보기)와 Supabase 키(2026-12-16 전에 올린 댓글 이미지 지우기, 고아 이미지 정리)는 이 글로는 쓰이지 않아 이번 확인에 들어 있지 않다
- BE PR 3, 계획에 없던 변경(필수): 연결 대상이 있는데 서비스 계정 이메일이 비어도 빠진 이름을 적고 시작을 실패시킴 — 계획 표는 프로젝트 ID만 적었다. 서비스 계정을 빌려 쓰는 주소를 이메일로 만들어서, 비면 켜진 채 발송만 실패하기 때문
- BE PR 3, 계획에 없던 변경(승인됨, 대화 12-21 09:34): 발송 응답에 기기 토큰 무효가 아닌 실패가 있으면 `FcmService`가 경고 한 줄을 남기고 첫 건의 예외를 붙임 — 구현 중 재 보니 Google이 인증을 거절해도 로그에 `success: 0, fail: N`만 남아 이유를 알 수 없었다. 키 없는 인증을 켜지 않아도 남는 로그라, 이 PR에서 이것만은 병합하면 바로 동작한다. 무효 토큰을 지우는 동작은 그대로다
- BE PR 3, 계획에 없던 변경(보강): 테스트 — AWS 자격증명을 만들 때가 아니라 토큰을 받을 때마다 SDK에 묻는지, 토큰 교환과 서비스 계정 가장 두 주소로 차례로 나가는지(가짜 응답), 토큰 교환이 거절되면 발송이 예외 없이 실패 건수로 돌아오는지, 그때 경고가 한 번 남고 기기 토큰은 지워지지 않는지, 무효 토큰 실패는 지금처럼 토큰만 지우는지. 토큰 교환 거절의 발송 결과는 구현 뒤 측정한 동작을 고정한 것이라 먼저 실패시키지 않았다
- BE PR 3, 계획에 없던 변경(보강): `docs/DEPLOY.md` 4-2에 실패했을 때의 모습(키로 돌아가지 않음, 로그에 남는 것과 잰 범위), AWS 자격증명을 읽는 때, Google 등록의 속성 매핑(확인한 범위와 못 한 것), 확인한 것과 못 한 것을 적고 `CHANGELOG.md`에 로그 항목을 더함
- BE PR 3, 계획에 없던 변경(보강): 문서 동기화 — `README.md` 파일 목록 한 줄, `docs/DEPLOY.md` "마지막 검토" 줄
- BE PR 3에서 확인한 것과 못 한 것: 가짜 응답으로 본 것은 요청의 모양과 토큰 교환이 400으로 거절된 경우 하나다. Google과 실제로 토큰을 바꾸는 것, SnapStart 복원 뒤 AWS SDK가 새 자격증명을 주는지, 설정이 빠졌을 때 배포가 실제로 멈추는지는 일으켜 보지 않았다
- 계획에 빠진 약속(FE 알림 문서): FE 저장소 `docs/FCM-PUSH-NOTIFICATION.md`의 BE 설정 설명과 BE 파일 목록은 이 PR에서 고치지 않았다 — 식별자를 넣기 전에는 그 설명(키 파일로 인증)이 그대로 맞다. 운영이 키 없는 인증으로 바뀌는 단계(infra PR 3 배포 뒤 알림 성공을 확인한 때)에 FE 문서 PR로 고치고, 발송 실패 경고 로그도 그때 함께 적는다
- infra PR 3, 계획에 없던 변경(보강): 운영 함수 설정을 고정한 테스트에 세 값을 더함, 시험 단계에 가짜 값을 둔 이유와 식별자의 뜻을 주석으로 적음, infra README의 환경변수 개수 5 → 8
- Phase 3 운영 결과(2026-12-21, 계획 검증 7번): 버전 282가 `[FCM] Using workload identity federation`으로 시작했고, 사용자가 다른 계정으로 단 시험 댓글의 알림이 `success: 1`로 나갔다. 그 실행 환경은 SnapStart 스냅샷에서 복원된 것이었다. 사용자가 기기에도 알림이 떴다고 확인했다(대화 12-21). 스냅샷을 만든 지 약 3분 뒤의 발송이라, 스냅샷 때의 AWS 자격증명이 만료된 뒤에도 되는지는 아래 "Phase 3 마무리"에서 따로 봤다
- Phase 3, 첫 시험 댓글은 시험이 되지 않음: infra PR 3을 병합하기 전에 달렸고, 글 작성자의 기기 토큰이 댓글 쓴 계정으로 옮겨 가 있었다(같은 브라우저에서 계정을 바꾼 것으로 추정). 두 번째는 브라우저를 나눠 달아 달라고 안내한 뒤 달렸다
- Phase 3, BE 배포가 한 번 실패함: 검사 도구(ktlint) 부품을 받다가 Maven Central이 429로 거절했다. 이 계획의 변경과는 상관없고 재실행으로 통과했다. 원인인 배포 캐시 문제는 Firebase 키를 없애는 단계가 끝난 뒤 따로 고친다(사용자 결정, 대화 12-21). BE #313으로 2026-12-21에 고쳤다(배포 작업은 캐시를 꺼내기만 한다)
- BE PR 4, 계획에 없던 변경(보강): 문서 동기화 — `docs/DEPLOY.md` 4-2를 켜진 상태로 고치고 Google 등록 명령과 되돌리는 법을 적음, `verifyShadowJar` 확인 목록, `.claude/CLAUDE.md`의 같은 설명, `CHANGELOG.md`, 환경변수 개수(5개 → 8개), `docs/LAMBDA-CONFIG-ROLLBACK.md`의 되돌리기 안내, 고친 문서의 "마지막 검토" 줄
- BE PR 4, 계획에 없던 변경(보강): 배포 워크플로의 단계 번호는 당기지 않고 4번을 비워 둠 — `docs/DEPLOY.md`의 다른 절이 12·13번을, 워크플로 주석이 7번을 가리키기 때문
- Phase 3 마무리, 늦은 시각의 알림(2026-12-22): 버전 297(스냅샷 2026-12-21 16:58)의 실행 환경이 약 19시간 54분 뒤 스냅샷에서 복원되자마자 키 없이 알림을 보냈다(`success: 2, fail: 0`). 스냅샷 때의 AWS 자격증명이 만료된 뒤에도 SDK가 새 자격증명을 준 것이다. Lambda 자격증명의 수명은 AWS 문서에서 찾지 못해, 하루 가까이 기다린 뒤 시험했다
- Phase 3 마무리, AWS SDK 업데이트 뒤 다시 확인(2026-12-23): AWS SDK를 2.59.11에서 2.61.4로 올린 #301(2.61.0에서 자격증명 갱신 방식이 바뀜) 뒤, 버전 302(2026-12-22 16:00)의 실행 환경이 약 17시간 44분 뒤 복원돼 알림을 보냈다(`success: 2, fail: 0`)
- Phase 3 마무리, 키 삭제(2026-12-23): GitHub Secret `FIREBASE_SERVICE_ACCOUNT_JSON`을 Claude가 확인받고 지웠다(그때 쓰는 워크플로 0개). Google 콘솔의 Firebase 서비스 계정 키는 사용자가 모두 지웠다. 그래서 키 파일로 인증하는 버전(281 이하)과 S3에 남은 옛 JAR의 키도 쓸 수 없고, 로컬 개발의 알림은 새 키를 발급해야 켜진다
- Phase 4, 이탈(사용자 결정, 대화 12-23): 2주(2027-01-04)를 기다리지 않고 2026-12-23에 지웠다. 남겨 둔 버전(272 이하)은 Spring Boot 4 이동과 DB 표 변경 3개(V5~V7) 이전이라 실제로 되돌릴 자리가 아니었고, 그 설정에 지금 운영과 같은 비밀 값이 들어 있어 조회 전용 로컬 키로도 읽혔기 때문이다. 그 전에 12-21 이후 BE 배포 31번이 모두 성공했고 오류·5xx 알람이 `OK`(마지막 상태 변경 11월)인 것을 봤다. 알람 이력은 로컬 키에 권한이 없어 보지 못했다
- Phase 4 결과(2026-12-23): 사용자가 CloudShell에서 `delete-secret-versions.py`를 목록 보기(`272개: 1-272`, Claude가 미리 계산한 것과 같음) → `--delete`(`272개 중 272개를 지웠다.`) 순서로 실행했다. 남은 발행 버전은 273~302(30개)이고 비밀 이름이 든 버전은 0개, `prod` 302, `/api/post?size=1` 200, 오류 로그 0건. 결과는 infra 저장소 이슈 11번에 남기고 63번을 닫았다

<!-- plan-result:end -->

> Lambda 환경변수 9개와 앱 파일 속 Firebase 서버용 키를 세 갈래로 나눈다. 비밀 4개는 Parameter Store(암호화 저장)로, 비밀이 아닌 설정 5개는 infra 코드로 옮기고, Firebase 키는 키 없이 인증하는 방식으로 바꿔 없앤다. PR 7개와 사용자 작업 4번이다.

## Context

### 지금 무엇이 문제인가

- **비밀과 설정이 한 바구니에 있다.** 환경변수 9개 중 4개는 비밀(DB 비밀번호, Gemini·YouTube·Supabase 키)이고 5개는 비밀이 아닌 설정(DB 주소, DB 사용자 이름, Supabase 주소·버킷, 발신 메일 주소)이다. 함수 설정을 조회할 권한이 있으면 9개 값이 모두 보이고, 배포·조회용 권한에도 그 조회가 들어 있다.
- **환경변수가 코드에 없어 Lambda 설정을 PR로 바꾸지 못한다.** CloudFormation이 함수를 갱신하면 코드에 없는 환경변수가 지워진다(서울 시험에서 측정, infra README "Lambda 설정 바꾸기").
- **Firebase 서버용 키가 앱 파일(JAR)에 들어 있다.** 배포할 때 GitHub Secret에서 꺼내 파일로 써서 담는다(BE `deploy.yml` "Write Firebase service account file"). 앱 파일을 받을 수 있으면 키도 얻는다.

### 공식 문서가 권하는 자리

| 무엇 | 공식 문서 | 이 계획 |
| --- | --- | --- |
| 비밀번호·API 키 | _"데이터베이스 자격증명과 API 키·인증 토큰 같은 민감한 정보는 환경변수 대신 AWS Secrets Manager에 두기를 권한다"_ (번역, [AWS Lambda 문서](https://docs.aws.amazon.com/lambda/latest/dg/configuration-envvars.html)). Parameter Store 문서도 같은 권고를 한다([AWS Systems Manager 문서](https://docs.aws.amazon.com/systems-manager/latest/userguide/systems-manager-parameter-store.html)) | Parameter Store의 암호화 값(SecureString). 문서의 1순위는 아니고 무료라서 고른 것이다(사용자 결정) |
| 비밀이 아닌 설정 | _"스택마다 쓰는 설정값은 코드에 둔다"_ (번역, [AWS CDK 모범 사례](https://docs.aws.amazon.com/cdk/v2/guide/best-practices.html)) | infra 코드에 환경변수로 적는다 |
| Google 서비스 계정 키 | _"서버 애플리케이션에서는 서비스 계정 키를 실행 파일에 넣지 않는다"_ (번역, [Google Cloud 서비스 계정 키 모범 사례](https://cloud.google.com/iam/docs/best-practices-for-managing-service-account-keys)). 키 대신 Workload Identity Federation을 쓰라고 권한다 | AWS 신분으로 Google에 인증한다. 키를 만들지도 보관하지도 않는다 |
| 국내 기준 | 환경변수를 금지하는 문구는 찾지 못했다. ISMS-P 2.7.1은 인증키를 설정 파일·소스코드에 평문으로 두는 것을 결함으로 든다(조사 에이전트가 원문 PDF에서 읽음) | 앱 파일 속 키를 없애는 쪽이 이 기준에 맞는다 |

```mermaid
flowchart LR
  subgraph now["지금"]
    E1["Lambda 환경변수 9개<br/>비밀 4 + 설정 5"] --> A1["앱"]
    J1["앱 파일(JAR) 속<br/>Firebase 서버용 키"] --> A1
    A1 -->|"키로 인증"| G1["Google 알림(FCM)"]
  end
  subgraph after["옮긴 뒤"]
    P2["Parameter Store<br/>비밀 4개, 암호화"] -->|"시작할 때 한 번<br/>앱 역할만 읽기"| A2["앱"]
    C2["infra 코드<br/>설정 5개 + Google 연결 식별자 3개"] -->|"환경변수"| A2
    A2 -->|"AWS 신분으로 인증<br/>키 없음"| G2["Google 알림(FCM)"]
  end
```

### 조사한 사실

| 확인한 것 | 결과 | 확인 방법 |
| --- | --- | --- |
| 환경변수 | 9개. 비밀 4개와 설정 5개로 나뉜다 | 함수 설정에서 이름만 조회 |
| 값을 읽는 곳 | 모두 Spring 속성이다(`spring.datasource.*`, `gemini.api.key`, `youtube.api.key`, `supabase.*`, `app.mail.from`) | `application.yml`, 각 클래스의 `@Value` |
| 시작 전에 설정을 넣는 선례 | `LambdaHandler` init이 `System.setProperty`를 쓴다. 환경변수보다 우선한다 | `LambdaHandler.kt` init 블록 |
| 옮긴 뒤 로컬 조회용 키로 비밀을 읽을 수 있나 | 못 읽는다. 키 자체에는 Parameter Store 권한이 없고, 키가 빌려 쓰는 조회 역할은 암호 풀기가 거부로 막혀 있다 | infra `lib/access.ts`, CDK 준비 스택 템플릿의 `LookupRole`(`DontReadSecrets`). 실제 거부는 Phase 1에서 확인 |
| 권한 경계 | Parameter Store 읽기를 막지 않는다 | infra `bootstrap/boundary.json` |
| 서울 시험 단계의 함수 | 자리표시 코드라 BE를 띄울 수 없다 | infra `lib/test-function/` |
| 시작에 실패한 새 버전 | 배포가 검증에서 멈추고 `prod`는 이전 버전을 유지한다 | `deploy.yml`의 "Verify new version…"이 "Promote prod alias"보다 앞. 이번 실패 경로는 실행해 보지 않음 |
| 앱의 압축 푼 크기 | 241,633,115바이트. 한도 262,144,000바이트까지 20.5MB | 빌드한 JAR, `get-account-settings` |
| Parameter Store 라이브러리 | 19.2MB. 안 쓰는 `META-INF/versions/` 11.1MB를 먼저 빼면 12.4MB가 남는다(계산값) | Maven의 `ssm` 2.59.11을 열어 합산 |
| Google 인증 라이브러리 | AWS 자격증명을 직접 넘기는 방법이 있다(`AwsCredentials.Builder.setAwsSecurityCredentialsSupplier`). 기본 경로는 EC2와 환경변수만 본다 | 빌드한 JAR을 `javap`로 확인, [Google 문서](https://cloud.google.com/iam/docs/workload-identity-federation-with-other-clouds) |
| Firebase가 프로젝트 ID를 찾는 순서 | 옵션 → 서비스 계정 키 → 환경변수 `GOOGLE_CLOUD_PROJECT`. 키가 없으면 직접 지정해야 한다 | 같은 JAR의 `FirebaseApp.getProjectId` 바이트코드 |
| FCM에 직접 권한을 줄 수 있나 | 지원 목록에 없다. 문서는 이런 경우 서비스 계정 가장을 쓰라고 한다 | [Google 지원 서비스 목록](https://cloud.google.com/iam/docs/federated-identity-supported-services). 목록 뒷부분은 요약으로만 확인 |
| 알림을 보내는 곳 | 댓글 뒤처리 작업 한 곳. 실패하면 로그만 남기고 나머지 작업은 계속한다 | `FcmService.sendToUser`와 호출부 |
| 비용 | 보관과 꺼내기는 무료([요금표](https://aws.amazon.com/systems-manager/pricing/)). 암호 풀기는 월 20,000번까지 무료([요금표](https://aws.amazon.com/kms/pricing/)) | 월 약 230번으로 추정(값 4개 × 월 배포 약 57번). 실제 횟수는 재지 않음 |

## 판단이 필요했던 항목

**사용자가 정한 것(2026-12-19)**

| 항목 | 결정 | 기각한 대안 |
| --- | --- | --- |
| 비밀 4개의 보관함 | Parameter Store. 안 쓰는 파일 11MB를 먼저 뺀다 | Secrets Manager: AWS 문서의 1순위이고 라이브러리도 2.6MB로 작지만 월 약 $0.40이 든다 |
| 비밀이 아닌 설정 5개 | infra 코드의 환경변수 | 보관함에 함께 넣기: 비밀이 아닌 값을 암호화 보관함에 넣으면 Lambda 설정을 PR로 바꾸는 문제도 풀리지 않는다 |
| Firebase 서버용 키 | 키 없이 인증하는 방식을 먼저 시도한다. 키는 남겨 둔 채 확인하고, 안 되면 보관함으로 옮긴다 | 바로 보관함으로: Google은 키를 보관함에 넣는 것보다 없애기를 권한다 |
| 옛 버전 | 새 구조로 2주 동안 문제가 없으면 값이 든 버전을 모두 지운다 | 그대로 두기: 옛 설정에 비밀값이 계속 남는다 |

**이 계획의 승인으로 정하는 것**

| 항목 | 제안 | 근거 |
| --- | --- | --- |
| 키 없는 인증을 시험하는 동안 | 자동으로 키로 돌아가는 코드를 넣지 않는다. 실패하면 시험 알림이 오지 않고, 되돌리는 데 20~30분 걸린다 | 운영 사용자가 본인뿐이라 그 사이 놓칠 알림은 시험 알림 하나다. 임시 대체 코드도 운영에서 처음 검증돼 위험만 는다 |
| 로컬 개발의 알림 | 코드는 지금처럼 키 파일이 있으면 쓴다. Google에서 키를 지우면 로컬 알림은 꺼진다. 지울지는 마지막 단계에서 다시 묻는다 | 지금도 키 파일이 없으면 경고만 남기고 꺼진다 |
| GitHub Secret의 Firebase 키 | Phase 3 정리 PR이 배포된 뒤 한 번 더 확인받고 지운다 | 그 뒤로는 쓰는 곳이 없다 |

**Claude가 정한 것(사용자 화면에 보이지 않음)**

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 값을 읽는 방법 | Lambda 시작 코드가 AWS SDK로 한 번 읽어 `System.setProperty`로 넣는다 | 이미 쓰는 방식이다. Spring Cloud AWS는 로컬·테스트의 시작까지 바꿀 수 있다고 봤다(소스는 확인하지 않은 판단). Lambda 확장은 요청을 처리할 때 읽는 구조라 시작할 때 한 번 읽는 우리와 맞지 않는다 |
| 이름 | `/<함수 이름>/<Spring 속성 이름>`. 예: `/link-sphere-api/gemini.api.key`. 함수 이름은 Lambda가 주는 `AWS_LAMBDA_FUNCTION_NAME`에서 읽는다 | 이름만 보고 어느 설정인지 알 수 있고, 시험 단계와 저절로 나뉜다 |
| 값이 없거나 못 읽을 때 | 빠진 이름만 적고 시작을 실패시킨다. 환경변수로 대신하지 않는다 | 조용히 넘어가면 배포 검증이 문제를 놓친다 |
| 권한 | 앱 역할에 자기 경로의 `ssm:GetParameters`만 준다. `kms:Decrypt`는 넣지 않는다 | 기본 키는 계정 안에서 Parameter Store 권한이 있는 주체에게 열려 있다([문서](https://docs.aws.amazon.com/systems-manager/latest/userguide/secure-string-parameter-kms-encryption.html)). 첫 배포에서 확인하고, 거부되면 조건을 붙여 더한다 |
| Google 연결 방식 | 서비스 계정 가장: AWS 역할이 기존 Firebase 서비스 계정을 빌려 쓴다 | FCM이 직접 권한 부여 지원 목록에 없다 |
| Google 연결 식별자 3개 | infra 코드의 환경변수(프로젝트 ID, 연결 대상 문자열, 서비스 계정 이메일) | 비밀은 아니다. 다만 공개 저장소에 프로젝트 번호를 새로 적지 않는다 |
| 새 클래스 | Spring 빈으로 만들지 않는다. 새 이름 규칙이 필요해지면 멈추고 묻는다 | `NamingRulesTest`의 역할 접미사 표는 빈만 본다 |
| 순서 | 보관함 읽기 확인 → 환경변수 선언 → 키 없는 인증. 한 배포에 위험한 변경은 하나만 둔다 | 실패했을 때 원인을 바로 가릴 수 있다 |

비슷한 이름 확인: 새 속성 `firebase.workload-identity.service-account-email`은 기존 `firebase.service-account-key-path`와 어근이 같지만 끝말(email·key-path)로 구분된다.

**뒤집힌 전제**

| 발견 | 그래서 바뀐 것 |
| --- | --- |
| Parameter Store 문서도 비밀은 Secrets Manager를 권한다 | 사용자에게 다시 물었고 무료인 Parameter Store를 유지했다. 계획에 1순위가 아님을 적었다 |
| 환경변수를 모두 비우려던 지난 계획 | 설정 5개는 코드에 남긴다. 그 선언을 배포하는 순간 `$LATEST`에서 비밀 4개가 지워지므로, 보관함 읽기가 운영에서 확인된 뒤에만 한다 |
| 조회 역할은 암호 풀기가 막혀 있다 | 기본 키로도 로컬 조회용 키는 값을 읽지 못한다. 유료 전용 키를 더하지 않는다 |
| 서울 시험 단계는 BE를 띄우지 못한다 | 보관함 읽기는 운영 배포에서 처음 실행된다. 실패하면 배포 검증이 멈추고 `prod`는 그대로다 |
| Firebase는 프로젝트 ID를 키에서 읽어 왔다 | 키가 없어지므로 프로젝트 ID를 설정으로 준다 |

**위험 관리**

- **시작할 때 보관함에 기대게 된다.** 새 버전을 만들 때와 AWS가 스냅샷을 다시 만들 때 Parameter Store가 응답해야 한다. 실패한 버전의 복구는 BE 배포를 다시 실행하는 것이고, 문서에 적는다. 파라미터나 권한을 지우면 나중에 멈출 수 있다는 것도 적는다.
- **값을 바꾸려면 새 배포가 필요하다.** 값이 스냅샷에 담기므로 보관함만 고쳐서는 적용되지 않는다.
- **DB 주소에 비밀이 섞였을 수 있다.** 설정 5개를 조회하기 전에 주소에 비밀번호가 들어 있는지 참·거짓만 먼저 확인한다. 들어 있으면 멈추고 묻는다.

## 세부 계획

```mermaid
flowchart TD
  subgraph P1["Phase 1: 비밀 4개를 Parameter Store로"]
    A1["infra PR 1<br/>읽기 권한, 복사 스크립트"] --> A3["사용자: 값 4개 복사"]
    A2["BE PR 1<br/>안 쓰는 파일 11MB 제외"] --> A4
    A3 --> A4["BE PR 2<br/>보관함에서 읽기<br/>환경변수는 아직 9개"]
  end
  A4 -->|"시작 실패"| X["배포 멈춤<br/>prod는 이전 버전"]
  A4 -->|"성공"| B1
  subgraph P2["Phase 2: 설정 5개를 코드로"]
    B1["infra PR 2<br/>환경변수 5개 선언"] --> B2["BE 배포<br/>비밀 환경변수 없이 도는 첫 버전"]
  end
  B2 --> C1
  subgraph P3["Phase 3: Firebase 키 없애기"]
    C1["BE PR 3<br/>키 없는 인증 코드, 아직 꺼짐"] --> C3
    C2["사용자: Google 콘솔 등록"] --> C3["infra PR 3<br/>식별자 3개 선언, BE 배포"]
    C3 -->|"알림 성공"| C4["BE PR 4<br/>앱 파일과 배포에서 키 제거"]
    C3 -->|"실패"| C5["식별자 되돌림<br/>차선: 키를 Parameter Store로"]
    C4 --> C6["GitHub Secret과 Google 키 삭제"]
  end
  B2 -.->|"2주 뒤"| D1["Phase 4: 값이 든 옛 버전 삭제"]
```

### Phase 1: 비밀 4개를 Parameter Store로

**infra PR 1**

| 위치 | 변경 내용 |
| --- | --- |
| `lib/baseline-stack.ts` `ApiRole` | 정책 `link-sphere-api-parameters`: `ssm:GetParameters`, 대상은 `parameter/<함수 이름>/*` |
| `test/guards.test.ts` | API 역할이 자기 경로만 읽고 Parameter Store 쓰기 권한은 없는지 확인 |
| `scripts/copy-secrets-to-parameters.py`(신규) | `prod` 버전의 환경변수 중 비밀 4개를 SecureString으로 만든다. 이미 있으면 덮지 않는다. 다시 읽어 같은지 비교하고 이름과 결과만 출력한다 |
| `scripts/delete-secret-versions.py`(신규) | 비밀 환경변수가 든 발행 버전을 찾는다. 기본은 목록과 개수만 보이고 `--delete`일 때만 지운다. 별칭이 가리키는 버전은 건너뛴다 |

**BE PR 1: 앱 파일 줄이기**

| 위치 | 변경 내용 |
| --- | --- |
| `build.gradle.kts` `ShadowJar` | `exclude("META-INF/versions/**")`와 이유 주석. `verifyShadowJar`가 이 경로가 없는지 확인 |
| `docs/DEPLOY.md` Shadow JAR 절 | 줄인 크기와 한도까지 남은 여유 |

**값 복사(사용자)**: infra PR 1 배포 뒤 CloudShell에서 복사 스크립트를 실행한다. 실행할 곳, 붙여 넣을 것, 성공 화면은 그때 순서대로 안내한다. 값은 화면과 명령 인자에 나오지 않는다.

**BE PR 2: 보관함에서 읽기**

| 위치 | 변경 내용 |
| --- | --- |
| `build.gradle.kts` 의존성 | `software.amazon.awssdk:ssm`. 다른 SDK처럼 netty·apache 클라이언트를 뺀다 |
| `LambdaParameters.kt`(신규, `LambdaHandler`와 같은 패키지) | 4개(`spring.datasource.password`, `gemini.api.key`, `youtube.api.key`, `supabase.key`)를 `GetParameters` 한 번으로 읽어 시스템 프로퍼티로 넣는다. 빠지면 이름만 담은 예외를 던진다. 개수만 로그로 남긴다 |
| `LambdaHandler.kt` init | Spring을 띄우기 전에 위 함수를 부른다 |
| `LambdaParametersTest.kt`(신규) | 4개를 모두 넣는지, 하나가 빠지면 실패하는지, 예외 문구에 값이 없는지 |
| `scripts/serving-path-experiment/run.sh` | Lambda 대상에서 비밀 환경변수를 빼고 가짜 Parameter Store 서버에서 읽게 한다(`AWS_ENDPOINT_URL_SSM`). Tomcat 대상과 옛 커밋 대상은 그대로 둔다 |
| `docs/DEPLOY.md` 4장·배포 단계·복구 절, `README.md`, `docs/DATA-PROTECTION.md`, `docs/LAMBDA-CONFIG-ROLLBACK.md` | 값이 있는 곳, 바꾸는 순서(보관함 수정 → 새 배포), 시작 실패 때 복구 |
| `docs/plans/`, `CHANGELOG.md` | 계획 사본과 변경 이력 |

이 배포는 환경변수 9개가 남은 채로 돈다. 시스템 프로퍼티가 환경변수보다 우선하므로 새 경로가 실제로 쓰이고, 빠진 값이 있으면 시작이 실패해 배포가 멈춘다.

### Phase 2: 설정 5개를 infra 코드로

**infra PR 2**

| 위치 | 변경 내용 |
| --- | --- |
| `lib/config.ts` 단계 설정 | 함수 환경변수 5개(`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SUPABASE_URL`, `SUPABASE_BUCKET`, `APP_MAIL_FROM`). 운영 값은 `prod` 버전에서 이 5개만 골라 조회한다. 시험 단계는 가짜 값 |
| `lib/baseline-stack.ts` `ApiFunction` | 위 환경변수를 선언하고 "환경변수는 넣지 않는다" 주석을 고친다 |
| `test/guards.test.ts` | 환경변수 이름이 허용 목록과 같은지, 비밀 이름(`SECRET_NAMES`)이 여전히 없는지, 운영 함수 속성 고정 테스트 갱신 |
| `README.md` "Lambda 설정 바꾸기", `docs/PLAYBOOK.md` | 이제 PR로 바꾼다. 운영 적용에는 BE 배포가 한 번 필요하다. 처음 쓸 때 전후를 비교한다는 주의는 남긴다 |

- 운영 배포 뒤 `$LATEST`의 환경변수 이름이 5개뿐인지 확인한다. 비밀 이름이 남아 있으면 사용자가 CloudShell에서 지운다(명령은 그때 준다).
- 이어서 Claude가 BE 배포를 `main`에서 실행한다. 이 버전이 비밀 환경변수 없이 도는 첫 버전이고, Phase 4의 2주는 이 날부터 센다.

### Phase 3: Firebase 키 없애기

**BE PR 3: 키 없는 인증 코드(식별자가 없으면 지금과 같게 동작)**

| 위치 | 변경 내용 |
| --- | --- |
| `infra/fcm/AwsWorkloadIdentity.kt`(신규) | AWS SDK 기본 자격증명을 Google 라이브러리에 넘기는 공급자(`AwsSecurityCredentialsSupplier`)와, 그것으로 Google 자격증명을 만드는 함수 |
| `infra/fcm/FcmConfig.kt` | 속성 3개(`firebase.project-id`, `firebase.workload-identity.audience`, `firebase.workload-identity.service-account-email`). 연결 대상 문자열이 있으면 키 없는 인증을 쓰고 프로젝트 ID를 지정한다. 없으면 지금처럼 키 파일을 읽는다. 어느 쪽을 썼는지 로그로 남긴다 |
| `FcmConfigTest.kt`·`AwsWorkloadIdentityTest.kt`(신규) | 식별자가 없으면 지금과 같은지, 있으면 키 파일보다 우선하는지, 프로젝트 ID가 빠지면 이유를 적고 실패하는지, 환경변수 이름이 속성에 닿는지, 공급자가 세션 토큰까지 넘기는지 |
| `docs/DEPLOY.md`, `CHANGELOG.md` | 인증 방식과 Google 쪽 등록 내용 |

Google과 실제로 토큰을 바꾸는 부분은 자동 테스트로 잡을 수 없다. 운영 로그로 확인한다.

**Google 콘솔 등록(사용자)**: 연결 풀과 AWS 공급자를 만들고, 앱의 AWS 역할이 기존 Firebase 서비스 계정을 빌려 쓰도록 권한(`roles/iam.workloadIdentityUser`)을 준다. 화면 순서는 그때 안내한다. 끝나면 비밀이 아닌 식별자 3개를 알려 준다.

**infra PR 3**: 환경변수에 식별자 3개를 더한다(가드 테스트의 허용 목록도 함께). 배포 뒤 Claude가 BE 배포를 실행하고, 사용자가 다른 계정으로 내 글에 댓글을 하나 단다. 로그에서 키 없는 인증을 썼다는 줄과 `[FCM] Sent … success: 1`을 확인한다.

**BE PR 4: 정리(알림 성공을 확인한 뒤)**

| 위치 | 변경 내용 |
| --- | --- |
| `.github/workflows/deploy.yml` | "Write Firebase service account file" 단계와 그 주석을 지운다 |
| `build.gradle.kts` `ShadowJar` | Firebase 키 파일을 JAR에서 제외하고 `verifyShadowJar`가 없는지 확인한다. 로컬에서 만든 JAR에도 들어가지 않는다 |
| `docs/DEPLOY.md` GitHub Secrets·배포 단계 표, `README.md`, `docs/CI-CHECK-GATE.md` | Firebase 키 파일은 로컬 전용이고 운영은 키 없이 인증한다 |

- 배포 뒤 GitHub Secret `FIREBASE_SERVICE_ACCOUNT_JSON`을 확인받고 지운다.
- Google 콘솔의 키 삭제는 사용자가 한다. 지우면 옛 버전과 S3의 옛 앱 파일에 남은 키도 쓸 수 없게 된다. 그때 로컬 알림이 꺼지는 것을 다시 설명하고 묻는다.
- **실패했을 때(차선):** infra PR 3을 되돌려 키 파일 방식으로 돌아간 뒤 사용자에게 알린다. 고칠 수 없는 이유면 키를 Parameter Store 다섯 번째 값으로 옮긴다(2,392바이트, 한도 4KB 안).

### Phase 4: 옛 버전 삭제(Phase 2 배포 2주 뒤)

- Claude가 그동안의 배포와 오류 알람을 확인한다.
- 사용자가 목록을 보고 `delete-secret-versions.py --delete`를 실행한다.
- infra #11에 결과를 남긴다. 날짜는 Phase 2가 끝날 때 새 이슈로 적어 둔다.

## 영향 범위

- **사용자 화면과 API:** 바뀌지 않는다. 값은 시작할 때 한 번만 읽는다.
- **알림:** Phase 3 시험 중 실패하면 시험 알림이 오지 않는다. 그 밖의 기능은 그대로다.
- **Lambda 설정 변경:** Phase 2 뒤에는 메모리·타임아웃 등을 PR로 바꾼다.
- **앱 크기:** 한도까지 여유가 20.5MB에서 약 12.4MB로 준다(계산값). Phase 3은 새 라이브러리를 더하지 않는다.
- **그대로인 곳:** GitHub Actions의 DB 백업·구조 변경용 비밀값, 로컬 개발의 `application-secret.yml`, Tomcat 실행 경로, FE의 브라우저용 Firebase 설정.

**되돌리기**

| 시점 | 방법 |
| --- | --- |
| BE PR 2 뒤 | 별칭을 이전 버전으로 옮긴다. 환경변수 9개가 그대로라 바로 돈다 |
| Phase 2 뒤 | 별칭을 BE PR 2 버전으로 옮긴다. `$LATEST`에 값이 다시 필요하면 infra PR 2를 되돌리고 옛 버전에서 복사한다(infra README의 복구 명령) |
| Phase 3 시험 중 | infra PR 3을 되돌리고 BE를 다시 배포한다. 키 파일이 아직 앱 파일에 있다 |
| Google 키 삭제 뒤 | 키 방식으로는 돌아갈 수 없다. 새 키를 발급해야 한다 |
| Phase 4 뒤 | 환경변수를 쓰던 버전으로는 돌아갈 수 없다 |

## 검증 방법

1. **실패하는 테스트 먼저:** `LambdaParametersTest`, `FcmConfigTest`, `AwsWorkloadIdentityTest`를 먼저 써서 실패를 확인하고, 구현 뒤 필수 확인을 일부러 빼서 테스트가 잡는지 본다.
2. **PR 검사:** BE `check`·`serving-path`·`api-compat`·`pr-body`, infra CI가 통과한다. `serving-path`의 Lambda 대상은 비밀 환경변수 없이 뜬다.
3. **infra 배포 뒤:** 드리프트 0. 시험 단계(서울)가 먼저 배포돼 환경변수 선언과 새 정책이 CloudFormation에서 통과하는지 본다.
4. **값 복사 뒤:** 스크립트가 4개 모두 같다고 출력한다. 로컬 조회용 키로 값을 읽으려 하면 거부되는지 확인한다(값이 찍히지 않게 이름만 조회).
5. **BE PR 2 배포 뒤:** 배포 성공, 로그에 "4개 읽음", `/api/post?size=1`이 200, 시작 시간을 이전 배포와 비교.
6. **Phase 2 배포 뒤:** `$LATEST`와 새 `prod` 버전의 환경변수 이름이 5개, 배포 성공, 글 등록 한 번으로 AI 요약과 이미지 주소까지 확인(실제 요청이 있어야 보이는 기능이라 사용자에게 부탁).
7. **Phase 3:** 키 없는 인증 로그와 `success: 1`, 알림 도착. 정리 뒤 운영 JAR에 키 파일이 없고 배포 워크플로에 Firebase 단계가 없다.
8. **Phase 4 뒤:** 비밀 환경변수가 든 버전이 0개.

**완료 조건**: `prod` 버전의 환경변수가 비밀이 아닌 설정뿐이고, 비밀 4개는 Parameter Store에서만 읽히며, 운영 JAR·GitHub Secret·Google에 Firebase 키가 없고, 사이트와 알림이 정상이다. DB 데이터와 API 응답은 바뀌지 않는다.

## 남은 것

- **사용자가 직접 할 일 4번:** 값 4개 복사(Phase 1), Google 콘솔 등록과 시험 댓글(Phase 3), Google 키 삭제(Phase 3 끝), 옛 버전 삭제(Phase 4). AWS 쪽은 로컬 키가 조회 전용이라 CloudShell에서 한다.
- **병합 승인 7번:** infra PR 3개와 BE PR 4개는 각각 따로 승인받는다.
- **운영에서 처음 확인되는 것:** 앱 역할이 암호 풀기 권한 없이 값을 읽는지, 환경변수 선언이 비밀 4개를 `$LATEST`에서 지우는지, SnapStart 복원 뒤에도 키 없는 인증이 되는지, 시작 시간이 얼마나 느는지. 앞의 둘은 틀리면 배포가 멈추거나 이름 조회로 드러나고, 셋째는 시험 알림으로 본다.
- **확인하지 못한 문서:** AWS가 스냅샷을 다시 만들다 실패한 버전의 공식 복구 절차, FCM의 직접 권한 부여 지원 여부(목록에 없다는 것까지만 확인).
